# OOP-Project-EcoQuest-Grp4
A project for OOP that would be a game

<img width="1007" height="1296" alt="image" src="https://github.com/user-attachments/assets/a1391c1d-b23d-450c-868a-9b316da08447" />

## Group Janemba

### Grp Members:
- Jaden Charles Dacanay
- Benjiro Bahinting
- Jheremy Lobitaña
- Anthony Senining

---

## Eco Quest 

Eco Quest is an educational game where players take on the role of a city cleaner whose goal is to reduce pollution and keep the city clean. Players explore different areas, collect scattered garbage, and properly sort waste into categories such as recyclable, biodegradable, non-biodegradable, and hazardous. As the player cleans more areas, the city's cleanliness and environmental score improve. Each level has a boss that the player needs to defeat. The game aims to promote proper waste disposal, recycling, and environmental awareness while providing an interactive and enjoyable gaming experience.

### Basic Gameplay
1. **Start in a polluted area**
   The player controls a character walking around the city.
   Garbage is scattered around streets, parks, and other locations.
   There can be obstacles like cars, puddles, or blocked paths.

2. **Pick up garbage**
   The player approaches garbage and presses a button to collect it.
   Different garbage has different types:
   - Biodegradable
   - Recyclable
   - Non-recyclable
   - Hazardous

3. **Sort the garbage**
   The player must bring the garbage to the correct trash bin.
   Correct sorting gives points.
   Incorrect sorting loses points or health.

4. **Clean different areas**
   Levels include:
   - Level 1: Residential Street
   - Level 2: Public Park
   - Level 3: Market
   - Level 4: Beach
   - Level 5: City Center

---

## Java OOP Prototype Implementation (Unfinished Draft)

A fully object-oriented 2D arcade game built with pure Java (Swing/AWT, no external dependencies), reverse-engineered from the supplied reference UI mockup.

### Requirements
- JDK 17 or newer (uses Java switch expressions)

### Play in a browser

The website runs this same Java 17 Swing game through CheerpJ; visitors do not install a JDK.
The Netlify build compiles the Java source, bundles the game and its art, and publishes the
browser launcher. The existing desktop `run.bat` remains available.

On the website, click **Play EcoQuest** and use the keyboard controls below. The first launch
downloads a browser Java runtime and may take longer than later launches. The browser edition
uses the existing online EcoQuest account server through a same-origin Netlify proxy, so that
server must be available for account login and saved progress.

### Build & Run
You can run the game directly with the provided batch file:
```cmd
run.bat
```

**Developer account:** log in as `developer` (password shared within the team). It is built in,
works on every machine without registering, starts with ₱99,999 and is never saved. In any level
it shows a **Developer Tools** key guide (F1 hides/shows it):

| Key | Action |
|---|---|
| F1 | Show / hide the guide |
| F2 | Refill health |
| F3 | Clear all litter on the map |
| F9 | Summon the Trash Monster (Level 1) |
| F10 | Remove 1 litter (Level 1 boss -1 HP) |

### Unit tests
```cmd
test.bat
```
To also run the online account tests, start a server with a throwaway database
(`server.bat`, see `docs/DEPLOY.md`) and `set ECOQUEST_TEST_SERVER=http://localhost:8080` first.
Runs the JUnit 5 tests in `test/` (accounts and passcodes, level progress and stars, the shop
inventory, and the trash-based cleanliness meter). No Maven or Gradle is needed: the first run
downloads the JUnit console launcher into `lib/` and checks its SHA-1 checksum.

**Developer shortcut – test the Level 1 boss:** `boss.bat` (or `run.bat --boss`) skips login and
menus, signs in as the developer account and drops you straight into the Trash Monster fight
with the street already 75% clean. **R** restarts the fight.

Or from the command line (download `lib/jlayer-1.0.1.jar` first; `run.bat` does this for you):
```bash
mkdir -p bin
javac -encoding UTF-8 -d bin -cp lib/jlayer-1.0.1.jar $(find src -name "*.java")
java -cp "bin;lib/jlayer-1.0.1.jar" com.ecoquest.Main
```

### Music
The background music is MP3 files in `assets/music/`, one per screen group, level and boss.
The game decodes them with the JLayer MP3 decoder (LGPL), which `run.bat` downloads once into
`lib/` and checks against its SHA-1 checksum.

The songs themselves are composed in code in `src/com/ecoquest/ui/MusicPlayer.java`. After
changing a song, re-export the files (needs `ffmpeg` on the PATH):
```bash
javac -cp "bin;lib/jlayer-1.0.1.jar" -d tools/out tools/ExportMusic.java
java -cp "bin;tools/out;lib/jlayer-1.0.1.jar" ExportMusic
```
The tool checks that each file loops with no gap. If a file is missing or cannot be decoded,
the game synthesizes that song in code instead.

### Accounts and saved progress

EcoQuest prompts you to log in or register when it starts. Usernames must be
3-24 letters, numbers, or underscores; passwords must be 8-128 characters.
Each account's cumulative score, coins, level stars and shop items are saved
between runs. Passwords are saved as salted PBKDF2 hashes. Where they are saved
depends on whether a server address is set:

- **Online** (once `DEFAULT_URL` in `src/com/ecoquest/net/ServerConfig.java` is set,
  or the `ECOQUEST_SERVER` environment variable): accounts live on the EcoQuest
  server (`server/`, PostgreSQL), so players can log in from any device and share
  one leaderboard. Guest play still works offline. Deployment: `docs/DEPLOY.md`.
- **Local** (no address set): accounts are stored in `.ecoquest/` under your home
  folder and are not shared between computers.

### Controls
- **Move:** Arrow keys or WASD
- **Level 1:** E picks up nearby litter or sorts the selected item into a nearby bin; Q cycles the bag; H uses a purchased healing potion; R restarts
- **Menu navigate:** Up/Down, or mouse hover + click
- **Select / Start:** Space or Enter
- **Level selection:** Left/Right or Up/Down, then Space/Enter to start; Esc returns to the menu
- **Shop:** Left/Right or Up/Down to browse the catalog; click a card to select it; Esc or Back to Menu returns
- **Pause / Resume:** P
- **Back to menu (from Pause):** Esc
- **Return to menu (from Game Over):** Space

### Architecture

```
com.ecoquest
 ├─ Main.java                  Application entry point (JFrame bootstrap)
 ├─ core/
 │   ├─ Game.java              Game controller: JPanel + game loop thread,
 │   │                         state machine, decoupled update()/render()
 │   ├─ GameState.java         MAIN_MENU / LEVEL_SELECT / PLAYING / PAUSED / GAME_OVER
 │   └─ InputHandler.java      Polled keyboard + mouse state (no listener lag)
 ├─ net/                      JSON helper and the server address (ServerConfig)
 ├─ data/                     Accounts (AccountStore: local files or OnlineAccountStore),
 │                            level progress, shop inventory, cleaner roles,
 │                            and the account exceptions (AccountException and subclasses,
 │                            CorruptDataException for damaged save files)
 ├─ world/                    Shared gameplay engine used by every level
 │   ├─ GamePanel.java         In-level loop: update, render, boss flow
 │   ├─ GameHud.java           In-level HUD chips and the trash guide (reads GamePanel)
 │   ├─ Level.java             Abstract base for all levels (map, props, litter spots)
 │   ├─ Entity.java, Player.java, Garbage.java, TrashBin.java
 │   ├─ Config.java, Palette.java, PixelCanvas.java, TileRenderer.java
 │   ├─ SpriteSheet.java       Loads the boss spritesheets (assets/bosses/) and picks frames
 │   ├─ HudArt.java, PauseMenu.java, PickupFx.java, WaterImpact.java
 │   ├─ props/                 Reusable scenery: Prop, House, Car, Tree, Hedge, Puddle, ...
 │   └─ boss/                  Shared boss logic: TrashBoss, BossCore, BossEvolution, BossParticles
 ├─ levels/
 │   ├─ tutorial/              TutorialLevel
 │   ├─ residential/           Level 1: Level1Residential, Trash Monster boss and its sprites
 │   ├─ park/                  Level 2: Level2Park, Litter Beast boss and its sprites, park props
 │   ├─ market/                Level 3: Level3Market, WasteKing boss, CanSoldier minions, market art
 │   ├─ beach/                 Level 4: Level4Beach, Coastal (Sewage) Morphling boss
 │   └─ city/                  Level 5: Level5City, Gridlock Golem boss and its sprites, traffic
 ├─ util/                     Constants, Assets + AssetLoadException (image loading),
 │                            SettingsStore (saved settings, one error policy)
 └─ ui/
     ├─ MenuManager.java       Main menu screen (title, tagline, buttons,
     │                         top/bottom HUD strips) — matches reference art
     ├─ LevelSelectManager.java Level selection screen and stage navigation
     ├─ ShopManager.java       Shop catalog UI and navigation
     ├─ UIManager.java         In-game HUD, Pause overlay, Game Over overlay
     ├─ EcoLoopBackground.java Animated menu backdrop; EcoLoopScenery.java paints its planes
     └─ account/               Login / register screen (AccountScreen) and its pixel widgets
```
