package com.juandiego.tactica.domain.usecase

import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.User
import com.juandiego.tactica.domain.repository.AuthRepository
import com.juandiego.tactica.domain.repository.TeamRepository
import javax.inject.Inject

private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

private fun cleanEmail(email: String): String {
    val clean = email.trim().lowercase()
    if (!EMAIL_REGEX.matches(clean)) throw DomainException("Escribe un correo electrónico válido.")
    return clean
}

private fun checkPassword(password: String) {
    if (password.length < 6) throw DomainException("La contraseña debe tener al menos 6 caracteres.")
}

class LoginUseCase @Inject constructor(private val auth: AuthRepository) {
    suspend operator fun invoke(email: String, password: String): User {
        val clean = cleanEmail(email)
        checkPassword(password)
        return auth.login(clean, password)
    }
}

class RegisterUseCase @Inject constructor(private val auth: AuthRepository) {
    suspend operator fun invoke(name: String, email: String, password: String): User {
        val clean = cleanEmail(email)
        checkPassword(password)
        return auth.register(name.trim().ifEmpty { "Entrenador" }, clean, password)
    }
}

class ResetPasswordUseCase @Inject constructor(private val auth: AuthRepository) {
    suspend operator fun invoke(email: String): String {
        val clean = runCatching { cleanEmail(email) }.getOrElse {
            throw DomainException("Escribe tu correo arriba y vuelve a tocar \"¿Olvidaste tu contraseña?\".")
        }
        auth.sendPasswordReset(clean)
        return clean
    }
}

class LogoutUseCase @Inject constructor(private val auth: AuthRepository) {
    operator fun invoke() = auth.logout()
}

/**
 * Elimina la cuenta: confirma la contraseña, borra todos los datos del usuario
 * (equipos, partidos, directorio) y por último la cuenta de autenticación.
 */
class DeleteAccountUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val teams: TeamRepository,
) {
    suspend operator fun invoke(password: String) {
        val user = auth.currentUser.value ?: throw DomainException("No hay una sesión iniciada.")
        if (password.isBlank()) throw DomainException("Escribe tu contraseña para confirmar.")
        auth.reauthenticate(password)
        teams.deleteAllUserData(user)
        auth.deleteAuthAccount()
    }
}
