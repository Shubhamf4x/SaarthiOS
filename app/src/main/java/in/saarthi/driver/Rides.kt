package `in`.saarthi.driver

import androidx.core.content.edit
import android.content.SharedPreferences
import kotlin.math.roundToInt

data class MapPoint(val lat: Double, val lng: Double)

data class Ride(
    val id: String,
    val provider: String,
    val fare: Int?,
    val pickup: Double?,
    val distance: Double?,
    val postedAt: Long,
    val expiresAt: Long,
    val point: MapPoint? = null
) {
    val totalKm get() = if (pickup != null && distance != null) pickup + distance else null
    val rate get() = totalKm?.takeIf { it > 0 }?.let { km -> fare?.div(km) }

    fun net(perKm: Int): Int? {
        val km = totalKm ?: return null
        return fare?.let { (it - km * perKm).roundToInt() }
    }
}

enum class Order(val label: String) {
    PICKUP("Nearest pickup"), PAY("Highest payout"), RATE("Highest ₹ per km"),
    SHORT("Shortest trip"), LONG("Longest trip"), NEW("Newest first")
}


data class Rules(val limit: Int = 2, val minimum: Int = 200, val perKm: Int = 5) {
    fun matches(ride: Ride) = ride.pickup != null && ride.pickup <= limit &&
        ride.fare != null && ride.fare >= minimum

    fun save(store: SharedPreferences) {
        store.edit { putInt("limit", limit).putInt("minimum", minimum).putInt("cost", perKm) }
    }

    companion object {
        fun read(store: SharedPreferences) = Rules(
            store.getInt("limit", 2).coerceIn(1,10), store.getInt("minimum", 200).coerceIn(0,1000),
            store.getInt("cost", 5).coerceIn(0,30)
        )
    }
}

data class Shift(
    val connected: Set<String> = emptySet(),
    val offers: List<Ride> = emptyList()
) {
    val active = offers.filter { it.provider in connected }.distinctBy { it.provider to it.id }
    fun sorted(order: Order) = when(order) {
        Order.PICKUP -> active.sortedWith(compareBy<Ride> { it.pickup ?: Double.MAX_VALUE }.thenByDescending { it.fare })
        Order.PAY -> active.sortedByDescending { it.fare }
        Order.RATE -> active.sortedByDescending { it.rate }
        Order.SHORT -> active.sortedBy { it.distance ?: Double.MAX_VALUE }
        Order.LONG -> active.sortedByDescending { it.distance }
        Order.NEW -> active.sortedByDescending { it.postedAt }
    }
}
