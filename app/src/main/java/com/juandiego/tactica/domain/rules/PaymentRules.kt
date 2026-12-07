package com.juandiego.tactica.domain.rules

import com.juandiego.tactica.domain.model.PaymentStatus
import com.juandiego.tactica.domain.model.Player
import com.juandiego.tactica.domain.model.PlayerPayments
import java.time.LocalDate
import java.time.YearMonth

/*
 * Reglas de pagos. Las mensualidades se cobran desde el mes de ingreso del jugador
 * hasta el mes actual (historial completo, no solo los últimos meses).
 */

/** Mes desde el que se le cobra al jugador. */
fun Player.firstBillableMonth(today: LocalDate = LocalDate.now()): String =
    joinedMonth
        ?: payments.enrollmentDate?.take(7)
        ?: payments.monthlyFees.minOfOrNull { it.month }
        ?: YearMonth.from(today).toString()

/** Todos los meses cobrables, del más antiguo al actual (AAAA-MM). */
fun Player.billableMonths(today: LocalDate = LocalDate.now()): List<String> {
    val current = YearMonth.from(today)
    var month = runCatching { YearMonth.parse(firstBillableMonth(today)) }.getOrDefault(current)
    if (month.isAfter(current)) month = current
    val result = mutableListOf<String>()
    while (!month.isAfter(current)) {
        result += month.toString()
        month = month.plusMonths(1)
    }
    return result
}

private fun PlayerPayments.isPaid(month: String) = monthlyFees.any { it.month == month && it.paid }

fun Player.paymentStatus(today: LocalDate = LocalDate.now()): PaymentStatus {
    val current = YearMonth.from(today).toString()
    if (!payments.enrollmentPaid) return PaymentStatus.VENCIDO
    if (billableMonths(today).any { it < current && !payments.isPaid(it) }) return PaymentStatus.VENCIDO
    if (!payments.isPaid(current)) {
        return if (today.dayOfMonth >= 20) PaymentStatus.PROXIMO else PaymentStatus.PENDIENTE
    }
    return PaymentStatus.AL_DIA
}

/** Meses sin pagar (incluido el actual si aún no se paga). */
fun Player.unpaidMonths(today: LocalDate = LocalDate.now()): List<String> =
    billableMonths(today).filterNot { payments.isPaid(it) }

/** Total que debe: mensualidades sin pagar + matrícula si falta. */
fun Player.debt(today: LocalDate = LocalDate.now()): Int =
    unpaidMonths(today).size * payments.monthlyAmount +
        if (payments.enrollmentPaid) 0 else payments.enrollmentAmount
