package dev.ricketymajor.bare.home

import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.ricketymajor.bare.ui.tui.Tui
import dev.ricketymajor.bare.ui.tui.TuiItem

class HomeActivity : ComponentActivity() {

    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }
    private var apps by mutableStateOf(emptyList<LauncherActivityInfo>())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { } // back on home does nothing (SPEC 5.5)
        setContent { AppList(apps, ::open) }
    }

    override fun onResume() {
        super.onResume()
        // ponytail: reload on every resume; LauncherApps.Callback in F1 (M0) for live install/uninstall
        apps = launcherApps.getActivityList(null, Process.myUserHandle())
            .sortedBy { it.label.toString().lowercase() }
    }

    private fun open(app: LauncherActivityInfo) =
        launcherApps.startMainActivity(app.componentName, app.user, null, null)
}

@Composable
private fun AppList(apps: List<LauncherActivityInfo>, onOpen: (LauncherActivityInfo) -> Unit) {
    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(Tui.Background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        items(apps, key = { it.componentName.flattenToString() }) { app ->
            TuiItem(app.label.toString().lowercase()) { onOpen(app) }
        }
    }
}
