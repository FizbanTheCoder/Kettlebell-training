package pl.fizban.cleanemup.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.cleanemup.data.Fmt
import pl.fizban.cleanemup.data.Program
import pl.fizban.cleanemup.data.SessionId
import pl.fizban.cleanemup.data.Store
import pl.fizban.cleanemup.data.WorkoutLog
import pl.fizban.cleanemup.engine.Cue
import pl.fizban.cleanemup.engine.Phase
import pl.fizban.cleanemup.engine.SessionEngine

@Composable
fun SessionScreen(onExit: () -> Unit) {
    val engine = Active.engine
    val id = Active.id
    if (engine == null || id == null) {
        LaunchedEffect(Unit) { onExit() }
        return
    }
    val ctx = LocalContext.current
    val now = Active.now
    val act: ((Long) -> List<Cue>) -> Unit = { f ->
        val t = SystemClock.elapsedRealtime()
        Feedback.play(ctx, f(t))
        Active.now = t + 1
    }

    var abortOpen by remember { mutableStateOf(false) }
    BackHandler { abortOpen = true }

    val phase = engine.phase
    val bg by animateColorAsState(phaseColor(phase, engine.started), label = "phaseBg")
    val ratioTxt = Program.ratioNumber(engine.restRatio)

    Column(Modifier.fillMaxSize().background(bg).padding(16.dp)) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tydzień ${id.week} · Dzień ${id.day}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextMain)
                Text(
                    "2 × ${Active.kg} kg · praca:przerwa ${Program.ratioLabel(engine.restRatio)} · razem ${Fmt.mmss(engine.totalMs(now))}",
                    color = TextMain.copy(alpha = 0.75f),
                    fontSize = 13.sp
                )
            }
            TextButton(onClick = onExit) { Text("Menu", color = TextMain) }
            TextButton(onClick = { abortOpen = true }) { Text("✕", fontSize = 22.sp, color = TextMain) }
        }
        Spacer(Modifier.height(10.dp))
        SetDots(engine, now)

        // Middle (scrollable)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))
            when (phase) {
                Phase.READY -> ReadyPanel(engine, id, now)
                Phase.PREP -> PrepPanel(engine, now)
                Phase.WORK -> WorkPanel(engine, id, now)
                Phase.REST -> RestPanel(engine, id, now, ratioTxt)
                Phase.DONE -> DonePanel(engine, id, now)
            }
            Spacer(Modifier.height(12.dp))
        }

        // Buttons
        when (phase) {
            Phase.READY -> BigButton(
                if (engine.started) "START SERII ${engine.currentSet}" else "START",
                Green
            ) { act { engine.start(it) } }
            Phase.PREP -> OutlinedButton(
                onClick = { act { engine.skipRest(it) } },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) { Text("Zaczynam od razu", color = TextMain, fontSize = 16.sp) }
            Phase.WORK -> BigButton("KONIEC SERII", Color(0xFFFFFFFF), textColor = Color(0xFF8E2A0E), height = 120) {
                act { engine.finishSet(it) }
            }
            Phase.REST -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { act { _ -> engine.undoFinish(); emptyList() } },
                    modifier = Modifier.weight(1f).height(56.dp)
                ) { Text("↶ Cofnij koniec serii", color = TextMain) }
                OutlinedButton(
                    onClick = { act { engine.skipRest(it) } },
                    modifier = Modifier.weight(1f).height(56.dp)
                ) { Text("Pomiń przerwę ⏭", color = TextMain) }
            }
            Phase.DONE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("ZAPISZ TRENING", Green) {
                    Store.add(
                        WorkoutLog(
                            week = id.week,
                            day = id.day,
                            dateMs = System.currentTimeMillis(),
                            kg = Active.kg,
                            ratio = engine.restRatio,
                            works = engine.works.toList(),
                            rests = engine.rests.toList(),
                            totalMs = engine.totalMs(now),
                        )
                    )
                    Active.clear()
                    onExit()
                }
                TextButton(
                    onClick = { act { _ -> engine.undoFinish(); emptyList() } },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("↶ Cofnij – seria jeszcze trwa", color = TextMain) }
            }
        }
    }

    if (abortOpen) {
        AlertDialog(
            onDismissRequest = { abortOpen = false },
            title = { Text("Przerwać trening?") },
            text = { Text("Serie z tej sesji nie zostaną zapisane. Żeby wyjść bez przerywania, użyj „Menu”.") },
            confirmButton = {
                TextButton(onClick = {
                    abortOpen = false
                    Active.clear()
                    onExit()
                }) { Text("Przerwij") }
            },
            dismissButton = { TextButton(onClick = { abortOpen = false }) { Text("Wróć") } }
        )
    }
}

@Composable
private fun SetDots(engine: SessionEngine, now: Long) {
    val done = engine.works.size
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..engine.totalSets) {
            val c = when {
                i <= done -> TextMain
                i == engine.currentSet && engine.phase == Phase.WORK -> Orange
                else -> TextMain.copy(alpha = 0.25f)
            }
            Box(Modifier.size(16.dp).clip(CircleShape).background(c))
            Spacer(Modifier.width(8.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(
            if (engine.phase == Phase.DONE) "Wszystkie serie" else "Seria ${engine.currentSet} z ${engine.totalSets}",
            color = TextMain,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
    // `now` keeps this composable recomposing with the clock.
    if (now < 0) Text("")
}

@Composable
private fun PhaseLabel(text: String) {
    Text(text, color = TextMain.copy(alpha = 0.85f), fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
}

@Composable
private fun BigTime(text: String, size: Int = 96) {
    Text(
        text,
        style = TextStyle(fontFeatureSettings = "tnum"),
        color = TextMain,
        fontSize = size.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun Hint(text: String, color: Color = TextMain.copy(alpha = 0.8f)) {
    Text(text, color = color, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp))
}

@Composable
private fun BigButton(
    label: String,
    color: Color,
    textColor: Color = Color.White,
    height: Int = 72,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(height.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = textColor)
    ) {
        Text(label, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
    }
}

@Composable
private fun ReadyPanel(engine: SessionEngine, id: SessionId, now: Long) {
    if (!engine.started) {
        PhaseLabel("GOTOWY?")
        BigTime("0:00")
        Hint("Ustaw dwa odważniki 2 × ${Active.kg} kg przed sobą. Po START seria liczy się w górę – stuknij KONIEC SERII, gdy odłożysz odważniki.")
        Spacer(Modifier.height(16.dp))
        ComplexBox(id.day, -1)
    } else {
        PhaseLabel("PRZERWA MINĘŁA")
        BigTime("+" + Fmt.mmss(engine.restSoFarMs(now) - (engine.lastWorkMs() * engine.restRatio).toLong()), 72)
        Hint("Przerwa trwa już ${Fmt.mmss(engine.restSoFarMs(now))}. Bierz odważniki i startuj serię ${engine.currentSet}.")
        Spacer(Modifier.height(16.dp))
        ComplexBox(id.day, -1)
    }
}

@Composable
private fun PrepPanel(engine: SessionEngine, now: Long) {
    PhaseLabel("PRZYGOTUJ SIĘ")
    BigTime(Fmt.countdown(engine.remainingMs(now)), 120)
    Hint("Seria 1 zacznie się po sygnale.")
}

@Composable
private fun WorkPanel(engine: SessionEngine, id: SessionId, now: Long) {
    PhaseLabel("PRACA")
    BigTime(Fmt.mmssTenths(engine.elapsedMs(now)), 84)
    val prev = Store.previousSameDay(id.day, id.index)
    val setIdx = engine.currentSet - 1
    if (prev != null && setIdx < prev.works.size) {
        Hint("Poprzednio (T${prev.week}·D${prev.day}) seria ${engine.currentSet}: ${Fmt.mmss(prev.works[setIdx])}")
    } else if (engine.works.isNotEmpty()) {
        Hint("Poprzednia seria: ${Fmt.mmss(engine.lastWorkMs())}")
    }
    Spacer(Modifier.height(16.dp))
    ComplexBox(id.day, -1, big = true)
}

@Composable
private fun RestPanel(engine: SessionEngine, id: SessionId, now: Long, ratioTxt: String) {
    val planned = engine.plannedRestMs()
    val remaining = engine.remainingMs(now)
    PhaseLabel("PRZERWA")
    BigTime(Fmt.countdown(remaining), 112)
    LinearProgressIndicator(
        progress = { (1f - remaining.toFloat() / planned.coerceAtLeast(1L)).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        color = TextMain,
        trackColor = TextMain.copy(alpha = 0.2f)
    )
    Spacer(Modifier.height(12.dp))
    Text(
        "Seria ${engine.works.size}: ${Fmt.mmssTenths(engine.lastWorkMs())} × $ratioTxt = ${Fmt.mmss(planned)}",
        color = TextMain,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Hint("Następna: seria ${engine.currentSet} z ${engine.totalSets}" + if (Store.settings.autoStart) " – wystartuje sama" else "")
    Spacer(Modifier.height(16.dp))
    ComplexBox(id.day, -1)
}

@Composable
private fun DonePanel(engine: SessionEngine, id: SessionId, now: Long) {
    PhaseLabel("KONIEC")
    BigTime(Fmt.mmss(engine.totalMs(now)), 84)
    Hint("Całkowity czas sesji")
    Spacer(Modifier.height(12.dp))
    val work = engine.works.sum()
    val avg = if (engine.works.isEmpty()) 0L else work / engine.works.size
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        engine.works.forEachIndexed { i, w ->
            Row {
                Text("Seria ${i + 1}", Modifier.weight(1f), color = TextMain)
                Text(Fmt.mmssTenths(w), color = TextMain, fontWeight = FontWeight.Bold)
                if (i < engine.rests.size) {
                    Text("  · przerwa ${Fmt.mmss(engine.rests[i])}", color = Muted)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Czas pracy: ${Fmt.mmss(work)} · śr. seria ${Fmt.mmss(avg)}", color = Orange, fontWeight = FontWeight.Bold)
        val prev = Store.previousSameDay(id.day, id.index)
        if (prev != null) {
            val diff = (avg - prev.avgWorkMs) / 1000
            val sign = if (diff > 0) "+" else if (diff < 0) "−" else "±"
            Text(
                "vs T${prev.week}·D${prev.day}: śr. seria ${Fmt.mmss(prev.avgWorkMs)} ($sign${kotlin.math.abs(diff)} s)",
                color = Muted
            )
        }
    }
}

@Composable
private fun ComplexBox(day: Int, highlight: Int, big: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x33000000)).padding(14.dp)
    ) {
        Text("KOMPLEKS · DZIEŃ $day", color = TextMain.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        ComplexList(day, highlight, big)
    }
}
