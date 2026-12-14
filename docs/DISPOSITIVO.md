# Dispositivo

Detectado por ADB el 2026-11-07. La spec suponía un Redmi Note 10 o Note 11; el teléfono real es otro.

| Propiedad | Valor |
|---|---|
| Modelo comercial (`ro.product.marketname`) | Redmi 10 5G |
| Modelo (`ro.product.model`) | 22041219NY |
| Código (`ro.product.device`) | thunder (producto `thunder_global`) |
| Android (`ro.build.version.release`) | 14 |
| SDK (`ro.build.version.sdk`) | 34 |
| HyperOS (`ro.mi.os.version.name`) | OS1.0 |
| MIUI UI (`ro.miui.ui.version.name`) | V816 |
| Build (`ro.build.version.incremental`) | V816.0.6.0.ULSMIXM |
| Parche de seguridad | 2024-08-01 |
| ABI | arm64-v8a |
| Pantalla | 1080×2408, densidad 440 |

## Estado inicial (2026-11-07)

| Ajuste | Valor | Comentario |
|---|---|---|
| Launcher actual | `app.olauncher/.MainActivity` (Olauncher) | El usuario ya usa un launcher de texto |
| Navegación (`navigation_mode`) | 0 = 3 botones | Ya cumple 9.3 |
| VPN siempre activa (`always_on_vpn_app`) | `com.tailscale.ipn` (Tailscale) | Choca con M5; ver ADR-004 |
| DNS privado (`private_dns_mode`) | sin definir (Android usa "automático") | Hay que dejarlo en **desactivado** para M5 |
| Apps de terceros | 106 paquetes, 121 actividades launcher | Inventario completo en `inventario-apps.md` |
| Instagram oficial | no instalado | Se reinstala en F4 solo para recibir notificaciones |
| YouTube oficial | instalado (`com.google.android.youtube`); YouTube Music también | Desinstalar o desactivar (9.3) |
| Instalar vía USB | **desactivado** | `installDebug` falla con `INSTALL_FAILED_USER_RESTRICTED` |

## Consecuencias

- Android 14 trae "ajustes restringidos" para apps instaladas por ADB. Hay que verificar si bloquean el acceso a notificaciones y a accesibilidad (spec 9.2).
- HyperOS 1.0 aplica las mismas restricciones de segundo plano y de gestos que MIUI (spec 9.3 y 11).
- `targetSdk 37` en un dispositivo con SDK 34: las APIs nuevas requieren comprobaciones de `Build.VERSION`.

- El parche de seguridad es de agosto de 2024, con más de dos años de antigüedad: o el modelo ya no recibe actualizaciones, o hay una pendiente sin instalar. Hay que diseñar para el SDK 34 sin contar con una actualización.

## Hallazgos de la Fase 1 (2026-11-08)

- **Próxima alarma.** Los recordatorios del calendario se registran como "alarm clock" (los crea `com.android.providers.calendar`), por eso inicio los muestra como `evento HH:mm`.
  - Alarmy sí registra su próxima alarma en `AlarmManager.getNextAlarmClock()` (comprobado el 2026-11-08): usa `setAlarmClock` (`RTC_WAKEUP` con `showIntent` de `droom.sleepIfUCan`), "Next alarm clock information" en `dumpsys alarm` apunta a ella e inicio muestra `alarma 13:17`.
- **Autoinicio tras reiniciar.**
  - Antes del reinicio: `setup-device.ps1` había dejado `MIUIOP(10008)` en `allow` a las 18:47.
  - Después del reinicio (00:46): aparece en `ignore`.
  - Aun así el listener quedó vivo, probablemente porque el sistema arranca a Bare como HOME.
  - No se sabe qué lo revirtió. Hay que revisarlo en F2, antes de probar el criterio de M2 "matar el proceso desde recientes no detiene la recepción de avisos".

## Hallazgos de la Fase 2 (2026-11-08)

- **Inicio al desbloquear (ADR-009).**
  - Sin permisos extra no funciona: en el `USER_PRESENT` Bare llama a `startActivity(HomeActivity)`, AOSP lo permite (`BAL_ALLOW_ALLOWLISTED_COMPONENT`, porque Bare es HOME), pero HyperOS lo corta con `MIUILOG- Permission Denied Activity` y `MIUIOP(10021)` registra el rechazo.
  - "Mostrar sobre otras apps" (`SYSTEM_ALERT_WINDOW`) sola no alcanza.
  - Con `appops set dev.ricketymajor.bare 10021 allow` ("mostrar ventanas emergentes mientras se ejecuta en segundo plano") inicio aparece, también con SAW en `ignore`. Solo 10021 queda en `setup-device.ps1`; SAW se quitó del manifiesto.
- **Re-aviso.** Un email sin ver generó una sola notificación a los ~11,7 min de llegar (paso de 10 min, con unos 100 s de retraso de la alarma exacta en HyperOS). Vibró largo–corto–largo y se vio `bare · 1 aviso sin ver: …`. Al ver inicio 2 s, la notificación se retiró sola y no quedó ninguna alarma.
- **Notificaciones de servicio en primer plano.** En Android 14 llegan con `FLAG_FOREGROUND_SERVICE | FLAG_NO_CLEAR` pero **sin** `FLAG_ONGOING_EVENT` (Tailscale `tailscale-status`, seguridad de MIUI, galería). Bare las trata como "en curso" y las ignora.
- **Operaciones de HyperOS (`appops`) que no persisten.**
  - `appops set … 10008` (autoinicio) y `10021` (ventanas en segundo plano) vuelven a `ignore` unos 9 s después de cada instalación, de forma asíncrona (no lo causan el compile AOT, el toggle del listener ni `set-home-activity`). `setup-device.ps1` ahora los concede al final, tras una pausa de 5 s, e imprime su estado.
  - Tras reiniciar también vuelven a `ignore` si se concedieron por `appops`. **`10021` concedido desde la UI** (Ajustes › Apps › bare › Otros permisos › "Open new windows while running in the background" › Always allow) **sí persiste** al reiniciar.
  - **`10008` vuelve a `ignore` en cada arranque**, incluso activado desde Seguridad › Autostart. Efecto: el bind del listener falla hasta que se desbloquea y arranca inicio (Bare es HOME). Después, si el proceso muere, el sistema reinicia el servicio del listener en 1 s igual. Esto explica el hallazgo de F1.
- **Crashes repetidos de HOME.** Dos `am crash` seguidos hicieron que el sistema olvidara a Bare como inicio predeterminado (al pulsar Home apareció el selector). Se restaura con `cmd package set-home-activity dev.ricketymajor.bare/.home.HomeActivity` o con `setup-device.ps1`.
