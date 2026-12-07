package com.juandiego.tactica.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.juandiego.tactica.ui.auth.AuthScreen
import com.juandiego.tactica.ui.clubs.ClubHubScreen
import com.juandiego.tactica.ui.session.SessionViewModel
import com.juandiego.tactica.ui.team.TeamScreen

private const val CLUBS = "clubs"
private const val TEAM = "team/{ownerUid}/{teamId}"

private fun teamRoute(ownerUid: String, teamId: Long) = "team/$ownerUid/$teamId"

/** Raíz de la app: login si no hay sesión; si la hay, "Mis equipos" → equipo. */
@Composable
fun JanuaNavHost(session: SessionViewModel = hiltViewModel()) {
    val user by session.user.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? ComponentActivity

    // Iconos claros en la barra de estado sobre el login (fondo oscuro), oscuros en el resto.
    val darkScreen = user == null
    LaunchedEffect(darkScreen) {
        val transparent = android.graphics.Color.TRANSPARENT
        val style = if (darkScreen) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    val current = user
    if (current == null) {
        AuthScreen()
        return
    }

    // Permiso de notificaciones (Android 13+) para los recordatorios diarios.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(current.uid) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // key(uid): al cambiar de cuenta se reinicia la navegación y sus ViewModels.
    key(current.uid) {
        val nav = rememberNavController()
        NavHost(navController = nav, startDestination = CLUBS) {
            composable(CLUBS) {
                ClubHubScreen(onOpenTeam = { ref -> nav.navigate(teamRoute(ref.ownerUid, ref.teamId)) })
            }
            composable(
                route = TEAM,
                arguments = listOf(
                    navArgument("ownerUid") { type = NavType.StringType },
                    navArgument("teamId") { type = NavType.LongType },
                ),
            ) {
                TeamScreen(user = current, onBack = { nav.popBackStack() })
            }
        }
    }
}
