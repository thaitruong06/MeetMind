package com.team7.meetmind.domain.usecase.auth

import com.team7.meetmind.domain.repository.AuthRepository

class GoogleLoginUseCase(private val repository: AuthRepository) {
    suspend operator fun invoke(idToken: String) = repository.loginWithGoogle(idToken)
}
