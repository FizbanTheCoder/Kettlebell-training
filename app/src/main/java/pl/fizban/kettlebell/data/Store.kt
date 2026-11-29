package pl.fizban.kettlebell.data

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

data class Settings(
    val startEpochDay: Long? = null,
    val press5: Double = 12.0,
    val clean10: Double = 12.0,
    val cp10: Double = 12.0,
    val cp5: Double = 14.0,
    val snatch10: Double = 12.0,
    /** 0 = A (jak C+P), 1 = B (+1 powt.), 2 = C (x2) */
    val fsOption: Int = 0,
    val fasting: Boolean = true,
    val heightCm: Int = 0,
    val goalKg: Double = 0.0,
    val restBeepSec: Int = 0
) {
    fun load(k: LoadKey): Double = when (k) {
        LoadKey.PRESS_5RM -> press5
        LoadKey.CLEAN_10RM -> clean10
        LoadKey.CP_10RM -> cp10
        LoadKey.CP_5RM -> cp5
        LoadKey.SNATCH_10RM -> snatch10
        LoadKey.NONE -> 0.0
    }

    fun withLoad(k: LoadKey, v: Double): Settings = when (k) {
        LoadKey.PRESS_5RM -> copy(press5 = v)
        LoadKey.CLEAN_10RM -> copy(clean10 = v)
        LoadKey.CP_10RM -> copy(cp10 = v)
        LoadKey.CP_5RM -> copy(cp5 = v)
        LoadKey.SNATCH_10RM -> copy(snatch10 = v)
        LoadKey.NONE -> this
    }
}

data class SetEntry(val ex: String, val reps: Int, val kg: Double, val bells: Int = 2)

data class WorkoutLog(
    val id: Long,
    val epochDay: Long,
    val title: String,
    val meta: String,
    val durationSec: Int,
    val sets: List<SetEntry>,
    val rpe: Int,
    val note: String
) {
    val totalReps: Int get() = sets.sumOf { it.reps }
    val tonnage: Double get() = sets.sumOf { it.reps * it.kg * it.bells }
}

data class WeightEntry(val epochDay: Long, val kg: Double, val waistCm: Double)

data class MealDay(
    /** bitmask per meal: 1 = białko, 2 = skrobia, 4 = warzywa */
    val meals: List<Int> = List(6) { 0 },
    val water: Int = 0,
    val fastOk: Boolean = false
)

object Store {
    private lateinit var prefs: SharedPreferences
    private var initialized = false

    var settings by mutableStateOf(Settings())
        private set
    val workouts = mutableStateListOf<WorkoutLog>()
    val weights = mutableStateListOf<WeightEntry>()
    val meals = mutableStateMapOf<Long, MealDay>()
    val shopping = mutableStateMapOf<String, Boolean>()

    fun today(): Long = LocalDate.now().toEpochDay()

    fun init(ctx: Context) {
        if (initialized) return
        prefs = ctx.getSharedPreferences("kbplan", Context.MODE_PRIVATE)
        settings = readSettings()
        workouts.clear(); workouts.addAll(readWorkouts())
        weights.clear(); weights.addAll(readWeights())
        meals.clear(); meals.putAll(readMeals())
        shopping.clear(); shopping.putAll(readShopping())
        initialized = true
    }

    // ------------------------------------------------------------ settings
    private fun d(key: String, def: Double): Double = prefs.getString(key, null)?.toDoubleOrNull() ?: def

    private fun readSettings(): Settings {
        val def = Settings()
        return Settings(
            startEpochDay = if (prefs.contains("start")) prefs.getLong("start", 0L) else null,
            press5 = d("press5", def.press5),
            clean10 = d("clean10", def.clean10),
            cp10 = d("cp10", def.cp10),
            cp5 = d("cp5", def.cp5),
            snatch10 = d("snatch10", def.snatch10),
            fsOption = prefs.getInt("fsOption", 0),
            fasting = prefs.getBoolean("fasting", true),
            heightCm = prefs.getInt("height", 0),
            goalKg = d("goal", 0.0),
            restBeepSec = prefs.getInt("restBeep", 0)
        )
    }

    fun updateSettings(s: Settings) {
        settings = s
        prefs.edit().apply {
            if (s.startEpochDay != null) putLong("start", s.startEpochDay) else remove("start")
            putString("press5", s.press5.toString())
            putString("clean10", s.clean10.toString())
            putString("cp10", s.cp10.toString())
            putString("cp5", s.cp5.toString())
            putString("snatch10", s.snatch10.toString())
            putInt("fsOption", s.fsOption)
            putBoolean("fasting", s.fasting)
            putInt("height", s.heightCm)
            putString("goal", s.goalKg.toString())
            putInt("restBeep", s.restBeepSec)
        }.apply()
    }

    // ------------------------------------------------------------ workouts
    private fun readWorkouts(): List<WorkoutLog> {
        val raw = prefs.getString("workouts", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val setsArr = o.optJSONArray("sets") ?: JSONArray()
                WorkoutLog(
                    id = o.getLong("id"),
                    epochDay = o.getLong("day"),
                    title = o.optString("title"),
                    meta = o.optString("meta"),
                    durationSec = o.optInt("dur"),
                    sets = (0 until setsArr.length()).map { j ->
                        val so = setsArr.getJSONObject(j)
                        SetEntry(so.optString("ex"), so.optInt("r"), so.optDouble("kg", 0.0), so.optInt("b", 2))
                    },
                    rpe = o.optInt("rpe"),
                    note = o.optString("note")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun persistWorkouts() {
        val arr = JSONArray()
        workouts.forEach { w ->
            val sets = JSONArray()
            w.sets.forEach { s ->
                sets.put(JSONObject().apply {
                    put("ex", s.ex); put("r", s.reps); put("kg", s.kg); put("b", s.bells)
                })
            }
            arr.put(JSONObject().apply {
                put("id", w.id); put("day", w.epochDay); put("title", w.title); put("meta", w.meta)
                put("dur", w.durationSec); put("rpe", w.rpe); put("note", w.note); put("sets", sets)
            })
        }
        prefs.edit().putString("workouts", arr.toString()).apply()
    }

    fun addWorkout(w: WorkoutLog) {
        workouts.add(w)
        persistWorkouts()
    }

    fun deleteWorkout(id: Long) {
        workouts.removeAll { it.id == id }
        persistWorkouts()
    }

    fun workoutsOn(epochDay: Long): List<WorkoutLog> = workouts.filter { it.epochDay == epochDay }

    // ------------------------------------------------------------ weights
    private fun readWeights(): List<WeightEntry> {
        val raw = prefs.getString("weights", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WeightEntry(o.getLong("day"), o.getDouble("kg"), o.optDouble("waist", 0.0))
            }.sortedBy { it.epochDay }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun persistWeights() {
        val arr = JSONArray()
        weights.forEach { w ->
            arr.put(JSONObject().apply { put("day", w.epochDay); put("kg", w.kg); put("waist", w.waistCm) })
        }
        prefs.edit().putString("weights", arr.toString()).apply()
    }

    fun setWeight(e: WeightEntry) {
        weights.removeAll { it.epochDay == e.epochDay }
        weights.add(e)
        weights.sortBy { it.epochDay }
        persistWeights()
    }

    fun deleteWeight(epochDay: Long) {
        weights.removeAll { it.epochDay == epochDay }
        persistWeights()
    }

    // ------------------------------------------------------------ meals
    private fun readMeals(): Map<Long, MealDay> {
        val raw = prefs.getString("meals", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            val out = mutableMapOf<Long, MealDay>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val m = o.getJSONObject(k)
                val ma = m.optJSONArray("m") ?: JSONArray()
                val list = MutableList(6) { 0 }
                for (i in 0 until minOf(6, ma.length())) list[i] = ma.optInt(i)
                out[k.toLong()] = MealDay(list, m.optInt("w"), m.optBoolean("f"))
            }
            out
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun persistMeals() {
        val o = JSONObject()
        meals.forEach { (day, md) ->
            o.put(day.toString(), JSONObject().apply {
                put("m", JSONArray(md.meals)); put("w", md.water); put("f", md.fastOk)
            })
        }
        prefs.edit().putString("meals", o.toString()).apply()
    }

    fun meal(day: Long): MealDay = meals[day] ?: MealDay()

    fun setMeal(day: Long, md: MealDay) {
        meals[day] = md
        persistMeals()
    }

    // ------------------------------------------------------------ shopping
    private fun readShopping(): Map<String, Boolean> {
        val raw = prefs.getString("shopping", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            val out = mutableMapOf<String, Boolean>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next(); out[k] = o.optBoolean(k)
            }
            out
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun setShopping(item: String, checked: Boolean) {
        shopping[item] = checked
        val o = JSONObject()
        shopping.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("shopping", o.toString()).apply()
    }

    fun clearShopping() {
        shopping.clear()
        prefs.edit().remove("shopping").apply()
    }

    // ------------------------------------------------------------ misc
    fun resetAll() {
        prefs.edit().clear().apply()
        settings = Settings()
        workouts.clear(); weights.clear(); meals.clear(); shopping.clear()
    }

    fun exportCsv(): String = buildString {
        appendLine("TRENINGI")
        appendLine("data;trening;etap;czas_min;serie;powtorzenia;RPE;notatka")
        workouts.sortedBy { it.epochDay }.forEach { w ->
            appendLine(
                listOf(
                    LocalDate.ofEpochDay(w.epochDay), w.title, w.meta, w.durationSec / 60, w.sets.size, w.totalReps, w.rpe,
                    w.note.replace(";", ",").replace("\n", " ")
                ).joinToString(";")
            )
        }
        appendLine()
        appendLine("SERIE")
        appendLine("data;cwiczenie;powtorzenia;kg")
        workouts.sortedBy { it.epochDay }.forEach { w ->
            w.sets.forEach { s -> appendLine("${LocalDate.ofEpochDay(w.epochDay)};${s.ex};${s.reps};${s.kg}") }
        }
        appendLine()
        appendLine("WAGA")
        appendLine("data;kg;talia_cm")
        weights.forEach { appendLine("${LocalDate.ofEpochDay(it.epochDay)};${it.kg};${it.waistCm}") }
    }
}
