package com.prem.tejas.domain.model

enum class ProfileField {
    FULL_NAME,
    NICKNAME,
    PHOTO,
    DATE_OF_BIRTH,
    GENDER,
    LOCATION,
    OCCUPATION,
    ABOUT_ME,
    EMAIL,
    PHONE_NUMBER
}

data class UserProfile(
    val id: Long = SINGLE_PROFILE_ID,
    val fullName: String? = null,
    val nickname: String? = null,
    val photoPath: String? = null,
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val location: String? = null,
    val occupation: String? = null,
    val aboutMe: String? = null,
    val email: String? = null,
    val phoneNumber: String? = null,
    val aiPersonalization: AiPersonalizationPreferences = AiPersonalizationPreferences(),
    val personalInterests: PersonalInterestsProfile = PersonalInterestsProfile(),
    val careerPreferences: CareerProfilePreferences = CareerProfilePreferences(),
    val learningPreferences: LearningProfilePreferences = LearningProfilePreferences(),
    val memoryState: MemoryPrivacyState = MemoryPrivacyState(),
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    val isEmpty: Boolean
        get() = listOf(
            fullName,
            nickname,
            photoPath,
            dateOfBirth,
            gender,
            location,
            occupation,
            aboutMe,
            email,
            phoneNumber
        ).all { it.isNullOrBlank() }

    val hasAnyContent: Boolean
        get() = !isEmpty ||
            !aiPersonalization.isEmpty ||
            !personalInterests.isEmpty ||
            !careerPreferences.isEmpty ||
            !learningPreferences.isEmpty ||
            !memoryState.isEmpty

    companion object {
        const val SINGLE_PROFILE_ID: Long = 1L
    }
}

data class UserProfileDraft(
    val fullName: String = "",
    val nickname: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val location: String = "",
    val occupation: String = "",
    val aboutMe: String = "",
    val email: String = "",
    val phoneNumber: String = ""
) {
    companion object {
        fun fromProfile(profile: UserProfile?): UserProfileDraft = UserProfileDraft(
            fullName = profile?.fullName.orEmpty(),
            nickname = profile?.nickname.orEmpty(),
            dateOfBirth = profile?.dateOfBirth.orEmpty(),
            gender = profile?.gender.orEmpty(),
            location = profile?.location.orEmpty(),
            occupation = profile?.occupation.orEmpty(),
            aboutMe = profile?.aboutMe.orEmpty(),
            email = profile?.email.orEmpty(),
            phoneNumber = profile?.phoneNumber.orEmpty()
        )
    }
}

