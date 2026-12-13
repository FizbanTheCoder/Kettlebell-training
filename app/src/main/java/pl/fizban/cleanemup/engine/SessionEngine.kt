package pl.fizban.cleanemup.engine

enum class Phase { READY, PREP, WORK, REST, DONE }

/** Sound/vibration cues emitted by the engine. */
enum class Cue { TICK, WARN, GO, REST, READY, FINISH }

/**
 * Timer for a session with a work:rest ratio.
 * WORK counts up until the user ends the set; REST is then a countdown of
 * (set time × ratio). All times are SystemClock.elapsedRealtime() millis,
 * so the clock stays correct even if the UI was paused.
 */
class SessionEngine(
    val totalSets: Int,
    val restRatio: Double,
    private val prepMs: Long,
    private val autoStart: Boolean,
) {
    var phase: Phase = Phase.READY
        private set
    /** 1-based number of the set being done (or next to do). */
    var currentSet: Int = 1
        private set
    var phaseStart: Long = 0L
        private set
    var phaseEnd: Long = 0L
        private set
    var sessionStart: Long = 0L
        private set
    var sessionEnd: Long = 0L
        private set

    /** Duration of each finished set. */
    val works: MutableList<Long> = mutableListOf()
    /** Rest actually taken after set i (filled when the next set starts). */
    val rests: MutableList<Long> = mutableListOf()

    private var restStartedAt = 0L
    private var lastCueSecond = -1L
    val started: Boolean get() = sessionStart != 0L

    fun start(now: Long): List<Cue> {
        if (phase != Phase.READY) return emptyList()
        if (!started) {
            sessionStart = now
            if (prepMs > 0) {
                phase = Phase.PREP
                phaseStart = now
                phaseEnd = now + prepMs
                lastCueSecond = -1L
                return emptyList()
            }
        }
        beginWork(now)
        return listOf(Cue.GO)
    }

    private fun beginWork(at: Long) {
        if (works.size > rests.size) rests.add(at - restStartedAt)
        phase = Phase.WORK
        phaseStart = at
        phaseEnd = 0L
    }

    fun tick(now: Long): List<Cue> {
        if (phase != Phase.PREP && phase != Phase.REST) return emptyList()
        val remaining = phaseEnd - now
        if (remaining <= 0) {
            if (phase == Phase.PREP || autoStart) {
                beginWork(phaseEnd)
                return listOf(Cue.GO)
            }
            phase = Phase.READY
            return listOf(Cue.READY)
        }
        val secLeft = (remaining + 999) / 1000
        if (secLeft == lastCueSecond) return emptyList()
        lastCueSecond = secLeft
        return when {
            secLeft <= 3 -> listOf(Cue.TICK)
            secLeft == 10L && phase == Phase.REST && plannedRestMs() > 15_000 -> listOf(Cue.WARN)
            else -> emptyList()
        }
    }

    fun finishSet(now: Long): List<Cue> {
        if (phase != Phase.WORK) return emptyList()
        val work = now - phaseStart
        works.add(work)
        restStartedAt = now
        if (works.size >= totalSets) {
            phase = Phase.DONE
            sessionEnd = now
            return listOf(Cue.FINISH)
        }
        currentSet = works.size + 1
        phase = Phase.REST
        phaseStart = now
        phaseEnd = now + (work * restRatio).toLong()
        lastCueSecond = -1L
        return listOf(Cue.REST)
    }

    fun skipRest(now: Long): List<Cue> {
        if (phase != Phase.REST && phase != Phase.PREP) return emptyList()
        beginWork(now)
        return listOf(Cue.GO)
    }

    /** Undo an accidental "end of set": the set continues from its original start. */
    fun undoFinish(): Boolean {
        if (phase != Phase.REST && phase != Phase.DONE && phase != Phase.READY) return false
        if (works.isEmpty() || works.size != rests.size + 1) return false
        val last = works.removeAt(works.lastIndex)
        phase = Phase.WORK
        currentSet = works.size + 1
        phaseStart = restStartedAt - last
        phaseEnd = 0L
        sessionEnd = 0L
        return true
    }

    fun plannedRestMs(): Long = if (phase == Phase.REST) phaseEnd - phaseStart else 0L
    fun remainingMs(now: Long): Long = phaseEnd - now
    fun elapsedMs(now: Long): Long = now - phaseStart
    /** Rest already taken while waiting in READY after the countdown ended. */
    fun restSoFarMs(now: Long): Long = now - restStartedAt
    fun totalMs(now: Long): Long = when {
        !started -> 0L
        phase == Phase.DONE -> sessionEnd - sessionStart
        else -> now - sessionStart
    }
    fun lastWorkMs(): Long = if (works.isEmpty()) 0L else works[works.lastIndex]
}
