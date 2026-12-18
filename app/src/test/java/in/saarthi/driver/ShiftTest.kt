package `in`.saarthi.driver

import org.junit.Assert.*
import org.junit.Test

class ShiftTest {
    private val ride = Ride("1","A",280,1.0,8.0,1000L,90000L)

    @Test fun noProviderMeansNoOffers() {
        val shift = Shift(offers = listOf(ride))
        assertTrue(shift.active.isEmpty())
    }

    @Test fun preferencesOnlyFilterHome() {
        val second = ride.copy(id="2", fare=400, pickup=3.0)
        val shift = Shift(setOf("A"),listOf(ride,second,ride))
        assertEquals(listOf(ride),shift.active.filter(Rules()::matches))
        assertEquals(listOf(second,ride),shift.sorted(Order.PAY))
        assertEquals(235,ride.net(5))
    }

    @Test fun matchingIdentifiersAcrossProvidersAreDistinct() {
        val shift = Shift(setOf("A","B"),listOf(ride,ride.copy(provider="B")))
        assertEquals(2,shift.active.size)
    }

    private fun parse(text: String, timeout: Long = 0) =
        OfferParser.parse(DriverAppInfo.OLA, "alert", text, 1000L, timeout)

    @Test fun labelledAlertMatchesHomeRules() {
        val offer = requireNotNull(parse("New ride request • ₹280 • Pickup: 1 km • Trip: 8 km"))
        assertEquals(235,offer.net(5))
        assertTrue(Rules().matches(offer))
        assertEquals(91000L,offer.expiresAt)
    }

    @Test fun partialAlertOnlyInAllRides() {
        val partial = requireNotNull(parse("Trip request 500 m away", 12000L))
        assertEquals(13000L,partial.expiresAt)
        assertEquals(0.5, partial.pickup)
        assertNull(partial.net(5))
        assertFalse(Rules().matches(partial))
        assertEquals(listOf(partial),Shift(setOf(partial.provider),listOf(partial)).active)
    }

    @Test fun ignoreUnrelatedAndFinishedAlerts() {
        listOf("Ride request cancelled", "Trip request expired", "New ride bonus ₹300",
            "Go online", "Ride request accepted", "Your OTP for a new booking").forEach { assertNull(parse(it)) }
    }

    @Test fun ambiguousFareIsUnknown() {
        assertNull(parse("Ride offer ₹200 + ₹20")?.fare)
        assertEquals(1251,parse("New booking INR 1,250.99")?.fare)
        assertEquals(1.5,parse("नई राइड पिकअप 1.5 किमी")?.pickup)
    }

    @Test fun missingDistancesSortLast() {
        val partial = ride.copy(id="2",pickup=null,distance=null)
        val shift = Shift(setOf("A"),listOf(partial,ride))
        listOf(Order.RATE, Order.SHORT, Order.LONG, Order.PICKUP).forEach {
            assertEquals(ride,shift.sorted(it).first())
        }
    }

    @Test fun distanceAwayIsNotAlsoTripLength() {
        val alert = requireNotNull(parse("New ride 1500 m away ₹220"))
        assertEquals(1.5,alert.pickup)
        assertEquals(1.5,parse("New ride 1,500 m away")?.pickup)
        assertNull(alert.distance)
        assertNull(alert.net(5))
    }

    @Test fun onlyUseExplicitPickupCoordinates() {
        assertEquals(MapPoint(17.385,78.486),parse("New ride pickup: 17.385,78.486")?.point)
        assertNull(parse("New ride pickup: 1 km Drop: 17.385,78.486")?.point)
        assertNull(parse("New ride pickup: 17.385,188.486")?.point)
    }

    @Test fun inDriveIgnoresPassengerUpdates() {
        fun alert(text: String) = OfferParser.parse(DriverAppInfo.INDRIVE,"a",text,1L,0L)
        assertEquals("inDrive",alert("New ride request ₹210")?.provider)
        assertNull(alert("Your ride request has a new offer"))
        assertNull(alert("New request for courier delivery"))
    }

    @Test fun completedEarningsRequireExplicitAmount() {
        assertEquals(125055L,detectedPayout("Ride completed • You earned ₹1,250.55"))
        assertEquals(22300L,detectedPayout("Trip complete. Net earnings: INR 223"))
        listOf("Ride request ₹500", "Trip completed ₹400", "Ride completed You earned ₹30 + ₹10",
            "Trip completed You earned ₹50 bonus", "You earned ₹700 today", "Wallet transfer ₹500",
            "Ride completed Estimated trip earnings: ₹200", "Trip completed You earned ₹100.456")
            .forEach { assertNull(it,detectedPayout(it)) }
    }

    @Test fun moneyIsExact() {
        assertEquals(110L,paise("1.10"))
        assertEquals("0.01",amountText(1))
        assertEquals("₹120.50",cash(12050L))
        listOf("", "-3","1.001","1e9").forEach { assertNull(paise(it)) }
    }

    @Test fun aggregateOnlyEnteredAmountsByDay() {
        val day=java.time.LocalDate.of(2026,12,14)
        val rows=mapOf("day.2026-12-14.UBER" to 12450L,"day.2026-12-14.OLA" to 1250L,
            "day.2026-12-14.cost" to 3000L,"review.2026-12-14.OLA.123" to 2600L,
            "day.2026-12-13.INDRIVE" to 8000L,"day.2026-12-07.RAPIDO" to 2000L)
        assertEquals(10700L, totals(rows,day,day).net)
        assertEquals(21700L, totals(rows,day.minusDays(6),day).gross)
        assertNull(totals(rows,day.minusDays(6),day).net)
        assertNull(totals(rows,day.plusDays(1),day.plusDays(1)).gross)
    }

    @Test fun phoneInputRequiresTenDigits() {
        assertFalse(completeMobile("123456789"))
        assertFalse(completeMobile("12345678901"))
        assertFalse(completeMobile("123456789a"))
        assertFalse(completeMobile("0123456789"))
        assertTrue(completeMobile("9876543210"))
        assertTrue(completeMobile("6000000000"))
        assertEquals("0123456789", mobileDigits("01234567891234"))
        assertEquals("9876543210", mobileDigits("+91 98765-43210"))
    }

    @Test fun otpRequiresExactlySixDigits() {
        assertEquals("012345", otpDigits("01 23-4567"))
        assertTrue(completeOtp("000000"))
        assertTrue(completeOtp("123456"))
        assertFalse(completeOtp("12345"))
        assertFalse(completeOtp("1234567"))
        assertFalse(completeOtp("12345a"))
    }

    @Test fun invalidCoordinatesAndOversizedAlertsAreSafe() {
        assertNull(parse("New ride pickup: २३.४५६,७२.१२३")?.point)
        assertNull(parse("New ride " + "a".repeat(1300)))
    }

    @Test fun disconnectedProviderIsFilteredOnCopy() {
        val shift = Shift(setOf("A"),listOf(ride))
        assertTrue(shift.copy(connected=emptySet()).active.isEmpty())
        assertEquals(listOf(ride),shift.active)
    }

    @Test fun partialCostsKeepNetUnknown() {
        val day = java.time.LocalDate.of(2026,12,1)
        val rows = mapOf("day.2026-12-01.UBER" to 5000L,"day.2026-12-02.cost" to 800L)
        assertNull(totals(rows,day,day.plusDays(1)).net)
        assertEquals(4200L,totals(rows + ("day.2026-12-01.cost" to 0L),day,day.plusDays(1)).net)
    }

    @Test fun oversizedAmountIsNeverRecommended() {
        val offer = requireNotNull(parse("New ride pickup 1 km ₹999,999,999,999"))
        assertNull(offer.fare)
        assertFalse(Rules().matches(offer))
    }
}
