package com.metrolist.android.license

import com.metrolist.android.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseCryptoTest {
    private val testSecret = "CLAVE-DE-PRUEBA-METROSPOT"

    @Test
    fun testVector1_Week1_Unbound() {
        val code = "MS1W1-00000-000KL-MNPQR-STV7V-BDMNG-R8ZFS-0RQF"
        val result =
            LicenseCrypto.validate(
                rawCode = code,
                secret = testSecret,
                currentAndroidId = "any_device_id",
            )

        assertTrue("Vector 1 debe ser válido", result is LicenseValidationResult.Valid)
        val valid = result as LicenseValidationResult.Valid
        assertEquals(LicensePlan.WEEK_1, valid.plan)
        assertFalse(valid.isDeviceBound)
    }

    @Test
    fun testVector2_Month3_Unbound() {
        val code = "MS103-00000-000AB-CDEFG-HJKNX-00Q86-XFPZA-V8KD"
        val result =
            LicenseCrypto.validate(
                rawCode = code,
                secret = testSecret,
                currentAndroidId = "any_device_id",
            )

        assertTrue("Vector 2 debe ser válido", result is LicenseValidationResult.Valid)
        val valid = result as LicenseValidationResult.Valid
        assertEquals(LicensePlan.MONTH_3, valid.plan)
        assertFalse(valid.isDeviceBound)
    }

    @Test
    fun testVector3_Month12_DeviceBound() {
        val deviceId = "a1b2c3d4e5f60718"
        val code = "MS112-Q0QFR-HP001-23456-789XZ-3XJ5S-PFB9G-JR0Y"
        val result =
            LicenseCrypto.validate(
                rawCode = code,
                secret = testSecret,
                currentAndroidId = deviceId,
            )

        assertTrue("Vector 3 debe ser válido con el ID correcto", result is LicenseValidationResult.Valid)
        val valid = result as LicenseValidationResult.Valid
        assertEquals(LicensePlan.MONTH_12, valid.plan)
        assertTrue(valid.isDeviceBound)
    }

    @Test
    fun testDeviceMismatch() {
        val otherDeviceId = "f9e8d7c6b5a40312"
        val code = "MS112-Q0QFR-HP001-23456-789XZ-3XJ5S-PFB9G-JR0Y"

        val result =
            LicenseCrypto.validate(
                rawCode = code,
                secret = testSecret,
                currentAndroidId = otherDeviceId,
            )

        assertTrue("Debe fallar por discrepancia de dispositivo", result is LicenseValidationResult.Invalid.DeviceMismatch)
    }

    @Test
    fun testWrongSecret() {
        val code = "MS1W1-00000-000KL-MNPQR-STV7V-BDMNG-R8ZFS-0RQF"
        val result =
            LicenseCrypto.validate(
                rawCode = code,
                secret = "OTRA-CLAVE-DISTINTA",
                currentAndroidId = "any_device_id",
            )

        assertTrue("Debe fallar la firma con clave distinta", result is LicenseValidationResult.Invalid.InvalidSignature)
    }

    @Test
    fun testTamperedCode() {
        val code = "MS1W1-00000-000KL-MNPQR-STV7V-BDMNG-R8ZFS-0RQG"
        val result =
            LicenseCrypto.validate(
                rawCode = code,
                secret = testSecret,
                currentAndroidId = "any_device_id",
            )

        assertTrue("Debe fallar con código alterado", result is LicenseValidationResult.Invalid.InvalidSignature)
    }

    @Test
    fun testInvalidFormatOrLength() {
        val shortCode = "MS1W1-00000-000KL-MNPQR"
        val result =
            LicenseCrypto.validate(
                rawCode = shortCode,
                secret = testSecret,
                currentAndroidId = "any_device_id",
            )

        assertTrue("Debe fallar por formato corto", result is LicenseValidationResult.Invalid.InvalidFormat)
    }

    @Test
    fun testInputSanitization() {
        val rawNoDashes = "ms1w100000000klmnpqrstv7vbdmngr8zfs0rqf"
        val result =
            LicenseCrypto.validate(
                rawCode = rawNoDashes,
                secret = testSecret,
                currentAndroidId = "any_device_id",
            )

        assertTrue("Debe normalizar minúsculas y falta de guiones", result is LicenseValidationResult.Valid)
    }

    @Test
    fun testEmptySecretDoesNotCrash() {
        val code = "MS1W1-00000-000KL-MNPQR-STV7V-BDMNG-R8ZFS-0RQF"
        val result =
            LicenseCrypto.validate(
                rawCode = code,
                secret = "",
                currentAndroidId = "any_device_id",
            )

        assertTrue("Secreto vacío debe rechazarse limpiamente", result is LicenseValidationResult.Invalid.Other)
    }

    @Test
    fun testInvalidActivationTimestamp() {
        val code = "MS1W1-00000-000KL-MNPQR-STV7V-BDMNG-R8ZFS-0RQF"
        val result =
            LicenseCrypto.validate(
                rawCode = code,
                secret = testSecret,
                currentAndroidId = "any_device_id",
                activationEpochMs = 0L,
            )

        assertTrue("Timestamp inválido debe rechazarse", result is LicenseValidationResult.Invalid.Other)
    }

    @Test
    fun testConfiguredPremiumSecretRoundTrip() {
        assertEquals("elnenis1987", BuildConfig.LICENSE_SECRET)
        val body = "MS10100000000TEST123456"
        val sig = LicenseCrypto.computeSignature(BuildConfig.LICENSE_SECRET, body)
        val formatted = LicenseCrypto.formatCode(body + sig)
        val result =
            LicenseCrypto.validate(
                rawCode = formatted,
                secret = BuildConfig.LICENSE_SECRET,
                currentAndroidId = "any_device_id",
            )
        assertTrue(result is LicenseValidationResult.Valid)
        assertEquals(LicensePlan.MONTH_1, (result as LicenseValidationResult.Valid).plan)
    }
}
