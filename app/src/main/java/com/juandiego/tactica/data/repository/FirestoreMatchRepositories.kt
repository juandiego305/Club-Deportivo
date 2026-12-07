package com.juandiego.tactica.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.juandiego.tactica.data.remote.liveMatchFromMap
import com.juandiego.tactica.data.remote.publicTeamFromMap
import com.juandiego.tactica.data.remote.sharedMatchInviteFromMap
import com.juandiego.tactica.data.remote.toMap
import com.juandiego.tactica.domain.model.LiveMatch
import com.juandiego.tactica.domain.model.Match
import com.juandiego.tactica.domain.model.PublicTeam
import com.juandiego.tactica.domain.model.SharedMatchInvite
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.repository.DirectoryRepository
import com.juandiego.tactica.domain.repository.LiveMatchRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Directorio público de equipos (publicTeams) para elegir rivales registrados. */
@Singleton
class FirestoreDirectoryRepository @Inject constructor(
    private val db: FirebaseFirestore,
) : DirectoryRepository {

    override suspend fun searchTeams(sport: Sport, query: String, excludeKey: String): List<PublicTeam> {
        // Un solo filtro de igualdad: no necesita índices compuestos en Firestore.
        val docs = db.collection("publicTeams").whereEqualTo("sport", sport.name).limit(200).get().await()
        val q = query.lowercase()
        return docs.documents.mapNotNull { d -> d.data?.let(::publicTeamFromMap) }
            .filter { it.key != excludeKey && it.key.isNotBlank() }
            .filter { q.isBlank() || it.name.lowercase().contains(q) || it.category.lowercase().contains(q) }
            .sortedBy { it.name.lowercase() }
            .take(200)
    }

    override fun reportResult(opponentKey: String, result: Match) {
        db.collection("publicTeams").document(opponentKey)
            .collection("incomingResults").document(result.id.toString())
            .set(result.toMap())
    }

    private fun inviteDoc(rivalKey: String, homeKey: String) =
        db.collection("publicTeams").document(rivalKey).collection("incomingLive").document(homeKey)

    override fun inviteRival(rivalKey: String, invite: SharedMatchInvite) {
        inviteDoc(rivalKey, invite.home.key).set(invite.toMap())
    }

    override fun removeInvite(rivalKey: String, homeKey: String) {
        inviteDoc(rivalKey, homeKey).delete()
    }

    override fun observeInvites(myKey: String): Flow<List<SharedMatchInvite>> = callbackFlow {
        val registration = db.collection("publicTeams").document(myKey).collection("incomingLive")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                if (snapshot != null) trySend(snapshot.documents.mapNotNull { d -> d.data?.let(::sharedMatchInviteFromMap) })
            }
        awaitClose { registration.remove() }
    }
}

/** Partido en vivo: users/{dueño}/liveMatches/{teamId}, compartido con los asistentes del equipo. */
@Singleton
class FirestoreLiveMatchRepository @Inject constructor(
    private val db: FirebaseFirestore,
) : LiveMatchRepository {

    private fun doc(ref: TeamRef) =
        db.collection("users").document(ref.ownerUid).collection("liveMatches").document(ref.teamId.toString())

    override fun observe(ref: TeamRef): Flow<LiveMatch?> = callbackFlow {
        val registration = doc(ref).addSnapshotListener { snapshot, error ->
            if (error != null) {
                // Sin permiso o borrado: se trata como "sin partido".
                trySend(null)
                return@addSnapshotListener
            }
            trySend(snapshot?.data?.let(::liveMatchFromMap))
        }
        awaitClose { registration.remove() }
    }

    /** Se guarda en cada acción (gol, punto, pausa...), nunca cada segundo. */
    override fun save(ref: TeamRef, match: LiveMatch) {
        doc(ref).set(match.toMap())
    }

    override suspend fun transact(ref: TeamRef, change: (LiveMatch) -> LiveMatch): Pair<LiveMatch, LiveMatch>? =
        db.runTransaction { tx ->
            val current = tx.get(doc(ref)).data?.let(::liveMatchFromMap) ?: return@runTransaction null
            val updated = change(current)
            tx.set(doc(ref), updated.toMap())
            current to updated
        }.await()

    override fun delete(ref: TeamRef) {
        doc(ref).delete()
    }
}
