package com.juandiego.tactica.ui.clubs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juandiego.tactica.domain.model.PaymentStatus
import com.juandiego.tactica.domain.model.Sport
import com.juandiego.tactica.domain.model.Team
import com.juandiego.tactica.domain.model.TeamRef
import com.juandiego.tactica.domain.rules.paymentStatus
import com.juandiego.tactica.BuildConfig
import com.juandiego.tactica.ui.team.TeamFormSheet
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.shape.CircleShape
import com.juandiego.tactica.domain.model.firstName

import com.juandiego.tactica.ui.components.*
import com.juandiego.tactica.ui.theme.*

/** "Mis equipos": equipos propios y compartidos, crear equipo y opciones de cuenta. */
@Composable
fun ClubHubScreen(onOpenTeam: (TeamRef) -> Unit, vm: ClubsViewModel = hiltViewModel()) {
    val user = vm.user ?: return
    val teams = vm.teams
    val loading = vm.loading
    val error = vm.error
    var showCreate by remember { mutableStateOf(false) }
    var showAccount by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Stone50)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 40.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppLogo(onDark = false, size = 44.dp, modifier = Modifier.weight(1f))
            Chip("Mi cuenta", Slate200, Slate600, icon = Ic.person, onClick = { showAccount = true })
        }
        Spacer(Modifier.height(40.dp))

        Txt("TU ESPACIO DEPORTIVO", size = 12.sp, weight = FontWeight.Bold, color = Slate400, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        Txt("Hola, ${user.name.firstName()}", size = 30.sp, weight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        Txt(
            if (teams.isNotEmpty()) "Elige el equipo que quieres gestionar o crea uno nuevo."
            else "Crea tu primer equipo para empezar a organizar la temporada.",
            size = 14.sp,
            color = Slate500,
            lineHeight = 21.sp,
        )
        Spacer(Modifier.height(32.dp))

        if (error != null) {
            Column(Modifier.fillMaxWidth().card(R16, bg = Rose50, border = Rose200).padding(16.dp)) {
                Txt(error, size = 14.sp, weight = FontWeight.SemiBold, color = Rose700, lineHeight = 20.sp)
                AppButton("Reintentar", vm::retry, Modifier.padding(top = 12.dp), vertical = 10.dp)
            }
        } else if (loading) {
            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Slate950)
            }
        } else if (teams.isEmpty()) {
            Column(Modifier.fillMaxWidth().shadow(12.dp, R24).clip(R24).background(Slate950).padding(24.dp)) {
                Box(Modifier.size(56.dp).clip(R16).background(Lime300), contentAlignment = Alignment.Center) {
                    Icon(Ic.plus, null, Modifier.size(28.dp), tint = Slate950)
                }
                Spacer(Modifier.height(32.dp))
                Txt("Crea tu primer equipo", size = 24.sp, weight = FontWeight.Black, color = White)
                Spacer(Modifier.height(8.dp))
                Txt(
                    "Configura el deporte, nombre y categoría. Después podrás añadir jugadores, agenda y resultados.",
                    size = 14.sp, color = Slate400, lineHeight = 21.sp,
                )
                AppButton(
                    "Crear mi equipo", { showCreate = true },
                    Modifier.fillMaxWidth().padding(top = 24.dp), bg = Lime300, fg = Slate950,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("Mis equipos", Modifier.weight(1f), size = 18.sp, weight = FontWeight.Black)
                    Chip("${teams.size} ${if (teams.size == 1) "equipo" else "equipos"}", Slate200, Slate500)
                }
                teams.forEach { team -> TeamCard(team, shared = !team.isOwner(user.uid)) { onOpenTeam(team.ref) } }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(R16)
                        .background(White)
                        .dashedBorder(Slate300, 16.dp)
                        .clickable { showCreate = true }
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ic.plus, null, Modifier.size(16.dp), tint = Slate600)
                    Spacer(Modifier.width(8.dp))
                    Txt("Crear otro equipo", size = 14.sp, weight = FontWeight.Black, color = Slate600)
                }
            }
        }

        vm.message?.let { msg ->
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().clip(R12).background(Slate100).clickable { vm.clearMessage() }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(msg, Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold, color = Slate600)
                Icon(Ic.close, "Cerrar", Modifier.size(16.dp), tint = Slate400)
            }
        }

        // Herramienta de desarrollo: no aparece en el APK de release.
        if (BuildConfig.DEBUG) {
            Spacer(Modifier.height(24.dp))
            AppButton(
                "Cargar equipos y jugadores de ejemplo (debug)",
                vm::seedDemo,
                Modifier.fillMaxWidth(),
                bg = Slate100, fg = Slate600, border = Slate300, size = 12.sp, vertical = 10.dp,
            )
        }
    }

    if (showCreate) {
        TeamFormSheet(
            title = "Crear equipo",
            initial = null,
            submitLabel = "Crear y entrar al equipo",
            onSubmit = { input ->
                showCreate = false
                vm.create(input)?.let(onOpenTeam)
            },
            onClose = { showCreate = false },
        )
    }

    if (showAccount) {
        AccountSheet(
            name = user.name,
            email = user.email,
            busy = vm.accountBusy,
            error = vm.accountError,
            onLogout = {
                showAccount = false
                vm.logout()
            },
            onDeleteAccount = vm::deleteAccount,
            onClose = {
                showAccount = false
                vm.clearAccountError()
            },
        )
    }
}

/** Datos de la cuenta, cerrar sesión y eliminar la cuenta con todos sus datos. */
@Composable
private fun AccountSheet(
    name: String,
    email: String,
    busy: Boolean,
    error: String?,
    onLogout: () -> Unit,
    onDeleteAccount: (password: String) -> Unit,
    onClose: () -> Unit,
) {
    var deleting by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmText by remember { mutableStateOf("") }

    Sheet("Mi cuenta", onClose) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 20.dp).clip(R16).background(Slate50).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Lime100), contentAlignment = Alignment.Center) {
                Txt(name.take(1).uppercase(), size = 18.sp, weight = FontWeight.Black, color = Lime800)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(name, size = 16.sp, weight = FontWeight.Black, maxLines = 1)
                Txt(email, size = 12.sp, color = Slate500, maxLines = 1)
            }
        }

        if (!deleting) {
            AppButton("Cerrar sesión", onLogout, Modifier.fillMaxWidth(), icon = Ic.logout)
            AppButton(
                "Eliminar mi cuenta",
                { deleting = true },
                Modifier.fillMaxWidth().padding(top = 12.dp),
                bg = Rose50, fg = Rose700, size = 13.sp,
            )
        } else {
            Notice(
                "Se borrarán para siempre tu cuenta, tus equipos, jugadores, pagos, agenda e historial. " +
                    "Los equipos que te compartieron seguirán siendo de sus dueños. Esta acción no se puede deshacer.",
                Rose50,
                Rose700,
            )
            Field("Tu contraseña", password, { password = it }, placeholder = "Para confirmar que eres tú", password = true)
            Field("Escribe ELIMINAR para confirmar", confirmText, { confirmText = it.uppercase() }, placeholder = "ELIMINAR")
            if (error != null) Notice(error, Rose50, Rose700)
            AppButton(
                if (busy) "Eliminando…" else "Eliminar mi cuenta definitivamente",
                { onDeleteAccount(password) },
                Modifier.fillMaxWidth(),
                bg = Rose600,
                enabled = !busy && password.isNotBlank() && confirmText == "ELIMINAR",
            )
            AppButton(
                "Cancelar",
                { deleting = false },
                Modifier.fillMaxWidth().padding(top = 12.dp),
                bg = Slate100, fg = Slate600,
            )
        }
    }
}

@Composable
private fun TeamCard(team: Team, shared: Boolean, onEnter: () -> Unit) {
    val alerts = team.players.count {
        val s = it.paymentStatus()
        s == PaymentStatus.VENCIDO || s == PaymentStatus.PROXIMO
    }
    Column(Modifier.fillMaxWidth().shadow(1.dp, R24).card(R24).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamBadge(team.sport, team.logo)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(team.name, size = 16.sp, weight = FontWeight.Black, maxLines = 1)
                Txt("${team.sport.label} · ${team.category}", Modifier.padding(top = 2.dp), size = 12.sp, color = Slate500, maxLines = 1)
                if (shared) {
                    Txt("Compartido por ${team.ownerName.ifBlank { "otro entrenador" }}", Modifier.padding(top = 2.dp), size = 11.sp, weight = FontWeight.Bold, color = Sky800, maxLines = 1)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Txt("${team.players.size} jugadores", size = 12.sp, color = Slate400)
                if (alerts > 0) {
                    Txt(
                        "$alerts pago${if (alerts > 1) "s" else ""} pendiente${if (alerts > 1) "s" else ""}",
                        Modifier.padding(top = 4.dp),
                        size = 12.sp, weight = FontWeight.Black, color = Amber600, align = TextAlign.End,
                    )
                }
            }
        }
        AppButton(
            if (shared) "Entrar al equipo" else "Entrar en mi equipo", onEnter,
            Modifier.fillMaxWidth().padding(top = 16.dp),
            bg = team.sport.accent, fg = Slate950, trailingIcon = Ic.chevron, vertical = 12.dp,
        )
    }
}
