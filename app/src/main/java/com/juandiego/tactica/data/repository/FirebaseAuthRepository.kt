package com.juandiego.tactica.data.repository

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.User
import com.juandiego.tactica.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Autenticación con Firebase Authentication (correo y contraseña). */
@Singleton
class FirebaseAuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
) : AuthRepository {

    private val _currentUser = MutableStateFlow(auth.currentUser?.toUser())
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    init {
        // Firebase recuerda la sesión; este listener refleja login, logout y borrado de cuenta.
        auth.addAuthStateListener { _currentUser.value = it.currentUser?.toUser() }
    }

    private fun FirebaseUser.toUser(): User {
        val mail = email.orEmpty()
        return User(uid, displayName?.takeIf { it.isNotBlank() } ?: mail.substringBefore("@"), mail)
    }

    override suspend fun login(email: String, password: String): User = authCall {
        val firebaseUser = auth.signInWithEmailAndPassword(email, password).await().user
            ?: throw DomainException("No se pudo iniciar sesión.")
        val user = firebaseUser.toUser()
        publishInDirectory(user) // cuentas antiguas: quedan disponibles para compartir equipos
        _currentUser.value = user
        user
    }

    override suspend fun register(name: String, email: String, password: String): User = authCall {
        val firebaseUser = auth.createUserWithEmailAndPassword(email, password).await().user
            ?: throw DomainException("No se pudo crear la cuenta.")
        firebaseUser.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
        val user = User(firebaseUser.uid, name, email)
        db.collection("users").document(user.uid).set(mapOf("name" to name, "email" to email)).await()
        publishInDirectory(user)
        _currentUser.value = user
        user
    }

    override suspend fun sendPasswordReset(email: String) = authCall {
        auth.sendPasswordResetEmail(email).await()
        Unit
    }

    override suspend fun reauthenticate(password: String) = authCall {
        val firebaseUser = auth.currentUser ?: throw DomainException("No hay una sesión iniciada.")
        val credential = EmailAuthProvider.getCredential(firebaseUser.email.orEmpty(), password)
        firebaseUser.reauthenticate(credential).await()
        Unit
    }

    override suspend fun deleteAuthAccount() = authCall {
        auth.currentUser?.delete()?.await()
        _currentUser.value = null
        Unit
    }

    override fun logout() {
        auth.signOut()
        _currentUser.value = null
    }

    /** userDirectory/{correo} permite encontrar a una persona por su correo para compartir equipos. */
    private suspend fun publishInDirectory(user: User) {
        runCatching {
            db.collection("userDirectory").document(user.email.lowercase())
                .set(mapOf("uid" to user.uid, "name" to user.name, "email" to user.email.lowercase()), SetOptions.merge())
                .await()
        }
    }

    /** Traduce los errores de Firebase a mensajes claros para el usuario. */
    private suspend fun <T> authCall(block: suspend () -> T): T = try {
        block()
    } catch (e: DomainException) {
        throw e
    } catch (e: FirebaseAuthUserCollisionException) {
        throw DomainException("Ya existe una cuenta con ese correo.")
    } catch (e: FirebaseAuthWeakPasswordException) {
        throw DomainException("La contraseña debe tener al menos 6 caracteres.")
    } catch (e: FirebaseAuthInvalidUserException) {
        throw DomainException("No existe una cuenta con ese correo.")
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        throw DomainException("Correo o contraseña incorrectos.")
    } catch (e: FirebaseAuthRecentLoginRequiredException) {
        throw DomainException("Por seguridad, vuelve a iniciar sesión e inténtalo de nuevo.")
    } catch (e: FirebaseNetworkException) {
        throw DomainException("Sin conexión a internet. Revisa tu red e inténtalo de nuevo.")
    } catch (e: Exception) {
        throw DomainException("No se pudo completar la operación. Inténtalo de nuevo.")
    }
}
