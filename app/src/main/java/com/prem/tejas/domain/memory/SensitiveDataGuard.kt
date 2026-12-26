package com.prem.tejas.domain.memory

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic, offline sensitive-data detector guarding every personal memory write.
 *
 * Security notes:
 * - Uses multiple independent strategies (PEM/token prefixes, labeled key-value secrets,
 *   checksum-validated payment cards & Aadhaar, government ID formats, medical/legal flags).
 * - Never includes or logs matched secret substrings in returned results.
 * - Cannot guarantee 100% recall against arbitrary paraphrased secrets; uncertain sensitive
 *   disclosures return [SensitiveDataVerdict.REVIEW_REQUIRED].
 */
@Singleton
class SensitiveDataGuard @Inject constructor() {

    fun inspect(title: String, content: String): SensitiveDataCheckResult {
        val combined = "$title\n$content".trim()
        if (combined.isEmpty()) {
            return SensitiveDataCheckResult(
                verdict = SensitiveDataVerdict.INVALID_INPUT,
                reasonCode = "EMPTY_CONTENT",
                safeMessage = "Memory content cannot be empty."
            )
        }

        val normalized = combined.lowercase().replace(WHITESPACE_REGEX, " ")

        // 1. Private key blocks
        if (PRIVATE_KEY_REGEX.containsMatchIn(combined)) {
            return blocked("PRIVATE_KEY_DETECTED", "Private keys cannot be stored in memory.")
        }

        // 2. Well-known API key / bearer / JWT / cloud token formats (label-independent)
        if (API_KEY_TOKEN_REGEX.containsMatchIn(combined)) {
            return blocked("API_KEY_OR_TOKEN_DETECTED", "API keys or access tokens cannot be stored in memory.")
        }

        // 3. Labeled passwords / passphrases / secrets / recovery codes
        if (LABELED_PASSWORD_REGEX.containsMatchIn(normalized)) {
            return blocked("PASSWORD_OR_SECRET_DETECTED", "Passwords or secrets cannot be stored in memory.")
        }
        if (RECOVERY_CODE_REGEX.containsMatchIn(normalized)) {
            return blocked("RECOVERY_CODE_DETECTED", "Recovery or backup codes cannot be stored in memory.")
        }

        // 4. Labeled OTP / verification codes / PIN / CVV / CVC
        if (LABELED_OTP_REGEX.containsMatchIn(normalized)) {
            return blocked("OTP_DETECTED", "One-time or verification codes cannot be stored in memory.")
        }
        if (LABELED_CVV_REGEX.containsMatchIn(normalized)) {
            return blocked("CVV_DETECTED", "Card security codes (CVV/CVC) cannot be stored in memory.")
        }
        if (LABELED_PIN_REGEX.containsMatchIn(normalized)) {
            return blocked("PIN_DETECTED", "PIN codes cannot be stored in memory.")
        }

        // 5. Payment card numbers (13–19 digits passing Luhn checksum)
        for (match in CARD_CANDIDATE_REGEX.findAll(combined)) {
            val digits = match.value.filter { it.isDigit() }
            if (digits.length in 13..19 && passesLuhn(digits)) {
                return blocked("PAYMENT_CARD_DETECTED", "Payment card numbers cannot be stored in memory.")
            }
        }

        // 6. Government IDs: PAN (label-independent exact format)
        if (PAN_REGEX.containsMatchIn(combined)) {
            return blocked("PAN_DETECTED", "PAN numbers cannot be stored in memory.")
        }

        // 7. Indian Aadhaar: labeled 12-digit number OR unlabeled 12-digit number passing Verhoeff checksum
        if (LABELED_AADHAAR_REGEX.containsMatchIn(normalized)) {
            return blocked("AADHAAR_DETECTED", "Aadhaar numbers cannot be stored in memory.")
        }
        for (match in AADHAAR_CANDIDATE_REGEX.findAll(combined)) {
            val digits = match.value.filter { it.isDigit() }
            if (digits.length == 12 && digits[0] !in "01" && passesVerhoeff(digits)) {
                return blocked("AADHAAR_DETECTED", "Aadhaar numbers cannot be stored in memory.")
            }
        }

        // 8. Other labeled bank / government ID numbers (passport, SSN, bank account, IFSC)
        if (LABELED_BANK_OR_ID_REGEX.containsMatchIn(normalized) || IFSC_REGEX.containsMatchIn(combined)) {
            return blocked("GOV_OR_BANK_ID_DETECTED", "Bank or government ID details cannot be stored in memory.")
        }

        // 9. Sensitive medical or legal disclosures -> require explicit review
        if (MEDICAL_OR_LEGAL_REGEX.containsMatchIn(normalized)) {
            return SensitiveDataCheckResult(
                verdict = SensitiveDataVerdict.REVIEW_REQUIRED,
                reasonCode = "MEDICAL_OR_LEGAL_DISCLOSURE",
                safeMessage = "This looks like sensitive medical or legal information. Please review before saving."
            )
        }

        return SensitiveDataCheckResult(
            verdict = SensitiveDataVerdict.SAFE,
            reasonCode = "SAFE",
            safeMessage = "No sensitive patterns detected."
        )
    }

    private fun blocked(code: String, message: String) = SensitiveDataCheckResult(
        verdict = SensitiveDataVerdict.BLOCKED_SENSITIVE,
        reasonCode = code,
        safeMessage = message
    )

    internal fun passesLuhn(digits: String): Boolean {
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }

    internal fun passesVerhoeff(digits: String): Boolean {
        var c = 0
        val reversed = digits.reversed()
        for (i in reversed.indices) {
            val digit = reversed[i] - '0'
            c = VERHOEFF_D[c][VERHOEFF_P[i % 8][digit]]
        }
        return c == 0
    }

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")

        private val PRIVATE_KEY_REGEX = Regex("-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----")

        private val API_KEY_TOKEN_REGEX = Regex(
            pattern = """\b(?:sk-[A-Za-z0-9_-]{20,}|AIza[0-9A-Za-z\-_]{30,}|ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|xox[baprs]-[A-Za-z0-9-]{20,}|AKIA[0-9A-Z]{16}|eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,})\b|bearer\s+[A-Za-z0-9._\-]{16,}""",
            option = RegexOption.IGNORE_CASE
        )

        private val LABELED_PASSWORD_REGEX = Regex(
            """\b(?:password|passwd|passphrase|pwd|secret(?:\s+key)?|api[\s_-]?key|access[\s_-]?token|auth[\s_-]?token|client[\s_-]?secret)\b\s*(?:is|=|:|-)\s*\S{3,}"""
        )

        private val RECOVERY_CODE_REGEX = Regex(
            """\b(?:recovery|backup|2fa|mfa)\s+codes?\b\s*(?:is|are|=|:|-)?\s*[a-z0-9]{4,}"""
        )

        private val LABELED_OTP_REGEX = Regex(
            """\b(?:otp|one[\s-]?time[\s-]?(?:password|code)|verification[\s-]?code|security[\s-]?code)\b\s*(?:is|=|:|-)?\s*\d{4,8}\b"""
        )

        private val LABELED_CVV_REGEX = Regex(
            """\b(?:cvv2?|cvc2?|csc)\b\s*(?:is|=|:|-)?\s*\d{3,4}\b"""
        )

        private val LABELED_PIN_REGEX = Regex(
            """\b(?:atm\s+)?(?:pin|mpin|upi[\s-]?pin)\b(?:\s*(?:is|=|:|-)\s*|\s+)\d{4,8}\b"""
        )

        private val CARD_CANDIDATE_REGEX = Regex("""(?<!\d)(?:\d[ -]?){13,19}(?!\d)""")

        private val PAN_REGEX = Regex("""\b[A-Z]{5}[0-9]{4}[A-Z]\b""", RegexOption.IGNORE_CASE)

        private val LABELED_AADHAAR_REGEX = Regex(
            """\b(?:aadhaar|aadhar|uidai)\b(?:\s*(?:no|num|number|id))?\s*(?:is|=|:|-)?\s*\d{4}[\s-]?\d{4}[\s-]?\d{4}\b"""
        )

        private val AADHAAR_CANDIDATE_REGEX = Regex("""(?<!\d)\d{4}[\s-]\d{4}[\s-]\d{4}(?!\d)|(?<!\d)\d{12}(?!\d)""")

        private val LABELED_BANK_OR_ID_REGEX = Regex(
            """\b(?:bank\s+account|account\s+(?:no|num|number)|passport(?:\s+(?:no|num|number))?|ssn|social\s+security(?:\s+number)?|driving\s+licen[cs]e)\b\s*(?:is|=|:|-)?\s*[a-z0-9-]{6,20}\b"""
        )

        private val IFSC_REGEX = Regex("""\b[A-Z]{4}0[A-Z0-9]{6}\b""", RegexOption.IGNORE_CASE)

        private val MEDICAL_OR_LEGAL_REGEX = Regex(
            """\b(?:diagnosed\s+with|prescription\s+for|my\s+medical\s+(?:record|history|condition)|court\s+hearing|case\s+number\s*[:#]?\s*\w+|legal\s+dispute|blood\s+(?:group|type)\s*(?:is|:)?\s*(?:a|b|ab|o)[+-])\b"""
        )

        private val VERHOEFF_D = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
            intArrayOf(1, 2, 3, 4, 0, 6, 7, 8, 9, 5),
            intArrayOf(2, 3, 4, 0, 1, 7, 8, 9, 5, 6),
            intArrayOf(3, 4, 0, 1, 2, 8, 9, 5, 6, 7),
            intArrayOf(4, 0, 1, 2, 3, 9, 5, 6, 7, 8),
            intArrayOf(5, 9, 8, 7, 6, 0, 4, 3, 2, 1),
            intArrayOf(6, 5, 9, 8, 7, 1, 0, 4, 3, 2),
            intArrayOf(7, 6, 5, 9, 8, 2, 1, 0, 4, 3),
            intArrayOf(8, 7, 6, 5, 9, 3, 2, 1, 0, 4),
            intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0)
        )

        private val VERHOEFF_P = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
            intArrayOf(1, 5, 7, 6, 2, 8, 3, 0, 9, 4),
            intArrayOf(5, 8, 0, 3, 7, 9, 6, 1, 4, 2),
            intArrayOf(8, 9, 1, 6, 0, 4, 3, 5, 2, 7),
            intArrayOf(9, 4, 5, 3, 1, 2, 6, 8, 7, 0),
            intArrayOf(4, 2, 8, 6, 5, 7, 3, 9, 0, 1),
            intArrayOf(2, 7, 9, 3, 8, 0, 6, 4, 1, 5),
            intArrayOf(7, 0, 4, 6, 9, 1, 3, 2, 5, 8)
        )
    }
}

