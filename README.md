# Kettlebell Plan (Android)

Natywna aplikacja Android (Kotlin + Jetpack Compose) prowadząca przez plan:

**3 cykle × (tydzień testowy → Kettlebell Burn EXTREME 4 tyg. → tydzień testowy → The Giant X1/X2/X3 8 tyg. → tydzień testowy → Kettlebell MAXIMORUM 12 tyg.)** – 81 tygodni.

- **Dziś** – trening dnia z obciążeniami, dieta dnia z odhaczaniem porcji, waga
- **Plan** – kalendarz miesięczny, etapy, nadrabianie zaległych sesji
- **Trening** – timer sesji, licznik serii z drabinkami (A1/A2 naprzemiennie), stoper przerwy, rozgrzewka 5×60 s, prysznic kontrastowy, schłodzenie
- **Dieta** – metoda pięści z programów, dostosowana do polskich produktów, przepisy na bazie mielonego indyka, lista zakupów
- **Dziennik** – statystyki (realizacja planu, objętość tygodniowa, rekordy, postęp), historia treningów, waga z wykresem, eksport CSV

## Instalacja
Każdy push na `main` buduje APK w GitHub Actions i publikuje go w zakładce **Releases**. Pobierz `KettlebellPlan-*.apk` na telefonie i zainstaluj. Kolejne wersje instalują się na poprzedniej (ten sam klucz podpisu) – dane zostają.

## Budowanie lokalnie
Android Studio → Open → ten folder, albo `./gradlew :app:assembleRelease` (JDK 17, Android SDK 35).
