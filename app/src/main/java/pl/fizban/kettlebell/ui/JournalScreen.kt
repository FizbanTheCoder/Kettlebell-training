@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package pl.fizban.kettlebell.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.kettlebell.data.Plan
import pl.fizban.kettlebell.data.Store
import pl.fizban.kettlebell.data.WeightEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun JournalScreen() {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val sections = listOf("Statystyki", "Treningi", "Waga")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            sections.forEachIndexed { i, name ->
                FilterChip(
                    selected = section == i,
                    onClick = { section = i },
                    label = { Text(name) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Orange, selectedLabelColor = Color.Black)
                )
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (section) {
                0 -> Stats()
                1 -> Workouts()
                else -> Weights()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ============================================================== STATS

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.padding(vertical = 6.dp)) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Black, color = color)
        Text(label, fontSize = 12.sp, color = Muted)
    }
}

@Composable
private fun StatRow(vararg items: Triple<String, String, Color>) {
    Row(Modifier.fillMaxWidth()) {
        items.forEach { (l, v, c) -> StatTile(l, v, c, Modifier.weight(1f)) }
    }
}

private fun fmtBig(d: Double): String = when {
    d >= 1_000_000 -> fmtNum(Math.round(d / 100_000.0) / 10.0) + " mln"
    d >= 10_000 -> fmtNum(Math.round(d / 100.0) / 10.0) + " t"
    else -> fmtNum(Math.round(d).toDouble())
}

@Composable
private fun Stats() {
    val ws = Store.workouts
    val s = Store.settings
    val today = LocalDate.now()
    val todayEpoch = today.toEpochDay()
    if (ws.isEmpty()) {
        SectionCard("Statystyki") { Text("Zapisz pierwszy trening, a tu pojawią się statystyki. 💪", color = Muted) }
    }

    val totalSets = ws.sumOf { it.sets.size }
    val totalReps = ws.sumOf { it.totalReps }
    val tonnage = ws.sumOf { it.tonnage }
    val minutes = ws.sumOf { it.durationSec } / 60
    val avgRpe = if (ws.isEmpty()) 0.0 else ws.map { it.rpe }.average()

    SectionCard("Podsumowanie") {
        StatRow(
            Triple("treningów", "${ws.size}", Orange),
            Triple("godzin", fmtNum(Math.round(minutes / 6.0) / 10.0), Blue),
            Triple("śr. RPE", if (ws.isEmpty()) "–" else fmtNum(Math.round(avgRpe * 10) / 10.0), Purple)
        )
        StatRow(
            Triple("serii", "$totalSets", Orange),
            Triple("powtórzeń", "$totalReps", Green),
            Triple("kg podniesione", fmtBig(tonnage), Red)
        )
    }

    // Plan adherence & streak
    val start = s.startEpochDay
    if (start != null && todayEpoch >= start) {
        val doneDays = ws.map { it.epochDay }.toSet()
        var planned = 0
        var done = 0
        val lastIdx = minOf((todayEpoch - start).toInt(), Plan.totalDays - 1)
        for (i in 0..lastIdx) {
            val d = LocalDate.ofEpochDay(start + i)
            val p = Plan.dayPlan(s, d) ?: continue
            if (p.session == null) continue
            if (i == lastIdx && start + i == todayEpoch && (start + i) !in doneDays) continue // today not finished yet
            planned++
            if ((start + i) in doneDays) done++
        }
        // streak of consecutive planned sessions done (going back)
        var streak = 0
        var i = lastIdx
        while (i >= 0) {
            val day = start + i
            val p = Plan.dayPlan(s, LocalDate.ofEpochDay(day))
            if (p?.session != null) {
                if (day in doneDays) streak++
                else if (day != todayEpoch) break
            }
            i--
        }
        val pct = if (planned == 0) 0 else done * 100 / planned
        SectionCard("Realizacja planu", accent = Green) {
            StatRow(
                Triple("zrobione / zaplanowane", "$done/$planned", Green),
                Triple("realizacja", "$pct%", if (pct >= 80) Green else if (pct >= 50) Orange else Red),
                Triple("seria bez opuszczenia", "$streak", Orange)
            )
            val missed = planned - done
            if (missed > 0) Text("Opuszczone sesje: $missed. Jeśli coś wypadło – przesuń plan o dzień w Ustawieniach.", color = Muted, fontSize = 12.sp)
        }
    }

    // Last 7 / 30 days
    val last7 = ws.filter { it.epochDay > todayEpoch - 7 }
    val last30 = ws.filter { it.epochDay > todayEpoch - 30 }
    SectionCard("Ostatnio", accent = Blue) {
        StatRow(
            Triple("treningi (7 dni)", "${last7.size}", Blue),
            Triple("powt. (7 dni)", "${last7.sumOf { it.totalReps }}", Green),
            Triple("min (7 dni)", "${last7.sumOf { it.durationSec } / 60}", Orange)
        )
        StatRow(
            Triple("treningi (30 dni)", "${last30.size}", Blue),
            Triple("powt. (30 dni)", "${last30.sumOf { it.totalReps }}", Green),
            Triple("kg (30 dni)", fmtBig(last30.sumOf { it.tonnage }), Red)
        )
    }

    // Weekly volume chart
    if (ws.isNotEmpty()) {
        val thisMonday = nextMonday(today).minusDays(7)
        val weeks = (11 downTo 0).map { k ->
            val from = thisMonday.minusWeeks(k.toLong()).toEpochDay()
            val to = from + 7
            ws.filter { it.epochDay in from until to }.sumOf { it.totalReps }
        }
        SectionCard("Powtórzenia tygodniowo (12 tyg.)", accent = Orange) {
            BarChart(weeks, Orange)
            Row(Modifier.fillMaxWidth()) {
                Text(fmtShort(thisMonday.minusWeeks(11)), fontSize = 11.sp, color = Muted, modifier = Modifier.weight(1f))
                Text("ten tydzień: ${weeks.last()}", fontSize = 11.sp, color = Orange)
            }
        }
    }

    // Per exercise
    if (ws.isNotEmpty()) {
        val sets = ws.flatMap { it.sets }
        val byEx = sets.groupBy { it.ex }.toList().sortedByDescending { (_, l) -> l.sumOf { it.reps } }
        SectionCard("Ćwiczenia i rekordy", accent = Red) {
            byEx.forEach { (name, list) ->
                Text(name, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text("${list.size} serii · ${list.sumOf { it.reps }} powt.", modifier = Modifier.weight(1f), fontSize = 13.sp, color = Muted)
                    val best = list.maxByOrNull { it.reps * 1000 + it.kg }
                    val maxKg = list.maxOf { it.kg }
                    Text(
                        "max ${best?.reps ?: 0} powt. · ${fmtNum(maxKg)} kg",
                        fontSize = 13.sp, color = Orange
                    )
                }
            }
        }

        // Per stage
        val byStage = ws.groupBy { it.meta.split(" · ").take(2).joinToString(" · ") }
        SectionCard("Według etapów", accent = Purple) {
            byStage.forEach { (stage, list) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(stage.ifBlank { "Inne" }, modifier = Modifier.weight(1f), fontSize = 13.sp)
                    Text("${list.size} tr. · ${list.sumOf { it.totalReps }} powt.", fontSize = 13.sp, color = Purple)
                }
            }
        }

        // Session-to-session progress for same session type
        val byTitle = ws.groupBy { it.title }.filter { it.value.size >= 2 }
        if (byTitle.isNotEmpty()) {
            SectionCard("Postęp: pierwsza vs ostatnia sesja", accent = Green) {
                byTitle.forEach { (title, list) ->
                    val sorted = list.sortedBy { it.epochDay }
                    val a = sorted.first().totalReps
                    val b = sorted.last().totalReps
                    val diff = b - a
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(title, modifier = Modifier.weight(1f), fontSize = 13.sp)
                        Text("$a → $b (${if (diff >= 0) "+" else ""}$diff)", fontSize = 13.sp, color = if (diff >= 0) Green else Red)
                    }
                }
            }
        }
    }

    // Diet adherence
    if (start != null) {
        var done = 0
        var total = 0
        var fasts = 0
        var fastsOk = 0
        for (i in 1..14) {
            val d = today.minusDays(i.toLong())
            val p = Plan.dayPlan(s, d) ?: continue
            val (a, b) = mealProgress(d.toEpochDay(), p)
            done += a; total += b
            if (p.diet.type == pl.fizban.kettlebell.data.DietType.FAST) {
                fasts++
                if (Store.meal(d.toEpochDay()).fastOk) fastsOk++
            }
        }
        if (total > 0 || fasts > 0) {
            SectionCard("Dieta – ostatnie 14 dni", accent = Green) {
                StatRow(
                    Triple("porcji wg planu", if (total == 0) "–" else "${done * 100 / total}%", Green),
                    Triple("posty", "$fastsOk/$fasts", Blue),
                    Triple("śr. woda", fmtNum(avgWater(todayEpoch)) + " szkl.", Blue)
                )
            }
        }
    }

    // Weight summary
    val first = Store.weights.firstOrNull()
    val last = Store.weights.lastOrNull()
    if (first != null && last != null) {
        SectionCard("Sylwetka", accent = Blue) {
            val bmi = if (s.heightCm > 0) last.kg / ((s.heightCm / 100.0) * (s.heightCm / 100.0)) else 0.0
            StatRow(
                Triple("zmiana wagi", (if (last.kg - first.kg > 0) "+" else "") + fmtNum(Math.round((last.kg - first.kg) * 10) / 10.0) + " kg", if (last.kg <= first.kg) Green else Red),
                Triple("BMI", if (bmi > 0) fmtNum(Math.round(bmi * 10) / 10.0) else "–", Blue),
                Triple("talia", waistChange(), Orange)
            )
        }
    }
}

private fun avgWater(todayEpoch: Long): Double {
    val vals = (1..7).map { Store.meal(todayEpoch - it).water }.filter { it > 0 }
    return if (vals.isEmpty()) 0.0 else Math.round(vals.average() * 10) / 10.0
}

private fun waistChange(): String {
    val w = Store.weights.filter { it.waistCm > 0 }
    if (w.size < 1) return "–"
    val d = w.last().waistCm - w.first().waistCm
    return if (w.size == 1) fmtNum(w.first().waistCm) + " cm" else (if (d > 0) "+" else "") + fmtNum(Math.round(d * 10) / 10.0) + " cm"
}

@Composable
private fun BarChart(values: List<Int>, color: Color) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(120.dp).padding(vertical = 6.dp)) {
        val n = values.size
        val gap = 6f
        val bw = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val h = size.height * v / max
            drawRect(
                color = if (i == n - 1) color else color.copy(alpha = 0.55f),
                topLeft = Offset(i * (bw + gap), size.height - h),
                size = Size(bw, h.coerceAtLeast(2f))
            )
        }
    }
}

// ============================================================== WORKOUTS

@Composable
private fun Workouts() {
    val ctx = LocalContext.current
    val list = Store.workouts.sortedByDescending { it.id }
    OutlinedButton(onClick = {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Dziennik treningowy – Kettlebell Plan")
            putExtra(Intent.EXTRA_TEXT, Store.exportCsv())
        }
        ctx.startActivity(Intent.createChooser(send, "Eksportuj dziennik"))
    }, modifier = Modifier.fillMaxWidth()) { Text("📤 Eksportuj dziennik (CSV)") }

    if (list.isEmpty()) {
        SectionCard("Dziennik") { Text("Brak zapisanych treningów.", color = Muted) }
    }
    list.forEach { w -> androidx.compose.runtime.key(w.id) {
        var open by remember { mutableStateOf(false) }
        SectionCard(modifier = Modifier.clickable { open = !open }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(fmtDate(LocalDate.ofEpochDay(w.epochDay)), color = Orange, fontWeight = FontWeight.Bold)
                    Text(w.title, fontWeight = FontWeight.SemiBold)
                }
                Pill("RPE ${w.rpe}", Purple)
            }
            Text("${w.sets.size} serii · ${w.totalReps} powt. · ${w.durationSec / 60} min · ${fmtBig(w.tonnage)} kg", color = Muted, fontSize = 13.sp)
            if (open) {
                Spacer(Modifier.height(6.dp))
                Text(w.meta, color = Muted, fontSize = 12.sp)
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                w.sets.groupBy { it.ex }.forEach { (ex, sets) ->
                    Text(ex, fontWeight = FontWeight.SemiBold)
                    Text(sets.joinToString(" · ") { it.reps.toString() } + "  (${sets.sumOf { it.reps }} powt. × ${fmtNum(sets.first().kg)} kg)", fontSize = 13.sp, color = Muted)
                }
                if (w.note.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("📝 ${w.note}")
                }
                var confirm by remember { mutableStateOf(false) }
                TextButton(onClick = { if (confirm) Store.deleteWorkout(w.id) else confirm = true }) {
                    Text(if (confirm) "Na pewno usunąć?" else "Usuń wpis", color = Red)
                }
            }
        }
    } }
}

// ============================================================== WEIGHT

@Composable
private fun Weights() {
    val todayEpoch = Store.today()
    val todays = Store.weights.firstOrNull { it.epochDay == todayEpoch }
    val last = Store.weights.lastOrNull()
    var kg by remember(todays) { mutableDoubleStateOf(todays?.kg ?: last?.kg ?: 0.0) }
    var waist by remember(todays) { mutableDoubleStateOf(todays?.waistCm ?: 0.0) }
    SectionCard("Pomiar dziś", accent = Blue) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Waga (kg)", kg, Modifier.weight(1f)) { kg = it }
            NumberField("Talia (cm)", waist, Modifier.weight(1f)) { waist = it }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { if (kg > 20) Store.setWeight(WeightEntry(todayEpoch, kg, waist)) }, modifier = Modifier.fillMaxWidth()) {
            Text("Zapisz pomiar")
        }
        Text("Waż się rano, po toalecie, przed jedzeniem – zawsze tak samo.", color = Muted, fontSize = 12.sp)
    }
    val ws = Store.weights
    if (ws.size >= 2) {
        SectionCard("Wykres wagi", accent = Blue) {
            WeightChart(ws, Store.settings.goalKg)
            Row(Modifier.fillMaxWidth()) {
                Text(fmtShort(LocalDate.ofEpochDay(ws.first().epochDay)), fontSize = 11.sp, color = Muted, modifier = Modifier.weight(1f))
                Text(fmtShort(LocalDate.ofEpochDay(ws.last().epochDay)), fontSize = 11.sp, color = Muted)
            }
            val days = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(ws.first().epochDay), LocalDate.ofEpochDay(ws.last().epochDay)).coerceAtLeast(1)
            val perWeek = (ws.last().kg - ws.first().kg) / days * 7
            Text("Średnio ${fmtNum(Math.round(perWeek * 10) / 10.0)} kg / tydzień", fontWeight = FontWeight.SemiBold)
        }
    }
    SectionCard("Historia", accent = Muted) {
        if (ws.isEmpty()) Text("Brak pomiarów.", color = Muted)
        ws.reversed().forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(fmtDate(LocalDate.ofEpochDay(e.epochDay)), modifier = Modifier.width(100.dp), color = Muted)
                Text("${fmtNum(e.kg)} kg", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (e.waistCm > 0) Text("${fmtNum(e.waistCm)} cm", color = Orange, modifier = Modifier.padding(end = 8.dp))
                Text("✕", color = Red, modifier = Modifier.clickable { Store.deleteWeight(e.epochDay) }.padding(6.dp))
            }
        }
    }
}

@Composable
private fun WeightChart(ws: List<WeightEntry>, goal: Double) {
    val minKg = (ws.minOf { it.kg }.let { if (goal > 0) minOf(it, goal) else it }) - 1
    val maxKg = ws.maxOf { it.kg } + 1
    val d0 = ws.first().epochDay
    val span = (ws.last().epochDay - d0).coerceAtLeast(1)
    Row {
        Column(Modifier.height(160.dp).width(44.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(fmtNum(Math.round(maxKg).toDouble()), fontSize = 11.sp, color = Muted)
            Text(fmtNum(Math.round(minKg).toDouble()), fontSize = 11.sp, color = Muted)
        }
        Canvas(Modifier.weight(1f).height(160.dp)) {
            fun x(day: Long) = size.width * (day - d0) / span
            fun y(kg: Double) = (size.height * (1 - (kg - minKg) / (maxKg - minKg))).toFloat()
            if (goal > 0) {
                drawLine(Green.copy(alpha = 0.6f), Offset(0f, y(goal)), Offset(size.width, y(goal)), strokeWidth = 3f)
            }
            for (i in 1 until ws.size) {
                drawLine(Blue, Offset(x(ws[i - 1].epochDay), y(ws[i - 1].kg)), Offset(x(ws[i].epochDay), y(ws[i].kg)), strokeWidth = 5f)
            }
            ws.forEach { drawCircle(Orange, radius = 7f, center = Offset(x(it.epochDay), y(it.kg))) }
            drawCircle(Color.White, radius = 9f, center = Offset(x(ws.last().epochDay), y(ws.last().kg)), style = Stroke(width = 3f))
        }
    }
}
