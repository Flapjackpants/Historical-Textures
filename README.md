# Historical Textures

Fabric mod for **Minecraft 26.3+** that lets you pick historical textures and sounds per block, item, entity, and sound event. It combines Java Edition release textures with an optional local [minecraft.wiki](https://minecraft.wiki) catalog. The mod reads bundled resources, not the network, while playing.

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
3. Choose a tab (Blocks, Items, Entities, Sounds), pick a target, then select a historical variant.
4. Close the screen (Done or Esc); changes apply and resources reload automatically.

**Presets** applies a set of choices for one of eight Java Edition releases from Alpha v1.2.6 through 1.13.2. Grouped blocks such as sandstone change their side, top, and bottom together. Shared faces belong to the source block, so changing a slab does not overwrite the base block's textures.

Baby mobs appear on the Entities tab as targets like **Baby Cow (Temperate)**. Their **Before baby update** variant restores the pre-26.1 baby model and reuses whichever texture you picked for the adult mob.

Selections are stored in `config/historical_textures.json`. Generated pack files live in `config/historical_textures/overlay/`.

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
./gradlew test
./gradlew runClientGameTest
```

The Fabric client game test starts Minecraft, creates a singleplayer world, applies the Beta 1.7.3 and 1.8.9 presets, checks loaded sandstone resources and sound paths, and saves screenshots under `build/run/clientGameTest/screenshots/`. Use `./gradlew -PincludeWiki=false runClientGameTest` for the shorter release-only check without wiki fixtures. Copy any screenshots you want to keep before the next run.

### How presets resolve textures

`ReleaseCatalog` reads static block and item textures, including pre-1.5 atlas tiles, and legacy villager robes. `wiki-indexer/src/main/resources/legacy-paths.txt` maps each 1.13.2 path to an older filename stem, optionally followed by a zero-based atlas tile and the first sampled release ID that uses it. For example, `block/birch_log_top log_birch_top 21 b1.7.3` shares oak's end grain starting with the Beta sample. The current client must still have the target path.

When the release and wiki have identical pixels for the same target, the catalog reuses the wiki variant. Otherwise it stores a separate release variant. A release label is evidence that the art existed by that version, not necessarily its first appearance. The preset prefers the release match; uncovered targets, including many mobs, use dated Java wiki entries when available. Texture Update previews are not Java release numbers. Unmapped, animated, or model-dependent textures can still differ from the original game.

## Architecture

- **wiki-indexer** — release catalog generator and optional MediaWiki crawler
- **HistoricalCatalog** — loads bundled `catalog.json` and assets from the mod JAR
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
