/**
 * MetroSpot Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.license

import android.content.Context
import android.provider.Settings
import com.metrolist.android.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface LicenseStatus {
    data object Unlimited : LicenseStatus

    data class Active(
        val plan: LicensePlan,
        val formattedCode: String,
        val expiresAtEpochMs: Long,
        val formattedExpiration: String,
        val isDeviceBound: Boolean,
    ) : LicenseStatus

    data class Locked(
        val androidId: String,
        val lastExpiredDate: String? = null,
        val message: String? = null,
    ) : LicenseStatus
}

class LicenseManager(
    private val context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _status = MutableStateFlow<LicenseStatus>(resolveStatus())
    val status = _status.asStateFlow()

    fun isLicensed(): Boolean =
        when (_status.value) {
            is LicenseStatus.Unlimited, is LicenseStatus.Active -> true
            is LicenseStatus.Locked -> false
        }

    fun getAndroidId(): String =
        Settings.Secure
            .getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.isNotBlank() }
            ?: "0000000000000000"

    fun checkStatus(): LicenseStatus {
        val current = resolveStatus()
        _status.value = current
        return current
    }

    fun activate(rawCode: String): LicenseValidationResult {
        if (!BuildConfig.LICENSE_REQUIRED) {
            _status.value = LicenseStatus.Unlimited
            return LicenseValidationResult.Valid(
                plan = LicensePlan.MONTH_12,
                expiresAtEpochMs = Long.MAX_VALUE,
                isDeviceBound = false,
                rawCode = rawCode,
                formattedCode = rawCode,
            )
        }

        val secret = BuildConfig.LICENSE_SECRET
        val androidId = getAndroidId()
        val result =
            LicenseCrypto.validate(
                rawCode = rawCode,
                secret = secret,
                currentAndroidId = androidId,
            )

        if (result is LicenseValidationResult.Valid) {
            val activationTime = System.currentTimeMillis()
            val integrity =
                computeIntegrity(
                    rawCode = result.rawCode,
                    plan = result.plan.code,
                    activatedAt = activationTime,
                    expiresAt = result.expiresAtEpochMs,
                    androidId = androidId,
                    secret = secret,
                )

            prefs
                .edit()
                .putString(KEY_CODE, result.rawCode)
                .putString(KEY_PLAN, result.plan.code)
                .putLong(KEY_ACTIVATED_AT, activationTime)
                .putLong(KEY_EXPIRES_AT, result.expiresAtEpochMs)
                .putBoolean(KEY_DEVICE_BOUND, result.isDeviceBound)
                .putString(KEY_INTEGRITY, integrity)
                .apply()

            _status.value =
                LicenseStatus.Active(
                    plan = result.plan,
                    formattedCode = result.formattedCode,
                    expiresAtEpochMs = result.expiresAtEpochMs,
                    formattedExpiration = formatEpoch(result.expiresAtEpochMs),
                    isDeviceBound = result.isDeviceBound,
                )
        }

        return result
    }

    private fun resolveStatus(): LicenseStatus {
        if (!BuildConfig.LICENSE_REQUIRED) {
            return LicenseStatus.Unlimited
        }

        val rawCode = prefs.getString(KEY_CODE, null)
        val planCode = prefs.getString(KEY_PLAN, null)
        val activatedAt = prefs.getLong(KEY_ACTIVATED_AT, 0L)
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        val isDeviceBound = prefs.getBoolean(KEY_DEVICE_BOUND, false)
        val storedIntegrity = prefs.getString(KEY_INTEGRITY, null)

        val androidId = getAndroidId()

        if (rawCode == null || planCode == null || storedIntegrity == null) {
            return LicenseStatus.Locked(androidId = androidId)
        }

        val secret = BuildConfig.LICENSE_SECRET
        if (secret.isEmpty()) {
            return LicenseStatus.Locked(
                androidId = androidId,
                message = "Clave de licencia no configurada en esta compilación",
            )
        }

        val expectedIntegrity =
            computeIntegrity(
                rawCode = rawCode,
                plan = planCode,
                activatedAt = activatedAt,
                expiresAt = expiresAt,
                androidId = androidId,
                secret = secret,
            )

        val integrityValid =
            MessageDigest.isEqual(
                storedIntegrity.toByteArray(StandardCharsets.UTF_8),
                expectedIntegrity.toByteArray(StandardCharsets.UTF_8),
            )
        if (!integrityValid) {
            return LicenseStatus.Locked(androidId = androidId, message = "Datos de licencia alterados")
        }

        val now = System.currentTimeMillis()
        if (expiresAt <= activatedAt || now < activatedAt - CLOCK_SKEW_TOLERANCE_MS) {
            return LicenseStatus.Locked(
                androidId = androidId,
                message = "Reloj del sistema inconsistente con la activación",
            )
        }

        if (now >= expiresAt) {
            val expiredDateStr = formatEpoch(expiresAt)
            return LicenseStatus.Locked(
                androidId = androidId,
                lastExpiredDate = expiredDateStr,
                message = "Tu licencia expiró el $expiredDateStr. Ingresa un nuevo código.",
            )
        }

        val plan = LicensePlan.fromCode(planCode) ?: LicensePlan.MONTH_1
        return LicenseStatus.Active(
            plan = plan,
            formattedCode = LicenseCrypto.formatCode(rawCode),
            expiresAtEpochMs = expiresAt,
            formattedExpiration = formatEpoch(expiresAt),
            isDeviceBound = isDeviceBound,
        )
    }

    private fun computeIntegrity(
        rawCode: String,
        plan: String,
        activatedAt: Long,
        expiresAt: Long,
        androidId: String,
        secret: String,
    ): String {
        val payload = "$rawCode|$plan|$activatedAt|$expiresAt|$androidId"
        return LicenseCrypto.computeSignature(secret, payload)
    }

    private fun formatEpoch(epochMs: Long): String =
        Instant
            .ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(DATE_FORMATTER)

    companion object {
        private const val PREFS_NAME = "metrospot_premium_license"
        private const val KEY_CODE = "license_code"
        private const val KEY_PLAN = "license_plan"
        private const val KEY_ACTIVATED_AT = "license_activated_at"
        private const val KEY_EXPIRES_AT = "license_expires_at"
        private const val KEY_DEVICE_BOUND = "license_device_bound"
        private const val KEY_INTEGRITY = "license_integrity"
        private const val CLOCK_SKEW_TOLERANCE_MS = 60_000L
        private val DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.getDefault())
    }
}
