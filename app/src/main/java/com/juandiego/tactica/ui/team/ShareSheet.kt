package com.juandiego.tactica.ui.team

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.ui.components.*
import com.juandiego.tactica.ui.theme.*

/** El dueño da acceso al equipo a asistentes o coordinadores con cuenta en Janua. */
@Composable
fun ShareSheet(
    team: Team,
    busy: Boolean,
    error: String?,
    onAdd: (email: String) -> Unit,
    onRemove: (uid: String) -> Unit,
    onClose: () -> Unit,
) {
    var email by remember { mutableStateOf("") }

    Sheet("Compartir equipo", onClose) {
        Notice(
            "Los asistentes pueden ver y editar la plantilla, los pagos, la agenda y registrar partidos. " +
                "Solo tú puedes eliminar el equipo o cambiar quién tiene acceso.",
            Sky50,
            Sky800,
        )
        Field(
            "Correo del asistente",
            email,
            { email = it },
            placeholder = "asistente@email.com",
            keyboardType = KeyboardType.Email,
        )
        if (error != null) Notice(error, Rose50, Rose700)
        AppButton(
            if (busy) "Agregando…" else "Dar acceso",
            onClick = {
                onAdd(email)
                email = ""
            },
            modifier = Modifier.fillMaxWidth(),
            bg = team.sport.accent,
            fg = Slate950,
            enabled = !busy && email.contains("@"),
        )

        SectionTitle("Con acceso", Modifier.padding(top = 24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MemberRow(name = team.ownerName.ifBlank { "Dueño" }, detail = "Dueño del equipo", onRemove = null)
            team.memberUids.forEachIndexed { index, uid ->
                MemberRow(
                    name = team.memberEmails.getOrNull(index) ?: "Asistente",
                    detail = "Asistente",
                    onRemove = if (busy) null else ({ onRemove(uid) }),
                )
            }
            if (team.memberUids.isEmpty()) {
                Txt("Aún no has compartido este equipo.", size = 13.sp, color = Slate500)
            }
        }
    }
}

@Composable
private fun MemberRow(name: String, detail: String, onRemove: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().card(R12).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Slate100), contentAlignment = Alignment.Center) {
            Txt(name.take(1).uppercase(), size = 14.sp, weight = FontWeight.Black, color = Slate600)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(name, size = 14.sp, weight = FontWeight.Black, maxLines = 1)
            Txt(detail, size = 12.sp, color = Slate500)
        }
        if (onRemove != null) {
            Chip("Quitar", Rose50, Rose700, onClick = onRemove)
        }
    }
}
