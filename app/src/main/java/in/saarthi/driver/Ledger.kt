package `in`.saarthi.driver

import androidx.core.content.edit
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.*
import java.util.Locale
import java.text.NumberFormat
import kotlinx.coroutines.delay

private val moneyInput = Regex("""[0-9]{1,7}(?:\.[0-9]{1,2})?""")
fun paise(input: String): Long? = input.takeIf(moneyInput::matches)
    ?.toBigDecimal()?.movePointRight(2)?.longValueExact()
fun amountText(value: Long) = value.toBigDecimal().movePointLeft(2).stripTrailingZeros().toPlainString()
fun cash(value: Long): String {
    val number = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"))
    number.minimumFractionDigits = if(value%100==0L) 0 else 2
    return (if(value < 0) "−₹" else "₹") + number.format(kotlin.math.abs(value).toBigDecimal().movePointLeft(2))
}

private val finished = Regex("""\b(?:trip|ride|booking) (?:completed|complete|finished|ended)\b""", RegexOption.IGNORE_CASE)
private val excludePayout = Regex("""\b(?:today|daily|weekly|yesterday|bonus|estimated?|cash to collect|refund|cancelled|canceled|pending|transfer|wallet|incentive|up to|request|offer|earn more|promotion|otp|tip|adjustment|reversed)\b""",RegexOption.IGNORE_CASE)
private val currency = Regex("""₹|\b(?:INR|Rs)\b""",RegexOption.IGNORE_CASE)
private val payout = Regex("""\b(?:you earned|your earnings|trip earnings|ride earnings|net earnings)\s*[:\-]?\s*(?:₹|INR|Rs\.?)\s*(\d{1,3}(?:,\d{3}){1,2}|\d{1,7})(\.\d{1,2})?(?!\d|[.,]\d|\s*[-–%])""",RegexOption.IGNORE_CASE)

fun detectedPayout(text: String): Long? {
    if (!finished.containsMatchIn(text) || excludePayout.containsMatchIn(text) ||
        currency.findAll(text).take(2).count()!=1) return null
    val match = payout.find(text) ?: return null
    return paise(match.groupValues[1].replace(",","")+match.groupValues[2])?.takeIf { it>0 }
}

fun Context.ledger(uid: String) = getSharedPreferences("ledger-$uid",Context.MODE_PRIVATE)
fun SharedPreferences.queue(source: DriverAppInfo, time: Long, amount: Long) {
    val day = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
    val token = "seen.${source.name}.$amount"
    if(time <= getLong(token,0L)) return
    edit {
        putLong(token,time+120000L)
        all.keys.filter { it.startsWith("seen.") && getLong(it,0L)<time }.forEach { remove(it) }
        putLong("review.$day.${source.name}.$time",amount)
    }
}

const val COST = "cost"
val fields = DriverAppInfo.entries.map { it.name } + COST
fun fieldName(key: String) = if(key==COST) "Running costs" else DriverAppInfo.valueOf(key).title
data class DayTotals(val values: Map<String,Long>, val completeCosts: Boolean=true) {
    val gross = values.filterKeys { it!=COST }.values.takeIf { it.isNotEmpty() }?.sum()
    val costs = values[COST]
    val net = if(completeCosts && costs!=null && gross!=null) gross-costs else null
}
fun totals(rows: Map<String,*>, start: LocalDate, end: LocalDate): DayTotals {
    val amounts = mutableMapOf<String,Long>()
    var completeCosts = true
    var day = start
    while(day<=end) {
        val prefix = "day.$day."
        if(fields.any { it!=COST && rows.containsKey(prefix+it) } && !rows.containsKey(prefix+COST)) completeCosts=false
        for(field in fields) {
            val value = rows[prefix+field] as? Long ?: continue
            amounts[field]=(amounts[field] ?: 0L)+value
        }
        day=day.plusDays(1)
    }
    return DayTotals(amounts,completeCosts)
}

class Book(val prefs: SharedPreferences) {
    var rows by mutableStateOf<Map<String,*>>(prefs.all)
    var today by mutableStateOf(LocalDate.now())
    fun refresh() { rows=prefs.all; today=LocalDate.now() }
    val todayGross by derivedStateOf { day(today).gross }
    fun day(date: LocalDate) = totals(rows,date,date)
    fun saveDay(date: LocalDate, values: Map<String,String>) {
        prefs.edit {
            fields.forEach { field ->
                val key="day.$date.$field"
                val text=values.getValue(field)
                if(text.isBlank()) remove(key) else putLong(key,requireNotNull(paise(text)))
            }
        }
    }
    fun resolve(key: String, add: Boolean) {
        val value=prefs.getLong(key,-1L)
        if(value<=0) return
        prefs.edit {
            remove(key)
            if(add) {
                val parts=key.split(".")
                val target="day.${parts[1]}.${parts[2]}"
                putLong(target,prefs.getLong(target,0L)+value)
            }
        }
    }
}

@Composable
fun rememberBook(uid: String): Book {
    val context = LocalContext.current
    val book=remember(uid) { Book(context.ledger(uid)) }
    DisposableEffect(book) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val refresh = Runnable { book.refresh() }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _,_ ->
            handler.removeCallbacks(refresh)
            handler.post(refresh)
        }
        book.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            book.prefs.unregisterOnSharedPreferenceChangeListener(listener)
            handler.removeCallbacks(refresh)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { book.refresh() }
    LaunchedEffect(book,book.today) {
        val midnight = book.today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
        delay((midnight.toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1))
        book.today = LocalDate.now()
    }
    return book
}
