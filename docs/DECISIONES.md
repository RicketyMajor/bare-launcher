# Decisiones técnicas

Formato ADR corto: contexto · decisión · alternativas · consecuencias. Más reciente arriba.

## ADR-011 — `ajustes.json` encima del `reglas.json` del APK

- **Contexto:**
  - F3 permite editar en el teléfono los modos de las apps, las esperas, los perfiles de Instagram (D4), las fijas y los atajos.
  - Hasta ahora `reglas.json` iba en el APK, en solo lectura (ADR-006). Cada build suele agregarle reglas nuevas (en las utilidades llegaron `inicio.reloj` e `inicio.whatsapp`).
  - El @ del perfil de Instagram nunca va al repo.
- **Decisión:**
  - `reglas.json` sigue en el APK y es la base.
  - Los cambios del usuario van en `files/ajustes.json`, con solo las claves editables: `modos` (app por app, solo el modo), `espera_motivo_s`, `espera_relajar_min`, `perfiles_instagram`, `fijas`, `atajos` y el `pendiente` de la espera para relajar.
  - Al cargar, Bare aplica `ajustes.json` encima de la base y obtiene las reglas efectivas (`StateFlow<Rules>` en `AppContainer`).
  - Se exporta `Documents/Bare/ajustes.json` por MediaStore (como las notas, ADR-007) y se importa con el selector del sistema (`ACTION_OPEN_DOCUMENT`); ninguno de los dos pide permisos.
  - Si `ajustes.json` no se puede leer, se usan solo las reglas del APK y se muestra el error.
- **Alternativas:**
  - Copiar `reglas.json` al teléfono en el primer arranque y editar esa copia (lo que decía la SPEC §7): las reglas nuevas de builds futuros no llegarían sin mezclarlas a mano, y una funcionalidad podría quedar muda sin aviso.
  - Guardar los ajustes en Room: rompe "reglas como datos" (principio 6) y complica exportar.
  - Un editor del JSON completo en el teléfono: fácil de romper desde un teclado de teléfono.
- **Consecuencias:**
  - Los alias, nombres, reglas de avisos y del reloj siguen editándose solo en el repo.
  - Exportar entrega `ajustes.json`, no el `reglas.json` completo.
  - Una app de `modos` que se desinstala se conserva en el archivo, y vuelve con su modo si se reinstala.

## ADR-010 — Avisos en Room como única fuente de verdad, sin respaldo de Android

- **Contexto:**
  - Inicio tiene que mostrar los avisos aunque HyperOS mate el proceso.
  - Lo visto, el contador de re-avisos y los avisos `abrir_con` (que Bare retira de la bandeja) no se pueden reconstruir desde `getActiveNotifications()`.
  - `:avisos` muestra 7 días de historial.
  - El manifest no declaraba `allowBackup`, así que Android respaldaba la base de datos de la app en Google Drive.
- **Decisión:**
  - Tabla `aviso` en Room (`AppDatabase` v2, `AutoMigration` 1 → 2), escrita solo por el listener a través de `Avisos`. Inicio y `:avisos` la observan como `Flow`.
  - Guarda remitente y texto, porque las filas y el historial los muestran. Los resueltos se purgan a los 7 días.
  - El `contentIntent` no se puede persistir: vive en un mapa en memoria. Al reconectar, `resync` lo reconstruye y resuelve los avisos cuya notificación desapareció mientras Bare estaba muerto.
  - `android:allowBackup="false"`: nada del contenido sale del teléfono (principio 7).
- **Alternativas:**
  - Estado en memoria derivado de `activeNotifications`, con Room solo para el historial: dos fuentes de verdad que sincronizar.
  - Solo memoria: se pierden lo visto, el historial y los avisos `abrir_con` cada vez que muere el proceso.
  - Room sin texto: tras la muerte del proceso, las filas mostrarían "mensaje nuevo" y el historial perdería su utilidad.
- **Consecuencias:**
  - Las notas tampoco se respaldan en Google Drive; siguen exportándose a `Documents/Bare/notas.md` (ADR-007).
  - El texto de los mensajes queda en el almacenamiento privado de Bare hasta 7 días. Nunca se escribe en logcat ni en `:avisos-debug`.
  - La transferencia directa entre teléfonos de Android 12+ todavía puede copiar los datos de la app. Es un traspaso local que inicia el usuario y se acepta.

## ADR-009 — Inicio al desbloquear con `ACTION_USER_PRESENT` y "Mostrar sobre otras apps"

- **Contexto:**
  - M2 pide que, al desbloquear con un alta pendiente, se vea inicio. Desde F2, solo si el alta está **sin ver** (`docs/diseno/F2.md`).
  - Desde Android 10, una app en segundo plano no puede abrir actividades salvo que tenga una exención. Ser un `NotificationListenerService` no es una exención.
  - HyperOS agrega su propio permiso: "mostrar ventanas emergentes mientras se ejecuta en segundo plano".
- **Decisión:**
  - El listener registra un receptor dinámico de `ACTION_USER_PRESENT` en `onListenerConnected` y lo des-registra en `onListenerDisconnected`.
    - `USER_PRESENT` no se puede declarar en el manifest; el listener sí vive mientras el acceso a notificaciones está activo.
  - Al recibirlo, si hay un alta sin ver y `mostrar_al_desbloquear` está activo, abre `HomeActivity` con `FLAG_ACTIVITY_NEW_TASK`.
  - La exención viene de `SYSTEM_ALERT_WINDOW` (`appops set … SYSTEM_ALERT_WINDOW allow`) y del permiso de HyperOS (operación `10021`, a confirmar en el teléfono). Los dos se conceden en `setup-device.ps1`.
- **Alternativas:**
  - Notificación con `fullScreenIntent`: Android 14 la limita a llamadas y alarmas, y desde la pantalla de bloqueo no lleva a inicio.
  - Servicio de accesibilidad: fuera de alcance en v1 (M6).
  - No implementarlo y confiar solo en el re-aviso. La SPEC lo acepta como respaldo, y queda como plan B si HyperOS bloquea el inicio.
- **Consecuencias:**
  - Dos accesos especiales más en la puesta en marcha.
  - Bare es la app HOME, y es posible que el sistema la exima por eso; no está verificado. Se prueba primero sin los permisos y se documenta el resultado en `DISPOSITIVO.md`.
  - Si el inicio queda bloqueado, el receptor no hace nada, el re-aviso sigue cubriendo el caso y el criterio de M2 se cierra documentándolo.
- **Resultado en el teléfono (2026-11-08):** AOSP ya exime a Bare por ser HOME; lo que bloquea es HyperOS. Basta la operación `10021`; `SYSTEM_ALERT_WINDOW` no hace falta y se quitó del manifiesto. Detalle en `DISPOSITIVO.md` § "Hallazgos de la Fase 2".

## ADR-008 — Re-aviso con una sola alarma exacta de `AlarmManager`

- **Contexto:**
  - M2 pide re-avisar un alta sin ver a los 10, 30 y 70 min (`docs/diseno/F2.md`), con ±2 min de precisión y respetando el silencio de 23:00–07:30.
  - El re-aviso hace falta justo cuando la pantalla está apagada y el teléfono entra en Doze.
  - La SPEC §8 deja abierta la elección entre `AlarmManager` sin alarmas exactas y un temporizador dentro del listener.
  - El teléfono tiene Android 14 (SDK 34) y Bare se instala por adb, no por Play Store.
- **Decisión:**
  - Una sola alarma `RTC_WAKEUP` programada en el próximo vencimiento entre todos los alta sin ver (`Realert.nextAt`).
    - Cuando suena, `RealertReceiver` publica una notificación con todo lo vencido, avanza el paso de cada aviso incluido y reprograma.
    - Cada evento que cambia los avisos (llega, se ve, se retira) reprograma.
  - Con `canScheduleExactAlarms()` se usa `setExactAndAllowWhileIdle`; si no, `setAndAllowWhileIdle`.
  - Permiso `USE_EXACT_ALARM`: Android 13+ lo concede al instalar. Play Store restringe su uso a apps de alarma y calendario, pero Bare no se distribuye ahí.
  - Sin receptor de `BOOT_COMPLETED`: tras un reinicio, el sistema vuelve a conectar el listener y `onListenerConnected` reprograma desde Room.
- **Alternativas:**
  - `setAndAllowWhileIdle` solo, sin permiso: en Doze las alarmas inexactas se agrupan en ventanas de mantenimiento y se pueden atrasar mucho más que ±2 min;
  - `SCHEDULE_EXACT_ALARM`: en Android 14 viene denegado y hay que concederlo a mano o con `appops`, un paso más en la puesta en marcha;
  - un temporizador (coroutine o `Handler`) en el proceso del listener: con la CPU dormida no despierta;
  - WorkManager: inexacto, y su programación mínima no garantiza los minutos;
  - una alarma por aviso: varias vibraciones seguidas cuando llegan avisos cercanos, y más estado que limpiar.
- **Consecuencias:**
  - Los avisos cercanos se agrupan en una sola vibración, y un aviso puede re-avisarse un poco antes de su paso exacto (nunca después).
  - Si Bare se distribuyera por Play Store algún día, habría que cambiar a `SCHEDULE_EXACT_ALARM`.
  - Si HyperOS atrasa igual las alarmas de Bare, la siguiente palanca es `dumpsys deviceidle whitelist +dev.ricketymajor.bare` en `setup-device.ps1` (SPEC 9.2).

## ADR-007 — Exportar las notas con MediaStore, reescribiendo `notas.md`

- **Contexto:** M1 pide que las notas aparezcan en `Documents/Bare/notas.md`, para sincronizarlas con Syncthing o copiarlas al PC. Android 11+ limita el acceso al almacenamiento compartido.
- **Decisión:** MediaStore (`RELATIVE_PATH = Documents/Bare/`), sin permisos. Cada cambio (guardar, marcar hecha, borrar) reescribe el archivo completo desde Room, como lista de tareas Markdown (`- [ ] 2026-11-07 14:22 · texto`), con las más recientes arriba. En el teléfono, el tipo `text/markdown` deja el nombre como `notas.md` y la escritura en modo `wt` recorta el archivo al borrar (verificado el 2026-11-07).
- **Alternativas:**
  - una carpeta elegida con SAF: sobrevive a una desinstalación, pero agrega un paso a la puesta en marcha;
  - `MANAGE_EXTERNAL_STORAGE`: excesivo;
  - solo agregar líneas al final: el modo append de MediaStore no es confiable, y el archivo no reflejaría las notas hechas ni las borradas.
- **Consecuencias:**
  - El archivo es un espejo de Room: una nota borrada en Bare también desaparece de `notas.md`.
  - Tras desinstalar Bare, la instalación nueva ya no es dueña del archivo anterior y MediaStore crea `notas (1).md`.
  - Con `exportar_notas: false` no se escribe nada.

## ADR-006 — `reglas.json` en solo lectura desde F1

- **Contexto:** desde el 2026-11-07 Bare es la pantalla de inicio diaria. Sin modos, YouShorts y las demás apps bloqueadas aparecerían al escribir. Los alias (`correo`, `wsp`) y los nombres en español de apps con etiqueta en inglés (`ajustes`, `fotos`) se necesitan a diario. La spec deja `reglas.json` para F3.
- **Decisión:** F1 empaqueta `assets/reglas.json` con las secciones `general` y `apps` (modos del inventario aprobado y alias). Se lee con kotlinx.serialization y se ignoran las claves desconocidas. Se agrega la clave `general.modo_por_defecto` (`oculta`; SPEC 4.2: "todo lo demás"). Si nunca se cargó una versión válida, todas las apps quedan `libre` para que inicio siga siendo usable.
- **Alternativas:** dejar todo en F3, con las apps bloqueadas visibles durante un mes; una lista fija en el código, que rompe el principio 6.
- **Consecuencias:** F3 agrega sobre el mismo modelo la edición, la exportación e importación, la espera para relajar y `:ajustes`. En F1, `con-motivo` y `micro-app` se comportan como `libre`.

## ADR-005 — Build diario: release + compilación AOT, sin baseline profile

- **Contexto:** M0 pide arranque en frío < 500 ms y `gm` → Gmail < 300 ms. El build debug tarda 2,2–2,9 s en frío porque Compose corre sin optimizar. Bare se instala por adb en un solo teléfono.
- **Decisión:** build release (R8 + `shrinkResources`) firmado con la clave debug local. Tras cada instalación, `adb shell cmd package compile -m speed -f dev.ricketymajor.bare` (lo hace `scripts/setup-device.ps1`). Primera medición: 516 ms de mediana, con las etiquetas de las apps todavía cargadas en el hilo principal.
- **Alternativas:** baseline profile con un módulo macrobenchmark (lo que recomienda Google para apps distribuidas; agrega un segundo módulo); build debug a diario (lento).
- **Consecuencias:** `:avisos-debug` solo existe en el build debug, que se instala cuando hace falta (misma firma: `install -r` funciona en ambos sentidos). Si algún día se distribuye la app, reevaluar el baseline profile.

## ADR-004 — Ranura de VPN: Bare siempre activa, Tailscale a demanda

- **Contexto:** en el teléfono, Tailscale es la VPN siempre activa (`always_on_vpn_app = com.tailscale.ipn`). Android admite una sola VPN, y el filtro DNS de M5 es un `VpnService`.
- **Decisión:** en la Fase 5, Bare pasa a ser la VPN siempre activa. Tailscale se enciende a mano solo cuando el usuario necesita llegar a sus equipos; mientras está encendido, el filtro queda suspendido.
- **Alternativas:** filtrar con el DNS de Tailscale y NextDNS, excluyendo a Bare del túnel (depende de un servicio externo y saca el filtro de Bare); DNS privado con filtro (afectaría también a las micro-apps).
- **Consecuencias:** M5 debe detectar cuando otra VPN le quita la ranura (`onRevoke`) y mostrarlo en inicio, para que el filtro no quede apagado sin que el usuario lo note.

## ADR-003 — Tipografía: JetBrains Mono

- **Contexto:** la spec (5.1) pide una fuente monoespaciada libre incluida en la app, compartida con Spindle.
- **Decisión:** JetBrains Mono (OFL 1.1), en toda la interfaz.
- **Alternativas:** IBM Plex Mono (más cálida), Hack (la de μLauncher).
- **Consecuencias:** legible en tamaños chicos, con tildes y ñ completas. Spindle usa la misma.

## ADR-002 — applicationId `dev.ricketymajor.bare`

- **Contexto:** los permisos especiales, la VPN y los enlaces verificados quedan atados al paquete; cambiarlo después obliga a repetir la puesta en marcha.
- **Decisión:** `dev.ricketymajor.bare`; Spindle sería `dev.ricketymajor.spindle` (destino del `ACTION_SEND` de pedidos).
- **Alternativas:** `cl.alonso.bare`, `app.bare.launcher`.
- **Consecuencias:** `setup-device.ps1` y las reglas usan este paquete.

## ADR-001 — Esqueleto propio, sin fork de launcher

- **Contexto:** spec §14: las funciones de Bare (avisos, micro-apps, filtro DNS, estética de terminal) difieren demasiado de cualquier launcher existente.
- **Decisión:** proyecto Compose propio; cada módulo parte de código de referencia en `refs/`.
- **Alternativas:** fork de Olauncher/mLauncher o Kvaesitso.
- **Consecuencias:** más trabajo inicial; menos código ajeno que mantener.
