package `in`.saarthi.driver

import android.Manifest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import android.annotation.SuppressLint
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

private data class Viewport(val point: MapPoint, val zoom: Float)
private data class Pin(val point: MapPoint, val label: String)

@SuppressLint("MissingPermission")
@Composable
fun RideMap(rides: List<Ride>, modifier: Modifier, allRides: () -> Unit) {
    val context = LocalContext.current
    val pins = remember(rides) {
        rides.mapNotNull { ride ->
            ride.point?.let { Pin(it, ride.provider + (ride.fare?.let { fare -> " • " + rupees(fare) } ?: "")) }
        }
    }
    val initial = remember { pins.firstOrNull()?.let { Viewport(it.point,14f) }
        ?: Viewport(MapPoint(22.6,79.0),4f) }
    var target by remember { mutableStateOf(initial, neverEqualPolicy()) }
    var revision by remember { mutableIntStateOf(0) }
    fun focus(point: MapPoint) { target = Viewport(point,14f); revision++ }
    var here by remember { mutableStateOf<MapPoint?>(null) }
    var pending by remember { mutableStateOf<CancellationTokenSource?>(null) }
    fun message(text: String) = Toast.makeText(context,text,Toast.LENGTH_LONG).show()
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { pending?.cancel(); pending = null }
    }
    val locate = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) message("Allow approximate location in app settings to centre the map.")
        else {
            val token = CancellationTokenSource()
            pending = token
            try {
                LocationServices.getFusedLocationProviderClient(context)
                    .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY,token.token)
                    .addOnCompleteListener { task ->
                        if (pending === token) {
                            pending = null
                            val location = if (task.isSuccessful) task.result else null
                            if (location == null) message("Location unavailable. Check device location and try again.")
                            else {
                                val point = MapPoint(location.latitude,location.longitude)
                                here = point
                                focus(point)
                            }
                        }
                    }
            } catch (_: SecurityException) { pending = null; message("Location permission unavailable.") }
        }
    }
    LaunchedEffect(pending) {
        val request = pending ?: return@LaunchedEffect
        kotlinx.coroutines.delay(15000)
        if (pending === request) {
            pending = null
            request.cancel()
            message("Location timed out. Check device location and try again.")
        }
    }
    val markers = pins + listOfNotNull(here?.let { Pin(it,"Your approximate location") })
    Column(modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Across(Modifier.clip(rounded).clickable(onClick=allRides).padding(horizontal=4.dp,vertical=6.dp)) {
            Column(Modifier.weight(1f)) {
                Label(if(rides.size==1) "1 incoming ride" else "${rides.size} incoming rides",18,ink,700)
                Label(if(pins.isEmpty()) "Pins appear when alerts include pickup coordinates."
                    else "${pins.size} with pickup coordinates",13,muted)
            }
            Icon(Icons.Rounded.ChevronRight,"All rides",tint=accent)
        }
        Box(Modifier.fillMaxWidth().weight(1f).clip(rounded).background(panel)) {
            StreetMap(target,revision,markers)
            Column(Modifier.align(Alignment.TopEnd).padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                FilledIconButton(onClick={locate.launch(Manifest.permission.ACCESS_COARSE_LOCATION)},
                    enabled=pending==null,colors=IconButtonDefaults.filledIconButtonColors(containerColor=MaterialTheme.colorScheme.surface)) {
                    if(pending==null) Icon(Icons.Rounded.MyLocation,"My location",tint=accent)
                    else CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp)
                }
                if(pins.isNotEmpty()) {
                    var index by remember(pins) { mutableIntStateOf(0) }
                    FilledIconButton(onClick={focus(pins[index].point);index=(index+1)%pins.size}) {
                        Icon(Icons.Rounded.LocationOn,"Next pickup",tint=white)
                    }
                }
            }
        }
    }
}

private fun MapPoint.geo() = LatLng(lat,lng)

@Suppress("DEPRECATION")
@Composable
private fun StreetMap(target: Viewport,revision: Int,pins: List<Pin>) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember(attempt) { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val latestTarget by rememberUpdatedState(target)
    var ready by remember(attempt,lifecycle) { mutableStateOf<MapLibreMap?>(null) }
    key(attempt,lifecycle) {
        val view = remember {
            MapLibre.getInstance(context)
            val inset = with(density) { 12.dp.roundToPx() }
            val options = MapLibreMapOptions.createFromAttributes(context)
                .attributionMargins(intArrayOf(inset,0,0,inset))
                .textureMode(true).attributionEnabled(true).logoEnabled(false)
            MapView(context,options)
        }
        DisposableEffect(view) {
            var active = true
            view.onCreate(null)
            val observer = LifecycleEventObserver { _, event ->
                when(event) {
                    Lifecycle.Event.ON_START -> view.onStart()
                    Lifecycle.Event.ON_RESUME -> view.onResume()
                    Lifecycle.Event.ON_PAUSE -> view.onPause()
                    Lifecycle.Event.ON_STOP -> view.onStop()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            view.addOnDidFailLoadingMapListener { if(active) failed=true }
            view.getMapAsync { map ->
                if(active) {
                    map.setMinZoomPreference(2.0)
                    map.moveCamera(CameraUpdateFactory.newLatLngZoom(latestTarget.point.geo(),latestTarget.zoom.toDouble()-1))
                    map.setStyle("https://tiles.openfreemap.org/styles/liberty") {
                        if(active) { failed=false; ready=map }
                    }
                }
            }
            onDispose {
                active=false
                lifecycle.removeObserver(observer)
                if(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
                if(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
                view.onDestroy()
            }
        }
        AndroidView(factory={view},modifier=Modifier.fillMaxSize())
        LaunchedEffect(ready,revision) {
            if (revision > 0) ready?.animateCamera(CameraUpdateFactory.newLatLngZoom(target.point.geo(),target.zoom.toDouble()-1),350)
        }
        LaunchedEffect(ready,pins) {
            ready?.let { map ->
                if (map.markers.isNotEmpty()) map.clear()
                pins.forEach { pin -> map.addMarker(MarkerOptions().position(pin.point.geo()).title(pin.label)) }
            }
        }
        LaunchedEffect(attempt,ready) {
            if (ready == null) {
                kotlinx.coroutines.delay(25000)
                failed = true
            }
        }
        if(failed || ready==null) {
            Box(Modifier.fillMaxSize().background(panel),contentAlignment=Alignment.Center) {
                if(failed) Button(onClick={attempt++}) { Label("Map unavailable • Retry",15,white,600) }
                else CircularProgressIndicator(color=accent)
            }
        }
    }
}
