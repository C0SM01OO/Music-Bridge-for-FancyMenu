# Music Bridge for FancyMenu

**See and control your music inside Minecraft.** Cover art, title, artist, progress and buttons, in the main menu, the pause menu and at your inventory, plus a small player while you play.

**[⬇ Download the latest version](../../releases/latest)** · [Polski opis](#polski) · [Report a problem](../../issues)

`Minecraft 1.20.1` · `Forge` · `Windows only`

<!-- SCREENSHOT 1: player card in the main menu -->
<!-- SCREENSHOT 2: player card above the crafting window -->

## What it does

- **Shows what is playing:** cover, title, artist, time and progress bar.
- **Controls playback:** previous, pause and next without leaving the game.
- **Works where you need it:** main menu, pause menu, in game, chat, inventory, crafting and chests. In game and in the chat you see a small player without buttons.
- **Picks the right source:** Apple Music and Spotify come first. Browser media, such as YouTube, shows up when they are not playing. You can change the order.
- **Fits your menu:** ready-made positions, a festive or a plain style, or a player element you place yourself in the FancyMenu editor. The festive style is on at first.
- **Keyboard shortcuts:** set them in **Options → Controls → Key Binds**. They are unassigned by default and work while you play, not in menus.

## Requirements

| | |
|---|---|
| System | Windows 11 (tested). Windows 10, version 1903 or newer, should work but is not tested. macOS and Linux are not supported. |
| Minecraft | 1.20.1 |
| Forge | 47.4.0 or newer |
| Required mods | [FancyMenu](https://modrinth.com/mod/fancymenu) 3.11.2 or a newer 3.x version, [Konkrete](https://modrinth.com/mod/konkrete), [Melody](https://modrinth.com/mod/melody) |

Only the player needs this mod. Servers do not.

## Install

1. Install Forge for Minecraft 1.20.1.
2. Put FancyMenu, Konkrete and Melody in your `mods` folder.
3. Download the `.jar` from [Releases](../../releases/latest) and put it in the same folder.
4. Start the game.

## Show the player

1. Start your music.
2. In Minecraft, open **Mods → FancyMenu Music Bridge → Config**.
3. Click **Main Menu** until you see a position you like, for example **Beside Menu**. **Pause Menu** works the same way.
4. Turn on **Show in the Game** to see it while playing, in the chat, and at your inventory and chests.
5. Click **Done**.

**Want full control?** Open the FancyMenu editor, right-click an empty place, choose **New Element → Music Player (Music Bridge)** and place it anywhere.

## Tested with

| Player | Status |
|---|---|
| Apple Music | Works |
| YouTube in a browser | Works |
| Spotify | Supported, not tested yet |
| Other browsers | Supported, not tested yet |

## Good to know

- **A grey button** means the player does not accept that action right now.
- **A thin progress bar** means the app does not allow seeking. This happens with some Apple Music tracks.
- **Browser media:** Windows does not tell the mod which website is playing.
- **Item list mods**, such as JEI, may overlap with the card. This is not tested. Change **Place at the Window** if that happens.

## Safety and privacy

- The mod includes a small Windows helper, `fmmb-smtc-helper.exe`. It reads the current track from Windows and passes on your button presses. It closes together with the game.
- The helper is **not digitally signed**, so your antivirus may ask about it. Do not turn your antivirus off. The full source code is here if you want to check it or build it yourself.
- Your music information stays on your computer. The mod and the helper do not connect to the internet.

## Something not working?

1. Check that music is playing and that Windows shows it in its own volume and media panel.
2. Open the mod's **Config** screen. The top lines show the player and the connection status.
3. Look up the message in the [installation guide](docs/en/INSTALLATION.md).
4. Still stuck? [Open an issue](../../issues) with your mod version, music app and `latest.log`. Remove private information from the log first.

More details: [all settings](docs/en/CONFIGURATION.md) · [player in your own layout](docs/en/FANCYMENU.md) · [what is new](docs/en/CHANGELOG.md)

## Uninstall

Close the game, delete the mod's `.jar` from `mods`, then delete the folder `%LOCALAPPDATA%\FancyMenuMusicBridge`. Settings, covers and menu layouts stay in the `config` folder. The [installation guide](docs/en/INSTALLATION.md#update-and-uninstall) lists them if you want to delete them too.

## License

All rights reserved, but some things are fine without asking:

- **You may** read the code, build the mod for your own use, use the mod, and add the official, unchanged `.jar` to modpacks.
- **Ask me first** if you want to publish a changed version or copy the code into another project.

The full text is in [LICENSE](LICENSE).

## About

This is an unofficial add-on. It is not affiliated with or endorsed by the author of FancyMenu, Mojang, Microsoft, Apple, Spotify or Google. Idea, design and in-game testing by the author. Developed with AI assistance.

---

<a id="polski"></a>

# Polski

**Zobacz swoją muzykę w Minecrafcie i steruj nią bez wychodzenia z gry.** Okładka, tytuł, wykonawca, postęp i przyciski w menu głównym, w menu pauzy i przy ekwipunku, a podczas gry mały odtwarzacz.

**[⬇ Pobierz najnowszą wersję](../../releases/latest)** · [English](#music-bridge-for-fancymenu) · [Zgłoś problem](../../issues)

`Minecraft 1.20.1` · `Forge` · `Tylko Windows`

<!-- ZRZUT 1: karta odtwarzacza w menu głównym -->
<!-- ZRZUT 2: karta odtwarzacza nad oknem craftingu -->

## Co potrafi

- **Pokazuje, co gra:** okładkę, tytuł, wykonawcę, czas i pasek postępu.
- **Steruje muzyką:** poprzedni, pauza i następny bez wychodzenia z gry.
- **Działa tam, gdzie trzeba:** w menu głównym, menu pauzy, podczas gry, na czacie, w ekwipunku, craftingu i skrzyniach. Podczas gry i na czacie widać mały odtwarzacz bez przycisków.
- **Wybiera właściwe źródło:** Apple Music i Spotify mają pierwszeństwo. Przeglądarka, np. YouTube, pokazuje się, gdy one nie grają. Kolejność możesz zmienić.
- **Pasuje do Twojego menu:** gotowe położenia, styl świąteczny lub zwykły albo element, który sam ustawisz w edytorze FancyMenu. Na początku włączony jest styl świąteczny.
- **Ma skróty klawiszowe:** ustawisz je w **Ustawienia → Sterowanie → Przypisane klawisze**. Domyślnie są nieprzypisane i działają podczas gry, a nie w menu.

## Wymagania

| | |
|---|---|
| System | Windows 11 (sprawdzony). Windows 10 w wersji 1903 lub nowszej powinien działać, ale nie był sprawdzany. macOS i Linux nie są obsługiwane. |
| Minecraft | 1.20.1 |
| Forge | 47.4.0 lub nowszy |
| Wymagane mody | [FancyMenu](https://modrinth.com/mod/fancymenu) 3.11.2 lub nowsza wersja 3.x, [Konkrete](https://modrinth.com/mod/konkrete), [Melody](https://modrinth.com/mod/melody) |

Mod instaluje tylko gracz. Na serwerze nie jest potrzebny.

## Instalacja

1. Zainstaluj Forge dla Minecrafta 1.20.1.
2. Wrzuć FancyMenu, Konkrete i Melody do folderu `mods`.
3. Pobierz plik `.jar` z [wydań](../../releases/latest) i wrzuć go do tego samego folderu.
4. Uruchom grę.

## Jak włączyć odtwarzacz

1. Włącz muzykę.
2. W Minecrafcie otwórz **Mody → FancyMenu Music Bridge → Konfiguracja**.
3. Klikaj **Menu główne**, aż pojawi się położenie, które Ci pasuje, np. **Obok menu**. Tak samo działa **Menu pauzy**.
4. Włącz **Pokaż w grze**, żeby widzieć odtwarzacz podczas gry, na czacie oraz przy ekwipunku i skrzyniach.
5. Kliknij **Gotowe**.

**Chcesz pełnej kontroli?** Otwórz edytor FancyMenu, kliknij prawym przyciskiem puste miejsce, wybierz **Nowy element → Odtwarzacz muzyki (Music Bridge)** i ustaw go w dowolnym miejscu.

## Sprawdzone odtwarzacze

| Odtwarzacz | Stan |
|---|---|
| Apple Music | działa |
| YouTube w przeglądarce | działa |
| Spotify | obsługiwany, jeszcze niesprawdzony |
| Inne przeglądarki | obsługiwane, jeszcze niesprawdzone |

## Warto wiedzieć

- **Szary przycisk** oznacza, że odtwarzacz nie przyjmuje teraz tej czynności.
- **Cienki pasek postępu** oznacza, że aplikacja nie pozwala przewijać. Zdarza się to przy niektórych utworach w Apple Music.
- **Przeglądarki:** Windows nie mówi modowi, która strona odtwarza dźwięk.
- **Mody z listą przedmiotów**, np. JEI, mogą nachodzić na kartę. Nie było to sprawdzane. Zmień wtedy **Miejsce przy oknie**.

## Bezpieczeństwo i prywatność

- Mod zawiera mały program dla Windows, `fmmb-smtc-helper.exe`. Odczytuje on z systemu bieżący utwór i przekazuje naciśnięcia przycisków. Zamyka się razem z grą.
- Program **nie ma podpisu cyfrowego**, więc antywirus może o niego zapytać. Nie wyłączaj antywirusa. Cały kod źródłowy jest tutaj, więc możesz go sprawdzić albo zbudować samodzielnie.
- Informacje o Twojej muzyce zostają na Twoim komputerze. Mod i program nie łączą się z internetem.

## Coś nie działa?

1. Sprawdź, czy muzyka gra i czy Windows pokazuje ją w swoim panelu głośności i multimediów.
2. Otwórz **Konfigurację** moda. Na górze widać odtwarzacz i stan połączenia.
3. Znajdź komunikat w [krótkiej instrukcji](docs/DLA_ZNAJOMYCH.md).
4. Nadal nie działa? [Zgłoś problem](../../issues) i podaj wersję moda, aplikację z muzyką oraz `latest.log`. Najpierw usuń z niego prywatne dane.

Więcej szczegółów: [wszystkie ustawienia](docs/CONFIGURATION.md) · [odtwarzacz we własnym układzie](docs/FANCYMENU.md) · [co nowego](CHANGELOG.md)

## Usuwanie

Zamknij grę, usuń plik `.jar` moda z folderu `mods`, a potem folder `%LOCALAPPDATA%\FancyMenuMusicBridge`. Ustawienia, okładki i układy menu zostają w folderze `config`. Ich listę znajdziesz w [instrukcji instalacji](docs/INSTALLATION.md), jeśli też chcesz je usunąć.

## Licencja

Wszelkie prawa zastrzeżone, ale na kilka rzeczy nie potrzebujesz zgody:

- **Możesz** czytać kod, budować mod na własny użytek, używać go i dodawać oficjalny, niezmieniony plik `.jar` do paczek modów.
- **Zapytaj mnie**, jeśli chcesz opublikować zmienioną wersję albo skopiować kod do innego projektu.

Pełny tekst jest w pliku [LICENSE](LICENSE).

## O projekcie

To nieoficjalny dodatek. Nie jest powiązany z autorem FancyMenu ani z firmami Mojang, Microsoft, Apple, Spotify i Google i nie jest przez nich wspierany. Pomysł, projekt i testy w grze: autor. Mod powstał z pomocą AI.
