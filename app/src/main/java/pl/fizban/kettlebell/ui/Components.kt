package pl.fizban.kettlebell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.kettlebell.data.DayPlan
import pl.fizban.kettlebell.data.DietType
import pl.fizban.kettlebell.data.MealDay
import pl.fizban.kettlebell.data.Session
import pl.fizban.kettlebell.data.Store
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

val Orange = Color(0xFFFF7A1A)
val Blue = Color(0xFF4FC3F7)
val Green = Color(0xFF81C784)
val Red = Color(0xFFE57373)
val Purple = Color(0xFFBA68C8)
val Muted = Color(0xFF9E9E9E)

val PL: Locale = Locale.forLanguageTag("pl-PL")

@Composable
fun KbTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Orange,
            onPrimary = Color.Black,
            secondary = Blue,
            onSecondary = Color.Black,
            tertiary = Green,
            background = Color(0xFF111111),
            surface = Color(0xFF181818),
            surfaceVariant = Color(0xFF242424),
            onSurfaceVariant = Color(0xFFDDDDDD)
        ),
        content = content
    )
}

@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, accent: Color = Orange, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

@Composable
fun Pill(text: String, color: Color = Orange) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Bullet(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text("•", color = Orange, modifier = Modifier.width(14.dp))
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun NumberField(label: String, value: Double, modifier: Modifier = Modifier, onChange: (Double) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value == 0.0) "" else fmtNum(value)) }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            t.replace(',', '.').toDoubleOrNull()?.let(onChange)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

fun fmtNum(d: Double): String =
    if (d % 1.0 == 0.0) d.toLong().toString() else String.format(Locale.US, "%.1f", d).replace('.', ',')

fun fmtTime(ms: Long): String {
    val neg = ms < 0
    val t = abs(ms) / 1000
    return (if (neg) "+" else "") + String.format(Locale.US, "%d:%02d", t / 60, t % 60)
}

fun fmtDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEE d MMM", PL))
fun fmtDateFull(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", PL))
fun fmtShort(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("dd.MM", PL))

fun intensityColor(i: String): Color = when (i) {
    "Ciężki" -> Red
    "Lekki" -> Green
    "Test" -> Purple
    "Moc" -> Blue
    else -> Orange
}

@Composable
fun SessionDetails(session: Session, plan: DayPlan?) {
    val s = Store.settings
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill(session.intensity, intensityColor(session.intensity))
        Pill("${session.minutes} min", Blue)
        if (plan != null && plan.rpe.isNotBlank()) Pill("RPE ${plan.rpe}", Purple)
    }
    Spacer(Modifier.height(8.dp))
    Text(session.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(session.scheme, color = Orange)
    Spacer(Modifier.height(6.dp))
    session.exercises.forEach { ex ->
        val kg = s.load(ex.load)
        val load = if (kg > 0) (if (ex.pair) "2 × ${fmtNum(kg)} kg" else "${fmtNum(kg)} kg") else ""
        val repsInfo = if (ex.frontSquat && s.fsOption > 0) (if (s.fsOption == 1) " (opcja B: +1 powt.)" else " (opcja C: ×2 powt.)") else ""
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(ex.name + repsInfo, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(load, color = Blue)
        }
    }
    Spacer(Modifier.height(6.dp))
    session.notes.forEach { Bullet(it) }
}

@Composable
fun MealChecklist(epochDay: Long, plan: DayPlan) {
    val diet = plan.diet
    val md = Store.meal(epochDay)
    if (diet.type == DietType.FAST) {
        Row(
            Modifier.fillMaxWidth().clickable { Store.setMeal(epochDay, md.copy(fastOk = !md.fastOk)) }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckBox(md.fastOk, Green)
            Spacer(Modifier.width(10.dp))
            Text(if (md.fastOk) "Post utrzymany 💪" else "Zaznacz, gdy utrzymasz post")
        }
    } else if (diet.trackable) {
        for (i in 0 until diet.meals) {
            val mask = md.meals.getOrElse(i) { 0 }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Posiłek ${i + 1}", modifier = Modifier.width(86.dp))
                PortionToggle("Białko", mask and 1 != 0, Red) { toggleMeal(epochDay, md, i, 1) }
                if (diet.starch > 0) PortionToggle("Skrobia", mask and 2 != 0, Orange) { toggleMeal(epochDay, md, i, 2) }
                PortionToggle("Warzywa", mask and 4 != 0, Green) { toggleMeal(epochDay, md, i, 4) }
            }
        }
    } else {
        Text("Dzień refeed – nie liczysz porcji. Jedz normalnie, do sytości.", color = Muted)
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Woda: ", fontWeight = FontWeight.SemiBold)
        Text("${md.water} × 250 ml", color = Blue, modifier = Modifier.weight(1f))
        SmallBtn("−") { Store.setMeal(epochDay, md.copy(water = (md.water - 1).coerceAtLeast(0))) }
        Spacer(Modifier.width(8.dp))
        SmallBtn("+") { Store.setMeal(epochDay, md.copy(water = md.water + 1)) }
    }
}

private fun toggleMeal(day: Long, md: MealDay, i: Int, bit: Int) {
    val list = md.meals.toMutableList()
    while (list.size <= i) list.add(0)
    list[i] = list[i] xor bit
    Store.setMeal(day, md.copy(meals = list))
}

@Composable
fun PortionToggle(label: String, on: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (on) color.copy(alpha = 0.85f) else Color(0xFF333333))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text((if (on) "✓ " else "") + label, fontSize = 12.sp, color = if (on) Color.Black else Color(0xFFCCCCCC), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun CheckBox(on: Boolean, color: Color) {
    Box(
        Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(if (on) color else Color(0xFF3A3A3A)),
        contentAlignment = Alignment.Center
    ) {
        if (on) Text("✓", color = Color.Black, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SmallBtn(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF3A3A3A)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

fun mealProgress(epochDay: Long, plan: DayPlan): Pair<Int, Int> {
    val diet = plan.diet
    if (!diet.trackable) return 0 to 0
    val md = Store.meal(epochDay)
    var done = 0
    var total = 0
    for (i in 0 until diet.meals) {
        val mask = md.meals.getOrElse(i) { 0 }
        total += 2 + (if (diet.starch > 0) 1 else 0)
        if (mask and 1 != 0) done++
        if (mask and 4 != 0) done++
        if (diet.starch > 0 && mask and 2 != 0) done++
    }
    return done to total
}
