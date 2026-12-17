package pl.fizban.dieta.ui

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.fizban.dieta.data.Ai
import pl.fizban.dieta.data.AiException
import pl.fizban.dieta.data.AiItem
import pl.fizban.dieta.data.Entry
import pl.fizban.dieta.data.Store
import java.io.File

@Composable
fun AiPanel(onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val epochDay = Ui.day
    val cfg = Store.ai

    var text by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var photoB64 by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var suggestion by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf<AiItem>() }
    val picked = remember { mutableStateListOf<Boolean>() }
    var confirmStarch by remember { mutableStateOf(false) }

    val photoFile = remember { File(ctx.cacheDir, "photos/meal.jpg").also { it.parentFile?.mkdirs() } }
    val photoUri: Uri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", photoFile) }

    fun loadPhoto(uri: Uri) {
        scope.launch {
            val res = withContext(Dispatchers.IO) { Ai.loadPhoto(ctx, uri) }
            if (res == null) {
                error = "Nie udało się wczytać zdjęcia."
            } else {
                photo = res.first
                photoB64 = res.second
                error = null
            }
        }
    }

    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) loadPhoto(photoUri)
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) loadPhoto(uri)
    }

    fun analyze() {
        if (text.isBlank() && photoB64 == null) {
            error = "Opisz posiłek albo dodaj zdjęcie."
            return
        }
        busy = true
        error = null
        suggestion = ""
        scope.launch {
            try {
                val meal = Ai.analyzeMeal(cfg, text, photoB64, Store.day(epochDay), Store.settings)
                items.clear()
                items.addAll(meal.items)
                picked.clear()
                meal.items.forEach { _ -> picked.add(true) }
                note = meal.note
            } catch (e: AiException) {
                error = e.message
            } catch (e: Exception) {
                error = "Błąd: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun suggest() {
        busy = true
        error = null
        scope.launch {
            try {
                suggestion = Ai.suggestMeal(cfg, text, Store.day(epochDay), Store.settings)
            } catch (e: AiException) {
                error = e.message
            } catch (e: Exception) {
                error = "Błąd: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun commit() {
        val now = System.currentTimeMillis()
        var n = 0
        items.forEachIndexed { i, it ->
            if (picked.getOrElse(i) { false }) {
                Store.addEntry(
                    epochDay,
                    Entry(
                        name = if (it.grams > 0) "${it.name} (${it.grams} g)" else it.name,
                        protein = it.protein,
                        kcal = it.kcal,
                        starch = it.starch,
                        veg = it.veg,
                        fat = it.fat,
                        atMs = now + i,
                    )
                )
                n++
            }
        }
        Toast.makeText(ctx, "Dodano pozycji: $n", Toast.LENGTH_SHORT).show()
        items.clear()
        picked.clear()
        note = ""
        text = ""
        photo = null
        photoB64 = null
    }

    if (!cfg.ready) {
        SectionCard("Asystent AI") {
            Text(
                "Wpisz klucz API MiniMax w ustawieniach, a AI policzy posiłek z opisu lub zdjęcia, zaproponuje, co zjeść, i oceni tydzień.",
                color = TextMain
            )
            Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("Ustawienia AI") }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Co zjadłeś? (albo co masz w lodówce)") },
            placeholder = { Text("np. 3 jajka na maśle, 200 g indyka z brokułem, pół batata") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Możesz dyktować – mikrofon na klawiaturze.", color = Muted, fontSize = 12.sp)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    try {
                        takePhoto.launch(photoUri)
                    } catch (e: ActivityNotFoundException) {
                        error = "Brak aplikacji aparatu."
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !busy
            ) { Text("📷 Zdjęcie") }
            OutlinedButton(
                onClick = { pickPhoto.launch("image/*") },
                modifier = Modifier.weight(1f),
                enabled = !busy
            ) { Text("🖼 Galeria") }
        }

        val bmp = photo
        if (bmp != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Zdjęcie posiłku",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(84.dp).clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Zdjęcie dołączone", color = TextMain)
                    Text("Ze zdjęcia gramatura jest zgrubna – dopisz ją w opisie, jeśli znasz.", color = Muted, fontSize = 12.sp)
                }
                TextButton(onClick = {
                    photo = null
                    photoB64 = null
                }) { Text("✕") }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { analyze() }, enabled = !busy, modifier = Modifier.weight(1f).height(50.dp)) {
                Text("✨ Policz posiłek", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = { suggest() }, enabled = !busy, modifier = Modifier.weight(1f).height(50.dp)) {
                Text("Co zjeść?")
            }
        }

        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("AI liczy…", color = Muted)
            }
        }
        val err = error
        if (err != null) Text(err, color = Red, fontSize = 13.sp)

        if (items.isNotEmpty()) {
            SectionCard("Wynik – sprawdź i zatwierdź") {
                items.forEachIndexed { i, it ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = picked.getOrElse(i) { false },
                            onCheckedChange = { v -> if (i < picked.size) picked[i] = v }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (it.grams > 0) "${it.name} · ${it.grams} g" else it.name,
                                color = TextMain,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                buildString {
                                    append("B ${it.protein} g · ${it.kcal} kcal")
                                    if (it.starch > 0) append(" · skrobia ${it.starch} g")
                                    if (it.veg > 0) append(" · warzywa ${it.veg}")
                                    if (it.fat) append(" · tłuszcz")
                                },
                                color = if (it.starch > 0) Orange else Muted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                val sel = items.filterIndexed { i, _ -> picked.getOrElse(i) { false } }
                Text(
                    "Razem: B ${sel.sumOf { it.protein }} g · ${sel.sumOf { it.kcal }} kcal · skrobia ${sel.sumOf { it.starch }} g",
                    color = Accent,
                    fontWeight = FontWeight.Bold
                )
                if (note.isNotBlank()) Text(note, color = Orange, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        items.clear()
                        picked.clear()
                        note = ""
                    }) { Text("Odrzuć") }
                    Button(
                        onClick = {
                            val day = Store.day(epochDay)
                            val starch = sel.sumOf { it.starch }
                            if (starch > 0 && (!day.workout || day.starch + starch > Store.settings.starchLimit)) {
                                confirmStarch = true
                            } else {
                                commit()
                            }
                        },
                        enabled = sel.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Dodaj zaznaczone (${sel.size})") }
                }
            }
        }

        if (suggestion.isNotBlank()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("PROPOZYCJA", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(suggestion, color = TextMain, fontSize = 14.sp)
            }
        }
        Text(
            "Wartości z AI są szacunkowe. Opis i zdjęcie trafiają do MiniMax.",
            color = Muted,
            fontSize = 11.sp
        )
    }

    if (confirmStarch) {
        val day = Store.day(epochDay)
        AlertDialog(
            onDismissRequest = { confirmStarch = false },
            title = { Text("Skrobia poza zasadą") },
            text = {
                Text(
                    if (!day.workout) "Tego dnia nie zaznaczono treningu, a posiłek zawiera skrobię. Dodać mimo to?"
                    else "Posiłek przekroczy limit ${Store.settings.starchLimit} g skrobi po treningu. Dodać mimo to?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmStarch = false
                    commit()
                }) { Text("Dodaj") }
            },
            dismissButton = { TextButton(onClick = { confirmStarch = false }) { Text("Wróć") } }
        )
    }
}
