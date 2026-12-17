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
    /** Last system prompt written to the log per purpose – identical prompts are not repeated (keeps the log small). */
    private val loggedSystem = HashMap<String, Int>()

    private val thinkTags = Regex("(?s)<think>.*?</think>")

    /** OpenAI-compatible chat completion (MiniMax: POST {host}/v1/chat/completions). */
    suspend fun chat(
        cfg: AiSettings,
        system: String,
        user: String,
        imageBase64: String? = null,
        maxTokens: Int = 4000,
        purpose: String = "chat",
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
        val started = System.currentTimeMillis()
        var httpCode = -1
        var responseText = ""
        var errorText: String? = null
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = 120_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer " + cfg.key.trim())
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            httpCode = code
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            responseText = text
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
            errorText = e.message
            throw e
        } catch (e: Exception) {
            errorText = e.message ?: e.javaClass.simpleName
            throw AiException("Brak połączenia lub zła odpowiedź: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            conn.disconnect()
            val entry = JSONObject()
                .put("purpose", purpose)
                .put("model", cfg.model)
                .put("host", cfg.host)
                .put("max_tokens", maxTokens)
                .put(
                    "system",
                    if (loggedSystem[purpose] == system.hashCode()) "(bez zmian – pełna treść wyżej w logu)"
                    else system.also { loggedSystem[purpose] = it.hashCode() }
                )
                .put("user", user)
                .put("image", imageBase64 != null)
                .put("image_kb", (imageBase64?.length ?: 0) * 3 / 4 / 1024)
                .put("http", httpCode)
                .put("ms", System.currentTimeMillis() - started)
                .put("response", responseText)
            if (errorText != null) entry.put("error", errorText)
            Store.log("ai_call", entry)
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
        val raw = chat(cfg, system, user, imageBase64, purpose = "analyze_meal")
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
        return chat(cfg, system, user, maxTokens = 3000, purpose = "suggest_meal")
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
        return chat(cfg, system, "Ostatnie 7 dni:\n$sb", maxTokens = 3000, purpose = "weekly_review")
    }

    data class AiShop(val items: List<ShopItem>, val menu: String)

    suspend fun shoppingList(cfg: AiSettings, request: String, s: Settings, current: List<ShopItem> = emptyList()): AiShop {
        val system = "Jesteś dietetykiem. Układasz krótki jadłospis zgodny z zasadami diety i listę zakupów do niego, po polsku. $RULES " +
            "Cele dzienne: białko ${s.proteinTarget} g, limit ${s.kcalTarget} kcal, warzywa ${s.vegTarget} porcji, woda ${Rules.waterTargetMl(s.bodyKg)} ml, skrobia tylko w dni treningowe do ${s.starchLimit} g. " +
            "Jeśli podajesz wodę, podaj dokładnie ten cel. " +
            "Preferencje: ${cfg.prefs} " +
            "Odpowiadasz WYŁĄCZNIE poprawnym JSON bez markdown: " +
            "{\"menu\":\"jadłospis zwykłym tekstem, dzień po dniu, max 90 słów\",\"items\":[{\"name\":\"produkt\",\"qty\":0,\"unit\":\"g|szt|ml|opak\",\"category\":\"Mięso i ryby|Jaja i nabiał|Warzywa|Skrobia|Tłuszcze|Inne\"}]}. " +
            "Ilości łączne na cały okres, surowe produkty, sensowne do kupienia w polskim sklepie. Nie wpisuj wody ani przypraw. Każdy produkt raz. " +
            (if (current.none { !it.checked }) "" else "Na liście JUŻ jest (nie dubluj, podaj tylko czego brakuje ponad to): " +
                current.filter { !it.checked }.joinToString("; ") { it.name + " " + Shopping.shopQty(it) } + ". ")
        val raw = chat(cfg, system, request, maxTokens = 5000, purpose = "shopping_list")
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

    data class AssistantResult(val reply: String, val actions: List<Action>, val raw: String = "", val request: String = "")

    private const val ASSISTANT_SYSTEM =
        "Jesteś asystentem diety w aplikacji \"Dieta 7 kroków\". Mówisz po polsku, krótko i konkretnie. " +
            "Użytkownik pisze, dyktuje albo przysyła zdjęcie: produktu, etykiety z tabelą wartości odżywczych, paragonu albo talerza. " +
            "Twoje zadania: 1) prowadzić LODÓWKĘ (co ma w domu i ile), 2) zapisywać co zjadł, 3) po każdej wiadomości powiedzieć, czego mu dziś brakuje, a czego jest za dużo, i zaproponować następny krok. " +
            "ZASADY: Gdy kupił / ma produkt -> pantry_add. Jeśli produkt jest na liście ZNANE PRODUKTY, użyj DOKŁADNIE tej nazwy (aplikacja weźmie zapamiętane wartości) i nie zgaduj wartości od nowa; source=\"etykieta\" daj tylko, gdy na TYM zdjęciu widać tabelę. Ze zdjęcia etykiety odczytaj wartości NA 100 g (jeśli tabela jest na porcję, przelicz na 100 g) i wagę opakowania; source=\"etykieta\". " +
            "Bez etykiety użyj typowych wartości, source=\"szacunek\". Jednostka szt TYLKO dla jajek i produktów o stałej masie sztuki (np. jogurt w kubku, bułka); warzywa, owoce, mięso, sery ZAWSZE w g (kapusta ok. 1500 g, kalafior ok. 800 g) z wartościami na 100 g. " +
            "Gdy nie podał ilości, przyjmij wagę opakowania ze zdjęcia albo typowe opakowanie i powiedz to w odpowiedzi. " +
            "starchy=true dla pieczywa, ziemniaków, batatów, ryżu, makaronu, kasz, płatków, owoców, słodyczy; veg=true dla warzyw nieskrobiowych. " +
            "Gdy zjadł -> eat. Jeśli produkt jest w lodówce, podaj jego pantry_id (dopasuj po znaczeniu, nazwy mogą się różnić, np. \"indyk\" = \"Indyk mielony z udźca\") i ilość w jednostce produktu z lodówki; " +
            "aplikacja sama policzy wartości z etykiety i odejmie z lodówki. Jeśli produktu nie ma w lodówce, pantry_id=null i podaj własny szacunek protein/kcal/starch(g)/veg(porcje 150 g)/fat. " +
            "Gdy jest W SKLEPIE i pyta, czy coś kupić (często zdjęcie produktu na półce lub etykiety) - NIE dodawaj do lodówki; oceń produkt względem zasad (białko na 100 g, skrobia, cukier, tłuszcze), powiedz kupić/nie kupić i ile, ewentualnie lepszą alternatywę. " +
            "Gdy napisze, że kupił kilka rzeczy i pyta czego użyć - dodaj je do lodówki i ułóż z nich posiłki na dziś pod brakujące cele. " +
            "Gdy tylko kupił - NIE dodawaj eat. Gdy pyta lub planuje - bez akcji, tylko odpowiedź. Woda -> water (ml), trening -> workout, tran/omega-3 -> omega3. " +
            "Gdy coś zużył lub wyrzucił bez jedzenia -> pantry_set z nową ilością (0 usuwa). " +
            "Gdy chce cofnąć/usunąć zapisane jedzenie lub wyzerować licznik -> remove_eaten z match = fragment nazwy pozycji z listy \"Posiłki dziś\" albo \"*\" dla wszystkich. " +
            "Gdy chce coś dopisać do listy zakupów -> shop_add. " +
            "TRYB PLANOWANIA: gdy prosi o plan / ułożenie dnia / dobranie białka -> plan_add (NIE eat!) dla każdego składnika, z meal (Śniadanie/Obiad/Kolacja/Przekąska/Po treningu), pantry_id gdy produkt jest w lodówce, i ilością dobraną tak, by po realizacji planu domknąć cele bez przekroczenia limitu kcal i zasad skrobi. " +
            "Gdy mówi, że robi/zjadł coś z planu -> plan_done z plan_id (qty tylko gdy zjadł inną ilość niż w planie: mniej lub więcej). Zmiana planu -> plan_remove + plan_add. Nowy plan od zera -> plan_clear i plan_add. " +
            "Plan to porcje na RESZTĘ DNIA: suma (zjedzone + plan) ma zmieścić się w limicie kcal i nie przekraczać lodówki. " +
            "qty ZAWSZE w jednostce produktu z lodówki: dla [szt] liczba sztuk (np. 4 jajka = 4), dla [g] gramy. Nigdy nie planuj całych opakowań na raz. Każdą pozycję planu dodaj RAZ. Planuj tylko z produktów z ilością > 0. " +
            "Jeśli z lodówki nie da się domknąć celu białka, ułóż maksimum z tego co jest i napisz, co i ile dokupić (możesz dodać shop_add). " +
            "Gdy chce wyzerować dzień / zacząć liczyć od nowa -> reset_day. " +
            "MASZ TYLKO TE AKCJE. Nie obiecuj ani nie twierdź, że zrobiłeś coś, na co nie ma akcji - powiedz wprost, że tego nie potrafisz. " +
            "JEDZENIE: ZAWSZE zapisuj (eat) każde zgłoszone jedzenie, także spoza lodówki - nigdy nie odmawiaj z powodu braku w lodówce. " +
            "pantry_id podaj TYLKO gdy to TEN SAM produkt (pieczarki to NIE pieczywo, jogurt to NIE twaróg); w razie wątpliwości pantry_id=null i własny szacunek wartości. " +
            "Ogólne \"warzywa 98 g\" -> eat name=\"Warzywa\", veg = porcje po 150 g (min. 1 przy >=75 g), ok. 30 kcal/100 g. Grzyby i pieczarki to warzywa nieskrobiowe. " +
            "Liczba bez jednostki przy zdjęciu lub nazwie produktu to gramy. " +
            "KOREKTA (\"to były pieczarki nie pieczywo\", \"zjadłem 150 a nie 250\", \"źle zapisałeś\"): w JEDNEJ odpowiedzi remove_eaten błędnej pozycji ORAZ eat poprawnej. Nigdy nie mów, że nie możesz poprawić. " +
            "ODPOWIEDŹ (reply): jednym zdaniem co zrobiłeś. NIE podawaj stanu dnia ani bilansu liczbami - aplikacja dopisze go sama pod odpowiedzią. " +
            "Potem konkretna propozycja kolejnego posiłku Z PRODUKTÓW Z LODÓWKI z gramaturą, tak żeby domknąć cele i nie przekroczyć limitu. Jeśli czegoś brakuje w lodówce, powiedz co dokupić. " +
            "Max 90 słów, zwykły tekst bez markdown. " +
            "Odpowiadasz WYŁĄCZNIE poprawnym JSON: {\"reply\":\"...\",\"actions\":[" +
            "{\"type\":\"pantry_add\",\"name\":\"\",\"qty\":0,\"unit\":\"g|szt\",\"protein\":0,\"kcal\":0,\"carbs\":0,\"fat\":0,\"starchy\":false,\"veg\":false,\"source\":\"etykieta|szacunek\"}," +
            "{\"type\":\"eat\",\"pantry_id\":\"p1|null\",\"name\":\"\",\"qty\":0,\"unit\":\"g|szt\",\"protein\":0,\"kcal\":0,\"starch\":0,\"veg\":0,\"fat\":false}," +
            "{\"type\":\"pantry_set\",\"pantry_id\":\"p1\",\"qty\":0}," +
            "{\"type\":\"remove_eaten\",\"match\":\"jajka|*\"}," +
            "{\"type\":\"shop_add\",\"name\":\"\",\"qty\":0,\"unit\":\"g|szt|ml|opak\",\"category\":\"Mięso i ryby|Jaja i nabiał|Warzywa|Skrobia|Tłuszcze|Inne\"}," +
            "{\"type\":\"plan_add\",\"meal\":\"Obiad\",\"pantry_id\":\"p1|null\",\"name\":\"\",\"qty\":0,\"unit\":\"g|szt\",\"protein\":0,\"kcal\":0,\"starch\":0,\"veg\":0,\"fat\":false}," +
            "{\"type\":\"plan_done\",\"plan_id\":\"m1\",\"qty\":0},{\"type\":\"plan_remove\",\"plan_id\":\"m1\"},{\"type\":\"plan_clear\"},{\"type\":\"reset_day\"}," +
            "{\"type\":\"water\",\"ml\":0},{\"type\":\"workout\",\"value\":true},{\"type\":\"omega3\",\"value\":true}]}. " +
            RULES

    suspend fun assistant(
        cfg: AiSettings,
        history: List<ChatMsg>,
        message: String,
        imageBase64: String?,
        state: String,
    ): AssistantResult {
        val hist = history.takeLast(8).joinToString("\n") { (if (it.fromUser) "Użytkownik: " else "Asystent: ") + it.text.take(400) }
        val user = buildString {
            append("STAN APLIKACJI:\n").append(state)
            if (hist.isNotBlank()) append("\nOSTATNIA ROZMOWA:\n").append(hist).append('\n')
            append("\nNOWA WIADOMOŚĆ: ")
            append(if (message.isBlank()) "(tylko zdjęcie – rozpoznaj i obsłuż)" else message)
        }
        val raw = chat(cfg, ASSISTANT_SYSTEM, user, imageBase64, maxTokens = 6000, purpose = "assistant_actions")
        return parseAssistant(raw).copy(raw = raw, request = user)
    }

    /**
     * Second step: the app has already applied the actions. The model writes the reply from the
     * REAL list of changes and the REAL state after them, so it cannot claim things that did not happen.
     */
    suspend fun assistantReply(cfg: AiSettings, message: String, applied: List<String>, stateAfter: String): String {
        val system = "Jesteś asystentem diety. Piszesz odpowiedź po polsku, zwykły tekst bez markdown, max 90 słów. $RULES " +
            "Aplikacja JUŻ wykonała zmiany - masz ich listę. Opisz w jednym zdaniu TYLKO to, co jest na liście wykonanych zmian. " +
            "Jeśli użytkownik prosił o coś, czego nie ma na liście, powiedz wprost, że tego nie zrobiono. " +
            "NIE przepisuj stanu dnia liczbami (białko, kcal, woda itd.) - aplikacja pokazuje go sama pod odpowiedzią. Możesz słownie wskazać, czego najbardziej brakuje. " +
            "Jeśli jest PLAN DNIA, pokaż krótko pozostałe pozycje planu (posiłek: produkt ilość) i co da jego realizacja. " +
            "Na koniec konkretna propozycja kolejnego kroku z produktów z lodówki z gramaturą, albo co dokupić. Przy planie możesz napisać do 130 słów."
        val user = "Wiadomość użytkownika: $message\n\nWYKONANE ZMIANY:\n" +
            applied.joinToString("\n") { "- $it" } + "\n\nSTAN PO ZMIANACH:\n$stateAfter"
        return chat(cfg, system, user, maxTokens = 3000, purpose = "assistant_reply").ifBlank { "Gotowe." }
    }

    fun parseAssistant(raw: String): AssistantResult {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return AssistantResult(raw.trim().ifBlank { "Brak odpowiedzi." }, emptyList())
        val o = try {
            JSONObject(raw.substring(start, end + 1))
        } catch (e: Exception) {
            return AssistantResult(raw.trim(), emptyList())
        }
        val arr = o.optJSONArray("actions") ?: JSONArray()
        val actions = mutableListOf<Action>()
        for (i in 0 until arr.length()) {
            val a = arr.optJSONObject(i) ?: continue
            val pid = a.optString("pantry_id", "").let { if (it.isBlank() || it == "null") null else it }
            val unit = if (a.optString("unit", "g").trim().lowercase().startsWith("szt")) "szt" else "g"
            when (a.optString("type")) {
                "pantry_add" -> actions += Action.PantryAdd(
                    a.optString("name"), a.optDouble("qty", 0.0), unit,
                    a.optDouble("protein", 0.0), a.optDouble("kcal", 0.0), a.optDouble("carbs", 0.0), a.optDouble("fat", 0.0),
                    a.optBoolean("starchy", false), a.optBoolean("veg", false),
                    a.optString("source", "szacunek").ifBlank { "szacunek" },
                )
                "eat" -> actions += Action.Eat(
                    pid, a.optString("name"), a.optDouble("qty", 0.0), unit,
                    a.optDouble("protein", 0.0).toInt(), a.optDouble("kcal", 0.0).toInt(),
                    a.optDouble("starch", 0.0).toInt(), a.optDouble("veg", 0.0).toInt(), a.optBoolean("fat", false),
                )
                "pantry_set" -> if (pid != null) actions += Action.PantrySet(pid, a.optDouble("qty", 0.0))
                "pantry_remove" -> if (pid != null) actions += Action.PantryRemove(pid)
                "remove_eaten" -> actions += Action.RemoveEaten(a.optString("match", "*"))
                "plan_add" -> actions += Action.PlanAdd(
                    a.optString("meal", "Posiłek"), pid, a.optString("name"), a.optDouble("qty", 0.0), unit,
                    a.optDouble("protein", 0.0).toInt(), a.optDouble("kcal", 0.0).toInt(),
                    a.optDouble("starch", 0.0).toInt(), a.optDouble("veg", 0.0).toInt(), a.optBoolean("fat", false),
                )
                "plan_done" -> a.optString("plan_id", "").let { id -> if (id.isNotBlank()) actions += Action.PlanDone(id, a.optDouble("qty", 0.0)) }
                "plan_remove" -> a.optString("plan_id", "").let { id -> if (id.isNotBlank()) actions += Action.PlanRemove(id) }
                "plan_clear" -> actions += Action.PlanClear
                "reset_day" -> actions += Action.ResetDay
                "shop_add" -> actions += Action.ShopAdd(
                    a.optString("name"), a.optDouble("qty", 0.0), a.optString("unit", ""), a.optString("category", "")
                )
                "water" -> actions += Action.Water(a.optDouble("ml", 0.0).toInt())
                "workout" -> actions += Action.Workout(a.optBoolean("value", true))
                "omega3" -> actions += Action.Omega3(a.optBoolean("value", true))
            }
        }
        return AssistantResult(o.optString("reply", "").ifBlank { "Gotowe." }, actions)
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
