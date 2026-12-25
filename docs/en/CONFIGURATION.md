# Settings

Polski: [../CONFIGURATION.md](../CONFIGURATION.md)

"Mods" → "FancyMenu Music Bridge" → "Config" contains the most important settings, with a description for each. All settings
are in the file `config/fmmusicbridge-client.toml`. Changes in the file usually take effect at once.

## Look: `look`

| Key | Default | Values | Effect |
|---|---|---|---|
| `style` | `CHRISTMAS` | `NORMAL`, `CHRISTMAS` | Colors and ornaments of all players without a style of their own |
| `animations` | `true` | `true`, `false` | Long titles move, and a new track appears gently |
| `twinkle` | `true` | `true`, `false` | The lights of the `CHRISTMAS` style twinkle. Needs animations |

## Player in the game: `hud`

A small player without buttons. It is hidden with F1 and F3 and in menus. FancyMenu cannot change it, because its layouts only
exist for screens.

| Key | Default | Values | Effect |
|---|---|---|---|
| `enabled` | `false` | `true`, `false` | Shows the player while you play, in the chat and at windows. There is also a key for it |
| `mode` | `ALWAYS` | `ALWAYS`, `AFTER_TRACK_CHANGE` | As long as there is music, or only for a moment after a new track |
| `seconds` | `5` | 1–60 | How long it stays with `AFTER_TRACK_CHANGE` |
| `corner` | `BOTTOM_RIGHT` | `TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT` | Corner of the screen |
| `offsetX`, `offsetY` | `4`, `4` | 0–200 | Distance to the side and to the upper or lower edge |
| `scalePercent` | `100` | 50–200 | Size. Letters always consist of whole pixels |
| `opacityPercent` | `100` | 10–100 | With less, the game shows through the player |

## Chat and windows: `screens`

Only works while `hud.enabled` is on. At a window with items there is a card with buttons as long as there is music, whatever
`hud.mode` says. Size and opacity are the same as in the game.

| Key | Default | Values | Effect |
|---|---|---|---|
| `chat` | `true` | `true`, `false` | The small player stays in the chat, above the line you type in |
| `inventory` | `true` | `true`, `false` | Card at the inventory, also in creative mode |
| `crafting` | `true` | `true`, `false` | Card at the crafting table |
| `containers` | `true` | `true`, `false` | Card at chests, furnaces and all other windows with items |
| `place` | `ABOVE` | `ABOVE`, `BELOW`, `LEFT`, `RIGHT`, `HUD` | Edge of the window. `HUD`: the usual small player in its corner, without buttons |

- The card moves together with the window, also when the recipe book opens.
- It avoids the recipe book, potion effects, the tabs of the creative mode, and buttons and places for items, also those of other
  mods. Without space at the chosen edge, it takes the opposite one, and then the others. If there is no space anywhere, there is no card.
- A click on the card never reaches the window, so you do not drop what you hold. All other clicks work as usual.
- **Other mods:** the card can cover the item list of JEI and similar panels that are not buttons. Choose another edge then. This was
  not tested in the game.

## Choice of the player: `source`

- **Main Player** (`MAIN_PLAYER`): of all players that are playing, you see the first one in the order. By default this is Apple
  Music, then Spotify, and the browser comes last. When the music pauses, a video appears after a moment. When the music
  goes on, the card returns to it.
- **Playing Player** (`ACTIVE_PLAYER`): the mod stays with the player that is playing, even if you start
  another one.

| Key | Default | Values | Effect |
|---|---|---|---|
| `autoSelect` | `true` | `true`, `false` | The mod chooses the player. `false`: only `preferredSource` |
| `mode` | `MAIN_PLAYER` | `MAIN_PLAYER`, `ACTIVE_PLAYER` | How it chooses, see above |
| `preferredSource` | `NONE` | `NONE`, `APPLE_MUSIC`, `SPOTIFY`, `BROWSER` | This player comes before all others, as long as it plays |
| `tieBreakOrder` | `APPLE_MUSIC`, `SPOTIFY`, `BROWSER` | each one once | Order of the players, also for "Next Player" |
| `refreshIntervalMs` | `1000` | 250–10000 | Time between two reads of the player |
| `switchDelayMs` | `1500` | 0–10000 | How long another player has to be the better choice before the mod switches |
| `stateHoldMs` | `1000` | 0–5000 | How long the last state stays when a player vanishes for a moment |

## Covers: `covers`

| Key | Default | Values | Effect |
|---|---|---|---|
| `enabled` | `true` | `true`, `false` | Load covers |
| `mode` | `PNG_FILE` | `PNG_FILE`, `DYNAMIC_TEXTURE` | A PNG file, or a texture in memory only |
| `directory` | `fmmusicbridge/covers` | relative folder | Folder for PNG files inside of `config/fancymenu/assets` |
| `targetSizePx` | `256` | 32–1024 | Longest edge of the finished cover |
| `maxSourceSizePx` | `2048` | 256–8192 | Larger images are ignored |
| `maxDataKiB` | `4096` | 64–4096 | Images with more data are ignored |
| `cacheSize` | `32` | 2–500 | How many covers are kept |

## Behaviour: `behavior`

| Key | Default | Values | Effect |
|---|---|---|---|
| `enabled` | `true` | `true`, `false` | Turns the whole mod on or off |
| `diagnosticLogging` | `false` | `true`, `false` | More details in the log, but never titles or artists |
| `autoRefresh` | `true` | `true`, `false` | `false`: only read after "Refresh" and after commands |
| `noSession` | `SHOW_FALLBACK` | `SHOW_FALLBACK`, `KEEP_LAST_TRACK` | Without a player: fallback texts or the last track |
| `helperTimeoutMs` | `3000` | 500–30000 | How long the mod waits for the helper program |

## Texts: `display`

| Key | Default | Values | Effect |
|---|---|---|---|
| `fallbackTitle`, `fallbackArtist`, `fallbackAlbum` | empty | up to 128 characters | Text without a player |
| `missingMetadata` | `USE_FALLBACK` | `USE_FALLBACK`, `LEAVE_EMPTY` | What to show if the player does not report something |
| `splitArtistAlbum` | `true` | `true`, `false` | Separates "Artist — Album", which Apple Music reports as one text |
| `interpolatePosition` | `true` | `true`, `false` | The position moves between two reads |
| `updateIntervalMs` | `250` | 50–1000 | Time between two changes of a value in a layout, at most `refreshIntervalMs` |

## Keys

"Options" → "Controls" → "Key Binds", group "FancyMenu Music Bridge": play or pause, next track, previous track, next player, and
show or hide the player in the game. They only work while no screen is open, so nothing happens while you type. Holding a
key is still only one command.
