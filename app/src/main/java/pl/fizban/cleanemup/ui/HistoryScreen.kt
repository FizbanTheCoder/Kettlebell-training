package pl.fizban.cleanemup.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.cleanemup.data.Fmt
import pl.fizban.cleanemup.data.Program
import pl.fizban.cleanemup.data.SessionId
import pl.fizban.cleanemup.data.Store
import pl.fizban.cleanemup.data.WorkoutLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val ctx = LocalContext.current
    var toDelete by remember { mutableStateOf<WorkoutLog?>(null) }
    val df = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("pl", "PL")) }
    val logs = Store.history.sortedByDescending { it.dateMs }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("←", fontSize = 22.sp) }
            Text("Dziennik", Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextMain)
            if (logs.isNotEmpty()) {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Clean Em Up 2.0 – dziennik")
                        putExtra(Intent.EXTRA_TEXT, Store.exportCsv())
                    }
                    ctx.startActivity(Intent.createChooser(send, "Eksport CSV"))
                }) { Text("CSV") }
            }
        }

        if (logs.isEmpty()) {
            SectionCard {
                Text("Brak zapisanych treningów. Po pierwszej sesji zobaczysz tu czasy serii i postęp.", color = Muted)
            }
        } else {
            for (day in 1..3) {
                val series = Store.history.filter { it.day == day }
                    .sortedBy { SessionId(it.week, it.day).index }
                if (series.size >= 2) {
                    SectionCard("Dzień $day · średni czas serii") {
                        TrendChart(series.map { it.avgWorkMs })
                        Text(
                            series.joinToString("  ") { "T${it.week} ${Fmt.mmss(it.avgWorkMs)}" },
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            for (h in logs) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Tydzień ${h.week} · Dzień ${h.day}",
                                color = TextMain,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                            Text(
                                "${df.format(Date(h.dateMs))} · 2 × ${h.kg} kg · ${Program.ratioLabel(h.ratio)}",
                                color = Muted,
                                fontSize = 13.sp
                            )
                        }
                        TextButton(onClick = { toDelete = h }) { Text("Usuń", color = Muted) }
                    }
                    Text(
                        "Serie: " + h.works.joinToString("  ") { Fmt.mmss(it) },
                        color = TextMain
                    )
                    if (h.rests.isNotEmpty()) {
                        Text("Przerwy: " + h.rests.joinToString("  ") { Fmt.mmss(it) }, color = Muted, fontSize = 13.sp)
                    }
                    Text(
                        "Razem ${Fmt.mmss(h.totalMs)} · praca ${Fmt.mmss(h.works.sum())} · śr. seria ${Fmt.mmss(h.avgWorkMs)}",
                        color = Orange,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    val del = toDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Usunąć wpis?") },
            text = { Text("Tydzień ${del.week} · Dzień ${del.day} – ${df.format(Date(del.dateMs))}") },
            confirmButton = {
                TextButton(onClick = {
                    Store.remove(del)
                    toDelete = null
                }) { Text("Usuń") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Anuluj") } }
        )
    }
}

/** Simple bar chart: lower bar = faster set. */
@Composable
private fun TrendChart(values: List<Long>) {
    val max = (values.maxOrNull() ?: 1L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(90.dp)) {
        val n = values.size
        val gap = 6.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val h = size.height * (v.toFloat() / max)
            drawRect(
                color = if (i == n - 1) Orange else Color(0xFF555555),
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h)
            )
        }
    }
}
