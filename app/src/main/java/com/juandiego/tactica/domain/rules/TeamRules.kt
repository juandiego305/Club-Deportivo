package com.juandiego.tactica.domain.rules

import com.juandiego.tactica.domain.model.DomainException
import com.juandiego.tactica.domain.model.EventType
import com.juandiego.tactica.domain.model.Match
import com.juandiego.tactica.domain.model.PaymentRecord
import com.juandiego.tactica.domain.model.Player
import com.juandiego.tactica.domain.model.PlayerPayments
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamEvent
import com.juandiego.tactica.domain.model.TeamInput
import com.juandiego.tactica.domain.model.User
import java.time.LocalDate
import java.time.YearMonth

/*
 * Reglas para modificar un equipo. Cada función recibe el equipo y devuelve
 * uno nuevo (inmutable); el ViewModel solo decide cuándo guardarlo.
 */

fun newTeam(input: TeamInput, owner: User, id: Long = IdGen.next()): Team = Team(
    id = id,
    sport = input.sport,
    name = input.name.trim(),
    category = input.category.trim(),
    logo = input.logo,
    enrollmentFee = input.enrollmentFee,
    monthlyFee = input.monthlyFee,
    ownerUid = owner.uid,
    ownerName = owner.name,
)

/**
 * Aplica la edición del equipo. La nueva mensualidad aplica a toda la plantilla y la
 * nueva matrícula solo a quienes aún no la han pagado. El deporte no cambia.
 */
fun Team.applyEdit(input: TeamInput): Team = copy(
    name = input.name.trim(),
    category = input.category.trim(),
    logo = input.logo,
    enrollmentFee = input.enrollmentFee,
    monthlyFee = input.monthlyFee,
    players = players.map { p ->
        p.copy(
            payments = p.payments.copy(
                monthlyAmount = input.monthlyFee,
                enrollmentAmount = if (p.payments.enrollmentPaid) p.payments.enrollmentAmount else input.enrollmentFee,
            )
        )
    },
)

// ─── Agenda ──────────────────────────────────────────────────────────────────

fun Team.addEvent(type: EventType, title: String, date: String, time: String, location: String): Team =
    copy(events = (events + TeamEvent(IdGen.next(), type, title.trim(), date, time, location.trim())).sortedBy { it.date })

fun Team.editEvent(id: Long, type: EventType, title: String, date: String, time: String, location: String): Team =
    copy(events = events.map {
        if (it.id == id) it.copy(type = type, title = title.trim(), date = date, time = time, location = location.trim()) else it
    }.sortedBy { it.date })

fun Team.deleteEvent(id: Long): Team = copy(events = events.filterNot { it.id == id })

// ─── Plantilla ───────────────────────────────────────────────────────────────

fun Team.isNumberTaken(number: Int, exceptPlayerId: Long? = null): Boolean =
    players.any { it.number == number && it.id != exceptPlayerId }

fun Team.addPlayer(name: String, number: Int, position: String, today: LocalDate = LocalDate.now()): Team {
    if (isNumberTaken(number)) throw DomainException("El dorsal $number ya lo tiene otro jugador del equipo.")
    val player = Player(
        id = IdGen.next(),
        name = name.trim(),
        number = number,
        position = position.trim(),
        available = true,
        payments = PlayerPayments(enrollmentPaid = false, enrollmentAmount = enrollmentFee, monthlyAmount = monthlyFee),
        joinedMonth = YearMonth.from(today).toString(),
    )
    return copy(players = players + player)
}

fun Team.editPlayer(id: Long, name: String, number: Int, position: String): Team {
    if (isNumberTaken(number, exceptPlayerId = id)) throw DomainException("El dorsal $number ya lo tiene otro jugador del equipo.")
    return updatePlayer(id) { it.copy(name = name.trim(), number = number, position = position.trim()) }
}

fun Team.toggleAvailable(id: Long): Team = updatePlayer(id) { it.copy(available = !it.available) }

fun Team.deletePlayer(id: Long): Team = copy(players = players.filterNot { it.id == id })

fun Team.updatePlayer(id: Long, change: (Player) -> Player): Team =
    copy(players = players.map { if (it.id == id) change(it) else it })

// ─── Pagos ───────────────────────────────────────────────────────────────────

fun Team.markEnrollment(playerId: Long, today: LocalDate = LocalDate.now()): Team = updatePlayer(playerId) {
    it.copy(payments = it.payments.copy(enrollmentPaid = true, enrollmentDate = today.toString()))
}

fun Team.markMonthly(playerId: Long, month: String, today: LocalDate = LocalDate.now()): Team = updatePlayer(playerId) { p ->
    val fees = p.payments.monthlyFees
    val updated = if (fees.any { it.month == month }) {
        fees.map { if (it.month == month) it.copy(paid = true, paidDate = today.toString()) else it }
    } else {
        fees + PaymentRecord(month, true, today.toString())
    }
    p.copy(payments = p.payments.copy(monthlyFees = updated.sortedBy { it.month }))
}

/** Corrige un pago registrado por error: la matrícula vuelve a quedar pendiente. */
fun Team.unmarkEnrollment(playerId: Long): Team = updatePlayer(playerId) {
    it.copy(payments = it.payments.copy(enrollmentPaid = false, enrollmentDate = null))
}

/** Corrige un mes registrado por error: vuelve a quedar como debido. */
fun Team.unmarkMonthly(playerId: Long, month: String): Team = updatePlayer(playerId) { p ->
    p.copy(payments = p.payments.copy(monthlyFees = p.payments.monthlyFees.filterNot { it.month == month }))
}

// ─── Historial y miembros ────────────────────────────────────────────────────

fun Team.addResult(match: Match): Team = copy(matches = listOf(match) + matches)

fun Team.withMember(user: User): Team {
    if (user.uid == ownerUid) throw DomainException("Ya eres el dueño de este equipo.")
    if (user.uid in memberUids) throw DomainException("${user.email} ya tiene acceso a este equipo.")
    return copy(memberUids = memberUids + user.uid, memberEmails = memberEmails + user.email)
}

fun Team.withoutMember(uid: String): Team {
    val index = memberUids.indexOf(uid)
    if (index < 0) return this
    return copy(
        memberUids = memberUids.filterIndexed { i, _ -> i != index },
        memberEmails = memberEmails.filterIndexed { i, _ -> i != index },
    )
}
