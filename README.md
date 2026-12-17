# Dieta 7 kroków (Android)

Natywna aplikacja Android (Kotlin + Jetpack Compose) wspierająca dietę z rozdziału żywieniowego *More Kettlebell Muscle* (G. Neupert) – 7 kroków do redukcji, dostosowanych do polskich produktów.

- **Dzień** – wynik X/7, seria „czystych” dni, przełącznik „trening tego dnia” (otwiera okno na skrobię po treningu, domyślnie 50 g), liczniki białka, kalorii, skrobi, warzyw i wody, omega-3, waga.
- **Dodaj** – gotowe posiłki pod zasady (jajecznica ze szpinakiem, indyk mielony z warzywami, indyk z batatem po treningu), produkty białkowe, warzywa, tłuszcze, skrobia i własny wpis. Skrobia w dzień bez treningu lub ponad limit wymaga potwierdzenia.
- **Historia** – ostatnie 7 dni, wykres wagi, lista dni, eksport CSV.

Cele: woda ≈ 0,5 uncji na funt masy ciała (przeliczana po zapisaniu wagi), białko i limit kalorii ustawiane ręcznie (w ustawieniach widać też wartość „książkową” 1 g/funt). Wartości produktów są przybliżone.

## Instalacja
Push na gałąź `dieta-7-krokow` buduje APK w GitHub Actions i publikuje go w **Releases** (tag `dieta-N`). Identyfikator `pl.fizban.dieta` – instaluje się obok aplikacji treningowych.
