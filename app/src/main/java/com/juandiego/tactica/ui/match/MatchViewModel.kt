package com.juandiego.tactica.ui.match

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.LiveMatch
import com.juandiego.tactica.domain.model.MatchStatus
import com.juandiego.tactica.domain.model.Opponent
import com.juandiego.tactica.domain.model.PublicTeam
import com.juandiego.tactica.domain.model.SharedMatchInvite
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.repository.LiveMatchRepository
import com.juandiego.tactica.domain.rules.Clock
import com.juandiego.tactica.domain.rules.enforceTimeLimit
import com.juandiego.tactica.domain.rules.finish
import com.juandiego.tactica.domain.rules.isRunning
import com.juandiego.tactica.domain.rules.lineupLimit
import com.juandiego.tactica.domain.rules.mirroredFor
import com.juandiego.tactica.domain.usecase.ObserveTeamUseCase
import com.juandiego.tactica.domain.usecase.SaveMatchResultUseCase
import com.juandiego.tactica.domain.usecase.SearchOpponentsUseCase
import com.juandiego.tactica.domain.usecase.SharedMatchUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Partido en vivo de un equipo: reloj, acciones, rival y resultado.
 *
 * Si el rival es un equipo de Janua, los dos registran **el mismo partido**: vive en los
 * datos del equipo que lo creó y el otro lo ve "al revés" (sus goles como propios). Cada
 * cambio se aplica con una transacción para que las dos personas no se pisen.
 */
@HiltViewModel
class MatchViewModel @Inject constructor(
    savedState: SavedStateHandle,
    observeTeam: ObserveTeamUseCase,
    private val liveRepository: LiveMatchRepository,
    private val searchOpponents: SearchOpponentsUseCase,
    private val saveResult: SaveMatchResultUseCase,
    private val shared: SharedMatchUseCase,
    private val clock: Clock,
) : ViewModel() {

    val ref = TeamRef(
        ownerUid = checkNotNull(savedState.get<String>("ownerUid")),
        teamId = checkNotNull(savedState.get<Long>("teamId")),
    )

    var team by mutableStateOf<Team?>(null)
        private set
    /** Partido visto desde este equipo. */
    var match by mutableStateOf<LiveMatch?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    /** Hora actual; cambia cada segundo para redibujar el reloj. */
    var now by mutableLongStateOf(clock.now())
        private set
    /** Se pone en true cuando se guarda el resultado (la pantalla salta a Estadísticas). */
    var justFinished by mutableStateOf(false)
        private set
    /** Distinto de null cuando registramos un partido que creó el rival. */
    var joined by mutableStateOf<SharedMatchInvite?>(null)
        private set

    // Rivales registrados en Janua (lista desplegable)
    var opponents by mutableStateOf<List<PublicTeam>>(emptyList())
        private set
    var opponentsLoading by mutableStateOf(false)
        private set
    var opponentsError by mutableStateOf<String?>(null)
        private set
    private var opponentsLoaded = false
    private var opponentsJob: Job? = null

    private var ownMatch: LiveMatch? = null
    private var ownLoaded = false
    private var invites: List<SharedMatchInvite> = emptyList()
    private var joinJob: Job? = null
    private val dismissed = mutableSetOf<String>()
    private var lineupReady = false

    /** Dónde está guardado el partido que vemos. */
    private val matchRef: TeamRef get() = joined?.home ?: ref

    init {
        viewModelScope.launch {
            observeTeam(ref).collect {
                team = it
                prepareJoinedLineup()
            }
        }
        viewModelScope.launch {
            liveRepository.observe(ref).collect {
                ownMatch = it
                ownLoaded = true
                pickSource()
            }
        }
        viewModelScope.launch {
            shared.observe(ref).collect {
                invites = it
                pickSource()
            }
        }
        // Reloj: redibuja cada segundo y detiene el partido al cumplirse el tiempo.
        viewModelScope.launch {
            while (true) {
                delay(1000)
                now = clock.now()
                val current = match ?: continue
                if (current.isRunning() && current.enforceTimeLimit(now) != current) update { m, _ -> m }
            }
        }
    }

    /** Muestra nuestro partido o, si no tenemos, el que creó un rival contra nosotros. */
    private fun pickSource() {
        if (!ownLoaded) return
        val own = ownMatch
        if (own != null) {
            leaveJoined()
            match = own
            loading = false
            return
        }
        val invite = invites.firstOrNull { it.home.key !in dismissed }
        if (invite == null) {
            leaveJoined()
            match = null
            loading = false
            return
        }
        if (joined?.home?.key == invite.home.key) return
        leaveJoined()
        joined = invite
        lineupReady = false
        joinJob = viewModelScope.launch {
            liveRepository.observe(invite.home).collect { doc ->
                match = doc?.let { it.mirroredFor(invite.name, invite.home.key, invite.logo) }
                loading = false
                prepareJoinedLineup()
            }
        }
    }

    private fun leaveJoined() {
        joinJob?.cancel()
        joinJob = null
        joined = null
    }

    /** Al unirnos al partido del rival, ponemos nuestra alineación titular. */
    private fun prepareJoinedLineup() {
        val t = team ?: return
        val m = match ?: return
        if (joined == null || lineupReady) return
        lineupReady = true
        if (m.lineup.isEmpty() && m.status != MatchStatus.ENDED) {
            val lineup = t.players.filter { it.available }.take(lineupLimit(t.sport)).map { it.id }
            if (lineup.isNotEmpty()) update { current, _ -> current.copy(lineup = lineup) }
        }
    }

    /** Convierte nuestra vista al formato guardado (el del equipo que creó el partido). */
    private fun toStored(view: LiveMatch): LiveMatch {
        val t = team
        return if (joined != null && t != null) view.mirroredFor(t.name, ref.key, t.logo) else view
    }

    private fun toView(stored: LiveMatch, invite: SharedMatchInvite?): LiveMatch =
        if (invite != null) stored.mirroredFor(invite.name, invite.home.key, invite.logo) else stored

    /** Aplica una acción (gol, punto, pausa...) con la hora actual. */
    fun update(change: (LiveMatch, Long) -> LiveMatch) {
        val current = match ?: return
        if (joined != null && team == null) return
        val t = clock.now()
        now = t
        val local = change(current.enforceTimeLimit(t), t)
        match = local
        val target = matchRef
        val invite = joined
        val isShared = invite != null || current.opponent.isRegistered

        if (!isShared) {
            liveRepository.save(target, local)
            afterChange(current, local)
            return
        }
        viewModelScope.launch {
            val (before, after) = try {
                liveRepository.transact(target) { stored ->
                    toStored(change(toView(stored, invite).enforceTimeLimit(t), t))
                }?.let { (b, a) -> toView(b, invite) to toView(a, invite) } ?: return@launch
            } catch (e: Exception) {
                // Sin conexión no hay transacciones: se guarda igual y Firestore sincroniza después.
                liveRepository.save(target, toStored(local))
                current to local
            }
            afterChange(before, after)
        }
    }

    /** Quien termina el partido guarda el resultado para los dos equipos. */
    private fun afterChange(before: LiveMatch, after: LiveMatch) {
        if (before.status == MatchStatus.ENDED || after.status != MatchStatus.ENDED || after.saved) return
        val t = team ?: return
        saveResult(t, after)
        update { m, _ -> m.copy(saved = true) }
        after.opponent.teamKey?.let { rivalKey ->
            // El aviso ya no hace falta: el resultado quedó en ambos historiales.
            if (joined == null) shared.remove(rivalKey, ref.key)
        }
        justFinished = true
    }

    fun create(opponent: Opponent, periodMinutes: Int) {
        val t = team ?: return
        val lineup = t.players.filter { it.available }.take(lineupLimit(t.sport)).map { it.id }
        val rival = opponents.find { it.key == opponent.teamKey }
        val rivalUids = rival?.let { (listOf(it.ownerUid) + it.memberUids).filter(String::isNotBlank).distinct() }.orEmpty()
        leaveJoined()
        val created = LiveMatch(
            opponent = opponent, sport = t.sport, lineup = lineup,
            periodMinutes = periodMinutes, rivalUids = rivalUids,
        )
        match = created
        liveRepository.save(ref, created)
        opponent.teamKey?.let { shared.invite(t, it) }
    }

    fun finish(reason: String) = update { m, time -> m.finish(reason, time) }

    fun consumeFinished() {
        justFinished = false
    }

    fun reset() {
        val current = match
        val invite = joined
        if (invite != null) {
            // Partido del rival: dejamos de verlo; si ya terminó, borramos el aviso.
            dismissed += invite.home.key
            if (current?.status == MatchStatus.ENDED) shared.remove(ref.key, invite.home.key)
            leaveJoined()
            match = null
            pickSource()
            return
        }
        match = null
        liveRepository.delete(ref)
        current?.opponent?.teamKey?.let { shared.remove(it, ref.key) }
    }

    /** Carga todos los demás equipos de Janua del mismo deporte. */
    fun loadOpponents(team: Team, force: Boolean = false) {
        if ((opponentsLoaded && !force) || opponentsJob?.isActive == true) return
        opponentsJob = viewModelScope.launch {
            opponentsLoading = true
            opponentsError = null
            try {
                opponents = searchOpponents(team.sport, "", ref)
                opponentsLoaded = true
            } catch (e: DomainException) {
                opponentsError = e.message
            } catch (e: Exception) {
                opponentsError = "No se pudieron cargar los equipos. Revisa tu conexión."
            } finally {
                opponentsLoading = false
            }
        }
    }
}
