package pl.fizban.dieta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.dieta.data.Assistant
import pl.fizban.dieta.data.CatalogItem
import pl.fizban.dieta.data.PantryItem
import pl.fizban.dieta.data.Store

@Composable
fun PantryScreen() {
    var editing by remember { mutableStateOf<PantryItem?>(null) }
    var showCatalog by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf<CatalogItem?>(null) }
    val items = Store.pantry.toList()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Lodówka", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextMain)
                Text("Uzupełnia się sama z asystenta. Tu możesz poprawić ręcznie.", color = Muted, fontSize = 13.sp)
            }
            TextButton(onClick = {
                editing = PantryItem("", "", 0.0, "g", 0.0, 0.0, 0.0, 0.0, false, false, "ręcznie")
            }) { Text("+ Dodaj") }
        }
        if (items.isEmpty()) {
            SectionCard {
                Text(
                    "Pusto. W zakładce Asystent napisz „kupiłem…” albo zrób zdjęcie etykiety produktu.",
                    color = Muted
                )
            }
        }
        val totalProtein = items.sumOf { it.protein * it.factor(it.qty) }
        if (items.isNotEmpty()) {
            Text("Białka w lodówce łącznie: ok. ${totalProtein.toInt()} g", color = Accent, fontWeight = FontWeight.Bold)
        }
        for (it in items.sortedBy { p -> p.name.lowercase() }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBg)
                    .clickable { editing = it }.padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it.name, Modifier.weight(1f), color = TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        if (it.unit == "szt") "${it.qty.toInt()} szt." else "${it.qty.toInt()} g",
                        color = if (it.qty <= 0.0) Red else Accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    "na ${it.perLabel}: B ${Assistant.fmt1(it.protein)} g · ${Assistant.fmt1(it.kcal)} kcal · W ${Assistant.fmt1(it.carbs)} g · T ${Assistant.fmt1(it.fat)} g",
                    color = Muted,
                    fontSize = 12.sp
                )
                Text(
                    listOfNotNull(
                        it.source,
                        if (it.starchy) "skrobia – po treningu" else null,
                        if (it.veg) "warzywo" else null
                    ).joinToString(" · "),
                    color = if (it.starchy) Orange else Muted,
                    fontSize = 11.sp
                )
            }
        }
        SectionCard("Znane produkty (${Store.catalog.size})") {
            Row(Modifier.fillMaxWidth().clickable { showCatalog = !showCatalog }, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Zapamiętane wartości – przy kolejnym zakupie nie są szacowane od nowa. Nadpisuje je tylko nowe zdjęcie etykiety.",
                    Modifier.weight(1f),
                    color = Muted,
                    fontSize = 12.sp
                )
                Text(if (showCatalog) "▲" else "▼", color = Muted)
            }
            if (showCatalog) {
                for (c in Store.catalog.sortedBy { it.name.lowercase() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable {
                            editing = PantryItem("", c.name, 0.0, c.unit, c.protein, c.kcal, c.carbs, c.fat, c.starchy, c.veg, c.source)
                        }) {
                            Text(c.name, color = TextMain, fontSize = 14.sp)
                            Text(
                                "na ${if (c.unit == "szt") "1 szt." else "100 g"}: B ${Assistant.fmt1(c.protein)} · ${Assistant.fmt1(c.kcal)} kcal · ${c.source}",
                                color = if (c.source == "etykieta") Accent else Muted,
                                fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = { forget = c }) { Text("✕", color = Muted) }
                    }
                }
                Text("Stuknij produkt, żeby dodać go do lodówki ręcznie.", color = Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    val f = forget
    if (f != null) {
        AlertDialog(
            onDismissRequest = { forget = null },
            title = { Text("Zapomnieć produkt?") },
            text = { Text("${f.name} zniknie z katalogu. Przy następnym zakupie wartości trzeba będzie odczytać lub oszacować od nowa.") },
            confirmButton = {
                TextButton(onClick = {
                    Store.removeCatalog(f)
                    forget = null
                }) { Text("Zapomnij") }
            },
            dismissButton = { TextButton(onClick = { forget = null }) { Text("Anuluj") } }
        )
    }

    val e = editing
    if (e != null) PantryDialog(e) { editing = null }
}

@Composable
private fun PantryDialog(item: PantryItem, onDismiss: () -> Unit) {
    val isNew = item.id.isBlank()
    var name by remember { mutableStateOf(item.name) }
    var qty by remember { mutableStateOf(if (isNew) "" else Assistant.fmt1(item.qty)) }
    var pcs by remember { mutableStateOf(item.unit == "szt") }
    var protein by remember { mutableStateOf(Assistant.fmt1(item.protein)) }
    var kcal by remember { mutableStateOf(Assistant.fmt1(item.kcal)) }
    var carbs by remember { mutableStateOf(Assistant.fmt1(item.carbs)) }
    var fat by remember { mutableStateOf(Assistant.fmt1(item.fat)) }
    var starchy by remember { mutableStateOf(item.starchy) }
    var veg by remember { mutableStateOf(item.veg) }
    fun num(s: String) = s.replace(',', '.').toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Nowy produkt" else "Edytuj produkt") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nazwa") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Liczone w sztukach", Modifier.weight(1f))
                    Switch(checked = pcs, onCheckedChange = { pcs = it })
                }
                NumField(if (pcs) "Ilość (szt.)" else "Ilość (g)", qty, decimal = true) { qty = it }
                Text("Wartości na ${if (pcs) "1 szt." else "100 g"}", color = Muted, fontSize = 12.sp)
                NumField("Białko (g)", protein, decimal = true) { protein = it }
                NumField("Kalorie (kcal)", kcal, decimal = true) { kcal = it }
                NumField("Węglowodany (g)", carbs, decimal = true) { carbs = it }
                NumField("Tłuszcz (g)", fat, decimal = true) { fat = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Skrobia (tylko po treningu)", Modifier.weight(1f))
                    Switch(checked = starchy, onCheckedChange = { starchy = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Warzywo", Modifier.weight(1f))
                    Switch(checked = veg, onCheckedChange = { veg = it })
                }
                if (!isNew) {
                    OutlinedButton(onClick = {
                        Store.removePantry(item.id)
                        onDismiss()
                    }, modifier = Modifier.fillMaxWidth()) { Text("Usuń z lodówki", color = Red) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isNotBlank()) {
                    Store.upsertPantry(
                        item.copy(
                            name = name.trim(),
                            qty = num(qty),
                            unit = if (pcs) "szt" else "g",
                            protein = num(protein),
                            kcal = num(kcal),
                            carbs = num(carbs),
                            fat = num(fat),
                            starchy = starchy,
                            veg = veg,
                            source = if (isNew) "ręcznie" else item.source,
                        )
                    )
                }
                onDismiss()
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}
