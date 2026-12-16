package `in`.saarthi.driver

import androidx.core.content.edit
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

val LocalBook=staticCompositionLocalOf<Book> { error("Signed-in account required") }
val ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val accent: Color @Composable get() = MaterialTheme.colorScheme.tertiary
val panel: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer

@Composable
fun DriverTheme(book: Book,content: @Composable ()->Unit) {
    val dark=when(book.rows["theme"]) {
        "Dark"->true
        "Light"->false
        else->isSystemInDarkTheme()
    }
    val scheme=if(dark) darkColorScheme(
        primary=Color(0xFFB92749),onPrimary=white,secondary=Color(0xFFFFB5C5),
        tertiary=Color(0xFFFFA1B7),surface=Color(0xFF1C1421),background=Color(0xFF1C1421),
        surfaceContainer=Color(0xFF352337),surfaceContainerHigh=Color(0xFF37283A),
        onSurface=Color(0xFFFFF3F8),onSurfaceVariant=Color(0xFFD9C3D3),
        secondaryContainer=Color(0xFF713350),onSecondaryContainer=white
    ) else MaterialTheme.colorScheme.copy(tertiary=berry,secondaryContainer=rose,onSecondaryContainer=plum)
    CompositionLocalProvider(LocalBook provides book) {
        MaterialTheme(colorScheme=scheme,content=content)
    }
}

@Composable
private fun Option(icon: ImageVector,name: String,action: ()->Unit) {
    Across(Modifier.clickable(onClick=action).padding(horizontal=14.dp,vertical=14.dp)) {
        Icon(icon,null,tint=accent)
        Label(name,Modifier.weight(1f).padding(horizontal=12.dp),15,ink,600)
        Icon(Icons.Rounded.ChevronRight,null,tint=muted)
    }
}

@Composable
fun AccountOptions(account: String,connections: ()->Unit) {
    val book=LocalBook.current
    var dialog by remember { mutableStateOf("") }
    val name=book.rows["name"] as? String ?: ""
    val city=book.rows["city"] as? String ?: ""
    Column(Modifier.fillMaxWidth().background(panel,rounded).padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Across {
            Label(name.ifBlank { "Driver profile" },Modifier.weight(1f),20,ink,700)
            TextButton(onClick={dialog="Edit profile"}) { Label("Edit profile",14,accent,600) }
        }
        Label(account,14,muted)
        if(city.isNotBlank()) Label(city,15,ink,600)
    }
    Column(Modifier.fillMaxWidth().background(panel,rounded)) {
        Option(Icons.Rounded.Link,"Connected apps",connections)
        Option(Icons.Rounded.Palette,"Appearance • "+(book.rows["theme"] ?: "System")) { dialog="Appearance" }
        Option(Icons.Rounded.Info,"About us") { dialog="About us" }
        Option(Icons.Rounded.PrivacyTip,"Privacy & data") { dialog="Privacy & data" }
        Option(Icons.Rounded.Description,"Terms and conditions") { dialog="Terms and conditions" }
    }
    if(dialog.isEmpty()) return
    var draft by remember(dialog) { mutableStateOf(name) }
    var area by remember(dialog) { mutableStateOf(city) }
    AlertDialog(onDismissRequest={dialog=""},title={Label(dialog,21,ink,700)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            when(dialog) {
                "Edit profile" -> {
                    OutlinedTextField(draft,{draft=it.take(45)},label={Label("Display name",14,muted)},singleLine=true)
                    OutlinedTextField(area,{area=it.take(60)},label={Label("City",14,muted)},singleLine=true)
                    Label("Saved on this device for this account. Your sign-in details stay the same.",14,muted)
                }
                "Appearance" -> listOf("System","Light","Dark").forEach { mode ->
                    val select={ book.prefs.edit { putString("theme",mode) } }
                    Across(Modifier.clickable { select() }) {
                        Label(mode,16,ink)
                        RadioButton(selected=(book.rows["theme"] ?: "System")==mode,onClick={select()})
                    }
                }
                "About us" -> {
                    Label("SaarthiOS  •  v"+BuildConfig.VERSION_NAME,18,accent,700)
                    Label("An independent companion for drivers who use several ride apps. Compare ride alerts, set pickup and payout limits, and keep a daily earnings record.",15,ink)
                    Label("MapLibre • OpenFreeMap © OpenMapTiles. Data from © OpenStreetMap contributors. SaarthiOS is independent of the listed ride platforms.",14,muted)
                }
                "Privacy & data" -> {
                    Label("Firebase handles sign-in. Android grants broad notification access. SaarthiOS processes ride alerts from enabled apps and keeps offers in memory.",15,ink)
                    Label("Optional earnings detection saves the app, time and amount for review. Profile, preferences and earnings remain on this device after sign-out. Clearing app storage removes them for all accounts.",15,ink)
                    Label("The map requests tiles from OpenFreeMap for the viewed area. Approximate location is optional. You can revoke access in Android settings.",15,ink)
                }
                else -> {
                    Label("Use SaarthiOS only with accounts you’re authorised to access. Follow each platform’s terms. Interact with the app only when safely parked.",15,ink)
                    Label("Confirm availability, pickup details and fares in the driver app. Accept and manage trips there. Notifications can be delayed, incomplete or misread.",15,ink)
                    Label("Earnings reflect your entries and confirmations. Check your official statements before relying on totals. Local records can be lost if you uninstall the app.",15,ink)
                }
            }
        }
    },confirmButton={
        TextButton(onClick={
            if(dialog=="Edit profile") book.prefs.edit { putString("name",draft.trim()).putString("city",area.trim()) }
            dialog=""
        }) { Label(if(dialog=="Edit profile") "Save" else "Done",15,accent,600) }
    },dismissButton={if(dialog=="Edit profile") TextButton(onClick={dialog=""}) {Label("Cancel",15,muted)}})
}
