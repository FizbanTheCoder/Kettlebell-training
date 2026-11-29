@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package pl.fizban.kettlebell.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fizban.kettlebell.data.Diet
import pl.fizban.kettlebell.data.Plan
import pl.fizban.kettlebell.data.Store
import java.time.LocalDate

@Composable
fun DietScreen() {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val sections = listOf("Dziś", "Przepisy", "Produkty", "Zakupy", "Zasady")
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sections.forEachIndexed { i, name ->
                FilterChip(
                    selected = section == i,
                    onClick = { section = i },
                    label = { Text(name) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Green, selectedLabelColor = Color.Black)
                )
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (section) {
                0 -> DietToday()
                1 -> Recipes()
                2 -> Products()
                3 -> Shopping()
                else -> Rules()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DietToday() {
    val s = Store.settings
    val today = LocalDate.now()
    val plan = Plan.dayPlan(s, today)
    if (plan == null) {
        SectionCard("Dieta") { Text("Ustaw datę startu planu, aby zobaczyć dietę na dziś.", color = Muted) }
        return
    }
    SectionCard(plan.diet.title, accent = Green) {
        Text(plan.diet.summary, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        plan.diet.info.forEach { Bullet(it) }
        Spacer(Modifier.height(10.dp))
        MealChecklist(today.toEpochDay(), plan)
    }
    SectionCard("Miarka: metoda pięści", accent = Orange) {
        Text(Diet.FIST_INFO)
    }
    SectionCard("Najbliższe 7 dni", accent = Blue) {
        for (i in 0 until 7) {
            val d = today.plusDays(i.toLong())
            val p = Plan.dayPlan(s, d) ?: continue
            val (done, total) = mealProgress(d.toEpochDay(), p)
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(fmtDate(d), modifier = Modifier.width(92.dp), color = if (i == 0) Orange else Color.White, fontSize = 13.sp)
                Text(p.diet.title, modifier = Modifier.weight(1f), fontSize = 13.sp)
                if (total > 0 && i == 0) Text("$done/$total", color = Green, fontSize = 12.sp)
            }
        }
    }
    SectionCard("Historia diety (ostatnie 14 dni)", accent = Muted) {
        for (i in 1..14) {
            val d = today.minusDays(i.toLong())
            val p = Plan.dayPlan(s, d) ?: continue
            val (done, total) = mealProgress(d.toEpochDay(), p)
            val md = Store.meal(d.toEpochDay())
            val status = when {
                total == 0 && p.diet.meals == 0 && md.fastOk -> "post ✓"
                total == 0 -> "–"
                else -> "$done/$total porcji"
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(fmtDate(d), modifier = Modifier.width(92.dp), fontSize = 13.sp, color = Muted)
                Text(p.diet.title, modifier = Modifier.weight(1f), fontSize = 12.sp, color = Muted)
                Text(status, fontSize = 12.sp, color = if (total > 0 && done == total) Green else Muted)
            }
        }
    }
}

@Composable
private fun Recipes() {
    Text("Wszystko na bazie mielonego indyka – tanio, dostępnie, dużo białka. B = białko, S = skrobia, W = warzywa.", color = Muted, fontSize = 13.sp)
    Diet.recipes.forEach { r ->
        var open by remember { mutableStateOf(false) }
        SectionCard(r.name, accent = Green, modifier = Modifier.clickable { open = !open }) {
            Row {
                Pill(r.tags, Orange)
                Spacer(Modifier.width(6.dp))
                Pill(r.portions, Blue)
            }
            if (open) {
                Spacer(Modifier.height(8.dp))
                Text("Składniki", fontWeight = FontWeight.Bold)
                r.ingredients.forEach { Bullet(it) }
                Spacer(Modifier.height(6.dp))
                Text("Przygotowanie", fontWeight = FontWeight.Bold)
                r.steps.forEachIndexed { i, st -> Text("${i + 1}. $st", modifier = Modifier.padding(vertical = 2.dp)) }
            } else {
                Text("Dotknij, aby rozwinąć", color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun Products() {
    SectionCard("Białko (1 pięść na posiłek)", accent = Red) { Diet.protein.forEach { Bullet(it) } }
    SectionCard("Skrobia (tylko gdy plan dnia ją przewiduje)", accent = Orange) { Diet.starch.forEach { Bullet(it) } }
    SectionCard("Zielone warzywa (bez limitu w rozsądku)", accent = Green) { Diet.veg.forEach { Bullet(it) } }
    SectionCard("Unikaj (poza dniem refeed)", accent = Muted) { Diet.avoid.forEach { Bullet(it) } }
}

@Composable
private fun Shopping() {
    Text("Lista na tydzień (ok. 4 posiłki dziennie). Zaznaczaj, co już masz.", color = Muted, fontSize = 13.sp)
    Diet.shoppingList.forEach { (group, items) ->
        SectionCard(group, accent = Green) {
            items.forEach { item ->
                val checked = Store.shopping[item] == true
                Row(
                    Modifier.fillMaxWidth().clickable { Store.setShopping(item, !checked) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CheckBox(checked, Green)
                    Spacer(Modifier.width(10.dp))
                    Text(item, color = if (checked) Muted else Color.White)
                }
            }
        }
    }
    OutlinedButton(onClick = { Store.clearShopping() }, modifier = Modifier.fillMaxWidth()) { Text("Wyczyść zaznaczenia (nowy tydzień)") }
}

@Composable
private fun Rules() {
    Diet.programRules.forEach { (title, rules) ->
        SectionCard(title, accent = Orange) { rules.forEach { Bullet(it) } }
    }
    SectionCard("Pory posiłków wokół treningu (KBE)", accent = Blue) { Diet.mealTiming.forEach { Bullet(it) } }
    SectionCard("Bezpieczeństwo", accent = Red) {
        Bullet("Programy zalecają konsultację z lekarzem przed startem, szczególnie przy nadwadze, nadciśnieniu, cukrzycy lub po 30 r.ż.")
        Bullet("Jeśli bierzesz leki (np. na ciśnienie czy cukrzycę), posty i dni bez węglowodanów omów z lekarzem.")
        Bullet("Zawroty głowy, duszność, ból w klatce – przerwij trening i skonsultuj się z lekarzem.")
        Bullet("Post jest opcjonalny – wyłączysz go w Ustawieniach.")
    }
}
