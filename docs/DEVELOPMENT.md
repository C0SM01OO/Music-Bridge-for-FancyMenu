# Praca nad projektem w Windows

| Dokument | Treść |
|---|---|
| [INSTALLATION.md](INSTALLATION.md) | instalacja moda i ograniczenia |
| [CONFIGURATION.md](CONFIGURATION.md) | wszystkie ustawienia |
| [FANCYMENU.md](FANCYMENU.md) | odtwarzacz w menu, placeholdery, akcje i używane API |
| [HELPER.md](HELPER.md) | program pomocniczy, protokół i strona Java |

## Pierwsze uruchomienie

1. Zainstaluj JDK 17 (samo JRE nie wystarczy).
2. Skopiuj JAR-y FancyMenu, Konkrete i Melody ze swojego profilu gry do `libs/`:

   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\copy-libs.ps1 -ModsDir "C:\ścieżka\do\mods"
   ```

   Bez `-ModsDir` skrypt szuka profilu `test` aplikacji Modrinth. JAR-ów nie wolno dodawać do repozytorium.

## Codzienna praca

```powershell
.\scripts\dev.cmd test
.\scripts\dev.cmd build
.\scripts\dev.cmd runClient
.\scripts\dev.cmd smtcTest
.\scripts\dev.cmd test --tests "*MusicStateTest"
```

`dev.cmd` uruchamia `dev.ps1`. Jeśli PowerShell pozwala Ci uruchamiać lokalne skrypty, możesz wywoływać
`.\scripts\dev.ps1 test` bezpośrednio. Domyślnie Windows to blokuje („uruchamianie skryptów jest wyłączone”).

Skrypt znajduje JDK 17 i ustawia `JAVA_HOME`, `PATH` oraz `JAVA_TOOL_OPTIONS` tylko na czas jednego wywołania.
Niczego nie instaluje i nie zmienia ustawień Windows.

### Skrypt nie znajduje JDK 17

Wskaż katalog, w którym jest `bin\javac.exe`:

```powershell
$env:FMMB_JDK17_HOME = 'D:\Java\jdk-17'
```

### `Verification of Gradle distribution failed`

Adres i suma w `gradle\wrapper\gradle-wrapper.properties` należą wtedy do różnych wersji. Projekt używa Gradle 8.8,
a suma w pliku jest właśnie od niej, więc adres ma wyglądać tak:

```properties
distributionUrl=https\://services.gradle.org/distributions/gradle-8.8-bin.zip
```

### Dlaczego `Windows-ROOT`

Antywirus skanujący HTTPS dodaje swój certyfikat do Windows, ale nie do Javy, więc Gradle odrzuca połączenia.
`-Djavax.net.ssl.trustStoreType=Windows-ROOT` każe Javie używać certyfikatów, którym ufa Windows. Certyfikaty są nadal
sprawdzane.

Bez tego `gradlew.bat` kończy się błędem `Failed to validate certificate for host`. Gradle podpowiada wtedy
`check.certs=false`. Nie używaj tej opcji, bo wyłącza sprawdzanie certyfikatów.

`build` kompiluje i testuje też helper Windows. Szczegóły i protokół: [HELPER.md](HELPER.md).

### Jak działają testy

- Zamiast helpera startuje `FakeHelper`, osobny program z tym samym protokołem. Potrafi milczeć, odpowiadać późno lub
  błędnie i się zawieszać. Odtwarzacze użytkownika nie biorą udziału w testach.
- `WholeModTest` sprawdza całość: od procesu helpera do wartości, okładek i przycisków w układzie.
- Testy w pakietach `integration` i `screen` uruchamiają prawdziwy kod FancyMenu i Minecrafta bez okna gry.
- `ShownPlayer` rysuje gotowy odtwarzacz prawdziwym kodem, ale zamiast okna dostaje listę prostokątów, obrazów i tekstów.
  Szerokości liter pochodzą z czcionki Minecrafta.
- `PlayerInMenusTest` stawia go w menu głównym i menu pauzy z ich prawdziwymi przyciskami, w oknach od 854×480 do
  3840×2160 i przy każdej skali interfejsu.
- `OldLayoutsTest` i `OldConfigsTest` wczytują układy i pliki ustawień zapisane przez wcześniejsze wersje moda.
- `ShownHud` i `RealWindow` rysują HUD i kartę przy prawdziwych klasach okien gry i wysyłają te same zdarzenia co Forge, także
  kliknięcia. Położenie okna, księga receptur i efekty pochodzą z kodu gry, ale okna są bez przedmiotów i bez świata.
- `WritingTest` pisze prawdziwym `KeyboardHandler` gry na czacie, w kowadle i w polu tekstowym.
- Prawdziwy helper dostaje w `test` tylko `hello` i złe dane. Wyjątkiem jest osobne zadanie `smtcTest`.

## Alternatywa: ustawienie na stałe dla Gradle

Zamiast skryptu możesz utworzyć **poza projektem** plik `%USERPROFILE%\.gradle\gradle.properties`:

```properties
org.gradle.java.home=C:/Program Files/Eclipse Adoptium/jdk-17.x.y-hotspot
systemProp.javax.net.ssl.trustStoreType=Windows-ROOT
```

- Używaj `/` zamiast `\`, bo `\` jest w tym formacie znakiem specjalnym.
- Ustawienie dotyczy **wszystkich** projektów Gradle na tym koncie.
- Po aktualizacji JDK zmienia się nazwa katalogu i ścieżkę trzeba poprawić.
- `gradlew.bat` nadal potrzebuje jakiejkolwiek Javy w `JAVA_HOME` lub `PATH`, aby wystartować.
- Nie wpisuj tej ścieżki do `gradle.properties` w projekcie, bo ten plik jest wspólny.

## Konfiguracja moda

Forge tworzy plik `config/fmmusicbridge-client.toml`. Klucze, wartości domyślne i zakresy definiuje
`BridgeConfigSpec`, a same wartości domyślne pochodzą z `BridgeConfig.DEFAULTS`. Znaczenie każdego ustawienia opisuje
[CONFIGURATION.md](CONFIGURATION.md).

| Sytuacja | Zachowanie |
|---|---|
| brak pliku lub klucza | wartość domyślna, plik zostaje uzupełniony |
| zła wartość | najbliższa dozwolona liczba albo wartość domyślna |
| sprzeczne ustawienia | poprawione w pamięci, ostrzeżenie w logu, plik bez zmian |
| uszkodzony plik (także zapisany jako UTF-8 z BOM) | przemianowany na `*.corrupt-N`, powstaje nowy |
| plik niedostępny lub tylko do odczytu | gra działa dalej, zmiany obowiązują do jej zamknięcia |

### Katalog okładek

`covers.directory` jest podkatalogiem `config/fancymenu/assets`, bo tylko stamtąd FancyMenu czyta obrazy typu „Local”.
Domyślnie jest to `config/fancymenu/assets/fmmusicbridge/covers`.

- `cover-<32 znaki>.png` to okładki. Mod usuwa je po przekroczeniu `covers.cacheSize`, po wyłączeniu i przy starcie.
  Innych plików w tym katalogu nie rusza.
- `cover-none.png` to obraz używany bez okładki, na początku przezroczysty. Możesz go podmienić na własny.

### Zmiana pliku przy włączonej grze

Forge śledzi plik i zwykle wczytuje zmiany od razu, ale biblioteka NightConfig 3.6.4 pomija część zapisów, zwłaszcza
z edytorów, które najpierw opróżniają plik (np. VS Code). Taka zmiana zostaje w pliku i zadziała po ponownym
uruchomieniu gry, po kolejnym zapisie pliku albo po „Done” na ekranie ustawień.

Ekran ustawień czyta plik tuż przed zapisem (`BridgeConfigStore.change`):

| Plik | Co się dzieje |
|---|---|
| zmieniony, a Forge tego nie zauważył | zmiany z pliku zostają, a zmiany z ekranu dochodzą do nich |
| uszkodzony | przemianowany na `*.corrupt-N`, powstaje nowy z bieżącymi ustawieniami |
| usunięty lub pusty | zapisany od nowa z bieżącymi ustawieniami |
| zablokowany lub tylko do odczytu | pozostaje bez zmian; ustawienia działają do zamknięcia gry, a ekran to pokazuje |

Zapis działa w puli wątków Minecrafta przeznaczonej dla dysku (`Util.ioPool()`), więc gra na niego nie czeka. Ekran
zamyka się, gdy plik jest zapisany. Przy wyjściu z gry Minecraft daje tej puli do 3 s na dokończenie pracy.

`ReloadSafeSpec` chroni przed groźniejszym przypadkiem: bez niego Forge potrafi odczytać plik w chwili, gdy jest
pusty, i nadpisać go wartościami domyślnymi.

Forge używa interfejsu `IConfigSpec`, więc osłona mu nie przeszkadza. Ekrany innych modów, które oczekują dokładnie klasy
`ForgeConfigSpec`, np. Mezz Config GUI, nie pokazują ustawień tego moda.
