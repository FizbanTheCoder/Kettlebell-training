package pl.fizban.cleanemup.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.cleanemup.data.Fmt
import pl.fizban.cleanemup.data.Program
import pl.fizban.cleanemup.data.SessionId
import pl.fizban.cleanemup.data.Store

@Composable
fun HomeScreen(onStart: (SessionId) -> Unit, onResume: () -> Unit, onHistory: () -> Unit) {
    var selected by remember { mutableStateOf(Store.nextSession()) }
    var settingsOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    val settings = Store.settings
    val spec = Program.week(selected.week)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Clean ’Em Up 2.0", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TextMain)
                Text("Kompleks z dwoma odważnikami · 9 tygodni", color = Muted, fontSize = 13.sp)
            }
            TextButton(onClick = { settingsOpen = true }) { Text("⚙", fontSize = 24.sp) }
        }

        val activeId = Active.id
        if (Active.engine != null && activeId != null) {
            SectionCard("Trening w toku") {
                Text("Tydzień ${activeId.week} · Dzień ${activeId.day}", color = TextMain, fontWeight = FontWeight.Bold)
                Button(onClick = onResume, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("WRÓĆ DO TRENINGU", fontWeight = FontWeight.Bold)
                }
            }
        }

        SectionCard("Odważniki (10RM wyciskania)") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    Store.update(settings.copy(kgPerBell = (settings.kgPerBell - 2).coerceAtLeast(4)))
                }) { Text("−2", fontSize = 18.sp) }
                Text(
                    "2 × ${settings.kgPerBell} kg",
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextMain
                )
                OutlinedButton(onClick = {
                    Store.update(settings.copy(kgPerBell = (settings.kgPerBell + 2).coerceAtMost(48)))
                }) { Text("+2", fontSize = 18.sp) }
            }
        }

        SectionCard(if (Store.isDone(selected)) "Wybrana sesja (zrobiona)" else "Następna sesja") {
            Text(
                "Tydzień ${selected.week} · Dzień ${selected.day}",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = TextMain
            )
            Text(
                "${spec.sets} serie · praca : przerwa = ${Program.ratioLabel(spec.restRatio)}",
                color = Orange,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Przerwa po serii = czas serii × ${Program.ratioNumber(spec.restRatio)}",
                color = Muted,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(4.dp))
            ComplexList(selected.day, highlight = -1)
            val prev = Store.previousSameDay(selected.day, selected.index)
            if (prev != null) {
                Text(
                    "Poprzednio (T${prev.week}·D${prev.day}): śr. seria ${Fmt.mmss(prev.avgWorkMs)}, razem ${Fmt.mmss(prev.totalMs)}",
                    color = Muted,
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { onStart(selected) },
                enabled = Active.engine == null,
                modifier = Modifier.fillMaxWidth().height(60.dp)
            ) {
                Text("▶  START", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }

        SectionCard("Plan · ${Store.history.map { it.key }.distinct().size}/27") {
            for (w in Program.weeks) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(92.dp)) {
                        Text("Tydzień ${w.week}", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("${w.sets} serie · ${Program.ratioLabel(w.restRatio)}", color = Muted, fontSize = 12.sp)
                    }
                    for (d in 1..3) {
                        val id = SessionId(w.week, d)
                        val done = Store.isDone(id)
                        val isSel = id == selected
                        Box(
                            Modifier.weight(1f).height(46.dp).padding(3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (done) Color(0xFF23452A) else CardBg2)
                                .border(
                                    if (isSel) 2.dp else 0.dp,
                                    if (isSel) Orange else Color.Transparent,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selected = id },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (done) "✓ D$d" else "D$d",
                                color = if (done) Green else TextMain,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onHistory, modifier = Modifier.weight(1f).height(48.dp)) { Text("Dziennik") }
            OutlinedButton(onClick = { infoOpen = true }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Jak liczę czas?") }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (settingsOpen) SettingsDialog(onDismiss = { settingsOpen = false })
    if (infoOpen) {
        AlertDialog(
            onDismissRequest = { infoOpen = false },
            confirmButton = { TextButton(onClick = { infoOpen = false }) { Text("OK") } },
            title = { Text("Jak liczony jest czas") },
            text = {
                Text(
                    "Seria to cały kompleks dnia bez odkładania odważników, po 6 powtórzeń każdego ćwiczenia.\n\n" +
                        "1. Stoper serii liczy w górę od sygnału START.\n" +
                        "2. Po odłożeniu odważników stukasz KONIEC SERII.\n" +
                        "3. Przerwa = czas serii × proporcja tygodnia (×2 w tyg. 1–3, ×1,5 w tyg. 4–6, ×1 w tyg. 7–9). Zrobisz serię w 1:10 przy 1:2 – odpoczywasz 2:20.\n" +
                        "4. Sygnały: 10 s przed końcem przerwy, potem 3-2-1 i START. Następna seria startuje sama (można wyłączyć w ustawieniach).\n\n" +
                        "Szybsza seria to krótsza przerwa, więc z tygodnia na tydzień gęstość rośnie."
                )
            }
        )
    }
}

@Composable
fun ComplexList(day: Int, highlight: Int, big: Boolean = false) {
    val list = Program.exercises(day)
    Column(verticalArrangement = Arrangement.spacedBy(if (big) 6.dp else 4.dp)) {
        list.forEachIndexed { i, ex ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(if (big) 30.dp else 24.dp).clip(RoundedCornerShape(50))
                        .background(if (i == highlight) Orange else CardBg2),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${i + 1}", fontSize = if (big) 14.sp else 12.sp, color = TextMain, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    ex.pl,
                    Modifier.weight(1f),
                    color = TextMain,
                    fontSize = if (big) 20.sp else 16.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(ex.en, color = Muted, fontSize = if (big) 14.sp else 12.sp)
                Spacer(Modifier.width(10.dp))
                Text("×${ex.reps}", color = Orange, fontSize = if (big) 20.sp else 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SettingsDialog(onDismiss: () -> Unit) {
    val s = Store.settings
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Gotowe") } },
        title = { Text("Ustawienia") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Odliczanie przed 1. serią", color = Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (sec in listOf(0, 5, 10, 15, 20)) {
                        val sel = s.prepSec == sec
                        Box(
                            Modifier.clip(RoundedCornerShape(8.dp))
                                .background(if (sel) Orange else CardBg2)
                                .clickable { Store.update(s.copy(prepSec = sec)) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text("${sec}s", color = if (sel) Bg else TextMain, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                ToggleRow("Następna seria startuje sama po przerwie", s.autoStart) {
                    Store.update(s.copy(autoStart = it))
                }
                ToggleRow("Dźwięk", s.sound) { Store.update(s.copy(sound = it)) }
                ToggleRow("Wibracje", s.vibrate) { Store.update(s.copy(vibrate = it)) }
            }
        }
    )
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        Switch(checked = value, onCheckedChange = onChange)
    }
}
