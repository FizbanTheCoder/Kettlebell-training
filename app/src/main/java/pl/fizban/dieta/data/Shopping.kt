package pl.fizban.dieta.data

enum class ShopCat(val label: String) {
    MEAT("Mięso i ryby"),
    DAIRY("Jaja i nabiał"),
    VEG("Warzywa"),
    STARCH("Skrobia – na dni treningowe"),
    FAT("Tłuszcze"),
    OTHER("Inne"),
}

data class ShopItem(
    val name: String,
    val qty: Double,
    val unit: String,
    val cat: ShopCat,
    val checked: Boolean = false,
) {
    val key: String get() = Shopping.nameKey(name) + "|" + unit.trim().lowercase()
}

data class Ing(val name: String, val qty: Double, val unit: String, val cat: ShopCat)

/** A plannable meal: the shopping ingredients of one plate. */
data class PlanMeal(val id: String, val name: String, val ingredients: List<Ing>, val workoutOnly: Boolean = false)

object Shopping {
    private fun g(name: String, qty: Double, cat: ShopCat) = Ing(name, qty, "g", cat)

    val meals: List<PlanMeal> = listOf(
        PlanMeal(
            "eggs", "Jajecznica z 4 jaj + szpinak",
            listOf(Ing("Jajka L", 4.0, "szt", ShopCat.DAIRY), g("Masło", 5.0, ShopCat.FAT), g("Szpinak", 100.0, ShopCat.VEG))
        ),
        PlanMeal(
            "turkey_broccoli", "Indyk mielony z brokułem",
            listOf(g("Indyk mielony", 250.0, ShopCat.MEAT), g("Brokuł", 300.0, ShopCat.VEG), g("Oliwa", 10.0, ShopCat.FAT))
        ),
        PlanMeal(
            "turkey_cauli", "Indyk mielony z kalafiorem i papryką",
            listOf(
                g("Indyk mielony", 250.0, ShopCat.MEAT), g("Kalafior", 200.0, ShopCat.VEG),
                g("Papryka", 100.0, ShopCat.VEG), g("Oliwa", 10.0, ShopCat.FAT)
            )
        ),
        PlanMeal(
            "salmon", "Łosoś z zieloną fasolką",
            listOf(g("Łosoś", 150.0, ShopCat.MEAT), g("Fasolka szparagowa", 250.0, ShopCat.VEG))
        ),
        PlanMeal(
            "post_workout", "Po treningu: indyk + batat + warzywa",
            listOf(g("Indyk mielony", 250.0, ShopCat.MEAT), g("Batat", 250.0, ShopCat.STARCH), g("Mrożonka warzywna", 200.0, ShopCat.VEG)),
            workoutOnly = true
        ),
    )

    /** Default plates per day (not a default number of days – that is chosen each time). */
    val defaultCounts: Map<String, Int> = mapOf("eggs" to 1, "turkey_broccoli" to 1, "turkey_cauli" to 1, "salmon" to 0)

    /**
     * Sums ingredients for [days] days. Regular meals use [perDay] counts every day;
     * the post-workout meal is added once per training day.
     */
    fun build(days: Int, trainingDays: Int, perDay: Map<String, Int>): List<ShopItem> {
        val acc = LinkedHashMap<String, ShopItem>()
        fun addIng(i: Ing, times: Int) {
            if (times <= 0) return
            val item = ShopItem(i.name, i.qty * times, i.unit, i.cat)
            val prev = acc[item.key]
            acc[item.key] = if (prev == null) item else prev.copy(qty = prev.qty + item.qty)
        }
        for (m in meals) {
            val times = if (m.workoutOnly) trainingDays.coerceIn(0, days) else (perDay[m.id] ?: 0) * days
            for (i in m.ingredients) addIng(i, times)
        }
        return acc.values.toList()
    }

    private val noise = setOf("świeży", "świeża", "świeże", "swiezy", "l", "m", "xl", "s", "kurze", "kurzych", "extra", "virgin")

    /** Name key that ignores word order, case and size/freshness words: "Mielony indyk" == "Indyk mielony", "Jajka L" == "Jajka". */
    fun nameKey(name: String): String =
        name.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").split(' ')
            .filter { it.isNotBlank() && it !in noise }.sorted().joinToString(" ")

    /** Adds [new] to [list], summing quantities of the same product (only among not-bought items). */
    fun merge(list: List<ShopItem>, new: List<ShopItem>): List<ShopItem> {
        val out = list.toMutableList()
        for (n0 in new) {
            if (nameKey(n0.name) == "woda" || nameKey(n0.name).isBlank()) continue
            val n = if (n0.qty <= 0.0 && n0.unit.isNotBlank()) n0.copy(unit = "") else n0
            val idx = out.indexOfFirst { it.key == n.key && !it.checked }
            if (idx >= 0) out[idx] = out[idx].copy(qty = out[idx].qty + n.qty) else out.add(n)
        }
        return out
    }

    /** Rounds up to shop-friendly amounts: grams to 50 g, pieces to whole. */
    fun shopQty(i: ShopItem): String {
        val u = i.unit.trim().lowercase()
        return when (u) {
            "g" -> {
                val r = Math.ceil(i.qty / 50.0) * 50.0
                if (r >= 1000) ("%.2f".format(r / 1000.0)).trimEnd('0').trimEnd('.', ',').replace('.', ',') + " kg"
                else "${r.toInt()} g"
            }
            "ml" -> {
                val r = Math.ceil(i.qty / 50.0) * 50.0
                if (r >= 1000) ("%.2f".format(r / 1000.0)).trimEnd('0').trimEnd('.', ',').replace('.', ',') + " l"
                else "${r.toInt()} ml"
            }
            "" -> ""
            else -> {
                val r = Math.ceil(i.qty - 1e-9)
                "${r.toInt()} ${i.unit}"
            }
        }
    }

    fun catFrom(text: String): ShopCat {
        val t = text.lowercase()
        return when {
            "mię" in t || "mie" in t || "ryb" in t || "meat" in t -> ShopCat.MEAT
            "nabia" in t || "jaj" in t || "dairy" in t -> ShopCat.DAIRY
            "warzyw" in t || "veg" in t -> ShopCat.VEG
            "skrob" in t || "węgl" in t || "starch" in t -> ShopCat.STARCH
            "tłusz" in t || "tlusz" in t || "fat" in t -> ShopCat.FAT
            else -> ShopCat.OTHER
        }
    }

    fun asText(list: List<ShopItem>): String {
        val sb = StringBuilder("Lista zakupów\n")
        for (c in ShopCat.entries) {
            val items = list.filter { it.cat == c && !it.checked }
            if (items.isEmpty()) continue
            sb.append("\n").append(c.label).append(":\n")
            for (i in items) {
                val q = shopQty(i)
                sb.append("• ").append(i.name).append(if (q.isBlank()) "" else " – $q").append('\n')
            }
        }
        return sb.toString().trimEnd()
    }
}
