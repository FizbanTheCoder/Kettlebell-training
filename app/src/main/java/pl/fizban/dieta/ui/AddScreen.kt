package pl.fizban.dieta.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.dieta.data.Entry
import pl.fizban.dieta.data.Food
import pl.fizban.dieta.data.FoodGroup
import pl.fizban.dieta.data.Foods
import pl.fizban.dieta.data.Store

@Composable
fun AddScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val epochDay = Ui.day
    val d = Store.day(epochDay)
    val s = Store.settings
    // null = AI assistant tab
    var group by remember { mutableStateOf<FoodGroup?>(if (Store.ai.ready) null else FoodGroup.MEAL) }
    var settingsOpen by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Food?>(null) }
    var customOpen by remember { mutableStateOf(false) }

    fun add(f: Food) {
        Store.addFood(epochDay, f)
        Toast.makeText(ctx, "Dodano: ${f.name}", Toast.LENGTH_SHORT).show()
    }

    fun tryAdd(f: Food) {
        val day = Store.day(epochDay)
        if (f.starch > 0 && (!day.workout || day.starch + f.starch > s.starchLimit)) pending = f else add(f)
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Dodaj", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextMain)
                Text(
                    "${dayLabel(epochDay)} · B ${d.protein}/${s.proteinTarget} g · ${d.kcal}/${s.kcalTarget} kcal",
                    color = Muted,
                    fontSize = 13.sp
                )
            }
            TextButton(onClick = onDone) { Text("Gotowe") }
        }

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.clip(RoundedCornerShape(20.dp))
                    .background(if (group == null) Accent else CardBg2)
                    .clickable { group = null }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("✨ AI", color = if (group == null) Bg else TextMain, fontWeight = FontWeight.Bold)
            }
            for (g in FoodGroup.entries) {
                val sel = g == group
                Box(
                    Modifier.clip(RoundedCornerShape(20.dp))
                        .background(if (sel) Accent else CardBg2)
                        .clickable { group = g }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        if (g == FoodGroup.STARCH) "Skrobia" else g.label,
                        color = if (sel) Bg else TextMain,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (group == FoodGroup.STARCH) {
                Text(
                    if (d.workout) "Okno po treningu: ${d.starch} / ${s.starchLimit} g skrobi."
                    else "Tego dnia nie ma treningu – zgodnie z zasadą skrobia odpada.",
                    color = if (d.workout) Orange else Red,
                    fontSize = 14.sp
                )
            }
            if (group == FoodGroup.MEAL) {
                Text("Gotowe posiłki pod zasady – jedno stuknięcie dodaje cały talerz.", color = Muted, fontSize = 13.sp)
            }
            val g = group
            if (g == null) {
                AiPanel(onOpenSettings = { settingsOpen = true })
            } else {
                for (f in Foods.group(g)) {
                    FoodRow(f) { tryAdd(f) }
                }
                OutlinedButton(onClick = { customOpen = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Własny wpis…")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    val p = pending
    if (p != null) {
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Skrobia poza zasadą") },
            text = {
                Text(
                    if (!d.workout) "Tego dnia nie zaznaczono treningu. Zasada: skrobia tylko po treningu. Dodać mimo to?"
                    else "To przekroczy limit ${s.starchLimit} g skrobi po treningu (będzie ${d.starch + p.starch} g). Dodać mimo to?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    add(p)
                    pending = null
                }) { Text("Dodaj") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Rezygnuję") } }
        )
    }
    if (settingsOpen) SettingsDialog { settingsOpen = false }
    if (customOpen) {
        CustomDialog(onDismiss = { customOpen = false }) { e ->
            Store.addEntry(epochDay, e)
            Toast.makeText(ctx, "Dodano: ${e.name}", Toast.LENGTH_SHORT).show()
            customOpen = false
        }
    }
}

@Composable
private fun FoodRow(f: Food, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBg).clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(f.name, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(f.portion, color = Muted, fontSize = 12.sp)
            Text(
                buildString {
                    append("B ≈${f.protein} g · ≈${f.kcal} kcal")
                    if (f.starch > 0) append(" · skrobia ${f.starch} g")
                    if (f.veg > 0) append(" · warzywa ${f.veg}")
                    if (f.fat) append(" · tłuszcz")
                },
                color = if (f.starch > 0) Orange else Accent,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("＋", fontSize = 26.sp, color = Accent, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CustomDialog(onDismiss: () -> Unit, onAdd: (Entry) -> Unit) {
    var name by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var starch by remember { mutableStateOf("") }
    var veg by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Własny wpis") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nazwa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                NumField("Białko (g)", protein) { protein = it }
                NumField("Kalorie (kcal)", kcal) { kcal = it }
                NumField("Skrobia / węglowodany (g)", starch) { starch = it }
                NumField("Porcje warzyw", veg) { veg = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Zawiera zdrowe tłuszcze", Modifier.weight(1f))
                    Switch(checked = fat, onCheckedChange = { fat = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onAdd(
                    Entry(
                        name = name.ifBlank { "Własny wpis" },
                        protein = protein.toIntOrNull() ?: 0,
                        kcal = kcal.toIntOrNull() ?: 0,
                        starch = starch.toIntOrNull() ?: 0,
                        veg = veg.toIntOrNull() ?: 0,
                        fat = fat,
                        atMs = System.currentTimeMillis(),
                    )
                )
            }) { Text("Dodaj") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}
