package `in`.saarthi.driver

import android.app.Notification
import androidx.core.app.NotificationManagerCompat
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

fun Context.canListen() = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

fun Context.installedSources() = DriverAppInfo.entries.filter {
    packageManager.getLaunchIntentForPackage(it.packageId) != null
}.toSet()

fun Context.sourceSettings(uid: String): SharedPreferences =
    getSharedPreferences("sources-$uid", Context.MODE_PRIVATE)

fun SharedPreferences.selectedSources() = DriverAppInfo.entries.filter {
    getBoolean(it.packageId, false)
}.toSet()

data class ListeningState(val uid: String? = null, val shift: Shift = Shift())

class RideListener : NotificationListenerService() {
    companion object {
        private val feed = MutableStateFlow(ListeningState())
        val updates = feed.asStateFlow()
    }

    private val handler = Handler(Looper.getMainLooper())
    private val offers = mutableMapOf<String, Ride>()
    private var uid: String? = null
    private var settings: SharedPreferences? = null
    private var sources = emptySet<DriverAppInfo>()
    private var bound = false
    private val expire = Runnable { publish() }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reload() }
    private fun syncDriver() {
        if (!bound) return
        val active = FirebaseAuth.getInstance().currentUser?.uid ?: localDriver()?.uid
        if (active != uid) attach(active)
    }
    private val authListener = FirebaseAuth.AuthStateListener { syncDriver() }
    private val localListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == LOCAL_SESSION) syncDriver()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        bound = true
        if (BuildConfig.TEST_PHONE) phoneStore().registerOnSharedPreferenceChangeListener(localListener)
        FirebaseAuth.getInstance().addAuthStateListener(authListener)
        syncDriver()
    }

    private fun attach(id: String?) {
        settings?.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        uid = id
        settings = id?.let { sourceSettings(it) }
        settings?.registerOnSharedPreferenceChangeListener(preferenceListener)
        reload()
    }

    private fun reload() {
        offers.clear()
        sources = settings?.selectedSources().orEmpty()
        if (bound && sources.isNotEmpty()) {
            try {
                activeNotifications?.forEach { readOffer(it) }
            } catch (_: SecurityException) {
                sources = emptySet()
            }
        }
        publish()
    }

    private fun readOffer(sbn: StatusBarNotification, fresh: Boolean = false) {
        if (sbn.user != Process.myUserHandle()) return
        val source = sources.firstOrNull { it.packageId == sbn.packageName } ?: return
        val notification = sbn.notification
        offers.remove(sbn.key)
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (!fresh && System.currentTimeMillis() - sbn.postTime >= 90_000L) return
        val extras = notification.extras ?: return
        val text = try {
            val title = extras.getCharSequence(Notification.EXTRA_TITLE) ?: ""
            val body = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT) ?: ""
            title.take(200).toString() + " " + body.take(1000)
        } catch (_: android.os.BadParcelableException) {
            return
        }
        if (fresh) uid?.let { id ->
            val book = ledger(id)
            if (book.getBoolean("detect",false)) {
                detectedPayout(text)?.let { amount ->
                    book.queue(source, sbn.postTime, amount)
                }
            }
        }
        val ride = OfferParser.parse(source, sbn.key, text, sbn.postTime, notification.timeoutAfter)
        if (ride != null) offers[sbn.key] = ride
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!bound || sources.none { it.packageId == sbn.packageName }) return
        readOffer(sbn,true)
        publish()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (offers.remove(sbn.key) != null) publish()
    }

    private fun publish() {
        handler.removeCallbacks(expire)
        val now = System.currentTimeMillis()
        offers.values.removeAll { it.expiresAt <= now }
        val connected = sources.map { it.title }.toSet()
        feed.value = ListeningState(uid, Shift(connected, offers.values.toList()))
        offers.values.minOfOrNull { it.expiresAt }?.let { handler.postDelayed(expire, it - now) }
    }

    private fun stopListening() {
        if (!bound) return
        bound = false
        FirebaseAuth.getInstance().removeAuthStateListener(authListener)
        if (BuildConfig.TEST_PHONE) phoneStore().unregisterOnSharedPreferenceChangeListener(localListener)
        attach(null)
    }

    override fun onListenerDisconnected() {
        stopListening()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }
}
