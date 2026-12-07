package com.juandiego.tactica.domain

import com.juandiego.tactica.domain.model.LiveMatch
import com.juandiego.tactica.domain.model.MatchStatus
import com.juandiego.tactica.domain.model.Opponent
import com.juandiego.tactica.domain.model.Player
import com.juandiego.tactica.domain.model.PlayerPayments
import com.juandiego.tactica.domain.model.Side
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.rules.REGULAR_END
import com.juandiego.tactica.domain.rules.displaySeconds
import com.juandiego.tactica.domain.rules.enforceTimeLimit
import com.juandiego.tactica.domain.rules.footballGoal
import com.juandiego.tactica.domain.rules.mirroredFor
import com.juandiego.tactica.domain.rules.pause
import com.juandiego.tactica.domain.rules.regulationFinished
import com.juandiego.tactica.domain.rules.start
import com.juandiego.tactica.domain.rules.startSecondHalf
import com.juandiego.tactica.domain.rules.substitute
import com.juandiego.tactica.domain.rules.toResult
import com.juandiego.tactica.domain.rules.undoLast
import com.juandiego.tactica.domain.rules.volleyballPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchRulesTest {

    private val t0 = 1_000_000L
    private fun min(m: Int) = m * 60_000L

    private fun football(minutes: Int = 45) =
        LiveMatch(opponent = Opponent("Rival FC"), sport = Sport.FUTBOL, periodMinutes = minutes)

    private fun player(id: Long, name: String) = Player(
        id, name, id.toInt(), "Jugador", true, PlayerPayments(true, null, 0, 0),
    )

    @Test
    fun `el reloj cuenta con la hora real y se pausa`() {
        val running = football().start(t0)
        assertEquals(90, running.displaySeconds(t0 + 90_000))
        val paused = running.pause(t0 + 90_000)
        assertEquals(MatchStatus.PAUSED, paused.status)
        assertEquals(90, paused.displaySeconds(t0 + min(30))) // en pausa no avanza
    }

    @Test
    fun `el reloj se detiene solo al cumplirse el primer tiempo`() {
        val running = football(minutes = 20).start(t0)
        val after = running.enforceTimeLimit(t0 + min(25))
        assertEquals(MatchStatus.PAUSED, after.status)
        assertTrue(after.periodEnded)
        assertEquals(20 * 60, after.displaySeconds(t0 + min(40)))
        // No se puede reanudar el 1.er tiempo terminado
        assertEquals(after, after.start(t0 + min(41)))
    }

    @Test
    fun `el segundo tiempo arranca en el minuto 45 y termina en el 90`() {
        val firstHalfDone = football().start(t0).enforceTimeLimit(t0 + min(50))
        val second = firstHalfDone.startSecondHalf(t0 + min(55)).start(t0 + min(60))
        assertEquals(2, second.period)
        assertEquals(45 * 60, second.displaySeconds(t0 + min(60)))
        val ended = second.enforceTimeLimit(t0 + min(110))
        assertEquals(90 * 60, ended.displaySeconds(t0 + min(120)))
        assertTrue(ended.regulationFinished(t0 + min(120)))
    }

    @Test
    fun `el reloj del partido nunca pasa el limite aunque la app estuviera cerrada`() {
        val running = football(minutes = 30).start(t0)
        assertEquals(30 * 60, running.displaySeconds(t0 + min(90)))
        assertFalse(running.regulationFinished(t0 + min(90)))
    }

    @Test
    fun `gol y deshacer`() {
        val m = football().start(t0).footballGoal(Side.OURS, "Leo", t0 + 5_000)
        assertEquals(1, m.ours)
        assertEquals(5, m.events.first().second)
        assertEquals(0, m.undoLast(emptyList()).ours)
    }

    @Test
    fun `voleibol gana el set a 25 con diferencia de 2 y el partido a 3 sets`() {
        var m = LiveMatch(opponent = Opponent("Club Costa"), sport = Sport.VOLEIBOL).start(t0)
        repeat(25) { m = m.volleyballPoint(Side.OURS, "Ace", "Laura", t0) }
        assertEquals(1, m.sets.size)
        assertEquals(0, m.ours)
        repeat(50) { m = m.volleyballPoint(Side.OURS, "Punto", "Laura", t0) }
        assertEquals(3, m.sets.size)
        assertEquals(MatchStatus.ENDED, m.status)
        assertEquals(REGULAR_END, m.endReason)
    }

    @Test
    fun `cambio de jugador y deshacer restaura la alineacion`() {
        val a = player(1, "Ana")
        val b = player(2, "Bea")
        val m = football().copy(lineup = listOf(1L)).substitute(a, b, libero = false, now = t0)
        assertEquals(listOf(2L), m.lineup)
        assertEquals(listOf(1L), m.undoLast(listOf(a, b)).lineup)
    }

    @Test
    fun `el resultado se refleja invertido para el rival registrado`() {
        val m = football().copy(opponent = Opponent("Leones", teamKey = "uid2-7"), ours = 3, theirs = 1, endReason = REGULAR_END)
        val result = m.toResult(id = 1, date = "2026-11-10")
        assertEquals("uid2-7", result.opponentKey)
        val mirrored = result.mirroredFor("Atlético Norte", "uid1-5")
        assertEquals("Atlético Norte", mirrored.opponent)
        assertEquals(1, mirrored.ours)
        assertEquals(3, mirrored.theirs)
        assertTrue(mirrored.reportedByOpponent)
    }

    @Test
    fun `el rival ve el partido en vivo con el marcador invertido`() {
        val live = football().start(t0)
            .footballGoal(Side.OURS, "Pérez", t0 + 60_000)
            .footballGoal(Side.OURS, "Pérez", t0 + 120_000)
            .footballGoal(Side.THEIRS, null, t0 + 180_000)
        val seen = live.mirroredFor("Atlético Norte", "uid-1", null)
        assertEquals(1, seen.ours)
        assertEquals(2, seen.theirs)
        assertEquals("Atlético Norte", seen.opponent.name)
        assertEquals("uid-1", seen.opponent.teamKey)
        assertEquals(2, seen.events.count { it.team == Side.THEIRS })
    }

    @Test
    fun `el partido compartido se puede invertir y volver sin perder nada`() {
        val home = football().copy(lineup = listOf(1, 2), theirLineup = listOf(7, 8), rivalUids = listOf("rival"))
            .start(t0)
            .footballGoal(Side.OURS, "Pérez", t0 + 60_000)
        // El rival mete un gol desde su app (para él es "nuestro" gol)
        val rivalView = home.mirroredFor("Atlético Norte", "home-1", null)
        assertEquals(listOf(7L, 8L), rivalView.lineup)
        val afterRivalGoal = rivalView.footballGoal(Side.OURS, "Gómez", t0 + 120_000)
        val stored = afterRivalGoal.mirroredFor("Rival FC", "rival-1", null)
        assertEquals(1, stored.ours)
        assertEquals(1, stored.theirs)
        assertEquals("Gómez", stored.events.first().player)
        assertEquals(Side.THEIRS, stored.events.first().team)
        assertEquals(listOf(1L, 2L), stored.lineup)
        assertEquals(listOf("rival"), stored.rivalUids)
        assertEquals("rival-1", stored.opponent.teamKey)
    }
}
