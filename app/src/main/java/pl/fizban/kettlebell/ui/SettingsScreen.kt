@file:OptIn(ExperimentalMaterial3Api::class)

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import pl.fizban.kettlebell.data.LoadKey
import pl.fizban.kettlebell.data.Plan
import pl.fizban.kettlebell.data.Store
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val s = Store.settings
    var pickDate by remember { mutableStateOf(false) }
    var resetOpen by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Wróć", color = Orange) }
            Text("Ustawienia", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        SectionCard("Start planu") {
            val start = s.startEpochDay
            Text(
                if (start == null) "Nie ustawiono" else fmtDateFull(LocalDate.ofEpochDay(start)),
                fontWeight = FontWeight.Bold
            )
            if (start != null) {
                val end = LocalDate.ofEpochDay(start + Plan.totalDays - 1)
                Text("Koniec planu: ${fmtDateFull(end)} (${Plan.totalDays / 7} tygodni)", color = Muted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { pickDate = true }) { Text("Wybierz datę") }
                OutlinedButton(onClick = { Store.updateSettings(s.copy(startEpochDay = nextMonday(LocalDate.now()).toEpochDay())) }) {
                    Text("Najbliższy pon.")
                }
            }
            if (start != null) {
                Spacer(Modifier.height(8.dp))
                Text("Opuściłeś dzień? Przesuń cały plan:", color = Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { Store.updateSettings(s.copy(startEpochDay = start + 1)) }) { Text("+1 dzień") }
                    OutlinedButton(onClick = { Store.updateSettings(s.copy(startEpochDay = start + 7)) }) { Text("+1 tydzień") }
                    OutlinedButton(onClick = { Store.updateSettings(s.copy(startEpochDay = start - 1)) }) { Text("−1 dzień") }
                }
            }
        }

        SectionCard("Obciążenia (kg na 1 kettlebell)") {
            Text("Wpisz wyniki z tygodnia testowego. Przy kettlach regulowanych ustaw najbliższą możliwą wagę.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            LoadKey.entries.filter { it != LoadKey.NONE }.forEach { key ->
                Text(key.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                    SmallBtn("−") { Store.updateSettings(s.withLoad(key, (s.load(key) - 2).coerceAtLeast(0.0))) }
                    Spacer(Modifier.width(8.dp))
                    NumberField("kg", s.load(key), Modifier.weight(1f)) { Store.updateSettings(Store.settings.withLoad(key, it)) }
                    Spacer(Modifier.width(8.dp))
                    SmallBtn("+") { Store.updateSettings(s.withLoad(key, s.load(key) + 2)) }
                }
            }
        }

        SectionCard("Przysiad przedni (Maximorum)") {
            listOf(
                "A – przeciętne nogi: tyle samo powtórzeń co C+P",
                "B – mocniejsze nogi: +1 powtórzenie",
                "C – mocne nogi: podwójna liczba powtórzeń"
            ).forEachIndexed { i, label ->
                Row(
                    Modifier.fillMaxWidth().clickable { Store.updateSettings(s.copy(fsOption = i)) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = s.fsOption == i, onClick = { Store.updateSettings(s.copy(fsOption = i)) })
                    Text(label, fontSize = 14.sp)
                }
            }
        }

        SectionCard("Dieta i ciało") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Post w planie", fontWeight = FontWeight.SemiBold)
                    Text("KBE: niedziela, Giant/Maximorum: sobota. Wyłączony = dzień białko + warzywa.", color = Muted, fontSize = 12.sp)
                }
                Switch(checked = s.fasting, onCheckedChange = { Store.updateSettings(s.copy(fasting = it)) })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Wzrost (cm)", s.heightCm.toDouble(), Modifier.weight(1f)) {
                    Store.updateSettings(Store.settings.copy(heightCm = it.toInt()))
                }
                NumberField("Waga docelowa (kg)", s.goalKg, Modifier.weight(1f)) {
                    Store.updateSettings(Store.settings.copy(goalKg = it))
                }
            }
        }

        SectionCard("Timer") {
            Text("Sygnał przypominający o końcu przerwy między seriami:", fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 45, 60, 90, 120).forEach { sec ->
                    val sel = s.restBeepSec == sec
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp))
                            .background(if (sel) Orange else Color(0xFF3A3A3A))
                            .clickable { Store.updateSettings(s.copy(restBeepSec = sec)) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(if (sec == 0) "wył." else "${sec}s", color = if (sel) Color.Black else Color.White)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Programy zalecają przerwy „na czucie” – sygnał to tylko przypomnienie. Ekran nie gaśnie podczas treningu.", color = Muted, fontSize = 12.sp)
        }

        SectionCard("O planie", accent = Muted) {
            Bullet("Struktura: 3 cykle. Każdy: tydzień testowy → Kettlebell Burn EXTREME (4 tyg.) → tydzień testowy → The Giant X1/X2/X3 (8 tyg.) → tydzień testowy → Kettlebell MAXIMORUM (12 tyg.).")
            Bullet("Programy: Geoff Neupert. Aplikacja tylko porządkuje plan i dziennik – szczegóły techniki w oryginalnych PDF-ach.")
            Bullet("Przed startem skonsultuj się z lekarzem – szczególnie przy nadwadze i po 30 r.ż.")
        }

        OutlinedButton(onClick = { resetOpen = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Wyczyść wszystkie dane", color = Red)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (s.startEpochDay ?: LocalDate.now().toEpochDay()) * 86_400_000L
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        Store.updateSettings(Store.settings.copy(startEpochDay = d.toEpochDay()))
                    }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Anuluj") } }
        ) {
            DatePicker(state = state)
        }
    }

    if (resetOpen) {
        AlertDialog(
            onDismissRequest = { resetOpen = false },
            title = { Text("Wyczyścić wszystko?") },
            text = { Text("Usunie datę startu, obciążenia, dziennik treningów, wagę i dietę. Tego nie da się cofnąć.") },
            confirmButton = { TextButton(onClick = { Store.resetAll(); resetOpen = false }) { Text("Usuń", color = Red) } },
            dismissButton = { TextButton(onClick = { resetOpen = false }) { Text("Anuluj") } }
        )
    }
}
