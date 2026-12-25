# FancyMenu Music Bridge: krótka instrukcja

English: [en/INSTALLATION.md](en/INSTALLATION.md)

Mod pokazuje w menu Minecrafta utwór, który właśnie gra na Twoim komputerze: okładkę, tytuł, wykonawcę i czas.
Można nim też zatrzymać muzykę albo przełączyć utwór.

## Czego potrzebujesz

- Windows 10 (1903 lub nowszy) albo Windows 11. Na innych systemach mod nie pokaże muzyki.
- Minecraft 1.20.1 z Forge 47.
- Mody FancyMenu 3.11.2 (lub nowszy z serii 3), Konkrete i Melody. FancyMenu bez nich się nie uruchomi.
- Apple Music, Spotify albo przeglądarkę, w której gra muzyka.

## Instalacja

1. Zamknij grę.
2. Skopiuj plik `fmmusicbridge-0.4.0.jar` do folderu `mods` swojego profilu. W Modrinth App: profil → „⋮” →
   „Open folder”, a tam folder `mods`. Starszą wersję tego moda usuń.
3. Uruchom grę.

## Włączenie odtwarzacza

1. Włącz muzykę, np. w Spotify.
2. W menu głównym wybierz „Mody” → „FancyMenu Music Bridge” → „Konfiguracja” (po angielsku „Mods” → … → „Config”). W drugiej linii u góry powinien być
   Twój odtwarzacz i tytuł utworu.
3. Klikaj przycisk „Menu główne” („Main Menu”), aż pojawi się miejsce, które Ci pasuje, np. „Obok menu” albo
   „Prawy górny”. Tak samo działa „Menu pauzy”.
4. Kliknij „Gotowe” („Done”).

Opcjonalnie:
- „Styl” zmienia wygląd na świąteczny albo zwykły.
- „Pokaż w grze” włącza mały odtwarzacz podczas gry. W ekwipunku, przy stole rzemieślniczym i skrzyniach zamienia się on w
  kartę z przyciskami nad oknem. „Miejsce przy oknie” zmienia krawędź, a osobne przyciski wyłączają kartę w wybranych
  oknach i na czacie.
- „Pokazuj: Główny odtwarzacz” znaczy, że Apple Music i Spotify są ważniejsze niż film w przeglądarce. „Kolejność” to
  zmienia.
- Skróty klawiszowe (pauza, następny, poprzedni) przypiszesz w „Ustawienia” → „Sterowanie” → „Przypisane klawisze”, w grupie
  „FancyMenu Music Bridge”. Na początku żaden nie jest przypisany.

## Antywirus

Mod uruchamia mały program pomocniczy `fmmb-smtc-helper.exe` z folderu `%LOCALAPPDATA%\FancyMenuMusicBridge`. Program
odczytuje z Windows, co gra, i przekazuje Twoje kliknięcia. Nie łączy się z internetem i kończy działanie razem z grą.

Program nie ma podpisu cyfrowego, więc antywirus może zapytać, czy go uruchomić. Jeśli ufasz temu modowi, zezwól
na ten jeden program. Nie wyłączaj całego antywirusa, nie jest to potrzebne. Potem w „Konfiguracja” kliknij
„Odśwież” („Refresh”).

## Gdy coś nie działa

| Komunikat w „Konfiguracja” | Co zrobić |
|---|---|
| Brak odtwarzacza | Włącz utwór w Apple Music, Spotify lub przeglądarce. |
| Antywirus lub Windows blokuje pomocnika | Zezwól na `fmmb-smtc-helper.exe` w antywirusie i kliknij „Odśwież”. |
| Obce pliki obok pomocnika | Zamknij grę, usuń folder `%LOCALAPPDATA%\FancyMenuMusicBridge` (wpisz tę ścieżkę w pasku Eksploratora) i uruchom grę. Mod zapisze program od nowa. |
| Nie można zapisać pomocnika | Zwolnij trochę miejsca na dysku C i kliknij „Odśwież”. |
| Pomocnik nie działa | Kliknij „Odśwież”, a jeśli to nie pomoże, uruchom grę ponownie. |

Przeglądarka nie zdradza, która karta gra, więc film na YouTube też pojawi się jako „muzyka”, gdy nie gra Apple Music ani
Spotify.

Cienki pasek postępu znaczy, że aplikacja nie pozwala przewijać. Tak często robi Apple Music.

## Usuwanie

1. Zamknij grę.
2. Usuń z folderu `mods` plik `fmmusicbridge-….jar`.
3. Jeśli chcesz usunąć wszystko, usuń jeszcze:
   - w folderze profilu: `config\fmmusicbridge-client.toml`, folder `config\fancymenu\assets\fmmusicbridge` oraz
     pliki `config\fancymenu\customization\music_player_main_menu.txt` i `music_player_pause_menu.txt`;
   - folder `%LOCALAPPDATA%\FancyMenuMusicBridge`.

Jeśli odtwarzacz dodano do własnego układu FancyMenu, usuń go najpierw w edytorze układów.
