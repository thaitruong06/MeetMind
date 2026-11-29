package com.team7.meetmind.domain.usecase.auth

import com.team7.meetmind.domain.error.AuthException
import com.team7.meetmind.domain.repository.AuthRepository
import java.text.Normalizer

class RegisterUseCase(private val authRepository: AuthRepository) {
    suspend operator fun invoke(
        name: String,
        email: String,
        password: String,
        confirmPassword: String
    ): Result<Unit> {
        val normalizedName = Normalizer.normalize(name.trim(), Normalizer.Form.NFC)
        val error: AuthException? = when {
            normalizedName.isBlank() -> AuthException.EmptyName()
            normalizedName.length !in 2..60 -> AuthException.InvalidNameLength()
            !AuthValidation.isValidEmail(email) -> AuthException.InvalidEmail()
            !PasswordPolicy.assess(password, email).isValid ->
                AuthException.PasswordPolicyViolation(PasswordPolicy.assess(password, email).violations)
            password != confirmPassword -> AuthException.PasswordMismatch()
            else -> null
        }
        if (error != null) return Result.failure(error)
        return authRepository.register(normalizedName, email.trim(), password)
    }
}
