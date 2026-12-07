package com.juandiego.tactica.domain.repository

import com.juandiego.tactica.domain.model.LiveMatch
import com.juandiego.tactica.domain.model.Match
import com.juandiego.tactica.domain.model.PublicTeam
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.SharedMatchInvite
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.model.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/*
 * Contratos de acceso a datos. El dominio y la UI solo conocen estas interfaces;
 * la implementación concreta (Firebase) vive en la capa data y se inyecta con Hilt.
 * Cambiar de Firebase a otro backend solo exige otra implementación.
 */

interface AuthRepository {
    /** Usuario con sesión iniciada, o null. */
    val currentUser: StateFlow<User?>
    suspend fun login(email: String, password: String): User
    suspend fun register(name: String, email: String, password: String): User
    suspend fun sendPasswordReset(email: String)
    suspend fun reauthenticate(password: String)
    /** Borra la cuenta de autenticación (los datos se borran antes con [TeamRepository]). */
    suspend fun deleteAuthAccount()
    fun logout()
}

interface TeamRepository {
    /** Equipos propios y los compartidos conmigo, en tiempo real. */
    fun observeMyTeams(uid: String): Flow<List<Team>>
    fun observeTeam(ref: TeamRef): Flow<Team?>
    /** Resultados que otros equipos registraron contra este equipo. */
    fun observeIncomingResults(ref: TeamRef): Flow<List<Match>>
    /** Borra un resultado entrante una vez guardado en el historial propio. */
    fun deleteIncomingResult(ref: TeamRef, resultId: Long)
    suspend fun fetchMyTeams(uid: String): List<Team>
    /** Guarda el equipo y su ficha pública. Funciona sin conexión (se sube al reconectar). */
    fun saveTeam(team: Team)
    /** Publica (o actualiza) el equipo en el directorio público de Janua. */
    fun publishTeam(team: Team)
    suspend fun deleteTeam(team: Team)
    suspend fun findUserByEmail(email: String): User?
    suspend fun linkSharedTeam(memberUid: String, ref: TeamRef)
    suspend fun unlinkSharedTeam(memberUid: String, ref: TeamRef)
    /** Borra todos los datos de un usuario (para eliminar la cuenta). */
    suspend fun deleteAllUserData(user: User)
}

interface DirectoryRepository {
    /** Busca equipos registrados en Janua del mismo deporte. */
    suspend fun searchTeams(sport: Sport, query: String, excludeKey: String): List<PublicTeam>
    /** Deja el resultado en el historial del equipo rival. */
    fun reportResult(opponentKey: String, result: Match)
    /** Avisa al rival que hay un partido compartido para que también lo registre. */
    fun inviteRival(rivalKey: String, invite: SharedMatchInvite)
    fun removeInvite(rivalKey: String, homeKey: String)
    /** Partidos que otros equipos crearon contra este. */
    fun observeInvites(myKey: String): Flow<List<SharedMatchInvite>>
}

interface LiveMatchRepository {
    /** Partido guardado en users/{dueño}/liveMatches/{equipo}, en tiempo real. */
    fun observe(ref: TeamRef): Flow<LiveMatch?>
    fun save(ref: TeamRef, match: LiveMatch)
    /**
     * Aplica un cambio leyendo la versión más reciente (transacción), para que dos personas
     * registrando a la vez no se pisen. Devuelve (antes, después) o null si ya no existe.
     */
    suspend fun transact(ref: TeamRef, change: (LiveMatch) -> LiveMatch): Pair<LiveMatch, LiveMatch>?
    fun delete(ref: TeamRef)
}
