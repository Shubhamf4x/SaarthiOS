package `in`.saarthi.driver

import androidx.core.content.edit
import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dateFormat=DateTimeFormatter.ofPattern("d MMM yyyy")
private fun Long?.display() = this?.let(::cash) ?: "—"

@Composable
fun Earnings(book: Book, listening: Boolean, connections: ()->Unit) {
    var period by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    var editing by remember { mutableStateOf(false) }
    val context=LocalContext.current
    val end=picked ?: book.today
    val start=when(period) { 1->end.minusDays(6); 2->end.withDayOfMonth(1); else->end }
    val pending=remember(book.rows) {
        book.rows.keys.filter { it.startsWith("review.") }.sortedByDescending { it.substringAfterLast('.') }
    }
    val summary=remember(book.rows,start,end) { totals(book.rows,start,end) }
    Across {
        listOf("Day","7 days","Month").forEachIndexed { i,name ->
            FilterChip(selected=period==i,onClick={period=i},label={Label(name,14,ink,600)})
        }
        IconButton(onClick={
            val picker=DatePickerDialog(context,{_,y,m,d->picked=LocalDate.of(y,m+1,d)},end.year,end.monthValue-1,end.dayOfMonth)
            picker.datePicker.maxDate=System.currentTimeMillis()
            picker.show()
        }) { Icon(Icons.Rounded.CalendarMonth,"Select end date",tint=accent) }
    }
    Column(Modifier.fillMaxWidth().background(gradient,rounded).padding(19.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Label(if(period==0) (if(end==book.today) "Today  •  " else "")+end.format(dateFormat)
            else start.format(dateFormat)+" – "+end.format(dateFormat),14,white)
        Label(summary.gross.display(),32,white,700)
        Label("Recorded earnings",14,white)
        HorizontalDivider(color=white.copy(.25f))
        Across { Label(if(summary.costs!=null && !summary.completeCosts) "Costs (partial)" else "Running costs",14,white);Label(summary.costs.display(),15,white,600) }
        Across { Label("After costs",15,white,600);Label(summary.net.display(),17,white,700) }
    }
    if(pending.isNotEmpty()) Label("Awaiting review below • ${pending.size} alerts",14,accent,600)
    if(end!=book.today) TextButton(onClick={picked=null;period=0}) {Label("Back to today",14,accent)}
    Column(Modifier.fillMaxWidth().background(panel,rounded).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Button(onClick={editing=true},modifier=Modifier.fillMaxWidth()) {
            Label("Edit totals for "+end.format(dateFormat),15,white,600)
        }
        Label("By app",18,ink,700)
        DriverAppInfo.entries.forEach { app ->
            Across { Label(app.title,15,ink);Label(summary.values[app.name].display(),16,accent,700) }
        }
        Label("Only recorded amounts are included. Enter costs for each earning day to see the net total.",13,muted)
    }
    if(editing) DayEditor(book,end) {editing=false}
    val enabled=book.rows["detect"]==true
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Across {
            Label("Detect earnings",Modifier.weight(1f),18,ink,700)
            Switch(checked=enabled,onCheckedChange={book.prefs.edit { putBoolean("detect",it) }})
        }
        Label("Save amounts from new completed-trip alerts on this device for review. Only confirmed amounts count. Check each app’s statement for missed trips.",14,muted)
        if(!listening) TextButton(onClick=connections) {Label("Connect driver apps",15,accent,600)}
    }

    if(pending.isNotEmpty()) Label("Review • All dates (${pending.size})",18,ink,700)
    pending.take(10).forEach { key ->
        val parts=key.split(".")
        val amount=book.rows[key] as? Long ?: return@forEach
        val current=book.rows["day.${parts[1]}.${parts[2]}"] as? Long ?: 0L
        Column(Modifier.fillMaxWidth().background(panel,rounded).padding(16.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Label(fieldName(parts[2])+" • "+LocalDate.parse(parts[1]).format(dateFormat),15,ink,600)
            Label(cash(amount),22,accent,700)
            Label("Daily total  "+cash(current)+" → "+cash(current+amount)+". Skip if already included.",14,muted)
            Across {
                TextButton(onClick={book.resolve(key,false)}) { Label("Skip",15,accent) }
                Button(onClick={book.resolve(key,true)}) { Label("Add to total",15,white,600) }
            }
        }
    }
}

@Composable
private fun DayEditor(book: Book,date: LocalDate,close: ()->Unit) {
    val values=remember(book,date) { mutableStateMapOf<String,String>().apply {
        val existing=book.day(date)
        fields.forEach { put(it,existing.values[it]?.let(::amountText).orEmpty()) }
    } }
    AlertDialog(onDismissRequest=close,title={Label(date.format(dateFormat),21,ink,700)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Label("Enter each app’s full daily earnings in ₹. Saving replaces that day’s totals. Clear a field to remove it.",14,muted)
            fields.forEach { field ->
                val value=values.getValue(field)
                OutlinedTextField(value,{ values[field]=it.trim() },label={Label(fieldName(field),14,muted)},
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,
                    isError=value.isNotEmpty() && paise(value)==null,modifier=Modifier.fillMaxWidth())
            }
            if(values.values.any { it.isNotEmpty() && paise(it)==null }) Label("Use up to 7 digits and 2 decimal places.",14,accent)
            Label("Include fuel, tolls and other costs once. Enter 0 if there were none.",13,muted)
        }
    },confirmButton={
        TextButton(enabled=values.values.all { it.isEmpty() || paise(it)!=null },onClick={book.saveDay(date,values);close()}) { Label("Save totals",15,if(values.values.all { it.isEmpty() || paise(it)!=null }) accent else muted.copy(alpha=.5f),600) }
    },dismissButton={TextButton(onClick=close) {Label("Cancel",15,muted)}})
}
