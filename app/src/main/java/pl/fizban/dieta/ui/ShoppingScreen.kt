package pl.fizban.dieta.ui

import android.content.Intent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import pl.fizban.dieta.data.Ai
import pl.fizban.dieta.data.ShopCat
import pl.fizban.dieta.data.ShopItem
import pl.fizban.dieta.data.Shopping
import pl.fizban.dieta.data.Store

@Composable
fun ShoppingScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var days by remember { mutableIntStateOf(0) } // 0 = not chosen yet (no default on purpose)
    var trainings by remember { mutableIntStateOf(0) }
    var customDays by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    var aiText by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var aiErr by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf("") }
    var clearOpen by remember { mutableStateOf(false) }
    var planOpen by remember { mutableStateOf(Store.shop.isEmpty()) }

    val list = Store.shop.toList()
    val toBuy = list.count { !it.checked }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Zakupy", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextMain)
                Text(
                    if (list.isEmpty()) "Lista jest pusta" else "Do kupienia: $toBuy z ${list.size}",
                    color = Muted,
                    fontSize = 13.sp
                )
            }
            if (list.any { !it.checked }) {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, Shopping.asText(list))
                    }
                    ctx.startActivity(Intent.createChooser(send, "Wyślij listę"))
                }) { Text("Wyślij") }
            }
        }

        // ---- Generator ----
        SectionCard("Lista z planu") {
            Row(
                Modifier.fillMaxWidth().clickable { planOpen = !planOpen },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (days > 0) "Na $days ${dniLabel(days)}, treningi: $trainings" else "Na ile dni robisz zakupy?",
                    Modifier.weight(1f),
                    color = TextMain,
                    fontWeight = FontWeight.Bold
                )
                Text(if (planOpen) "▲" else "▼", color = Muted)
            }
            if (planOpen) {
                Text("Liczba dni", color = Muted, fontSize = 13.sp)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (n in listOf(1, 2, 3, 4, 5, 7)) {
                        Chip("$n", days == n) {
                            days = n
                            customDays = ""
                            if (trainings > n) trainings = n
                        }
                    }
                    OutlinedTextField(
                        value = customDays,
                        onValueChange = { v ->
                            customDays = v.filter { it.isDigit() }.take(2)
                            val n = customDays.toIntOrNull()
                            if (n != null && n in 1..31) {
                                days = n
                                if (trainings > n) trainings = n
                            }
                        },
                        placeholder = { Text("inne") },
                        singleLine = true,
                        modifier = Modifier.width(76.dp)
                    )
                }
                if (days > 0) {
                    Text("Ile z tych dni z treningiem (posiłek z batatem)", color = Muted, fontSize = 13.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (n in 0..minOf(days, 7)) {
                            Chip("$n", trainings == n) { trainings = n }
                        }
                    }
                }
                Text("Talerze dziennie", color = Muted, fontSize = 13.sp)
                for (m in Shopping.meals.filter { !it.workoutOnly }) {
                    val c = Store.planCounts[m.id] ?: 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.name, Modifier.weight(1f), color = TextMain, fontSize = 14.sp)
                        OutlinedButton(onClick = { Store.setPlanCount(m.id, c - 1) }) { Text("−") }
                        Text("$c×", Modifier.width(36.dp), color = TextMain, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { Store.setPlanCount(m.id, c + 1) }) { Text("+") }
                    }
                }
                Button(
                    onClick = {
                        val built = Shopping.build(days, trainings, Store.planCounts.toMap())
                        Store.setShop(Shopping.merge(Store.shop.toList(), built))
                        Toast.makeText(ctx, "Dodano ${built.size} produktów", Toast.LENGTH_SHORT).show()
                        planOpen = false
                    },
                    enabled = days > 0,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) { Text(if (days > 0) "Dodaj do listy" else "Najpierw wybierz liczbę dni", fontWeight = FontWeight.Bold) }
            }
        }

        // ---- AI ----
        if (Store.ai.ready) {
            SectionCard("Plan i lista z AI") {
                OutlinedTextField(
                    value = aiText,
                    onValueChange = { aiText = it },
                    placeholder = { Text("np. 2 dni, 1 trening, chcę coś z rybą") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (aiErr.isNotBlank()) Text(aiErr, color = Red, fontSize = 13.sp)
                Button(
                    onClick = {
                        aiBusy = true
                        aiErr = ""
                        scope.launch {
                            try {
                                val r = Ai.shoppingList(Store.ai, aiText.ifBlank { "Plan na 2 dni, 1 trening." }, Store.settings, Store.shop.toList())
                                Store.setShop(Shopping.merge(Store.shop.toList(), r.items))
                                menu = r.menu
                                Toast.makeText(ctx, "Dodano ${r.items.size} produktów", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                aiErr = e.message ?: "Błąd"
                            } finally {
                                aiBusy = false
                            }
                        }
                    },
                    enabled = !aiBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (aiBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("✨ Ułóż jadłospis i listę")
                }
                if (menu.isNotBlank()) {
                    Text("JADŁOSPIS", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(menu, color = TextMain, fontSize = 14.sp)
                }
            }
        }

        // ---- Manual add ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = manual,
                onValueChange = { manual = it },
                placeholder = { Text("Dopisz ręcznie, np. tran") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                if (manual.isNotBlank()) {
                    Store.setShop(Store.shop.toList() + ShopItem(manual.trim(), 0.0, "", ShopCat.OTHER))
                    manual = ""
                }
            }) { Text("+") }
        }

        // ---- List ----
        if (list.isNotEmpty()) {
            for (c in ShopCat.entries) {
                val idx = list.indices.filter { list[it].cat == c && !list[it].checked }
                if (idx.isEmpty()) continue
                SectionCard(c.label) {
                    for (i in idx) ShopRow(list[i]) { Store.toggleShop(i) }
                }
            }
            val bought = list.indices.filter { list[it].checked }
            if (bought.isNotEmpty()) {
                SectionCard("Kupione (${bought.size})") {
                    for (i in bought) ShopRow(list[i]) { Store.toggleShop(i) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { Store.setShop(Store.shop.filter { !it.checked }) },
                    enabled = bought.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) { Text("Usuń kupione") }
                OutlinedButton(onClick = { clearOpen = true }, modifier = Modifier.weight(1f)) { Text("Wyczyść listę") }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (clearOpen) {
        AlertDialog(
            onDismissRequest = { clearOpen = false },
            title = { Text("Wyczyścić listę?") },
            text = { Text("Usunie wszystkie pozycje, także niekupione.") },
            confirmButton = {
                TextButton(onClick = {
                    Store.setShop(emptyList())
                    clearOpen = false
                    planOpen = true
                }) { Text("Wyczyść") }
            },
            dismissButton = { TextButton(onClick = { clearOpen = false }) { Text("Anuluj") } }
        )
    }
}

private fun dniLabel(n: Int): String = if (n == 1) "dzień" else "dni"

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) Accent else CardBg2)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label, color = if (selected) Bg else TextMain, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ShopRow(item: ShopItem, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onToggle() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = item.checked, onCheckedChange = { onToggle() })
        Text(
            item.name,
            Modifier.weight(1f),
            color = if (item.checked) Muted else TextMain,
            fontSize = 16.sp,
            textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
        )
        Text(Shopping.shopQty(item), color = if (item.checked) Muted else Accent, fontWeight = FontWeight.Bold)
    }
}
