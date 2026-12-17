package pl.fizban.dieta.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

object Store {
    private lateinit var prefs: SharedPreferences

    var settings by mutableStateOf(Settings())
        private set
    val days = mutableStateMapOf<Long, DayLog>()
    var ai by mutableStateOf(AiSettings())
        private set
    var lastReview by mutableStateOf("")
        private set
    var lastReviewDay by mutableStateOf(0L)
        private set
    val shop = mutableStateListOf<ShopItem>()
    val planCounts = mutableStateMapOf<String, Int>()
    val pantry = mutableStateListOf<PantryItem>()
    val catalog = mutableStateListOf<CatalogItem>()
    private lateinit var logFile: java.io.File
    var logCount by mutableStateOf(0)
        private set
    val chat = mutableStateListOf<ChatMsg>()
    private var nextPantryId = 1
    /** Snapshot taken before the last assistant changes, for "Cofnij". */
    private var undoPantry: List<PantryItem>? = null
    private var undoDay: DayLog? = null
    private var undoShop: List<ShopItem>? = null
    var canUndo by mutableStateOf(false)
        private set

    fun today(): Long = LocalDate.now().toEpochDay()

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("dieta7", Context.MODE_PRIVATE)
        settings = readSettings()
        ai = readAi()
        lastReview = prefs.getString("review", "") ?: ""
        lastReviewDay = prefs.getLong("reviewDay", 0L)
        shop.clear()
        shop.addAll(readShop())
        pantry.clear()
        pantry.addAll(readPantry())
        catalog.clear()
        catalog.addAll(readCatalog())
        // One-time seed: products bought before the catalog existed.
        val missing = pantry.filter { p -> catalog.none { Assistant.norm(it.name) == Assistant.norm(p.name) && it.unit == p.unit } }
        if (missing.isNotEmpty()) {
            var c = catalog.toList()
            for (p in missing) {
                c = Assistant.upsertCatalog(
                    c, CatalogItem(p.name, p.unit, p.protein, p.kcal, p.carbs, p.fat, p.starchy, p.veg, p.source, System.currentTimeMillis())
                )
            }
            setCatalog(c)
        }
        logFile = java.io.File(ctx.filesDir, "traffic_log.jsonl")
        logCount = readLogLines().size
        log("app_start", JSONObject().put("pantry", pantry.size).put("catalog", catalog.size).put("shop", shop.size))
        nextPantryId = prefs.getInt("nextPantryId", 1)
        chat.clear()
        chat.addAll(readChat())
        planCounts.clear()
        planCounts.putAll(Shopping.defaultCounts)
        try {
            val pc = JSONObject(prefs.getString("planCounts", "{}") ?: "{}")
            for (k in pc.keys()) planCounts[k] = pc.optInt(k, 0)
        } catch (e: Exception) {
        }
        days.clear()
        for (d in readDays()) days[d.epochDay] = d
    }

    fun day(epochDay: Long): DayLog = days[epochDay] ?: DayLog(epochDay)

    fun edit(epochDay: Long, change: (DayLog) -> DayLog) {
        val before = day(epochDay)
        val after = change(before)
        days[epochDay] = after
        saveDays()
        val diff = dayDiff(before, after)
        if (diff.isNotEmpty()) {
            log("day_edit", JSONObject().put("day", LocalDate.ofEpochDay(epochDay).toString()).put("changes", jsonList(diff)))
        }
    }

    fun addFood(epochDay: Long, f: Food, times: Int = 1) {
        val e = Entry(
            f.name + if (times > 1) " ×$times" else "",
            f.protein * times, f.kcal * times, f.starch * times, f.veg * times, f.fat,
            System.currentTimeMillis()
        )
        edit(epochDay) { it.copy(entries = it.entries + e) }
    }

    fun addEntry(epochDay: Long, e: Entry) = edit(epochDay) { it.copy(entries = it.entries + e) }

    fun removeEntry(epochDay: Long, e: Entry) = edit(epochDay) { d -> d.copy(entries = d.entries.filter { it !== e }) }

    fun update(s: Settings) {
        if (s != settings) log("settings", JSONObject().put("before", settings.toString()).put("after", s.toString()))
        settings = s
        val o = JSONObject()
        o.put("kg", s.bodyKg)
        o.put("protein", s.proteinTarget)
        o.put("kcal", s.kcalTarget)
        o.put("veg", s.vegTarget)
        o.put("starch", s.starchLimit)
        o.put("glass", s.glassMl)
        prefs.edit().putString("settings", o.toString()).apply()
    }

    fun updateAi(a: AiSettings) {
        log(
            "ai_settings", JSONObject().put("model", a.model).put("host", a.host)
                .put("key_set", a.key.isNotBlank()).put("prefs", a.prefs)
        )
        ai = a
        val enc = if (a.key.isBlank()) "" else (try {
            Secret.encrypt(a.key.trim())
        } catch (e: Exception) {
            ""
        })
        prefs.edit()
            .putString("aiKey", enc)
            .putString("aiHost", a.host)
            .putString("aiModel", a.model)
            .putString("aiPrefs", a.prefs)
            .apply()
    }

    private fun readAi(): AiSettings {
        val d = AiSettings()
        val enc = prefs.getString("aiKey", "") ?: ""
        return AiSettings(
            key = if (enc.isBlank()) "" else (Secret.decrypt(enc) ?: ""),
            host = prefs.getString("aiHost", d.host) ?: d.host,
            model = prefs.getString("aiModel", d.model) ?: d.model,
            prefs = prefs.getString("aiPrefs", d.prefs) ?: d.prefs,
        )
    }

    fun applyAssistant(actions: List<Action>, epochDay: Long): List<String> {
        val before = day(epochDay)
        val r = Assistant.apply(actions, pantry.toList(), before, nextPantryId, System.currentTimeMillis(), catalog.toList(), settings.kcalTarget)
        if (r.catalog != catalog.toList()) setCatalog(r.catalog)
        if (r.shopAdds.isNotEmpty()) {
            undoShop = shop.toList()
            setShop(Shopping.merge(shop.toList(), r.shopAdds))
        } else {
            undoShop = null
        }
        if (r.summary.isEmpty()) return emptyList()
        undoPantry = pantry.toList()
        undoDay = before
        canUndo = true
        nextPantryId = r.nextId
        setPantry(r.pantry)
        days[epochDay] = r.day
        saveDays()
        log(
            "apply", JSONObject().put("day", LocalDate.ofEpochDay(epochDay).toString())
                .put("actions", jsonList(actions.map { it.toString() }))
                .put("applied", jsonList(r.summary))
                .put("day_changes", jsonList(dayDiff(before, r.day)))
        )
        return r.summary
    }

    fun undoAssistant() {
        val p = undoPantry ?: return
        val d = undoDay ?: return
        setPantry(p)
        days[d.epochDay] = d
        saveDays()
        undoShop?.let { setShop(it) }
        undoShop = null
        undoPantry = null
        undoDay = null
        canUndo = false
        log("undo", JSONObject().put("day", LocalDate.ofEpochDay(d.epochDay).toString()))
        addChat(ChatMsg(false, "Cofnięto ostatnie zmiany.", System.currentTimeMillis()))
    }

    fun setPantry(items: List<PantryItem>) {
        pantry.clear()
        pantry.addAll(items)
        val arr = JSONArray()
        for (i in items) {
            arr.put(
                JSONObject().put("id", i.id).put("n", i.name).put("q", i.qty).put("u", i.unit)
                    .put("p", i.protein).put("k", i.kcal).put("c", i.carbs).put("f", i.fat)
                    .put("s", i.starchy).put("v", i.veg).put("src", i.source)
            )
        }
        prefs.edit().putString("pantry", arr.toString()).putInt("nextPantryId", nextPantryId).apply()
    }

    fun setCatalog(items: List<CatalogItem>) {
        catalog.clear()
        catalog.addAll(items)
        val arr = JSONArray()
        for (c in items) {
            arr.put(
                JSONObject().put("n", c.name).put("u", c.unit).put("p", c.protein).put("k", c.kcal)
                    .put("c", c.carbs).put("f", c.fat).put("s", c.starchy).put("v", c.veg)
                    .put("src", c.source).put("t", c.updatedMs)
            )
        }
        prefs.edit().putString("catalog", arr.toString()).apply()
    }

    fun removeCatalog(c: CatalogItem) {
        log("catalog_remove", JSONObject().put("name", c.name))
        setCatalog(catalog.filter { it !== c })
    }

    private fun readCatalog(): List<CatalogItem> {
        val raw = prefs.getString("catalog", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CatalogItem(
                    o.optString("n"), o.optString("u", "g"), o.optDouble("p", 0.0), o.optDouble("k", 0.0),
                    o.optDouble("c", 0.0), o.optDouble("f", 0.0), o.optBoolean("s", false), o.optBoolean("v", false),
                    o.optString("src", "szacunek"), o.optLong("t", 0L)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---- Full traffic log: every AI call and every data change, JSON Lines, last LOG_MAX events ----
    private const val LOG_MAX = 2000

    private fun readLogLines(): List<String> = try {
        if (::logFile.isInitialized && logFile.exists()) logFile.readLines().filter { it.isNotBlank() } else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    fun log(type: String, data: JSONObject = JSONObject()) {
        if (!::logFile.isInitialized) return
        try {
            data.put("t", java.time.LocalDateTime.now().toString())
            data.put("type", type)
            synchronized(this) {
                logFile.appendText(data.toString() + "\n")
                logCount++
                if (logCount > LOG_MAX + 200) {
                    val keep = readLogLines().takeLast(LOG_MAX)
                    logFile.writeText(keep.joinToString("\n", postfix = "\n"))
                    logCount = keep.size
                }
            }
        } catch (e: Exception) {
        }
    }

    private fun jsonList(items: List<String>): JSONArray = JSONArray().also { a -> items.forEach { a.put(it) } }

    fun logExchange(
        message: String, hadImage: Boolean, request: String, raw: String,
        actions: List<Action>, applied: List<String>, error: String?,
    ) {
        val o = JSONObject()
            .put("model", ai.model)
            .put("message", message)
            .put("image", hadImage)
            .put("request", request)
            .put("raw_response", raw)
            .put("parsed_actions", jsonList(actions.map { it.toString() }))
            .put("applied", jsonList(applied))
        if (error != null) o.put("error", error)
        log("assistant_turn", o)
    }

    /** Human-readable list of what changed in a day. */
    private fun dayDiff(a: DayLog, b: DayLog): List<String> {
        val out = mutableListOf<String>()
        for (e in b.entries) if (a.entries.none { it === e }) out += "+ ${e.name} (B ${e.protein} g, ${e.kcal} kcal, skrobia ${e.starch} g)"
        for (e in a.entries) if (b.entries.none { it === e }) out += "- ${e.name}"
        if (a.waterMl != b.waterMl) out += "woda ${a.waterMl} -> ${b.waterMl} ml"
        if (a.extraVeg != b.extraVeg) out += "warzywa (ręcznie) ${a.extraVeg} -> ${b.extraVeg}"
        if (a.omega3 != b.omega3) out += "omega-3 ${a.omega3} -> ${b.omega3}"
        if (a.workout != b.workout) out += "trening ${a.workout} -> ${b.workout}"
        if (a.weightKg != b.weightKg) out += "waga ${a.weightKg} -> ${b.weightKg}"
        for (p in b.plan) if (a.plan.none { it.id == p.id }) out += "+ plan ${p.id} ${p.meal}: ${p.name} ${p.qty} ${p.unit}"
        for (p in a.plan) if (b.plan.none { it.id == p.id }) out += "- plan ${p.id} ${p.name}"
        for (p in b.plan) {
            val old = a.plan.firstOrNull { it.id == p.id } ?: continue
            if (old.done != p.done) out += "plan ${p.id} ${p.name}: ${if (p.done) "zrobione" else "do zrobienia"}"
        }
        return out
    }

    /** Full debug export: log + pantry + catalog + today + settings (API key never included). */
    fun exportLogFile(ctx: Context): java.io.File {
        val o = JSONObject()
        o.put("app", "Dieta 7 krokow")
        o.put("exported", java.time.LocalDateTime.now().toString())
        o.put(
            "settings", JSONObject().put("bodyKg", settings.bodyKg).put("protein", settings.proteinTarget)
                .put("kcal", settings.kcalTarget).put("veg", settings.vegTarget).put("starch", settings.starchLimit)
                .put("model", ai.model).put("host", ai.host)
        )
        o.put("pantry", JSONArray(prefs.getString("pantry", "[]") ?: "[]"))
        o.put("catalog", JSONArray(prefs.getString("catalog", "[]") ?: "[]"))
        o.put("shop", JSONArray(prefs.getString("shop", "[]") ?: "[]"))
        o.put("today", Assistant.context(day(today()), settings, pantry.toList(), "export", catalog.toList(), shop.toList()))
        val events = JSONArray()
        for (line in readLogLines()) {
            try {
                events.put(JSONObject(line))
            } catch (e: Exception) {
                events.put(line)
            }
        }
        o.put("events", events)
        val dir = java.io.File(ctx.cacheDir, "exports").also { it.mkdirs() }
        val f = java.io.File(dir, "dieta-log-${LocalDate.now()}.json")
        f.writeText(o.toString())
        return f
    }

    fun clearLog() {
        try {
            logFile.writeText("")
        } catch (e: Exception) {
        }
        logCount = 0
    }

    fun upsertPantry(item: PantryItem) {
        log("pantry_manual", JSONObject().put("item", item.toString()))
        val list = pantry.toMutableList()
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            list[idx] = item
        } else {
            list.add(item.copy(id = "p$nextPantryId"))
            nextPantryId++
        }
        setPantry(list)
        setCatalog(
            Assistant.upsertCatalog(
                catalog.toList(),
                CatalogItem(
                    item.name, item.unit, item.protein, item.kcal, item.carbs, item.fat,
                    item.starchy, item.veg, item.source, System.currentTimeMillis()
                )
            )
        )
    }

    fun removePantry(id: String) {
        log("pantry_remove", JSONObject().put("item", pantry.firstOrNull { it.id == id }?.toString() ?: id))
        setPantry(pantry.filter { it.id != id })
    }

    private fun readPantry(): List<PantryItem> {
        val raw = prefs.getString("pantry", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PantryItem(
                    o.optString("id"), o.optString("n"), o.optDouble("q", 0.0), o.optString("u", "g"),
                    o.optDouble("p", 0.0), o.optDouble("k", 0.0), o.optDouble("c", 0.0), o.optDouble("f", 0.0),
                    o.optBoolean("s", false), o.optBoolean("v", false), o.optString("src", "szacunek")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addChat(m: ChatMsg) {
        log(
            if (m.fromUser) "chat_user" else "chat_assistant",
            JSONObject().put("text", m.text).put("image", m.hadImage).put("applied", jsonList(m.applied)).put("status", m.status)
        )
        chat.add(m)
        while (chat.size > 60) chat.removeAt(0)
        val arr = JSONArray()
        for (c in chat) {
            arr.put(
                JSONObject().put("u", c.fromUser).put("t", c.text).put("at", c.atMs).put("img", c.hadImage).put("st", c.status)
                    .put("a", JSONArray().also { a -> c.applied.forEach { a.put(it) } })
            )
        }
        prefs.edit().putString("chat", arr.toString()).apply()
    }

    fun clearChat() {
        log("chat_clear")
        chat.clear()
        prefs.edit().putString("chat", "[]").apply()
    }

    private fun readChat(): List<ChatMsg> {
        val raw = prefs.getString("chat", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val a = o.optJSONArray("a") ?: JSONArray()
                ChatMsg(
                    o.optBoolean("u"), o.optString("t"), o.optLong("at"), o.optBoolean("img"),
                    (0 until a.length()).map { a.optString(it) },
                    o.optString("st", "")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun setPlanCount(id: String, n: Int) {
        log("shop_plan_count", JSONObject().put("meal", id).put("count", n))
        planCounts[id] = n.coerceIn(0, 5)
        val o = JSONObject()
        for ((k, v) in planCounts) o.put(k, v)
        prefs.edit().putString("planCounts", o.toString()).apply()
    }

    fun setShop(items: List<ShopItem>) {
        val before = shop.toList()
        val changes = mutableListOf<String>()
        for (i in items) {
            val old = before.firstOrNull { it.key == i.key && it.checked == i.checked }
            if (old == null) {
                val flip = before.firstOrNull { it.key == i.key }
                changes += if (flip != null) "${i.name}: ${if (i.checked) "kupione" else "do kupienia"}" else "+ ${i.name} ${Shopping.shopQty(i)}"
            } else if (old.qty != i.qty) {
                changes += "${i.name}: ${Shopping.shopQty(old)} -> ${Shopping.shopQty(i)}"
            }
        }
        for (o in before) if (items.none { it.key == o.key }) changes += "- ${o.name}"
        if (changes.isNotEmpty()) log("shop", JSONObject().put("changes", jsonList(changes)))
        shop.clear()
        shop.addAll(items)
        val arr = JSONArray()
        for (i in items) {
            arr.put(
                JSONObject().put("n", i.name).put("q", i.qty).put("u", i.unit)
                    .put("c", i.cat.name).put("x", i.checked)
            )
        }
        prefs.edit().putString("shop", arr.toString()).apply()
    }

    fun toggleShop(index: Int) {
        if (index !in shop.indices) return
        val list = shop.toMutableList()
        list[index] = list[index].copy(checked = !list[index].checked)
        setShop(list)
    }

    private fun readShop(): List<ShopItem> {
        val raw = prefs.getString("shop", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ShopItem(
                    name = o.optString("n"),
                    qty = o.optDouble("q", 0.0),
                    unit = o.optString("u", ""),
                    cat = try {
                        ShopCat.valueOf(o.optString("c", "OTHER"))
                    } catch (e: Exception) {
                        ShopCat.OTHER
                    },
                    checked = o.optBoolean("x", false),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveReview(text: String) {
        lastReview = text
        lastReviewDay = today()
        prefs.edit().putString("review", text).putLong("reviewDay", lastReviewDay).apply()
    }

    private fun readSettings(): Settings {
        val raw = prefs.getString("settings", null) ?: return Settings()
        return try {
            val o = JSONObject(raw)
            val d = Settings()
            Settings(
                bodyKg = o.optDouble("kg", d.bodyKg),
                proteinTarget = o.optInt("protein", d.proteinTarget),
                kcalTarget = o.optInt("kcal", d.kcalTarget),
                vegTarget = o.optInt("veg", d.vegTarget),
                starchLimit = o.optInt("starch", d.starchLimit),
                glassMl = o.optInt("glass", d.glassMl),
            )
        } catch (e: Exception) {
            Settings()
        }
    }

    private fun saveDays() {
        val arr = JSONArray()
        for (d in days.values) {
            if (!d.hasAnything && d.weightKg == null) continue
            val o = JSONObject()
            o.put("day", d.epochDay)
            o.put("water", d.waterMl)
            o.put("xveg", d.extraVeg)
            o.put("omega", d.omega3)
            o.put("workout", d.workout)
            if (d.weightKg != null) o.put("weight", d.weightKg)
            val ea = JSONArray()
            for (e in d.entries) {
                val eo = JSONObject()
                eo.put("n", e.name)
                eo.put("p", e.protein)
                eo.put("k", e.kcal)
                eo.put("s", e.starch)
                eo.put("v", e.veg)
                eo.put("f", e.fat)
                eo.put("t", e.atMs)
                if (e.pantryId != null) eo.put("pid", e.pantryId)
                if (e.qty > 0) eo.put("q", e.qty)
                ea.put(eo)
            }
            o.put("entries", ea)
            val pa = JSONArray()
            for (pl in d.plan) {
                val po = JSONObject()
                po.put("id", pl.id).put("m", pl.meal).put("n", pl.name).put("q", pl.qty).put("u", pl.unit)
                    .put("p", pl.protein).put("k", pl.kcal).put("s", pl.starch).put("v", pl.veg)
                    .put("f", pl.fat).put("d", pl.done)
                if (pl.pantryId != null) po.put("pid", pl.pantryId)
                pa.put(po)
            }
            o.put("plan", pa)
            arr.put(o)
        }
        prefs.edit().putString("days", arr.toString()).apply()
    }

    private fun readDays(): List<DayLog> {
        val raw = prefs.getString("days", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val ea = o.optJSONArray("entries") ?: JSONArray()
                DayLog(
                    epochDay = o.getLong("day"),
                    entries = (0 until ea.length()).map { j ->
                        val e = ea.getJSONObject(j)
                        Entry(
                            e.optString("n"), e.optInt("p"), e.optInt("k"), e.optInt("s"),
                            e.optInt("v"), e.optBoolean("f"), e.optLong("t"),
                            if (e.has("pid")) e.optString("pid") else null, e.optDouble("q", 0.0)
                        )
                    },
                    plan = (o.optJSONArray("plan") ?: JSONArray()).let { pa ->
                        (0 until pa.length()).map { j ->
                            val po = pa.getJSONObject(j)
                            PlanItem(
                                po.optString("id"), po.optString("m"), po.optString("n"),
                                if (po.has("pid")) po.optString("pid") else null,
                                po.optDouble("q", 0.0), po.optString("u", "g"),
                                po.optInt("p"), po.optInt("k"), po.optInt("s"), po.optInt("v"),
                                po.optBoolean("f"), po.optBoolean("d")
                            )
                        }
                    },
                    waterMl = o.optInt("water", 0),
                    extraVeg = o.optInt("xveg", 0),
                    omega3 = o.optBoolean("omega", false),
                    workout = o.optBoolean("workout", false),
                    weightKg = if (o.has("weight")) o.getDouble("weight") else null,
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun exportCsv(): String {
        val s = settings
        val sb = StringBuilder("data;kroki;bialko_g;kcal;skrobia_g;warzywa;woda_ml;omega3;trening;waga_kg\n")
        for (d in days.values.sortedBy { it.epochDay }) {
            sb.append(LocalDate.ofEpochDay(d.epochDay)).append(';')
                .append(Rules.score(d, s)).append(';')
                .append(d.protein).append(';').append(d.kcal).append(';').append(d.starch).append(';')
                .append(d.veg).append(';').append(d.waterMl).append(';')
                .append(if (d.omega3) 1 else 0).append(';').append(if (d.workout) 1 else 0).append(';')
                .append(d.weightKg?.toString() ?: "").append('\n')
        }
        return sb.toString()
    }
}
