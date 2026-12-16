package `in`.saarthi.driver

import androidx.core.content.edit
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

fun Context.launchExternal(intent: Intent?, message: String) {
    try {
        startActivity(intent ?: throw ActivityNotFoundException())
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this,message,Toast.LENGTH_LONG).show()
    } catch (_: SecurityException) {
        Toast.makeText(this,message,Toast.LENGTH_LONG).show()
    }
}

fun Context.openDriverApp(source: DriverAppInfo) {
    launchExternal(packageManager.getLaunchIntentForPackage(source.packageId),
        "Unable to open ${source.title}. Check that it is installed and enabled.")
}

@Composable
fun ConnectedDashboard(uid: String, account: String, rules: Rules, signOut: () -> Unit, save: (Rules) -> Unit) {
    val context = LocalContext.current
    val settings = remember(uid) { context.sourceSettings(uid) }
    val incoming by RideListener.updates.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(context.canListen()) }
    var installed by remember { mutableStateOf(context.installedSources()) }
    var selected by remember { mutableStateOf(settings.selectedSources()) }

    fun refresh() {
        granted = context.canListen()
        installed = context.installedSources()
        selected = settings.selectedSources()
        if (granted && incoming.uid == null) {
            try {
                NotificationListenerService.requestRebind(ComponentName(context,RideListener::class.java))
            } catch (_: SecurityException) {
                granted = false
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    val available = if (granted && incoming.uid == uid) incoming.shift else Shift()
    val live = available.connected.intersect(installed.intersect(selected).map { it.title }.toSet())
    val shift = remember(available,live) { available.copy(connected = live) }
    DriverApp(account,shift,rules,signOut,save) {
        ConnectionSettings(granted,installed,selected,live,::refresh) { source, enabled ->
            settings.edit { putBoolean(source.packageId, enabled) }
            selected = settings.selectedSources()
        }
    }
}

@Composable
private fun ConnectionSettings(
    granted: Boolean, installed: Set<DriverAppInfo>, selected: Set<DriverAppInfo>,
    live: Set<String>, refresh: () -> Unit, toggle: (DriverAppInfo, Boolean) -> Unit
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().background(panel,rounded).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(if (granted) "Notification access is on" else "Notification access is off",17,ink,700)
        Label("Android grants access to notifications across apps. SaarthiOS reads ride alerts only from the driver apps you enable. Ride offers stay in memory. Optional earnings detection saves amounts for review on this device.",14,muted)
        Button(onClick = {
            context.launchExternal(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                "Open Notification access in your phone settings.")
        }, modifier = Modifier.fillMaxWidth()) {
            Label(if (granted) "Manage access" else "Open notification settings",15,white,600)
        }
    }
    Label("Driver apps",19,ink,700)
    DriverAppInfo.entries.forEach { source ->
        val present = source in installed
        val enabled = source in selected
        val status = when {
            !present -> "Not installed or disabled"
            !enabled -> "Listening off"
            !granted -> "Needs notification access"
            source.title in live -> "Listening for alerts"
            else -> "Waiting for Android"
        }
        Across {
            Column(Modifier.weight(1f)) {
                Label(source.title,16,ink,600)
                Label(status,13,muted)
            }
            if (present) {
                TextButton(onClick = { context.openDriverApp(source) }) { Label("Open",14,accent,600) }
                Switch(checked=enabled, onCheckedChange={ toggle(source,it) })
            } else {
                OutlinedButton(onClick = {
                    val url = "https://play.google.com/store/apps/details?id=${source.packageId}"
                    context.launchExternal(Intent(Intent.ACTION_VIEW,url.toUri()), "No store or browser available.")
                }) { Label("Install",14,accent,600) }
            }
        }
        HorizontalDivider(color=panel)
    }
    Label("Use driver mode in inDrive. Sign in and go online in each driver app. Enable its ride notifications. Offers shown only inside that app may be unavailable here.",14,muted)
    OutlinedButton(onClick=refresh,modifier=Modifier.fillMaxWidth()) { Label("Refresh connections",15,accent,600) }
}
