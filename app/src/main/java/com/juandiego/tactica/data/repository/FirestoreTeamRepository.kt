package com.juandiego.tactica.data.repository

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.juandiego.tactica.data.remote.matchFromMap
import com.juandiego.tactica.data.remote.teamFromMap
import com.juandiego.tactica.data.remote.toMap
import com.juandiego.tactica.data.remote.toPublicMap
import com.juandiego.tactica.domain.model.Match
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.model.User
import com.juandiego.tactica.domain.repository.TeamRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Equipos en Cloud Firestore. Firestore guarda caché local: funciona sin internet. */
@Singleton
class FirestoreTeamRepository @Inject constructor(
    private val db: FirebaseFirestore,
) : TeamRepository {

    private fun teamsOf(uid: String): CollectionReference = db.collection("users").document(uid).collection("teams")
    private fun teamDoc(ref: TeamRef): DocumentReference = teamsOf(ref.ownerUid).document(ref.teamId.toString())
    private fun sharedOf(uid: String) = db.collection("users").document(uid).collection("sharedTeams")
    private fun publicDoc(key: String) = db.collection("publicTeams").document(key)

    private fun ownTeams(uid: String): Flow<List<Team>> = callbackFlow {
        val registration = teamsOf(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snapshot != null) trySend(snapshot.documents.mapNotNull { d -> d.data?.let { teamFromMap(it, uid) } })
        }
        awaitClose { registration.remove() }
    }

    private fun sharedRefs(uid: String): Flow<List<TeamRef>> = callbackFlow {
        val registration = sharedOf(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                trySend(snapshot.documents.mapNotNull { d ->
                    val owner = d.getString("ownerUid") ?: return@mapNotNull null
                    val id = d.getLong("teamId") ?: return@mapNotNull null
                    TeamRef(owner, id)
                })
            }
        }
        awaitClose { registration.remove() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeMyTeams(uid: String): Flow<List<Team>> {
        val shared: Flow<List<Team>> = sharedRefs(uid).flatMapLatest { refs ->
            if (refs.isEmpty()) flowOf(emptyList())
            else combine(refs.map { observeTeam(it) }) { teams -> teams.filterNotNull() }
        }
        return combine(ownTeams(uid), shared) { own, others -> (own + others).sortedBy { it.id } }
    }

    override fun observeTeam(ref: TeamRef): Flow<Team?> = callbackFlow {
        val registration = teamDoc(ref).addSnapshotListener { snapshot, error ->
            if (error != null) {
                // Sin permiso (p. ej. te quitaron el acceso): se muestra como "sin equipo".
                trySend(null)
                return@addSnapshotListener
            }
            trySend(snapshot?.data?.let { teamFromMap(it, ref.ownerUid) })
        }
        awaitClose { registration.remove() }
    }

    override fun observeIncomingResults(ref: TeamRef): Flow<List<Match>> = callbackFlow {
        val registration = publicDoc(ref.key).collection("incomingResults").addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            if (snapshot != null) trySend(snapshot.documents.mapNotNull { d -> d.data?.let(::matchFromMap) })
        }
        awaitClose { registration.remove() }
    }

    override fun deleteIncomingResult(ref: TeamRef, resultId: Long) {
        publicDoc(ref.key).collection("incomingResults").document(resultId.toString()).delete()
    }

    override suspend fun fetchMyTeams(uid: String): List<Team> {
        val own = teamsOf(uid).get().await().documents.mapNotNull { d -> d.data?.let { teamFromMap(it, uid) } }
        val shared = sharedOf(uid).get().await().documents.mapNotNull { d ->
            val owner = d.getString("ownerUid") ?: return@mapNotNull null
            val id = d.getLong("teamId") ?: return@mapNotNull null
            runCatching { teamDoc(TeamRef(owner, id)).get().await().data?.let { teamFromMap(it, owner) } }.getOrNull()
        }
        return own + shared
    }

    override fun saveTeam(team: Team) {
        teamDoc(team.ref).set(team.toMap())
        publishTeam(team)
    }

    override fun publishTeam(team: Team) {
        publicDoc(team.ref.key).set(team.toPublicMap(), SetOptions.merge())
    }

    override suspend fun deleteTeam(team: Team) {
        team.memberUids.forEach { uid -> runCatching { unlinkSharedTeam(uid, team.ref) } }
        runCatching { db.collection("users").document(team.ownerUid).collection("liveMatches").document(team.id.toString()).delete().await() }
        runCatching {
            publicDoc(team.ref.key).collection("incomingResults").get().await().documents.forEach { it.reference.delete() }
        }
        runCatching { publicDoc(team.ref.key).delete().await() }
        teamDoc(team.ref).delete().await()
    }

    override suspend fun findUserByEmail(email: String): User? {
        val doc = db.collection("userDirectory").document(email.lowercase()).get().await()
        val uid = doc.getString("uid") ?: return null
        return User(uid, doc.getString("name").orEmpty(), doc.getString("email") ?: email)
    }

    override suspend fun linkSharedTeam(memberUid: String, ref: TeamRef) {
        sharedOf(memberUid).document(ref.key)
            .set(mapOf("ownerUid" to ref.ownerUid, "teamId" to ref.teamId))
            .await()
    }

    override suspend fun unlinkSharedTeam(memberUid: String, ref: TeamRef) {
        sharedOf(memberUid).document(ref.key).delete().await()
    }

    override suspend fun deleteAllUserData(user: User) {
        // 1. Equipos propios (con su ficha pública, resultados y partido en vivo)
        teamsOf(user.uid).get().await().documents.forEach { d ->
            d.data?.let { runCatching { deleteTeam(teamFromMap(it, user.uid)) } }
        }
        // 2. Accesos a equipos de otros
        sharedOf(user.uid).get().await().documents.forEach { runCatching { it.reference.delete().await() } }
        // 3. Partidos en vivo sueltos, perfil y entrada del directorio
        db.collection("users").document(user.uid).collection("liveMatches").get().await()
            .documents.forEach { runCatching { it.reference.delete().await() } }
        runCatching { db.collection("userDirectory").document(user.email.lowercase()).delete().await() }
        runCatching { db.collection("users").document(user.uid).delete().await() }
    }
}
