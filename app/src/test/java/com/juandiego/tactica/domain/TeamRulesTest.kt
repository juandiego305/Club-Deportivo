package com.juandiego.tactica.domain

import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.EventType
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.model.TeamInput
import com.juandiego.tactica.domain.model.User
import com.juandiego.tactica.domain.rules.addEvent
import com.juandiego.tactica.domain.rules.addPlayer
import com.juandiego.tactica.domain.rules.applyEdit
import com.juandiego.tactica.domain.rules.buildReminders
import com.juandiego.tactica.domain.rules.editPlayer
import com.juandiego.tactica.domain.rules.markEnrollment
import com.juandiego.tactica.domain.rules.markMonthly
import com.juandiego.tactica.domain.rules.newTeam
import com.juandiego.tactica.domain.rules.unmarkEnrollment
import com.juandiego.tactica.domain.rules.unmarkMonthly
import com.juandiego.tactica.domain.rules.debt
import com.juandiego.tactica.domain.rules.withMember
import com.juandiego.tactica.domain.rules.withoutMember
import com.juandiego.tactica.domain.usecase.demoTeams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TeamRulesTest {

    private val owner = User("uid1", "Juan", "juan@test.com")
    private val today = LocalDate.of(2026, 11, 10)
    private val team = newTeam(TeamInput("Atlético Norte", Sport.FUTBOL, "Primera", null, 100_000, 60_000), owner)

    @Test
    fun `el jugador nuevo hereda los valores del equipo y su mes de ingreso`() {
        val t = team.addPlayer("Leo", 10, "Delantero", today)
        val p = t.players.single()
        assertEquals("2026-11", p.joinedMonth)
        assertEquals(60_000, p.payments.monthlyAmount)
        assertEquals(100_000, p.payments.enrollmentAmount)
    }

    @Test(expected = DomainException::class)
    fun `no permite dorsales repetidos`() {
        team.addPlayer("Leo", 10, "Delantero", today).addPlayer("Otro", 10, "Volante", today)
    }

    @Test
    fun `editar conserva el propio dorsal`() {
        val t = team.addPlayer("Leo", 10, "Delantero", today)
        val edited = t.editPlayer(t.players.single().id, "Leo Torres", 10, "Extremo")
        assertEquals("Leo Torres", edited.players.single().name)
    }

    @Test
    fun `nueva mensualidad aplica a todos y nueva matricula solo a quien no la pago`() {
        var t = team.addPlayer("A", 1, "Portero", today).addPlayer("B", 2, "Defensa", today)
        t = t.markEnrollment(t.players[0].id, today)
        val edited = t.applyEdit(TeamInput(t.name, t.sport, t.category, null, 150_000, 70_000))
        assertEquals(listOf(70_000, 70_000), edited.players.map { it.payments.monthlyAmount })
        assertEquals(100_000, edited.players[0].payments.enrollmentAmount)
        assertEquals(150_000, edited.players[1].payments.enrollmentAmount)
    }

    @Test
    fun `registrar mensualidad marca el mes como pagado`() {
        val t = team.addPlayer("Leo", 10, "Delantero", today)
        val paid = t.markMonthly(t.players.single().id, "2026-11", today)
        assertTrue(paid.players.single().payments.monthlyFees.single().paid)
    }

    @Test
    fun `compartir y quitar acceso a un asistente`() {
        val assistant = User("uid2", "Ana", "ana@test.com")
        val shared = team.withMember(assistant)
        assertEquals(listOf("uid2"), shared.memberUids)
        assertEquals(listOf("ana@test.com"), shared.memberEmails)
        assertEquals(emptyList<String>(), shared.withoutMember("uid2").memberUids)
    }

    @Test(expected = DomainException::class)
    fun `no se puede compartir con uno mismo`() {
        team.withMember(owner)
    }

    @Test
    fun `recordatorios de manana y de pagos vencidos`() {
        val t = team.addEvent(EventType.ENTRENAMIENTO, "Táctico", "2026-11-11", "19:00", "Cancha 2")
            .addPlayer("Leo", 10, "Delantero", today) // sin matrícula => vencido
        val reminders = buildReminders(listOf(t), today)
        assertEquals(2, reminders.size)
        assertTrue(reminders[0].text.startsWith("Mañana 19:00"))
    }

    @Test
    fun `los datos de ejemplo tienen cuatro equipos sin dorsales repetidos`() {
        val demo = demoTeams(owner, today)
        assertEquals(4, demo.size)
        demo.forEach { t -> assertEquals(t.players.size, t.players.map { it.number }.toSet().size) }
        assertTrue(demo.all { it.ownerUid == owner.uid })
    }

    @Test
    fun `un mes registrado por error se puede volver a dejar debiendo`() {
        val t = team.addPlayer("Leo", 10, "Delantero", today).let { it.markEnrollment(it.players.single().id, today) }
        val id = t.players.single().id
        val paid = t.markMonthly(id, "2026-11", today)
        assertEquals(0, paid.players.single().debt(today))
        val fixed = paid.unmarkMonthly(id, "2026-11")
        assertEquals(60_000, fixed.players.single().debt(today))
        val noEnrollment = fixed.unmarkEnrollment(id)
        assertEquals(160_000, noEnrollment.players.single().debt(today))
    }
}
