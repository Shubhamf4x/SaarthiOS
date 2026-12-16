package `in`.saarthi.driver

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.text.NumberFormat
import java.util.Locale

val white = Color.White
val rose = Color(0xFFFFF0F3)
val rounded = RoundedCornerShape(20.dp)
@OptIn(ExperimentalTextApi::class)
val sans = FontFamily(listOf(400,500,600,700).map {
    Font(R.font.google_sans, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})
fun rupees(value: Int) = "₹" + NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN")).format(value)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.light(0,0))
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = berry, secondary = plum, background = white,
                surface = white, surfaceContainer = rose, onSurface = plum,
                onSurfaceVariant = secondary, outline = Color(0xFFCEC2C9)
            )) {
                SignInGate(this) { uid, account, signOut ->
                    val context = LocalContext.current
                    val store = remember(uid) { context.getSharedPreferences("driver-$uid", MODE_PRIVATE) }
                    var rules by remember(store) { mutableStateOf(Rules.read(store)) }
                    key(uid) {
                        val book=rememberBook(uid)
                        DriverTheme(book) {
                            val save: (Rules) -> Unit = { updated ->
                                updated.save(store)
                                rules = updated
                            }
                            ConnectedDashboard(uid, account, rules, signOut, save)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Label(value: String, size: Int = 15, color: Color = ink, weight: Int = 500) =
    Label(value, Modifier, size, color, weight)

@Composable
fun Label(value: String, modifier: Modifier, size: Int, color: Color, weight: Int) {
    Text(value, modifier = modifier, fontFamily = sans, fontSize = size.sp, lineHeight = (size+5).sp,
        color = color, fontWeight = FontWeight(weight))
}

@Composable
fun Across(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically, content = content)
}


@Composable
fun DriverApp(account: String, shift: Shift, rules: Rules, signOut: () -> Unit, save: (Rules) -> Unit, connections: @Composable () -> Unit) {
    val book = LocalBook.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Home","Rides","Map","Earnings","Me")
    val titles = listOf("SaarthiOS","All rides","Ride map","Earnings","My account","Connected apps")
    val icons = listOf(Icons.Rounded.Home, Icons.Rounded.DirectionsCar, Icons.Rounded.Map,
        Icons.Rounded.AccountBalanceWallet, Icons.Rounded.Person)
    var previous by rememberSaveable { mutableIntStateOf(0) }
    fun connect() { previous = tab; tab = 5 }
    BackHandler(tab != 0) { tab = if(tab==5) previous else 0 }
    Column(Modifier.fillMaxSize().background(gradient).statusBarsPadding()) {
        Across(Modifier.padding(horizontal=22.dp, vertical=22.dp)) {
            if(tab==5) IconButton(onClick={tab=previous}) {
                Icon(Icons.Rounded.ChevronLeft,"Back",tint=white)
            }
            Label(titles[tab],Modifier.weight(1f),25,white,700)
            if (tab == 0) {
                Row(Modifier.background(white.copy(.16f),CircleShape).padding(horizontal=13.dp,vertical=8.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(white,CircleShape))
                    Spacer(Modifier.width(7.dp))
                    Label(if (shift.connected.isEmpty()) "Alerts off" else "Listening",14,white,600)
                }
            }
        }
        if (tab == 0) {
            Column(Modifier.padding(start=22.dp,end=22.dp,bottom=26.dp)) {
                Label("Today’s earnings",15,white)
                Label(book.todayGross?.let(::cash) ?: "—",Modifier.clickable { tab=3 },34,white,700)
                Spacer(Modifier.height(8.dp))
                Across(Modifier.clip(rounded).background(white.copy(.13f)).clickable { connect() }
                    .padding(horizontal=14.dp,vertical=12.dp)) {
                    Label(shift.connected.joinToString(" • ").ifEmpty { "Connect driver apps" },Modifier.weight(1f),14,white,600)
                    Icon(Icons.Rounded.ChevronRight,"Connected apps",tint=white)
                }
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f)
            .background(MaterialTheme.colorScheme.surface,RoundedCornerShape(topStart=32.dp,topEnd=32.dp)).navigationBarsPadding()) {
            key(tab) {
                if (tab == 2) RideMap(shift.active, Modifier.weight(1f)) { tab=1 }
                else if (tab == 0 || tab == 1) RideList(shift,rules,tab==0,Modifier.weight(1f)) { tab=1 }
                else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal=20.dp,vertical=24.dp), verticalArrangement=Arrangement.spacedBy(18.dp)) {
                    when(tab) {
                        3 -> Earnings(book,shift.connected.isNotEmpty()) { connect() }
                        4 -> Preferences(account,rules,save,signOut) { connect() }
                        5 -> connections()
                    }
                }
            }
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp)) {
                tabs.forEachIndexed { index,name ->
                    val tint = if(tab==index || tab==5 && index==4) accent else muted
                    Column(Modifier.weight(1f).clip(rounded).clickable { tab=index }.padding(vertical=5.dp),
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Box(Modifier.background(if(tab==index || tab==5 && index==4) panel else MaterialTheme.colorScheme.surface,CircleShape)
                            .padding(horizontal=14.dp,vertical=4.dp)) {
                            Icon(icons[index],null,Modifier.size(23.dp),tint=tint)
                        }
                        Label(name,12,tint,600)
                    }
                }
            }
        }
    }
}

@Composable
private fun RideList(shift: Shift, rules: Rules, home: Boolean, modifier: Modifier, seeAll: () -> Unit) {
    var order by rememberSaveable { mutableStateOf(Order.PICKUP) }
    val rides = remember(shift,home,order,rules) {
        if(home) shift.sorted(Order.PICKUP).filter(rules::matches) else shift.sorted(order)
    }
    LazyColumn(modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=20.dp,vertical=24.dp),
        verticalArrangement=Arrangement.spacedBy(18.dp)) {
        item("total") {
            Across(Modifier.clip(CircleShape).background(gradient).clickable(enabled=home,onClick=seeAll).padding(17.dp)) {
                Icon(Icons.Rounded.DirectionsCar,null,tint=white)
                val count = shift.active.size
                Label(if(count == 1) "1 incoming ride" else "$count incoming rides",Modifier.weight(1f).padding(start=12.dp),16,white,700)
                if(home) Icon(Icons.AutoMirrored.Rounded.ArrowForward,"All rides",tint=white)
            }
        }
        if(home) item("recommendations") { Label("Recommended rides (${rides.size})",20,ink,700) }
        if(rides.isEmpty()) item("empty") {
            if(shift.active.isEmpty()) EmptyPanel(Icons.Rounded.DirectionsCar,"No incoming rides",
                if (shift.connected.isEmpty()) "Enable alerts in Connected apps to see ride requests."
                else "Go online in your driver apps. New ride alerts will appear here.")
            else Column {
                Label("No rides match your preferences.",16,muted)
                TextButton(onClick=seeAll) { Label("See all rides",16,accent,600) }
            }
        } else {
            if(!home) item("sort") { SortMenu(order) { order=it } }
            item("expiry") { Label("Check availability in the driver app. Alerts clear when removed or after 90 seconds at most.",14,muted) }
            items(rides,key={ "${it.provider}:${it.id}" }) { RideCard(it,rules) }
        }
    }
}

@Composable
private fun SortMenu(order: Order, select: (Order) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick={expanded=true}) {
            Icon(Icons.AutoMirrored.Rounded.Sort,null)
            Label(order.label,Modifier.padding(horizontal=8.dp),15,accent,600)
            Icon(Icons.Rounded.ExpandMore,null)
        }
        DropdownMenu(expanded,onDismissRequest={expanded=false}) {
            Order.entries.forEach { option ->
                DropdownMenuItem(text={Label(option.label)},onClick={select(option); expanded=false})
            }
        }
    }
}

@Composable
private fun RideCard(ride: Ride, rules: Rules) {
    val context = LocalContext.current
    val source = DriverAppInfo.entries.firstOrNull { it.title == ride.provider } ?: return
    Column(Modifier.fillMaxWidth().background(panel,rounded).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Across {
            Label(ride.provider,Modifier.weight(1f),18,ink,700)
            Label(ride.fare?.let(::rupees) ?: "Fare unavailable",if(ride.fare==null) 14 else 20,accent,700)
        }
        val details = listOfNotNull(ride.pickup?.let { "$it km pickup" }, ride.distance?.let { "$it km trip" })
        if(details.isNotEmpty()) Label(details.joinToString("  •  "),14,muted)
        ride.net(rules.perKm)?.let { Label("After estimated costs  ${rupees(it)}",15,accent) }
        Button(onClick={context.openDriverApp(source)},modifier=Modifier.fillMaxWidth()) {
            Label("Open ${source.title}",15,white,600)
        }
    }
}
