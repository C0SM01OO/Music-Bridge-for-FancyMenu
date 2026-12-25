# Instalacja

English: [en/INSTALLATION.md](en/INSTALLATION.md)

Krótka wersja, bez szczegółów technicznych: [DLA_ZNAJOMYCH.md](DLA_ZNAJOMYCH.md).

## Wymagania

| Co | Wersja |
|---|---|
| System | Windows 10 1903 lub nowszy albo Windows 11 |
| Minecraft | 1.20.1 |
| Forge | 47.4.0 lub nowszy z serii 47 (mod zbudowano z 47.4.29) |
| FancyMenu | 3.11.2 lub nowszy z serii 3 (mod zbudowano z 3.11.2) |
| Konkrete, Melody | wymaga ich FancyMenu (użyto 1.8.0 i 1.0.3) |

Mod działa tylko w grze. Serwer go nie potrzebuje.

## Modrinth App

1. Zrób kopię profilu, w którym chcesz przetestować mod.
2. Otwórz folder kopii, a w nim `mods`.
3. Usuń starszą wersję moda, jeśli tam jest, i skopiuj plik `fmmusicbridge-0.4.0.jar`.
4. Uruchom grę i włącz muzykę.
5. Otwórz „Mods” → „FancyMenu Music Bridge” → „Config”. Górne linie pokazują odtwarzacz i stan połączenia.
6. Klikaj tam „Main Menu”, aż zobaczysz wybrany róg, np. „Top Right”, i wybierz „Done”. Odtwarzacz jest teraz w menu
   głównym.

W innych launcherach wystarczy skopiować plik do folderu `mods`. Inne ekrany i własny wygląd opisuje
[FANCYMENU.md](FANCYMENU.md), a wszystkie ustawienia [CONFIGURATION.md](CONFIGURATION.md).

## Program pomocniczy

Mod zapisuje i uruchamia program `fmmb-smtc-helper.exe` w `%LOCALAPPDATA%\FancyMenuMusicBridge`. Program odczytuje
odtwarzacze przez Windows, nie łączy się z internetem i kończy się razem z grą. Nie ma podpisu cyfrowego, dlatego
antywirus może o niego zapytać lub go zablokować. Ekran ustawień pokazuje wtedy komunikat. Po zezwoleniu na program
kliknij tam „Refresh”. Mod ponawia próbę najwyżej raz na minutę.

Nie trzeba wyłączać antywirusa: wystarczy zezwolić na ten jeden program. Jeśli ekran ustawień pisze o obcych plikach obok
pomocnika, zamknij grę i usuń folder `%LOCALAPPDATA%\FancyMenuMusicBridge`. Mod zapisze program od nowa przy następnym
uruchomieniu. Mod nie uruchamia pomocnika z folderu, w którym leży coś jeszcze, bo Windows mógłby wczytać te pliki razem
z nim.

## Aktualizacja i usuwanie

Przy aktualizacji usuń z `mods` stary plik i skopiuj nowy. Nazwa zawiera numer wersji, więc nowy plik nie zastąpi starego.
Jeśli zostaną oba, Forge wczyta nowszą wersję. Ustawienia zostają, a mod sam wymienia program pomocniczy.

Aby usunąć wszystko, usuń ze swoich układów FancyMenu elementy z muzyką, a potem:

- `mods\fmmusicbridge-….jar`,
- `config\fancymenu\customization\music_player_main_menu.txt` i `music_player_pause_menu.txt`,
- `config\fmmusicbridge-client.toml`,
- `config\fancymenu\assets\fmmusicbridge`,
- `%LOCALAPPDATA%\FancyMenuMusicBridge`.

## Ograniczenia

- **Odtwarzacze:** mod rozpoznaje Apple Music, Spotify i przeglądarki Chrome, Edge, Brave, Opera, Vivaldi i Firefox.
  Pomija inne programy, np. odtwarzacze filmów.
- **Przeglądarki:** Windows nie zdradza, która strona gra. Film na YouTube wygląda więc tak samo jak muzyka.
- **Możliwości zależą od odtwarzacza:** pokazuje tylko to, co przekazuje Windows. Apple Music nie pozwalało w badanym
  utworze przewijać ani wrócić do poprzedniego. Głośności, kolejki i tekstów piosenek Windows nie udostępnia.
- **Sprawdzone w grze:** Apple Music i YouTube, a z funkcji m.in. okładki, przyciski, skróty, skala interfejsu, karta przy oknach,
  czat, suwak i zapis ustawień. Niesprawdzone: Spotify, inne przeglądarki, Windows 10 i JEI.
- **Inne systemy:** poza Windows mod ma się wczytać, ale nie pokaże muzyki (niesprawdzone).
- **Nowsze FancyMenu:** jeśli zmieni się jego wewnętrzny kod, muzyka w układach może przestać działać. Gra uruchomi się
  mimo to, a powód będzie w logu.
