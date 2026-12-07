package com.juandiego.tactica.ui.clubs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamInput
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.repository.AuthRepository
import com.juandiego.tactica.domain.usecase.CreateTeamUseCase
import com.juandiego.tactica.domain.usecase.DeleteAccountUseCase
import com.juandiego.tactica.domain.usecase.LogoutUseCase
import com.juandiego.tactica.domain.usecase.ObserveMyTeamsUseCase
import com.juandiego.tactica.domain.usecase.PublishTeamsUseCase
import com.juandiego.tactica.domain.usecase.SeedDemoDataUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Pantalla "Mis equipos" y opciones de la cuenta. */
@HiltViewModel
class ClubsViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val observeMyTeams: ObserveMyTeamsUseCase,
    private val createTeam: CreateTeamUseCase,
    private val seedDemoData: SeedDemoDataUseCase,
    private val publishTeams: PublishTeamsUseCase,
    private val logout: LogoutUseCase,
    private val deleteAccount: DeleteAccountUseCase,
) : ViewModel() {

    var teams by mutableStateOf<List<Team>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var accountBusy by mutableStateOf(false)
        private set
    var accountError by mutableStateOf<String?>(null)
        private set

    val user get() = auth.currentUser.value
    private var job: Job? = null

    init {
        listen()
    }

    private fun listen() {
        val uid = user?.uid ?: return
        loading = true
        error = null
        job?.cancel()
        var published = false
        job = viewModelScope.launch {
            observeMyTeams(uid)
                .catch {
                    error = "No pudimos cargar tus equipos. Revisa tu conexión e inténtalo de nuevo."
                    loading = false
                }
                .collect {
                    teams = it
                    error = null
                    loading = false
                    if (!published && it.isNotEmpty()) {
                        published = true
                        runCatching { publishTeams(uid, it) }
                    }
                }
        }
    }

    fun retry() = listen()

    /** Crea el equipo y devuelve su referencia para abrirlo. */
    fun create(input: TeamInput): TeamRef? = try {
        createTeam(input).ref
    } catch (e: DomainException) {
        message = e.message
        null
    }

    fun seedDemo() {
        message = try {
            "Se cargaron ${seedDemoData()} equipos de ejemplo."
        } catch (e: DomainException) {
            e.message
        }
    }

    fun clearMessage() {
        message = null
    }

    fun logout() = logout.invoke()

    fun deleteAccount(password: String) {
        if (accountBusy) return
        accountBusy = true
        accountError = null
        viewModelScope.launch {
            try {
                deleteAccount.invoke(password)
            } catch (e: DomainException) {
                accountError = e.message
            } finally {
                accountBusy = false
            }
        }
    }

    fun clearAccountError() {
        accountError = null
    }
}
