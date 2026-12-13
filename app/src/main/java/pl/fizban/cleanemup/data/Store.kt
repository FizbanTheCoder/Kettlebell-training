package pl.fizban.cleanemup.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class Settings(
    val kgPerBell: Int = 16,
    val prepSec: Int = 10,
    val autoStart: Boolean = true,
    val sound: Boolean = true,
    val vibrate: Boolean = true,
)

data class WorkoutLog(
    val week: Int,
    val day: Int,
    val dateMs: Long,
    val kg: Int,
    val ratio: Double,
    val works: List<Long>,
    val rests: List<Long>,
    val totalMs: Long,
) {
    val key: String get() = "W${week}D$day"
    val avgWorkMs: Long get() = if (works.isEmpty()) 0L else works.sum() / works.size
}

object Store {
    private lateinit var prefs: SharedPreferences

    var settings by mutableStateOf(Settings())
        private set
    val history = mutableStateListOf<WorkoutLog>()

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("cleanemup", Context.MODE_PRIVATE)
        settings = readSettings()
        history.clear()
        history.addAll(readHistory())
    }

    fun update(s: Settings) {
        settings = s
        val o = JSONObject()
        o.put("kg", s.kgPerBell)
        o.put("prep", s.prepSec)
        o.put("auto", s.autoStart)
        o.put("sound", s.sound)
        o.put("vib", s.vibrate)
        prefs.edit().putString("settings", o.toString()).apply()
    }

    private fun readSettings(): Settings {
        val raw = prefs.getString("settings", null) ?: return Settings()
        return try {
            val o = JSONObject(raw)
            Settings(
                kgPerBell = o.optInt("kg", 16),
                prepSec = o.optInt("prep", 10),
                autoStart = o.optBoolean("auto", true),
                sound = o.optBoolean("sound", true),
                vibrate = o.optBoolean("vib", true),
            )
        } catch (e: Exception) {
            Settings()
        }
    }

    fun add(log: WorkoutLog) {
        history.add(log)
        saveHistory()
    }

    fun remove(log: WorkoutLog) {
        history.remove(log)
        saveHistory()
    }

    fun isDone(id: SessionId): Boolean = history.any { it.week == id.week && it.day == id.day }

    fun nextSession(): SessionId =
        Program.sessions.firstOrNull { !isDone(it) } ?: Program.sessions.last()

    /** Most recent earlier log of the same day type (Day 1/2/3), for comparison. */
    fun previousSameDay(day: Int, beforeIndex: Int): WorkoutLog? =
        history.filter { it.day == day && SessionId(it.week, it.day).index < beforeIndex }
            .maxByOrNull { SessionId(it.week, it.day).index * 1_000_000_000_000L + it.dateMs / 1000 }

    private fun saveHistory() {
        val arr = JSONArray()
        for (h in history) {
            val o = JSONObject()
            o.put("w", h.week)
            o.put("d", h.day)
            o.put("date", h.dateMs)
            o.put("kg", h.kg)
            o.put("ratio", h.ratio)
            o.put("total", h.totalMs)
            o.put("works", JSONArray().also { a -> h.works.forEach { a.put(it) } })
            o.put("rests", JSONArray().also { a -> h.rests.forEach { a.put(it) } })
            arr.put(o)
        }
        prefs.edit().putString("history", arr.toString()).apply()
    }

    private fun readHistory(): List<WorkoutLog> {
        val raw = prefs.getString("history", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val w = o.getJSONArray("works")
                val r = o.getJSONArray("rests")
                WorkoutLog(
                    week = o.getInt("w"),
                    day = o.getInt("d"),
                    dateMs = o.getLong("date"),
                    kg = o.optInt("kg", 0),
                    ratio = o.optDouble("ratio", 2.0),
                    works = (0 until w.length()).map { w.getLong(it) },
                    rests = (0 until r.length()).map { r.getLong(it) },
                    totalMs = o.optLong("total", 0L),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun exportCsv(): String {
        val sb = StringBuilder("tydzien;dzien;data;kg_na_odwaznik;proporcja;serie_s;przerwy_s;razem_s\n")
        val df = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
        for (h in history.sortedBy { it.dateMs }) {
            sb.append(h.week).append(';').append(h.day).append(';')
                .append(df.format(java.util.Date(h.dateMs))).append(';')
                .append(h.kg).append(';').append(Program.ratioLabel(h.ratio)).append(';')
                .append(h.works.joinToString(" ") { (it / 1000).toString() }).append(';')
                .append(h.rests.joinToString(" ") { (it / 1000).toString() }).append(';')
                .append(h.totalMs / 1000).append('\n')
        }
        return sb.toString()
    }
}
