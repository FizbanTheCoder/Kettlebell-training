package pl.fizban.dieta.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import pl.fizban.dieta.data.Ai
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.dieta.data.Rules
import pl.fizban.dieta.data.StepState
import pl.fizban.dieta.data.Store

@Composable
fun HistoryScreen(onOpenDay: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var reviewBusy by remember { mutableStateOf(false) }
    var reviewErr by remember { mutableStateOf("") }
    val s = Store.settings
    val today = Store.today()
    val logged = Store.days.values.filter { it.hasAnything || it.weightKg != null }.sortedByDescending { it.epochDay }
    val weights = Store.days.values.filter { it.weightKg != null }.sortedBy { it.epochDay }
        .map { it.epochDay to (it.weightKg ?: 0.0) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Historia", Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextMain)
            if (logged.isNotEmpty()) {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Dieta 7 kroków – eksport")
                        putExtra(Intent.EXTRA_TEXT, Store.exportCsv())
                    }
                    ctx.startActivity(Intent.createChooser(send, "Eksport CSV"))
                }) { Text("CSV") }
            }
        }

        // Last 7 days summary
        val last7 = (0 until 7).map { today - it }
        val good = last7.count { day -> Store.days[day]?.let { Rules.isGoodDay(it, s) } == true }
        SectionCard("Ostatnie 7 dni") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (day in last7.reversed()) {
                    val dl = Store.days[day]
                    val sc = if (dl == null) -1 else Rules.score(dl, s)
                    val ok = dl != null && Rules.isGoodDay(dl, s)
                    val brokenDay = dl != null && Rules.evaluate(dl, s).any { it.state == StepState.BROKEN }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(
                                when {
                                    ok -> Accent
                                    brokenDay -> Red
                                    sc >= 0 -> CardBg2
                                    else -> Bg
                                }
                            ).clickable { onOpenDay(day) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (sc < 0) "–" else "$sc", color = if (ok || brokenDay) Bg else TextMain, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            java.time.LocalDate.ofEpochDay(day).dayOfMonth.toString(),
                            color = Muted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            Text("Czyste dni: $good / 7 · seria: ${Rules.streak(Store.days, s, today)}", color = Muted, fontSize = 13.sp)
        }

        if (Store.ai.ready) {
            SectionCard("Przegląd tygodnia (AI)") {
                if (Store.lastReview.isNotBlank()) {
                    Text("Z dnia: ${dayLabel(Store.lastReviewDay)}", color = Muted, fontSize = 12.sp)
                    Text(Store.lastReview, color = TextMain, fontSize = 14.sp)
                } else {
                    Text("AI oceni ostatnie 7 dni względem 7 kroków i zaproponuje jedną zmianę.", color = Muted, fontSize = 13.sp)
                }
                if (reviewErr.isNotBlank()) Text(reviewErr, color = Red, fontSize = 13.sp)
                Button(
                    onClick = {
                        reviewBusy = true
                        reviewErr = ""
                        scope.launch {
                            try {
                                Store.saveReview(Ai.weeklyReview(Store.ai, Store.days.toMap(), Store.settings, Store.today()))
                            } catch (e: Exception) {
                                reviewErr = e.message ?: "Błąd"
                            } finally {
                                reviewBusy = false
                            }
                        }
                    },
                    enabled = !reviewBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (reviewBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(if (Store.lastReview.isBlank()) "✨ Oceń tydzień" else "✨ Oceń ponownie")
                    }
                }
            }
        }

        if (weights.size >= 2) {
            SectionCard("Waga") {
                WeightChart(weights.map { it.second })
                val first = weights.first().second
                val last = weights.last().second
                val diff = last - first
                Text(
                    "${fmtKg(first)} → ${fmtKg(last)} kg (${if (diff <= 0) "−" else "+"}${fmtKg(kotlin.math.abs(diff))} kg)",
                    color = if (diff <= 0) Accent else Orange,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (logged.isEmpty()) {
            SectionCard { Text("Brak wpisów. Zacznij od zakładki Dzień.", color = Muted) }
        }
        for (dl in logged) {
            val sc = Rules.score(dl, s)
            val ok = Rules.isGoodDay(dl, s)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBg)
                    .clickable { onOpenDay(dl.epochDay) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$sc/7",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    color = if (ok) Accent else TextMain,
                    modifier = Modifier.width(60.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(dayLabel(dl.epochDay), color = TextMain, fontWeight = FontWeight.Bold)
                    Text(
                        buildString {
                            append("B ${dl.protein} g · ${dl.kcal} kcal · woda ${"%.1f".format(dl.waterMl / 1000.0).replace('.', ',')} l")
                            if (dl.workout) append(" · trening")
                            if (dl.weightKg != null) append(" · ${fmtKg(dl.weightKg)} kg")
                        },
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun WeightChart(values: List<Double>) {
    val min = values.minOrNull() ?: 0.0
    val max = values.maxOrNull() ?: 1.0
    val span = (max - min).coerceAtLeast(0.5)
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val n = values.size
        val stepX = if (n > 1) size.width / (n - 1) else 0f
        fun y(v: Double): Float = (size.height * (1.0 - (v - min) / span)).toFloat() * 0.9f + size.height * 0.05f
        for (i in 1 until n) {
            drawLine(
                color = Accent,
                start = Offset((i - 1) * stepX, y(values[i - 1])),
                end = Offset(i * stepX, y(values[i])),
                strokeWidth = 3.dp.toPx()
            )
        }
        for (i in 0 until n) {
            drawCircle(color = if (i == n - 1) Orange else Accent, radius = 4.dp.toPx(), center = Offset(i * stepX, y(values[i])))
        }
        drawRect(color = CardBg2, style = Stroke(width = 1f))
    }
}
