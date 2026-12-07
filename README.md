# Janua — Gestión deportiva (Android)

App Android en **Kotlin + Jetpack Compose** construida a partir del mockup de Figma
"Aplicación de gestión deportiva".

## 1. Conectar Firebase (una sola vez)

La app guarda los datos en la nube con **Firebase Authentication** (cuentas) y
**Cloud Firestore** (base de datos). Sin este paso el proyecto **no compila**.

1. Entra a https://console.firebase.google.com con tu cuenta de Google → **Crear proyecto**
   (por ejemplo `tactica`). Google Analytics es opcional.
2. En el proyecto: ícono de **Android** → *Registrar app*:
   - Nombre del paquete: `com.juandiego.tactica` (tiene que ser exactamente ese)
   - Apodo: Táctica → **Registrar app**
3. Descarga **google-services.json** y cópialo dentro de la carpeta `Tactica/app/`
   (al lado de `build.gradle.kts` del módulo app). Los pasos del SDK que muestra la
   consola ya están hechos en el proyecto: dale *Siguiente* hasta terminar.
4. Menú izquierdo → **Compilación → Authentication → Comenzar** → pestaña *Método de acceso*
   → **Correo electrónico/contraseña** → Habilitar → Guardar.
5. Menú izquierdo → **Compilación → Firestore Database → Crear base de datos**
   → elige una ubicación (p. ej. `southamerica-east1` o `us-central`) → *Modo de producción*.
6. En Firestore → pestaña **Reglas** → pega el contenido de `firestore.rules` → **Publicar**. (Vuelve a publicarlas cada vez que cambie ese archivo.)
7. En Android Studio: **File → Sync Project with Gradle Files** y luego ▶ Run.

## 2. Cómo abrirla

1. Descomprime el .zip.
2. En Android Studio: **File → Open** y elige la carpeta `Tactica`.
3. Espera a que termine el *Gradle Sync* (la primera vez descarga dependencias).
   Si Android Studio sugiere actualizar el Android Gradle Plugin, puedes aceptar.
4. Ejecuta ▶ en un emulador o celular (Android 8.0 / API 26 o superior).

Crea una cuenta en la app con tu correo y una contraseña de al menos 6 caracteres.

## Arquitectura (Clean Architecture + MVVM)

```
app/src/main/java/com/juandiego/tactica/
├── domain/                      ← Reglas del negocio. Kotlin puro: sin Android ni Firebase
│   ├── model/                   Modelos: Team, Player, LiveMatch, Opponent, TeamRef...
│   ├── rules/                   Reglas puras: pagos, reloj y partido, equipo, recordatorios
│   ├── repository/              Contratos (interfaces): AuthRepository, TeamRepository...
│   └── usecase/                 Casos de uso: Login, CreateTeam, ShareTeam, SaveMatchResult...
├── data/                        ← Implementación de los contratos con Firebase
│   ├── remote/                  Conversión modelo ⇄ documento de Firestore
│   └── repository/              FirebaseAuthRepository, FirestoreTeamRepository...
├── di/                          ← Hilt: une cada contrato con su implementación
├── notifications/               ← Recordatorios diarios (WorkManager)
└── ui/                          ← Presentación (Jetpack Compose)
    ├── navigation/              Navegación: login → mis equipos → equipo
    ├── session/ auth/           Login y sesión
    ├── clubs/                   Mis equipos + cuenta (cerrar sesión, eliminar cuenta)
    ├── team/                    Equipo: inicio, agenda, plantilla, pagos, estadísticas, compartir
    ├── match/                   Partido en vivo
    └── components/ theme/       Componentes reutilizables y colores
```

**Flujo de dependencias:** `ui → domain ← data`. La interfaz solo habla con ViewModels; cada
ViewModel usa casos de uso; los casos de uso usan contratos del dominio; Hilt inyecta la
implementación de Firebase. Cambiar de backend solo exige otra implementación en `data/`.

**Pruebas:** `app/src/test` tiene pruebas JUnit de las reglas de pagos, del reloj y del partido,
de las reglas del equipo y de la conversión de datos. Ejecútalas con clic derecho en la carpeta
`test` → *Run 'Tests in ...'*.

## Funciones

- Cuentas con Firebase Authentication: registro, inicio de sesión, recuperar contraseña y **eliminar cuenta** (borra todos sus datos).
- Equipos de fútbol y voleibol: plantilla, disponibilidad, dorsales únicos, agenda, historial.
- **Pagos** con historial completo desde el mes de ingreso de cada jugador (matrícula y mensualidades en COP).
- **Partido en vivo** contra *cualquier equipo* (nombre libre) o contra un **equipo registrado en Janua**; en ese caso el resultado aparece también en el historial del rival.
- **Reloj** basado en la hora real: en fútbol se elige la duración de cada tiempo y el reloj se detiene solo al cumplirse.
- **Compartir equipo** con asistentes por correo (pueden editar; solo el dueño elimina o cambia accesos).
- **Recordatorios diarios** (7:00 a. m.): actividades de hoy y mañana, y jugadores con pagos vencidos.
- Botón de **datos de ejemplo** (4 equipos con jugadores) solo en la versión *debug*.

## Notas

- **Datos en la nube:** cada usuario tiene `users/{uid}/teams/{teamId}` en Firestore, con un
  documento por equipo (plantilla, pagos, agenda e historial). Firestore guarda una copia
  local, así que la app funciona sin internet y sincroniza al reconectarse.
- **Sesión:** Firebase la recuerda; al abrir la app entras directo hasta que cierres sesión en *Mi cuenta*.
- **Escudos:** se reducen a 256 px y se guardan en Base64 dentro del documento del equipo,
  así no hace falta Firebase Storage (que exige plan de pago).
- El **partido en vivo** se guarda en `users/{uid}/liveMatches/{teamId}` cada vez que se
  registra una acción (no cada segundo). El reloj guarda la hora real en que arrancó, así que
  si la app se cierra sigue exacto, y nunca pasa del tiempo reglamentario.
- Arquitectura: app Android (Clean Architecture + MVVM + Hilt) como cliente y Firebase como
  backend en la nube (BaaS).
- Reglas implementadas: fútbol con 11 titulares y 5 cambios; voleibol con 6 en cancha,
  6 cambios por set, sets a 25 (el 5.º a 15) con diferencia de 2, gana quien llega a 3 sets,
  y reemplazos de líbero aparte.
- Estado de pago: *Vencido* si falta la matrícula o hay meses anteriores sin pagar;
  *Próximo a pagar* desde el día 20 si falta el mes actual; *Pendiente* antes del 20.
