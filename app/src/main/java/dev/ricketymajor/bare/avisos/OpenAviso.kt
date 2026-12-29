package dev.ricketymajor.bare.avisos

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.os.Build
import dev.ricketymajor.bare.BareApp

/**
 * SPEC 5.3: tapping a row opens exactly that conversation by firing the notification's own intent.
 * `abrir_con` targets (micro-apps) arrive in F4; until then they open the source app.
 */
fun Activity.openAviso(a: Aviso, avisos: Avisos): Boolean {
    val sent = a.openWith == null && avisos.intentOf(a.notifKey)?.let(::sendWithBal) == true
    val ok = sent || openPackage(a.pkg)
    if (ok) avisos.resolve(a.id, Resolution.OPENED)
    if (ok) (application as BareApp).container.recordLaunch(a.pkg, withAlerts = true) // M3: an alert tap is never an evasion
    return ok
}

fun Activity.openPackage(pkg: String): Boolean {
    val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
    return try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/**
 * Android 14: the creator (e.g. WhatsApp) is usually in the background, so the start must use the
 * privileges of the sender (Bare, in the foreground), which has to opt in explicitly. Only on a user tap,
 * like the system shade, and with no fill-in intent: Bare adds no data and no URI grants.
 */
private fun Activity.sendWithBal(pi: PendingIntent): Boolean = try {
    val options = ActivityOptions.makeBasic()
    if (Build.VERSION.SDK_INT >= 34) {
        @Suppress("DEPRECATION") // the API 36 replacement doesn't exist on the SDK 34 device
        options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
    }
    pi.send(this, 0, null, null, null, null, options.toBundle())
    true
} catch (e: PendingIntent.CanceledException) {
    false
}
