package pl.fizban.kettlebell.data

import java.time.LocalDate

/** Which rep-max load a given exercise uses. Value (kg per bell) is kept in Settings. */
enum class LoadKey(val label: String, val short: String) {
    PRESS_5RM("5RM – wyciskanie żołnierskie 2 KB (KBE, sesja A)", "5RM wyciskanie"),
    CLEAN_10RM("10RM – zarzut 2 KB (KBE, sesja B)", "10RM zarzut"),
    CP_10RM("10RM – zarzut + wyciskanie (Giant X)", "10RM C+P"),
    CP_5RM("5RM – zarzut + wyciskanie 2 KB (Maximorum)", "5RM C+P"),
    SNATCH_10RM("10RM – rwanie 1 KB (Maximorum)", "10RM rwanie"),
    NONE("bez obciążenia", "")
}

data class Exercise(
    val name: String,
    val load: LoadKey,
    val pair: Boolean = true,
    val frontSquat: Boolean = false
)

data class Session(
    /** 1–2 letter code shown in calendar */
    val code: String,
    val title: String,
    val intensity: String,
    val exercises: List<Exercise>,
    /** Rep "ladder" – sets cycle through these values, alternating exercises. */
    val reps: List<Int>,
    val scheme: String,
    val minutes: Int,
    val notes: List<String> = emptyList(),
    val isTest: Boolean = false,
    val recoveryMinutes: Int = 0
) {
    fun repsFor(ex: Exercise, base: Int, fsOption: Int): Int =
        if (ex.frontSquat) when (fsOption) {
            1 -> base + 1
            2 -> base * 2
            else -> base
        } else base

    /** Exercise and planned reps of the n-th set (0-based). */
    fun step(n: Int, fsOption: Int): Pair<Exercise, Int> {
        val exCount = exercises.size.coerceAtLeast(1)
        val ex = exercises[n % exCount]
        val base = if (reps.isEmpty()) 5 else reps[(n / exCount) % reps.size]
        return ex to repsFor(ex, base, fsOption)
    }
}

enum class StageKind { TEST, KBE, GIANT, MAX }

data class Stage(
    val index: Int,
    val cycle: Int,
    val kind: StageKind,
    val variant: Int,
    val title: String,
    val weeks: Int,
    val startDay: Int
) {
    val endDay: Int get() = startDay + weeks * 7
    val shortTitle: String
        get() = when (kind) {
            StageKind.TEST -> "Test RM"
            StageKind.KBE -> "Burn EXTREME"
            StageKind.GIANT -> "Giant X$variant"
            StageKind.MAX -> "Maximorum"
        }
}

data class DayPlan(
    val date: LocalDate,
    val dayIndex: Int,
    val stage: Stage,
    val week: Int,
    val day: Int,
    val session: Session?,
    val restTitle: String,
    val restTips: List<String>,
    val rpe: String,
    val diet: DietDay
) {
    val label: String get() = "Cykl ${stage.cycle}/${Plan.CYCLES} · ${stage.shortTitle} · tydz. $week/${stage.weeks} · dzień $day"
}

object Plan {
    const val CYCLES = 3

    val stages: List<Stage> = run {
        val list = mutableListOf<Stage>()
        var offset = 0
        var i = 0
        fun push(cycle: Int, kind: StageKind, variant: Int, title: String, weeks: Int) {
            list.add(Stage(i++, cycle, kind, variant, title, weeks, offset))
            offset += weeks * 7
        }
        for (c in 1..CYCLES) {
            push(c, StageKind.TEST, 0, "Tydzień testowy + regeneracja", 1)
            push(c, StageKind.KBE, 0, "Kettlebell Burn EXTREME!", 4)
            push(c, StageKind.TEST, 0, "Tydzień testowy + regeneracja", 1)
            push(c, StageKind.GIANT, c, "The Giant X$c", 8)
            push(c, StageKind.TEST, 0, "Tydzień testowy + regeneracja", 1)
            push(c, StageKind.MAX, 0, "Kettlebell MAXIMORUM", 12)
        }
        list
    }

    val totalDays: Int get() = stages.last().endDay

    fun stageAt(idx: Int): Stage? = stages.firstOrNull { idx >= it.startDay && idx < it.endDay }

    fun dayIndex(s: Settings, date: LocalDate): Int? {
        val start = s.startEpochDay ?: return null
        return (date.toEpochDay() - start).toInt()
    }

    fun dateOf(s: Settings, idx: Int): LocalDate? = s.startEpochDay?.let { LocalDate.ofEpochDay(it + idx) }

    fun dayPlan(s: Settings, date: LocalDate): DayPlan? {
        val idx = dayIndex(s, date) ?: return null
        if (idx < 0 || idx >= totalDays) return null
        val st = stageAt(idx) ?: return null
        val local = idx - st.startDay
        val week = local / 7 + 1
        val day = local % 7 + 1
        val session = when (st.kind) {
            StageKind.TEST -> testSession(st, day)
            StageKind.KBE -> kbe(week, day)
            StageKind.GIANT -> giant(st.variant, week, day)
            StageKind.MAX -> maximorum(week, day)
        }
        val rpe = when (st.kind) {
            StageKind.KBE -> listOf("7–7,5", "8–8,5", "9", "10")[week - 1]
            StageKind.MAX -> listOf("7", "7,5", "7,5–8", "8", "8,5", "9")[(week - 1) % 6]
            StageKind.GIANT -> session?.intensity?.let {
                when (it) { "Ciężki" -> "8–9"; "Lekki" -> "6–7"; else -> "7–8" }
            } ?: "-"
            StageKind.TEST -> if (session?.isTest == true) "test" else "5–6"
        }
        val diet = Diet.forDay(st, local, day, session != null, s.fasting)
        val (restTitle, tips) = restInfo(st.kind)
        return DayPlan(date, idx, st, week, day, session, restTitle, tips, rpe, diet)
    }

    private fun restInfo(kind: StageKind): Pair<String, List<String>> = when (kind) {
        StageKind.KBE -> "Dzień wolny" to listOf(
            "Odpoczynek – program KBE trenuje 6 dni w tygodniu, ten dzień jest na regenerację.",
            "Spacer 30–45 min w spokojnym tempie.",
            "Sen 7–8 h."
        )
        StageKind.GIANT -> "Dzień wolny" to listOf(
            "Odpoczywaj – bez dodatkowych treningów (zalecenie Giant X).",
            "Jeśli musisz coś robić: spacer, mobilność stawów, lekkie rozciąganie.",
            "Sen 7–8 h."
        )
        StageKind.MAX -> "Dzień regeneracji" to listOf(
            "Spacer 30–60 min (najlepiej na zewnątrz).",
            "Mobilność / rozciąganie 10–15 min.",
            "Oddychanie przeponowe 5–10 min przed snem.",
            "Ciepło (sauna / gorący prysznic) lub zimno (zimny prysznic) wg uznania.",
            "Sen 7–8 h – bez wymówek."
        )
        StageKind.TEST -> "Regeneracja" to listOf(
            "Spacer 30–45 min.",
            "Lekka mobilność i rozciąganie.",
            "Sen 7–8 h."
        )
    }

    // ---------------------------------------------------------------- KBE
    private val kbeA = listOf(
        Exercise("A1 Wyciskanie żołnierskie 2 KB", LoadKey.PRESS_5RM),
        Exercise("A2 Przysiad przedni 2 KB", LoadKey.PRESS_5RM)
    )
    private val kbeB = listOf(
        Exercise("B1 Swing 2 KB", LoadKey.CLEAN_10RM),
        Exercise("B2 Zarzut 2 KB", LoadKey.CLEAN_10RM)
    )
    private val kbeNotesA = listOf(
        "Ciężar: Twój 5RM wyciskania – w obu ćwiczeniach.",
        "Naprzemiennie seria A1 → odpoczynek → seria A2 → odpoczynek.",
        "Jak najwięcej serii w 25 min. Zapisuj powtórzenia.",
        "Po sesji: 20 min aktywnej regeneracji (rozluźnienie + prysznic kontrastowy)."
    )
    private val kbeNotesB = listOf(
        "Ciężar: Twój 10RM zarzutu – w obu ćwiczeniach.",
        "Każde powtórzenie maksymalnie EKSPLOZYWNIE.",
        "Naprzemiennie B1 → B2. Jak najwięcej serii w 20 min.",
        "Po sesji: 20 min aktywnej regeneracji (rozluźnienie + prysznic kontrastowy)."
    )

    private fun kbeA(intensity: String, reps: List<Int>, scheme: String) =
        Session("A", "Sesja A – wyciskanie + przysiad", intensity, kbeA, reps, scheme, 25, kbeNotesA, recoveryMinutes = 20)

    private fun kbeB(intensity: String, reps: List<Int>, scheme: String) =
        Session("B", "Sesja B – swing + zarzut", intensity, kbeB, reps, scheme, 20, kbeNotesB, recoveryMinutes = 20)

    fun kbe(week: Int, day: Int): Session? = if (week <= 3) when (day) {
        1 -> kbeA("Średni", listOf(1, 2, 3), "drabinki 1-2-3 (5RM)")
        2 -> kbeB("Lekki", listOf(2, 4, 6), "drabinki 2-4-6 (10RM)")
        3 -> kbeA("Ciężki", listOf(3), "serie po 3 (5RM)")
        4 -> kbeB("Średni", listOf(6, 7), "serie po 6–7 (10RM)")
        5 -> kbeA("Lekki", listOf(2), "serie po 2 (5RM)")
        6 -> kbeB("Ciężki", listOf(8), "serie po 8 (10RM)")
        else -> null
    } else when (day) {
        1 -> kbeA("Lekki", listOf(3), "serie po 3 (5RM) – intensyfikacja")
        2 -> kbeB("Ciężki", listOf(10), "serie po 10 (10RM) – intensyfikacja")
        4 -> kbeB("Lekki", listOf(6), "serie po 6 (10RM) – intensyfikacja")
        6 -> kbeA("Ciężki", listOf(4), "serie po 4 (5RM) – intensyfikacja")
        else -> null
    }

    // ---------------------------------------------------------------- GIANT X
    private val giantLadder = mapOf(
        "M" to listOf(listOf(3, 4, 5), listOf(4, 5, 6), listOf(3, 4, 5), listOf(5, 6, 7), listOf(4, 5, 6), listOf(5, 6, 7), listOf(4, 5, 6), listOf(6, 7, 8)),
        "H" to listOf(listOf(5, 6, 7), listOf(6, 7, 8), listOf(5, 6, 7), listOf(7, 8, 9), listOf(6, 7, 8), listOf(7, 8, 9), listOf(6, 7, 8), listOf(8, 9, 10)),
        "L" to listOf(listOf(2, 3, 4), listOf(3, 4, 5), listOf(2, 3, 4), listOf(3, 4, 5), listOf(3, 4, 5), listOf(4, 5, 6), listOf(3, 4, 5), listOf(4, 5, 6))
    )
    private val giantX3 = mapOf(
        "M" to listOf(listOf(3, 5), listOf(4, 6), listOf(3, 5), listOf(5, 7), listOf(4, 6), listOf(5, 7), listOf(4, 6), listOf(6, 8)),
        "H" to listOf(listOf(5, 7), listOf(6, 8), listOf(5, 7), listOf(7, 9), listOf(6, 8), listOf(7, 9), listOf(6, 8), listOf(8, 10)),
        "L" to listOf(listOf(2, 4), listOf(3, 5), listOf(2, 4), listOf(3, 5), listOf(3, 5), listOf(4, 6), listOf(3, 5), listOf(4, 6))
    )

    fun giant(variant: Int, week: Int, day: Int): Session? {
        val key = when (day) { 1 -> "M"; 3 -> "H"; 5 -> "L"; else -> return null }
        val table = if (variant == 3) giantX3 else giantLadder
        val reps = table.getValue(key)[week - 1]
        val minutes = listOf(20, 24, 27, 30)[(week - 1) % 4]
        val intensity = when (key) { "M" -> "Średni"; "H" -> "Ciężki"; else -> "Lekki" }
        val exName = when {
            variant == 2 && key == "H" -> "Zarzut + wypychanie (push press) z wolnym opuszczaniem"
            variant == 2 && key == "L" -> "Wyciskanie naprzemienne (see-saw)"
            else -> "Zarzut + wyciskanie (C+P)"
        }
        val schemeType = if (variant == 3) "średnie powtórzenia" else "drabinka z widełkami"
        val notes = mutableListOf(
            "Ciężar: Twój 10RM zarzutu z wyciskaniem (9–11RM).",
            "Powtarzaj serie ${reps.joinToString("-")} w kółko przez $minutes min.",
            "Odpoczynek wg samopoczucia – gdy tempo powtórzeń spada, odpocznij dłużej; oddychaj nosem.",
            "Po treningu: 5–10 min oddychania przeponowego i rozciągania."
        )
        if (key == "L") notes.add(1, "Dzień lekki – nie ścigaj się z zegarem, każde powtórzenie technicznie idealne.")
        if (key == "H") notes.add(1, "Dzień ciężki – celowo wymagający, odpoczywaj dłużej po każdej drabince.")
        if (variant == 2 && key == "L") notes.add("Opcja: zrób najpierw zarzuty, potem wyciskania (kompleks).")
        return Session(
            code = when (key) { "M" -> "Ś"; "H" -> "C"; else -> "L" },
            title = "Giant X$variant – dzień ${intensity.lowercase()}",
            intensity = intensity,
            exercises = listOf(Exercise(exName, LoadKey.CP_10RM)),
            reps = reps,
            scheme = "$schemeType ${reps.joinToString(",")}",
            minutes = minutes,
            notes = notes
        )
    }

    // ---------------------------------------------------------------- MAXIMORUM
    private val p1d1 = listOf(listOf(3), listOf(3), listOf(4), listOf(4), listOf(5), listOf(5))
    private val p1d2 = listOf(listOf(1), listOf(1, 2), listOf(1, 3), listOf(2, 3), listOf(2, 4), listOf(4))
    private val p1d4 = listOf(listOf(2, 4), listOf(3, 5), listOf(4, 6), listOf(3, 5), listOf(4, 6), listOf(5, 7))
    private val p1d5 = listOf(listOf(2), listOf(3), listOf(2, 4), listOf(3, 4, 5), listOf(4, 5), listOf(4, 6))
    private val p2d1 = listOf(listOf(3, 4), listOf(3, 5), listOf(4), listOf(3, 5), listOf(4, 5), listOf(4))
    private val p2d2 = listOf(listOf(6), listOf(6), listOf(7), listOf(7), listOf(8), listOf(8))
    private val p2d4 = listOf(listOf(5), listOf(4, 6), listOf(4, 5, 6), listOf(5, 7), listOf(5, 6), emptyList())
    private val p2d5 = listOf(listOf(5, 7), listOf(5, 7), listOf(6, 8), listOf(6, 8), listOf(7, 9), listOf(6, 10))

    private fun maxStrength(reps: List<Int>, phase: Int) = Session(
        code = "S",
        title = "Maximorum F$phase – zarzut+wyciskanie / przysiad",
        intensity = "Siła",
        exercises = listOf(
            Exercise("A1 Zarzut + wyciskanie 2 KB", LoadKey.CP_5RM),
            Exercise("A2 Przysiad przedni 2 KB", LoadKey.CP_5RM, frontSquat = true)
        ),
        reps = reps,
        scheme = "serie x ${reps.joinToString(",")} (5RM)",
        minutes = 30,
        notes = listOf(
            "Ciężar: 5RM zarzutu z wyciskaniem – również do przysiadu.",
            "Naprzemiennie A1 → A2. Odpoczynek wg oddechu nosem (5–10 spokojnych oddechów).",
            "Przysiad: opcja A/B/C wg ustawień.",
            "Nie „miel” powtórzeń – gdy prędkość spada, odpocznij dłużej.",
            "Po treningu: 5–10 min oddychania przeponowego + rozciąganie."
        )
    )

    private fun maxSnatch(reps: List<Int>, phase: Int) = Session(
        code = "R",
        title = "Maximorum F$phase – rwanie",
        intensity = "Moc",
        exercises = if (phase == 1) listOf(
            Exercise("Rwanie – lewa", LoadKey.SNATCH_10RM, pair = false),
            Exercise("Rwanie – prawa", LoadKey.SNATCH_10RM, pair = false)
        ) else listOf(
            Exercise("Rwanie L+P bez przerwy", LoadKey.SNATCH_10RM, pair = false)
        ),
        reps = reps,
        scheme = "serie x ${reps.joinToString(",")} (10RM rwania)",
        minutes = 20,
        notes = if (phase == 1) listOf(
            "Ciężar: 10RM rwania (1 KB).",
            "Seria jedną ręką → odpoczynek → seria drugą ręką → odpoczynek. 20 min.",
            "Każde powtórzenie maksymalnie eksplozywnie. Zmęczony = dłuższa przerwa."
        ) else listOf(
            "Ciężar: 10RM rwania (1 KB).",
            "„x6” = 6 prawą i od razu 6 lewą, potem przerwa. 20 min.",
            "Możesz dodać kilka serii brzucha po rwaniach."
        )
    )

    fun maximorum(week: Int, day: Int): Session? {
        val w = week - 1
        return if (week <= 6) when (day) {
            1 -> maxSnatch(p1d1[w], 1)
            2 -> maxStrength(p1d2[w], 1)
            4 -> maxSnatch(p1d4[w], 1)
            5 -> maxStrength(p1d5[w], 1)
            else -> null
        } else {
            val i = w - 6
            when (day) {
                1 -> maxStrength(p2d1[i], 2)
                2 -> maxSnatch(p2d2[i], 2)
                4 -> if (i == 5) Session(
                    code = "T",
                    title = "Maximorum – test 5RM",
                    intensity = "Test",
                    exercises = listOf(Exercise("Zarzut + wyciskanie 2 KB – max powtórzeń", LoadKey.CP_5RM)),
                    reps = listOf(5),
                    scheme = "1 seria na max powtórzeń starym 5RM",
                    minutes = 15,
                    notes = listOf("Rozgrzej się, potem jedna seria na maksimum powtórzeń z dobrą techniką. Przysiad – wolne."),
                    isTest = true
                ) else maxStrength(p2d4[i], 2)
                5 -> maxSnatch(p2d5[i], 2)
                else -> null
            }
        }
    }

    // ---------------------------------------------------------------- TEST WEEK
    private fun testSession(st: Stage, day: Int): Session? {
        val next = stages.getOrNull(st.index + 1) ?: return null
        val (exs, notes) = when (next.kind) {
            StageKind.KBE -> listOf(
                Exercise("Wyciskanie żołnierskie 2 KB – szukaj 5RM", LoadKey.PRESS_5RM),
                Exercise("Zarzut 2 KB – szukaj 10RM", LoadKey.CLEAN_10RM)
            ) to listOf(
                "Przed Burn EXTREME znajdź: 5RM wyciskania pary KB i 10RM zarzutu pary KB.",
                "5RM = ciężar, który wyciśniesz 5 razy z dobrą techniką (nie więcej).",
                "Zacznij lekko, dokładaj 2 kg na kulę, 3–5 min przerwy między próbami.",
                "Wpisz wyniki w Ustawieniach → Obciążenia."
            )
            StageKind.GIANT -> listOf(
                Exercise("Zarzut + wyciskanie – szukaj 10RM", LoadKey.CP_10RM)
            ) to listOf(
                "Przed Giant X${next.variant} znajdź 10RM zarzutu z wyciskaniem (może być 9–11RM).",
                "Wpisz wynik w Ustawieniach → Obciążenia."
            )
            StageKind.MAX -> listOf(
                Exercise("Zarzut + wyciskanie 2 KB – szukaj 5RM", LoadKey.CP_5RM),
                Exercise("Rwanie – szukaj 10RM (na rękę)", LoadKey.SNATCH_10RM, pair = false)
            ) to listOf(
                "Przed Maximorum znajdź 5RM zarzutu z wyciskaniem i 10RM rwania.",
                "Wpisz wyniki w Ustawieniach → Obciążenia."
            )
            StageKind.TEST -> return null
        }
        return when (day) {
            1 -> Session("T", "Test RM przed: ${next.shortTitle}", "Test", exs, listOf(5), "kilka podejść, rosnący ciężar", 30, notes, isTest = true)
            3 -> Session(
                "Tk", "Lekka technika – ${next.shortTitle}", "Lekki", exs, listOf(3), "luźne serie po 3, ok. 50–60% wysiłku", 15,
                listOf("Rozgrzewka 5×60 s, potem spokojne serie techniczne lżejszym ciężarem.", "Nie męcz się – to tydzień regeneracji przed kolejnym blokiem.")
            )
            else -> null
        }
    }
}
