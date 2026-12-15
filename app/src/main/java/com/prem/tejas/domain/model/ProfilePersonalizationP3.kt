package com.prem.tejas.domain.model

enum class ProfileEntryCategory(
    val section: ProfileEntrySection,
    val label: String,
    val singularLabel: String
) {
    // 1. Personal Interests & Hobbies
    INTEREST_HOBBY(
        section = ProfileEntrySection.INTERESTS,
        label = "Interests & Hobbies",
        singularLabel = "Interest or hobby"
    ),
    FAVORITE_TOPIC(
        section = ProfileEntrySection.INTERESTS,
        label = "Favorite Topics",
        singularLabel = "Favorite topic"
    ),
    ENJOYED_ACTIVITY(
        section = ProfileEntrySection.INTERESTS,
        label = "Activities You Enjoy",
        singularLabel = "Activity"
    ),
    ADDITIONAL_INTEREST(
        section = ProfileEntrySection.INTERESTS,
        label = "Additional Personal Interests",
        singularLabel = "Additional interest"
    ),

    // 2. Career & Professional Preferences
    PROFESSIONAL_SKILL(
        section = ProfileEntrySection.CAREER,
        label = "Professional Skills",
        singularLabel = "Skill"
    ),
    EXPERTISE_AREA(
        section = ProfileEntrySection.CAREER,
        label = "Areas of Expertise",
        singularLabel = "Area of expertise"
    ),
    CAREER_INTEREST(
        section = ProfileEntrySection.CAREER,
        label = "Career Interests",
        singularLabel = "Career interest"
    ),
    DESIRED_ROLE(
        section = ProfileEntrySection.CAREER,
        label = "Desired Professional Roles",
        singularLabel = "Desired role"
    ),
    PREFERRED_INDUSTRY(
        section = ProfileEntrySection.CAREER,
        label = "Preferred Industries",
        singularLabel = "Preferred industry"
    ),

    // 3. Learning Preferences
    LEARNING_SUBJECT(
        section = ProfileEntrySection.LEARNING,
        label = "Subjects to Learn",
        singularLabel = "Subject"
    ),
    CURRENT_STUDY_TOPIC(
        section = ProfileEntrySection.LEARNING,
        label = "Currently Studying",
        singularLabel = "Topic"
    ),
    ADDITIONAL_LEARNING_INTEREST(
        section = ProfileEntrySection.LEARNING,
        label = "Additional Learning Interests",
        singularLabel = "Learning interest"
    )
}

enum class ProfileEntrySection {
    INTERESTS,
    CAREER,
    LEARNING
}

enum class LearningMethod(
    val label: String,
    val description: String
) {
    READING(
        label = "Reading",
        description = "Articles, books, and written guides"
    ),
    PRACTICAL_EXERCISES(
        label = "Practical Exercises",
        description = "Hands-on practice and problem solving"
    ),
    VIDEO_TUTORIALS(
        label = "Video Tutorials",
        description = "Visual walkthroughs and demonstrations"
    ),
    STEP_BY_STEP_GUIDANCE(
        label = "Step-by-Step Guidance",
        description = "Structured, guided progression"
    ),
    PROJECT_BASED_LEARNING(
        label = "Project-Based Learning",
        description = "Learning by building real projects"
    )
}

data class ProfileEntry(
    val id: Long = 0L,
    val category: ProfileEntryCategory,
    val value: String,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

data class PersonalInterestsProfile(
    val entries: List<ProfileEntry> = emptyList()
) {
    fun entriesFor(category: ProfileEntryCategory): List<ProfileEntry> =
        entries.filter { it.category == category }

    val isEmpty: Boolean get() = entries.isEmpty()
}

data class CareerProfilePreferences(
    val currentProfession: String? = null,
    val careerDirection: String? = null,
    val entries: List<ProfileEntry> = emptyList()
) {
    fun entriesFor(category: ProfileEntryCategory): List<ProfileEntry> =
        entries.filter { it.category == category }

    val isEmpty: Boolean
        get() = currentProfession.isNullOrBlank() &&
            careerDirection.isNullOrBlank() &&
            entries.isEmpty()
}

data class LearningProfilePreferences(
    val entries: List<ProfileEntry> = emptyList(),
    val preferredMethods: Set<LearningMethod> = emptySet()
) {
    fun entriesFor(category: ProfileEntryCategory): List<ProfileEntry> =
        entries.filter { it.category == category }

    val isEmpty: Boolean
        get() = entries.isEmpty() && preferredMethods.isEmpty()
}

