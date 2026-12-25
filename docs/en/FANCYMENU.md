# The player in FancyMenu

Polski, with more details: [../FANCYMENU.md](../FANCYMENU.md)

## Main menu and pause menu

One button on the settings screen of the mod is enough, see [INSTALLATION.md](INSTALLATION.md). The mod saves two layouts of its
own for this, `music_player_main_menu` and `music_player_pause_menu`. It never changes your layouts. To move the player, open one of
the two in FancyMenu's layout editor.

## In your own layout

1. In FancyMenu's menu bar choose "Customization" → "Layouts" → "New" → "For Current Screen". Ctrl+Alt+C shows and hides the bar.
2. Right-click an empty place and choose "New Element" → "Music Player (Music Bridge)".
3. Move it and save the layout.

Right-click the player for its options: variant (bar or card), style, visible parts, position of the cover, text size, four
colors, "Hide Without Music", "Avoid Buttons" and "Restore Defaults".

- A gray button means that the player does not accept this command now.
- A thin progress bar means that the app does not allow jumping to another position.

## Placeholders

The category "Music Bridge" contains `fmmb_title`, `fmmb_artist`, `fmmb_album`, `fmmb_status`, `fmmb_source`, `fmmb_source_name`,
`fmmb_position`, `fmmb_duration`, `fmmb_remaining`, `fmmb_progress`, `fmmb_shuffle`, `fmmb_repeat`, `fmmb_playback_rate`,
`fmmb_cover` and `fmmb_has_cover`.

For a cover, use an "Image" element. With `covers.mode = "PNG_FILE"` its source type is "Local" and its source is
`/config/fancymenu/assets/{"placeholder":"fmmb_cover"}`. With `DYNAMIC_TEXTURE` the source type is "Minecraft Resource" and the
source is `{"placeholder":"fmmb_cover"}`.

## Actions

| Name | Effect | Value |
|---|---|---|
| `fmmb_play_pause`, `fmmb_play`, `fmmb_pause` | play and pause | – |
| `fmmb_next_track`, `fmmb_previous_track` | another track | – |
| `fmmb_toggle_shuffle` | shuffle on or off | – |
| `fmmb_next_repeat_mode` | no repeat, whole list, one track | – |
| `fmmb_seek` | jump | position `90`, `1:30` or `25%`, distance `+10` or `-10` |
| `fmmb_next_player` | next player | – |
| `fmmb_select_player` | a certain player | `apple_music`, `spotify`, `browser` or `auto` |
| `fmmb_refresh` | read the player now | – |

If a player does not support a command, the log says for example `The action fmmb_seek had no effect: UNSUPPORTED`.
