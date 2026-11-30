package com.telefam.company.app

import com.telefam.company.app.engine.TelefamNativeBridge
import com.telefam.company.app.ui.auth.TelefamAuthUiState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.charset.StandardCharsets

class TelefamCoreEngineTest {

    @Test
    fun cooldownSchedule_matchesExactEscalation() {
        assertEquals(60, TelefamNativeBridge.cooldownSecondsForSendCount(1))
        assertEquals(60, TelefamNativeBridge.cooldownSecondsForSendCount(2))
        assertEquals(60, TelefamNativeBridge.cooldownSecondsForSendCount(3))
        assertEquals(900, TelefamNativeBridge.cooldownSecondsForSendCount(4))
        assertEquals(3600, TelefamNativeBridge.cooldownSecondsForSendCount(5))
        assertEquals(86400, TelefamNativeBridge.cooldownSecondsForSendCount(6))
    }

    @Test
    fun aesGcmSealOpen_roundtripsAndRejectsWrongAad() {
        val key = ByteArray(32) { it.toByte() }
        val plain = "telefam-session-secret".toByteArray(StandardCharsets.UTF_8)
        val aad = "com.telefam.company.app".toByteArray(StandardCharsets.UTF_8)

        val sealed = TelefamNativeBridge.sealAtRest(key, plain, aad)
        assertNotNull(sealed)

        val opened = TelefamNativeBridge.openAtRest(key, sealed!!, aad)
        assertArrayEquals(plain, opened)

        val tampered = TelefamNativeBridge.openAtRest(key, sealed, "wrong-aad".toByteArray(StandardCharsets.UTF_8))
        assertNull(tampered)
    }

    @Test
    fun deviceFingerprint_isDeterministicAnd64HexChars() {
        val key = ByteArray(32) { 7 }
        val fp1 = TelefamNativeBridge.computeDeviceFingerprint(
            key, "Pixel", "Pixel 9", "Google", "tensor", "board1", "imei_hash", "aid_hash"
        )
        val fp2 = TelefamNativeBridge.computeDeviceFingerprint(
            key, " pixel ", "PIXEL 9", "google", "TENSOR", "BOARD1", "IMEI_HASH", "AID_HASH"
        )
        assertEquals(64, fp1.length)
        assertEquals(fp1, fp2)
    }

    @Test
    fun uiState_formatsCooldownTimersProperly() {
        assertEquals("01:00", TelefamAuthUiState(cooldownRemainingSec = 60L).formattedCooldown)
        assertEquals("15:00", TelefamAuthUiState(cooldownRemainingSec = 900L).formattedCooldown)
        assertEquals("01:00:00", TelefamAuthUiState(cooldownRemainingSec = 3600L).formattedCooldown)
        assertEquals("24:00:00", TelefamAuthUiState(cooldownRemainingSec = 86400L).formattedCooldown)
    }

    @Test
    fun ageGate_allows13AndAboveOnly() {
        org.junit.Assert.assertFalse(TelefamNativeBridge.validateAge13Plus(2014, 1, 1, 2026, 11, 29))
        org.junit.Assert.assertFalse(TelefamNativeBridge.validateAge13Plus(2013, 11, 30, 2026, 11, 29))
        org.junit.Assert.assertTrue(TelefamNativeBridge.validateAge13Plus(2013, 11, 29, 2026, 11, 29))
        org.junit.Assert.assertTrue(TelefamNativeBridge.validateAge13Plus(2005, 5, 10, 2026, 11, 29))
    }

    @Test
    fun countryPhoneValidation_validatesPerCountryFormat() {
        val ke = com.telefam.company.app.security.TelefamCountryDirectory.countries.first { it.isoCode == "KE" }
        val us = com.telefam.company.app.security.TelefamCountryDirectory.countries.first { it.isoCode == "US" }
        org.junit.Assert.assertTrue(com.telefam.company.app.security.TelefamCountryDirectory.isValidPhoneForCountry("0712345678", ke))
        org.junit.Assert.assertFalse(com.telefam.company.app.security.TelefamCountryDirectory.isValidPhoneForCountry("12345", ke))
        org.junit.Assert.assertTrue(com.telefam.company.app.security.TelefamCountryDirectory.isValidPhoneForCountry("4155552671", us))
    }

    @Test
    fun uploadFingerprint_isDeterministic64Hex() {
        val bytes = byteArrayOf(1, 2, 3, 4, 5)
        val fp1 = TelefamNativeBridge.fingerprintUpload(bytes, "image/jpeg")
        val fp2 = TelefamNativeBridge.fingerprintUpload(bytes, "image/jpeg")
        assertEquals(64, fp1.length)
        assertEquals(fp1, fp2)
    }

    @Test
    fun contactIdentifierHashing_normalizesPhonesAndEmailsDeterministically() {
        val phone1 = TelefamNativeBridge.hashContactIdentifier("+254 712-345-678")
        val phone2 = TelefamNativeBridge.hashContactIdentifier("254712345678")
        val email1 = TelefamNativeBridge.hashContactIdentifier("  User@Telefam.Company ")
        val email2 = TelefamNativeBridge.hashContactIdentifier("user@telefam.company")
        assertEquals(64, phone1.length)
        assertEquals(phone1, phone2)
        assertEquals(64, email1.length)
        assertEquals(email1, email2)
    }

    @Test
    fun contactsModels_parseRelationshipStatesAndInitials() {
        assertEquals(
            com.telefam.company.app.data.repository.RelationshipState.FRIENDS,
            com.telefam.company.app.data.repository.RelationshipState.fromWire("friends")
        )
        assertEquals(
            com.telefam.company.app.data.repository.RelationshipState.FOLLOW_BACK,
            com.telefam.company.app.data.repository.RelationshipState.fromWire("FOLLOW_BACK")
        )
        assertEquals(
            com.telefam.company.app.data.repository.RelationshipState.FOLLOWING,
            com.telefam.company.app.data.repository.RelationshipState.fromWire("FOLLOWING")
        )
        assertEquals(
            com.telefam.company.app.data.repository.RelationshipState.NONE,
            com.telefam.company.app.data.repository.RelationshipState.fromWire("unknown")
        )

        val userTwoWords = com.telefam.company.app.data.repository.DiscoverUser(
            userId = "1",
            displayName = "Lavoo Maxine",
            username = "lavoomaxine",
            country = "Kenya",
            relationshipState = com.telefam.company.app.data.repository.RelationshipState.FRIENDS
        )
        val userOneWord = userTwoWords.copy(displayName = "Colloh1207")
        assertEquals("LM", userTwoWords.initials)
        assertEquals("CO", userOneWord.initials)
    }

    @Test
    fun ownerProfile_formatsCompactFollowerCountsCleanly() {
        assertEquals("0", com.telefam.company.app.ui.auth.formatCompactCount(0))
        assertEquals("768", com.telefam.company.app.ui.auth.formatCompactCount(768))
        assertEquals("1.2K", com.telefam.company.app.ui.auth.formatCompactCount(1200))
        assertEquals("2K", com.telefam.company.app.ui.auth.formatCompactCount(2000))
        assertEquals("1.5M", com.telefam.company.app.ui.auth.formatCompactCount(1_500_000))
    }

    @Test
    fun reusableMediaSanitizer_enforcesUploadKindBounds() {
        assertEquals(512, com.telefam.company.app.security.MediaUploadKind.AVATAR.maxOutputDim)
        assertEquals(1440, com.telefam.company.app.security.MediaUploadKind.BACKGROUND.maxOutputDim)
        assertEquals(1440, com.telefam.company.app.security.MediaUploadKind.POST.maxOutputDim)
        assertEquals(2 * 1024 * 1024, com.telefam.company.app.security.MediaUploadKind.POST.maxOutputBytes)
    }

    @Test
    fun otherUserProfile_privateNicknameOverridesDisplayWithoutMutatingFullName() {
        val base = com.telefam.company.app.data.repository.OtherUserProfile(
            userId = "11111111-1111-1111-1111-111111111111",
            fullName = "Jane Beauty",
            username = "jane_beauty",
            privateNickname = ""
        )
        assertEquals("Jane Beauty", base.visibleDisplayName)
        assertEquals("JB", base.initials)

        val nicknamed = base.copy(privateNickname = "Bestie")
        assertEquals("Bestie", nicknamed.visibleDisplayName)
        assertEquals("Jane Beauty", nicknamed.fullName)
    }

    @Test
    fun reportReason_mapsExactBackendWireCodes() {
        assertEquals("spam", com.telefam.company.app.ui.auth.ReportReason.SPAM.wire)
        assertEquals("harassment", com.telefam.company.app.ui.auth.ReportReason.HARASSMENT.wire)
        assertEquals("impersonation", com.telefam.company.app.ui.auth.ReportReason.IMPERSONATION.wire)
        assertEquals("inappropriate", com.telefam.company.app.ui.auth.ReportReason.INAPPROPRIATE.wire)
        assertEquals("other", com.telefam.company.app.ui.auth.ReportReason.OTHER.wire)
    }

    @Test
    fun encryptedVault_rejectsPathTraversalAndIllegalNames() {
        assertEquals(
            "telefam_vault.enc",
            com.telefam.company.app.security.TelefamEncryptedVault.requireSafeVaultFileName("telefam_vault.enc")
        )
        val badNames = listOf(
            "../secret.enc",
            "../../etc/passwd",
            "/data/local/tmp/x",
            "sub\\file.enc",
            ".hidden",
            "bad\u0000name.enc",
            ""
        )
        for (bad in badNames) {
            var threw = false
            try {
                com.telefam.company.app.security.TelefamEncryptedVault.requireSafeVaultFileName(bad)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            org.junit.Assert.assertTrue("Expected rejection for: $bad", threw)
        }
    }

    @Test
    fun countryDirectory_providesDrawnBandMetadataWithoutEmojis() {
        for (spec in com.telefam.company.app.security.TelefamCountryDirectory.countries) {
            org.junit.Assert.assertEquals(3, spec.bandColors.size)
            org.junit.Assert.assertTrue(spec.dialCode.startsWith("+"))
        }
    }

    @Test
    fun privacySettings_mapsAnyoneAndNoOneCleanly() {
        org.junit.Assert.assertEquals(
            com.telefam.company.app.data.repository.PrivacyOptionScope.NO_ONE,
            com.telefam.company.app.data.repository.PrivacyOptionScope.fromWire("no_one")
        )
        org.junit.Assert.assertEquals(
            com.telefam.company.app.data.repository.PrivacyOptionScope.ANYONE,
            com.telefam.company.app.data.repository.PrivacyOptionScope.fromWire("anyone")
        )

        val settings = com.telefam.company.app.data.repository.TelefamPrivacySettings(
            whoCanScreenshot = com.telefam.company.app.data.repository.PrivacyOptionScope.NO_ONE,
            readReceipt = false,
            messageRequest = false,
            allowCalls = com.telefam.company.app.data.repository.PrivacyOptionScope.NO_ONE
        )
        val roundtrip = com.telefam.company.app.data.repository.TelefamPrivacySettings.fromDto(settings.toDto())
        assertEquals(settings, roundtrip)
    }

    @Test
    fun chatThemeCatalog_providesAll9ThemesForDarkAndLight() {
        val allThemes = com.telefam.company.app.data.repository.TelefamChatThemeId.entries
        assertEquals(9, allThemes.size)
        for (themeId in allThemes) {
            val dark = com.telefam.company.app.ui.auth.TelefamChatThemeCatalog.paletteFor(themeId, isDark = true)
            val light = com.telefam.company.app.ui.auth.TelefamChatThemeCatalog.paletteFor(themeId, isDark = false)
            org.junit.Assert.assertNotEquals(dark.bgTop, light.bgTop)
            assertEquals(
                themeId,
                com.telefam.company.app.data.repository.TelefamChatThemeId.fromWire(themeId.wire)
            )
        }
    }
}
