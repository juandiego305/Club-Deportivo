package com.juandiego.tactica.data.remote

import com.juandiego.tactica.domain.model.DEFAULT_ENROLLMENT
import com.juandiego.tactica.domain.model.DEFAULT_MONTHLY
import com.juandiego.tactica.domain.model.DEFAULT_PERIOD_MINUTES
import com.juandiego.tactica.domain.model.EventType
import com.juandiego.tactica.domain.model.LiveEvent
import com.juandiego.tactica.domain.model.LiveMatch
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.model.SharedMatchInvite
import com.juandiego.tactica.domain.model.Match
import com.juandiego.tactica.domain.model.MatchStatus
import com.juandiego.tactica.domain.model.Opponent
import com.juandiego.tactica.domain.model.PaymentRecord
import com.juandiego.tactica.domain.model.Player
import com.juandiego.tactica.domain.model.PlayerPayments
import com.juandiego.tactica.domain.model.PublicTeam
import com.juandiego.tactica.domain.model.SetScore
import com.juandiego.tactica.domain.model.Side
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamEvent

/*
 * Conversión entre los modelos del dominio y los documentos de Firestore.
 *
 *   users/{uid}                              -> { name, email }
 *   users/{uid}/teams/{teamId}               -> equipo completo (plantilla, pagos, agenda, historial)
 *   users/{uid}/liveMatches/{teamId}         -> partido en vivo del equipo
 *   users/{uid}/sharedTeams/{ownerUid-id}    -> equipos que otros compartieron conmigo
 *   publicTeams/{ownerUid-id}                -> ficha pública (para elegirlo como rival)
 *   publicTeams/{key}/incomingResults/{id}   -> resultados que otros registraron contra él
 *   userDirectory/{email}                    -> { uid, name } para compartir por correo
 *
 * Los documentos antiguos (sin los campos nuevos) se leen con valores por defecto.
 */

// ─── Equipo ──────────────────────────────────────────────────────────────────

fun Team.toMap(): Map<String, Any?> = mapOf(
    "id" to id,
    "sport" to sport.name,
    "name" to name,
    "category" to category,
    "logo" to logo,
    "enrollmentFee" to enrollmentFee,
    "monthlyFee" to monthlyFee,
    "ownerUid" to ownerUid,
    "ownerName" to ownerName,
    "memberUids" to memberUids,
    "memberEmails" to memberEmails,
    "players" to players.map { it.toMap() },
    "events" to events.map { it.toMap() },
    "matches" to matches.map { it.toMap() },
)

private fun Player.toMap(): Map<String, Any?> = mapOf(
    "id" to id,
    "name" to name,
    "number" to number,
    "position" to position,
    "available" to available,
    "joinedMonth" to joinedMonth,
    "enrollmentPaid" to payments.enrollmentPaid,
    "enrollmentDate" to payments.enrollmentDate,
    "enrollmentAmount" to payments.enrollmentAmount,
    "monthlyAmount" to payments.monthlyAmount,
    "monthlyFees" to payments.monthlyFees.map {
        mapOf("month" to it.month, "paid" to it.paid, "paidDate" to it.paidDate)
    },
)

private fun TeamEvent.toMap(): Map<String, Any?> = mapOf(
    "id" to id, "type" to type.name, "title" to title,
    "date" to date, "time" to time, "location" to location,
)

fun Match.toMap(): Map<String, Any?> = mapOf(
    "id" to id, "opponent" to opponent, "date" to date,
    "ours" to ours, "theirs" to theirs, "endReason" to endReason,
    "opponentKey" to opponentKey, "reportedByOpponent" to reportedByOpponent,
)

/** Ficha pública: solo lo necesario para mostrarlo como rival. */
fun Team.toPublicMap(): Map<String, Any?> = mapOf(
    "key" to ref.key,
    "ownerUid" to ownerUid,
    "teamId" to id,
    "name" to name,
    "nameLower" to name.lowercase(),
    "sport" to sport.name,
    "category" to category,
    "ownerName" to ownerName,
    "logo" to logo,
    "memberUids" to memberUids,
)

/** [ownerUidFromPath] cubre los equipos guardados antes de existir el campo ownerUid. */
fun teamFromMap(m: Map<String, Any?>, ownerUidFromPath: String): Team = Team(
    id = m.long("id"),
    sport = enumOr(m.str("sport"), Sport.FUTBOL),
    name = m.str("name").orEmpty(),
    category = m.str("category").orEmpty(),
    logo = m.str("logo"),
    enrollmentFee = m.int("enrollmentFee").takeIf { it > 0 } ?: DEFAULT_ENROLLMENT,
    monthlyFee = m.int("monthlyFee").takeIf { it > 0 } ?: DEFAULT_MONTHLY,
    ownerUid = m.str("ownerUid")?.takeIf { it.isNotBlank() } ?: ownerUidFromPath,
    ownerName = m.str("ownerName").orEmpty(),
    memberUids = m.strings("memberUids"),
    memberEmails = m.strings("memberEmails"),
    players = m.maps("players").map(::playerFromMap),
    events = m.maps("events").map(::eventFromMap).sortedBy { it.date },
    matches = m.maps("matches").map(::matchFromMap),
)

private fun playerFromMap(m: Map<String, Any?>) = Player(
    id = m.long("id"),
    name = m.str("name").orEmpty(),
    number = m.int("number"),
    position = m.str("position").orEmpty(),
    available = m.bool("available"),
    joinedMonth = m.str("joinedMonth"),
    payments = PlayerPayments(
        enrollmentPaid = m.bool("enrollmentPaid"),
        enrollmentDate = m.str("enrollmentDate"),
        enrollmentAmount = m.int("enrollmentAmount"),
        monthlyAmount = m.int("monthlyAmount"),
        monthlyFees = m.maps("monthlyFees").map {
            PaymentRecord(it.str("month").orEmpty(), it.bool("paid"), it.str("paidDate"))
        },
    ),
)

private fun eventFromMap(m: Map<String, Any?>) = TeamEvent(
    id = m.long("id"),
    type = enumOr(m.str("type"), EventType.ENTRENAMIENTO),
    title = m.str("title").orEmpty(),
    date = m.str("date").orEmpty(),
    time = m.str("time").orEmpty(),
    location = m.str("location").orEmpty(),
)

fun matchFromMap(m: Map<String, Any?>) = Match(
    id = m.long("id"),
    opponent = m.str("opponent").orEmpty(),
    date = m.str("date").orEmpty(),
    ours = m.int("ours"),
    theirs = m.int("theirs"),
    endReason = m.str("endReason"),
    opponentKey = m.str("opponentKey"),
    reportedByOpponent = m.bool("reportedByOpponent"),
)

fun publicTeamFromMap(m: Map<String, Any?>): PublicTeam = PublicTeam(
    key = m.str("key").orEmpty(),
    name = m.str("name").orEmpty(),
    sport = enumOr(m.str("sport"), Sport.FUTBOL),
    category = m.str("category").orEmpty(),
    ownerName = m.str("ownerName").orEmpty(),
    logo = m.str("logo"),
    ownerUid = m.str("ownerUid").orEmpty(),
    memberUids = m.strings("memberUids"),
)

fun SharedMatchInvite.toMap(): Map<String, Any?> = mapOf(
    "ownerUid" to home.ownerUid, "teamId" to home.teamId, "key" to home.key, "name" to name, "logo" to logo,
)

fun sharedMatchInviteFromMap(m: Map<String, Any?>): SharedMatchInvite? {
    val owner = m.str("ownerUid")?.takeIf { it.isNotBlank() } ?: return null
    val id = (m["teamId"] as? Number)?.toLong() ?: return null
    return SharedMatchInvite(TeamRef(owner, id), m.str("name").orEmpty(), m.str("logo"))
}

private fun Map<String, Any?>.ids(key: String): List<Long> =
    (this[key] as? List<*>)?.mapNotNull { (it as? Number)?.toLong() } ?: emptyList()

// ─── Partido en vivo ─────────────────────────────────────────────────────────

fun LiveMatch.toMap(): Map<String, Any?> = mapOf(
    "opponent" to opponent.name,
    "opponentKey" to opponent.teamKey,
    "opponentLogo" to opponent.logo,
    "sport" to sport.name,
    "status" to status.name,
    "elapsedBase" to elapsedBase,
    "runningSince" to runningSince,
    "periodMinutes" to periodMinutes,
    "periodEnded" to periodEnded,
    "ours" to ours,
    "theirs" to theirs,
    "sets" to sets.map { mapOf("ours" to it.ours, "theirs" to it.theirs) },
    "events" to events.map {
        mapOf(
            "id" to it.id, "second" to it.second, "team" to it.team.name, "kind" to it.kind,
            "player" to it.player, "playerOut" to it.playerOut, "playerIn" to it.playerIn,
            "setNumber" to it.setNumber,
        )
    },
    "lineup" to lineup,
    "theirLineup" to theirLineup,
    "rivalUids" to rivalUids,
    "period" to period,
    "endReason" to endReason,
    "saved" to saved,
)

fun liveMatchFromMap(m: Map<String, Any?>): LiveMatch {
    val status = enumOr(m.str("status"), MatchStatus.READY)
    // Formato anterior: "elapsed" + "savedAt". Si estaba corriendo, el reloj sigue desde savedAt.
    val legacy = m["elapsedBase"] == null
    val elapsedBase = if (legacy) m.int("elapsed") else m.int("elapsedBase")
    val runningSince = when {
        status != MatchStatus.LIVE -> null
        legacy -> m.long("savedAt").takeIf { it > 0 }
        else -> (m["runningSince"] as? Number)?.toLong()
    }
    return LiveMatch(
        opponent = Opponent(
            name = m.str("opponent").orEmpty(),
            teamKey = m.str("opponentKey"),
            logo = m.str("opponentLogo"),
        ),
        sport = enumOr(m.str("sport"), Sport.FUTBOL),
        status = if (status == MatchStatus.LIVE && runningSince == null) MatchStatus.PAUSED else status,
        elapsedBase = elapsedBase,
        runningSince = runningSince,
        periodMinutes = m.int("periodMinutes").takeIf { it > 0 } ?: DEFAULT_PERIOD_MINUTES,
        periodEnded = m.bool("periodEnded"),
        ours = m.int("ours"),
        theirs = m.int("theirs"),
        sets = m.maps("sets").map { SetScore(it.int("ours"), it.int("theirs")) },
        events = m.maps("events").map {
            LiveEvent(
                id = it.long("id"),
                second = it.int("second"),
                team = enumOr(it.str("team"), Side.OURS),
                kind = it.str("kind").orEmpty(),
                player = it.str("player"),
                playerOut = it.str("playerOut"),
                playerIn = it.str("playerIn"),
                setNumber = (it["setNumber"] as? Number)?.toInt(),
            )
        },
        lineup = m.ids("lineup"),
        theirLineup = m.ids("theirLineup"),
        rivalUids = m.strings("rivalUids"),
        period = m.int("period").coerceIn(1, 2),
        endReason = m.str("endReason"),
        saved = m.bool("saved"),
    )
}

// ─── Lectura segura de campos (Firestore devuelve números como Long) ─────────

internal fun Map<String, Any?>.str(key: String): String? = this[key] as? String
internal fun Map<String, Any?>.long(key: String): Long = (this[key] as? Number)?.toLong() ?: 0L
internal fun Map<String, Any?>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0
internal fun Map<String, Any?>.bool(key: String): Boolean = this[key] as? Boolean ?: false
internal fun Map<String, Any?>.strings(key: String): List<String> =
    (this[key] as? List<*>)?.filterIsInstance<String>() ?: emptyList()

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.maps(key: String): List<Map<String, Any?>> =
    (this[key] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
