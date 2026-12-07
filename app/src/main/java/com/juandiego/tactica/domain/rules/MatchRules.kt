package com.juandiego.tactica.domain.rules

import com.juandiego.tactica.domain.model.Opponent

import com.juandiego.tactica.domain.model.LiveEvent
import com.juandiego.tactica.domain.model.LiveMatch
import com.juandiego.tactica.domain.model.Match
import com.juandiego.tactica.domain.model.MatchStatus
import com.juandiego.tactica.domain.model.Player
import com.juandiego.tactica.domain.model.SetScore
import com.juandiego.tactica.domain.model.Side
import com.juandiego.tactica.domain.model.Sport
import kotlin.math.abs
import kotlin.math.max

/*
 * Reglas del partido en vivo (fútbol y voleibol). Todas son funciones puras:
 * reciben el partido y la hora actual (`now`, en milisegundos) y devuelven el partido nuevo.
 */

/** Jugadas de voleibol que suman punto (a uno u otro equipo). */
val VOLLEY_SCORING = setOf("Punto", "Punto rival", "Ace", "Bloqueo", "Ataque ganador", "Error de saque", "Error de ataque")

/** Jugadas de voleibol que cuentan como punto propio en las estadísticas. */
val VOLLEY_POINT_KINDS = setOf("Punto", "Ace", "Bloqueo", "Ataque ganador")

val SUBSTITUTION_KINDS = setOf("Sustitución", "Reemplazo de líbero")

const val REGULAR_END = "Final reglamentario"

val FINISH_REASONS = listOf(
    REGULAR_END,
    "Suspendido por clima",
    "El rival no se presentó",
    "Lesiones o falta de jugadores",
    "Decisión arbitral",
    "Problemas en las instalaciones",
)

fun lineupLimit(sport: Sport) = if (sport == Sport.FUTBOL) 11 else 6

fun substitutionLimit(sport: Sport) = if (sport == Sport.FUTBOL) 5 else 6

// ─── Reloj ───────────────────────────────────────────────────────────────────

/**
 * Segundo en que termina el periodo actual (acumulado): en fútbol el 1.er tiempo termina
 * en `periodMinutes` y el 2.º en el doble. En voleibol no hay límite de tiempo.
 */
fun LiveMatch.periodLimitSeconds(): Int? =
    if (sport == Sport.FUTBOL) period * periodMinutes * 60 else null

fun LiveMatch.isRunning(): Boolean = status == MatchStatus.LIVE && runningSince != null

/** Muestra el reloj sin pasarse del límite del periodo. */
fun LiveMatch.displaySeconds(now: Long): Int {
    val e = elapsed(now)
    val limit = periodLimitSeconds() ?: return e
    return minOf(e, limit)
}

/** Si se cumplió el tiempo del periodo, detiene el reloj justo en el límite. */
fun LiveMatch.enforceTimeLimit(now: Long): LiveMatch {
    val limit = periodLimitSeconds() ?: return this
    if (!isRunning() || elapsed(now) < limit) return this
    return copy(status = MatchStatus.PAUSED, elapsedBase = limit, runningSince = null, periodEnded = true)
}

/** ¿Ya se jugó todo el tiempo reglamentario del partido? */
fun LiveMatch.regulationFinished(now: Long): Boolean =
    sport == Sport.FUTBOL && period == 2 && periodEnded && elapsed(now) >= 2 * periodMinutes * 60

fun LiveMatch.start(now: Long): LiveMatch {
    if (status == MatchStatus.ENDED || isRunning()) return this
    val limit = periodLimitSeconds()
    if (limit != null && elapsedBase >= limit) return this // tiempo cumplido: no se reanuda
    return copy(status = MatchStatus.LIVE, runningSince = now, periodEnded = false)
}

fun LiveMatch.pause(now: Long): LiveMatch {
    if (!isRunning()) return this
    return copy(status = MatchStatus.PAUSED, elapsedBase = displaySeconds(now), runningSince = null)
}

fun LiveMatch.toggleClock(now: Long): LiveMatch = if (isRunning()) pause(now) else start(now)

/** Pasa al 2.º tiempo: el reloj arranca desde el minuto en que termina el 1.º. */
fun LiveMatch.startSecondHalf(now: Long): LiveMatch {
    if (sport != Sport.FUTBOL || period != 1) return this
    val paused = pause(now)
    return paused.copy(
        period = 2,
        status = MatchStatus.PAUSED,
        elapsedBase = maxOf(paused.elapsedBase, periodMinutes * 60),
        periodEnded = false,
    )
}

fun LiveMatch.finish(reason: String, now: Long): LiveMatch =
    pause(now).copy(status = MatchStatus.ENDED, endReason = reason)

// ─── Acciones del partido ────────────────────────────────────────────────────

private fun LiveMatch.newEvent(kind: String, side: Side, player: String?, now: Long) =
    LiveEvent(IdGen.next(), displaySeconds(now), side, kind, player)

fun LiveMatch.addEvent(kind: String, side: Side, player: String? = null, now: Long): LiveMatch =
    copy(events = listOf(newEvent(kind, side, player, now)) + events)

fun LiveMatch.footballGoal(side: Side, player: String?, now: Long): LiveMatch = copy(
    ours = ours + if (side == Side.OURS) 1 else 0,
    theirs = theirs + if (side == Side.THEIRS) 1 else 0,
    events = listOf(newEvent("Gol", side, if (side == Side.OURS) player else null, now)) + events,
)

fun LiveMatch.volleyballPoint(side: Side, kind: String, player: String?, now: Long): LiveMatch {
    val o = ours + if (side == Side.OURS) 1 else 0
    val t = theirs + if (side == Side.THEIRS) 1 else 0
    val target = if (sets.size == 4) 15 else 25
    val setEnded = (o >= target || t >= target) && abs(o - t) >= 2
    val nextSets = if (setEnded) sets + SetScore(o, t) else sets
    val ourSets = nextSets.count { it.ours > it.theirs }
    val theirSets = nextSets.count { it.theirs > it.ours }
    val finished = ourSets == 3 || theirSets == 3
    val event = newEvent(kind, side, if (side == Side.OURS) player else null, now)
    val updated = copy(
        ours = if (setEnded) 0 else o,
        theirs = if (setEnded) 0 else t,
        sets = nextSets,
        events = listOf(event) + events,
    )
    return if (finished) updated.finish(REGULAR_END, now) else updated
}

fun LiveMatch.undoLast(players: List<Player>): LiveMatch {
    val last = events.firstOrNull() ?: return this
    var o = ours
    var t = theirs
    var s = sets
    var lu = lineup
    if (sport == Sport.FUTBOL && last.kind == "Gol") {
        if (last.team == Side.OURS) o = max(0, o - 1) else t = max(0, t - 1)
    }
    if (sport == Sport.VOLEIBOL && last.kind in VOLLEY_SCORING) {
        if (o == 0 && t == 0 && s.isNotEmpty()) {
            val previous = s.last()
            s = s.dropLast(1)
            o = previous.ours
            t = previous.theirs
        }
        if (last.team == Side.OURS) o = max(0, o - 1) else t = max(0, t - 1)
    }
    if (last.kind in SUBSTITUTION_KINDS && last.playerOut != null && last.playerIn != null) {
        val outgoing = players.find { it.name == last.playerOut }
        val incoming = players.find { it.name == last.playerIn }
        if (outgoing != null && incoming != null) lu = lu.map { if (it == incoming.id) outgoing.id else it }
    }
    return copy(ours = o, theirs = t, sets = s, lineup = lu, events = events.drop(1))
}

fun LiveMatch.toggleLineup(playerId: Long): LiveMatch = copy(
    lineup = when {
        playerId in lineup -> lineup - playerId
        lineup.size < lineupLimit(sport) -> lineup + playerId
        else -> lineup
    }
)

/** Cambios regulares usados (en voleibol, del set actual). */
fun LiveMatch.regularSubstitutions(): Int =
    events.count { it.kind == "Sustitución" && it.team == Side.OURS && (sport == Sport.FUTBOL || it.setNumber == sets.size + 1) }

fun LiveMatch.substitute(outgoing: Player, incoming: Player, libero: Boolean, now: Long): LiveMatch = copy(
    lineup = lineup.map { if (it == outgoing.id) incoming.id else it },
    events = listOf(
        LiveEvent(
            id = IdGen.next(),
            second = displaySeconds(now),
            team = Side.OURS,
            kind = if (libero) "Reemplazo de líbero" else "Sustitución",
            playerOut = outgoing.name,
            playerIn = incoming.name,
            setNumber = if (sport == Sport.VOLEIBOL) sets.size + 1 else null,
        )
    ) + events,
)

// ─── Resultado ───────────────────────────────────────────────────────────────

fun LiveMatch.ourScore(): Int = if (sport == Sport.FUTBOL) ours else sets.count { it.ours > it.theirs }

fun LiveMatch.theirScore(): Int = if (sport == Sport.FUTBOL) theirs else sets.count { it.theirs > it.ours }

/** Convierte el partido terminado en una fila del historial. */
fun LiveMatch.toResult(id: Long, date: String): Match = Match(
    id = id,
    opponent = opponent.name,
    date = date,
    ours = ourScore(),
    theirs = theirScore(),
    endReason = endReason,
    opponentKey = opponent.teamKey,
)

/** El mismo resultado visto desde el rival (para su historial). */
fun Match.mirroredFor(reporterTeamName: String, reporterKey: String): Match = copy(
    opponent = reporterTeamName,
    ours = theirs,
    theirs = ours,
    opponentKey = reporterKey,
    reportedByOpponent = true,
)

/**
 * El mismo partido visto desde el otro equipo: marcador, sets, eventos y alineaciones
 * invertidos. Aplicarlo dos veces devuelve el partido original (con el rival indicado).
 */
fun LiveMatch.mirroredFor(reporterName: String, reporterKey: String, reporterLogo: String?): LiveMatch = copy(
    opponent = Opponent(reporterName, reporterKey, reporterLogo),
    ours = theirs,
    theirs = ours,
    sets = sets.map { SetScore(it.theirs, it.ours) },
    events = events.map { it.copy(team = if (it.team == Side.OURS) Side.THEIRS else Side.OURS) },
    lineup = theirLineup,
    theirLineup = lineup,
)

fun Match.isOfficial(): Boolean = endReason == null || endReason == REGULAR_END
