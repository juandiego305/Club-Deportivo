package com.juandiego.tactica.ui.team

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juandiego.tactica.domain.model.Player


import com.juandiego.tactica.domain.rules.formatMonth
import com.juandiego.tactica.domain.rules.money


import com.juandiego.tactica.domain.rules.billableMonths
import com.juandiego.tactica.domain.rules.debt
import com.juandiego.tactica.domain.rules.paymentStatus
import java.time.YearMonth
import com.juandiego.tactica.ui.components.*
import com.juandiego.tactica.ui.theme.*

@Composable
fun PaymentSheet(
    player: Player,
    accent: Color,
    onEnrollment: () -> Unit,
    onMonthly: (String) -> Unit,
    onUndoEnrollment: () -> Unit,
    onUndoMonthly: (String) -> Unit,
    onClose: () -> Unit,
) {
    /** Pago que se quiere corregir: "matricula" o el mes (AAAA-MM). */
    var undoTarget by remember { mutableStateOf<String?>(null) }
    val payments = player.payments
    val status = player.paymentStatus()
    val month = YearMonth.now().toString()
    val totalPending = player.debt()
    // Historial completo: desde el mes de ingreso hasta hoy, el más reciente primero.
    val months = player.billableMonths().reversed()
    val paidCount = months.count { m -> payments.monthlyFees.any { it.month == m && it.paid } }

    Sheet("Gestión de pagos", onClose) {
        // Jugador
        Row(
            Modifier.fillMaxWidth().padding(bottom = 20.dp).clip(R16).background(Slate50).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NumberCircle(player.number, accent, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(player.name, size = 16.sp, weight = FontWeight.Black, maxLines = 1)
                Txt(player.position, size = 12.sp, color = Slate500)
            }
            PaymentBadge(status, large = true)
        }

        if (totalPending > 0) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 20.dp).clip(R16).background(Amber50).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.bell, null, Modifier.size(20.dp), tint = Amber600)
                Spacer(Modifier.width(12.dp))
                Column {
                    Txt("Saldo pendiente", size = 14.sp, weight = FontWeight.Black, color = Amber800)
                    Txt("${money(totalPending)} pendiente en total", size = 12.sp, color = Amber700)
                }
            }
        }

        // Matrícula
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("Matrícula", size = 14.sp, weight = FontWeight.Black)
            Txt("  (pago único)", size = 12.sp, weight = FontWeight.SemiBold, color = Slate400)
        }
        PaymentRow(
            title = money(payments.enrollmentAmount),
            subtitle = if (payments.enrollmentPaid) "Pagado el ${payments.enrollmentDate}" else "Sin pagar — se cobra una sola vez al inscribirse",
            paid = payments.enrollmentPaid,
            paidLabel = "✓ Pagada",
            actionLabel = "Registrar pago",
            bg = if (payments.enrollmentPaid) White else Rose50,
            border = if (payments.enrollmentPaid) Slate200 else Rose200,
            actionBg = Slate950,
            onAction = onEnrollment,
            onUndo = { undoTarget = ENROLLMENT },
        )
        Spacer(Modifier.padding(top = 20.dp))

        // Mensualidades
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("Mensualidades", size = 14.sp, weight = FontWeight.Black)
                Txt(
                    "Desde ${formatMonth(months.last())} · $paidCount de ${months.size} pagadas",
                    size = 12.sp, color = Slate500,
                )
            }
            Txt("${money(payments.monthlyAmount)}/mes", size = 12.sp, weight = FontWeight.SemiBold, color = Slate400)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            months.forEach { m ->
                val fee = payments.monthlyFees.find { it.month == m }
                val paid = fee?.paid == true
                val isCurrent = m == month
                val overdue = m < month && !paid
                PaymentRow(
                    title = formatMonth(m),
                    subtitle = when {
                        paid -> "Pagado el ${fee?.paidDate}"
                        overdue -> "Vencido — pago no registrado"
                        isCurrent -> "Mes en curso"
                        else -> "Pendiente"
                    },
                    paid = paid,
                    paidLabel = "✓ Pagado",
                    actionLabel = "Registrar",
                    bg = when {
                        overdue -> Rose50
                        isCurrent && !paid -> Amber50
                        else -> White
                    },
                    border = when {
                        overdue -> Rose200
                        isCurrent && !paid -> Amber200
                        else -> Slate200
                    },
                    actionBg = if (overdue) Rose500 else Slate950,
                    onAction = { onMonthly(m) },
                    onUndo = { undoTarget = m },
                    compact = true,
                )
            }
        }
    }

    undoTarget?.let { target ->
        val what = if (target == ENROLLMENT) "la matrícula" else formatMonth(target)
        AlertDialog(
            onDismissRequest = { undoTarget = null },
            title = { Txt("¿Corregir pago?", size = 18.sp, weight = FontWeight.Black) },
            text = {
                Txt(
                    "El pago de $what de ${player.name} volverá a quedar como pendiente. Úsalo si lo registraste por error.",
                    size = 14.sp, color = Slate600, lineHeight = 20.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (target == ENROLLMENT) onUndoEnrollment() else onUndoMonthly(target)
                    undoTarget = null
                }) { Txt("Marcar como pendiente", size = 14.sp, weight = FontWeight.Bold, color = Rose600) }
            },
            dismissButton = {
                TextButton(onClick = { undoTarget = null }) { Txt("Cancelar", size = 14.sp, weight = FontWeight.Bold) }
            },
            containerColor = White,
        )
    }
}

private const val ENROLLMENT = "matricula"

@Composable
private fun PaymentRow(
    title: String,
    subtitle: String,
    paid: Boolean,
    paidLabel: String,
    actionLabel: String,
    bg: Color,
    border: Color,
    actionBg: Color,
    onAction: () -> Unit,
    onUndo: () -> Unit,
    compact: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().card(R16, bg = bg, border = border).padding(if (compact) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(title, size = 14.sp, weight = FontWeight.Black)
            Txt(subtitle, Modifier.padding(top = 2.dp), size = 12.sp, color = Slate500)
        }
        Spacer(Modifier.width(8.dp))
        if (paid) {
            // Tocar el pago permite corregirlo si se registró por error.
            Row(
                Modifier.clip(CircleShape).clickable(onClick = onUndo).padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Chip(paidLabel, Emerald100, Emerald700)
                Icon(Ic.edit, "Corregir pago", Modifier.padding(start = 6.dp).size(16.dp), tint = Slate400)
            }
        } else {
            AppButton(actionLabel, onAction, bg = actionBg, fg = White, vertical = 8.dp, size = 12.sp, shape = CircleShape)
        }
    }
}
