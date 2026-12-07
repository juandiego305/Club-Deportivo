package com.juandiego.tactica.domain.usecase

import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.LiveMatch
import com.juandiego.tactica.domain.model.PublicTeam
import com.juandiego.tactica.domain.model.Reminder
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamInput
import com.juandiego.tactica.domain.model.SharedMatchInvite
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.model.User
import com.juandiego.tactica.domain.repository.AuthRepository
import com.juandiego.tactica.domain.repository.DirectoryRepository
import com.juandiego.tactica.domain.repository.TeamRepository
import com.juandiego.tactica.domain.rules.IdGen
import com.juandiego.tactica.domain.rules.addResult
import com.juandiego.tactica.domain.rules.buildReminders
import com.juandiego.tactica.domain.rules.mirroredFor
import com.juandiego.tactica.domain.rules.newTeam
import com.juandiego.tactica.domain.rules.toResult
import com.juandiego.tactica.domain.rules.withMember
import com.juandiego.tactica.domain.rules.withoutMember
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import com.juandiego.tactica.domain.model.Match
import javax.inject.Inject

class ObserveMyTeamsUseCase @Inject constructor(private val teams: TeamRepository) {
    operator fun invoke(uid: String): Flow<List<Team>> = teams.observeMyTeams(uid)
}

class ObserveTeamUseCase @Inject constructor(private val teams: TeamRepository) {
    operator fun invoke(ref: TeamRef): Flow<Team?> = teams.observeTeam(ref)
}

class CreateTeamUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val teams: TeamRepository,
) {
    operator fun invoke(input: TeamInput): Team {
        val user = auth.currentUser.value ?: throw DomainException("Inicia sesión para crear un equipo.")
        if (input.name.isBlank() || input.category.isBlank()) throw DomainException("Escribe el nombre y la categoría.")
        val team = newTeam(input, user)
        teams.saveTeam(team)
        return team
    }
}

/** Guarda cualquier cambio del equipo (plantilla, pagos, agenda...). */
class SaveTeamUseCase @Inject constructor(private val teams: TeamRepository) {
    operator fun invoke(team: Team) = teams.saveTeam(team)
}

/** Asegura que los equipos propios aparezcan en el directorio (equipos creados antes de la v1.1). */
class PublishTeamsUseCase @Inject constructor(private val teams: TeamRepository) {
    operator fun invoke(uid: String, myTeams: List<Team>) =
        myTeams.filter { it.ownerUid.isBlank() || it.ownerUid == uid }.forEach(teams::publishTeam)
}

class DeleteTeamUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val teams: TeamRepository,
) {
    suspend operator fun invoke(team: Team) {
        if (!team.isOwner(auth.currentUser.value?.uid)) throw DomainException("Solo el dueño puede eliminar el equipo.")
        teams.deleteTeam(team)
    }
}

/** Da o quita acceso a un asistente, buscándolo por su correo. */
class ShareTeamUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val teams: TeamRepository,
) {
    suspend fun add(team: Team, email: String): Team {
        requireOwner(team)
        val user = teams.findUserByEmail(email.trim().lowercase())
            ?: throw DomainException("No hay ninguna cuenta de Janua con ese correo. Pídele que se registre primero.")
        val updated = team.withMember(user)
        teams.saveTeam(updated)
        teams.linkSharedTeam(user.uid, team.ref)
        return updated
    }

    suspend fun remove(team: Team, memberUid: String): Team {
        requireOwner(team)
        val updated = team.withoutMember(memberUid)
        teams.saveTeam(updated)
        teams.unlinkSharedTeam(memberUid, team.ref)
        return updated
    }

    private fun requireOwner(team: Team) {
        if (!team.isOwner(auth.currentUser.value?.uid)) throw DomainException("Solo el dueño puede compartir el equipo.")
    }
}

class SearchOpponentsUseCase @Inject constructor(private val directory: DirectoryRepository) {
    suspend operator fun invoke(sport: Sport, query: String, myTeam: TeamRef): List<PublicTeam> =
        directory.searchTeams(sport, query.trim(), excludeKey = myTeam.key)
}

/**
 * Guarda el resultado en el historial del equipo y lo deja también en el historial del
 * rival si está registrado en Janua (con el marcador invertido).
 */
class SaveMatchResultUseCase @Inject constructor(
    private val teams: TeamRepository,
    private val directory: DirectoryRepository,
) {
    operator fun invoke(team: Team, match: LiveMatch, today: LocalDate = LocalDate.now()) {
        val result = match.toResult(IdGen.next(), today.toString())
        teams.saveTeam(team.addResult(result))
        match.opponent.teamKey?.let { key ->
            directory.reportResult(key, result.mirroredFor(team.name, team.ref.key))
        }
    }
}

/** Avisos de partidos compartidos: el equipo que crea el partido invita al rival de Janua. */
class SharedMatchUseCase @Inject constructor(private val directory: DirectoryRepository) {
    fun invite(home: Team, rivalKey: String) =
        directory.inviteRival(rivalKey, SharedMatchInvite(home.ref, home.name, home.logo))

    fun remove(rivalKey: String, homeKey: String) = directory.removeInvite(rivalKey, homeKey)

    fun observe(team: TeamRef) = directory.observeInvites(team.key)
}

/**
 * Pasa al historial propio los resultados que registraron los rivales, para que queden
 * guardados en el equipo (inicio, estadísticas, recordatorios) y no dependan del directorio.
 */
class AbsorbIncomingResultsUseCase @Inject constructor(private val teams: TeamRepository) {
    operator fun invoke(team: Team, incoming: List<Match>): Team {
        if (incoming.isEmpty()) return team
        val known = team.matches.map { it.id to it.opponentKey }.toSet()
        val missing = incoming.filter { (it.id to it.opponentKey) !in known }
        val updated = if (missing.isEmpty()) team
        else team.copy(matches = (missing + team.matches).sortedByDescending { it.date })
        if (missing.isNotEmpty()) teams.saveTeam(updated)
        incoming.forEach { teams.deleteIncomingResult(team.ref, it.id) }
        return updated
    }
}

class BuildRemindersUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val teams: TeamRepository,
) {
    suspend operator fun invoke(today: LocalDate = LocalDate.now()): List<Reminder> {
        val user: User = auth.currentUser.value ?: return emptyList()
        return buildReminders(teams.fetchMyTeams(user.uid), today)
    }
}
