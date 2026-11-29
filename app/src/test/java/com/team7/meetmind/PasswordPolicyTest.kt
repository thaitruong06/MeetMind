package com.team7.meetmind

import com.team7.meetmind.domain.usecase.auth.PasswordPolicy
import com.team7.meetmind.domain.usecase.auth.PasswordViolation
import org.junit.Assert.*
import org.junit.Test

class PasswordPolicyTest {
    @Test fun weakPasswordReportsMissingRules() {
        val result = PasswordPolicy.assess("abc")
        assertFalse(result.isValid)
        assertTrue(result.violations.containsAll(setOf(PasswordViolation.TOO_SHORT, PasswordViolation.MISSING_UPPERCASE, PasswordViolation.MISSING_DIGIT, PasswordViolation.MISSING_SPECIAL)))
    }

    @Test fun compliantPasswordPasses() {
        assertTrue(PasswordPolicy.assess("MeetMind#42", "person@example.com").isValid)
    }

    @Test fun emailPrefixIsRejectedCaseInsensitively() {
        val result = PasswordPolicy.assess("Person#42A", "person@example.com")
        assertTrue(PasswordViolation.CONTAINS_EMAIL_PREFIX in result.violations)
    }
}
