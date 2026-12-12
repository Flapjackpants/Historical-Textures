# Historical Textures

Fabric mod for **Minecraft 26.3+** that lets you pick historical textures and sounds per block, item, entity, sound event, and other interface texture. It combines built-in Java Edition samples with optional local version archives and a local [minecraft.wiki](https://minecraft.wiki) catalog. The mod reads bundled and local resources, not the network, while playing.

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
3. Choose a tab (Blocks, Items, Entities, Sounds, or Other), pick a target, then select a variant.
4. Close the configuration screen (Done or Esc); changes apply and resources reload automatically.

**Presets → Historical** groups Java builds by era (Classic, Alpha, Beta, and Release), version family, and exact build—for example, **Release → 1.8 → 1.8.9**. The eight pinned Java samples are available by default; additional builds can appear from local archives or dated wiki entries. **Snapshots**, **Bedrock**, and **Console** are independent filters, all off by default. Enable **Console** to browse **Console → Title Updates** when matching sources are available.

**Presets → Custom** lets you save current choices, import a pack, or overwrite and delete a saved preset. The historical filters are inactive here. On either tab, selecting a preset previews its choices. Press **Apply** to replace current choices and reload resources.

Grouped blocks such as sandstone change their side, top, and bottom together. Shared faces belong to the source block, so changing a slab does not overwrite the base block's textures. The six panorama faces are presented as one target. Other includes interface textures such as title logos, button states, tooltip background and frame, and slot highlight when compatible artwork is available.

Baby mobs appear on the Entities tab as targets like **Baby Cow (Temperate)**. Their **Before baby update** variant restores the pre-26.1 baby model and reuses whichever texture you picked for the adult mob.

Selections are stored in `config/historical_textures.json`. Generated pack files live in `config/historical_textures/overlay/`.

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

Ordinary builds **never crawl the wiki**. They merge a local wiki export if present. With no export, or with `-PincludeWiki=false`, the mod contains the release catalog without wiki-only variants or historical sounds.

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

### How presets resolve textures

The eight pinned baseline samples are bundled at build time. Additional dated evidence may come from recognized local archives or optional wiki entries. `ReleaseCatalog` reads static block and item textures, including pre-1.5 atlas tiles, and legacy villager robes. `wiki-indexer/src/main/resources/legacy-paths.txt` maps each 1.13.2 path to an older filename stem, optionally followed by a zero-based atlas tile and the first sampled release ID that uses it. For example, `block/birch_log_top log_birch_top 21 b1.7.3` shares oak's end grain starting with the Beta sample. The current client must still have the target path.

For a texture target, resolution prefers the exact build in the same edition, then the latest known compatible artwork at or before the requested build. Only if no earlier artwork exists does it use the earliest known later variant; if no compatible variant exists, the game keeps vanilla. Sounds do not use future-version fallback. When release and wiki records have identical pixels for the same target, the catalog reuses the wiki variant; otherwise it stores a separate release variant. A release label is evidence that the art existed by that version, not necessarily its first appearance. Texture Update previews are not Java release numbers. Unmapped, animated, model-dependent, and procedurally drawn textures can still differ from the original game, and historical accuracy depends on available evidence.

## Architecture

- **wiki-indexer** — release catalog generator and optional MediaWiki crawler
- **HistoricalCatalog** — loads bundled `catalog.json` and assets from the mod JAR
- **LocalVersionCatalog** — indexes local versions and caches supported textures read by `LocalTextureSource`
- **PresetStore** — stores custom preset choices in the config directory
- **ModConfig** — player choices
- **OverlayPackManager** — writes a dynamic resource pack and enables it via `PackRepository`
- **ModMenu** — configuration UI

## Attribution

Sources: Java Edition client archives and minecraft.wiki. Wiki text is [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/). Minecraft assets remain property of Mojang/Microsoft. See the in-game **Credits** screen.

## Manual test checklist

- [ ] `./gradlew build` succeeds on JDK 25 toolchain
- [ ] Mod appears in Mod Menu with config button
- [ ] Select **Stone** → older variant → Done → stone texture changes in world
- [ ] Select **entity.cow.hurt** → old sound → hear change in game
- [ ] **Clear all** → confirm → Done restores vanilla after reload
- [ ] Game launches offline (no wiki network needed)
- [ ] Historical snapshot and edition toggles filter their respective build lists
- [ ] Export a selected preset, then import its ZIP from `resourcepacks/` and apply the resulting Custom preset
