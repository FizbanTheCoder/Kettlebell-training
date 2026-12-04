# Droga S&S

Prywatna aplikacja na Androida do programu Kettlebell Simple & Sinister: prowadzona sesja
(rozgrzewka, 10 × 10 swingów, 10 wstawań tureckich), progresja krokami, test na czas,
dziennik i waga ciała. Nieoficjalna, niezwiązana ze StrongFirst.

## Instalacja na telefonie

1. Wejdź w **Releases** tego repozytorium i pobierz plik `DrogaSS-…apk`.
2. Otwórz plik na telefonie i zezwól na instalację z tego źródła.
3. Aktualizacja: pobierz nowszy plik i zainstaluj na starszą wersję. Dziennik zostaje.

Każdy push do gałęzi `droga-ss` buduje nowy APK (GitHub Actions) i publikuje go w Releases.

## Budowa

- Cała aplikacja to jeden plik: `app/src/main/assets/index.html` (bez zależności, działa offline).
- `MainActivity.java` to cienka powłoka WebView: trwały zapis dziennika w pamięci aplikacji,
  udostępnianie kopii danych, niewygaszanie ekranu w trakcie sesji.
- Klucz podpisu `keystore/app.jks` jest w repozytorium celowo: dzięki niemu każda kolejna
  wersja instaluje się na poprzednią. To wystarcza dla prywatnej aplikacji instalowanej z pliku.

Lokalnie: `./gradlew assembleRelease` (JDK 17, Android SDK 35).
