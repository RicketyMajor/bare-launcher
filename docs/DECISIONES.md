# Decisiones técnicas

Formato ADR corto: contexto · decisión · alternativas · consecuencias. Más reciente arriba.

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
