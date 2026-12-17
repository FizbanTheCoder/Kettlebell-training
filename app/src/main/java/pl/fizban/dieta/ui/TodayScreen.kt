package pl.fizban.dieta.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import pl.fizban.dieta.data.Ai
import pl.fizban.dieta.data.AiSettings
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.dieta.data.Action
import pl.fizban.dieta.data.Rules
import pl.fizban.dieta.data.StepState
import pl.fizban.dieta.data.Store
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("pl", "PL"))

fun dayLabel(epochDay: Long): String {
    val today = Store.today()
    return when (epochDay) {
        today -> "Dziś"
        today - 1 -> "Wczoraj"
        else -> LocalDate.ofEpochDay(epochDay).format(dayFmt).replaceFirstChar { it.uppercase() }
    }
}

fun fmtKg(v: Double): String = ("%.1f".format(v)).replace('.', ',')

@Composable
fun TodayScreen(onAdd: () -> Unit) {
    val epochDay = Ui.day
    val d = Store.day(epochDay)
    val s = Store.settings
    val steps = Rules.evaluate(d, s)
    val score = steps.count { it.state == StepState.OK }
    val broken = steps.any { it.state == StepState.BROKEN }
    val streak = Rules.streak(Store.days, s, Store.today())
    val water = Rules.waterTargetMl(s.bodyKg)
    var settingsOpen by remember { mutableStateOf(false) }
    var rulesOpen by remember { mutableStateOf(false) }
    var resetOpen by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Day navigation
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { Ui.day = epochDay - 1 }) { Text("‹", fontSize = 26.sp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(dayLabel(epochDay), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextMain)
            }
            TextButton(
                onClick = { Ui.day = epochDay + 1 },
                enabled = epochDay < Store.today()
            ) { Text("›", fontSize = 26.sp) }
            TextButton(onClick = { settingsOpen = true }) { Text("⚙", fontSize = 22.sp) }
        }
        if (epochDay != Store.today()) {
            OutlinedButton(onClick = { Ui.day = Store.today() }, modifier = Modifier.fillMaxWidth()) { Text("Przejdź do dziś") }
        }

        // Score
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$score/7",
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Black,
                    color = if (broken) Red else if (score >= 6) Accent else TextMain
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            broken -> "Złamana zasada – reszta dnia nadal się liczy"
                            score == 7 -> "Komplet. Czysty dzień."
                            score >= 6 -> "Dzień zaliczony"
                            else -> "Kroki diety na dziś"
                        },
                        color = TextMain,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Seria czystych dni: $streak", color = Muted, fontSize = 13.sp)
                }
                TextButton(onClick = { rulesOpen = true }) { Text("Zasady") }
            }
        }

        // Day plan
        if (d.plan.isNotEmpty()) {
            SectionCard("Plan dnia") {
                for (meal in d.plan.map { it.meal }.distinct()) {
                    Text(meal, color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    for (pl in d.plan.filter { it.meal == meal }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(
                                checked = pl.done,
                                onCheckedChange = { v ->
                                    if (v && !pl.done) Store.applyAssistant(listOf(Action.PlanDone(pl.id, 0.0)), epochDay)
                                }
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${pl.name} · ${if (pl.unit == "szt") "${pl.qty.toInt()} szt." else "${pl.qty.toInt()} g"}",
                                    color = if (pl.done) Muted else TextMain,
                                    fontSize = 14.sp
                                )
                                Text("B ${pl.protein} g · ${pl.kcal} kcal" + (if (pl.starch > 0) " · skrobia ${pl.starch} g" else ""), color = Muted, fontSize = 12.sp)
                            }
                            if (!pl.done) {
                                TextButton(onClick = { Store.applyAssistant(listOf(Action.PlanRemove(pl.id)), epochDay) }) { Text("✕", color = Muted) }
                            }
                        }
                    }
                }
                Text(
                    "Po realizacji planu: białko ${d.protein + d.planProtein}/${s.proteinTarget} g · ${d.kcal + d.planKcal}/${s.kcalTarget} kcal",
                    color = Accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                TextButton(onClick = { Store.applyAssistant(listOf(Action.PlanClear), epochDay) }) { Text("Wyczyść plan", color = Muted) }
            }
        }

        // Workout toggle
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Trening tego dnia", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (d.workout) "Okno po treningu: do ${s.starchLimit} g skrobi (batat, ziemniaki, ryż)"
                        else "Bez treningu = bez skrobi",
                        color = Muted,
                        fontSize = 13.sp
                    )
                }
                Switch(checked = d.workout, onCheckedChange = { v -> Store.edit(epochDay) { it.copy(workout = v) } })
            }
        }

        // Steps
        SectionCard("7 kroków") {
            for (st in steps) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(
                            when (st.state) {
                                StepState.OK -> Accent
                                StepState.BROKEN -> Red
                                StepState.OPEN -> CardBg2
                            }
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            when (st.state) {
                                StepState.OK -> "✓"
                                StepState.BROKEN -> "!"
                                StepState.OPEN -> "${st.number}"
                            },
                            color = if (st.state == StepState.OPEN) TextMain else Bg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(st.title, color = TextMain, fontSize = 15.sp)
                        Text(st.detail, color = if (st.state == StepState.BROKEN) Red else Muted, fontSize = 13.sp)
                    }
                }
            }
        }

        // Progress bars
        SectionCard("Liczniki") {
            Meter("Białko", d.protein, s.proteinTarget, "g", Accent)
            Meter("Kalorie (limit)", d.kcal, s.kcalTarget, "kcal", if (d.kcal > s.kcalTarget) Red else Orange)
            if (d.workout || d.starch > 0) {
                Meter(
                    "Skrobia po treningu (limit)",
                    d.starch,
                    if (d.workout) s.starchLimit else 0,
                    "g",
                    if (!d.workout || d.starch > s.starchLimit) Red else Orange
                )
            }
            Meter("Warzywa", d.veg, s.vegTarget, "porcji", Accent)
            Meter("Woda", d.waterMl, water, "ml", Blue)
        }

        // Water
        SectionCard("Woda") {
            Text(
                "%.2f l z %.2f l".format(d.waterMl / 1000.0, water / 1000.0).replace('.', ','),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Blue
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { Store.edit(epochDay) { it.copy(waterMl = it.waterMl + s.glassMl) } }, modifier = Modifier.weight(1f)) {
                    Text("+${s.glassMl} ml")
                }
                Button(onClick = { Store.edit(epochDay) { it.copy(waterMl = it.waterMl + 500) } }, modifier = Modifier.weight(1f)) {
                    Text("+500 ml")
                }
                OutlinedButton(onClick = {
                    Store.edit(epochDay) { it.copy(waterMl = (it.waterMl - s.glassMl).coerceAtLeast(0)) }
                }) { Text("−") }
            }
        }

        // Veg + omega
        SectionCard("Warzywa i omega-3") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Porcja warzyw (ok. 150 g)", color = TextMain)
                    Text("Brokuł, kalafior, brukselka, szpinak na czele", color = Muted, fontSize = 13.sp)
                }
                OutlinedButton(onClick = {
                    Store.edit(epochDay) { it.copy(extraVeg = (it.extraVeg - 1).coerceAtLeast(0)) }
                }) { Text("−") }
                Spacer(Modifier.width(6.dp))
                Button(onClick = { Store.edit(epochDay) { it.copy(extraVeg = it.extraVeg + 1) } }) { Text("+1") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Omega-3 (tran / kapsułki)", color = TextMain)
                    Text("Zjedzone tłuszcze z posiłków zaznaczają się same", color = Muted, fontSize = 13.sp)
                }
                Switch(checked = d.omega3, onCheckedChange = { v -> Store.edit(epochDay) { it.copy(omega3 = v) } })
            }
        }

        // Entries
        SectionCard("Zjedzone (${d.entries.size})") {
            if (d.entries.isEmpty()) {
                Text("Nic jeszcze nie dodano.", color = Muted)
            }
            for (e in d.entries.reversed()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, color = TextMain)
                        Text(
                            buildString {
                                append("B ${e.protein} g · ${e.kcal} kcal")
                                if (e.starch > 0) append(" · skrobia ${e.starch} g")
                                if (e.veg > 0) append(" · warzywa ${e.veg}")
                            },
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                    TextButton(onClick = { Store.removeEntry(epochDay, e) }) { Text("✕", color = Muted) }
                }
            }
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("＋ Dodaj posiłek lub produkt", fontWeight = FontWeight.Bold)
            }
        }

        // Weight
        WeightCard(epochDay, d.weightKg)
        OutlinedButton(onClick = { resetOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Wyzeruj dzień", color = Red) }
        Spacer(Modifier.height(16.dp))
    }

    if (settingsOpen) SettingsDialog { settingsOpen = false }
    if (rulesOpen) RulesDialog { rulesOpen = false }
    if (resetOpen) {
        AlertDialog(
            onDismissRequest = { resetOpen = false },
            title = { Text("Wyzerować dzień?") },
            text = { Text("Usunie zjedzone pozycje (produkty wrócą do lodówki), wodę, warzywa, omega-3 i trening. Plan dnia zostaje. Można cofnąć w Asystencie.") },
            confirmButton = {
                TextButton(onClick = {
                    Store.applyAssistant(listOf(Action.ResetDay), epochDay)
                    resetOpen = false
                }) { Text("Wyzeruj") }
            },
            dismissButton = { TextButton(onClick = { resetOpen = false }) { Text("Anuluj") } }
        )
    }
}

@Composable
private fun Meter(label: String, value: Int, target: Int, unit: String, color: Color) {
    Column {
        Row {
            Text(label, Modifier.weight(1f), color = TextMain, fontSize = 14.sp)
            Text("$value / $target $unit", color = Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { if (target <= 0) (if (value > 0) 1f else 0f) else (value.toFloat() / target).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = CardBg2
        )
    }
}

@Composable
private fun WeightCard(epochDay: Long, weight: Double?) {
    var text by remember(epochDay, weight) { mutableStateOf(weight?.let { fmtKg(it) } ?: "") }
    SectionCard("Waga") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("kg (rano, na czczo)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                val v = text.replace(',', '.').toDoubleOrNull()
                Store.edit(epochDay) { it.copy(weightKg = v) }
                if (v != null && epochDay == Store.today()) Store.update(Store.settings.copy(bodyKg = v))
            }) { Text("Zapisz") }
        }
        Text(
            "Zapis dzisiejszej wagi przelicza cel wody.",
            color = Muted,
            fontSize = 12.sp
        )
    }
}

@Composable
fun SettingsDialog(onDismiss: () -> Unit) {
    val s = Store.settings
    var kg by remember { mutableStateOf(fmtKg(s.bodyKg)) }
    var protein by remember { mutableStateOf(s.proteinTarget.toString()) }
    var kcal by remember { mutableStateOf(s.kcalTarget.toString()) }
    var veg by remember { mutableStateOf(s.vegTarget.toString()) }
    var starch by remember { mutableStateOf(s.starchLimit.toString()) }
    var glass by remember { mutableStateOf(s.glassMl.toString()) }
    val a = Store.ai
    var aiKey by remember { mutableStateOf(a.key) }
    var aiHost by remember { mutableStateOf(a.host) }
    var aiModel by remember { mutableStateOf(a.model) }
    var aiPrefs by remember { mutableStateOf(a.prefs) }
    var showKey by remember { mutableStateOf(false) }
    var testMsg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val kgVal = kg.replace(',', '.').toDoubleOrNull() ?: s.bodyKg

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cele") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Masa ciała (kg)", kg, decimal = true) { kg = it }
                NumField("Białko na dzień (g)", protein) { protein = it }
                Text(
                    "Książka: ok. 1 g na funt masy ciała = ${Rules.bookProtein(kgVal)} g. Przy dużej masie ciała rozsądniej liczyć od masy docelowej.",
                    color = Muted,
                    fontSize = 12.sp
                )
                NumField("Limit kalorii (kcal)", kcal) { kcal = it }
                NumField("Warzywa (porcji dziennie)", veg) { veg = it }
                NumField("Skrobia po treningu – limit (g)", starch) { starch = it }
                NumField("Szklanka wody (ml)", glass) { glass = it }
                Text(
                    "Woda wg książki: ok. 0,5 uncji na funt = ${Rules.waterTargetMl(kgVal)} ml.",
                    color = Muted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Text("ASYSTENT AI (MiniMax)", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = aiKey,
                    onValueChange = { aiKey = it },
                    label = { Text("Klucz API") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "ukryj" else "pokaż", fontSize = 12.sp) }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = aiHost,
                    onValueChange = { aiHost = it },
                    label = { Text("Adres API") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = aiModel,
                    onValueChange = { aiModel = it },
                    label = { Text("Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Domyślnie MiniMax-M3 na api.minimax.io. Klucz jest szyfrowany na telefonie i nie trafia do kodu ani repo.",
                    color = Muted,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = aiPrefs,
                    onValueChange = { aiPrefs = it },
                    label = { Text("Preferencje do propozycji posiłków") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = {
                    testMsg = "Sprawdzam…"
                    val cfg = AiSettings(aiKey.trim(), aiHost.trim(), aiModel.trim(), aiPrefs)
                    scope.launch {
                        testMsg = try {
                            val r = Ai.chat(cfg, "Odpowiadaj jednym słowem.", "Napisz: działa", maxTokens = 500, purpose = "connection_test")
                            "Połączenie OK: ${r.take(40)}"
                        } catch (e: Exception) {
                            e.message ?: "Błąd"
                        }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Test połączenia") }
                if (testMsg.isNotBlank()) Text(testMsg, fontSize = 12.sp, color = if (testMsg.startsWith("Połączenie OK")) Accent else Muted)
                Spacer(Modifier.height(8.dp))
                Text("LOG DLA ROZWOJU APLIKACJI", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Zdarzeń w logu: ${Store.logCount} (ostatnie 2000, kilka dni używania). Log zawiera każde zapytanie do AI z pełną treścią i odpowiedzią, czas i błędy, oraz każdą zmianę danych (dzień, plan, lodówka, zakupy, ustawienia) – także ręczną. Eksport dodaje stan lodówki, katalogu i zakupów. Bez klucza API i bez samych zdjęć.",
                    color = Muted,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        try {
                            val f = Store.exportLogFile(ctx)
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                putExtra(Intent.EXTRA_SUBJECT, f.name)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(send, "Eksport logu"))
                        } catch (e: Exception) {
                            testMsg = "Eksport nieudany: ${e.message}"
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Eksportuj log") }
                    OutlinedButton(onClick = { Store.clearLog() }, modifier = Modifier.weight(1f)) { Text("Wyczyść log") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Store.update(
                    s.copy(
                        bodyKg = kgVal,
                        proteinTarget = protein.toIntOrNull() ?: s.proteinTarget,
                        kcalTarget = kcal.toIntOrNull() ?: s.kcalTarget,
                        vegTarget = veg.toIntOrNull() ?: s.vegTarget,
                        starchLimit = starch.toIntOrNull() ?: s.starchLimit,
                        glassMl = glass.toIntOrNull()?.coerceIn(50, 1500) ?: s.glassMl,
                    )
                )
                Store.updateAi(
                    AiSettings(
                        key = aiKey.trim(),
                        host = aiHost.trim().ifBlank { AiSettings().host },
                        model = aiModel.trim().ifBlank { AiSettings().model },
                        prefs = aiPrefs,
                    )
                )
                onDismiss()
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}

@Composable
fun NumField(label: String, value: String, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun RulesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        title = { Text("7 kroków (More Kettlebell Muscle)") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rules = listOf(
                    "Jedz mniej niż zwykle – tu pilnuje tego dzienny limit kalorii.",
                    "Wyrzuć skrobię z diety (pieczywo, ziemniaki, ryż, makaron, kasze).",
                    "Więcej tłuszczu i suplement omega-3, np. tran.",
                    "Skrobia tylko po treningu i w małej ilości – ok. 50 g węglowodanów, czyli mniej więcej jeden średni batat. Poza tym bez węglowodanów skrobiowych.",
                    "Odpowiednio dużo białka – książka podaje ok. 1 g na funt masy ciała.",
                    "Bardzo dużo warzyw, zwłaszcza krzyżowych (brokuł, kalafior, brukselka) i szpinaku.",
                    "Dużo wody – ok. 0,5 uncji na funt masy ciała.",
                )
                rules.forEachIndexed { i, r ->
                    Row {
                        Text("${i + 1}.", color = Accent, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                        Text(r, fontSize = 14.sp)
                    }
                }
                Text(
                    "Dzień jest „czysty”, gdy żadna zasada nie jest złamana i spełniasz co najmniej 6 z 7 kroków. Wartości produktów są przybliżone.",
                    color = Muted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Start
                )
            }
        }
    )
}
