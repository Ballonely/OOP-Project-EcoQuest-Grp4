# Boss art exporter

The game draws its four code-drawn bosses from spritesheets in `assets/bosses/`:

| Boss | Sheet | Loaded by |
|---|---|---|
| Level 1 Trash Monster | `trash_monster.png` | `levels/residential/TrashMonsterSprites` |
| Level 2 Litter Beast | `litter_beast.png` | `levels/park/LitterBeastSprites` |
| Level 3 Waste King | `waste_king.png`, `waste_king_crown.png` | `levels/market/WasteKingSprites` |
| Level 5 Gridlock Golem | `gridlock_golem.png` | `levels/city/GridlockGolemSprites` |

This folder holds the procedural painters those sheets were made from (`*Art.java`) and the code that
bakes them (`*Sheet.java`, `ExportBossSheets.java`). None of it is part of the game build.

## Re-export the sheets

Run this after changing a painter, a pose, or a clip list in one of the `*Sprites` classes. From the
project root, after `run.bat` has compiled the game into `bin/`:

```
javac -encoding UTF-8 -cp bin -d tools/out -sourcepath tools/boss_art tools/boss_art/ExportBossSheets.java
java -cp "bin;tools/out" ExportBossSheets
```

## Sheet layout

Frames are packed 16 to a row. Their order is set by `SpriteSheet.Layout`: form 1 to 3, then each clip
in the order of the `*Sprites` class's `Clip` enum, then each variant, then each frame. The game and
the exporter both build that layout from the same enum, so changing a clip's frame count or variants
only needs a re-export.

Variants are extra copies of a clip with one detail changed:

- Litter Beast: how long the bottles on its back are (none, half or full), while fired bottles grow back.
- Waste King: crown on or thrown. Its idle loop also comes looking left, ahead or right.
- Gridlock Golem: which lamp of its traffic-light head is lit.

Shake, hit flashes, rage tints, evolution glow, fading and the Waste King's shrinking are not
baked into the frames. The game applies them when it draws each frame.
