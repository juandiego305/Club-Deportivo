package com.juandiego.tactica.ui.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.User
import com.juandiego.tactica.domain.repository.AuthRepository
import com.juandiego.tactica.domain.usecase.LoginUseCase
import com.juandiego.tactica.domain.usecase.RegisterUseCase
import com.juandiego.tactica.domain.usecase.ResetPasswordUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Sesión actual: decide si se muestra el login o la app. */
@HiltViewModel
class SessionViewModel @Inject constructor(auth: AuthRepository) : ViewModel() {
    val user: StateFlow<User?> = auth.currentUser
}

/** Pantalla de login: entrar, crear cuenta y recuperar contraseña. */
@HiltViewModel
class AuthViewModel @Inject constructor(
    private val login: LoginUseCase,
    private val register: RegisterUseCase,
    private val resetPassword: ResetPasswordUseCase,
) : ViewModel() {

    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var info by mutableStateOf<String?>(null)
        private set

    fun clearMessages() {
        error = null
        info = null
    }

    fun login(email: String, password: String) = execute { login.invoke(email, password) }

    fun register(name: String, email: String, password: String) = execute { register.invoke(name, email, password) }

    fun resetPassword(email: String) = execute {
        val sentTo = resetPassword.invoke(email)
        info = "Te enviamos un correo a $sentTo para restablecer tu contraseña. Revisa también la carpeta de spam."
    }

    private fun execute(block: suspend () -> Unit) {
        if (loading) return
        loading = true
        clearMessages()
        viewModelScope.launch {
            try {
                block()
            } catch (e: DomainException) {
                error = e.message
            } finally {
                loading = false
            }
        }
    }
}
