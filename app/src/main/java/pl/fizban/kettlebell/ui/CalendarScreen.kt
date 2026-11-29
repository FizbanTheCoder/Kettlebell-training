package pl.fizban.kettlebell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.kettlebell.data.DayPlan
import pl.fizban.kettlebell.data.DietType
import pl.fizban.kettlebell.data.Plan
import pl.fizban.kettlebell.data.StageKind
import pl.fizban.kettlebell.data.Store
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun CalendarScreen(onStart: (DayPlan) -> Unit) {
    val s = Store.settings
    val today = LocalDate.now()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(today) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (s.startEpochDay == null) {
            SectionCard("Brak daty startu") { Text("Ustaw datę startu na ekranie „Dziś” albo w Ustawieniach.") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { month = month.minusMonths(1) }) { Text("◀", fontSize = 20.sp) }
            Text(
                month.format(DateTimeFormatter.ofPattern("LLLL yyyy", PL)).replaceFirstChar { it.uppercase() },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = { month = YearMonth.now(); selected = today }) { Text("Dziś") }
            TextButton(onClick = { month = month.plusMonths(1) }) { Text("▶", fontSize = 20.sp) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach {
                Text(it, modifier = Modifier.weight(1f), color = Muted, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val days = month.lengthOfMonth()
        val cells = offset + days
        val rows = (cells + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 0 until 7) {
                        val n = r * 7 + c - offset + 1
                        Box(Modifier.weight(1f).aspectRatio(0.8f)) {
                            if (n in 1..days) {
                                val date = month.atDay(n)
                                DayCell(date, date == today, date == selected) { selected = date }
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("Ciężki", Red); Pill("Średni", Orange); Pill("Lekki", Green); Pill("Moc", Blue); Pill("Test", Purple)
        }
        Text("✓ = trening zapisany · 🍽 = refeed · ⏸ = post", color = Muted, fontSize = 12.sp)

        val plan = Plan.dayPlan(s, selected)
        SectionCard(fmtDateFull(selected).replaceFirstChar { it.uppercase() }) {
            if (plan == null) {
                Text("Poza planem.", color = Muted)
            } else {
                Text(plan.label, color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                val session = plan.session
                if (session != null) {
                    SessionDetails(session, plan)
                    Spacer(Modifier.height(10.dp))
                    val logged = Store.workoutsOn(selected.toEpochDay())
                    logged.forEach {
                        Text("✓ ${it.sets.size} serii · ${it.totalReps} powt. · ${it.durationSec / 60} min · RPE ${it.rpe}", color = Green)
                    }
                    if (!selected.isAfter(today)) {
                        Button(onClick = { onStart(plan) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (selected == today) "▶ Trenuj" else "▶ Nadrób ten trening (zapis z tą datą)")
                        }
                    }
                } else {
                    Text(plan.restTitle, fontWeight = FontWeight.Bold)
                    plan.restTips.forEach { Bullet(it) }
                }
                Spacer(Modifier.height(8.dp))
                Text("Dieta: ${plan.diet.title}", color = Green, fontWeight = FontWeight.SemiBold)
                Text(plan.diet.summary, fontSize = 13.sp)
            }
        }

        SectionCard("Etapy planu") {
            val currentIdx = Plan.dayIndex(s, today)
            Plan.stages.forEach { st ->
                val start = Plan.dateOf(s, st.startDay)
                val end = Plan.dateOf(s, st.endDay - 1)
                val isNow = currentIdx != null && currentIdx >= st.startDay && currentIdx < st.endDay
                val color = when (st.kind) {
                    StageKind.TEST -> Purple
                    StageKind.KBE -> Red
                    StageKind.GIANT -> Orange
                    StageKind.MAX -> Blue
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isNow) color.copy(alpha = 0.2f) else Color.Transparent)
                        .clickable { if (start != null) { selected = start; month = YearMonth.from(start) } }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("C${st.cycle}", color = Muted, modifier = Modifier.padding(end = 8.dp), fontSize = 12.sp)
                    Text(st.shortTitle + " · ${st.weeks} tyg.", color = color, fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    if (start != null && end != null) Text("${fmtShort(start)}–${fmtShort(end)}", color = Muted, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DayCell(date: LocalDate, isToday: Boolean, isSelected: Boolean, onClick: () -> Unit) {
    val plan = Plan.dayPlan(Store.settings, date)
    val session = plan?.session
    val color = when {
        plan == null -> Color(0xFF1E1E1E)
        session == null -> Color(0xFF2A2A2A)
        else -> intensityColor(session.intensity).copy(alpha = 0.35f)
    }
    val done = Store.workouts.any { it.epochDay == date.toEpochDay() }
    Column(
        Modifier.fillMaxSize()
            .clip(RoundedCornerShape(8.dp))
            .background(color)
            .border(
                width = if (isSelected || isToday) 2.dp else 0.dp,
                color = if (isSelected) Color.White else if (isToday) Orange else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("${date.dayOfMonth}", fontSize = 13.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal, color = if (isToday) Orange else Color.White)
        if (session != null) Text(session.code, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = intensityColor(session.intensity))
        val mark = when {
            done -> "✓"
            plan?.diet?.type == DietType.REFEED -> "🍽"
            plan?.diet?.type == DietType.FAST -> "⏸"
            else -> ""
        }
        if (mark.isNotEmpty()) Text(mark, fontSize = 10.sp, color = Green)
    }
}
