package pl.fizban.kettlebell.ui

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.kettlebell.data.DayPlan
import pl.fizban.kettlebell.data.Plan
import pl.fizban.kettlebell.data.Store
import pl.fizban.kettlebell.data.WeightEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun TodayScreen(
    onStart: (DayPlan) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiet: () -> Unit,
    onOpenTimer: () -> Unit
) {
    val s = Store.settings
    val today = LocalDate.now()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(fmtDateFull(today).replaceFirstChar { it.uppercase() }, color = Muted)

        if (s.startEpochDay == null) {
            SectionCard("Witaj! Zacznijmy 💪") {
                Text("Plan: 3 cykle × (Burn EXTREME → Giant X1/X2/X3 → Maximorum), razem ${Plan.totalDays / 7} tygodni, z dietą opartą na mielonym indyku.")
                Spacer(Modifier.height(8.dp))
                Bullet("Ustaw datę startu (najlepiej poniedziałek).")
                Bullet("Wpisz obciążenia kettli (możesz poprawić po tygodniu testowym).")
                Bullet("Zapisz dzisiejszą wagę w Dzienniku.")
                Bullet("Programy zalecają konsultację z lekarzem przed startem, szczególnie przy nadwadze i po 30 r.ż.")
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    val d = nextMonday(today)
                    Store.updateSettings(s.copy(startEpochDay = d.toEpochDay()))
                }) { Text("Start od najbliższego poniedziałku (${fmtShort(nextMonday(today))})") }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { Store.updateSettings(s.copy(startEpochDay = today.toEpochDay())) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A3A3A), contentColor = Color.White)
                ) { Text("Start dzisiaj") }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onOpenSettings) { Text("Ustawienia i obciążenia") }
            }
            WeightQuick()
        } else {
            val plan = Plan.dayPlan(s, today)
            val idx = Plan.dayIndex(s, today) ?: 0
            when {
                idx < 0 -> {
                    val first = Plan.dayPlan(s, today.plusDays((-idx).toLong()))
                    SectionCard("Start za ${-idx} dni") {
                        Text("Plan rusza ${fmtDateFull(LocalDate.ofEpochDay(s.startEpochDay))}.")
                        Text("Do tego czasu: spacery, sen, robienie zakupów i gotowanie zapasu indyka.", color = Muted)
                    }
                    if (first != null) {
                        SectionCard("Pierwszy dzień") {
                            first.session?.let { SessionDetails(it, first) } ?: Text(first.restTitle)
                        }
                    }
                }
                plan == null -> SectionCard("Plan ukończony! 🏆") {
                    Text("Przeszedłeś wszystkie 3 cykle. Zrób test RM, porównaj wagę z początkiem i zaplanuj kolejny etap w Ustawieniach.")
                }
                else -> TodayPlan(plan, onStart, onOpenDiet, onOpenTimer)
            }
            WeightQuick()
            if (plan != null) {
                val tomorrow = Plan.dayPlan(s, today.plusDays(1))
                if (tomorrow != null) {
                    SectionCard("Jutro", accent = Muted) {
                        Text(tomorrow.session?.let { "${it.title} · ${it.scheme} · ${it.minutes} min" } ?: tomorrow.restTitle)
                        Text("Dieta: ${tomorrow.diet.title}", color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TodayPlan(plan: DayPlan, onStart: (DayPlan) -> Unit, onOpenDiet: () -> Unit, onOpenTimer: () -> Unit) {
    val progress = (plan.dayIndex + 1).toFloat() / Plan.totalDays
    SectionCard(plan.stage.title) {
        Text(plan.label, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Orange, trackColor = Color(0xFF3A3A3A))
        Spacer(Modifier.height(4.dp))
        Text("Dzień ${plan.dayIndex + 1} z ${Plan.totalDays} (${(progress * 100).toInt()}%)", fontSize = 12.sp, color = Muted)
    }

    val session = plan.session
    val done = Store.workoutsOn(plan.date.toEpochDay())
    if (session != null) {
        SectionCard("Trening dnia") {
            SessionDetails(session, plan)
            Spacer(Modifier.height(12.dp))
            if (done.isNotEmpty()) {
                val w = done.last()
                Text("✓ Zrobione: ${w.sets.size} serii, ${w.totalReps} powt., ${w.durationSec / 60} min", color = Green, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
            }
            if (Workout.active) {
                Button(onClick = onOpenTimer, modifier = Modifier.fillMaxWidth()) { Text("⏱️ Wróć do trwającego treningu") }
            } else {
                Button(onClick = { onStart(plan) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (done.isEmpty()) "▶  START TRENINGU" else "▶  Zrób jeszcze raz", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    } else {
        SectionCard(plan.restTitle, accent = Green) {
            plan.restTips.forEach { Bullet(it) }
        }
    }

    SectionCard("Dieta: ${plan.diet.title}", accent = Green) {
        Text(plan.diet.summary, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        MealChecklist(plan.date.toEpochDay(), plan)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onOpenDiet) { Text("Przepisy, produkty, zasady →") }
    }
}

@Composable
fun WeightQuick() {
    val todayEpoch = Store.today()
    val todays = Store.weights.firstOrNull { it.epochDay == todayEpoch }
    val first = Store.weights.firstOrNull()
    val last = Store.weights.lastOrNull()
    var value by remember(todays) { mutableDoubleStateOf(todays?.kg ?: last?.kg ?: 0.0) }
    SectionCard("Waga", accent = Blue) {
        if (first != null && last != null) {
            val diff = last.kg - first.kg
            val days = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(first.epochDay), LocalDate.ofEpochDay(last.epochDay))
            Text(
                "Start ${fmtNum(first.kg)} kg → teraz ${fmtNum(last.kg)} kg  (${if (diff <= 0) "" else "+"}${fmtNum(Math.round(diff * 10) / 10.0)} kg w $days dni)",
                fontWeight = FontWeight.SemiBold
            )
            val goal = Store.settings.goalKg
            if (goal > 0) Text("Do celu (${fmtNum(goal)} kg): ${fmtNum(Math.round((last.kg - goal) * 10) / 10.0)} kg", color = Muted)
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField("Waga dziś (kg)", value, Modifier.weight(1f)) { value = it }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                if (value > 20) Store.setWeight(WeightEntry(todayEpoch, value, todays?.waistCm ?: 0.0))
            }) { Text(if (todays == null) "Zapisz" else "Popraw") }
        }
        if (todays != null) Text("✓ Zapisano dziś: ${fmtNum(todays.kg)} kg", color = Green, style = MaterialTheme.typography.bodySmall)
    }
}

fun nextMonday(d: LocalDate): LocalDate {
    var x = d
    while (x.dayOfWeek.value != 1) x = x.plusDays(1)
    return x
}
