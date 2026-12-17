package pl.fizban.dieta.ui

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import pl.fizban.dieta.data.Action
import pl.fizban.dieta.data.Ai
import pl.fizban.dieta.data.Assistant
import pl.fizban.dieta.data.ChatMsg
import pl.fizban.dieta.data.Rules
import pl.fizban.dieta.data.Store
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun AssistantScreen(onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = Store.today()
    val d = Store.day(today)
    val s = Store.settings
    val water = Rules.waterTargetMl(s.bodyKg)

    var text by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var photoB64 by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val photoFile = remember { File(ctx.cacheDir, "photos/chat.jpg").also { it.parentFile?.mkdirs() } }
    val photoUri: Uri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", photoFile) }

    fun loadPhoto(uri: Uri) {
        scope.launch {
            val res = withContext(Dispatchers.IO) { Ai.loadPhoto(ctx, uri) }
            if (res != null) {
                photo = res.first
                photoB64 = res.second
            }
        }
    }

    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) loadPhoto(photoUri)
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) loadPhoto(uri)
    }

    fun send(msg: String) {
        if (busy) return
        if (msg.isBlank() && photoB64 == null) return
        val img = photoB64
        val history = Store.chat.toList()
        Store.addChat(ChatMsg(true, msg.ifBlank { "📷 (zdjęcie)" }, System.currentTimeMillis(), hadImage = img != null))
        text = ""
        photo = null
        photoB64 = null
        busy = true
        scope.launch {
            try {
                val state = Assistant.context(
                    Store.day(today), Store.settings, Store.pantry.toList(),
                    LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                    Store.catalog.toList(), Store.shop.toList()
                )
                val r = Ai.assistant(Store.ai, history, msg, img, state)
                val applied = Store.applyAssistant(r.actions, today)
                var reply = r.reply
                var raw = r.raw
                if (applied.isNotEmpty()) {
                    val after = Assistant.context(
                        Store.day(today), Store.settings, Store.pantry.toList(),
                        LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
                        Store.catalog.toList(), Store.shop.toList()
                    )
                    reply = try {
                        Ai.assistantReply(Store.ai, msg.ifBlank { "(zdjęcie)" }, applied, after).also {
                            raw += "\n\n--- REPLY STEP ---\n" + it
                        }
                    } catch (e: Exception) {
                        "Zapisane zmiany są poniżej. (Nie udało się pobrać komentarza: ${e.message})"
                    }
                } else if (r.actions.isNotEmpty()) {
                    reply = r.reply + "\n\n(Uwaga: nic nie zostało zmienione.)"
                }
                Store.addChat(
                    ChatMsg(
                        false, reply, System.currentTimeMillis(), applied = applied,
                        status = Assistant.statusLine(Store.day(today), Store.settings)
                    )
                )
                Store.logExchange(msg, img != null, r.request, raw, r.actions, applied, null)
            } catch (e: Exception) {
                Store.addChat(ChatMsg(false, "⚠ ${e.message ?: "Błąd"}", System.currentTimeMillis()))
                Store.logExchange(msg, img != null, "", "", emptyList(), emptyList(), e.message ?: e.javaClass.simpleName)
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Store.chat.size, busy) {
        val n = Store.chat.size + (if (busy) 1 else 0)
        if (n > 0) listState.animateScrollToItem(n - 1)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        // Status strip
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusChip("Białko", "${d.protein}/${s.proteinTarget} g", d.protein >= s.proteinTarget)
            if (d.plan.any { !it.done }) {
                StatusChip("Po planie", "B ${d.protein + d.planProtein} · ${d.kcal + d.planKcal} kcal", d.protein + d.planProtein >= s.proteinTarget, d.kcal + d.planKcal > s.kcalTarget)
            }
            StatusChip("Kcal", "${d.kcal}/${s.kcalTarget}", d.kcal in 1..s.kcalTarget, d.kcal > s.kcalTarget)
            StatusChip(
                "Skrobia",
                if (d.workout) "${d.starch}/${s.starchLimit} g" else "${d.starch} g",
                d.starch == 0 || (d.workout && d.starch <= s.starchLimit),
                (!d.workout && d.starch > 0) || d.starch > s.starchLimit
            )
            StatusChip("Warzywa", "${d.veg}/${s.vegTarget}", d.veg >= s.vegTarget)
            StatusChip("Woda", "%.1f/%.1f l".format(d.waterMl / 1000.0, water / 1000.0).replace('.', ','), d.waterMl >= water)
            StatusChip("Trening", if (d.workout) "tak" else "nie", d.workout)
        }

        if (!Store.ai.ready) {
            Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionCard("Asystent") {
                    Text(
                        "Wpisz klucz MiniMax w ustawieniach. Potem wystarczy pisać, dyktować albo robić zdjęcia: produktu, etykiety, talerza.",
                        color = TextMain
                    )
                    Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("Ustawienia") }
                }
            }
        } else {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (Store.chat.isEmpty()) {
                item {
                    SectionCard("Jak używać") {
                        Text(
                            "• „Kupiłem 500 g indyka” albo zdjęcie etykiety – trafi do lodówki z wartościami z tabeli.\n" +
                                "• „Zjadłem 250 g indyka z brokułem” – policzę z etykiety i odejmę z lodówki.\n" +
                                "• „Co mi brakuje?”, „Co zjeść na kolację?” – podpowiem z tego, co masz.\n" +
                                "• „Wypiłem pół litra”, „Byłem na treningu”, „Wziąłem tran”.",
                            color = TextMain,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            items(Store.chat.toList()) { m -> Bubble(m) }
            if (busy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Liczę…", color = Muted)
                    }
                }
            }
        }

        // Quick prompts + undo
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (Store.canUndo) QuickChip("↶ Cofnij") { Store.undoAssistant() }
            QuickChip("📋 Zaplanuj dzień") {
                send(text.trim().ifBlank { "Zaplanuj mi resztę dnia z tego, co mam w lodówce, żeby domknąć białko i resztę celów." })
            }
            if (d.plan.any { !it.done }) {
                QuickChip("▶ Robię następny z planu") { send("Robię teraz następny posiłek z planu, tak jak w planie.") }
            }
            QuickChip("Wyzeruj dzień") {
                val applied = Store.applyAssistant(listOf(Action.ResetDay), today)
                Store.addChat(ChatMsg(false, "Dzień wyzerowany. Możesz cofnąć przyciskiem „↶ Cofnij”.", System.currentTimeMillis(), applied = applied))
            }
            QuickChip("🛒 W sklepie: kupić to?") { send(text.trim().ifBlank { "Jestem w sklepie. Czy kupić ten produkt pod moją dietę i ile?" }) }
            QuickChip("Kupiłem – czego użyć?") { send(text.trim().ifBlank { "Kupiłem produkty ze zdjęcia. Dodaj je do lodówki i powiedz, co z nich dziś zrobić." }) }
            QuickChip("Czego mi brakuje?") { send("Czego mi dziś brakuje i co mam za dużo?") }
            QuickChip("Co zjeść teraz?") { send("Co mam teraz zjeść z lodówki, żeby domknąć cele? Podaj gramaturę.") }
            QuickChip("+500 ml wody") { send("Wypiłem 500 ml wody.") }
            QuickChip("Byłem na treningu") { send("Byłem dziś na treningu.") }
            QuickChip("Co w lodówce?") { send("Co mam w lodówce i na ile posiłków to starczy?") }
        }

        val bmp = photo
        if (bmp != null) {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Zdjęcie",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text("Zdjęcie dołączone – dopisz np. „kupiłem” albo „zjadłem połowę”", Modifier.weight(1f), color = Muted, fontSize = 12.sp)
                TextButton(onClick = {
                    photo = null
                    photoB64 = null
                }) { Text("✕") }
            }
        }

        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                try {
                    takePhoto.launch(photoUri)
                } catch (e: ActivityNotFoundException) {
                }
            }, enabled = !busy) { Text("📷", fontSize = 22.sp) }
            TextButton(onClick = { pickPhoto.launch("image/*") }, enabled = !busy) { Text("🖼", fontSize = 22.sp) }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Kupiłem… / Zjadłem… / Co zjeść?") },
                maxLines = 4,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Button(onClick = { send(text.trim()) }, enabled = !busy && (text.isNotBlank() || photoB64 != null)) { Text("➤") }
        }
        }
    }
}

@Composable
private fun StatusChip(label: String, value: String, ok: Boolean, bad: Boolean = false) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).background(CardBg).padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = Muted, fontSize = 11.sp)
        Text(
            value,
            color = when {
                bad -> Red
                ok -> Accent
                else -> TextMain
            },
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(18.dp)).background(CardBg2).clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = TextMain, fontSize = 13.sp)
    }
}

@Composable
private fun Bubble(m: ChatMsg) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(16.dp))
                .background(if (m.fromUser) Color(0xFF2E4A22) else CardBg)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(m.text, color = TextMain, fontSize = 15.sp)
            if (m.status.isNotBlank()) {
                Text(m.status, color = Muted, fontSize = 12.sp)
            }
            if (m.applied.isNotEmpty()) {
                Column(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x22000000)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    for (a in m.applied) Text("✓ $a", color = Accent, fontSize = 12.sp)
                }
            }
        }
    }
}
