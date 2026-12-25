# Helper Windows SMTC

`fmmb-smtc-helper.exe` odczytuje sesje multimedialne Windows (SMTC) i steruje nimi. Java uruchamia go jako osobny proces
i rozmawia z nim przez stdin/stdout. Awaria helpera nie może więc zamknąć gry.

## Wybór technologii

**C# na .NET Framework 4.8, kompilowany narzędziami, które są częścią Windows.** Nie trzeba instalować .NET SDK, Visual
Studio ani Windows SDK.

| Wariant | Instalacja u gracza | Instalacja u programisty | Rozmiar | Decyzja |
|---|---|---|---|---|
| .NET Framework 4.8, kompilator z Windows | nic | nic | ok. 32 KB | **wybrany** |
| .NET Framework 4.8, .NET SDK i NuGet | nic | .NET SDK | podobny | ten sam wynik, zbędna instalacja |
| .NET 10, plik samodzielny | nic | .NET SDK | dziesiątki MB | rezerwowy |
| .NET 10, plik zależny od środowiska | środowisko .NET 10 | .NET SDK | mały | odrzucony, wymaga instalacji od gracza |
| C++/WinRT | nic | Visual Studio Build Tools, Windows SDK | mały | odrzucony, większe ryzyko błędów pamięci |
| PowerShell | nic | nic | – | odrzucony, blokady polityk, wolny start |

Koszty tego wyboru:

- Kompilator obsługuje tylko C# 5 (bez `?.`, `$""`, `nameof`).
- Dwa buildy tego samego kodu dają różne pliki, bo kompilator zapisuje w nich czas. Sumę SHA-256 trzeba liczyć przy
  każdym buildzie.
- Helper można zbudować tylko w Windows. W innych systemach build kończy się czytelnym błędem (niesprawdzone).

### Wymagania

| Kto | Wymagania |
|---|---|
| Gracz | Windows 10 1903 lub nowszy albo Windows 11. SMTC istnieje od wersji 1809, a .NET Framework 4.8 jest wbudowany od 1903 |
| Programista | jak wyżej i JDK 17 |

W wydaniach Windows „N” brakuje funkcji multimedialnych. Helper zgłosi wtedy `SMTC_UNAVAILABLE` (niesprawdzone).

## Budowanie i testy

```powershell
.\scripts\dev.cmd compileHelper   # build\helper\fmmb-smtc-helper.exe
.\scripts\dev.cmd helperTest      # testy jednostkowe C#
.\scripts\dev.cmd test            # testy Java; prawdziwy helper dostaje tylko hello i złe dane
.\scripts\dev.cmd smtcTest        # prawdziwe sesje Windows z niemym odtwarzaczem testowym
```

Tylko `smtcTest` korzysta z sesji Windows. Na kilka sekund rejestruje własną, niemą sesję. Odczytuje przy tym listę
wszystkich sesji, ale nie wysyła komend do Twoich odtwarzaczy. Zadanie nie należy do `build`, bo wymaga zalogowanego
użytkownika Windows. Pozostałe testy nie mogą wysłać `getState`, `getCover` ani `control` do prawdziwego helpera:
`HelperProcess` zgłasza wtedy błąd.

## Protokół, wersja 1

UTF-8 bez BOM, jeden obiekt JSON w linii, jedna odpowiedź na każde żądanie, w tej samej kolejności. Żądanie ma najwyżej
4096 bajtów, odpowiedź 6 MiB, a okładka 4 MiB przed base64. Stderr zawiera tylko krótkie logi bez metadanych.

```json
{"v":1,"id":1,"cmd":"hello"}
{"v":1,"id":2,"cmd":"getState"}
{"v":1,"id":3,"cmd":"getCover","sessionId":"s1","trackKey":"9f2c0a1b2c3d4e5f"}
{"v":1,"id":4,"cmd":"control","sessionId":"s1","action":"seek","positionMs":75000}
{"v":1,"id":5,"cmd":"shutdown"}
```

```json
{"v":1,"id":1,"ok":true,"type":"hello","helperVersion":"0.4.0"}
{"v":1,"id":2,"ok":true,"type":"state","sessions":[{
  "sessionId":"s1","aumid":"AppleInc.AppleMusicWin_nzyj5cx40ttqa!App","isCurrent":true,"status":"playing",
  "title":"…","artist":"… — …","album":"","trackKey":"9f2c0a1b2c3d4e5f","hasThumbnail":true,
  "durationMs":207000,"positionMs":64000,"positionUpdatedAtMs":1797891597000,"playbackRate":1,
  "shuffle":null,"repeat":null,
  "caps":{"play":false,"pause":true,"playPause":true,"stop":true,"next":true,"previous":false,"seek":false,
          "fastForward":false,"rewind":false,"setShuffle":false,"setRepeat":false,"setRate":false}}]}
{"v":1,"id":3,"ok":true,"type":"cover","trackKey":"9f2c0a1b2c3d4e5f","mime":"image/jpeg","dataBase64":"…"}
{"v":1,"id":4,"ok":false,"error":{"code":"UNSUPPORTED","message":"…"}}
```

(Odpowiedzi są w jednej linii; tutaj podzielone dla czytelności).

### Stan

- `null` oznacza, że odtwarzacz nie podał informacji. Pusty tekst przekazujemy bez zmian, np. album w Apple Music.
- `status`: `closed`, `opened`, `changing`, `stopped`, `playing`, `paused`, `unknown`. `repeat`: `none`, `track`, `list`.
- Jeśli odtwarzacz nie zdąży podać metadanych w 1 s, `title`, `artist`, `album` i `trackKey` mają wartość `null`.
- `sessionId` jest stały, dopóki sesja istnieje. Windows podmienia obiekty wszystkich sesji przy każdej zmianie listy,
  więc helper rozpoznaje je po aplikacji i utworze. Gdy nie ma pewności, nadaje nowy identyfikator.
- `aumid` wskazuje aplikację, nie stronę. Spotify Web i YouTube w tej samej przeglądarce wyglądają tak samo.

### Komendy

| `action` | Argument |
|---|---|
| `play`, `pause`, `playPause`, `stop`, `next`, `previous`, `fastForward`, `rewind` | – |
| `seek` | `positionMs`: liczba całkowita od 0 do czasu trwania |
| `setShuffle` | `shuffle`: `true` lub `false` |
| `setRepeat` | `repeat`: `none`, `track` lub `list` |
| `setRate` | `rate`: więcej niż 0, najwyżej 16 |

- Helper sprawdza `caps` przed wysłaniem. Windows zgłasza sukces także dla komend, których odtwarzacz nie obsługuje.
  Mod czyta z `caps` tylko `playPause`, `next`, `previous` i `seek`, żeby pokazać niedostępne przyciski na szaro.
- `ok` oznacza, że Windows przyjął komendę, a nie że odtwarzacz już ją wykonał.
- `play` podczas odtwarzania, `pause` podczas pauzy i `stop` po zatrzymaniu zwracają `ok` bez wysyłania.
- Nagrywanie oraz zmiana kanału TV pominięte celowo, bo nie dotyczą muzyki.

### Kody błędów

| Kod | Znaczenie |
|---|---|
| `BAD_REQUEST` | zły JSON, pole, wartość lub wersja protokołu |
| `TOO_LARGE` | za długie żądanie albo za duża okładka |
| `NO_SESSION` | sesja już nie istnieje |
| `NO_COVER` | odtwarzacz nie podaje okładki |
| `TRACK_CHANGED` | sesja odtwarza już inny utwór niż `trackKey` |
| `UNSUPPORTED` | odtwarzacz nie oferuje teraz tej komendy |
| `REJECTED` | Windows zgłosił, że komenda się nie powiodła |
| `TIMEOUT` | odtwarzacz nie odpowiedział w 2 s |
| `SMTC_UNAVAILABLE` | Windows nie udostępnia sesji |
| `INTERNAL` | inny błąd, szczegóły techniczne na stderr |

`id` ma wartość `null`, jeśli nie dało się go odczytać z żądania.

## Bezpieczeństwo i zamykanie

- Komendy, akcje i argumenty pochodzą z zamkniętej listy. Metadane są tylko danymi i nigdy nie są wykonywane.
- Helper nie korzysta z sieci, nie zapisuje plików i nie wymaga uprawnień administratora.
- Każde oczekiwanie na odtwarzacz ma limit czasu.
- Proces kończy się po `shutdown`, po zamknięciu stdin albo po zakończeniu procesu z `--parent-pid`. Windows używa
  numerów procesów ponownie, dlatego `--parent-start` podaje też czas startu gry (milisekundy od 1970). Proces
  z innym czasem startu nie jest uznawany za grę, a zmiana zegara w trakcie gry niczego nie psuje.
- Kody wyjścia: 0 – poprawnie, 2 – złe argumenty.

## Strona Java

Pakiet `smtc` uruchamia helper i rozmawia z nim, a `MusicService` pyta go o stan i udostępnia ostatni wynik z pamięci.
Wątek gry nigdy nie czeka na dysk, proces ani odtwarzacz.

- **Instalacja:** EXE z moda trafia do `%LOCALAPPDATA%\FancyMenuMusicBridge\helper\<początek SHA-256>`. Suma SHA-256
  jest sprawdzana przed każdym uruchomieniem, a plik pozostaje zablokowany do chwili startu. Obcy plik w tym katalogu
  blokuje uruchomienie.
- **Start:** dopiero przy pierwszym zapytaniu, zawsze z `--parent-pid` i `--parent-start`. Po restarcie identyfikatory
  sesji zaczynają się od nowa, dlatego mod dodaje do nich numer uruchomienia.
- **Kolejki:** najwyżej 16 komend i 4 odczyty. Komendy mają pierwszeństwo, tracą ważność po 5 s i nigdy nie są
  wysyłane drugi raz.
- **Przewijanie:** z wielu pozycji naraz, np. z suwaka, mod wysyła najnowszą (`seek`), a skoki o odległość się sumują
  (`seekBy`).
- **Limit czasu:** po `helperTimeoutMs` zapytanie kończy się błędem, ale helper działa dalej. Mod uznaje go za
  zawieszony, gdy jedno zapytanie zajmuje mu 10 s albo gdy 10 zapytań czeka na odpowiedź.
- **Restart:** po awarii odstępy rosną: 1, 2, 4 … 60 s. Po ósmej awarii w ciągu 10 minut mod przestaje próbować do
  ręcznego odświeżenia. Od razu rezygnuje, gdy Windows lub antywirus blokuje program. Ręczne odświeżenie pomaga
  najwcześniej minutę po ostatniej awarii.
- **Zła odpowiedź** (JSON, wersja, kolejność, rozmiar) kończy proces helpera i liczy się jako awaria.
- **Zamykanie:** `shutdown`, potem zamknięcie stdin, a po 1 s zakończenie siłą. Jeśli gra zginie bez zamykania, helper
  kończy się sam. Odporność na ponowne użycie numeru procesu daje porównanie czasu startu i otwarty uchwyt.

Przy `title: null` mod zachowuje poprzednie metadane tej sesji.

### Okładki

`CoverLoader` pobiera okładkę raz na utwór, w osobnym wątku `fmmb-covers`, który kończy się po 30 s bezczynności.
Wolna lub uszkodzona okładka nie opóźnia tekstów ani komend.

- **Sprawdzanie danych:** helper rozpoznaje format po zawartości, a nie po tym, co podaje odtwarzacz. `CoverProcessor`
  przyjmuje JPEG, PNG, GIF i BMP. Sprawdza liczbę bajtów i wymiary przed dekodowaniem, zmniejsza obraz i zapisuje go od
  nowa jako PNG. Java nie czyta formatu WebP, więc takiej okładki mod nie pokaże.
- **Zgodność z utworem:** odpowiedź z innym `trackKey` jest odrzucana jako `TRACK_CHANGED`. Odtwarzacz może też podać
  nowy tytuł wcześniej niż nową okładkę. Dlatego obraz taki sam jak przy poprzednim utworze z innego albumu mod
  przyjmuje dopiero po drugim takim samym odczycie.
- **Zmiana utworu:** poprzednia okładka znika od razu. Zostaje tylko wtedy, gdy nowy utwór ma tego samego wykonawcę
  i album.
- **Błędy:** najwyżej 4 próby na utwór, z rosnącymi przerwami od 1,5 s. Ręczne odświeżenie zaczyna od nowa.
- **Miejsce:** pliki PNG albo tekstury w pamięci (`covers.mode`), najwyżej `covers.cacheSize`. Nazwa pliku to
  początek skrótu SHA-256 obrazu, nigdy tytuł ani tekst z helpera.

## Test ręczny z prawdziwymi odtwarzaczami

Skrypt bez `-Action` tylko czyta. `-App` to fragment identyfikatora aplikacji z listy.

```powershell
.\scripts\dev.cmd compileHelper
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1 -App Apple -SaveCover build\cover.jpg
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1 -App Apple -Action pause
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1 -App Apple -Action play
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1 -App Apple -Action next
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1 -App Apple -Action seek -PositionMs 60000
```

Dla każdego odtwarzacza włącz utwór, wypisz sesje i sprawdź tytuł, wykonawcę, czas i okładkę. Potem wyślij komendy
z listy `commands`. Komenda spoza listy ma zwrócić `UNSUPPORTED`. Na końcu zamknij odtwarzacz: sesja ma zniknąć.

Z prawdziwą aplikacją sprawdzono identyfikator Apple Music: `AppleInc.AppleMusicWin_nzyj5cx40ttqa!App`. YouTube w przeglądarce
działał w grze. Spotify i inne przeglądarki nie były sprawdzone.
