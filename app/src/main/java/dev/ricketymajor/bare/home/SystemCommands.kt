package dev.ricketymajor.bare.home

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.AlarmClock

/** U2 `:linterna`: no permission needed. The state comes from TorchCallback, because another app may toggle it too. */
class Torch(context: Context) {
    private val cm = context.getSystemService(CameraManager::class.java)
    private val id: String? = runCatching { // CameraAccessException when the camera service is down: no flash, never a crash
        cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    }.getOrNull()
    // ponytail: the callback's first report is posted, so the very first toggle assumes "off"; if the torch
    // was already on from quick settings it stays on and says so, and the next `:linterna` turns it off.
    private var on = false

    init {
        id?.let { flash ->
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == flash) on = enabled
                }
            }, null) // null handler = the caller's looper (main)
        }
    }

    /** The new state, or null without a flash or while the camera is busy. */
    fun toggle(): Boolean? {
        val flash = id ?: return null
        return try {
            cm.setTorchMode(flash, !on)
            !on
        } catch (e: Exception) { // CameraAccessException (busy), IllegalArgumentException: never crash home
            null
        }
    }
}

/** U2 `:temporizador N`: the system clock sets it without opening its UI. */
fun timerIntent(minutes: Int): Intent = Intent(AlarmClock.ACTION_SET_TIMER)
    .putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)

/** U2 `:alarma HH:MM` (Alarmy doesn't take alarms from other apps; the system clock does). */
fun alarmIntent(hour: Int, minute: Int): Intent = Intent(AlarmClock.ACTION_SET_ALARM)
    .putExtra(AlarmClock.EXTRA_HOUR, hour)
    .putExtra(AlarmClock.EXTRA_MINUTES, minute)
    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
