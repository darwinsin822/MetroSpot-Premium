/**
 * MetroSpot Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.license

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class LicensePlan(
    val code: String,
    val displayName: String,
) {
    WEEK_1("W1", "1 semana"),
    MONTH_1("01", "1 mes"),
    MONTH_3("03", "3 meses"),
    MONTH_6("06", "6 meses"),
    MONTH_12("12", "12 meses"),
    ;

    fun calculateExpirationEpochMs(activationEpochMs: Long): Long {
        val activationZdt =
            ZonedDateTime.ofInstant(
                Instant.ofEpochMilli(activationEpochMs),
                ZoneId.systemDefault(),
            )
        val expirationZdt =
            when (this) {
                WEEK_1 -> activationZdt.plusDays(7)
                MONTH_1 -> activationZdt.plusMonths(1)
                MONTH_3 -> activationZdt.plusMonths(3)
                MONTH_6 -> activationZdt.plusMonths(6)
                MONTH_12 -> activationZdt.plusMonths(12)
            }
        return expirationZdt.toInstant().toEpochMilli()
    }

    companion object {
        fun fromCode(code: String): LicensePlan? = entries.firstOrNull { it.code == code }
    }
}

sealed interface LicenseValidationResult {
    data class Valid(
        val plan: LicensePlan,
        val expiresAtEpochMs: Long,
        val isDeviceBound: Boolean,
        val rawCode: String,
        val formattedCode: String,
    ) : LicenseValidationResult

    sealed class Invalid(
        val message: String,
    ) : LicenseValidationResult {
        data object InvalidFormat : Invalid("Formato de código inválido (debe tener 39 caracteres y prefijo MS1)")

        data object InvalidPlan : Invalid("Plan de suscripción no reconocido")

        data object InvalidSignature : Invalid("Código no válido o alterado")

        data object DeviceMismatch : Invalid("Este código está ligado a otro dispositivo")

        data class Other(
            val detail: String,
        ) : Invalid(detail)
    }
}

object LicenseCrypto {
    const val CROCKFORD_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val CODE_LENGTH = 39
    const val BODY_LENGTH = 23
    const val SIGNATURE_LENGTH = 16
    const val PREFIX = "MS1"
    const val UNBOUND_DEVICE = "00000000"

    fun encodeBase32Crockford(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder()
        var buffer = 0
        var bitsLeft = 0

        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val index = (buffer ushr (bitsLeft - 5)) and 0x1F
                sb.append(CROCKFORD_ALPHABET[index])
                bitsLeft -= 5
            }
        }

        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            sb.append(CROCKFORD_ALPHABET[index])
        }

        return sb.toString()
    }

    fun computeDevicePart(androidId: String): String {
        val cleanId = androidId.trim().lowercase()
        val md = MessageDigest.getInstance("SHA-256")
        val hash = md.digest(cleanId.toByteArray(StandardCharsets.UTF_8))
        return encodeBase32Crockford(hash).take(8)
    }

    fun computeSignature(
        secret: String,
        body: String,
    ): String {
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256")
        mac.init(keySpec)
        val hmac = mac.doFinal(body.toByteArray(StandardCharsets.UTF_8))
        val first10Bytes = hmac.copyOfRange(0, 10)
        return encodeBase32Crockford(first10Bytes).take(SIGNATURE_LENGTH)
    }

    fun formatCode(cleanCode: String): String {
        if (cleanCode.length != CODE_LENGTH) return cleanCode
        return cleanCode.chunked(5).joinToString("-")
    }

    fun cleanInput(rawInput: String): String =
        rawInput
            .replace("-", "")
            .replace(" ", "")
            .trim()
            .uppercase()

    fun validate(
        rawCode: String,
        secret: String,
        currentAndroidId: String,
        activationEpochMs: Long = System.currentTimeMillis(),
    ): LicenseValidationResult {
        if (secret.isEmpty()) {
            return LicenseValidationResult.Invalid.Other("Clave de licencia no configurada en esta compilación")
        }
        if (activationEpochMs <= 0L) {
            return LicenseValidationResult.Invalid.Other("Marca de tiempo de activación inválida")
        }

        val clean = cleanInput(rawCode)

        if (clean.length != CODE_LENGTH || !clean.startsWith(PREFIX)) {
            return LicenseValidationResult.Invalid.InvalidFormat
        }

        val planCode = clean.substring(3, 5)
        val plan =
            LicensePlan.fromCode(planCode)
                ?: return LicenseValidationResult.Invalid.InvalidPlan

        val devicePart = clean.substring(5, 13)
        val body = clean.substring(0, BODY_LENGTH)
        val providedSig = clean.substring(BODY_LENGTH, CODE_LENGTH)

        val computedSig = computeSignature(secret, body)
        val sigMatches =
            MessageDigest.isEqual(
                computedSig.toByteArray(StandardCharsets.UTF_8),
                providedSig.toByteArray(StandardCharsets.UTF_8),
            )
        if (!sigMatches) {
            return LicenseValidationResult.Invalid.InvalidSignature
        }

        val isDeviceBound = devicePart != UNBOUND_DEVICE
        if (isDeviceBound) {
            val expectedDevicePart = computeDevicePart(currentAndroidId)
            val deviceMatches =
                MessageDigest.isEqual(
                    devicePart.uppercase().toByteArray(StandardCharsets.UTF_8),
                    expectedDevicePart.uppercase().toByteArray(StandardCharsets.UTF_8),
                )
            if (!deviceMatches) {
                return LicenseValidationResult.Invalid.DeviceMismatch
            }
        }

        val expiresAt = plan.calculateExpirationEpochMs(activationEpochMs)

        return LicenseValidationResult.Valid(
            plan = plan,
            expiresAtEpochMs = expiresAt,
            isDeviceBound = isDeviceBound,
            rawCode = clean,
            formattedCode = formatCode(clean),
        )
    }
}
