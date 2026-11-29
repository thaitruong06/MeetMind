package com.team7.meetmind.domain.usecase.auth

enum class PasswordViolation { TOO_SHORT, TOO_LONG, MISSING_UPPERCASE, MISSING_LOWERCASE, MISSING_DIGIT, MISSING_SPECIAL, CONTAINS_EMAIL_PREFIX, COMMON_PASSWORD }

data class PasswordAssessment(val violations: Set<PasswordViolation>) {
    val isValid: Boolean get() = violations.isEmpty()
    val strength: Int get() = when {
        violations.isEmpty() -> 2
        violations.size <= 2 && violations.none { it == PasswordViolation.TOO_SHORT || it == PasswordViolation.TOO_LONG || it == PasswordViolation.COMMON_PASSWORD || it == PasswordViolation.CONTAINS_EMAIL_PREFIX } -> 1
        else -> 0
    }
}

object PasswordPolicy {
    private val commonPasswords = setOf("password", "password123", "12345678", "qwerty123", "letmein", "welcome123", "admin123", "iloveyou")

    fun assess(password: String, email: String? = null): PasswordAssessment {
        val violations = linkedSetOf<PasswordViolation>()
        if (password.length < 8) violations += PasswordViolation.TOO_SHORT
        if (password.length > 64) violations += PasswordViolation.TOO_LONG
        if (password.none(Char::isUpperCase)) violations += PasswordViolation.MISSING_UPPERCASE
        if (password.none(Char::isLowerCase)) violations += PasswordViolation.MISSING_LOWERCASE
        if (password.none(Char::isDigit)) violations += PasswordViolation.MISSING_DIGIT
        if (password.none { !it.isLetterOrDigit() && !it.isWhitespace() }) violations += PasswordViolation.MISSING_SPECIAL
        val prefix = email?.substringBefore('@')?.trim().orEmpty()
        if (prefix.isNotEmpty() && password.contains(prefix, ignoreCase = true)) violations += PasswordViolation.CONTAINS_EMAIL_PREFIX
        if (password.lowercase() in commonPasswords) violations += PasswordViolation.COMMON_PASSWORD
        return PasswordAssessment(violations)
    }
}
