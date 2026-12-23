# Historical Textures

Fabric mod for **Minecraft 26.3+** that lets you pick historical textures, sound effects, background music, and jukebox discs. It combines the installed game's soundtrack and built-in Java Edition samples with optional local version archives and a local [minecraft.wiki](https://minecraft.wiki) catalog. The mod works offline while playing.

## Requirements

- Minecraft 26.3+
- Fabric Loader 0.20+
- Fabric API
- [Entity Model Features](https://modrinth.com/mod/entity-model-features) 3.3.12+ (needed for legacy entity models)
- [Entity Texture Features](https://modrinth.com/mod/entitytexturefeatures) 7.2.7+ (needed for legacy entity models)
- [Mod Menu](https://modrinth.com/mod/modmenu) (recommended)
- Java **25** for building (Gradle toolchains auto-download via Foojay)

## Player usage

1. Install the mod and Mod Menu.
2. Open **Mods → Historical Textures → Configure**.
3. Choose a tab (Blocks, Items, Entities, Other, Sounds, or Music), pick a target, then select a variant.
4. Close the configuration screen with Done or Esc to apply changes.

**Presets → Historical** groups Java builds by era (Classic, Alpha, Beta, and Release), version family, and exact build. One example is **Release → 1.8 → 1.8.9**. The browser includes builds with sampled artwork from Pre-Classic through 26.3 and the soundtrack milestones. Local archives and dated wiki entries can add more builds. **Snapshots**, **Bedrock**, and **Console** are independent filters, all off by default. Enable **Snapshots** for development builds, including individual artwork and soundtrack changes. Enable **Console** to browse **Console → Title Updates** when matching sources are available.

**Presets → Custom** lets you save current choices, import a pack, or overwrite and delete a saved preset. The historical filters are inactive here. On either tab, selecting a preset previews its choices. Press **Apply** to replace current choices and reload resources. Historical presets include the soundtrack and discs for the selected build.

Grouped blocks such as sandstone change their side, top, and bottom together. The preview uses Minecraft’s baked block models, including each face’s sprite, orientation, and tint. Drag to inspect the back or underside. Shared faces follow the selection for their source block. For example, the underside of a grass block uses your dirt texture.

With the optional wiki artwork, **Stonecutter** offers the Pocket Edition 0.6.0 cube and **Respawn Anchor** offers the 0.5.0 and 0.15.0 Nether Reactor Cores. Presets before Java 1.14 use the cube and those before 1.16 use the original core. A charged anchor uses the active core texture. These choices change appearance only.

Before Java 1.14, crimson and warped nylium use the exposed rock pattern from the preset’s netherrack. **Alpha Netherrack** and **Classic Netherrack** are also available in the block picker.

Before Java 1.21.6, Happy Ghasts have 16-pixel faces like the original Ghast. Their ropes and all 16 worn harness colors use the same scale. Select **Classic (16 px face)** under **Entities** to mix these layers with other presets. Ghastlings and inventory icons keep their own artwork.

**Other** groups the six title panorama faces together. Before Beta 1.8, the background uses tiled dirt. Historical presets also change the title logo, edition badge, buttons, and menu backgrounds where available. The controls and menu layout stay compatible with the installed client.

Before Beta 1.8, ordinary single and double chests use a full-block model with a fixed lid. Inventory icons follow the same model. Opening the inventory, collision, trapped chests, and ender chests keep their current behavior. Map selections cover the empty and filled item icons, parchment, and player marker. Older water uses the blue sprite without a second biome tint. Versions before the first available water sprites use the 1.5 artwork.

Baby mobs appear on the Entities tab as targets like **Baby Cow (Temperate)**. Their **Before baby update** variant restores the pre-26.1 baby model and reuses whichever texture you picked for the adult mob. Skins that share a model switch to or from the legacy layout together. Java presets older than the mob itself also use its earliest baby model. Older sheep hide the modern dyed undercoat around the face. Legacy zombie villagers use matching adult and baby geometry without the newer profession or biome layers.

Selections are stored in `config/historical_textures.json`. Generated pack files live in `config/historical_textures/overlay/`.

### Music and historical soundtracks

**Music** uses the same three columns and preview controls as **Sounds**. Java 26.3 supplies 70 background tracks and 22 discs. The library includes the menu, Creative, biomes, underwater, Nether, End, dragon fight, and credits. No wiki export is needed for those 92 tracks.

- Search by song, artist, or location. Select a title to preview it with **Play**, **Pause**, and the seek bar. Hover over a song to see its full name, first version, and where it plays. The Music and Jukebox/Note Blocks volume sliders also affect previews.
- Use a checkbox to enable or disable a song everywhere it appears. **Toggle shown** affects the filtered songs in the selected category. A location with no enabled tracks stays silent. Disabled discs stay silent in the jukebox.
- Choose **Presets → Historical → Beta → 1.7 → Beta 1.7.3** to preview twelve background tracks and the two discs **13** and **cat**. **Apply** loads that soundtrack along with the textures and effects. The Music tab shows the active version and lets you fine-tune its songs.
- Use **Settings… → Reset music** to restore the current soundtrack and discs while keeping your textures and effects. Applying the 26.3 preset also restores normal music playback.
- New **Custom** presets store your music choices. Older presets without music and imported texture packs leave them alone. Presets, **Reset music**, and **Clear all** preserve your recording device preference.

Minecraft still decides when music starts. Historical playback restricts each event to the songs available by the selected date, using the installed recordings. Bedrock and Legacy Console presets approximate their soundtracks with Java tracks and edition-specific cutoffs. A local wiki export containing **Magnetic Circuit (Calm4)** adds that optional Classic track.

### Historical sound effects

Dated effects follow their own recording histories. For example, the original cow recordings apply in Alpha v1.0.8, the next set runs from Alpha v1.0.9 through 12w37a, and the old XP level-up chime applies from 12w38a through 13w23b.

With the optional sound catalog installed, the original door clips and single explosion apply through Beta 1.9 Prerelease 6. The [RC1 Sound Update](https://minecraft.wiki/w/Java_Edition_RC1#Sound_Update) replaced them in November 2011. Java 1.8.9 uses the replacement door pair and four explosion recordings. Its `sounds.json` gives both door actions the same two choices. The presets reproduce that random choice until [15w43a](https://minecraft.wiki/w/Door#History), when opening and closing got distinct sounds.

### Record effects while listening to music

Record the game's sound effects while its music plays only in your headphones. On macOS, the mod handles the Minecraft side when [BlackHole 2ch](https://github.com/ExistentialAudio/BlackHole) is installed. Windows and Linux need a [manual setup](#windows-and-linux).

#### OBS on macOS

**Install BlackHole once**

1. Run `brew install blackhole-2ch` in Terminal, or use the installer from the [BlackHole page](https://github.com/ExistentialAudio/BlackHole). Choose the **2ch** version.
2. Restart your Mac.

**Start Minecraft**

3. Connect your headphones and choose them in **System Settings → Sound → Output**. Do not choose BlackHole or a Multi-Output Device there.
4. Start Minecraft. Keep **Options → Music & Sounds → Device** on **System Default**.
5. In the mod, open **Settings… → Recording…**. The status should read **OBS: record BlackHole 2ch**, followed by your headphones. No other Minecraft or Audio MIDI Setup changes are needed.

**Set up OBS**

6. Under **Sources**, click **+** and choose **Audio Input Capture**. Name it "Minecraft effects" and click **OK**.
7. Set **Device** to **BlackHole 2ch** and click **OK**.
8. Add **Window Capture** or **macOS Screen Capture** for the picture. In the **Audio Mixer**, mute that source and any **Desktop Audio** or application audio. [Those sources](https://obsproject.com/kb/macos-desktop-audio-capture-guide) can include the music.
9. In **Settings → Audio**, set any unused **Mic/Auxiliary Audio** device to **Disabled**.
10. To record your voice, add a second **Audio Input Capture** and choose your microphone. Avoid a Bluetooth headset's own microphone, which lowers its playback quality.
11. Leave **Audio Monitoring** off for the BlackHole source. You already hear the effects in your headphones.

**Test before a real session**

12. Start recording and trigger a game sound, such as breaking a block. The BlackHole meter should move.
13. In **Settings… → Recording…**, press **Test audio**. You should hear a two-note chime, but the BlackHole meter should stay still.
14. Stop recording and play the file. It should contain the game sound without the chime. Repeat with a song preview and a jukebox disc.

If BlackHole is missing from the OBS list, restart your Mac and reopen OBS. If the meter never moves, allow OBS under **System Settings → Privacy & Security → Microphone**, then check the status in step 5.

**How automatic setup works.** While Minecraft runs, the mod creates a private Multi-Output Device that sends the game's audio to your headphones and BlackHole. Music, music previews and discs go straight to your headphones. The mod follows the Mac's sound output when you switch headphones and does not change your system or Minecraft settings. macOS removes the private device when the game closes. Turn off **Set up automatically with BlackHole 2ch** to use the manual controls, or **Route jukebox discs with music** to record discs with the effects.

For [macOS Screenshot or QuickTime](https://support.apple.com/en-us/102618), choose **BlackHole 2ch** as the microphone input. Leave **Include System Audio** off where available. Use OBS if you also want a separate voice microphone.

#### Windows and Linux

Open **Settings… → Recording…** and enable **Separate music output**. This sends music and its previews to a named device. On Windows, send Minecraft's regular audio to [VB-CABLE](https://vb-audio.com/Cable/) **CABLE Input**, capture **CABLE Output** in OBS, and monitor that source in your headphones. On Linux, send regular audio to a [PipeWire virtual sink](https://docs.pipewire.org/page_module_loopback.html), monitor it in your headphones, and capture only the sink's monitor. On either platform, choose the physical headphones for music, leave full desktop and application audio capture off, and run the same recording test.

The recorder must capture only the effects output. Desktop, system, or whole-application capture can include both streams, and a microphone can pick up speakers.

The device choice stays in the local config. Only distinct named outputs exposed by Java Sound appear. If the selected output cannot open, the mod mutes routed audio and shows a warning. Reconnect the device and use **Refresh devices** or choose another output. Recheck the recording after changing audio devices.

### Add local version archives

Place dated version evidence under `config/historical_textures/versions/`, then restart the game to rescan it. Examples include `1.8.9.jar`, `bedrock-1.10.0.mcpack`, `console-tu12.zip`, or an extracted folder such as `console-tu12/Common/res/gui/`. Java `.jar` and `.zip` archives, Bedrock `.mcpack` files, and directly named version folders are read as data only; client archives are never executed. Supported PNGs and validated sidecars are found under paths such as `assets/minecraft/textures/`, `textures/`, `gui/`, and `title/`, optionally nested under `res/` or `Common/res/`.

For a title panorama, provide all six faces together as square PNGs with equal dimensions. Local input is limited to supported texture mappings, not every release or every atlas. No real Console TU archives are supplied, and proprietary binaries or procedurally reconstructed interface art are not included. A Java Texture Update preview tag does not establish a Console version. Keep local archive files in place while using selections sourced from them. The local texture cache is deduplicated and limited to 128 MiB. The mod does not download game files in-game.

### Export and import presets

On either preset tab, select a preset and choose **Export** to write a standard Java resource-pack ZIP under `resourcepacks/`. Export uses the selected preset without applying it. It includes textures and required support files, but not sounds. It never activates the pack or overwrites an existing ZIP.

To import, put a ZIP or an unpacked resource-pack folder directly inside `resourcepacks/`, with files under `assets/minecraft/textures/...`. Open **Custom → Import…**, choose the pack, and select **Import**. Import matches decoded pixels and compatible metadata against existing choices for the same target, including verified **Current** and legacy choices. Unrelated, foreign, or edited artwork is skipped even when its filename matches. The result counts distinct saved target choices, not sidecar files. **Done** returns to the new Custom preset; if its name already exists, a suffix is added. If no choices match, nothing is saved. Imported choices still require explicit **Apply**.

Presets store variant IDs in `config/historical_textures_presets.json`, not copies of artwork. The source transfer pack is not needed afterward, but the underlying bundled catalog or local version evidence must remain available. Import does not add version evidence. Symlink inputs are not accepted, and archives are limited to 256 MiB.

## Building

```bash
./gradlew build
```

The first build fetches 43 pinned client archives, additional panorama images and about 57 MB of selected ZIP sections from Mojang. It verifies each download against a pinned SHA-1. A server that ignores byte ranges may return the whole archive. Gradle keeps them under `~/.gradle/caches/historical-textures/` (or the equivalent under `GRADLE_USER_HOME`). After warming the caches, use `./gradlew --offline build`. The old clients are read as ZIPs, never launched or packaged as JARs.

Ordinary builds **never crawl the wiki**. They merge a local wiki export if present. With no export, or with `-PincludeWiki=false`, the release catalog and vanilla music library still work. Wiki-only variants, historical sound effects, and Calm4 require their local assets.

### Optional wiki refresh

For the full crawl, run the export first, then build:

```bash
./gradlew indexWiki
./gradlew build
```

For a smaller override-only download use `./gradlew :wiki-indexer:indexQuick` instead. The local wiki export lives in `src/main/resources/assets/historical_textures/catalog/` and is ignored by Git. The merged catalog is generated separately in `wiki-indexer/build/releaseCatalog/`.

### Testing

```bash
./gradlew --offline test :wiki-indexer:test
./gradlew --offline build
./gradlew --offline -PincludeWiki=false build runClientGameTest
./gradlew --offline runClientGameTest
```

These offline commands require warmed Gradle caches. Client game tests require an active, unlocked graphical display. They exercise release-only and wiki-enabled configurations, including transfer fixtures; screenshots are saved under `build/run/clientGameTest/screenshots/`. Copy any screenshots you want to keep before the next run.

The verification client runs OpenAL on its null driver, sets the test client’s sound sliders to zero, and silences Java Sound effect previews after decoding. It checks each selected event’s pool and compares the loaded Ogg bytes to the expected catalog asset. Music tests cover historical boundaries, previews, preset selection, routing, and a missing output. On systems with a named device, the client also opens a silent stream on that device. These changes are confined to the test client. Verify actual recorder isolation with the short recording test above.

For a focused client run, set one of `HT_TEST_PREVIEWS_ONLY=1`, `HT_TEST_MENU_ONLY=1`, or `HT_TEST_SCENE_ONLY=1` before `./gradlew --offline runClientGameTest`. The full suite checks grouped block variants, compares baked faces with source pixels, and captures the menus, chests, water, lanterns, sheep, and burning zombie villagers.

#### Check a historical preset in Debug Mode

The optional [debug-world test](docs/historical-audit.md) applies one historical preset to Minecraft’s built-in block and entity grids. The entity grid arrived in 26.4 Snapshot 7, so this test uses an isolated 26.4.1 client. The mod and its regular tests still target 26.3.

```bash
./gradlew -PdebugWorld=1.6.4 :debug-world:runClientGameTest
```

Use a [local wiki export](#optional-wiki-refresh) for historical sound effects and additional textures. After the first run, add `--offline` to reuse the cached test client. Find the screenshots, searchable grid indexes, audio and results in `build/debug-world/<timestamp>/`. Add `-PmanualReview` to revisit individual views before the world closes. See the [review instructions and coverage limits](docs/historical-audit.md).

### Music data

`src/main/resources/assets/historical_textures/music-history.json` stores track introduction dates and changes to event weights and volumes. It uses [Mojang version metadata](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) and historical `sounds.json` entries mapped to the 26.3 paths. The Minecraft Wiki histories for [music](https://minecraft.wiki/w/Music#History), [discs](https://minecraft.wiki/w/Music_Disc#History), and [Calm4](https://minecraft.wiki/w/Magnetic_Circuit) help date additions where multiple builds shared an asset index. The mod reads song names and audio from Minecraft's resources. The music data file contains no audio.

### How presets resolve textures

The build samples 23 early Java clients and [20 newer clients](wiki-indexer/src/main/resources/modern-releases.txt). The [snapshot observations](wiki-indexer/src/main/resources/snapshot-textures.txt) record additional changes and reversions between those samples. April Fools artwork stays on its own branch. Additional dated evidence may come from recognized local archives or optional wiki entries. `ReleaseCatalog` reads block and item textures, including pre-1.5 atlas tiles, along with supported entity, map, and menu assets. Animated sprites such as fire and lanterns keep animation metadata so the game displays one frame at a time. The indexer uses compatible current animation timings when historic frame data is missing. `wiki-indexer/src/main/resources/legacy-paths.txt` maps each 1.13.2 path to an older filename stem, optionally followed by a zero-based atlas tile and the first sampled release ID that uses it. For example, `block/birch_log_top log_birch_top 21 b1.7.3` shares oak's end grain starting with the Beta sample. The [1.5 sprite mappings](src/shared/resources/assets/historical_textures/java-1.5-sprites.txt) cover names specific to the Redstone Update, including the old meanings of `stonebrick` and `map`.

From **12w01a** through **25w07a**, Java used two tinted layers for spawn eggs. Shared wiki images keep separate Java and Bedrock dates. For example, the cow egg is dated **12w01a / 0.7.0**. When a Java design is missing from the wiki export, the build colors the original 1.13.2 layers using [the recorded tints and build dates](wiki-indexer/src/main/resources/spawn-eggs.txt) from the [spawn egg history](https://minecraft.wiki/w/Spawn_Egg#History) and [color history](https://minecraft.wiki/w/Spawn_Egg_colors#History). From **25w08a** onward, Java presets use redesigned artwork when available and otherwise leave the vanilla egg in place.

Presets prefer evidence from the exact build in the selected edition, then the most recent compatible artwork at or before that build. For a Java texture that did not exist yet, the fallback uses the final revision from its earliest known release cycle. For example, stained glass changed in **13w41a** and **13w42a**. Java **1.7.2** shipped the **13w42a** revision, so earlier presets use it even when a later release changed it again. Selecting **13w41a** itself still shows that snapshot’s artwork when available.

An observation in a sampled release takes precedence over estimates for the same build. If the release itself is unavailable, the last known change in its cycle is an estimate. Model-specific layers such as a sheep’s undercoat are omitted when incompatible with the older model. Effects never use future sounds. Missing choices leave the installed resources in place.

The catalog reuses a wiki variant when a release has identical pixels for that target. A label records when the art was observed and may differ from its introduction date. Texture Update preview numbers do not establish Java releases. Coverage depends on the available archives, and some procedural textures, animation timing, and model details can differ from the original game.

## Architecture

- **wiki-indexer** — release catalog generator and optional MediaWiki crawler
- **HistoricalCatalog** — loads bundled `catalog.json` and assets from the mod JAR
- **LocalVersionCatalog** — indexes local versions and caches supported textures read by `LocalTextureSource`
- **PresetStore** — stores custom preset choices in the config directory
- **ModConfig** — player choices
- **MusicCatalog** — historical event pools and version cutoffs
- **MusicPlayback** and **MusicRouter** — event selection and optional separate audio output
- **RecordingDevice** — private macOS output that feeds the headphones and BlackHole
- **OverlayPackManager** — writes a dynamic resource pack and enables it via `PackRepository`
- **ModMenu** — configuration UI

## Attribution

Sources: Java Edition client archives and minecraft.wiki. Wiki text is [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/). Minecraft assets remain property of Mojang/Microsoft. See the in-game **Credits** screen.

The classic nylium, Happy Ghast and harness designs draw inspiration from [Vanilla Tweaks](https://vanillatweaks.net/). The build makes these adaptations from client textures.

## Manual test checklist

- [ ] `./gradlew build` succeeds on JDK 25 toolchain
- [ ] Mod appears in Mod Menu with config button
- [ ] Select **Stone** → older variant → Done → stone texture changes in world
- [ ] Select **entity.cow.hurt** → old sound → hear change in game
- [ ] Rotate the furnace preview and check the front, side, and top against the block in the world
- [ ] Apply **Beta 1.7.3** and check the dirt title screen, full-block chest, blue water, and map icons
- [ ] Apply **1.8.9** and check the panorama, sheep faces, lanterns, and adult and baby zombie villagers on fire
- [ ] Preview and seek a song, then apply **Presets → Historical → Beta → 1.7 → Beta 1.7.3** and confirm only **13** and **cat** appear under Jukebox
- [ ] Open **Settings… → Recording…** from a non-music tab, cancel, and return to that tab
- [ ] With BlackHole 2ch installed, start the game on System Default and confirm **Recording…** shows it as the OBS device
- [ ] Verify that OBS records game effects while the chime, music preview, and routed discs are audible only in headphones
- [ ] **Clear all** → confirm → Done restores vanilla after reload
- [ ] Game launches offline (no wiki network needed)
- [ ] Historical snapshot and edition toggles filter their respective build lists
- [ ] Export a selected preset, then import its ZIP from `resourcepacks/` and apply the resulting Custom preset
