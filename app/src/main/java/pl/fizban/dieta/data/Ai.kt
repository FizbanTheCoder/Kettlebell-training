package pl.fizban.dieta.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.max

data class AiSettings(
    val key: String = "",
    val host: String = "https://api.minimax.io",
    val model: String = "MiniMax-M3",
    val prefs: String = "Baza białka: mielony indyk. Rano jajka. Polskie produkty, proste i szybkie posiłki, może być to samo przez większość dnia.",
) {
    val ready: Boolean get() = key.isNotBlank()
}

/** One food item proposed by the AI, to be confirmed by the user. */
data class AiItem(
    val name: String,
    val grams: Int,
    val protein: Int,
    val kcal: Int,
    val starch: Int,
    val veg: Int,
    val fat: Boolean,
)

data class AiMeal(val items: List<AiItem>, val note: String)

class AiException(msg: String) : Exception(msg)

/** API key kept encrypted with a key from the Android Keystore (never leaves the phone). */
object Secret {
    private const val ALIAS = "dieta_ai_key"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val existing = ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String? = try {
        val parts = stored.split(":")
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        String(c.doFinal(ct), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }
}

object Ai {
    private val thinkTags = Regex("(?s)<think>.*?</think>")

    /** OpenAI-compatible chat completion (MiniMax: POST {host}/v1/chat/completions). */
    suspend fun chat(
        cfg: AiSettings,
        system: String,
        user: String,
        imageBase64: String? = null,
        maxTokens: Int = 4000,
    ): String = withContext(Dispatchers.IO) {
        if (!cfg.ready) throw AiException("Brak klucza API – dodaj go w ustawieniach.")
        val body = JSONObject()
        body.put("model", cfg.model.trim())
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", system))
        val userMsg = JSONObject().put("role", "user")
        if (imageBase64 == null) {
            userMsg.put("content", user)
        } else {
            val parts = JSONArray()
            parts.put(JSONObject().put("type", "text").put("text", user))
            parts.put(
                JSONObject().put("type", "image_url")
                    .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64"))
            )
            userMsg.put("content", parts)
        }
        messages.put(userMsg)
        body.put("messages", messages)
        body.put("max_completion_tokens", maxTokens)
        body.put("reasoning_split", true)
        if (cfg.model.trim().equals("MiniMax-M3", ignoreCase = true)) {
            body.put("thinking", JSONObject().put("type", "disabled"))
        }

        val conn = URL(cfg.host.trim().trimEnd('/') + "/v1/chat/completions").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = 120_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer " + cfg.key.trim())
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw AiException("Błąd API ($code): ${text.take(300)}")
            val o = JSONObject(text)
            val base = o.optJSONObject("base_resp")
            if (base != null && base.optInt("status_code", 0) != 0) {
                throw AiException("Błąd API: ${base.optString("status_msg")}")
            }
            val choices = o.optJSONArray("choices")
            if (choices == null || choices.length() == 0) throw AiException("Pusta odpowiedź modelu.")
            val content = choices.getJSONObject(0).optJSONObject("message")?.optString("content") ?: ""
            content.replace(thinkTags, "").trim()
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException("Brak połączenia lub zła odpowiedź: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            conn.disconnect()
        }
    }

    private fun context(day: DayLog, s: Settings): String =
        "Dziś: trening=${if (day.workout) "tak" else "nie"}, zjedzone białko ${day.protein}/${s.proteinTarget} g, " +
            "kalorie ${day.kcal}/${s.kcalTarget} kcal, skrobia ${day.starch} g (limit po treningu ${s.starchLimit} g), " +
            "warzywa ${day.veg}/${s.vegTarget} porcji, woda ${day.waterMl}/${Rules.waterTargetMl(s.bodyKg)} ml."

    private const val RULES =
        "Zasady diety: 1) jeść mniej niż zwykle (limit kalorii), 2) bez skrobi, 3) więcej zdrowych tłuszczów + omega-3, " +
            "4) skrobia tylko po treningu, max ok. 50 g węglowodanów, 5) dużo białka, 6) bardzo dużo warzyw (krzyżowe, szpinak), 7) dużo wody."

    suspend fun analyzeMeal(cfg: AiSettings, description: String, imageBase64: String?, day: DayLog, s: Settings): AiMeal {
        val system = "Jesteś dietetykiem. Szacujesz wartości odżywcze posiłków z opisu po polsku" +
            (if (imageBase64 != null) " i ze zdjęcia talerza" else "") + ". " +
            "Odpowiadasz WYŁĄCZNIE poprawnym JSON, bez komentarzy i bez markdown, w formacie: " +
            "{\"items\":[{\"name\":\"nazwa po polsku\",\"grams\":0,\"protein\":0,\"kcal\":0,\"starch\":0,\"veg\":0,\"fat\":false}],\"note\":\"\"}. " +
            "protein – gramy białka; kcal – kalorie; starch – gramy węglowodanów przyswajalnych ze skrobi i cukrów (pieczywo, ziemniaki, batat, ryż, makaron, kasze, płatki, owoce, słodycze), warzywa nieskrobiowe liczą się jako 0; " +
            "veg – porcje warzyw nieskrobiowych (ok. 150 g = 1, zaokrąglij); fat – true, gdy produkt wnosi istotny tłuszcz (oliwa, masło, jaja, orzechy, awokado, tłuste ryby). " +
            "Każdy składnik osobno. Gdy brak gramatury, przyjmij typową polską porcję i podaj ją w grams. Liczby całkowite. " +
            "note – jedno krótkie zdanie po polsku: na co uważać względem zasad diety (np. skrobia w dzień bez treningu) albo pusty tekst. $RULES"
        val user = (if (description.isBlank()) "Oszacuj posiłek ze zdjęcia." else "Posiłek: $description") + "\n" + context(day, s)
        val raw = chat(cfg, system, user, imageBase64)
        return parseMeal(raw)
    }

    fun parseMeal(raw: String): AiMeal {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException("Model nie zwrócił danych. Spróbuj opisać posiłek dokładniej.")
        val o = try {
            JSONObject(raw.substring(start, end + 1))
        } catch (e: Exception) {
            throw AiException("Nie udało się odczytać odpowiedzi modelu.")
        }
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            val x = arr.optJSONObject(i) ?: return@mapNotNull null
            AiItem(
                name = x.optString("name", "Pozycja").ifBlank { "Pozycja" },
                grams = x.optDouble("grams", 0.0).toInt().coerceAtLeast(0),
                protein = x.optDouble("protein", 0.0).toInt().coerceAtLeast(0),
                kcal = x.optDouble("kcal", 0.0).toInt().coerceAtLeast(0),
                starch = x.optDouble("starch", 0.0).toInt().coerceAtLeast(0),
                veg = x.optDouble("veg", 0.0).toInt().coerceAtLeast(0),
                fat = x.optBoolean("fat", false),
            )
        }
        if (items.isEmpty()) throw AiException("Model nie rozpoznał żadnego produktu.")
        return AiMeal(items, o.optString("note", ""))
    }

    suspend fun suggestMeal(cfg: AiSettings, available: String, day: DayLog, s: Settings): String {
        val system = "Jesteś dietetykiem. Proponujesz konkretne, proste posiłki po polsku zgodne z zasadami diety. $RULES " +
            "Preferencje użytkownika: ${cfg.prefs} " +
            "Podaj 2 propozycje. Każda: nazwa, składniki z gramaturą, przybliżone białko i kcal, czas przygotowania. " +
            "Zwykły tekst, bez markdown, max 120 słów. Skrobię proponuj tylko, gdy był trening i nie przekroczy limitu."
        val user = context(day, s) +
            (if (available.isBlank()) " Zaproponuj następny posiłek." else " Mam w domu: $available. Zaproponuj następny posiłek z tego.")
        return chat(cfg, system, user, maxTokens = 3000)
    }

    suspend fun weeklyReview(cfg: AiSettings, days: Map<Long, DayLog>, s: Settings, today: Long): String {
        val sb = StringBuilder()
        for (d in (today - 6)..today) {
            val dl = days[d]
            sb.append(LocalDate.ofEpochDay(d)).append(": ")
            if (dl == null || !dl.hasAnything) {
                sb.append("brak wpisów\n")
                continue
            }
            val steps = Rules.evaluate(dl, s)
            sb.append("kroki ${steps.count { it.state == StepState.OK }}/7")
            val broken = steps.filter { it.state == StepState.BROKEN }.map { it.number }
            if (broken.isNotEmpty()) sb.append(", złamane zasady $broken")
            sb.append(", białko ${dl.protein} g, kcal ${dl.kcal}, skrobia ${dl.starch} g, warzywa ${dl.veg}, woda ${dl.waterMl} ml")
            sb.append(", trening ${if (dl.workout) "tak" else "nie"}, omega-3 ${if (dl.omega3) "tak" else "nie"}")
            if (dl.weightKg != null) sb.append(", waga ${dl.weightKg} kg")
            sb.append('\n')
        }
        val system = "Jesteś rzeczowym trenerem żywienia. Oceniasz tydzień diety po polsku. $RULES " +
            "Cele: białko ${s.proteinTarget} g, limit ${s.kcalTarget} kcal, warzywa ${s.vegTarget} porcji, woda ${Rules.waterTargetMl(s.bodyKg)} ml. " +
            "Napisz zwykłym tekstem, bez markdown, max 130 słów, trzy części: Co działa; Co kuleje (z liczbami); Jedna zmiana na następny tydzień – konkretna. " +
            "Nie moralizuj, nie dawaj porad medycznych."
        return chat(cfg, system, "Ostatnie 7 dni:\n$sb", maxTokens = 3000)
    }

    data class AiShop(val items: List<ShopItem>, val menu: String)

    suspend fun shoppingList(cfg: AiSettings, request: String, s: Settings): AiShop {
        val system = "Jesteś dietetykiem. Układasz krótki jadłospis zgodny z zasadami diety i listę zakupów do niego, po polsku. $RULES " +
            "Cele dzienne: białko ${s.proteinTarget} g, limit ${s.kcalTarget} kcal, warzywa ${s.vegTarget} porcji, woda ${Rules.waterTargetMl(s.bodyKg)} ml, skrobia tylko w dni treningowe do ${s.starchLimit} g. " +
            "Jeśli podajesz wodę, podaj dokładnie ten cel. " +
            "Preferencje: ${cfg.prefs} " +
            "Odpowiadasz WYŁĄCZNIE poprawnym JSON bez markdown: " +
            "{\"menu\":\"jadłospis zwykłym tekstem, dzień po dniu, max 90 słów\",\"items\":[{\"name\":\"produkt\",\"qty\":0,\"unit\":\"g|szt|ml|opak\",\"category\":\"Mięso i ryby|Jaja i nabiał|Warzywa|Skrobia|Tłuszcze|Inne\"}]}. " +
            "Ilości łączne na cały okres, surowe produkty, sensowne do kupienia w polskim sklepie."
        val raw = chat(cfg, system, request, maxTokens = 5000)
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException("Model nie zwrócił listy. Spróbuj opisać plan inaczej.")
        val o = try {
            JSONObject(raw.substring(start, end + 1))
        } catch (e: Exception) {
            throw AiException("Nie udało się odczytać listy od modelu.")
        }
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            val x = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = x.optString("name", "").trim()
            if (name.isEmpty()) null else ShopItem(
                name = name,
                qty = x.optDouble("qty", 0.0).coerceAtLeast(0.0),
                unit = x.optString("unit", "").trim(),
                cat = Shopping.catFrom(x.optString("category", "")),
            )
        }
        if (items.isEmpty()) throw AiException("Lista od modelu jest pusta.")
        return AiShop(items, o.optString("menu", ""))
    }

    /** Loads a photo, scales it to max [maxSide] px and returns preview + base64 JPEG. */
    fun loadPhoto(ctx: Context, uri: Uri, maxSide: Int = 1280): Pair<Bitmap, String>? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (bmp == null) {
            null
        } else {
            val scale = maxSide.toFloat() / max(bmp.width, bmp.height)
            val out = if (scale < 1f) {
                Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
            } else bmp
            val baos = ByteArrayOutputStream()
            out.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            out to Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }
    } catch (e: Exception) {
        null
    }
}
