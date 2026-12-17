package pl.fizban.dieta.data

/** One loggable item. Values are approximate, for one portion as described in [portion]. */
data class Food(
    val name: String,
    val portion: String,
    val protein: Int,
    val kcal: Int,
    val starch: Int = 0,
    val veg: Int = 0,
    val fat: Boolean = false,
)

enum class FoodGroup(val label: String) {
    MEAL("Posiłki"),
    PROTEIN("Białko"),
    VEG("Warzywa"),
    FAT("Tłuszcze"),
    STARCH("Skrobia – tylko po treningu"),
}

data class Settings(
    val bodyKg: Double = 115.0,
    val proteinTarget: Int = 180,
    val kcalTarget: Int = 2300,
    val vegTarget: Int = 5,
    val starchLimit: Int = 50,
    val glassMl: Int = 250,
)

data class Entry(
    val name: String,
    val protein: Int,
    val kcal: Int,
    val starch: Int,
    val veg: Int,
    val fat: Boolean,
    val atMs: Long,
    /** Set when the food came from the fridge, so removing the entry can give it back. */
    val pantryId: String? = null,
    val qty: Double = 0.0,
)

/** A planned (not yet eaten) portion. Values are for the planned qty. */
data class PlanItem(
    val id: String,
    val meal: String,
    val name: String,
    val pantryId: String?,
    val qty: Double,
    val unit: String,
    val protein: Int,
    val kcal: Int,
    val starch: Int,
    val veg: Int,
    val fat: Boolean,
    val done: Boolean = false,
)

data class DayLog(
    val epochDay: Long,
    val entries: List<Entry> = emptyList(),
    val plan: List<PlanItem> = emptyList(),
    val waterMl: Int = 0,
    val extraVeg: Int = 0,
    val omega3: Boolean = false,
    val workout: Boolean = false,
    val weightKg: Double? = null,
) {
    val protein: Int get() = entries.sumOf { it.protein }
    val kcal: Int get() = entries.sumOf { it.kcal }
    val starch: Int get() = entries.sumOf { it.starch }
    val veg: Int get() = entries.sumOf { it.veg } + extraVeg
    val fatEaten: Boolean get() = entries.any { it.fat }
    val hasAnything: Boolean get() = entries.isNotEmpty() || plan.isNotEmpty() || waterMl > 0 || extraVeg > 0 || omega3 || workout
    private val openPlan: List<PlanItem> get() = plan.filter { !it.done }
    val planProtein: Int get() = openPlan.sumOf { it.protein }
    val planKcal: Int get() = openPlan.sumOf { it.kcal }
    val planStarch: Int get() = openPlan.sumOf { it.starch }
    val planVeg: Int get() = openPlan.sumOf { it.veg }
}

enum class StepState { OK, OPEN, BROKEN }

data class StepResult(val number: Int, val title: String, val detail: String, val state: StepState)

/**
 * The 7 steps from "More Kettlebell Muscle" (nutrition chapter), as daily checks.
 */
object Rules {
    const val LB_PER_KG = 2.20462
    const val ML_PER_OZ = 29.5735

    /** Book: about 0.5 oz of water per pound of bodyweight. */
    fun waterTargetMl(bodyKg: Double): Int = Math.round(bodyKg * LB_PER_KG * 0.5 * ML_PER_OZ / 50.0).toInt() * 50

    /** Book: about 1 g of protein per pound of bodyweight (shown for reference). */
    fun bookProtein(bodyKg: Double): Int = (bodyKg * LB_PER_KG).toInt()

    fun evaluate(d: DayLog, s: Settings): List<StepResult> {
        val water = waterTargetMl(s.bodyKg)
        val r = mutableListOf<StepResult>()

        r += StepResult(
            1, "Jedz mniej niż zwykle",
            "${d.kcal} / ${s.kcalTarget} kcal",
            if (d.kcal > s.kcalTarget) StepState.BROKEN else if (d.kcal > 0) StepState.OK else StepState.OPEN
        )
        r += StepResult(
            2, "Bez skrobi poza treningiem",
            if (d.workout) "Dzień treningowy – okno po treningu otwarte"
            else if (d.starch > 0) "${d.starch} g skrobi bez treningu" else "Dziś bez skrobi",
            if (!d.workout && d.starch > 0) StepState.BROKEN else StepState.OK
        )
        r += StepResult(
            3, "Więcej tłuszczu + omega-3",
            listOf(
                if (d.fatEaten) "tłuszcze ✓" else "tłuszcze –",
                if (d.omega3) "omega-3 ✓" else "omega-3 –"
            ).joinToString(" · "),
            if (d.fatEaten && d.omega3) StepState.OK else StepState.OPEN
        )
        r += StepResult(
            4, "Skrobia tylko po treningu, max ${s.starchLimit} g",
            if (d.workout) "${d.starch} / ${s.starchLimit} g" else "Brak treningu – 0 g",
            when {
                d.workout && d.starch > s.starchLimit -> StepState.BROKEN
                !d.workout && d.starch > 0 -> StepState.BROKEN
                else -> StepState.OK
            }
        )
        r += StepResult(
            5, "Białko",
            "${d.protein} / ${s.proteinTarget} g",
            if (d.protein >= s.proteinTarget) StepState.OK else StepState.OPEN
        )
        r += StepResult(
            6, "Dużo warzyw",
            "${d.veg} / ${s.vegTarget} porcji",
            if (d.veg >= s.vegTarget) StepState.OK else StepState.OPEN
        )
        r += StepResult(
            7, "Woda",
            "%.2f / %.2f l".format(d.waterMl / 1000.0, water / 1000.0).replace('.', ','),
            if (d.waterMl >= water) StepState.OK else StepState.OPEN
        )
        return r
    }

    fun score(d: DayLog, s: Settings): Int = evaluate(d, s).count { it.state == StepState.OK }

    /** A day counts as "clean" when no rule is broken and at least 6 of 7 steps are met. */
    fun isGoodDay(d: DayLog, s: Settings): Boolean {
        val e = evaluate(d, s)
        return e.none { it.state == StepState.BROKEN } && e.count { it.state == StepState.OK } >= 6
    }

    /** Consecutive good days ending at [today] (today counts only once it is good). */
    fun streak(days: Map<Long, DayLog>, s: Settings, today: Long): Int {
        var n = 0
        var day = today
        val t = days[today]
        if (t == null || !isGoodDay(t, s)) day = today - 1
        while (true) {
            val d = days[day] ?: break
            if (!isGoodDay(d, s)) break
            n++
            day--
        }
        return n
    }
}

/** Approximate values for common Polish products (raw weights unless stated). */
object Foods {
    val meals = listOf(
        Food("Jajecznica z 4 jaj na maśle + szpinak", "4 jaja L, 5 g masła, 100 g szpinaku", 28, 350, veg = 1, fat = true),
        Food("Indyk mielony z brokułem i oliwą", "250 g indyka, 300 g brokułu, łyżka oliwy", 57, 590, veg = 2, fat = true),
        Food("Indyk mielony z kalafiorem i papryką", "250 g indyka, 300 g warzyw, łyżka oliwy", 55, 570, veg = 2, fat = true),
        Food("Po treningu: indyk + batat + warzywa", "250 g indyka, 250 g batata, 200 g warzyw", 52, 680, starch = 50, veg = 1),
        Food("Łosoś z zieloną fasolką", "150 g łososia, 250 g fasolki", 36, 420, veg = 2, fat = true),
    )
    val protein = listOf(
        Food("Indyk mielony", "100 g", 20, 160),
        Food("Pierś z kurczaka", "100 g", 22, 110),
        Food("Jajko L", "1 szt.", 6, 75, fat = true),
        Food("Twaróg chudy", "100 g", 19, 90),
        Food("Skyr naturalny", "150 g", 16, 95),
        Food("Serek wiejski", "200 g", 22, 200, fat = true),
        Food("Tuńczyk w sosie własnym", "puszka, ok. 120 g po odsączeniu", 30, 130),
        Food("Łosoś", "100 g", 20, 200, fat = true),
        Food("Makrela wędzona", "100 g", 20, 230, fat = true),
        Food("Wołowina chuda", "100 g", 21, 140),
        Food("Odżywka białkowa", "30 g", 23, 115),
    )
    val veg = listOf(
        Food("Brokuł", "150 g", 4, 50, veg = 1),
        Food("Kalafior", "150 g", 3, 40, veg = 1),
        Food("Brukselka", "150 g", 5, 65, veg = 1),
        Food("Szpinak", "100 g", 3, 25, veg = 1),
        Food("Papryka / pomidor / ogórek", "150 g", 1, 35, veg = 1),
        Food("Kapusta kiszona", "150 g", 2, 25, veg = 1),
        Food("Fasolka szparagowa", "150 g", 3, 45, veg = 1),
        Food("Mrożonka warzywna (bez ziemniaków)", "200 g", 4, 70, veg = 1),
    )
    val fat = listOf(
        Food("Oliwa / olej rzepakowy", "łyżka, 10 g", 0, 90, fat = true),
        Food("Masło", "10 g", 0, 75, fat = true),
        Food("Awokado", "pół, ok. 70 g", 1, 115, fat = true),
        Food("Orzechy włoskie / migdały", "30 g", 5, 190, fat = true),
        Food("Pestki dyni / słonecznik", "20 g", 5, 115, fat = true),
    )
    val starch = listOf(
        Food("Batat", "250 g ≈ 50 g węglowodanów", 4, 215, starch = 50),
        Food("Batat", "125 g ≈ 25 g węglowodanów", 2, 110, starch = 25),
        Food("Ziemniaki", "250 g ≈ 42 g", 5, 190, starch = 42),
        Food("Ryż (suchy)", "50 g ≈ 39 g", 4, 175, starch = 39),
        Food("Kasza gryczana (sucha)", "50 g ≈ 32 g", 6, 170, starch = 32),
        Food("Płatki owsiane", "50 g ≈ 30 g", 6, 185, starch = 30),
        Food("Chleb żytni", "1 kromka ≈ 18 g", 2, 95, starch = 18),
    )

    fun group(g: FoodGroup): List<Food> = when (g) {
        FoodGroup.MEAL -> meals
        FoodGroup.PROTEIN -> protein
        FoodGroup.VEG -> veg
        FoodGroup.FAT -> fat
        FoodGroup.STARCH -> starch
    }
}
