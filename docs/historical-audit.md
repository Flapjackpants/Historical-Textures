# Historical accuracy in Debug Mode

Apply one historical preset and inspect it in Minecraft’s own [Debug Mode](https://minecraft.wiki/w/Debug_mode#History). [Java 26.4 Snapshot 7](https://www.minecraft.net/en-us/article/minecraft-26-4-snapshot-7) added the entity grid, placed baby variants above adults and froze world ticks. The optional [test project](../debug-world/build.gradle) uses Minecraft 26.4.1 for those features. The shipped mod and ordinary client tests remain on 26.3.

The version argument selects the **appearance and audio**. The test runs the production preset resolver, overlay writer, model fixes and music selection against the newer client. It reads older clients as archive data. The test leaves Minecraft in charge of generating the world, placing the blocks and spawning the entities.

## Run one preset

Use JDK 25 and an unlocked graphical session. For full texture and historical effect coverage, prepare the [local wiki export](../README.md#optional-wiki-refresh). The first invocation downloads the separate game and Fabric dependencies.

```sh
./gradlew -PdebugWorld=1.6.4 :debug-world:runClientGameTest
```

Add `--offline` once the dependencies and catalog inputs are cached. Add `-PincludeWiki=false` to test with just the release catalog, even if a local wiki export is installed. The project is included only when `-PdebugWorld` is supplied. Use the qualified task above to run just the debug client. Ordinary builds and client tests leave it out.

The log prints the evidence directory under `build/debug-world/<timestamp>/`. The client creates a disposable world and restores the previous test preset, sound levels, render distance and HUD visibility on exit. Run other Gradle tasks after it closes to avoid replacing classes or resources during the test. Save any evidence you need before cleaning the build directory.

## Review the evidence

Start with `completed.txt` for counts and `discrepancies.txt` for findings. An interrupted run may lack a completion file. The test decodes each capture, flags solid-color frames and fails on unresolved findings after collecting the remaining views.

- Search `blocks.tsv` for a block and its state properties. Each row links the expected registry state and the actual client state to a PNG and world coordinates. The test checks the baked model for every state that uses one. Each view covers up to 20 × 12 cells. Nearby cells may also be visible.
- Search `entities.tsv` for an entity ID. Rows show the base and upper variants, their server positions and the associated PNG. Each view targets one or two cells. The camera pulls back for large mobs such as the giant and Ender Dragon. The test checks client renderers, baby status, age locking and disabled mob AI. A type with no persistent entity has a dash in the Y column.
- Open `preset.json` to see the exact variant IDs, effect choices and music selection. The test checks the active overlay against source assets, metadata and expected model adjustments. It also compares mapped artwork with independently archived pixels. Item and interface resources are covered by these checks even though Debug Mode has no item gallery.
- Use `audio.tsv` to inspect the weighted sound and music pools. Repeated slots indicate weight. A blank music pool means silence. An effect marked `vanilla` uses the host game. To listen, open `audio/historical_textures/<effect-id>.ogg` or `audio/<track-path>.ogg` without the trailing `@volume`. The test client stays muted.

### Revisit a view in the game

Add `-PmanualReview` to pause after the last capture. In another terminal, change to the evidence directory and wait for `current.txt`. Use a filename from either grid index. Send one command at a time and check `current.txt` for the response before continuing.

```sh
cat current.txt
printf 'view entities-2-4.png\n' > verdict.txt
# After the camera moves, inspect the cow and its baby.
printf 'view blocks-0-120.png\n' > verdict.txt
# When finished, close the world and write the result.
printf 'done\n' > verdict.txt
```

To report a problem, send a line such as `printf 'issue Wrong cow texture in entities-2-4.png\n' > verdict.txt`. Each finding is retained. The `done` command ends the review and preserves all automatic and manual failures.

## Verified run with Java 1.6.4

The 26.4.1 client captured 170 block views and 85 entity views. All 255 PNGs decoded successfully and had distinct contents. The test finished with zero unexplained discrepancies.

- **Blocks** — Of 37,840 registry cells, 37,838 matched directly. The red and brown mushrooms at `(39, 70, 249)` and `(39, 70, 247)` lacked support. Vanilla chunk postprocessing removed them. The test reports this separately only when the server and client agree on air, the state is marked for postprocessing, it cannot survive and Minecraft’s neighbor update returns the observed state. Both mushrooms still have model, loaded texture and archived pixel checks.
- **Entities** — 163 registry cells contained 195 server entities including 35 babies. Vanilla places a second adult wandering trader at Y=76. The marker stays on the server. The player, fishing bobber, leash knot and lightning bolt have no persistent grid entity. Some types have no visible geometry without extra data, such as an empty display. The grid shows default instances and the baby variants generated by Minecraft. It does not enumerate every skin, profession, item or pose.
- **Textures** — The preset selected 2,518 textures with the wiki export and 2,511 without it. Both runs passed all 489 independent pixel comparisons. The wiki-enabled choices matched the earlier 26.3 check of 1.6.4. A matching state or resource alone cannot prove that every face rendered correctly. Inspect the PNGs for visual defects.
- **Horses and foals** — The first images exposed gaps in the horse, skeleton horse and zombie horse, plus detached ears on donkeys and mules. The [skin converter](../wiki-indexer/src/main/java/dev/historicaltextures/indexer/LegacyHorseSkin.java) keeps the original 128 × 128 sheets for archive comparisons and remaps eleven skins to the 64 × 64 layout used by the host models. The conversion approximates the old geometry, including a single shared leg texture. The donkey and mule foal models also omit the adult chests. Recheck `entities-4-3.png`, `entities-8-4.png`, `entities-12-1.png`, `entities-2-11.png` and `entities-6-12.png`.
- **Audio** — All 81 event pools and 44 exported files matched the previous 1.6.4 results. Nine historical effect events shared six verified recordings. The music and disc pools contained 24 tracks. A separate full decode of the 30 distinct recordings covered 73 minutes without errors. The archived music event reference begins at 1.7.10-pre4, so it supplies no independent event rows for 1.6.4. File checks and decoding cannot judge sound by ear.

## Investigate a discrepancy

Check the screenshot and actual state or loaded resource first. Compare them with the original client atlas, PNG, asset index or dated change history. For an existing target, use the most recent compatible observation at or before the preset. For a Java texture added later, use the last revision in its first shipping cycle, including any reversion. Keep special branches isolated. Fix the source or resolver, add a regression test and repeat the affected preset.

## Earlier audit findings

The earlier 26.3 audit finished before the switch to Debug Mode. Its final pass covered 1,074 builds, including 915 launcher entries and 480 overlapping browser presets. It completed 1,082,764 archived pixel comparisons and 25,514 archived music event comparisons with zero automated discrepancies. The custom world and multi-version runner have been retired.

- **Version ordering** — The first pass exposed 20 unrecognized launcher IDs. The parser now handles Pre-Classic, Infdev, lettered Alpha and Beta builds, special branches and 26.1 patches. Patch development cycles and release candidates use their precise order.
- **Fallback artwork** — The first pass found 2,813 repeated problems across eleven entity and effect targets. The first-shipping-cycle rule now applies to these targets too. Legacy babies remain until each skin has dated evidence. The 26.1 snapshots introduced the new models in stages, including farm animals and pets in snapshot 2 and villagers in snapshot 7.
- **Blocks and items** — A wider comparison found 10,876 differing observations across 538 targets. Pinned observations now cover intermediate changes and reversions, including stained glass, shulker boxes and snapshot-only items. Corrections include Classic metal and leaf slots, wool, piston fronts, sandstone, stems, repeaters and food.
- **Models and maps** — Villager biome layers and hats now start at 18w50a. Ten builds from 20w48a through 21w08b needed the 3D spyglass model. The filled map had 57 wrong selections around changes at 16w39a, 18w43a and 26.3-snapshot-7. The reference gained 865 Java filled-map observations. Bedrock empty and filled icons now use the correct paired variants.
- **Audio** — Individual effect dates replace generic cutoffs. Hurt and death pools share recordings where appropriate. The historical XP chime applies to level-ups and the four replacement explosions end at 24w35a. Music is silent from Infdev until Alpha v1.0.14. The [2013 Music Update](https://minecraft.wiki/w/Java_Edition_2013_Music_Update) falls between 1.7.2 and 13w47a. Asset index 2 reduces the volume of Aerie, Firebugs and Labyrinthine to 0.4 starting at 22w45a.

## Reference data and limits

[Snapshot observations](../wiki-indexer/src/main/resources/snapshot-textures.txt) reference original ZIP ranges, legacy atlas positions or identical artwork already observed in another client. Each range has a client SHA-1, inclusive byte offsets and its own SHA-1. Gradle caches the verified sections as `.part` files. No downloads occur during gameplay.

The [pixel reference](../debug-world/src/main/resources/historical-pixels.txt) comes from original client PNGs and mapped atlas tiles. Each `@launcher` line inherits the preceding row. A fingerprint replaces one target and `-` removes it. The fingerprint is the first eight bytes of SHA-256 over big-endian width and height followed by row-major RGBA with fully transparent pixels zeroed. The game decoder collapses a 10× enlargement only after checking every subpixel. Update the reference from [Mojang’s client metadata](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) and the corresponding source pixels. Generating expected values from preset output would conceal regressions.

For filled maps, use the original atlas tile or standalone sprite. When a separate `_markings` layer exists, tint its RGB channels with `#46402e` using integer division by 255, preserving alpha. Composite the tinted markings over the base with source-over blending, rounding the two weighted components separately before adding them.

The [effect reference](../debug-world/src/main/resources/historical-effects.txt) pairs 29 original recordings in Mojang’s pre-1.6 asset index with their wiki filenames. The earlier pass verified all 29 and all 92 installed music and disc recordings against official hashes. Six other historical effects rely on local evidence. The test checks the weighted slots of each selected event and decodes the start of each exported recording.

The [music reference](../debug-world/src/main/resources/historical-music.txt) checks Java event pools from 1.7.10-pre4 onward. Each observation identifies the source asset index and SHA-1 of its `minecraft/sounds.json`. To update it, expand nested events and weights into individual slots, retain volume and sort by name. Match older filenames to the 23w43a names by comparing file hashes in indexes 9 and 10. Apply the former shared Nether and jungle/forest events to their corresponding modern biomes.

Check release history before dating changes from shared asset indexes. For example, index 1.16 includes Nether music added in 20w15a and Pigstep from 20w16a. Index 26 lists Lava Chicken for both 1.21.6 and 1.21.7. The disc first became playable in 1.21.7-rc1.

Coverage depends on surviving archives, verified mappings and the local catalog. Some early effect dates are estimates. Unsupported or undated choices may use the host game. Bedrock and Console presets depend on local evidence and approximate music with Java tracks. Historical renderers, procedural textures, models and animation timing can differ from the original clients.
