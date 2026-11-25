package dev.ricketymajor.bare.home

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import dev.ricketymajor.bare.search.AppEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class LaunchableApp(val entry: AppEntry, val component: ComponentName, val user: UserHandle)

/** Launchable apps (SPEC M0), kept current by LauncherApps callbacks: installs, removals, updates. */
class AppCatalog(private val context: Context, private val scope: CoroutineScope) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val _apps = MutableStateFlow(emptyList<LaunchableApp>())
    val apps: StateFlow<List<LaunchableApp>> = _apps

    init {
        launcherApps.registerCallback(
            object : LauncherApps.Callback() {
                override fun onPackageAdded(packageName: String, user: UserHandle) = refresh()
                override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh()
                override fun onPackageChanged(packageName: String, user: UserHandle) = refresh()
                override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = refresh()
                override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = refresh()
            },
            Handler(Looper.getMainLooper()),
        )
        refresh()
    }

    // Labels load each app's resources: off the main thread, so cold start doesn't wait for ~120 labels.
    private fun refresh() {
        scope.launch {
            _apps.value = launcherApps.getActivityList(null, Process.myUserHandle())
                .filter { it.componentName.packageName != context.packageName }
                .map {
                    LaunchableApp(
                        AppEntry(it.componentName.flattenToString(), it.componentName.packageName, it.label.toString()),
                        it.componentName,
                        it.user,
                    )
                }
        }
    }
}
