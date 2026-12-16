package `in`.saarthi.driver

import kotlin.math.roundToInt

enum class DriverAppInfo(val title: String, val packageId: String) {
    UBER("Uber Driver", "com.ubercab.driver"),
    OLA("Ola Driver", "com.olacabs.oladriver"),
    RAPIDO("Rapido Captain", "com.rapido.rider"),
    INDRIVE("inDrive", "sinet.startup.inDriver")
}

object OfferParser {
    private val request = Regex(
        """\b(?:(?:new|incoming|available|nearby)\s+(?:ride|trip|booking|request)|(?:ride|trip|booking)\s+(?:request|offer|available|alert)|accept\s+(?:(?:this|the|a)\s+)?(?:trip|ride|booking))\b|नई (?:राइड|ट्रिप|बुकिंग)|राइड अनुरोध""",
        RegexOption.IGNORE_CASE
    )
    private val exclude = Regex(
        """\b(?:cancelled|canceled|completed|expired|missed|withdrawn|declined|accepted|ended|bonus|promo|incentive|earnings|otp|verification|delivered|rejected|unavailable|no longer|looking for)\b|रद्द|समाप्त""",
        RegexOption.IGNORE_CASE
    )
    private val money = Regex("""(?:₹|INR\b|Rs\.?)\s*((?:[0-9]{1,3}(?:,[0-9]{3}){1,2}|[0-9]{1,5})(?:\.[0-9]{1,2})?)(?![\d.,]\d|\d)""", RegexOption.IGNORE_CASE)
    private val pickupLabel = """(?:pick[ -]?up|पिकअप)"""
    private val coords = Regex("""$pickupLabel(?:\s+coordinates)?\s*[:=]\s*\(?(-?\d{1,2}\.\d{3,8})\s*,\s*(-?\d{1,3}\.\d{3,8})(?![\d.])""", RegexOption.IGNORE_CASE)
    private val passenger = Regex("""\b(?:your driver|driver is|drivers? (?:responded|offered)|your (?:ride|request|trip|booking)|counteroffer|courier|delivery)\b""",RegexOption.IGNORE_CASE)
    private val tripLabel = """(?:trip|ride|drop|ट्रिप|यात्रा)"""
    private val length = """(?<![\d.,])((?:\d,\d{3}|\d{1,4})(?:\.\d{1,2})?)\s*(km|किमी|m|मीटर)(?![a-z])"""
    private fun labelled(label: String) = Regex(
        """$label(?:\s+distance)?\s*(?:is|:|-|•)?\s*$length""", RegexOption.IGNORE_CASE
    )
    private val pickup = labelled(pickupLabel)
    private val trip = labelled(tripLabel)
    private val away = Regex("""$length\s+(?:away|to pickup|दूर)\b""", RegexOption.IGNORE_CASE)

    private fun distance(match: MatchResult?): Double? {
        if (match == null) return null
        val value = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        return if (match.groupValues[2].equals("m",true) || match.groupValues[2]=="मीटर") value / 1000 else value
    }

    fun parse(source: DriverAppInfo, key: String, text: String, postedAt: Long, timeout: Long): Ride? {
        if (text.length > 1201 || !request.containsMatchIn(text) || exclude.containsMatchIn(text)) return null
        if (source == DriverAppInfo.INDRIVE && passenger.containsMatchIn(text)) return null
        val point = coords.findAll(text).singleOrNull()?.let {
            val lat = it.groupValues[1].toDoubleOrNull() ?: return@let null
            val lng = it.groupValues[2].toDoubleOrNull() ?: return@let null
            if (lat in -85.0..85.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)) MapPoint(lat,lng) else null
        }
        val amount = money.findAll(text).singleOrNull()?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()?.takeIf { it in 0.0..99999.99 }?.roundToInt()

        val lifetime = if (timeout > 0) minOf(90_000L, timeout) else 90_000L
        val pickupMatch = pickup.find(text) ?: away.find(text)
        val tripMatch = trip.findAll(text).firstOrNull {
            pickupMatch == null || it.groups[1]?.range != pickupMatch.groups[1]?.range
        }
        return Ride(
            key, source.title, amount, distance(pickupMatch),
            distance(tripMatch), postedAt, postedAt + lifetime, point
        )
    }
}
