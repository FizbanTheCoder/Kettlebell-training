package pl.fizban.dieta.data

import kotlin.math.roundToInt

/**
 * A product the user has at home. Nutrition is per 100 g (unit "g") or per 1 piece (unit "szt").
 */
data class PantryItem(
    val id: String,
    val name: String,
    val qty: Double,
    val unit: String,
    val protein: Double,
    val kcal: Double,
    val carbs: Double,
    val fat: Double,
    val starchy: Boolean,
    val veg: Boolean,
    val source: String,
) {
    val perLabel: String get() = if (unit == "szt") "1 szt." else "100 g"
    fun factor(amount: Double): Double = if (unit == "szt") amount else amount / 100.0
}

/** Remembered product data (kept forever, independent of what is in the fridge). */
data class CatalogItem(
    val name: String,
    val unit: String,
    val protein: Double,
    val kcal: Double,
    val carbs: Double,
    val fat: Double,
    val starchy: Boolean,
    val veg: Boolean,
    val source: String,
    val updatedMs: Long,
)

data class ChatMsg(
    val fromUser: Boolean,
    val text: String,
    val atMs: Long,
    val hadImage: Boolean = false,
    val applied: List<String> = emptyList(),
    /** Day balance computed by the app (not the model), shown under the reply. */
    val status: String = "",
)

sealed class Action {
    data class PantryAdd(
        val name: String, val qty: Double, val unit: String,
        val protein: Double, val kcal: Double, val carbs: Double, val fat: Double,
        val starchy: Boolean, val veg: Boolean, val source: String,
    ) : Action()

    data class PantrySet(val id: String, val qty: Double) : Action()
    data class PantryRemove(val id: String) : Action()
    data class Eat(
        val pantryId: String?, val name: String, val qty: Double, val unit: String,
        val protein: Int, val kcal: Int, val starch: Int, val veg: Int, val fat: Boolean,
    ) : Action()

    /** Removes eaten entries from today whose name contains [match] ("*" = all); fridge items are given back. */
    data class RemoveEaten(val match: String) : Action()
    data class ShopAdd(val name: String, val qty: Double, val unit: String, val category: String) : Action()
    data class PlanAdd(
        val meal: String, val pantryId: String?, val name: String, val qty: Double, val unit: String,
        val protein: Int, val kcal: Int, val starch: Int, val veg: Int, val fat: Boolean,
    ) : Action()

    /** Marks a planned item as eaten; [qty] > 0 means a different amount than planned ("mniej lub bardziej"). */
    data class PlanDone(val planId: String, val qty: Double) : Action()
    data class PlanRemove(val planId: String) : Action()
    object PlanClear : Action()
    /** Clears eaten food (given back to the fridge), water, veg, omega-3, training; plan items become open again. */
    object ResetDay : Action()
    data class Water(val ml: Int) : Action()
    data class Workout(val value: Boolean) : Action()
    data class Omega3(val value: Boolean) : Action()
}

data class ApplyResult(
    val pantry: List<PantryItem>,
    val day: DayLog,
    val summary: List<String>,
    val nextId: Int,
    val catalog: List<CatalogItem>,
    val shopAdds: List<ShopItem> = emptyList(),
)

object Assistant {
    private fun fmtQty(q: Double, unit: String): String =
        if (unit == "szt") "${q.roundToInt()} szt." else "${q.roundToInt()} g"

    fun norm(s: String) = s.trim().lowercase()

    /** Nutrition of [amount] of a fridge product, from its label values. */
    fun portion(it: PantryItem, amount: Double, nowMs: Long): Entry {
        val f = it.factor(amount)
        val vegPortions = if (!it.veg) 0 else if (it.unit == "g") ((amount / 150.0).roundToInt()).coerceAtLeast(if (amount >= 75) 1 else 0) else 0
        return Entry(
            name = "${it.name} (${fmtQty(amount, it.unit)})",
            protein = (it.protein * f).roundToInt(),
            kcal = (it.kcal * f).roundToInt(),
            starch = if (it.starchy) (it.carbs * f).roundToInt() else 0,
            veg = vegPortions,
            fat = it.fat * f >= 5.0,
            atMs = nowMs,
            pantryId = it.id,
            qty = amount,
        )
    }

    /** Adds or replaces a catalog entry (same name + unit). */
    fun upsertCatalog(catalog: List<CatalogItem>, c: CatalogItem): List<CatalogItem> {
        val out = catalog.filterNot { norm(it.name) == norm(c.name) && it.unit == c.unit }.toMutableList()
        out.add(c)
        return out
    }

    /** Applies AI actions deterministically. Values for pantry products come from the pantry (label), not the model. */
    fun apply(
        actions: List<Action>,
        pantry: List<PantryItem>,
        day: DayLog,
        nextId: Int,
        nowMs: Long,
        catalogIn: List<CatalogItem> = emptyList(),
        kcalLimit: Int = Int.MAX_VALUE,
    ): ApplyResult {
        var catalog = catalogIn
        val p = pantry.toMutableList()
        var d = day
        val planBefore = day.plan
        var planAdded = false
        var planCleared = false
        var id = nextId
        val out = mutableListOf<String>()
        val shopAdds = mutableListOf<ShopItem>()
        // The model sometimes repeats the same plan line twice in one answer – keep the first.
        val acts = actions.filterIndexed { i, x -> x !is Action.PlanAdd || actions.indexOf(x) == i }
        for (a in acts) {
            when (a) {
                is Action.PantryAdd -> {
                    if (a.name.isBlank() || a.qty < 0) continue
                    val unit = if (a.unit == "szt") "szt" else "g"
                    val fromLabel = a.source == "etykieta"
                    val known = catalog.firstOrNull { norm(it.name) == norm(a.name) && it.unit == unit }
                    val name = known?.name ?: a.name.trim()
                    // Known product and no new label photo -> trust remembered data, never a fresh guess.
                    val useKnown = known != null && !fromLabel
                    val pr = if (useKnown) known!!.protein else a.protein
                    val kc = if (useKnown) known!!.kcal else a.kcal
                    val cb = if (useKnown) known!!.carbs else a.carbs
                    val ft = if (useKnown) known!!.fat else a.fat
                    val st = if (useKnown) known!!.starchy else a.starchy
                    val vg = if (useKnown) known!!.veg else a.veg
                    val src = if (useKnown) known!!.source else a.source
                    if (!useKnown && (known == null || fromLabel || known.source != "etykieta")) {
                        catalog = upsertCatalog(catalog, CatalogItem(name, unit, pr, kc, cb, ft, st, vg, src, nowMs))
                    }
                    val tag = when {
                        useKnown -> "dane zapamiętane"
                        fromLabel -> "z etykiety, zapamiętane"
                        else -> "szacunek"
                    }
                    val idx = p.indexOfFirst { norm(it.name) == norm(name) && it.unit == unit }
                    if (idx >= 0) {
                        val old = p[idx]
                        val keepOld = old.source == "etykieta" && !fromLabel
                        p[idx] = if (keepOld) old.copy(qty = old.qty + a.qty) else old.copy(
                            qty = old.qty + a.qty,
                            protein = pr, kcal = kc, carbs = cb, fat = ft,
                            starchy = st, veg = vg, source = src,
                        )
                        out += "Lodówka: ${old.name} +${fmtQty(a.qty, unit)} ($tag)"
                    } else {
                        p += PantryItem("p$id", name, a.qty, unit, pr, kc, cb, ft, st, vg, src)
                        id++
                        out += "Lodówka: dodano $name (${fmtQty(a.qty, unit)}, $tag)"
                    }
                }
                is Action.PantrySet -> {
                    val idx = p.indexOfFirst { it.id == a.id }
                    if (idx < 0) continue
                    if (a.qty <= 0.0) {
                        out += "Lodówka: usunięto ${p[idx].name}"
                        p.removeAt(idx)
                    } else {
                        p[idx] = p[idx].copy(qty = a.qty)
                        out += "Lodówka: ${p[idx].name} = ${fmtQty(a.qty, p[idx].unit)}"
                    }
                }
                is Action.PantryRemove -> {
                    val idx = p.indexOfFirst { it.id == a.id }
                    if (idx >= 0) {
                        out += "Lodówka: usunięto ${p[idx].name}"
                        p.removeAt(idx)
                    }
                }
                is Action.Eat -> {
                    if (a.qty <= 0.0 && a.kcal <= 0) continue
                    val idx = if (a.pantryId == null) -1 else p.indexOfFirst { it.id == a.pantryId }
                    val bad = sanity(if (idx >= 0) p[idx] else null, a.qty, a.unit)
                    if (bad != null) {
                        out += "Pominięto: ${a.name} – $bad"
                        continue
                    }
                    val entry: Entry
                    if (idx >= 0) {
                        val it = p[idx]
                        entry = portion(it, a.qty, nowMs + out.size)
                        val left = (it.qty - a.qty).coerceAtLeast(0.0)
                        p[idx] = it.copy(qty = left)
                        out += "Zjedzone: ${entry.name} → B ${entry.protein} g, ${entry.kcal} kcal" +
                            (if (entry.starch > 0) ", skrobia ${entry.starch} g" else "") +
                            " · w lodówce zostało ${fmtQty(left, it.unit)}"
                    } else {
                        val unit = if (a.unit == "szt") "szt" else "g"
                        entry = Entry(
                            name = if (a.qty > 0) "${a.name.trim()} (${fmtQty(a.qty, unit)})" else a.name.trim(),
                            protein = a.protein.coerceAtLeast(0),
                            kcal = a.kcal.coerceAtLeast(0),
                            starch = a.starch.coerceAtLeast(0),
                            veg = a.veg.coerceAtLeast(0),
                            fat = a.fat,
                            atMs = nowMs + out.size,
                        )
                        out += "Zjedzone: ${entry.name} → B ${entry.protein} g, ${entry.kcal} kcal" +
                            (if (entry.starch > 0) ", skrobia ${entry.starch} g" else "") + " (szacunek)"
                    }
                    d = d.copy(entries = d.entries + entry)
                }
                is Action.RemoveEaten -> {
                    val m = norm(a.match)
                    val all = m.isEmpty() || m == "*" || m == "wszystko"
                    val removed = d.entries.filter { all || norm(it.name).contains(m) }
                    if (removed.isEmpty()) {
                        out += "Nie znaleziono w dzisiejszych posiłkach: ${a.match}"
                        continue
                    }
                    d = d.copy(entries = d.entries.filter { e -> removed.none { it === e } })
                    for (e in removed) {
                        val idx = if (e.pantryId == null) -1 else p.indexOfFirst { it.id == e.pantryId }
                        if (idx >= 0 && e.qty > 0) {
                            p[idx] = p[idx].copy(qty = p[idx].qty + e.qty)
                            out += "Usunięto z dnia: ${e.name} (wróciło do lodówki)"
                        } else {
                            out += "Usunięto z dnia: ${e.name}"
                        }
                    }
                }
                is Action.ShopAdd -> {
                    if (a.name.isBlank()) continue
                    val item = ShopItem(a.name.trim(), a.qty.coerceAtLeast(0.0), a.unit.trim(), Shopping.catFrom(a.category))
                    shopAdds += item
                    val q = Shopping.shopQty(item)
                    out += "Zakupy: ${item.name}" + if (q.isBlank()) "" else " – $q"
                }
                is Action.PlanAdd -> {
                    if (a.name.isBlank() && a.pantryId == null) continue
                    planAdded = true
                    val nextNum = (d.plan.mapNotNull { it.id.removePrefix("m").toIntOrNull() }.maxOrNull() ?: 0) + 1
                    val pi = if (a.pantryId == null) -1 else p.indexOfFirst { it.id == a.pantryId }
                    val bad = sanity(if (pi >= 0) p[pi] else null, a.qty, a.unit)
                    if (bad != null) {
                        out += "Pominięto w planie: ${a.name.ifBlank { p.getOrNull(pi)?.name ?: "?" }} – $bad"
                        continue
                    }
                    var qtyUse = a.qty
                    if (pi >= 0) {
                        val reserved = d.plan.filter { !it.done && it.pantryId == p[pi].id }.sumOf { it.qty }
                        val free = (p[pi].qty - reserved).coerceAtLeast(0.0)
                        if (qtyUse > free) {
                            out += if (free <= 0.0) "Pominięto w planie: ${p[pi].name} – brak w lodówce (dokup)"
                            else "Uwaga: ${p[pi].name} – w lodówce wolne tylko ${fmtQty(free, p[pi].unit)}, plan ograniczony"
                            qtyUse = free
                        }
                        if (qtyUse <= 0.0) continue
                    }
                    val item = if (pi >= 0) {
                        val e = portion(p[pi], qtyUse, nowMs)
                        PlanItem("m$nextNum", a.meal.ifBlank { "Posiłek" }, p[pi].name, p[pi].id, qtyUse, p[pi].unit,
                            e.protein, e.kcal, e.starch, e.veg, e.fat)
                    } else {
                        PlanItem("m$nextNum", a.meal.ifBlank { "Posiłek" }, a.name.trim(), null, a.qty,
                            if (a.unit == "szt") "szt" else "g", a.protein, a.kcal, a.starch, a.veg, a.fat)
                    }
                    if (item.kcal > 1500) {
                        out += "Pominięto w planie: ${item.name} – ${item.kcal} kcal w jednej pozycji to błąd ilości"
                        continue
                    }
                    d = d.copy(plan = d.plan + item)
                    out += "Plan (${item.meal}): ${item.name} ${fmtQty(item.qty, item.unit)} → B ${item.protein} g, ${item.kcal} kcal" +
                        (if (pi < 0) " (szacunek)" else "")
                }
                is Action.PlanDone -> {
                    val idx = d.plan.indexOfFirst { it.id == a.planId }
                    if (idx < 0) {
                        out += "Nie ma w planie pozycji ${a.planId}"
                        continue
                    }
                    val it = d.plan[idx]
                    if (it.done) continue
                    val amount = if (a.qty > 0) a.qty else it.qty
                    val pi = if (it.pantryId == null) -1 else p.indexOfFirst { x -> x.id == it.pantryId }
                    val e = if (pi >= 0) {
                        val e0 = portion(p[pi], amount, nowMs + out.size)
                        p[pi] = p[pi].copy(qty = (p[pi].qty - amount).coerceAtLeast(0.0))
                        e0
                    } else {
                        val k = if (it.qty > 0) amount / it.qty else 1.0
                        Entry(
                            "${it.name} (${fmtQty(amount, it.unit)})",
                            (it.protein * k).roundToInt(), (it.kcal * k).roundToInt(),
                            (it.starch * k).roundToInt(), (it.veg * k).roundToInt(), it.fat, nowMs + out.size
                        )
                    }
                    d = d.copy(
                        entries = d.entries + e,
                        plan = d.plan.toMutableList().also { l -> l[idx] = it.copy(done = true) }
                    )
                    out += "Zrobione z planu: ${e.name} → B ${e.protein} g, ${e.kcal} kcal" +
                        (if (amount != it.qty) " (plan był ${fmtQty(it.qty, it.unit)})" else "")
                }
                is Action.PlanRemove -> {
                    val it = d.plan.firstOrNull { x -> x.id == a.planId } ?: continue
                    d = d.copy(plan = d.plan.filter { x -> x.id != a.planId })
                    out += "Usunięto z planu: ${it.name}"
                }
                is Action.PlanClear -> {
                    planCleared = true
                    if (d.plan.isEmpty()) continue
                    d = d.copy(plan = emptyList())
                    out += "Plan dnia wyczyszczony"
                }
                is Action.ResetDay -> {
                    for (e in d.entries) {
                        val idx = if (e.pantryId == null) -1 else p.indexOfFirst { it.id == e.pantryId }
                        if (idx >= 0 && e.qty > 0) p[idx] = p[idx].copy(qty = p[idx].qty + e.qty)
                    }
                    d = d.copy(
                        entries = emptyList(), waterMl = 0, extraVeg = 0, omega3 = false, workout = false,
                        plan = d.plan.map { it.copy(done = false) }
                    )
                    out += "Dzień wyzerowany (zjedzone produkty wróciły do lodówki" + (if (d.plan.isNotEmpty()) ", plan zostaje" else "") + ")"
                }
                is Action.Water -> {
                    if (a.ml == 0) continue
                    d = d.copy(waterMl = (d.waterMl + a.ml).coerceAtLeast(0))
                    out += "Woda: ${if (a.ml > 0) "+" else ""}${a.ml} ml"
                }
                is Action.Workout -> {
                    d = d.copy(workout = a.value)
                    out += if (a.value) "Trening: tak – okno na skrobię otwarte" else "Trening: nie"
                }
                is Action.Omega3 -> {
                    d = d.copy(omega3 = a.value)
                    out += if (a.value) "Omega-3: ✓" else "Omega-3: odznaczone"
                }
            }
        }
        // Whole-plan sanity: eaten + open plan must stay near the calorie limit.
        if (planAdded) {
            val total = d.kcal + d.planKcal
            if (total > kcalLimit * 1.25) {
                d = d.copy(plan = planBefore)
                out.removeAll { it.startsWith("Plan (") || it.startsWith("Poprzedni plan") }
                out += "Plan odrzucony: wyszłoby $total kcal przy limicie $kcalLimit. Poproś o nowy plan."
            }
        }
        return ApplyResult(p, d, out, id, catalog, shopAdds)
    }

    /** Returns a reason when an amount is clearly wrong (e.g. grams given for a product counted in pieces). */
    fun sanity(item: PantryItem?, qty: Double, unit: String): String? {
        if (qty < 0) return "ujemna ilość"
        val u = item?.unit ?: (if (unit == "szt") "szt" else "g")
        if (u == "szt" && qty > 24) return "${qty.roundToInt()} szt. wygląda na gramy, a produkt liczony jest w sztukach"
        if (u == "g" && qty > 2500) return "${qty.roundToInt()} g to za dużo na jedną pozycję"
        if (item != null) {
            val kcal = item.kcal * item.factor(qty)
            if (kcal > 2500) return "wyszłoby ${kcal.roundToInt()} kcal – błąd ilości lub wartości"
        }
        return null
    }

    /** State description sent to the model with every message. */
    fun context(
        day: DayLog,
        s: Settings,
        pantry: List<PantryItem>,
        time: String,
        catalog: List<CatalogItem> = emptyList(),
        shop: List<ShopItem> = emptyList(),
    ): String {
        val water = Rules.waterTargetMl(s.bodyKg)
        val sb = StringBuilder()
        sb.append("Godzina: $time\n")
        sb.append("Cele dzienne: białko ${s.proteinTarget} g, limit ${s.kcalTarget} kcal, warzywa ${s.vegTarget} porcji (150 g), woda $water ml, ")
        sb.append("skrobia ${if (day.workout) "dozwolona po treningu do ${s.starchLimit} g" else "zakazana (dziś bez treningu)"}.\n")
        sb.append("Dziś zjedzone: białko ${day.protein} g, ${day.kcal} kcal, skrobia ${day.starch} g, warzywa ${day.veg} porcji, woda ${day.waterMl} ml, ")
        sb.append("omega-3 ${if (day.omega3) "tak" else "nie"}, trening ${if (day.workout) "tak" else "nie"}.\n")
        sb.append("Brakuje: białko ${(s.proteinTarget - day.protein).coerceAtLeast(0)} g, ")
        sb.append("kcal do limitu ${s.kcalTarget - day.kcal}, warzywa ${(s.vegTarget - day.veg).coerceAtLeast(0)} porcji, ")
        sb.append("woda ${(water - day.waterMl).coerceAtLeast(0)} ml.\n")
        val open = day.plan.filter { !it.done }
        if (day.plan.isNotEmpty()) {
            sb.append("PLAN DNIA (id | posiłek | produkt | ilość | B, kcal | status):\n")
            for (it in day.plan) {
                sb.append("${it.id} | ${it.meal} | ${it.name} | ${fmtQty(it.qty, it.unit)} | B ${it.protein}, ${it.kcal} kcal")
                if (it.starch > 0) sb.append(", skrobia ${it.starch}")
                sb.append(if (it.done) " | zrobione\n" else " | do zrobienia\n")
            }
            sb.append("Po realizacji planu byłoby: białko ${day.protein + day.planProtein}/${s.proteinTarget} g, ")
            sb.append("${day.kcal + day.planKcal}/${s.kcalTarget} kcal, skrobia ${day.starch + day.planStarch} g, warzywa ${day.veg + day.planVeg}/${s.vegTarget}.\n")
        }
        if (open.isEmpty() && day.plan.isNotEmpty()) sb.append("Cały plan zrealizowany.\n")
        if (day.entries.isNotEmpty()) {
            sb.append("Posiłki dziś: ").append(day.entries.joinToString("; ") { "${it.name} B${it.protein} ${it.kcal}kcal" }).append('\n')
        }
        val empty = pantry.filter { it.qty <= 0.0 }
        val inFridge = pantry.filter { it.qty > 0.0 }
        if (inFridge.isEmpty()) {
            sb.append("Lodówka: pusta.\n")
        } else {
            sb.append("Lodówka (id | nazwa | ilość | na ${"100 g lub 1 szt."}: białko, kcal, węglowodany, tłuszcz | flagi):\n")
            for (it in inFridge) {
                sb.append("${it.id} | ${it.name} | ${fmtQty(it.qty, it.unit)} | na ${it.perLabel}: B ${fmt1(it.protein)}, ${fmt1(it.kcal)} kcal, W ${fmt1(it.carbs)}, T ${fmt1(it.fat)}")
                if (it.starchy) sb.append(" | skrobia")
                if (it.veg) sb.append(" | warzywo")
                sb.append('\n')
            }
        }
        if (empty.isNotEmpty()) {
            sb.append("Skończyło się (NIE planuj tego, najwyżej zaproponuj dokupienie): ").append(empty.joinToString(", ") { it.name }).append('\n')
        }
        val toBuy = shop.filter { !it.checked }
        if (toBuy.isNotEmpty()) {
            sb.append("Lista zakupów (do kupienia): ")
                .append(toBuy.joinToString("; ") { it.name + Shopping.shopQty(it).let { q -> if (q.isBlank()) "" else " $q" } })
                .append('\n')
        }
        val known = catalog.sortedByDescending { it.updatedMs }.take(60)
        if (known.isNotEmpty()) {
            sb.append("ZNANE PRODUKTY (już kupowane – używaj DOKŁADNIE tych nazw; wartości ma aplikacja):\n")
            for (c in known) {
                sb.append("- ${c.name} [${c.unit}] B ${fmt1(c.protein)}, ${fmt1(c.kcal)} kcal")
                if (c.source == "etykieta") sb.append(" (z etykiety)")
                sb.append('\n')
            }
        }
        return sb.toString()
    }

    /** One-line day balance, computed deterministically. */
    fun statusLine(day: DayLog, s: Settings): String {
        val water = Rules.waterTargetMl(s.bodyKg)
        val sb = StringBuilder()
        sb.append("Dziś: białko ${day.protein}/${s.proteinTarget} g (brakuje ${(s.proteinTarget - day.protein).coerceAtLeast(0)})")
        sb.append(" · ${day.kcal}/${s.kcalTarget} kcal")
        sb.append(" · skrobia ${day.starch} g")
        if (!day.workout && day.starch > 0) sb.append(" ⚠ bez treningu")
        else if (day.workout && day.starch > s.starchLimit) sb.append(" ⚠ ponad ${s.starchLimit} g")
        sb.append(" · warzywa ${day.veg}/${s.vegTarget}")
        sb.append(" · woda ${"%.2f".format(day.waterMl / 1000.0).replace('.', ',')}/${"%.2f".format(water / 1000.0).replace('.', ',')} l")
        if (day.plan.any { !it.done }) {
            sb.append("\nPo planie: białko ${day.protein + day.planProtein} g · ${day.kcal + day.planKcal} kcal")
        }
        return sb.toString()
    }

    fun fmt1(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else ((v * 10).roundToInt() / 10.0).toString()
}
