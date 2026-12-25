# Installation

Polski: [../DLA_ZNAJOMYCH.md](../DLA_ZNAJOMYCH.md), [../INSTALLATION.md](../INSTALLATION.md)

## What you need

- Windows 10 (1903 or newer) or Windows 11. On other systems the mod cannot show any music.
- Minecraft 1.20.1 with Forge 47.4.0 or newer (47.x).
- The mods FancyMenu 3.11.2 (or newer 3.x), Konkrete and Melody.
- Apple Music, Spotify or a browser that plays music.

A server does not need the mod.

## Install

1. Close the game.
2. Copy `fmmusicbridge-0.4.0.jar` into the `mods` folder of your profile. In the Modrinth App: profile → "⋮" →
   "Open folder". Delete older versions of this mod.
3. Start the game and some music.
4. Open "Mods" → "FancyMenu Music Bridge" → "Config". The lines at the top show your player and its track.
5. Click "Main Menu" until you see the place you like, for example "Beside Menu". "Pause Menu" works the same way.
6. "Show in the Game" turns on a small player while you play. At the inventory, the crafting table and chests it becomes a
   card with buttons.
7. Click "Done".

You can assign keys under "Options" → "Controls" → "Key Binds", group "FancyMenu Music Bridge". None is assigned at first.

## Antivirus

The mod starts a small helper program, `fmmb-smtc-helper.exe`, in `%LOCALAPPDATA%\FancyMenuMusicBridge`. It asks Windows what is
playing and passes on what you click. It does not connect to the internet and ends together with the game.

The program has no digital signature, so your antivirus may ask about it. If you trust the mod, allow this one
program and click "Refresh" on the settings screen. You do not have to turn off your antivirus.

## If something does not work

| Message on the settings screen | What to do |
|---|---|
| No player is running | Start a song in Apple Music, Spotify or a browser. |
| Helper blocked | Allow `fmmb-smtc-helper.exe` in your antivirus and click "Refresh". |
| Unknown files next to the helper | Close the game, delete the folder `%LOCALAPPDATA%\FancyMenuMusicBridge` and start the game again. |
| Cannot save the helper | Free up some disk space and click "Refresh". |
| Helper stopped | Click "Refresh". If that does not help, restart the game. |

## Good to know

- Windows does not tell which tab of a browser is playing, so a video also counts as music. It only appears while neither Apple
  Music nor Spotify is playing. The settings can change that.
- A thin progress bar means that the app does not allow jumping to another position. Apple Music often does that.
- Volume, queue and lyrics are not available, because Windows does not provide them.
- The mod was tested in the game with Apple Music and YouTube. Spotify, other browsers, Windows 10 and JEI were
  not tested.

## Update and uninstall

To update, delete the old file from `mods` and copy the new one. Your settings stay.

To remove everything, delete the music elements from your own FancyMenu layouts first, and then:

- `mods\fmmusicbridge-….jar`
- `config\fancymenu\customization\music_player_main_menu.txt` and `music_player_pause_menu.txt`
- `config\fmmusicbridge-client.toml`
- `config\fancymenu\assets\fmmusicbridge`
- `%LOCALAPPDATA%\FancyMenuMusicBridge`
