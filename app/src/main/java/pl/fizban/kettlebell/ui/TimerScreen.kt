package pl.fizban.kettlebell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.kettlebell.data.DayPlan
import pl.fizban.kettlebell.data.Plan
import pl.fizban.kettlebell.data.Store
import java.time.LocalDate

@Composable
fun TimerScreen(onStart: (DayPlan) -> Unit) {
    val view = LocalView.current
    val keepOn = Workout.active || Interval.active
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when {
            Interval.active -> IntervalPanel()
            Workout.active -> WorkoutPanel()
            else -> Idle(onStart)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Idle(onStart: (DayPlan) -> Unit) {
    val plan = Plan.dayPlan(Store.settings, LocalDate.now())
    val session = plan?.session
    SectionCard("Dzisiejsza sesja") {
        if (plan != null && session != null) {
            SessionDetails(session, plan)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { onStart(plan) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("▶  START", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Text(if (plan == null) "Brak planu na dziś (ustaw datę startu)." else "Dziś dzień wolny – ${plan.restTitle.lowercase()}.", color = Muted)
            Text("Zaległy trening możesz zrobić z zakładki Plan (kliknij dzień).", color = Muted, fontSize = 13.sp)
        }
    }
    SectionCard("Timery pomocnicze", accent = Blue) {
        ToolButton("🔥 Rozgrzewka – 5 × 60 s (Giant X / Maximorum)") { Interval.start("Rozgrzewka", Interval.warmUp) }
        ToolButton("🧊 Regeneracja KBE – 10 min + prysznic kontrastowy") { Interval.start("Regeneracja KBE", Interval.kbeRecovery) }
        ToolButton("🚿 Prysznic kontrastowy – 7 × (30 s zimna / 60 s ciepła)") { Interval.start("Prysznic kontrastowy", Interval.contrastShower) }
        ToolButton("🧘 Schłodzenie – oddech 5 min + rozciąganie 5 min") { Interval.start("Schłodzenie", Interval.coolDown) }
        ToolButton("⏱️ Odliczanie 20 min") { Interval.start("Odliczanie", listOf("Czas" to 1200)) }
    }
}

@Composable
private fun ToolButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(text, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
    }
}

@Composable
private fun WorkoutPanel() {
    val session = Workout.session ?: return
    val now = Ticker.now
    val settings = Store.settings
    val elapsed = Workout.elapsed(now)
    val total = session.minutes * 60_000L
    val remaining = total - elapsed
    val rest = if (Workout.sets.isEmpty()) elapsed else elapsed - Workout.lastSetAt
    var finishOpen by remember { mutableStateOf(false) }
    var discardOpen by remember { mutableStateOf(false) }

    Text(session.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    Text(Workout.meta, color = Muted, fontSize = 12.sp)

    // Big clock
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (remaining <= 0) Green.copy(alpha = 0.25f) else Color(0xFF1F1F1F))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (remaining > 0) "POZOSTAŁO" else "CZAS MINĄŁ – dokończ serię", color = Muted, fontSize = 12.sp)
            Text(fmtTime(remaining), fontSize = 64.sp, fontWeight = FontWeight.Black, color = if (remaining > 0) Color.White else Green)
            LinearProgressIndicator(
                progress = { (elapsed.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = Orange,
                trackColor = Color(0xFF3A3A3A)
            )
            Spacer(Modifier.height(8.dp))
            Text("Przerwa: ${fmtTime(rest)}", color = Blue, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (!Workout.running) Text("PAUZA", color = Red, fontWeight = FontWeight.Bold)
        }
    }

    // Next set
    val cur = Workout.current(settings.fsOption)
    if (cur != null) {
        val (ex, planned) = cur
        val reps = (planned + Workout.adjust).coerceAtLeast(0)
        val kg = settings.load(ex.load)
        SectionCard("Seria ${Workout.sets.size + 1}") {
            Text(ex.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (kg > 0) Text(if (ex.pair) "2 × ${fmtNum(kg)} kg" else "${fmtNum(kg)} kg", color = Blue)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallBtn("−") { Workout.adjust = Workout.adjust - 1 }
                Text(
                    "$reps",
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Black,
                    color = Orange,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                SmallBtn("+") { Workout.adjust = Workout.adjust + 1 }
            }
            Text("powtórzeń" + if (Workout.adjust != 0) " (plan: $planned)" else "", color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { Workout.completeSet(Ticker.now) },
                modifier = Modifier.fillMaxWidth().height(72.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black)
            ) {
                Text("✓  SERIA ZROBIONA", fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
            val next = session.step(Workout.sets.size + 1, settings.fsOption)
            Spacer(Modifier.height(6.dp))
            Text("Potem: ${next.first.name} × ${next.second}", color = Muted, fontSize = 13.sp)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { Workout.toggle(Ticker.now) }, modifier = Modifier.weight(1f)) {
            Text(if (Workout.running) "⏸ Pauza" else "▶ Wznów")
        }
        OutlinedButton(onClick = { Workout.undo(Ticker.now) }, enabled = Workout.sets.isNotEmpty(), modifier = Modifier.weight(1f)) {
            Text("↶ Cofnij serię")
        }
    }

    // Stats
    SectionCard("Licznik", accent = Blue) {
        val byEx = Workout.sets.groupBy { it.ex }
        if (byEx.isEmpty()) Text("Jeszcze żadnej serii. Dawaj! 💪", color = Muted)
        byEx.forEach { (name, list) ->
            Row(Modifier.fillMaxWidth()) {
                Text(name, modifier = Modifier.weight(1f))
                Text("${list.size} serii · ${list.sumOf { it.reps }} powt.", fontWeight = FontWeight.Bold, color = Orange)
            }
        }
        if (Workout.sets.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Razem: ${Workout.sets.size} serii, ${Workout.sets.sumOf { it.reps }} powtórzeń", fontWeight = FontWeight.Bold)
            Text("Ostatnie: " + Workout.sets.takeLast(8).joinToString(" · ") { it.reps.toString() }, color = Muted, fontSize = 12.sp)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { finishOpen = true }, modifier = Modifier.weight(1f)) { Text("🏁 Zakończ i zapisz") }
        TextButton(onClick = { discardOpen = true }) { Text("Anuluj", color = Red) }
    }

    SectionCard("Wskazówki", accent = Muted) { session.notes.forEach { Bullet(it) } }

    if (finishOpen) FinishDialog(onDismiss = { finishOpen = false })
    if (discardOpen) {
        AlertDialog(
            onDismissRequest = { discardOpen = false },
            title = { Text("Anulować trening?") },
            text = { Text("Serie z tej sesji nie zostaną zapisane.") },
            confirmButton = { TextButton(onClick = { Workout.discard(); discardOpen = false }) { Text("Anuluj trening", color = Red) } },
            dismissButton = { TextButton(onClick = { discardOpen = false }) { Text("Wróć") } }
        )
    }
}

@Composable
private fun FinishDialog(onDismiss: () -> Unit) {
    var rpe by remember { mutableIntStateOf(7) }
    var note by remember { mutableStateOf("") }
    val recovery = Workout.session?.recoveryMinutes ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zapisz trening") },
        text = {
            Column {
                Text("${Workout.sets.size} serii · ${Workout.sets.sumOf { it.reps }} powtórzeń")
                Spacer(Modifier.height(10.dp))
                Text("Jak ciężko było? RPE: $rpe / 10", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (v in 5..10) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (v == rpe) Orange else Color(0xFF3A3A3A))
                                .clickable { rpe = v },
                            contentAlignment = Alignment.Center
                        ) { Text("$v", color = if (v == rpe) Color.Black else Color.White) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Notatka (samopoczucie, technika)") })
                if (recovery > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text("Teraz $recovery min aktywnej regeneracji – timer w zakładce Trening.", color = Blue, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Workout.finish(Ticker.now, rpe, note)
                onDismiss()
            }) { Text("Zapisz", color = Orange) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Wróć") } }
    )
}

@Composable
private fun IntervalPanel() {
    val now = Ticker.now
    val (idx, left) = Interval.position(now)
    val phases = Interval.phases
    val finished = idx >= phases.size
    Text(Interval.name, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF1F1F1F)).padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (finished) {
                Text("KONIEC ✓", fontSize = 48.sp, fontWeight = FontWeight.Black, color = Green)
            } else {
                Text("${idx + 1} / ${phases.size}", color = Muted)
                Text(phases[idx].first, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(fmtTime(left), fontSize = 64.sp, fontWeight = FontWeight.Black)
                if (!Interval.running) Text("PAUZA", color = Red, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (Interval.elapsed(now).toFloat() / Interval.total.coerceAtLeast(1L)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = Blue,
                trackColor = Color(0xFF3A3A3A)
            )
        }
    }
    if (!finished && idx + 1 < phases.size) Text("Następnie: ${phases[idx + 1].first}", color = Muted)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!finished) {
            OutlinedButton(onClick = { Interval.toggle(Ticker.now) }, modifier = Modifier.weight(1f)) {
                Text(if (Interval.running) "⏸ Pauza" else "▶ Wznów")
            }
        }
        Button(onClick = { Interval.stop() }, modifier = Modifier.weight(1f)) { Text(if (finished) "Gotowe" else "■ Stop") }
    }
    if (Workout.active) Text("Trening w toku czeka – po zamknięciu tego timera wrócisz do niego.", color = Muted, fontSize = 12.sp)
    Spacer(Modifier.width(1.dp))
}
