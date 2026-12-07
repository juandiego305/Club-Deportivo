package com.juandiego.tactica.ui.team

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.EventType
import com.juandiego.tactica.domain.model.Match
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamInput
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.repository.AuthRepository
import com.juandiego.tactica.domain.repository.TeamRepository
import com.juandiego.tactica.domain.rules.addEvent
import com.juandiego.tactica.domain.rules.addPlayer
import com.juandiego.tactica.domain.rules.applyEdit
import com.juandiego.tactica.domain.rules.deleteEvent
import com.juandiego.tactica.domain.rules.deletePlayer
import com.juandiego.tactica.domain.rules.editEvent
import com.juandiego.tactica.domain.rules.editPlayer
import com.juandiego.tactica.domain.rules.markEnrollment
import com.juandiego.tactica.domain.rules.markMonthly
import com.juandiego.tactica.domain.rules.toggleAvailable
import com.juandiego.tactica.domain.rules.unmarkEnrollment
import com.juandiego.tactica.domain.rules.unmarkMonthly
import com.juandiego.tactica.domain.usecase.AbsorbIncomingResultsUseCase
import com.juandiego.tactica.domain.usecase.DeleteTeamUseCase
import com.juandiego.tactica.domain.usecase.ObserveTeamUseCase
import com.juandiego.tactica.domain.usecase.SaveTeamUseCase
import com.juandiego.tactica.domain.usecase.ShareTeamUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Un equipo: plantilla, pagos, agenda, historial y miembros. */
@HiltViewModel
class TeamViewModel @Inject constructor(
    savedState: SavedStateHandle,
    auth: AuthRepository,
    teamRepository: TeamRepository,
    observeTeam: ObserveTeamUseCase,
    private val saveTeam: SaveTeamUseCase,
    private val deleteTeam: DeleteTeamUseCase,
    private val shareTeam: ShareTeamUseCase,
    private val absorbIncoming: AbsorbIncomingResultsUseCase,
) : ViewModel() {

    val ref = TeamRef(
        ownerUid = checkNotNull(savedState.get<String>("ownerUid")),
        teamId = checkNotNull(savedState.get<Long>("teamId")),
    )
    val user = auth.currentUser.value

    var team by mutableStateOf<Team?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    /** Resultados que registraron otros equipos contra este. */
    var incomingResults by mutableStateOf<List<Match>>(emptyList())
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var deleted by mutableStateOf(false)
        private set
    var shareBusy by mutableStateOf(false)
        private set

    val isOwner: Boolean get() = team?.isOwner(user?.uid) == true

    init {
        viewModelScope.launch {
            observeTeam(ref).collect {
                team = it
                loading = false
                absorb()
            }
        }
        viewModelScope.launch {
            teamRepository.observeIncomingResults(ref).collect {
                incomingResults = it
                absorb()
            }
        }
    }

    /** Guarda en el historial del equipo los resultados que registró el rival. */
    private fun absorb() {
        val current = team ?: return
        if (incomingResults.isEmpty()) return
        runCatching { team = absorbIncoming(current, incomingResults) }
    }

    /** Historial completo: partidos propios + los que registraron los rivales. */
    val allMatches: List<Match>
        get() = ((team?.matches ?: emptyList()) + incomingResults)
            .distinctBy { it.id }
            .sortedByDescending { it.date }

    /** Aplica una regla del dominio, actualiza la pantalla y guarda. */
    private fun update(change: Team.() -> Team): Boolean {
        val current = team ?: return false
        return try {
            val updated = current.change()
            team = updated
            saveTeam(updated)
            true
        } catch (e: DomainException) {
            message = e.message
            false
        }
    }

    fun clearMessage() {
        message = null
    }

    fun editTeam(input: TeamInput) = update { this.applyEdit(input) }

    fun delete() {
        val current = team ?: return
        viewModelScope.launch {
            try {
                deleteTeam(current)
                deleted = true
            } catch (e: DomainException) {
                message = e.message
            } catch (e: Exception) {
                message = "No se pudo eliminar el equipo. Inténtalo de nuevo."
            }
        }
    }

    // Agenda
    fun addEvent(type: EventType, title: String, date: String, time: String, location: String) =
        update { this.addEvent(type, title, date, time, location) }

    fun editEvent(id: Long, type: EventType, title: String, date: String, time: String, location: String) =
        update { this.editEvent(id, type, title, date, time, location) }

    fun deleteEvent(id: Long) = update { this.deleteEvent(id) }

    // Plantilla
    fun addPlayer(name: String, number: Int, position: String) = update { this.addPlayer(name, number, position) }
    fun editPlayer(id: Long, name: String, number: Int, position: String) = update { this.editPlayer(id, name, number, position) }
    fun toggleAvailable(id: Long) = update { this.toggleAvailable(id) }
    fun deletePlayer(id: Long) = update { this.deletePlayer(id) }

    // Pagos
    fun markEnrollment(playerId: Long) = update { this.markEnrollment(playerId) }
    fun markMonthly(playerId: Long, month: String) = update { this.markMonthly(playerId, month) }
    fun unmarkEnrollment(playerId: Long) = update { this.unmarkEnrollment(playerId) }
    fun unmarkMonthly(playerId: Long, month: String) = update { this.unmarkMonthly(playerId, month) }

    // Compartir con asistentes
    fun share(email: String) = shareAction { shareTeam.add(it, email) }
    fun removeMember(uid: String) = shareAction { shareTeam.remove(it, uid) }

    private fun shareAction(block: suspend (Team) -> Team) {
        val current = team ?: return
        if (shareBusy) return
        shareBusy = true
        viewModelScope.launch {
            try {
                team = block(current)
            } catch (e: DomainException) {
                message = e.message
            } catch (e: Exception) {
                message = "No se pudo actualizar el acceso. Revisa tu conexión."
            } finally {
                shareBusy = false
            }
        }
    }
}
