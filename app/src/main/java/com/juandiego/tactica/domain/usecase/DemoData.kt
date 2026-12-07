package com.juandiego.tactica.domain.usecase

import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.EventType
import com.juandiego.tactica.domain.model.Match
import com.juandiego.tactica.domain.model.PaymentRecord
import com.juandiego.tactica.domain.model.Player
import com.juandiego.tactica.domain.model.PlayerPayments
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamEvent
import com.juandiego.tactica.domain.model.User
import com.juandiego.tactica.domain.repository.AuthRepository
import com.juandiego.tactica.domain.repository.TeamRepository
import com.juandiego.tactica.domain.rules.IdGen
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** Carga equipos y jugadores de ejemplo en la cuenta actual (solo se ofrece en modo debug). */
class SeedDemoDataUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val teams: TeamRepository,
) {
    operator fun invoke(today: LocalDate = LocalDate.now()): Int {
        val user = auth.currentUser.value ?: throw DomainException("Inicia sesión primero.")
        val demo = demoTeams(user, today)
        demo.forEach { teams.saveTeam(it) }
        return demo.size
    }
}

/**
 * Tipo de situación de pago de cada jugador de ejemplo:
 * 0 = al día, 1 = debe el mes actual, 2 = debe meses anteriores, 3 = sin matrícula.
 */
private fun demoPlayer(
    name: String, number: Int, position: String, payState: Int,
    team: Team, today: LocalDate, monthsAgo: Long = 5, available: Boolean = true,
): Player {
    val current = YearMonth.from(today)
    val joined = current.minusMonths(monthsAgo)
    val months = (0..monthsAgo).map { joined.plusMonths(it) }
    val fees = months.mapNotNull { m ->
        val paid = when (payState) {
            0 -> true
            1 -> m != current
            2 -> m < current.minusMonths(2)
            else -> false
        }
        if (paid) PaymentRecord(m.toString(), true, m.atDay(5).toString()) else null
    }
    return Player(
        id = IdGen.next(),
        name = name,
        number = number,
        position = position,
        available = available,
        payments = PlayerPayments(
            enrollmentPaid = payState != 3,
            enrollmentDate = if (payState != 3) joined.atDay(3).toString() else null,
            enrollmentAmount = team.enrollmentFee,
            monthlyAmount = team.monthlyFee,
            monthlyFees = fees,
        ),
        joinedMonth = joined.toString(),
    )
}

fun demoTeams(owner: User, today: LocalDate): List<Team> {
    fun base(name: String, sport: Sport, category: String, enrollment: Int, monthly: Int) = Team(
        id = IdGen.next(), sport = sport, name = name, category = category,
        enrollmentFee = enrollment, monthlyFee = monthly, ownerUid = owner.uid, ownerName = owner.name,
    )
    fun day(offset: Long) = today.plusDays(offset).toString()
    fun event(type: EventType, title: String, offset: Long, time: String, place: String) =
        TeamEvent(IdGen.next(), type, title, day(offset), time, place)
    fun result(rival: String, offset: Long, ours: Int, theirs: Int, reason: String? = null) =
        Match(IdGen.next(), rival, day(offset), ours, theirs, reason)

    val norte = base("Atlético Norte", Sport.FUTBOL, "Primera masculina", 100_000, 60_000)
    val norteTeam = norte.copy(
        players = listOf(
            demoPlayer("Carlos Mendoza", 1, "Portero", 0, norte, today),
            demoPlayer("Andrés Peña", 12, "Portero", 0, norte, today, monthsAgo = 3),
            demoPlayer("Mateo Ríos", 4, "Defensa central", 1, norte, today),
            demoPlayer("Santiago Rojas", 5, "Defensa central", 0, norte, today),
            demoPlayer("Julián Castro", 2, "Lateral derecho", 0, norte, today),
            demoPlayer("Samuel Ortiz", 3, "Lateral izquierdo", 2, norte, today),
            demoPlayer("Diego López", 8, "Mediocentro", 2, norte, today, available = false),
            demoPlayer("Nicolás Vargas", 6, "Volante de marca", 0, norte, today),
            demoPlayer("Felipe Herrera", 10, "Mediapunta", 0, norte, today),
            demoPlayer("Daniel Suárez", 7, "Extremo derecho", 1, norte, today),
            demoPlayer("Kevin Moreno", 11, "Extremo izquierdo", 0, norte, today, monthsAgo = 2),
            demoPlayer("Leo Torres", 9, "Delantero centro", 3, norte, today, monthsAgo = 0),
            demoPlayer("Sebastián Gil", 14, "Delantero", 0, norte, today),
            demoPlayer("Tomás Quintero", 16, "Volante", 1, norte, today, monthsAgo = 1),
        ),
        events = listOf(
            event(EventType.ENTRENAMIENTO, "Entrenamiento táctico", 1, "19:00", "Cancha Sintética Norte"),
            event(EventType.PARTIDO, "vs. Deportivo Sur", 3, "15:30", "Estadio General Santander"),
            event(EventType.ENTRENAMIENTO, "Trabajo físico", 5, "18:00", "Cancha Sintética Norte"),
            event(EventType.PARTIDO, "vs. Real Oeste", -4, "16:00", "Cancha La Libertad"),
        ).sortedBy { it.date },
        matches = listOf(
            result("Real Oeste", -4, 2, 2),
            result("Unión Central", -11, 3, 1),
            result("Sporting Azul", -18, 0, 1),
            result("Club Frontera", -25, 2, 0, "El rival no se presentó"),
        ),
    )

    val leones = base("Leones Sub-17", Sport.FUTBOL, "Juvenil masculino", 80_000, 50_000)
    val leonesTeam = leones.copy(
        players = listOf(
            demoPlayer("Juan Pablo Díaz", 1, "Portero", 0, leones, today),
            demoPlayer("Miguel Ángel Ruiz", 3, "Defensa", 0, leones, today),
            demoPlayer("Esteban Pardo", 4, "Defensa", 1, leones, today),
            demoPlayer("Cristian León", 5, "Defensa", 0, leones, today),
            demoPlayer("Emanuel Rincón", 6, "Volante", 2, leones, today),
            demoPlayer("David Gómez", 8, "Volante", 0, leones, today),
            demoPlayer("Alejandro Mora", 10, "Volante creativo", 0, leones, today),
            demoPlayer("Brayan Ibáñez", 7, "Extremo", 1, leones, today),
            demoPlayer("Jhon Duarte", 11, "Extremo", 0, leones, today),
            demoPlayer("Óscar Villamizar", 9, "Delantero", 0, leones, today),
            demoPlayer("Matías Cáceres", 17, "Delantero", 3, leones, today, monthsAgo = 0),
            demoPlayer("Iván Contreras", 15, "Defensa", 0, leones, today, available = false),
        ),
        events = listOf(
            event(EventType.ENTRENAMIENTO, "Entrenamiento técnico", 2, "16:00", "Polideportivo Sur"),
            event(EventType.PARTIDO, "vs. Atlético Norte (amistoso)", 6, "10:00", "Polideportivo Sur"),
        ),
        matches = listOf(
            result("Juventud Cúcuta", -7, 1, 0),
            result("Academia Frontera", -14, 2, 3),
        ),
    )

    val atenea = base("Atenea Vóley", Sport.VOLEIBOL, "Senior femenino", 90_000, 55_000)
    val ateneaTeam = atenea.copy(
        players = listOf(
            demoPlayer("Laura Vidal", 2, "Colocadora", 0, atenea, today),
            demoPlayer("Marta Gil", 7, "Central", 1, atenea, today),
            demoPlayer("Sofía Luna", 10, "Opuesta", 0, atenea, today),
            demoPlayer("Valentina Prada", 4, "Punta receptora", 0, atenea, today),
            demoPlayer("Camila Ortega", 9, "Punta receptora", 2, atenea, today),
            demoPlayer("Daniela Ramírez", 11, "Central", 0, atenea, today),
            demoPlayer("Alba Martín", 12, "Líbero", 0, atenea, today),
            demoPlayer("Isabella Cruz", 5, "Colocadora", 1, atenea, today, monthsAgo = 2),
            demoPlayer("Gabriela Niño", 14, "Opuesta", 3, atenea, today, monthsAgo = 0, available = false),
            demoPlayer("Natalia Pérez", 1, "Líbero", 0, atenea, today),
        ),
        events = listOf(
            event(EventType.ENTRENAMIENTO, "Entrenamiento de saque y recepción", 1, "20:00", "Coliseo Toto Hernández"),
            event(EventType.PARTIDO, "vs. Club Costa", 4, "11:00", "Coliseo Toto Hernández"),
        ),
        matches = listOf(
            result("Vóley Centro", -6, 3, 0),
            result("Club Marina", -13, 3, 2),
            result("Estrella Sur", -20, 1, 3),
        ),
    )

    val titanes = base("Titanes Vóley", Sport.VOLEIBOL, "Mayores masculino", 90_000, 55_000)
    val titanesTeam = titanes.copy(
        players = listOf(
            demoPlayer("Ricardo Salas", 3, "Colocador", 0, titanes, today),
            demoPlayer("Hernán Duque", 6, "Central", 0, titanes, today),
            demoPlayer("Fabián Rueda", 8, "Opuesto", 1, titanes, today),
            demoPlayer("Mauricio Silva", 10, "Punta receptor", 0, titanes, today),
            demoPlayer("Jorge Arias", 11, "Punta receptor", 2, titanes, today),
            demoPlayer("Pablo Lozano", 13, "Central", 0, titanes, today),
            demoPlayer("Héctor Bravo", 1, "Líbero", 0, titanes, today),
            demoPlayer("Luis Fernando Mejía", 7, "Opuesto", 3, titanes, today, monthsAgo = 0),
            demoPlayer("Álvaro Jaimes", 15, "Colocador", 0, titanes, today, monthsAgo = 1),
        ),
        events = listOf(
            event(EventType.ENTRENAMIENTO, "Entrenamiento de bloqueo", 2, "19:30", "Coliseo Universitario"),
        ),
        matches = listOf(result("Gladiadores", -9, 2, 3)),
    )

    return listOf(norteTeam, leonesTeam, ateneaTeam, titanesTeam)
}
