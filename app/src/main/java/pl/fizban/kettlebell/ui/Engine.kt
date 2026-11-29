package pl.fizban.kettlebell.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import pl.fizban.kettlebell.data.Exercise
import pl.fizban.kettlebell.data.Session
import pl.fizban.kettlebell.data.SetEntry
import pl.fizban.kettlebell.data.Store
import pl.fizban.kettlebell.data.WorkoutLog

/** Beeps + vibration. */
object Feedback {
    private var tone: ToneGenerator? = null

    fun signal(ctx: Context, long: Boolean) {
        try {
            if (tone == null) tone = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            tone?.startTone(
                if (long) ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD else ToneGenerator.TONE_PROP_BEEP2,
                if (long) 900 else 300
            )
        } catch (e: Exception) {
        }
        try {
            val vib: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
                ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vib?.vibrate(VibrationEffect.createOneShot(if (long) 800 else 250, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) {
        }
    }
}

/** Global clock updated by the root composable. */
object Ticker {
    var now by mutableLongStateOf(SystemClock.elapsedRealtime())
        private set

    fun tick(ctx: Context) {
        now = SystemClock.elapsedRealtime()
        Workout.check(ctx, now)
        Interval.check(ctx, now)
    }
}

/** State of the currently running workout session (survives tab switches). */
object Workout {
    var session by mutableStateOf<Session?>(null)
        private set
    var epochDay by mutableLongStateOf(0L)
        private set
    var meta by mutableStateOf("")
        private set
    var running by mutableStateOf(false)
        private set
    private var accumulated by mutableLongStateOf(0L)
    private var startedAt by mutableLongStateOf(0L)
    var lastSetAt by mutableLongStateOf(0L)
        private set
    val sets = mutableStateListOf<SetEntry>()
    var adjust by mutableIntStateOf(0)

    private var warned = false
    private var ended = false
    private var restBeeped = false

    val active: Boolean get() = session != null

    fun start(s: Session, day: Long, metaText: String) {
        session = s
        epochDay = day
        meta = metaText
        sets.clear()
        accumulated = 0L
        lastSetAt = 0L
        adjust = 0
        warned = false; ended = false; restBeeped = true
        startedAt = SystemClock.elapsedRealtime()
        running = true
    }

    fun elapsed(now: Long): Long = accumulated + if (running) now - startedAt else 0L

    fun toggle(now: Long) {
        if (running) {
            accumulated += now - startedAt
            running = false
        } else {
            startedAt = now
            running = true
        }
    }

    fun current(fsOption: Int): Pair<Exercise, Int>? = session?.step(sets.size, fsOption)

    fun completeSet(now: Long) {
        val s = session ?: return
        val (ex, planned) = s.step(sets.size, Store.settings.fsOption)
        val kg = Store.settings.load(ex.load)
        sets.add(SetEntry(ex.name, (planned + adjust).coerceAtLeast(0), kg, if (ex.pair) 2 else 1))
        adjust = 0
        lastSetAt = elapsed(now)
        restBeeped = false
        if (!running) toggle(now)
    }

    fun undo(now: Long) {
        if (sets.isNotEmpty()) sets.removeAt(sets.lastIndex)
        lastSetAt = if (sets.isEmpty()) 0L else elapsed(now)
    }

    fun finish(now: Long, rpe: Int, note: String) {
        val s = session ?: return
        val dur = (elapsed(now) / 1000).toInt()
        Store.addWorkout(
            WorkoutLog(
                id = System.currentTimeMillis(),
                epochDay = epochDay,
                title = s.title,
                meta = meta,
                durationSec = dur,
                sets = sets.toList(),
                rpe = rpe,
                note = note
            )
        )
        discard()
    }

    fun discard() {
        session = null
        running = false
        sets.clear()
        accumulated = 0L
    }

    fun check(ctx: Context, now: Long) {
        val s = session ?: return
        if (!running) return
        val el = elapsed(now)
        val remaining = s.minutes * 60_000L - el
        if (!warned && remaining in 1..60_000L) {
            warned = true
            Feedback.signal(ctx, false)
        }
        if (!ended && remaining <= 0L) {
            ended = true
            Feedback.signal(ctx, true)
        }
        val beep = Store.settings.restBeepSec
        if (beep > 0 && sets.isNotEmpty() && !restBeeped && el - lastSetAt >= beep * 1000L) {
            restBeeped = true
            Feedback.signal(ctx, false)
        }
    }
}

/** Generic interval timer: warm-up, contrast shower, cool-down. */
object Interval {
    var name by mutableStateOf("")
        private set
    var phases by mutableStateOf(listOf<Pair<String, Int>>())
        private set
    var running by mutableStateOf(false)
        private set
    var active by mutableStateOf(false)
        private set
    private var accumulated by mutableLongStateOf(0L)
    private var startedAt by mutableLongStateOf(0L)
    private var lastPhase = -1

    val total: Long get() = phases.sumOf { it.second } * 1000L

    fun start(n: String, p: List<Pair<String, Int>>) {
        name = n; phases = p
        accumulated = 0L
        startedAt = SystemClock.elapsedRealtime()
        lastPhase = 0
        running = true; active = true
    }

    fun elapsed(now: Long): Long = accumulated + if (running) now - startedAt else 0L

    fun toggle(now: Long) {
        if (running) {
            accumulated += now - startedAt; running = false
        } else {
            startedAt = now; running = true
        }
    }

    fun stop() {
        running = false; active = false
    }

    /** index of current phase and ms remaining in it; index == phases.size means finished */
    fun position(now: Long): Pair<Int, Long> {
        var t = elapsed(now)
        phases.forEachIndexed { i, (_, sec) ->
            val len = sec * 1000L
            if (t < len) return i to (len - t)
            t -= len
        }
        return phases.size to 0L
    }

    fun check(ctx: Context, now: Long) {
        if (!active || !running) return
        val (idx, _) = position(now)
        if (idx != lastPhase) {
            lastPhase = idx
            if (idx >= phases.size) {
                running = false
                Feedback.signal(ctx, true)
            } else {
                Feedback.signal(ctx, false)
            }
        }
    }

    val warmUp = listOf(
        "Pozycja dziecka – 10 głębokich oddechów w brzuch" to 60,
        "Dead bug – naprzemiennie, kontrolowanie" to 60,
        "Rozciąganie zginaczy bioder – 30 s na stronę" to 60,
        "The Pump – pies z głową w dół / w górę" to 60,
        "Cross crawl – marsz w miejscu łokieć do kolana" to 60
    )

    val contrastShower: List<Pair<String, Int>> = buildList {
        repeat(7) {
            add("ZIMNA woda ❄️" to 30)
            add("CIEPŁA woda 🔥" to 60)
        }
    }

    val kbeRecovery = listOf(
        "Rozluźnienie: leżenie z nogami w górze + głęboki oddech / roller" to 600
    ) + contrastShower

    val coolDown = listOf(
        "Oddychanie przeponowe – nos, język na podniebieniu" to 300,
        "Rozciąganie: biodra, pośladki, dwugłowe, najszersze, barki, triceps" to 300
    )
}
