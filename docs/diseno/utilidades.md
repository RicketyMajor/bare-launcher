# Diseño del bloque Utilidades

> 2026-11-08 · Aprobado por el usuario (casos borde de U1/U3 resueltos en la sesión 6) · Va **después de F2** y antes de F3 · Spec: `docs/SPEC.md` §5.4, D9

## Contexto

- El usuario pidió estas utilidades en la sesión 4, dentro del bloque "diseño y utilidad". No están en la SPEC, salvo los contactos (D9, previstos para F6 como opcionales).
- Las apps fijas y los atajos de ese mismo bloque se adelantaron a F2 (`docs/diseno/F2.md`).
- Lo visual de inicio queda como está. Las fricciones diarias se reevalúan cuando todo lo de la sesión 4 esté instalado.

## Alcance

| # | Utilidad | Resumen |
|---|---|---|
| U1 | Calculadora en la entrada | `12*1,19` muestra `= 14,28` |
| U2 | Comandos de sistema | `:linterna`, `:temporizador N`, `:alarma HH:MM`, `:wifi`, `:bluetooth`, `:datos` |
| U3 | Contactos (D9) | Escribir un nombre muestra el contacto, con `[llamar] [whatsapp]` |
| U4 | Próximo evento | La línea de info muestra el próximo evento del calendario |

**No incluye:**
- encender wifi, bluetooth o datos directamente: desde Android 10 una app no puede hacerlo, así que se abren los paneles del sistema;
- alarmas de Alarmy: Alarmy no recibe alarmas desde otras apps, y `:alarma` usa el Reloj del sistema.

## U1 — Calculadora

- **Se activa** sola cuando lo escrito tiene solo dígitos, operadores, paréntesis, espacios y coma o punto, con al menos un dígito y un operador. Un nombre de app nunca tiene esa forma.
- **Operadores:**
  - `+ - * / ^ ( )`;
  - `%` es porcentaje: `x%` = `x/100`, así que `200*19%` = 38;
  - menos unario.
- **Números:** se acepta coma o punto decimal. El resultado se muestra con coma, con hasta 10 cifras significativas y sin ceros sobrantes.
- **Pantalla:** una línea `= 14,28` (20 sp, blanco) arriba de los resultados. El pie cambia a `enter: copiar resultado`.
- **Enter** copia el resultado al portapapeles tal como se ve (con coma decimal) y muestra `copiado` por 2 s.
- **Expresión inválida o incompleta** (`12*`, `(3`, división por cero): no hay línea de resultado, y Enter no hace nada. Un texto con forma de cálculo nunca se guarda como nota.
- **Unidad:** `search/Calc.kt`, un parser de descenso recursivo con una función pura `evaluate(texto) → Double?`. No se agregan dependencias.

## U2 — Comandos de sistema

| Comando | Acción | Mensaje (2 s) |
|---|---|---|
| `:linterna` | Alterna la linterna (`CameraManager.setTorchMode`; el estado se lee con `TorchCallback`). Sin permisos | `linterna encendida` / `linterna apagada` |
| `:temporizador N` | `AlarmClock.ACTION_SET_TIMER` con `EXTRA_LENGTH = N·60` y `EXTRA_SKIP_UI` | `temporizador de N min` |
| `:alarma HH:MM` | `AlarmClock.ACTION_SET_ALARM` con `EXTRA_HOUR`, `EXTRA_MINUTES` y `EXTRA_SKIP_UI` | `alarma HH:MM` |
| `:wifi` | `Settings.Panel.ACTION_WIFI` | — |
| `:datos` | `Settings.Panel.ACTION_INTERNET_CONNECTIVITY` | — |
| `:bluetooth` | `Settings.ACTION_BLUETOOTH_SETTINGS` (no hay panel) | — |

- Los comandos aparecen en la lista de `:` y en `:ayuda`.
- Si el argumento es inválido (`:temporizador`, `:alarma 25:00`), se muestra el uso en gris: `uso: :temporizador <minutos>`.
- Permiso nuevo: `com.android.alarm.permission.SET_ALARM`, que es normal y se concede al instalar.
- A verificar en el teléfono: que el Reloj de HyperOS (`com.android.deskclock`) acepte `SET_TIMER` y `SET_ALARM` sin abrir su interfaz. **Verificado el 2026-11-08:** los acepta sin abrirla y sin selector.

### Próxima alarma del Reloj (agregado el 2026-11-08)

Hallazgo en el teléfono: el Reloj de HyperOS registra cada alarma **tres veces** como "próxima alarma" del sistema: 1 h antes, 15 min antes y a la hora real, todas con el mismo `showIntent`. Un temporizador se registra una vez, a la hora en que termina. Android solo expone la más cercana. Por eso `:alarma 23:58` se veía primero como `alarma 22:58`, luego como `alarma 23:43`, y un temporizador salía como `alarma`.

El Reloj guarda la alarma real en el ajuste del sistema `next_alarm_clock_formatted` (`Sun 23:58`). Cuando el Reloj creó la próxima alarma:
- si la hora del ajuste es igual a la próxima alarma + 0, 15 o 60 min → `alarma <hora del ajuste>`;
- si no coincide → `temporizador HH:MM`, con la hora en que termina;
- si el ajuste no se puede leer (Android 12+ restringe ajustes ocultos; se verifica al instalar) → como antes, `alarma HH:MM`.

El paquete, el nombre del ajuste y los adelantos van en `reglas.json` (`inicio.reloj`). La línea se recalcula con `ACTION_NEXT_ALARM_CLOCK_CHANGED` y con el `ACTION_TIME_TICK` que ya existe, porque el Reloj puede escribir el ajuste después del broadcast.

Límites:
- solo formato de 24 h (el del teléfono);
- un temporizador que termina justo 15 o 60 min antes de una alarma se muestra como esa alarma.

## U3 — Contactos (D9)

- **Datos:**
  - nombre y números de `ContactsContract`, solo de los contactos con teléfono;
  - se cargan en memoria al iniciar y se refrescan con un `ContentObserver`, sin sondeo;
  - nunca se escriben en Room ni en logs.
- **Búsqueda:** la misma normalización y el mismo prefijo de palabra que las apps (`search/`).
  - Los contactos van debajo de las apps, como máximo 3, con el formato `mamá · contacto`. Apps y contactos juntos nunca pasan de 6 (SPEC 5.4): con 2 contactos se ven hasta 4 apps. La lista de `:` también se corta en 6.
  - Un contacto nunca se abre solo, y mientras algún contacto coincide, tampoco se abre sola una app (escribir `ga` para un contacto no abre la Galería).
- **Acciones:** tocar el contacto, o Enter cuando ninguna app coincide **por prefijo** (se toma el primer contacto), despliega en línea:
  - `[llamar]`: `ACTION_DIAL` con el número, sin el permiso `CALL_PHONE`; queda a un toque de llamar;
  - `[whatsapp]`: el enlace `https://wa.me/<número>` con `setPackage`; el paquete y el enlace van en `inicio.whatsapp` de `reglas.json` (`{ "paquete": "com.whatsapp", "enlace": "https://wa.me/" }`; configuración, no código). El número va en formato E.164 (`PhoneNumberUtils.formatNumberToE164(n, "CL")`). Solo aparece si WhatsApp está instalado.
  - Si el contacto tiene varios números, se usa el principal o, si no hay, el primer número móvil.
- **Enter** (revisión del 2026-11-09): una app que coincide por prefijo se abre; si no hay, se despliega el primer contacto; si tampoco hay contacto, se abre la app que coincide de forma aproximada; si nada coincide, se guarda una nota. Antes, una coincidencia aproximada (`ana` → `canvas`) le ganaba al contacto.
- **Nota para F3:** abrir WhatsApp desde `[whatsapp]` ya es un motivo explícito ("escribirle a alguien"), así que no pasa por la pantalla de motivo.

## U4 — Próximo evento

- **Fuente:** `CalendarContract.Instances` en `[ahora, ahora + 24 h]`, de los calendarios visibles, sin los eventos de día completo. Se toma el primero que no ha empezado.
- **Línea propia** (revisión del 2026-11-09): en la pantalla normal el evento va en su propia línea de 14 sp, bajo la línea de info:
  - `alarma 07:30 · batería 64%`, y debajo `21:20 cálculo ii`;
  - si es mañana, `mañana 09:00 …`;
  - el título se recorta para caber en la línea (40 columnas).
  - Antes iba dentro de la línea de info, pero con una alarma puesta (Alarmy registra una casi siempre) le quedaban 11 columnas: `21:20 cálc…`, y un evento de mañana no cabía.
- **Próxima alarma:** cuando la "próxima alarma" la creó el calendario (`creatorPackage` con "calendar", ver `alarmText` en `home/InfoLine.kt`), se oculta, porque el evento ya tiene su lugar. `alarma` queda solo para alarmas reales.
- **Actualización:**
  - un `ContentObserver` sobre `CalendarContract.CONTENT_URI`;
  - además, con el `ACTION_TIME_TICK` que ya existe se vuelve a consultar cuando pasa la hora del evento mostrado, al conceder el permiso por primera vez y cada hora (la ventana de 24 h avanza).
- **Línea compacta** (con avisos): `02:22 · 21:20 cálculo… · 64%`, solo si cabe; si no, se omite.

## Permisos

| Permiso | Tipo | Cuándo se pide |
|---|---|---|
| `READ_CONTACTS` | En tiempo de ejecución | Junto con `POST_NOTIFICATIONS` (F2), la primera vez que se abre inicio |
| `READ_CALENDAR` | En tiempo de ejecución | Igual |
| `SET_ALARM` | Normal | Al instalar |

Si se niega uno, esa utilidad simplemente no aparece: sin contactos en los resultados, o sin evento en la línea de info. `:ayuda` explica cómo concederlo.

## Pruebas

- **`Calc`:**
  - precedencia, paréntesis, menos unario, `%` y `^`;
  - coma y punto decimal;
  - formato del resultado;
  - expresiones inválidas → `null`;
  - detección de "parece cálculo".
- **Comandos con argumentos:** parseo de `:temporizador N` y `:alarma HH:MM`, incluidos los inválidos.
- **Próxima alarma del Reloj:** alarma real con cada adelanto, temporizador, ajuste ilegible y otras apps.
- **Contactos:** búsqueda por prefijo con contactos de prueba y número E.164.
- **Próximo evento:** formato de la línea (hoy, mañana, recorte) y que se oculte la alarma creada por el calendario.

En el teléfono: cada comando, un contacto real con `llamar` y `whatsapp`, y un evento del calendario.

## Orden de entrega

Un commit por hito. 📲 = se instala.

1. Este diseño.
2. `Calc` con tests.
3. Calculadora en la entrada.
4. Comandos con argumentos: parseo y tests.
5. 📲 `:linterna`, `:temporizador`, `:alarma`, `:wifi`, `:bluetooth`, `:datos`.
6. Lectura de contactos y búsqueda, con tests.
7. 📲 Contactos en los resultados, con `[llamar] [whatsapp]`.
8. Próximo evento: consulta y formato, con tests.
9. 📲 Próximo evento en la línea de info y verificación.

## Resultados en el teléfono (2026-11-08 → 09)

Builds de las Tareas 5, 7 y 9 instalados con `scripts/setup-device.ps1`. Para los nombres de contacto y los títulos de eventos reales nunca se imprimió el texto: los prefijos se armaron dentro del script y solo se mostraron conteos y marcadores. El único evento impreso fue el de prueba, `prueba bare`.

| # | Prueba | Resultado |
|---|---|---|
| U1 | Calculadora | **sí**: `12*1,19` → `= 14,28`, y Enter copia y muestra `copiado`; con `12*` no aparece la línea y Enter no hace nada |
| U2 | `:linterna` | **sí**: `linterna encendida` / `apagada`, confirmado en el log de la cámara |
| U2 | `:temporizador N` / `:alarma HH:MM` | **sí**: solo los maneja `com.android.deskclock`, sin selector y sin abrir su interfaz (`EXTRA_SKIP_UI`). Bare queda al frente y el temporizador sonó al minuto |
| U2 | `:wifi` / `:datos` / `:bluetooth` | **sí**: `MiuiSettingsPanelActivity` (los dos paneles) y `BluetoothSettingsActivity`; Atrás vuelve a Bare |
| U2 | Próxima alarma del Reloj (5b) | **sí**: `alarma 23:58` mientras la próxima alarma del sistema era 23:43; Bare puede leer el ajuste `next_alarm_clock_formatted`. Con `:temporizador 2` se ve `temporizador 23:30` |
| U3 | Contactos en los resultados | **sí**: con 15 prefijos, nunca más de 6 líneas (`contactos=2 apps=4`, `contactos=3 apps=3`). Con 1 app y algún contacto no se abre nada solo; `ga` sin contactos abre la Galería |
| U3 | `[llamar]` / `[whatsapp]` | **sí**: el marcador (`GoogleDialtactsActivity`) se abre con el número, sin llamar; WhatsApp va de `ContactPicker` a `Conversation`, y el usuario confirmó el chat. Tras mover el enlace a `reglas.json` no se volvió a probar en el teléfono (el usuario lo decidió; el camino no cambió y los tests lo cubren) |
| U3 | Enter con un prefijo que solo calza con contactos | **sí**: 2 contactos y 0 apps → Enter despliega `[llamar] [whatsapp]`, y Bare sigue al frente |
| U4 | Línea propia del evento | **sí**: `21:00 prueba bare`, bajo `batería 65%`; no se ve `evento HH:MM` |
| U4 | Línea compacta (modo avisos) | **sí**: `20:31 · 21:00 prueba … · 65%`, con el título recortado a 28 columnas |
| U4 | Borrar el evento | **sí**: la línea desaparece en menos de 1 s, sin volver a abrir inicio (es la misma actividad: ContentObserver) |
| U4 | `mañana HH:MM` | no se probó en el teléfono (cubierto por tests unitarios) |
| — | `:ayuda` | **sí**: muestra `:alarma hh:mm` y `n <texto>`. La línea de permisos sale solo si falta un permiso |

Hallazgos y cambios durante el bloque:
- **El Reloj de HyperOS registra cada alarma tres veces** (1 h antes, 15 min antes y a la hora real). Ver "Próxima alarma del Reloj", que se agregó por esto (Tarea 5b).
- **Revisión antes del cierre** (`code-review` + `ponytail-review`, 2026-11-09):
  - inicio no se cae si fallan la cámara, los contactos o el calendario;
  - un solo `nextEvent()`, para evitar el parpadeo;
  - `hh:mm` y `n` en minúsculas;
  - Enter: app por prefijo → contacto → app aproximada → nota;
  - el evento en su propia línea;
  - el enlace de WhatsApp en `reglas.json`.
- **El recordatorio de Google Calendar** (30 min antes) entra a inicio como aviso `calendar · …`. El usuario lo quiere así.
