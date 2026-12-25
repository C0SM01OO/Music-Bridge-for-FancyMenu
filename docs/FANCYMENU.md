# Muzyka w menu gry

English: [en/FANCYMENU.md](en/FANCYMENU.md)

| Co chcesz zrobić | Jak |
|---|---|
| Pokazać odtwarzacz w menu głównym lub menu pauzy | [jeden przycisk na ekranie ustawień](#menu-główne-i-menu-pauzy) |
| Pokazać go na innym ekranie albo we własnym układzie | [gotowy element w edytorze FancyMenu](#gotowy-odtwarzacz-w-edytorze) |
| Zbudować odtwarzacz o własnym wyglądzie | [placeholdery](#placeholdery) i [akcje](#akcje) |

Nazwy przycisków podano po angielsku.

## Menu główne i menu pauzy

1. Otwórz „Mods” → „FancyMenu Music Bridge” → „Config”.
2. Pod napisem „Music player in the menus” klikaj „Main Menu” lub „Pause Menu”, aż zobaczysz wybrane miejsce: „Beside Menu”
   (pionowa karta tuż na prawo od przycisków) albo róg, np. „Top Right”. Z klawiszem Shift przycisk idzie w drugą stronę.
3. Wybierz „Done” i wróć do menu. Odtwarzacz już tam jest.

Odtwarzacz niczego tam nie zasłania: ani przycisków (także tych z innych modów), ani logo, ani napisów na dole. Gdy
w rogu brakuje miejsca, np. w małym oknie lub przy dużej skali interfejsu, trochę się przesuwa albo pokazuje mniejszą
wersję. Jeśli nie zmieści się nawet najmniejsza, nie ma go wcale.

„OFF” go ukrywa. Dwie pozostałe wartości pojawiają się same:

- „Custom Position”: odtwarzacz stoi tam, gdzie przesunięto go w edytorze.
- „Your Layout”: jest już w jednym z Twoich układów. Przycisk nic wtedy nie zmienia, żeby nie było dwóch.

Mod zapisuje do tego własne układy FancyMenu: `music_player_main_menu` i `music_player_pause_menu`. Pokazują się razem
z Twoimi układami i nad nimi. Twoich układów mod nigdy nie zmienia. Jeśli w danym menu układy FancyMenu były wyłączone
(„Current Screen Customization”), mod je włącza. Pojawią się wtedy także inne włączone układy tego menu.

## Gotowy odtwarzacz w edytorze

Element „Music Player (Music Bridge)” ma okładkę, tytuł, wykonawcę, czas, pasek postępu i trzy przyciski. Nic więcej nie
trzeba ustawiać. Są dwa warianty: „Bar” (poziomy pasek, domyślnie 220×26) i „Card” (pionowa karta szerokości 96, od góry:
okładka, tytuł, wykonawca, pasek z czasem, przyciski). Gdy brakuje miejsca, mod sam pokazuje mniejszy wariant.

1. Na wybranym ekranie wybierz z paska FancyMenu „Customization” → „Layouts” → „New” → „For Current Screen”. Istniejący
   układ otworzysz przez „Manage Layouts” → „Layouts of Current Screen” → nazwa → „Edit Layout”. Pasek pokazuje i ukrywa
   Ctrl+Alt+C.
2. Kliknij puste miejsce prawym przyciskiem i wybierz „New Element” → „Music Player (Music Bridge)”.
3. Przesuń element i zapisz układ.

Tak samo przesuniesz odtwarzacz włączony z ekranu ustawień: otwórz układ `music_player_main_menu`. Ma on włączoną opcję
„Avoid Buttons”. Jeśli po przesunięciu ma stać dokładnie tam, gdzie w edytorze, wyłącz ją.

Prawy przycisk myszy na elemencie pokazuje opcje:

| Opcja | Domyślnie | Działanie |
|---|---|---|
| Variant | Bar | „Bar” albo „Card” |
| Style | From the Settings | styl z ustawień moda, „Normal” albo „Christmas” |
| Visible Parts | | osobno: okładka (bez niej nuta), tytuł, wykonawca, album (domyślnie nie), czas, pasek postępu, przyciski, ozdoby |
| Cover Position | Automatic | „Left”, „Right” albo „Top”; „Automatic” to lewa strona paska i góra karty |
| Text Size | 1 | 0,5–2 |
| Title Color, Color of the Other Texts, Progress Bar Color | puste | puste pole oznacza kolor stylu |
| Background Color | puste | kolor tła stylu; ostatnie dwa znaki to krycie, `#00000000` to brak tła |
| Hide Without Music | nie | ukrywa element, gdy żaden odtwarzacz nie działa; inaczej element pisze, co zrobić; w edytorze widać go zawsze |
| Avoid Buttons | nie | nie zasłania przycisków i napisów menu: przesuwa się albo zmniejsza; w edytorze to nie działa |
| Restore Defaults | | przywraca wszystkie opcje poza wariantem |

- **Rozmiar:** wszystko rośnie z wysokością elementu (domyślnie 220×26). Szerokość daje więcej miejsca na tekst. W bardzo
  wąskim elemencie znikają przyciski, a potem okładka.
- **Animacje:** długie teksty przesuwają się płynnie z pauzą na początku i na końcu, krótkie stoją. Nowy utwór pojawia się
  łagodnie. Tempo zależy od czasu, nie od liczby klatek. Wyłącza je ustawienie `look.animations` („Animations”).
- **Szary przycisk:** odtwarzacz nie przyjmuje teraz tej komendy.
- **Cienki pasek postępu:** odtwarzacz nie pozwala przewijać. Pasek nie reaguje wtedy na mysz, a po najechaniu widać
  wyjaśnienie.
- **Bez muzyki** element pisze, dlaczego nic nie pokazuje, albo pokazuje teksty z `display.fallbackTitle`
  i `fallbackArtist`. Z opcją „Keep Last Track” zostaje ostatni utwór. „Hide Without Music” go wtedy nie ukrywa.
- **Ograniczenia:** elementu nie da się obrócić ani pochylić, a narrator Minecrafta nie czyta jego przycisków.

## Placeholdery

Do własnego wyglądu mod dodaje placeholdery (co pokazać) i akcje (co zrobić). Ich nazwy zaczynają się od „Music:”.

W polach tekstowych edytora wstawia się je z listy, z kategorii „Music Bridge”. W układzie zapisują się tak:
`{"placeholder":"fmmb_title"}`.

| Nazwa | Wartość | Gdy nie wiadomo |
|---|---|---|
| `fmmb_title`, `fmmb_artist`, `fmmb_album` | teksty utworu | zależy od ustawień, patrz niżej |
| `fmmb_status` | `playing`, `paused`, `stopped` lub `unknown` | bez odtwarzacza `none` |
| `fmmb_source` | `apple_music`, `spotify` lub `browser` | puste |
| `fmmb_source_name` | nazwa odtwarzacza w języku gry | puste |
| `fmmb_position`, `fmmb_duration`, `fmmb_remaining` | czas, np. `3:27` lub `1:02:03` | `--:--` |
| `fmmb_progress` | procent utworu z kropką, np. `31.4` | puste |
| `fmmb_shuffle` | `true` lub `false` | puste |
| `fmmb_repeat` | `off`, `track` lub `list` | puste |
| `fmmb_playback_rate` | tempo, `1` to normalne | puste |
| `fmmb_cover` | źródło obrazu, patrz „Okładka” | przezroczysty obraz lub puste |
| `fmmb_has_cover` | `true` lub `false` | `false` |

Teksty, gdy czegoś brakuje:

- Bez odtwarzacza układ pokazuje `display.fallbackTitle`, `fallbackArtist` i `fallbackAlbum`.
- Gdy odtwarzacz gra, ale nie podaje np. albumu, decyduje `display.missingMetadata`: `USE_FALLBACK` pokazuje tekst
  zastępczy, `LEAVE_EMPTY` nic.

W tekstach zastępczych można używać formatowania FancyMenu, np. `&7`. Placeholdery w nich nie działają.

## Okładka

Element „Image”, pole „Image Source”. Rodzaj źródła zależy od `covers.mode`:

| `covers.mode` | Rodzaj źródła | Źródło |
|---|---|---|
| `PNG_FILE` (domyślnie) | Local | `/config/fancymenu/assets/{"placeholder":"fmmb_cover"}` |
| `DYNAMIC_TEXTURE` | Minecraft Resource | `{"placeholder":"fmmb_cover"}` |

Początek ścieżki dla „Local” wstawia edytor. Po zmianie `covers.mode` trzeba zmienić rodzaj źródła także w układzie.
Gotowy odtwarzacz działa od razu w obu trybach.

Bez okładki element nic nie pokazuje. Własny obraz zastępczy: drugi element „Image” pod spodem albo warunek z
`fmmb_has_cover`. W trybie `PNG_FILE` można też podmienić plik `cover-none.png` (patrz [DEVELOPMENT.md](DEVELOPMENT.md)).

## Akcje

| Nazwa | Działanie | Wartość |
|---|---|---|
| `fmmb_play_pause`, `fmmb_play`, `fmmb_pause` | odtwarzanie i pauza | – |
| `fmmb_next_track`, `fmmb_previous_track` | zmiana utworu | – |
| `fmmb_toggle_shuffle` | włącza lub wyłącza odtwarzanie losowe | – |
| `fmmb_next_repeat_mode` | kolejno: bez powtarzania, cała lista, jeden utwór | – |
| `fmmb_seek` | przewijanie | miejsce `90`, `1:30` lub `25%`, odległość `+10` lub `-10` |
| `fmmb_next_player` | następny odtwarzacz | – |
| `fmmb_select_player` | wybrany odtwarzacz | `apple_music`, `spotify`, `browser` lub `auto` |
| `fmmb_refresh` | odczyt od razu; po trwałym błędzie także nowa próba połączenia, najwyżej raz na minutę | – |

- Akcje nie czekają na odtwarzacz, więc nie zatrzymują gry.
- Komendy tego samego gracza wysyłane częściej niż co 250 ms są pomijane. Przy przewijaniu liczy się wtedy najnowsza
  pozycja, a kilka skoków `+10` się sumuje.
- Ręczny wybór odtwarzacza działa do końca gry albo do `auto`. Gdy wybrany odtwarzacz się zamknie, mod sam wybiera inny.
- Odtwarzacz zgłasza nowy stan z opóźnieniem. Kolejne kliknięcie losowania lub powtarzania liczy się więc przez 2 s od
  wartości, o którą mod już poprosił.
- Odtwarzacz może nie obsługiwać komendy. Gra zapisuje wtedy w logu np.
  `The action fmmb_seek had no effect: UNSUPPORTED`. Ten sam powód pojawia się raz, a nie przy każdym kliknięciu.

## Przykłady

**Pasek postępu**: element „Progress Bar”, „Progress Value Mode” `PERCENTAGE (0-100)`, „Progress Value Source”
`{"placeholder":"fmmb_progress"}`.

**Suwak do przewijania**: element „Slider”, „Slider Type” `Decimal Range` od 0 do 100, akcja `fmmb_seek` z wartością
`$$value%`. „Pre-Selected Value” `{"placeholder":"fmmb_progress"}` ustawia uchwyt przy otwarciu ekranu. Później uchwyt nie
podąża za muzyką, dlatego do pokazywania postępu lepszy jest pasek.

**Czas**: element „Text” z treścią `{"placeholder":"fmmb_position"} / {"placeholder":"fmmb_duration"}`.

**Element widoczny tylko podczas grania**: „Loading Requirements” elementu, warunek „Is Text”, „Compare Mode” `Equals`,
„Text” `{"placeholder":"fmmb_status"}`, „Compare to Text” `playing`.

**Przycisk zależny od stanu**: dwa przyciski w tym samym miejscu z akcją `fmmb_play_pause`. Oba mają powyższy warunek,
a drugi „Requirement Mode” `Opposite`.

## Teksty z odtwarzacza

Tytuł może pochodzić z dowolnej strony internetowej. FancyMenu szuka w tekstach placeholderów, zmiennych (`$$nazwa`),
kolorów (`&c`) i formatowania Markdown, w tym obrazów z internetu. Tytuł zawierający własny placeholder zawiesiłby grę.
Dlatego mod zmienia teksty z odtwarzacza tak, żeby pokazały się dosłownie:

- między znakami, które razem coś znaczą, wstawia niewidoczny znak U+200C,
- `*`, `_`, `~` i `` ` `` zamienia na znaki, które wyglądają podobnie,
- usuwa `§`, którego Minecraft i tak nie pokazuje.

Porównując w warunku cały tytuł zawierający takie znaki, trzeba to uwzględnić.

## Używane API FancyMenu 3.11.2

Nazwy sprawdzono w pliku JAR, a działanie w testach uruchamiających prawdziwy kod FancyMenu bez okna gry.

| API | Do czego | Test |
|---|---|---|
| `ElementRegistry.register`, `ElementBuilder`, `AbstractElement`, `AbstractEditorElement`, `Property` | gotowy odtwarzacz | `MusicPlayerElementTest`, `FancyMenuIntegrationTest` |
| `Layout`, `SerializedElement`, `LayoutHandler`, `ScreenCustomization` | odtwarzacz w menu głównym i menu pauzy | `MusicPlayerLayoutsTest` |
| `PlaceholderRegistry.register`, `Placeholder` | placeholdery | `FancyMenuIntegrationTest` |
| `ActionRegistry.register`, `Action` | akcje | `FancyMenuIntegrationTest`, `MusicActionsTest` |
| `ResourceHandlers.getImageHandler`, `ResourceHandler.release` | zwalnianie plików okładek | `FileCoversInFancyMenuTest` |
| `ResourceHandler.registerIfKeyAbsent`, `PngTexture.of` | okładki `DYNAMIC_TEXTURE` | `TextureCoverStoreTest` |

Moment rejestracji ustalono z kodu, bo testy nie uruchamiają gry: `FMLConstructModEvent.enqueueWork` działa w głównym wątku
po konstruktorach wszystkich modów. FancyMenu wczytuje układy później (`ScreenCustomization.init`) i pomija akcje
i elementy, których wtedy nie zna. Jeśli rejestracja się nie uda, gra działa dalej bez muzyki w układach, a powód jest
w logu.

FancyMenu zapisuje układy w wątku gry i nie daje innej możliwości. Po „Done” na ekranie ustawień są to najwyżej trzy małe
pliki, i tylko gdy zmieniło się miejsce odtwarzacza.
