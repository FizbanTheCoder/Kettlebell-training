package pl.fizban.kettlebell.data

enum class DietType { MODERATE, PSMF, REFEED, FAST, FIST_TRAIN, FIST_REST, ZERO_STARCH }

data class DietDay(
    val type: DietType,
    val title: String,
    val meals: Int,
    val protein: Int,
    val starch: Int,
    val veg: String,
    val info: List<String>
) {
    val trackable: Boolean get() = meals > 0
    val summary: String
        get() = when (type) {
            DietType.FAST -> "Post – bez jedzenia, tylko woda / herbata / kawa bez cukru"
            DietType.REFEED -> "Normalne porcje ulubionego jedzenia, bez obżarstwa"
            else -> buildString {
                append("$meals posiłki × (")
                append("$protein pięść białka")
                if (starch > 0) append(" + $starch pięść skrobi")
                append(" + $veg pięści warzyw)")
            }
        }
}

data class Recipe(
    val name: String,
    val portions: String,
    val tags: String,
    val ingredients: List<String>,
    val steps: List<String>
)

object Diet {

    const val FIST_INFO = "1 pięść białka ≈ 150–200 g surowego mięsa lub ryby (ok. 30–40 g białka). " +
        "1 pięść skrobi ≈ ugotowana porcja wielkości pięści. Warzyw zielonych możesz jeść więcej."

    fun forDay(st: Stage, local: Int, day: Int, training: Boolean, fasting: Boolean): DietDay {
        return when (st.kind) {
            StageKind.KBE -> when (day) {
                1, 3, 5 -> moderate()
                2, 4 -> psmf()
                6 -> refeed("Dzień „cheat” z KBE – jedz to, na co masz ochotę, do komfortowej sytości. Nie objadaj się.")
                else -> if (fasting) fast(kbe = true) else psmf()
            }
            StageKind.MAX -> when (day) {
                6 -> if (fasting) fast(kbe = false) else fistRest()
                7 -> refeed("Refeed po poście – normalne porcje ulubionych potraw (pizza, burger, lody – ale jedna porcja, nie trzy).")
                else -> {
                    val block = (local / 14) % 2
                    if (block == 0) zeroStarch() else if (training) fistTrain() else fistRest()
                }
            }
            StageKind.GIANT, StageKind.TEST -> when (day) {
                6 -> if (fasting) fast(kbe = false) else fistRest()
                7 -> refeed("Refeed – normalne porcje ulubionych potraw, bez objadania się.")
                else -> if (training) fistTrain() else fistRest()
            }
        }
    }

    private fun moderate() = DietType.MODERATE.let {
        DietDay(
            it, "Dzień umiarkowanych węglowodanów (KBE)", 4, 1, 1, "1",
            listOf(
                "4 posiłki. Każdy: 1 pięść białka + 1 pięść skrobi + 1 pięść zielonych warzyw.",
                "Te dni wypadają z ciężkimi sesjami siłowymi – węglowodany dają paliwo.",
                "Jedz głównie wokół treningu: posiłek 1–2 h przed, potem 30–60 min, 90–120 min i 3–5 h po treningu."
            )
        )
    }

    private fun psmf() = DietDay(
        DietType.PSMF, "PSMF – białko + warzywa (KBE)", 3, 1, 0, "1",
        listOf(
            "3 posiłki (max 4). Każdy: 1 pięść białka + 1 pięść zielonych warzyw. Zero skrobi.",
            "W ciągu dnia dodaj: 1 łyżkę oleju kokosowego i 1 łyżkę tranu / oleju rybiego.",
            "Białko chude: mielony indyk, pierś, białe ryby, białka jaj."
        )
    )

    private fun refeed(text: String) = DietDay(
        DietType.REFEED, "Refeed / dzień wolny od diety", 0, 0, 0, "0",
        listOf(text, "Psychiczny oddech i podbicie leptyny – po nim wracasz do planu.")
    )

    private fun fast(kbe: Boolean) = DietDay(
        DietType.FAST, if (kbe) "Post (KBE)" else "Post 24–36 h (opcjonalny)", 0, 0, 0, "0",
        buildList {
            add("Bez jedzenia. Woda, herbata, czarna kawa bez cukru. Dbaj o sól/elektrolity.")
            if (kbe) add("Program KBE zaleca w tym dniu aminokwasy BCAA (ochrona mięśni).")
            add("Jeśli pojawią się zawroty głowy, osłabienie lub kołatanie serca – przerwij post i zjedz posiłek białkowy.")
            add("Post możesz wyłączyć w Ustawieniach – wtedy ten dzień będzie dniem białko + warzywa.")
        }
    )

    private fun fistTrain() = DietDay(
        DietType.FIST_TRAIN, "Metoda pięści – dzień treningowy", 4, 1, 1, "2",
        listOf(
            "4 posiłki co 4–5 h. Każdy: 1 pięść białka + 1 pięść skrobi + 2 pięści warzyw.",
            "Zero słodyczy i cukru. Owoc lub szklanka jagód = 1 pięść skrobi.",
            "Nie dodawaj tłuszczu – białko ma go wystarczająco."
        )
    )

    private fun fistRest() = DietDay(
        DietType.FIST_REST, "Metoda pięści – dzień bez treningu", 4, 1, 0, "2–3",
        listOf(
            "4 posiłki. Każdy: 1 pięść białka + 2–3 pięści warzyw. Zero skrobi.",
            "Nie dodawaj tłuszczu do potraw."
        )
    )

    private fun zeroStarch() = DietDay(
        DietType.ZERO_STARCH, "Szybka redukcja – bez skrobi (14 dni)", 4, 1, 0, "2–3",
        listOf(
            "Maximorum – szybka utrata tłuszczu, faza 1: przez 14 dni każdy posiłek to 1 pięść białka + 2–3 pięści warzyw.",
            "Potem 14 dni metody pięści (skrobia tylko w dni treningowe) i znowu na zmianę.",
            "Zero słodyczy, pieczywa, cukru, alkoholu."
        )
    )

    // ------------------------------------------------------------ Polish food lists
    val protein = listOf(
        "★ Mielony indyk (z piersi lub udźca, bez skóry) – podstawa planu",
        "Filet z piersi indyka / kurczaka",
        "Chuda wołowina: ligawa, polędwica, mielona wołowina 5–10% tł.",
        "Białe ryby: dorsz, mintaj, morszczuk, pstrąg; tuńczyk w sosie własnym",
        "Jajka – KBE: 6 białek na 1 całe jajko (gotowe białka w kartonie też OK)",
        "Twaróg chudy, serek wiejski lekki, skyr naturalny",
        "Odżywka białkowa (gdy brak czasu)"
    )
    val starch = listOf(
        "Ziemniaki (gotowane, pieczone – bez tłuszczu)",
        "Bataty",
        "Kasza gryczana, jaglana, pęczak",
        "Płatki owsiane górskie",
        "Fasola (czerwona, biała, Jaś), ciecierzyca, soczewica",
        "Ryż brązowy / basmati, komosa ryżowa",
        "Owoc lub szklanka jagód / truskawek = 1 pięść skrobi"
    )
    val veg = listOf(
        "Brokuł, kalafior, brukselka",
        "Fasolka szparagowa (świeża lub mrożona)",
        "Szpinak, rukola, sałaty",
        "Kapusta biała, włoska, pekińska, kiszona",
        "Ogórki świeże i kiszone",
        "Cukinia, szparagi (sezon), seler naciowy, rzodkiewka",
        "Mrożonki warzywne bez sosów – szybkie i tanie"
    )
    val avoid = listOf(
        "Białe pieczywo, bułki, drożdżówki",
        "Słodycze, ciastka, słodzone napoje i soki",
        "Alkohol (najwyżej w dzień refeed)",
        "Panierki, smażenie na głębokim tłuszczu, majonez, gotowe sosy",
        "Wszystko powyższe jest OK tylko w dzień refeed – w rozsądnej ilości"
    )

    val recipes = listOf(
        Recipe(
            "Gotowany zapas mielonego indyka (batch)", "6–8 porcji", "B · baza na 2–3 dni",
            listOf("1,5 kg mielonego indyka", "2 cebule", "przyprawy: sól, pieprz, papryka wędzona, czosnek granulowany, majeranek"),
            listOf(
                "Podsmaż cebulę na suchej patelni z odrobiną wody.",
                "Dodaj mięso, rozbijaj łopatką, smaż 12–15 min aż straci różowy kolor.",
                "Dopraw, podziel na porcje wielkości pięści (ok. 150 g po usmażeniu), trzymaj w lodówce 3 dni.",
                "Każdą porcję łącz z warzywami (i skrobią w dni węglowe) z listy."
            )
        ),
        Recipe(
            "Klopsiki z indyka w sosie pomidorowym + fasolka", "2 porcje", "B + W (+ S: kasza gryczana)",
            listOf("400 g mielonego indyka", "1 białko jaja", "passata 300 ml", "czosnek, bazylia, sól, pieprz", "400 g fasolki szparagowej"),
            listOf(
                "Wymieszaj mięso z białkiem i przyprawami, uformuj klopsiki.",
                "Gotuj 15 min w passacie z czosnkiem pod przykryciem.",
                "Fasolkę ugotuj na parze 8 min.",
                "W dzień węglowy dodaj pięść ugotowanej kaszy gryczanej."
            )
        ),
        Recipe(
            "Bigos fit z indykiem", "4 porcje", "B + W",
            listOf("600 g mielonego indyka", "500 g kapusty kiszonej", "300 g świeżej kapusty", "cebula", "liść laurowy, ziele angielskie, kminek, pieprz", "1 łyżka koncentratu pomidorowego"),
            listOf(
                "Kapustę kiszoną odciśnij, świeżą poszatkuj, duś razem 30 min z przyprawami.",
                "Mięso podsmaż z cebulą bez tłuszczu, dodaj do kapusty z koncentratem.",
                "Duś jeszcze 20 min. Najlepszy na drugi dzień – idealny do pudełek."
            )
        ),
        Recipe(
            "Leniwe gołąbki z indyka (bez ryżu)", "4 porcje", "B + W (+ S: ryż w dzień węglowy)",
            listOf("600 g mielonego indyka", "1/2 główki kapusty", "cebula", "passata 500 ml", "sól, pieprz, majeranek"),
            listOf(
                "Kapustę poszatkuj i sparz, odciśnij.",
                "Wymieszaj z mięsem, cebulą i przyprawami, uformuj kotlety.",
                "Ułóż w naczyniu, zalej passatą, piecz 40 min w 180°C.",
                "W dzień węglowy podaj z pięścią ryżu albo ziemniaków."
            )
        ),
        Recipe(
            "Indyk po meksykańsku z fasolą", "3 porcje", "B + S + W",
            listOf("450 g mielonego indyka", "1 puszka czerwonej fasoli (odsączonej)", "2 papryki", "1 cukinia", "pomidory z puszki", "kumin, papryka ostra, czosnek"),
            listOf(
                "Podsmaż mięso z przyprawami.",
                "Dodaj pokrojoną paprykę i cukinię, duś 5 min.",
                "Dodaj pomidory i fasolę, gotuj 10 min.",
                "Fasola to skrobia – danie tylko na dni węglowe / treningowe."
            )
        ),
        Recipe(
            "Kotlety mielone z piekarnika + ziemniaki + mizeria", "2 porcje", "B + S + W",
            listOf("400 g mielonego indyka", "1 białko", "cebula, czosnek, sól, pieprz", "2 pięści ugotowanych ziemniaków", "2 ogórki, jogurt naturalny/skyr, koper"),
            listOf(
                "Uformuj kotlety z mięsa, białka i przypraw.",
                "Piecz na papierze 20–25 min w 200°C (bez panierki i tłuszczu).",
                "Mizeria na skyrze zamiast śmietany.",
                "Polski obiad niedzielny w wersji redukcyjnej."
            )
        ),
        Recipe(
            "Kasza gryczana z indykiem, pieczarkami i szpinakiem", "2 porcje", "B + S + W",
            listOf("300 g mielonego indyka", "250 g pieczarek", "100 g szpinaku", "2 pięści ugotowanej kaszy gryczanej", "cebula, sos sojowy, pieprz"),
            listOf(
                "Podsmaż indyka z cebulą, dodaj pokrojone pieczarki.",
                "Gdy odparują, dodaj szpinak i odrobinę sosu sojowego.",
                "Wymieszaj z kaszą."
            )
        ),
        Recipe(
            "Leczo z indykiem i cukinią", "3 porcje", "B + W",
            listOf("450 g mielonego indyka", "2 cukinie", "2 papryki", "cebula", "pomidory z puszki", "papryka słodka i ostra"),
            listOf(
                "Podsmaż mięso z cebulą.",
                "Dodaj warzywa pokrojone w kostkę i pomidory.",
                "Duś 20 min, dopraw paprykami."
            )
        ),
        Recipe(
            "Omlet białkowy ze szpinakiem", "1 porcja", "B + W (śniadanie)",
            listOf("6 białek + 1 całe jajko", "garść szpinaku", "pomidor, szczypiorek", "sól, pieprz"),
            listOf(
                "Roztrzep jajka, dodaj szpinak.",
                "Smaż na patelni z powłoką bez tłuszczu pod przykryciem.",
                "Podaj z pomidorem i szczypiorkiem."
            )
        ),
        Recipe(
            "Twaróg ze szczypiorkiem i rzodkiewką", "1 porcja", "B + W (szybki posiłek)",
            listOf("200–250 g chudego twarogu lub serka wiejskiego", "rzodkiewki, ogórek, szczypiorek", "sól, pieprz"),
            listOf("Wymieszaj twaróg z posiekanymi warzywami i przyprawami. Gotowe w 3 minuty.")
        )
    )

    val shoppingList = listOf(
        "Białko" to listOf(
            "Mielony indyk – 3 kg",
            "Pierś z kurczaka / indyka – 1 kg",
            "Ryba biała (dorsz / mintaj) – 0,5 kg",
            "Jajka – 20 szt. (lub białka w kartonie 1 l)",
            "Twaróg chudy / serek wiejski – 1 kg",
            "Skyr naturalny – 4 szt."
        ),
        "Skrobia (tylko dni węglowe)" to listOf(
            "Ziemniaki – 2 kg",
            "Kasza gryczana – 0,5 kg",
            "Płatki owsiane – 0,5 kg",
            "Czerwona fasola – 2 puszki"
        ),
        "Warzywa" to listOf(
            "Brokuł / kalafior mrożony – 3 opak.",
            "Fasolka szparagowa mrożona – 2 opak.",
            "Kapusta kiszona – 1 kg",
            "Kapusta biała – 1 główka",
            "Szpinak – 2 opak.",
            "Ogórki, rzodkiewki, sałata",
            "Papryka, cukinia",
            "Passata / pomidory z puszki – 3 szt."
        ),
        "Inne" to listOf(
            "Olej kokosowy (KBE)",
            "Tran / olej rybi (KBE)",
            "Przyprawy: majeranek, papryka wędzona, czosnek, kumin",
            "Herbata, kawa, woda mineralna"
        )
    )

    val mealTiming = listOf(
        "Trening rano: posiłek 5:00 · trening 6:30–7:00 · posiłki 8:00, 9:30, 12:00",
        "Trening w południe: 11:00 · trening 12:30–13:00 · 14:00, 15:30, 18:00–20:00",
        "Trening wieczorem: 15:30 · trening 17:00–17:30 · 18:30, 20:00, 21:00–22:00 (dwa ostatnie możesz połączyć)"
    )

    val programRules = listOf(
        "Kettlebell Burn EXTREME (4 tyg.)" to listOf(
            "Dni 1, 3, 5: umiarkowane węglowodany – 4 posiłki (białko + skrobia + warzywa).",
            "Dni 2, 4: PSMF – 3 posiłki (białko + warzywa) + łyżka oleju kokosowego + łyżka tranu.",
            "Dzień 6: cheat/refeed – jedz, na co masz ochotę, do sytości.",
            "Dzień 7: post (opcjonalny w aplikacji).",
            "Po każdym treningu: 10 min rozluźnienia + 10 min prysznica kontrastowego (30 s zimna / 60 s ciepła) lub zimnego."
        ),
        "The Giant X (8 tyg.)" to listOf(
            "Program mówi krótko: chcesz schudnąć – jedz mniej.",
            "W aplikacji: metoda pięści z Maximorum (4 posiłki), skrobia tylko w dni treningowe.",
            "Sobota: post (opcjonalny), niedziela: refeed."
        ),
        "Kettlebell MAXIMORUM (12 tyg.)" to listOf(
            "Cel: szybka redukcja. 14 dni bez skrobi ↔ 14 dni metody pięści, na zmianę.",
            "4 posiłki dziennie, 4 pięści białka dziennie – nie mniej.",
            "Raz w tygodniu post 24–36 h (opcjonalny), następnego dnia refeed.",
            "Nie dodawaj tłuszczu do potraw."
        )
    )
}
