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

    fun today(): Long = LocalDate.now().toEpochDay()

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("dieta7", Context.MODE_PRIVATE)
        settings = readSettings()
        ai = readAi()
        lastReview = prefs.getString("review", "") ?: ""
        lastReviewDay = prefs.getLong("reviewDay", 0L)
        shop.clear()
        shop.addAll(readShop())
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
        days[epochDay] = change(day(epochDay))
        saveDays()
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

    fun setPlanCount(id: String, n: Int) {
        planCounts[id] = n.coerceIn(0, 5)
        val o = JSONObject()
        for ((k, v) in planCounts) o.put(k, v)
        prefs.edit().putString("planCounts", o.toString()).apply()
    }

    fun setShop(items: List<ShopItem>) {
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
                ea.put(eo)
            }
            o.put("entries", ea)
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
                            e.optInt("v"), e.optBoolean("f"), e.optLong("t")
                        )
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
