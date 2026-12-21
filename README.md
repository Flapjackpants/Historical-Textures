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

**Presets → Historical** groups Java builds by era (Classic, Alpha, Beta, and Release), version family, and exact build. One example is **Release → 1.8 → 1.8.9**. The eight pinned Java samples and soundtrack milestones are available by default. Local archives and dated wiki entries can add more builds. **Snapshots**, **Bedrock**, and **Console** are independent filters, all off by default. Enable **Snapshots** to see the exact snapshots that added songs. Enable **Console** to browse **Console → Title Updates** when matching sources are available.

**Presets → Custom** lets you save current choices, import a pack, or overwrite and delete a saved preset. The historical filters are inactive here. On either tab, selecting a preset previews its choices. Press **Apply** to replace current choices and reload resources.

Grouped blocks such as sandstone change their side, top, and bottom together. Shared faces belong to the source block, so changing a slab does not overwrite the base block's textures. The six panorama faces are presented as one target. Other includes interface textures such as title logos, button states, tooltip background and frame, and slot highlight when compatible artwork is available.

Baby mobs appear on the Entities tab as targets like **Baby Cow (Temperate)**. Their **Before baby update** variant restores the pre-26.1 baby model and reuses whichever texture you picked for the adult mob.

Selections are stored in `config/historical_textures.json`. Generated pack files live in `config/historical_textures/overlay/`.

### Music and historical soundtracks

**Music** uses the same three columns and preview controls as **Sounds**. Java 26.3 supplies 70 background tracks and 22 discs. The library includes the menu, Creative, biomes, underwater, Nether, End, dragon fight, and credits. No wiki export is needed for those 92 tracks.

- Search by song, artist, or location. Select a title to preview it with **Play**, **Pause**, and the seek bar. Hover over a song to see its full name, first version, and where it plays. The Music and Jukebox/Note Blocks volume sliders also affect previews.
- Use a checkbox to enable or disable a song everywhere it appears. **Toggle shown** affects the filtered songs in the selected category. A location with no enabled tracks stays silent. Disabled discs stay silent in the jukebox.
- Choose **Era** to replace just the music selection. For example, **Beta 1.7.3** offers twelve background tracks and the two discs **13** and **cat**. Choose **Current** to restore the normal soundtrack.
- In **Presets → Historical**, select a build and check **Match music to preset version** to preview its songs. **Apply** loads them with the other choices and remembers the checkbox. It starts off, so applying a historical preset initially leaves your music alone.
- New **Custom** presets store your music choices. Older presets and imported texture packs leave them alone. **Clear all** restores the normal soundtrack and keeps the recording device preference.

Minecraft still decides when music starts. Historical playback restricts each event to the songs available by the selected date, using the installed recordings. Bedrock and Legacy Console presets approximate their soundtracks with Java tracks and edition-specific cutoffs. A local wiki export containing **Magnetic Circuit (Calm4)** adds that optional Classic track.

### Record effects while listening to music

**Music → Recording… → Separate music output** sends music and its previews to a named device. **Route jukebox discs with music** includes discs by default. The recorder must capture only the effects output. Desktop, system, or whole-application capture can include both streams, and a microphone can pick up speakers.

#### OBS on macOS

1. Install a virtual audio device such as [BlackHole 2ch](https://github.com/ExistentialAudio/BlackHole). In Audio MIDI Setup, [create a Multi-Output Device](https://support.apple.com/guide/audio-midi-setup/play-audio-through-multiple-devices-at-once-ams7c093f372/mac) containing your headphones and BlackHole. This lets you hear the game effects while sending them to OBS.
2. In Minecraft's **Music & Sounds** settings, set the regular output to the Multi-Output Device. In the mod's **Music → Recording…**, enable separation, choose the **physical headphones** as the music output, and press **Done**.
3. In OBS, add **Audio Input Capture** for **BlackHole 2ch**. Disable duplicate desktop, application, and [screen capture audio](https://obsproject.com/kb/macos-desktop-audio-capture-guide) sources. Add a microphone separately if desired.
4. Record a short test. Play a game effect, then use **Test audio** in the mod. You should hear the effect and the two-note chime in your headphones. The recording should contain only the effect. Repeat with a song preview and a disc before a real session.

For [macOS Screenshot or QuickTime](https://support.apple.com/en-us/102618), use the same device setup and choose **BlackHole 2ch** as the microphone input. Leave **Include System Audio** off where available. Use OBS if you also want a separate voice microphone.

#### Windows and Linux

The mod uses Java Sound to select the music output on each platform. On Windows, send Minecraft's regular audio to [VB-CABLE](https://vb-audio.com/Cable/) **CABLE Input**, capture **CABLE Output** in OBS, and monitor that source in your headphones. On Linux, send regular audio to a [PipeWire virtual sink](https://docs.pipewire.org/page_module_loopback.html), monitor it in your headphones, and capture only the sink's monitor. On either platform, choose the physical headphones for music, leave full desktop and application audio capture off, and run the same recording test.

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

The first build fetches eight pinned client archives from Mojang and checks their SHA-1s before use. Gradle keeps them under `~/.gradle/caches/historical-textures/` (or the equivalent under `GRADLE_USER_HOME`). After warming the caches, use `./gradlew --offline build`. The old clients are read as ZIPs, never launched or packaged as JARs.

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
./gradlew --offline -PincludeWiki=false runClientGameTest
./gradlew --offline runClientGameTest
```

These offline commands require warmed Gradle caches. Client game tests require an active, unlocked graphical display. They exercise release-only and wiki-enabled configurations, including transfer fixtures; screenshots are saved under `build/run/clientGameTest/screenshots/`. Copy any screenshots you want to keep before the next run.

The music tests cover historical boundaries, event selection, previews, presets, and a missing output. On systems with a named device and muted music, the client also opens a silent stream on that device. Verify actual recorder isolation with the short recording test above.

### Music data

`src/main/resources/assets/historical_textures/music-history.json` stores track introduction dates and changes to event weights and volumes. It uses [Mojang version metadata](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) and historical `sounds.json` entries mapped to the 26.3 paths. The Minecraft Wiki histories for [music](https://minecraft.wiki/w/Music#History), [discs](https://minecraft.wiki/w/Music_Disc#History), and [Calm4](https://minecraft.wiki/w/Magnetic_Circuit) help date additions where multiple builds shared an asset index. The mod reads song names and audio from Minecraft's resources. The music data file contains no audio.

### How presets resolve textures

The eight pinned baseline samples are bundled at build time. Additional dated evidence may come from recognized local archives or optional wiki entries. `ReleaseCatalog` reads static block and item textures, including pre-1.5 atlas tiles, and legacy villager robes. `wiki-indexer/src/main/resources/legacy-paths.txt` maps each 1.13.2 path to an older filename stem, optionally followed by a zero-based atlas tile and the first sampled release ID that uses it. For example, `block/birch_log_top log_birch_top 21 b1.7.3` shares oak's end grain starting with the Beta sample. The current client must still have the target path.

From **12w01a** through **25w07a**, Java used two tinted layers for spawn eggs. Shared wiki images keep separate Java and Bedrock dates. For example, the cow egg is dated **12w01a / 0.7.0**. When a Java design is missing from the wiki export, the build colors the original 1.13.2 layers using [the recorded tints and build dates](wiki-indexer/src/main/resources/spawn-eggs.txt) from the [spawn egg history](https://minecraft.wiki/w/Spawn_Egg#History) and [color history](https://minecraft.wiki/w/Spawn_Egg_colors#History). From **25w08a** onward, Java presets use redesigned artwork when available and otherwise leave the vanilla egg in place.

For a texture target, resolution prefers the exact build in the same edition, then the latest known compatible artwork at or before the requested build. Only if no earlier artwork exists does it use the earliest known later variant; if no compatible variant exists, the game keeps vanilla. Sounds do not use future-version fallback. When release and wiki records have identical pixels for the same target, the catalog reuses the wiki variant; otherwise it stores a separate release variant. A release label is evidence that the art existed by that version, not necessarily its first appearance. Texture Update previews are not Java release numbers. Unmapped, animated, model-dependent, and procedurally drawn textures can still differ from the original game, and historical accuracy depends on available evidence.

## Architecture

- **wiki-indexer** — release catalog generator and optional MediaWiki crawler
- **HistoricalCatalog** — loads bundled `catalog.json` and assets from the mod JAR
- **LocalVersionCatalog** — indexes local versions and caches supported textures read by `LocalTextureSource`
- **PresetStore** — stores custom preset choices in the config directory
- **ModConfig** — player choices
- **MusicCatalog** — historical event pools and version cutoffs
- **MusicPlayback** and **MusicRouter** — event selection and optional separate audio output
- **OverlayPackManager** — writes a dynamic resource pack and enables it via `PackRepository`
- **ModMenu** — configuration UI

## Attribution

Sources: Java Edition client archives and minecraft.wiki. Wiki text is [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/). Minecraft assets remain property of Mojang/Microsoft. See the in-game **Credits** screen.

## Manual test checklist

- [ ] `./gradlew build` succeeds on JDK 25 toolchain
- [ ] Mod appears in Mod Menu with config button
- [ ] Select **Stone** → older variant → Done → stone texture changes in world
- [ ] Select **entity.cow.hurt** → old sound → hear change in game
- [ ] Preview and seek a song, then choose **Beta 1.7.3** and confirm only **13** and **cat** appear under Jukebox
- [ ] Verify that OBS records game effects while the chime, music preview, and routed discs are audible only in headphones
- [ ] **Clear all** → confirm → Done restores vanilla after reload
- [ ] Game launches offline (no wiki network needed)
- [ ] Historical snapshot and edition toggles filter their respective build lists
- [ ] Export a selected preset, then import its ZIP from `resourcepacks/` and apply the resulting Custom preset
