package com.juandiego.tactica.data

import com.juandiego.tactica.data.remote.liveMatchFromMap
import com.juandiego.tactica.data.remote.teamFromMap
import com.juandiego.tactica.data.remote.toMap
import com.juandiego.tactica.domain.model.LiveMatch
import com.juandiego.tactica.domain.model.MatchStatus
import com.juandiego.tactica.domain.model.Opponent
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.model.User
import com.juandiego.tactica.domain.usecase.demoTeams
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FirestoreMappersTest {

    /** Firestore devuelve los números enteros como Long. */
    private fun Any?.asFirestore(): Any? = when (this) {
        is Int -> toLong()
        is Map<*, *> -> mapValues { it.value.asFirestore() }
        is List<*> -> map { it.asFirestore() }
        else -> this
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.roundTrip() = asFirestore() as Map<String, Any?>

    @Test
    fun `el equipo se guarda y se lee identico`() {
        val team = demoTeams(User("uid1", "Juan", "j@t.co"), LocalDate.of(2026, 11, 10)).first()
            .copy(memberUids = listOf("uid2"), memberEmails = listOf("ana@t.co"))
        assertEquals(team, teamFromMap(team.toMap().roundTrip(), "uid1"))
    }

    @Test
    fun `el partido en vivo se guarda y se lee identico`() {
        val match = LiveMatch(
            opponent = Opponent("Leones", "uid2-9", "QUJD"), sport = Sport.FUTBOL,
            status = MatchStatus.LIVE, elapsedBase = 120, runningSince = 5_000L, periodMinutes = 30, ours = 2,
        )
        assertEquals(match, liveMatchFromMap(match.toMap().roundTrip()))
    }

    @Test
    fun `lee partidos guardados con el formato anterior`() {
        val legacy = mapOf<String, Any?>(
            "opponent" to "Real Oeste", "sport" to "FUTBOL", "status" to "LIVE",
            "elapsed" to 300L, "savedAt" to 9_000L, "ours" to 1L, "period" to 1L,
        )
        val m = liveMatchFromMap(legacy)
        assertEquals("Real Oeste", m.opponent.name)
        assertEquals(300, m.elapsedBase)
        assertEquals(9_000L, m.runningSince) // sigue corriendo desde el último guardado
        assertEquals(45, m.periodMinutes)
    }
}
