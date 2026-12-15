package com.prem.tejas.domain.validation

import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.UserProfileDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProfileValidatorTest {

    @Test
    fun `empty draft is valid and normalizes blanks to null`() {
        val result = ProfileValidator.validate(UserProfileDraft(fullName = "   ", email = " "))
        assertTrue(result.isValid)
        assertNull(result.normalizedDraft.fullName)
        assertNull(result.normalizedDraft.email)
    }

    @Test
    fun `valid full profile draft trims and accepts optional fields`() {
        val draft = UserProfileDraft(
            fullName = "  Alex Rivera  ",
            nickname = "  Al ",
            dateOfBirth = "1995-04-12",
            gender = "",
            location = "  Bengaluru ",
            occupation = "Engineer",
            aboutMe = "Building offline tools.",
            email = "alex@example.com",
            phoneNumber = "+91 98765-43210"
        )
        val result = ProfileValidator.validate(draft, today = LocalDate.of(2026, 12, 12))
        assertTrue(result.isValid)
        assertEquals("Alex Rivera", result.normalizedDraft.fullName)
        assertEquals("Al", result.normalizedDraft.nickname)
        assertNull(result.normalizedDraft.gender)
        assertEquals("alex@example.com", result.normalizedDraft.email)
    }

    @Test
    fun `invalid email phone and future date of birth produce field errors`() {
        val draft = UserProfileDraft(
            dateOfBirth = "2030-01-01",
            email = "not-an-email",
            phoneNumber = "123"
        )
        val result = ProfileValidator.validate(draft, today = LocalDate.of(2026, 12, 12))
        assertFalse(result.isValid)
        assertTrue(result.errors.containsKey(ProfileField.DATE_OF_BIRTH))
        assertTrue(result.errors.containsKey(ProfileField.EMAIL))
        assertTrue(result.errors.containsKey(ProfileField.PHONE_NUMBER))
    }

    @Test
    fun `malformed date of birth produces error`() {
        val result = ProfileValidator.validate(
            UserProfileDraft(dateOfBirth = "2024-02-30"),
            today = LocalDate.of(2026, 12, 12)
        )
        assertFalse(result.isValid)
        assertTrue(result.errors.containsKey(ProfileField.DATE_OF_BIRTH))
    }

    @Test
    fun `ai personalization validation accepts supported language and rejects unsupported`() {
        val valid = ProfileValidator.validateAiPersonalization(
            AiPersonalizationPreferences(
                preferredLanguageCode = " HI-LATN ",
                communicationStyle = CommunicationStyle.DIRECT
            )
        )
        assertTrue(valid.isSuccess)
        assertEquals("hi-Latn", valid.getOrThrow().preferredLanguageCode)

        val blank = ProfileValidator.validateAiPersonalization(
            AiPersonalizationPreferences(preferredLanguageCode = "   ")
        )
        assertTrue(blank.isSuccess)
        assertNull(blank.getOrThrow().preferredLanguageCode)

        val invalid = ProfileValidator.validateAiPersonalization(
            AiPersonalizationPreferences(preferredLanguageCode = "xx-invalid")
        )
        assertTrue(invalid.isFailure)
    }

    @Test
    fun `p3 entry and career overview validation enforce trimming and bounds`() {
        val cleaned = ProfileValidator.validateEntryValue(
            "  Android   Architecture  ",
            ProfileEntryCategory.PROFESSIONAL_SKILL
        ).getOrThrow()
        assertEquals("Android Architecture", cleaned)
        assertEquals("android architecture", ProfileValidator.normalizeEntryKey(cleaned))

        assertTrue(
            ProfileValidator.validateEntryValue("   ", ProfileEntryCategory.INTEREST_HOBBY).isFailure
        )
        assertTrue(
            ProfileValidator.validateEntryValue("a".repeat(81), ProfileEntryCategory.INTEREST_HOBBY).isFailure
        )

        val (prof, dir) = ProfileValidator.validateCareerOverview("  Staff Engineer ", "  ").getOrThrow()
        assertEquals("Staff Engineer", prof)
        assertNull(dir)
        assertTrue(ProfileValidator.validateCareerOverview(null, "a".repeat(301)).isFailure)
    }

    @Test
    fun `p4 memory item validation trims and enforces required bounds`() {
        val (title, content) = ProfileValidator.validateMemoryItem(
            "  Preferred   Editor  ",
            "  Uses dark mode and Vim keybindings.  "
        ).getOrThrow()
        assertEquals("Preferred Editor", title)
        assertEquals("Uses dark mode and Vim keybindings.", content)

        assertTrue(ProfileValidator.validateMemoryItem("   ", "Valid content").isFailure)
        assertTrue(ProfileValidator.validateMemoryItem("Valid title", "   ").isFailure)
        assertTrue(ProfileValidator.validateMemoryItem("a".repeat(81), "Valid").isFailure)
        assertTrue(ProfileValidator.validateMemoryItem("Valid", "a".repeat(301)).isFailure)
    }
}

