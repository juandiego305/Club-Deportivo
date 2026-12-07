package com.juandiego.tactica.domain.rules

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

val SPANISH: Locale = Locale.forLanguageTag("es-CO")

/** Reloj inyectable: en la app es la hora real; en las pruebas, una hora fija. */
fun interface Clock {
    fun now(): Long
}

object SystemClockImpl : Clock {
    override fun now(): Long = System.currentTimeMillis()
}

/** Genera ids únicos basados en la hora, sin colisiones. */
object IdGen {
    private var last = 0L

    @Synchronized
    fun next(): Long {
        val now = System.currentTimeMillis()
        last = if (now > last) now else last + 1
        return last
    }
}

fun todayIso(): String = LocalDate.now().toString()

fun formatMonth(month: String): String =
    YearMonth.parse(month)
        .format(DateTimeFormatter.ofPattern("MMMM 'de' yyyy", SPANISH))
        .replaceFirstChar { it.uppercase() }

fun formatClock(totalSeconds: Int): String = "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)

/** Formato de pesos colombianos: 60000 -> "$60.000". */
fun money(value: Int): String = "\$" + NumberFormat.getIntegerInstance(SPANISH).format(value)
