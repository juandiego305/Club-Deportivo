package com.juandiego.tactica.domain.rules

import com.juandiego.tactica.domain.model.PaymentStatus
import com.juandiego.tactica.domain.model.Reminder
import com.juandiego.tactica.domain.model.Team
import java.time.LocalDate

/**
 * Arma los recordatorios del día: actividades de hoy y mañana, y jugadores con pagos
 * vencidos. Es lo que muestra la notificación diaria.
 */
fun buildReminders(teams: List<Team>, today: LocalDate = LocalDate.now()): List<Reminder> {
    val todayIso = today.toString()
    val tomorrowIso = today.plusDays(1).toString()
    val reminders = mutableListOf<Reminder>()
    teams.forEach { team ->
        team.events
            .filter { it.date == todayIso || it.date == tomorrowIso }
            .sortedWith(compareBy({ it.date }, { it.time }))
            .forEach { e ->
                val day = if (e.date == todayIso) "Hoy" else "Mañana"
                reminders += Reminder(team.name, "$day ${e.time} · ${e.title} (${e.location})")
            }
        val overdue = team.players.count { it.paymentStatus(today) == PaymentStatus.VENCIDO }
        if (overdue > 0) {
            reminders += Reminder(
                team.name,
                "$overdue jugador${if (overdue > 1) "es" else ""} con pagos vencidos",
            )
        }
    }
    return reminders
}
