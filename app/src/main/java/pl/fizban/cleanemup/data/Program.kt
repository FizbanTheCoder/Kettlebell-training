package pl.fizban.cleanemup.data

/** One exercise in the complex (always done with two kettlebells, 6 reps). */
data class Exercise(val pl: String, val en: String, val reps: Int = 6)

data class WeekSpec(val week: Int, val sets: Int, val restRatio: Double)

data class SessionId(val week: Int, val day: Int) {
    val key: String get() = "W${week}D$day"
    val index: Int get() = (week - 1) * 3 + (day - 1)
}

/**
 * "Clean 'Em Up" 2.0 – double kettlebell complex, weight = press 10RM.
 * One set = the whole day's chain done back to back, 6 reps each.
 * Rest after a set = time of that set × ratio for the week.
 */
object Program {
    val CLEAN = Exercise("Zarzut", "Clean")
    val PRESS = Exercise("Wyciskanie", "Press")
    val SNATCH = Exercise("Rwanie", "Snatch")
    val FRONT_SQUAT = Exercise("Przysiad przedni", "Front Squat")
    val JERK = Exercise("Podrzut", "Jerk")
    val SWING = Exercise("Swing", "Swing")
    val ROW = Exercise("Wiosłowanie", "Row")

    val days: List<List<Exercise>> = listOf(
        listOf(CLEAN, PRESS, SNATCH, FRONT_SQUAT),
        listOf(CLEAN, SNATCH, JERK, FRONT_SQUAT, SWING),
        listOf(CLEAN, FRONT_SQUAT, SNATCH, PRESS, SWING, ROW),
    )

    val weeks: List<WeekSpec> = (1..9).map { w ->
        val ratio = when {
            w <= 3 -> 2.0
            w <= 6 -> 1.5
            else -> 1.0
        }
        WeekSpec(w, 3 + (w - 1) % 3, ratio)
    }

    val sessions: List<SessionId> = weeks.flatMap { w -> (1..3).map { d -> SessionId(w.week, d) } }

    fun exercises(day: Int): List<Exercise> = days[day - 1]
    fun week(week: Int): WeekSpec = weeks[week - 1]

    fun ratioNumber(r: Double): String =
        if (r % 1.0 == 0.0) r.toInt().toString() else r.toString().replace('.', ',')

    fun ratioLabel(r: Double): String = "1:" + ratioNumber(r)
}

/** Time formatting helpers. */
object Fmt {
    fun mmss(ms: Long): String {
        val s = (if (ms < 0) 0 else ms) / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    /** Countdown display: rounds up so "0:01" is shown until the very end. */
    fun countdown(ms: Long): String {
        val s = if (ms <= 0) 0 else (ms + 999) / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    fun mmssTenths(ms: Long): String {
        val t = (if (ms < 0) 0 else ms) / 100
        val s = t / 10
        return "%d:%02d.%d".format(s / 60, s % 60, t % 10)
    }
}
