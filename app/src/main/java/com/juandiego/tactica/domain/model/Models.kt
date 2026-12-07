package com.juandiego.tactica.domain.model

/*
 * Capa de DOMINIO: modelos del negocio en Kotlin puro.
 * No dependen de Android, Compose ni Firebase, por eso se pueden probar con JUnit.
 */

enum class Sport(val label: String) { FUTBOL("Fútbol"), VOLEIBOL("Voleibol") }

enum class PaymentStatus { AL_DIA, PROXIMO, VENCIDO, PENDIENTE }

data class PaymentRecord(val month: String, val paid: Boolean, val paidDate: String? = null)

data class PlayerPayments(
    val enrollmentPaid: Boolean,
    val enrollmentDate: String? = null,
    val enrollmentAmount: Int,
    val monthlyAmount: Int,
    val monthlyFees: List<PaymentRecord> = emptyList(),
)

data class Player(
    val id: Long,
    val name: String,
    val number: Int,
    val position: String,
    val available: Boolean,
    val payments: PlayerPayments,
    /** Mes de ingreso (AAAA-MM): desde aquí se cobran las mensualidades. */
    val joinedMonth: String? = null,
)

enum class EventType(val label: String) { ENTRENAMIENTO("Entrenamiento"), PARTIDO("Partido") }

data class TeamEvent(
    val id: Long,
    val type: EventType,
    val title: String,
    val date: String, // AAAA-MM-DD
    val time: String, // HH:MM
    val location: String,
)

/** Resultado de un partido terminado, visto desde el equipo dueño del historial. */
data class Match(
    val id: Long,
    val opponent: String,
    val date: String,
    val ours: Int,
    val theirs: Int,
    val endReason: String? = null,
    /** Clave del rival si es un equipo registrado en Janua. */
    val opponentKey: String? = null,
    /** true si lo registró el otro equipo (llegó a nuestro historial). */
    val reportedByOpponent: Boolean = false,
)

/** Identifica un equipo: los equipos viven en la cuenta de su dueño. */
data class TeamRef(val ownerUid: String, val teamId: Long) {
    val key: String get() = "$ownerUid-$teamId"

    companion object {
        fun fromKey(key: String): TeamRef? {
            val dash = key.lastIndexOf('-')
            if (dash <= 0) return null
            val id = key.substring(dash + 1).toLongOrNull() ?: return null
            return TeamRef(key.substring(0, dash), id)
        }
    }
}

data class Team(
    val id: Long,
    val sport: Sport,
    val name: String,
    val category: String,
    val logo: String? = null, // escudo en Base64 (JPEG pequeño)
    val enrollmentFee: Int = DEFAULT_ENROLLMENT,
    val monthlyFee: Int = DEFAULT_MONTHLY,
    val players: List<Player> = emptyList(),
    val events: List<TeamEvent> = emptyList(),
    val matches: List<Match> = emptyList(),
    val ownerUid: String = "",
    val ownerName: String = "",
    /** Asistentes con acceso al equipo. */
    val memberUids: List<String> = emptyList(),
    val memberEmails: List<String> = emptyList(),
) {
    val ref: TeamRef get() = TeamRef(ownerUid, id)
    fun isOwner(uid: String?): Boolean = uid != null && uid == ownerUid
}

/** Equipo visible en el directorio público de Janua (para elegirlo como rival). */
data class PublicTeam(
    val key: String,
    val name: String,
    val sport: Sport,
    val category: String,
    val ownerName: String,
    val logo: String? = null,
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
)

/** Aviso de que otro equipo creó un partido contra este y lo podemos registrar juntos. */
data class SharedMatchInvite(
    /** Equipo que creó el partido (el partido vive en sus datos). */
    val home: TeamRef,
    val name: String,
    val logo: String? = null,
)

data class User(val uid: String, val name: String, val email: String)

/** Datos del formulario de crear/editar equipo. */
data class TeamInput(
    val name: String,
    val sport: Sport,
    val category: String,
    val logo: String?,
    val enrollmentFee: Int,
    val monthlyFee: Int,
)

// ─── Partido en vivo ─────────────────────────────────────────────────────────

enum class Side { OURS, THEIRS }

data class LiveEvent(
    val id: Long,
    val second: Int,
    val team: Side,
    val kind: String,
    val player: String? = null,
    val playerOut: String? = null,
    val playerIn: String? = null,
    val setNumber: Int? = null,
)

data class SetScore(val ours: Int, val theirs: Int)

enum class MatchStatus { READY, LIVE, PAUSED, ENDED }

/** Rival de un partido: un nombre libre o un equipo registrado en Janua. */
data class Opponent(
    val name: String,
    val teamKey: String? = null,
    val logo: String? = null,
) {
    val isRegistered: Boolean get() = teamKey != null
}

/**
 * Partido en vivo. El reloj no cuenta "ticks": guarda los segundos acumulados
 * ([elapsedBase]) y la hora real en que se reanudó ([runningSince]). Así el tiempo es
 * exacto aunque la app se cierre o el celular entre en reposo.
 */
data class LiveMatch(
    val opponent: Opponent,
    val sport: Sport,
    val status: MatchStatus = MatchStatus.READY,
    val elapsedBase: Int = 0,
    val runningSince: Long? = null,
    /** Minutos por tiempo en fútbol (p. ej. 45). En voleibol no aplica. */
    val periodMinutes: Int = DEFAULT_PERIOD_MINUTES,
    /** true cuando el reloj se detuvo solo al cumplirse el tiempo del periodo. */
    val periodEnded: Boolean = false,
    val ours: Int = 0,
    val theirs: Int = 0,
    val sets: List<SetScore> = emptyList(),
    val events: List<LiveEvent> = emptyList(),
    val lineup: List<Long> = emptyList(),
    /** Alineación del rival cuando él también registra el partido desde su app. */
    val theirLineup: List<Long> = emptyList(),
    /** Usuarios del equipo rival (dueño y asistentes) que pueden registrar este partido. */
    val rivalUids: List<String> = emptyList(),
    val period: Int = 1,
    val endReason: String? = null,
    val saved: Boolean = false,
) {
    fun elapsed(now: Long): Int =
        elapsedBase + (runningSince?.let { ((now - it) / 1000).toInt().coerceAtLeast(0) } ?: 0)
}

/** Recordatorio para la notificación diaria. */
data class Reminder(val teamName: String, val text: String)

/** Error de negocio con un mensaje listo para mostrar al usuario. */
class DomainException(message: String) : Exception(message)

fun String.firstName(): String = trim().split(" ").firstOrNull().orEmpty()

/** Valores por defecto en pesos colombianos; cada equipo puede cambiarlos. */
const val DEFAULT_ENROLLMENT = 100_000
const val DEFAULT_MONTHLY = 60_000
const val DEFAULT_PERIOD_MINUTES = 45
val PERIOD_MINUTE_OPTIONS = listOf(20, 25, 30, 35, 40, 45)
