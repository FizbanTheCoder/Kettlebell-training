# Dieta 7 kroków (Android)

Natywna aplikacja Android (Kotlin + Jetpack Compose) wspierająca dietę z rozdziału żywieniowego *More Kettlebell Muscle* (G. Neupert) – 7 kroków do redukcji, dostosowanych do polskich produktów.

- **Asystent (ekran startowy)** – piszesz, dyktujesz albo robisz zdjęcie (produkt, etykieta z tabelą, paragon, talerz). AI prowadzi lodówkę i dziennik: „kupiłem” → produkt do lodówki z wartościami z etykiety; „zjadłem 250 g indyka” → wpis liczony z etykiety i odjęty z lodówki. Po każdej wiadomości mówi, czego brakuje / co za dużo, i proponuje posiłek z lodówki z gramaturą. Przycisk „Cofnij” odwraca ostatnie zmiany.
- **Lodówka** – co masz w domu, ile zostało, wartości na 100 g / szt.; ręczna edycja.
- **Dzień** – wynik X/7, seria „czystych” dni, przełącznik „trening tego dnia” (otwiera okno na skrobię po treningu, domyślnie 50 g), liczniki białka, kalorii, skrobi, warzyw i wody, omega-3, waga.
- **Dodaj** – gotowe posiłki pod zasady (jajecznica ze szpinakiem, indyk mielony z warzywami, indyk z batatem po treningu), produkty białkowe, warzywa, tłuszcze, skrobia i własny wpis. Skrobia w dzień bez treningu lub ponad limit wymaga potwierdzenia.
- **Zakupy** – lista z planu: za każdym razem wybierasz liczbę dni (bez wartości domyślnej) i ile z nich treningowych, ustawiasz talerze dziennie; składniki sumują się i zaokrąglają do sklepowych ilości. Opcjonalnie jadłospis + lista z AI. Odhaczanie, dopisywanie ręczne, wysyłanie listy jako tekst.
- **Historia** – ostatnie 7 dni, wykres wagi, lista dni, eksport CSV.

Cele: woda ≈ 0,5 uncji na funt masy ciała (przeliczana po zapisaniu wagi), białko i limit kalorii ustawiane ręcznie (w ustawieniach widać też wartość „książkową” 1 g/funt). Wartości produktów są przybliżone.

## Asystent AI (MiniMax, opcjonalnie)
Klucz API wpisuje się w ustawieniach (⚙) – jest szyfrowany kluczem z Android Keystore i nigdy nie trafia do kodu ani repo. Endpoint zgodny z OpenAI: `{adres}/v1/chat/completions`, domyślnie `https://api.minimax.io` i `MiniMax-M3`.
- **✨ AI w zakładce Dodaj** – opis tekstem/dyktowaniem lub zdjęcie talerza → lista pozycji z białkiem, kcal, skrobią, warzywami; zatwierdzasz zaznaczone.
- **Co zjeść?** – 2 propozycje posiłku pod zasady, z tego co wpiszesz jako zawartość lodówki.
- **Przegląd tygodnia** w Historii – ocena 7 dni i jedna zmiana na kolejny tydzień.
Bez klucza aplikacja działa w pełni offline.

## Instalacja
Push na gałąź `dieta-7-krokow` buduje APK w GitHub Actions i publikuje go w **Releases** (tag `dieta-N`). Identyfikator `pl.fizban.dieta` – instaluje się obok aplikacji treningowych.
