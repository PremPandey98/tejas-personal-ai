package com.prem.tejas.domain.validation

import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.PreferredLanguageCatalog
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.UserProfileDraft
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

data class ProfileValidationResult(
    val normalizedDraft: NormalizedProfileFields,
    val errors: Map<ProfileField, String>
) {
    val isValid: Boolean get() = errors.isEmpty()
}

data class NormalizedProfileFields(
    val fullName: String?,
    val nickname: String?,
    val dateOfBirth: String?,
    val gender: String?,
    val location: String?,
    val occupation: String?,
    val aboutMe: String?,
    val email: String?,
    val phoneNumber: String?
)

/**
 * Pure validation rules for TEJAS Personal Profile P1 fields.
 * All fields may remain empty; non-empty values are trimmed and checked for format/length.
 */
object ProfileValidator {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val PHONE_ALLOWED_REGEX = Regex("^[+0-9()\\s-]+$")
    private val STRICT_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)

    fun validate(
        draft: UserProfileDraft,
        today: LocalDate = LocalDate.now()
    ): ProfileValidationResult {
        val fullName = draft.fullName.trim().ifEmpty { null }
        val nickname = draft.nickname.trim().ifEmpty { null }
        val dateOfBirth = draft.dateOfBirth.trim().ifEmpty { null }
        val gender = draft.gender.trim().ifEmpty { null }
        val location = draft.location.trim().ifEmpty { null }
        val occupation = draft.occupation.trim().ifEmpty { null }
        val aboutMe = draft.aboutMe.trim().ifEmpty { null }
        val email = draft.email.trim().ifEmpty { null }
        val phoneNumber = draft.phoneNumber.trim().ifEmpty { null }

        val errors = mutableMapOf<ProfileField, String>()

        if (fullName != null && fullName.length > 80) {
            errors[ProfileField.FULL_NAME] = "Full name must be 80 characters or fewer"
        }
        if (nickname != null && nickname.length > 40) {
            errors[ProfileField.NICKNAME] = "Nickname must be 40 characters or fewer"
        }
        if (gender != null && gender.length > 40) {
            errors[ProfileField.GENDER] = "Gender must be 40 characters or fewer"
        }
        if (location != null && location.length > 80) {
            errors[ProfileField.LOCATION] = "Location must be 80 characters or fewer"
        }
        if (occupation != null && occupation.length > 80) {
            errors[ProfileField.OCCUPATION] = "Occupation must be 80 characters or fewer"
        }
        if (aboutMe != null && aboutMe.length > 500) {
            errors[ProfileField.ABOUT_ME] = "About me must be 500 characters or fewer"
        }

        if (dateOfBirth != null) {
            val parsed = runCatching { LocalDate.parse(dateOfBirth, STRICT_DATE_FORMATTER) }.getOrNull()
            when {
                parsed == null -> errors[ProfileField.DATE_OF_BIRTH] = "Use YYYY-MM-DD date format"
                parsed.isAfter(today) -> errors[ProfileField.DATE_OF_BIRTH] = "Date of birth cannot be in the future"
            }
        }

        if (email != null && !EMAIL_REGEX.matches(email)) {
            errors[ProfileField.EMAIL] = "Enter a valid email address"
        }

        if (phoneNumber != null) {
            val digitCount = phoneNumber.count { it.isDigit() }
            if (!PHONE_ALLOWED_REGEX.matches(phoneNumber) || digitCount !in 7..15) {
                errors[ProfileField.PHONE_NUMBER] = "Enter a valid phone number (7–15 digits)"
            }
        }

        return ProfileValidationResult(
            normalizedDraft = NormalizedProfileFields(
                fullName = fullName,
                nickname = nickname,
                dateOfBirth = dateOfBirth,
                gender = gender,
                location = location,
                occupation = occupation,
                aboutMe = aboutMe,
                email = email,
                phoneNumber = phoneNumber
            ),
            errors = errors
        )
    }

    fun validateAiPersonalization(
        preferences: AiPersonalizationPreferences
    ): Result<AiPersonalizationPreferences> {
        val rawLang = preferences.preferredLanguageCode?.trim()?.ifEmpty { null }
        val canonicalLang = if (rawLang != null) {
            PreferredLanguageCatalog.findByCode(rawLang)?.code
                ?: return Result.failure(
                    IllegalArgumentException("Unsupported language selection: $rawLang")
                )
        } else {
            null
        }
        return Result.success(
            preferences.copy(preferredLanguageCode = canonicalLang)
        )
    }

    private val WHITESPACE_COLLAPSE_REGEX = Regex("\\s+")

    fun normalizeEntryValue(rawValue: String): String =
        rawValue.trim().replace(WHITESPACE_COLLAPSE_REGEX, " ")

    fun normalizeEntryKey(value: String): String =
        normalizeEntryValue(value).lowercase()

    fun validateEntryValue(
        rawValue: String,
        category: ProfileEntryCategory
    ): Result<String> {
        val cleaned = normalizeEntryValue(rawValue)
        if (cleaned.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("${category.singularLabel} cannot be empty")
            )
        }
        if (cleaned.length > 80) {
            return Result.failure(
                IllegalArgumentException("${category.singularLabel} must be 80 characters or fewer")
            )
        }
        return Result.success(cleaned)
    }

    fun validateCareerOverview(
        currentProfession: String?,
        careerDirection: String?
    ): Result<Pair<String?, String?>> {
        val profession = currentProfession?.trim()?.ifEmpty { null }
        val direction = careerDirection?.trim()?.ifEmpty { null }
        if (profession != null && profession.length > 80) {
            return Result.failure(
                IllegalArgumentException("Current profession must be 80 characters or fewer")
            )
        }
        if (direction != null && direction.length > 300) {
            return Result.failure(
                IllegalArgumentException("Career direction must be 300 characters or fewer")
            )
        }
        return Result.success(profession to direction)
    }

    fun validateMemoryItem(
        title: String,
        content: String
    ): Result<Pair<String, String>> {
        val cleanedTitle = normalizeEntryValue(title)
        val cleanedContent = content.trim()
        if (cleanedTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Memory title cannot be empty"))
        }
        if (cleanedTitle.length > 80) {
            return Result.failure(IllegalArgumentException("Memory title must be 80 characters or fewer"))
        }
        if (cleanedContent.isEmpty()) {
            return Result.failure(IllegalArgumentException("Memory details cannot be empty"))
        }
        if (cleanedContent.length > 300) {
            return Result.failure(IllegalArgumentException("Memory details must be 300 characters or fewer"))
        }
        return Result.success(cleanedTitle to cleanedContent)
    }
}

