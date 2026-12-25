# Ustawienia

English: [en/CONFIGURATION.md](en/CONFIGURATION.md)

Najczęstsze ustawienia zmienisz w grze: „Mods” → „FancyMenu Music Bridge” → „Config”. Na górze ekranu widać bieżący
odtwarzacz i stan połączenia. Niżej są najważniejsze ustawienia, a techniczne na samym dole listy.

| Na ekranie | W pliku |
|---|---|
| Main Menu, Pause Menu | nie tutaj, lecz w [układach FancyMenu](FANCYMENU.md#menu-główne-i-menu-pauzy) |
| Style | `look.style` |
| Covers | `covers.enabled` |
| Animations | `look.animations` |
| Twinkling Lights | `look.twinkle` |
| Show in the Game | `hud.enabled` |
| When, Visible for | `hud.mode`, `hud.seconds` |
| Corner, Distance to Side, Distance to Edge | `hud.corner`, `hud.offsetX`, `hud.offsetY` |
| Size, Opacity | `hud.scalePercent`, `hud.opacityPercent` |
| Chat, Inventory, Crafting Table, Chests and Others | `screens.chat`, `screens.inventory`, `screens.crafting`, `screens.containers` |
| Place at the Window | `screens.place` |
| Show, Order | `source.mode`, `source.tieBreakOrder` |
| Player | `source.preferredSource`, „Automatic” to `NONE` |
| Only This Player | odwrotność `source.autoSelect` |
| Music Bridge | `behavior.enabled` |
| Keep Last Track | `behavior.noSession`: `KEEP_LAST_TRACK` lub `SHOW_FALLBACK` |
| Separate Album | `display.splitArtistAlbum` |
| Smooth Position | `display.interpolatePosition` |
| Detailed Log | `behavior.diagnosticLogging` |

Wszystkie ustawienia są w pliku `config/fmmusicbridge-client.toml`, który powstaje przy pierwszym uruchomieniu gry.
Zmiany w nim działają zwykle od razu, bez ponownego uruchamiania. Wyjątki i zachowanie przy błędach opisuje
[DEVELOPMENT.md](DEVELOPMENT.md).

## Wygląd: `look`

| Klucz | Domyślnie | Dozwolone | Działanie |
|---|---|---|---|
| `style` | `CHRISTMAS` | `NORMAL`, `CHRISTMAS` | Kolory i ozdoby. Dotyczy odtwarzaczy, które w edytorze nie mają własnego stylu |
| `animations` | `true` | `true`, `false` | Długie teksty się przewijają, a nowy utwór pojawia się łagodnie |
| `twinkle` | `true` | `true`, `false` | Migotanie lampek w stylu `CHRISTMAS`. Działa tylko z animacjami |

## Odtwarzacz w grze: `hud`

Mały odtwarzacz widoczny podczas gry, w kolorach wybranego stylu, bez lampek i śniegu. Nie ma przycisków, bo w grze nie
ma kursora. Znika przy F1 i F3 oraz w menu, a co się dzieje na czacie i przy oknach, opisuje [następna
część](#czat-i-okna-screens). FancyMenu nie może go zmieniać: układy FancyMenu dotyczą tylko ekranów, nie widoku gry.

| Klucz | Domyślnie | Dozwolone | Działanie |
|---|---|---|---|
| `enabled` | `false` | `true`, `false` | Pokazuje odtwarzacz podczas gry, na czacie i przy oknach. To samo robi skrót „Show/Hide Music Player” |
| `mode` | `ALWAYS` | `ALWAYS`, `AFTER_TRACK_CHANGE` | Zawsze, gdy gra muzyka, albo tylko przez chwilę po zmianie utworu |
| `seconds` | `5` | 1–60 | Jak długo widać go w trybie `AFTER_TRACK_CHANGE` |
| `corner` | `BOTTOM_RIGHT` | `TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT` | Róg ekranu |
| `offsetX`, `offsetY` | `4`, `4` | 0–200 | Odległość od boku i od górnej lub dolnej krawędzi, w jednostkach GUI |
| `scalePercent` | `100` | 50–200 | Wielkość. Litery mają zawsze całe piksele, a przy braku miejsca odtwarzacz sam się zmniejsza |
| `opacityPercent` | `100` | 10–100 | Krycie. Przy mniejszym widać przez niego grę |

Odtwarzacz nigdy nie wchodzi na środek ekranu: omija pasek przedmiotów z drugą ręką, zdrowie, głód i paski bossów.
W domyślnym rogu nie zasłania też czatu, efektów ani napisów dźwięków (sprawdzone na wymiarach z kodu gry,
nie w samej grze).

## Czat i okna: `screens`

Działa tylko z włączonym „Show in the Game”. Przy oknie z przedmiotami widać kartę z przyciskami, zawsze gdy jest muzyka,
niezależnie od `hud.mode`. Wielkość i krycie są wspólne z odtwarzaczem w grze.

| Klucz | Domyślnie | Dozwolone | Działanie |
|---|---|---|---|
| `chat` | `true` | `true`, `false` | Mały odtwarzacz zostaje na czacie, nad polem pisania |
| `inventory` | `true` | `true`, `false` | Karta przy ekwipunku, także w trybie kreatywnym |
| `crafting` | `true` | `true`, `false` | Karta przy stole rzemieślniczym |
| `containers` | `true` | `true`, `false` | Karta przy skrzyniach, piecach i wszystkich innych oknach z przedmiotami |
| `place` | `ABOVE` | `ABOVE`, `BELOW`, `LEFT`, `RIGHT`, `HUD` | Krawędź okna. `HUD`: zwykły mały odtwarzacz w rogu, bez przycisków |

- Karta przesuwa się razem z oknem, także po otwarciu księgi receptur.
- Omija księgę, efekty mikstur, zakładki trybu kreatywnego oraz przyciski i miejsca na przedmioty, także z innych modów. Gdy na
  wybranej krawędzi nie ma miejsca, przechodzi na przeciwną, a potem na pozostałe. Gdy nie ma go nigdzie, karty nie widać.
- Kliknięcie w kartę nie dociera do okna, więc trzymany przedmiot nie wypada. Wszystkie inne kliknięcia działają jak zwykle.
- **Inne mody:** listę przedmiotów JEI i podobne panele, które nie są przyciskami, karta może zasłonić. Pomaga wtedy inna
  krawędź. Tego nie sprawdzono w grze.

## Skróty klawiszowe

„Ustawienia” → „Sterowanie” → „Przypisane klawisze”, grupa „FancyMenu Music Bridge”: odtwarzanie/pauza, następny,
poprzedni utwór, następny odtwarzacz i pokaż/ukryj odtwarzacz w grze. Na początku żaden nie jest przypisany. Działają
tylko w samej grze, bez otwartego ekranu, więc nic się nie dzieje podczas pisania na czacie. Jedno naciśnięcie to jedna
komenda, także przy przytrzymaniu klawisza. Stan HUD zmieniony skrótem zostaje zapisany w pliku.

## Wybór odtwarzacza: `source`

- **Główny odtwarzacz** (`MAIN_PLAYER`): z tych, które grają, widać pierwszy w kolejności. Domyślnie Apple Music, potem
  Spotify, na końcu przeglądarka. Gdy muzyka stanie, po chwili pojawia się film, a gdy wróci, karta wraca do muzyki.
- **Ten, który gra** (`ACTIVE_PLAYER`): mod zostaje przy odtwarzaczu, który gra, nawet gdy włączysz
  inny.

Gdy nic nie gra, zostaje ostatni odtwarzacz. Akcja „Next Player” i przycisk „Show Next Player” wybierają odtwarzacz ręcznie
do końca gry.

| Klucz | Domyślnie | Dozwolone | Działanie |
|---|---|---|---|
| `autoSelect` | `true` | `true`, `false` | Mod sam wybiera odtwarzacz. `false`: tylko `preferredSource` |
| `mode` | `MAIN_PLAYER` | `MAIN_PLAYER`, `ACTIVE_PLAYER` | Sposób wyboru, opisany wyżej |
| `preferredSource` | `NONE` | `NONE`, `APPLE_MUSIC`, `SPOTIFY`, `BROWSER` | Ten odtwarzacz ma pierwszeństwo przed wszystkimi innymi, dopóki gra |
| `tieBreakOrder` | `APPLE_MUSIC`, `SPOTIFY`, `BROWSER` | każdy raz | Kolejność odtwarzaczy, także dla akcji „Next Player” |
| `refreshIntervalMs` | `1000` | 250–10000 | Co ile mod odczytuje odtwarzacz |
| `switchDelayMs` | `1500` | 0–10000 | Jak długo inny odtwarzacz musi być lepszy, zanim mod się przełączy |
| `stateHoldMs` | `1000` | 0–5000 | Jak długo zostaje ostatni stan, gdy odtwarzacz zniknie na chwilę |

Przy `autoSelect = false` trzeba podać `preferredSource`. Inaczej mod wybiera automatycznie i zapisuje ostrzeżenie w logu.

## Okładki: `covers`

| Klucz | Domyślnie | Dozwolone | Działanie |
|---|---|---|---|
| `enabled` | `true` | `true`, `false` | Pobieranie okładek |
| `mode` | `PNG_FILE` | `PNG_FILE`, `DYNAMIC_TEXTURE` | Plik PNG albo tekstura tylko w pamięci. Zmiana wymaga [zmiany w układzie](FANCYMENU.md#okładka), ale nie dla gotowego odtwarzacza |
| `directory` | `fmmusicbridge/covers` | katalog względny | Podkatalog `config/fancymenu/assets` na pliki PNG |
| `targetSizePx` | `256` | 32–1024 | Największy bok gotowej okładki. Mniejsze obrazy nie są powiększane |
| `maxSourceSizePx` | `2048` | 256–8192 | Większe obrazy są pomijane |
| `maxDataKiB` | `4096` | 64–4096 | Obrazy o większej ilości danych są pomijane |
| `cacheSize` | `32` | 2–500 | Ile okładek mod przechowuje. Usuwa najdłużej nieużywane |

## Działanie: `behavior`

| Klucz | Domyślnie | Dozwolone | Działanie |
|---|---|---|---|
| `enabled` | `true` | `true`, `false` | Włącza cały mod. Po wyłączeniu program pomocniczy się kończy |
| `diagnosticLogging` | `false` | `true`, `false` | Więcej szczegółów w logu, bez tytułów i wykonawców |
| `autoRefresh` | `true` | `true`, `false` | `false`: odczyt tylko po akcji „Refresh” i po komendach |
| `noSession` | `SHOW_FALLBACK` | `SHOW_FALLBACK`, `KEEP_LAST_TRACK` | Bez odtwarzacza: teksty zastępcze albo ostatni utwór jako zatrzymany |
| `helperTimeoutMs` | `3000` | 500–30000 | Jak długo mod czeka na odpowiedź programu pomocniczego |

## Teksty: `display`

| Klucz | Domyślnie | Dozwolone | Działanie |
|---|---|---|---|
| `fallbackTitle`, `fallbackArtist`, `fallbackAlbum` | puste | do 128 znaków | Tekst, gdy nie ma odtwarzacza |
| `missingMetadata` | `USE_FALLBACK` | `USE_FALLBACK`, `LEAVE_EMPTY` | Odtwarzacz nie podał informacji: tekst zastępczy albo nic |
| `splitArtistAlbum` | `true` | `true`, `false` | Rozdziela „Wykonawca — Album”, które Apple Music podaje razem |
| `interpolatePosition` | `true` | `true`, `false` | Pozycja płynie między odczytami. `false`: zmienia się z każdym odczytem |
| `updateIntervalMs` | `250` | 50–1000 | Co ile zmieniają się wartości w układzie, najwyżej `refreshIntervalMs` |

## Ekrany konfiguracji innych modów

Ogólne ekrany, np. z Mezz Config GUI, nie pokazują tych ustawień. Oczekują dokładnie klasy `ForgeConfigSpec`, a mod
rejestruje własną osłonę, która chroni plik przed nadpisaniem. Szczegóły:
[DEVELOPMENT.md](DEVELOPMENT.md#zmiana-pliku-przy-włączonej-grze).
