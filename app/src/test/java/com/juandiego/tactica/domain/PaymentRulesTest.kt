package com.juandiego.tactica.domain

import com.juandiego.tactica.domain.model.PaymentRecord
import com.juandiego.tactica.domain.model.PaymentStatus
import com.juandiego.tactica.domain.model.Player
import com.juandiego.tactica.domain.model.PlayerPayments
import com.juandiego.tactica.domain.rules.billableMonths
import com.juandiego.tactica.domain.rules.debt
import com.juandiego.tactica.domain.rules.paymentStatus
import com.juandiego.tactica.domain.rules.unpaidMonths
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PaymentRulesTest {

    private val today = LocalDate.of(2026, 11, 10)

    private fun player(
        joined: String? = "2026-08",
        enrollmentPaid: Boolean = true,
        paidMonths: List<String> = emptyList(),
    ) = Player(
        id = 1, name = "Jugador", number = 10, position = "Delantero", available = true,
        joinedMonth = joined,
        payments = PlayerPayments(
            enrollmentPaid = enrollmentPaid,
            enrollmentAmount = 100_000,
            monthlyAmount = 60_000,
            monthlyFees = paidMonths.map { PaymentRecord(it, true, "$it-05") },
        ),
    )

    @Test
    fun `cobra todos los meses desde el ingreso hasta el actual`() {
        assertEquals(listOf("2026-08", "2026-09", "2026-10", "2026-11"), player().billableMonths(today))
    }

    @Test
    fun `al dia cuando pago matricula y todos los meses`() {
        val p = player(paidMonths = listOf("2026-08", "2026-09", "2026-10", "2026-11"))
        assertEquals(PaymentStatus.AL_DIA, p.paymentStatus(today))
        assertEquals(0, p.debt(today))
    }

    @Test
    fun `pendiente si solo falta el mes actual antes del dia 20`() {
        val p = player(paidMonths = listOf("2026-08", "2026-09", "2026-10"))
        assertEquals(PaymentStatus.PENDIENTE, p.paymentStatus(today))
        assertEquals(PaymentStatus.PROXIMO, p.paymentStatus(LocalDate.of(2026, 11, 22)))
    }

    @Test
    fun `vencido si falta un mes anterior aunque no este registrado`() {
        val p = player(paidMonths = listOf("2026-08", "2026-10", "2026-11")) // falta septiembre
        assertEquals(PaymentStatus.VENCIDO, p.paymentStatus(today))
        assertEquals(listOf("2026-09"), p.unpaidMonths(today))
        assertEquals(60_000, p.debt(today))
    }

    @Test
    fun `vencido y con deuda de matricula si no la ha pagado`() {
        val p = player(joined = "2026-11", enrollmentPaid = false)
        assertEquals(PaymentStatus.VENCIDO, p.paymentStatus(today))
        assertEquals(100_000 + 60_000, p.debt(today))
    }

    @Test
    fun `jugador antiguo sin mes de ingreso usa el primer pago registrado`() {
        val p = player(joined = null, paidMonths = listOf("2026-10"))
        assertEquals(listOf("2026-10", "2026-11"), p.billableMonths(today))
    }
}
