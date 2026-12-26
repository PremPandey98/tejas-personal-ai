package com.prem.tejas.domain.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveDataGuardTest {

    private val guard = SensitiveDataGuard()

    @Test
    fun blocksPasswordsSecretsAndRecoveryCodesWithoutEchoingValues() {
        val pwd = guard.inspect("Login", "My password is SuperSecretValue123!")
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, pwd.verdict)
        assertFalse(pwd.safeMessage.contains("SuperSecretValue123"))

        val recovery = guard.inspect("2FA", "backup code: ABCD9876")
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, recovery.verdict)
        assertFalse(recovery.safeMessage.contains("ABCD9876"))
    }

    @Test
    fun blocksOtpPinAndCvv() {
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Bank", "OTP is 482910").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Card", "ATM PIN: 7419").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Card", "CVV 832").verdict)
    }

    @Test
    fun blocksApiKeysTokensAndPrivateKeys() {
        assertEquals(
            SensitiveDataVerdict.BLOCKED_SENSITIVE,
            guard.inspect("Key", "sk-abcdefghijklmnopqrstuvwxyz1234").verdict
        )
        assertEquals(
            SensitiveDataVerdict.BLOCKED_SENSITIVE,
            guard.inspect("Token", "ghp_1234567890abcdefghijklmnopqrstuvwxyz").verdict
        )
        assertEquals(
            SensitiveDataVerdict.BLOCKED_SENSITIVE,
            guard.inspect("SSH", "-----BEGIN RSA PRIVATE KEY-----\nabc").verdict
        )
    }

    @Test
    fun validatesCardLuhnChecksumToAvoidFalsePositives() {
        // Valid Luhn test card (4111-1111-1111-1111)
        assertEquals(
            SensitiveDataVerdict.BLOCKED_SENSITIVE,
            guard.inspect("Card", "4111 1111 1111 1111").verdict
        )
        // Invalid Luhn 16-digit non-card number should not be blocked as card
        assertEquals(
            SensitiveDataVerdict.SAFE,
            guard.inspect("Build ID", "4111 1111 1111 1112").verdict
        )
    }

    @Test
    fun blocksPanAadhaarAndBankOrPassportIds() {
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Tax", "ABCDE1234F").verdict)
        assertEquals(
            SensitiveDataVerdict.BLOCKED_SENSITIVE,
            guard.inspect("ID", "Aadhaar number 2345 6789 0123").verdict
        )
        assertEquals(
            SensitiveDataVerdict.BLOCKED_SENSITIVE,
            guard.inspect("Travel", "Passport number Z9876543").verdict
        )
        assertEquals(
            SensitiveDataVerdict.BLOCKED_SENSITIVE,
            guard.inspect("Bank", "IFSC SBIN0001234").verdict
        )
    }

    @Test
    fun marksMedicalAndLegalDisclosuresForReview() {
        assertEquals(
            SensitiveDataVerdict.REVIEW_REQUIRED,
            guard.inspect("Health", "I was diagnosed with asthma last year").verdict
        )
        assertEquals(
            SensitiveDataVerdict.REVIEW_REQUIRED,
            guard.inspect("Legal", "My court hearing is next Tuesday").verdict
        )
    }

    @Test
    fun allowsOrdinaryNumbersProjectNamesAndTechnicalNotes() {
        assertTrue(guard.inspect("Project", "Working on TEJAS Android offline AI assistant").isSafe)
        assertTrue(guard.inspect("Context", "Using Qwen2.5-1.5B with 2048 context and 512 output tokens").isSafe)
        assertTrue(guard.inspect("Physics", "Gravity acceleration is approximately 9.8 m/s^2").isSafe)
        assertTrue(guard.inspect("Pref", "Prefers concise Kotlin code examples").isSafe)
    }

    @Test
    fun blocksLowercaseAndMixedCasePanAndIfsc() {
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Tax", "abcde1234f").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Tax", "AbCdE1234f").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Bank", "ifsc sbin0001234").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Bank", "HdFc0004321").verdict)
    }

    @Test
    fun blocksNaturalLanguagePinPhrasesWithoutSeparators() {
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Bank", "My UPI PIN 1234").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Card", "ATM PIN 5678").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Lock", "PIN 1234").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Lock", "My PIN is 1234").verdict)
        assertEquals(SensitiveDataVerdict.BLOCKED_SENSITIVE, guard.inspect("Lock", "PIN:1234").verdict)
        assertFalse(guard.inspect("Bank", "My UPI PIN 1234").safeMessage.contains("1234"))
    }
}

