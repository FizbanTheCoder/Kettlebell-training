# Clean ’Em Up 2.0 (Android)

Natywna aplikacja Android (Kotlin + Jetpack Compose) do programu **Clean ’Em Up 2.0** z *More Kettlebell Muscle* (G. Neupert): dwa odważniki, ciężar = 10RM wyciskania, 9 tygodni × 3 dni.

## Liczenie czasu
- **Seria** = cały kompleks dnia jednym ciągiem, po 6 powtórzeń. Stoper liczy w górę od START, kończysz przyciskiem **KONIEC SERII**.
- **Przerwa** = czas serii × proporcja tygodnia: ×2 (tyg. 1–3), ×1,5 (tyg. 4–6), ×1 (tyg. 7–9). Odliczanie z sygnałem 10 s przed końcem i 3-2-1.
- Następna seria startuje automatycznie (można wyłączyć), jest „Cofnij koniec serii” na przypadkowe stuknięcie i „Pomiń przerwę”.
- Czas oparty na `elapsedRealtime` – nie rozjeżdża się, ekran nie gaśnie w trakcie sesji.

## Ekrany
- **Start** – ciężar 2 × kg, następna sesja z kompleksem, siatka planu 9 × 3, ustawienia.
- **Trening** – fazy kolorami: przygotowanie / praca / przerwa, porównanie z poprzednią sesją tego samego dnia.
- **Dziennik** – czasy serii i przerw, wykres średniego czasu serii dla każdego dnia, eksport CSV.

## Instalacja
Push na gałąź `clean-em-up` buduje APK w GitHub Actions i publikuje go w **Releases** (tag `clean-em-up-N`). Aplikacja ma własny identyfikator (`pl.fizban.cleanemup`), więc instaluje się obok Kettlebell Plan i Drogi S&S.
