package dev.historicaltextures.config;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.catalog.LegacyChest;
import dev.historicaltextures.catalog.LegacyModels;
import dev.historicaltextures.catalog.ReleaseTimeline;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReleasePresetTest {
	private final HistoricalCatalog catalog = HistoricalCatalog.get();
	private final List<Preset> presets = BuiltInPresets.create(catalog);

	private String choice(Preset preset, String path) {
		return preset.textureChoices().get("minecraft:textures/" + path + ".png");
	}

	private Preset build(String id) {
		return BuiltInPresets.resolve(catalog, HistoricalVersion.parse(id).orElseThrow());
	}

	@Test
	void oldPresetsProvideTheirOwnPackIconAndOpaqueInWorldMenus() throws Exception {
		for (String version : List.of("Alpha v1.2.6", "Beta 1.7.3", "1.8.9", "1.20.4")) {
			Preset preset = build(version);
			assertNotNull(choice(preset, "gui/pack"), version + " pack.png");
			for (String name : List.of("menu_background", "menu_list_background")) {
				String id = choice(preset, "gui/inworld_" + name);
				assertNotNull(id, version + " inworld_" + name);
				try (var inWorld = catalog.openAsset(catalog.textureVariant(id).orElseThrow().assetPath());
						var menu = catalog.openAsset(catalog.textureVariant(choice(preset, "gui/" + name)).orElseThrow().assetPath())) {
					byte[] bytes = inWorld.readAllBytes();
					assertArrayEquals(menu.readAllBytes(), bytes, version);
					assertEquals(255, ImageIO.read(new java.io.ByteArrayInputStream(bytes)).getRGB(0, 0) >>> 24);
				}
			}
		}
		assertNotEquals(choice(build("1.20.4"), "gui/inworld_menu_background"), choice(build("1.20.5"), "gui/inworld_menu_background"));
		var current = build("26.3");
		for (String name : List.of("pack", "inworld_menu_background", "inworld_menu_list_background")) {
			assertNull(choice(current, "gui/" + name));
		}
	}

	@Test
	void classicHappyGhastMatchesTheOldFaceResolutionAndAllWornHarnessesUntil1216() throws Exception {
		var layers = new java.util.ArrayList<>(List.of("entity/ghast/happy_ghast", "entity/ghast/happy_ghast_ropes"));
		for (String color : List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
				"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black")) {
			layers.add("entity/equipment/happy_ghast_body/" + color + "_harness");
		}
		var early = build("1.8.9");
		var before = build("1.21.5");
		var first = build("1.21.6");
		var current = build("26.3");
		var harnesses = new java.util.HashSet<String>();
		for (var path : layers) {
			var id = choice(before, path);
			assertNotNull(id, path);
			assertEquals(id, choice(early, path));
			assertNotEquals(id, choice(first, path), path);
			assertNotEquals(id, choice(current, path), path);
			var sheet = image(before, path);
			assertEquals(64, sheet.getWidth(), path);
			assertEquals(64, sheet.getHeight(), path);
			assertEquals(0, sheet.getRGB(63, 63) >>> 24);
			if (path.endsWith("_harness")) {
				assertTrue(harnesses.add(catalog.textureVariant(id).orElseThrow().assetPath()), path);
				assertEquals(255, sheet.getRGB(24, 8) >>> 24, path + " saddle");
				assertEquals(255, sheet.getRGB(9, 39) >>> 24, path + " goggles");
			}
		}
		assertEquals(16, harnesses.size());
		assertNull(choice(before, "entity/ghast/happy_ghast_baby"));
		assertNotNull(choice(first, "entity/ghast/happy_ghast_baby"));
	}

	@Test
	void nyliumKeepsItsGrowthAndMatchesBothOldNetherrackPatternsUntil114() throws Exception {
		for (String kind : List.of("crimson", "warped")) {
			String top = "block/" + kind + "_nylium";
			String side = top + "_side";
			var members = List.of("minecraft:textures/" + top + ".png", "minecraft:textures/" + side + ".png");
			var options = TextureGroups.versions(members, catalog.texturesByTarget(), catalog.releaseChoices());
			var normal = build("1.16");
			assertEquals(choice(normal, side), choice(build("1.14"), side));
			var modern = image(normal, side);
			var other = image(normal, "block/" + (kind.equals("warped") ? "crimson" : "warped") + "_nylium_side");
			for (var preset : List.of(build("Beta 1.7.3"), build("1.13.2"))) {
				assertTrue(options.stream().anyMatch(option -> TextureGroups.matches(option, members, preset.textureChoices()::get)));
				assertEquals(choice(normal, top), choice(preset, top));
				assertNotEquals(choice(normal, side), choice(preset, side));
				var rock = image(preset, "block/netherrack");
				var actual = image(preset, side);
				for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
					int vegetation = modern.getRGB(x * modern.getWidth() / 16, y * modern.getHeight() / 16);
					int alternate = other.getRGB(x * other.getWidth() / 16, y * other.getHeight() / 16);
					int expected = vegetation == alternate ? rock.getRGB(x * rock.getWidth() / 16, y * rock.getHeight() / 16) : vegetation;
					assertEquals(expected, actual.getRGB(x, y), preset.name() + " " + side + " " + x + "," + y);
				}
			}
		}
	}

	private java.awt.image.BufferedImage image(Preset preset, String path) throws java.io.IOException {
		var variant = catalog.textureVariant(choice(preset, path)).orElseThrow();
		try (var input = catalog.openAsset(variant.assetPath())) {
			return ImageIO.read(input);
		}
	}

	@Test
	void pocketBlocksAreCompleteBedrockOptionsBeforeTheirJavaReleases() {
		if (catalog.textureVariant("stonecutter_top_texture_be1_png").isEmpty()) {
			assertNotNull(choice(build("1.8.9"), "block/stonecutter_saw"));
			assertNotNull(choice(build("1.8.9"), "block/respawn_anchor_side0"));
			return;
		}
		var stone = build("1.13.2");
		assertEquals("stonecutter_top_texture_be1_png", choice(stone, "block/stonecutter_top"));
		assertEquals("stonecutter_side_texture_be1_png", choice(stone, "block/stonecutter_side"));
		assertNull(choice(stone, "block/stonecutter_saw"));
		assertNotNull(choice(build("1.14"), "block/stonecutter_saw"));
		assertNotEquals(choice(stone, "block/stonecutter_top"), choice(build("1.14"), "block/stonecutter_top"));
		var anchor = build("1.15.2");
		assertEquals("nether_reactor_core_texture_be1_png", choice(anchor, "block/respawn_anchor_top_off"));
		assertEquals("active_nether_reactor_core_texture_be1_png", choice(anchor, "block/respawn_anchor_top"));
		assertNotEquals(choice(anchor, "block/respawn_anchor_top"), choice(build("1.16"), "block/respawn_anchor_top"));
		for (String name : List.of("stonecutter", "respawn_anchor")) {
			var members = catalog.texturesByTarget().keySet().stream()
					.filter(path -> path.startsWith("minecraft:textures/block/" + name + "_")).toList();
			var options = TextureGroups.versions(members, catalog.texturesByTarget(), catalog.releaseChoices()).stream()
					.filter(option -> option.label().startsWith("Bedrock ")).toList();
			assertEquals(name.equals("stonecutter") ? 1 : 2, options.size(), name);
			assertTrue(TextureGroups.matches(options.getFirst(), members, stone.textureChoices()::get));
			for (var option : options) {
				var bedrock = BuiltInPresets.resolve(catalog, HistoricalVersion.parseEdition(option.label().split(" – ")[0]).orElseThrow());
				assertTrue(TextureGroups.matches(option, members, bedrock.textureChoices()::get), option.label());
				for (var id : option.choices().values()) assertTrue(catalog.textureVariant(id).orElseThrow()
						.editions().contains(dev.historicaltextures.catalog.CatalogEdition.BE));
			}
		}
	}

	@Test
	void oldPresetsUseTheFirstObtainableBundleInsteadOfTheExperimentalSprite() {
		String path = "item/bundle";
		String target = "minecraft:textures/item/bundle.png";
		String shipped = catalog.releaseChoices().get("1.21.2").get(target);
		assertNotNull(shipped);
		assertNotEquals(catalog.releaseChoices().get("1.17").get(target), shipped);
		for (String version : List.of("1.8.9", "1.17", "1.20.4", "1.21.1", "1.21.2")) {
			assertEquals(shipped, choice(build(version), path), version);
		}
	}

	@Test
	void historicalSignSheetsCoverBothFacesAndEdgesOfTheCurrentModel() throws Exception {
		var preset = build("1.16");
		for (String wood : List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "crimson", "warped")) {
			for (boolean hanging : List.of(false, true)) {
				String path = "block/" + wood + (hanging ? "_hanging_sign" : "_sign");
				String id = choice(preset, path);
				assertNotNull(id, path);
				var variant = catalog.textureVariant(id).orElseThrow();
				try (var stream = catalog.openAsset(variant.assetPath())) {
					var image = ImageIO.read(stream);
					// UVs in template_{wall_,}sign and template_hanging_sign use a square sheet.
					for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
						boolean board = hanging ? y >= 16 && y < 26
								: x < 26 && ((y >= 16 && y < 28) || (y >= 2 && y < 14));
						if (board) assertEquals(255, image.getRGB(x * image.getWidth() / 32, y * image.getHeight() / 32) >>> 24,
								id + " transparent at " + x + "," + y);
					}
				}
			}
		}
	}

	@Test
	void classicMetalTilesMovedWhenDiamondWasAdded() {
		var classic = build("c0.30_01c");
		var infdev = build("inf-20100618");
		for (String name : List.of("iron_block", "gold_block", "oak_leaves")) {
			assertEquals(choice(infdev, "block/" + name), choice(classic, "block/" + name), name);
		}
		assertEquals(choice(build("Alpha v1.0.4"), "block/snow"), choice(infdev, "block/snow"));
		assertEquals(choice(build("Alpha v1.0.4"), "block/ice"), choice(infdev, "block/ice"));
		assertNotEquals(choice(classic, "block/iron_block"), choice(classic, "block/oak_leaves"));
	}

	@Test
	void intermediateAtlasesOverrideWikiDatesAndDistinguishThePistonFaceFromItsRecess() {
		var piston = build("Beta 1.7");
		assertEquals(choice(build("Beta 1.7.3"), "block/piston_top"), choice(piston, "block/piston_top"));
		assertEquals(choice(piston, "block/piston_top"), choice(build("rd-132211"), "block/piston_top"));
		assertNotEquals(choice(piston, "block/piston_inner"), choice(piston, "block/piston_top"));
		catalog.textureVariant("piston_top_texture_je1_be1_png").ifPresent(recess -> {
			var bedrock = BuiltInPresets.resolve(catalog, HistoricalVersion.parseEdition("Bedrock 0.2.0").orElseThrow());
			assertEquals(recess.id(), choice(bedrock, "block/piston_inner"));
			assertNotEquals(recess.id(), choice(bedrock, "block/piston_top"));
		});
		for (String path : List.of("block/chiseled_sandstone", "block/cut_sandstone", "block/sandstone")) {
			assertNotEquals(choice(build("1.2.3"), path), choice(build("1.2.4"), path));
			assertEquals(choice(build("1.2.4"), path), choice(build("1.2.5"), path));
		}
		assertEquals(choice(build("1.3.1"), "block/melon_stem"), choice(build("1.3"), "block/melon_stem"));
		assertEquals(choice(build("1.4.2"), "item/beef"), choice(build("1.4"), "item/beef"));
		assertEquals(choice(build("1.4.2"), "block/repeater"), choice(build("1.4.1"), "block/repeater"));
	}

	@Test
	void snapshotChangesAreVisibleWithoutLeakingAcrossBranches() {
		String pane = "block/red_stained_glass_pane_top";
		assertNotEquals(choice(build("13w41a"), pane), choice(build("13w42a"), pane));
		assertEquals(choice(build("1.7.2"), pane), choice(build("1.6.4"), pane));
		String box = "block/red_shulker_box";
		assertNotEquals(choice(build("1.12-pre3"), box), choice(build("1.12-pre4"), box));
		assertEquals(choice(build("1.12-pre4"), box), choice(build("1.12"), box));
		String sword = "item/wooden_sword";
		assertNotEquals(choice(build("15w14a"), sword), choice(build("1.8.3"), sword));
		assertEquals(choice(build("1.8.3"), sword), choice(build("1.8.4"), sword));
		String sheep = "entity/sheep/sheep";
		assertNotEquals(choice(build("1.20.1"), sheep), choice(build("23w31a"), sheep));
		assertEquals(choice(build("23w31a"), sheep), choice(build("1.20.2"), sheep));
	}

	@Test
	void onlyTheThreeDimensionalSpyglassUsesTheHandGeometryInDisplays() throws Exception {
		String target = "minecraft:textures/item/spyglass.png";
		String model = "models/item/spyglass.json";
		String variant = build("20w48a").textureChoices().get(target);
		assertEquals(variant, build("21w08b").textureChoices().get(target));
		for (String version : List.of("1.16.5", "20w46a", "21w10a", "1.17")) {
			assertFalse(LegacyModels.filesFor(target, build(version).textureChoices().get(target)).containsKey(model), version);
		}
		String file = LegacyModels.filesFor(target, variant).get(model);
		assertNotNull(file);
		try (var input = LegacyModels.open(file)) {
			var json = com.google.gson.JsonParser.parseString(new String(input.readAllBytes(),
					java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
			assertEquals("minecraft:item/spyglass_in_hand", json.get("parent").getAsString());
			assertEquals("minecraft:item/spyglass", json.getAsJsonObject("textures").get("spyglass").getAsString());
		}
	}

	@Test
	void oldPresetsGiveLaterMobsTheirEarliestBabyModel() {
		String hoglin = "entity/hoglin/hoglin_baby";
		for (String version : List.of("1.8.9", "1.16", "1.21.11", "26.1-snapshot-1")) {
			var preset = build(version);
			assertEquals("legacy_baby", choice(preset, hoglin), version);
			assertEquals("legacy_baby", choice(preset, "entity/chicken/chicken_warm_baby"), version);
		}
		assertNotEquals("legacy_baby", choice(build("26.1-snapshot-8"), hoglin));
	}

	@Test
	void layeredVillagersAndReleaseCandidateBabiesHaveTheirOwnBoundaries() {
		var old = build("18w49a");
		var layered = build("18w50a");
		assertNotEquals(choice(old, "entity/villager/villager"), choice(layered, "entity/villager/villager"));
		assertTrue(old.hideVillagerHood());
		assertFalse(layered.hideVillagerHood());
		String plains = "textures/entity/villager/type/plains.png";
		assertTrue(dev.historicaltextures.catalog.LegacyTextureFixes.layersToBlank(old.textureChoices(), catalog).contains(plains));
		assertFalse(dev.historicaltextures.catalog.LegacyTextureFixes.layersToBlank(layered.textureChoices(), catalog).contains(plains));
		for (String version : List.of("1.21.4-pre3", "1.21.4-rc1", "1.21.4", "26.1-snapshot-1")) {
			assertEquals("legacy_baby", choice(build(version), "entity/cow/cow_temperate_baby"), version);
		}
		String cow = "entity/cow/cow_temperate_baby";
		String villager = "entity/villager/villager_baby";
		assertEquals("legacy_baby", choice(build("Beta 1.9 Prerelease 2"), cow));
		assertEquals("legacy_baby", choice(build("Beta 1.9 Prerelease 3"), cow));
		assertEquals(choice(build("26.1"), cow), choice(build("26.1-snapshot-2"), cow));
		assertEquals(choice(build("26.1"), cow), choice(build("26.1-snapshot-3"), cow));
		assertEquals("legacy_baby", choice(build("26.1-snapshot-6"), villager));
		assertEquals(choice(build("26.1"), villager), choice(build("26.1-snapshot-7"), villager));
		assertFalse(build("26.1-rc-1").textureChoices().containsValue("legacy_baby"));
		assertFalse(build("26.1").textureChoices().containsValue("legacy_baby"));
	}

	@Test
	void datedRecordingsDoNotPlayOutsideTheirHistory() {
		if (catalog.soundVariant("cow_old_ogg").isEmpty()) return;
		assertTrue(build("rd-132211").soundChoices().isEmpty());
		assertEquals(List.of("cow_old_ogg"), build("a1.0.8").soundChoices().get("entity.cow.ambient"));
		assertEquals(4, clips(build("a1.0.9"), "entity.cow.ambient").size());
		assertEquals(4, clips(build("12w37a"), "entity.skeleton.death").size());
		assertEquals(3, clips(build("1.0-rc1"), "entity.player.hurt").size());
		assertFalse(build("12w38a").soundChoices().containsKey("entity.cow.ambient"));
		assertEquals("entity.experience_orb.pickup", catalog.soundVariant("xp_old_ogg").orElseThrow().soundEvent());
		assertEquals(List.of("XP Old.ogg"), clips(build("13w23b"), "entity.player.levelup"));
		assertFalse(build("13w23b").soundChoices().containsKey("entity.experience_orb.pickup"));
		assertFalse(build("13w24a").soundChoices().containsKey("entity.player.levelup"));
		assertEquals(4, clips(build("24w35a"), "entity.generic.explode").size());
		assertFalse(build("24w36a").soundChoices().containsKey("entity.generic.explode"));
	}

	@Test
	void reusedAtlasSlotsOnlyCountAfterTheCorrectBlockAppears() {
		for (var group : Map.of("Beta 1.8", List.of("stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "iron_bars"),
				"1.2.1", List.of("jungle_log_top"), "1.3.1", List.of("emerald_block"), "1.4.2", List.of("beacon")).entrySet()) {
			for (var name : group.getValue()) {
				String target = "minecraft:textures/block/" + name + ".png";
				var first = catalog.releaseChoices().entrySet().stream().filter(entry -> entry.getValue().containsKey(target))
						.min(java.util.Comparator.comparingLong(entry -> HistoricalVersion.orderOf(entry.getKey()))).orElseThrow();
				assertEquals(group.getKey(), first.getKey(), name);
				assertEquals(first.getValue().get(target), presets.getFirst().textureChoices().get(target), name);
			}
		}
	}

	@Test
	void redstoneUpdateUsesTheSameArtworkAcrossTheResourcePackRename() {
		var redstone = catalog.releaseChoices().get("1.5");
		var renamed = catalog.releaseChoices().get("1.6.1");
		for (String name : List.of("block/cobblestone", "block/stone_bricks", "block/redstone_block", "block/quartz_block_top",
				"block/activator_rail", "block/comparator_on", "item/hopper_minecart", "item/map", "item/filled_map")) {
			String key = "minecraft:textures/" + name + ".png";
			assertNotNull(redstone.get(key), name);
			assertEquals(renamed.get(key), redstone.get(key), name);
		}
	}

	@Test
	void preGlassPresetsUseTheRevisionShippedInJava172() {
		int colors = 0;
		for (var entry : catalog.releaseChoices().get("1.7.2").entrySet()) {
			if (!entry.getKey().endsWith("_stained_glass.png")) continue;
			colors++;
			for (var preset : presets.subList(0, 5)) {
				assertEquals(entry.getValue(), preset.textureChoices().get(entry.getKey()), preset.name() + " " + entry.getKey());
			}
			var variant = catalog.textureVariant(entry.getValue()).orElseThrow();
			if (variant.textureTags().contains("JE2")) assertEquals("13w42a", variant.javaVersion());
		}
		assertEquals(16, colors);
	}

	@Test
	void chestCubeIsAnAtomicChoiceEndingAtBeta18() {
		for (String version : List.of("Alpha v1.2.6", "Beta 1.7.3", "Beta 1.8", "1.8.9", "26.3")) {
			var preset = BuiltInPresets.resolve(catalog, HistoricalVersion.parse(version).orElseThrow());
			boolean legacy = HistoricalVersion.orderOf(version) < HistoricalVersion.orderOf("Beta 1.8");
			for (String target : LegacyChest.TARGETS) assertEquals(legacy, preset.textureChoices().containsKey(target), version);
		}
		assertEquals("block/legacy_chest_front_right", LegacyChest.face("left", "north"));
		assertEquals("block/legacy_chest_back_left", LegacyChest.face("left", "south"));
		assertEquals("block/legacy_chest_front_left", LegacyChest.face("right", "north"));
		assertEquals("block/legacy_chest_back_right", LegacyChest.face("right", "south"));
	}

	@Test
	void releaseMenusHaveCompleteBackgroundsAndVersionedBranding() throws Exception {
		String face = "gui/title/background/panorama_";
		int complete = 0;
		for (var entry : catalog.releaseChoices().entrySet()) {
			var group = entry.getValue();
			int faces = 0;
			for (int i = 0; i < 6; i++) if (group.containsKey("minecraft:textures/" + face + i + ".png")) faces++;
			assertTrue(faces == 0 || faces == 6, entry.getKey());
			if (faces == 6) complete++;
		}
		assertTrue(complete >= 20);
		assertNotEquals(choice(presets.get(1), face + 0), choice(presets.get(2), face + 0));
		assertNotEquals(choice(presets.get(5), face + 0), choice(presets.get(7), face + 0));
		assertNotEquals(choice(presets.get(5), "gui/title/edition"), choice(presets.get(6), "gui/title/edition"));
		for (var preset : presets) {
			var logo = catalog.textureVariant(choice(preset, "gui/title/minecraft")).orElseThrow();
			try (var png = catalog.openAsset(logo.assetPath())) {
				var image = ImageIO.read(png);
				assertEquals(4 * image.getHeight(), image.getWidth());
			}
			var button = catalog.textureVariant(choice(preset, "gui/sprites/widget/button")).orElseThrow();
			try (var metadata = catalog.openMetadata(button)) {
				assertTrue(new String(metadata.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("nine_slice"));
			}
		}
		var current = BuiltInPresets.resolve(catalog, HistoricalVersion.parse("26.3").orElseThrow());
		assertNull(choice(current, face + 0));
		assertNull(choice(current, "gui/title/minecraft"));
	}

	@Test
	void mapParchmentAndMarkingsSurviveTheSingleLayerItemModel() throws Exception {
		String path = "item/filled_map";
		assertNotEquals(choice(build("16w38a"), path), choice(build("16w39a"), path));
		assertEquals(choice(build("1.11"), path), choice(build("16w39a"), path));
		assertNotEquals(choice(build("1.13.2"), path), choice(build("18w43a"), path));
		assertEquals(choice(build("1.14"), path), choice(build("18w43a"), path));
		assertNotEquals(choice(build("26.3-snapshot-6"), path), choice(build("26.3-snapshot-7"), path));
		assertEquals(choice(build("26.3-snapshot-7"), path), choice(build("26.3-rc-3"), path));
		assertEquals(choice(presets.get(1), "item/filled_map"), choice(presets.get(5), "item/filled_map"));
		for (Preset preset : presets) {
			String filled = choice(preset, "item/filled_map");
			String empty = choice(preset, "item/map");
			assertNotNull(filled);
			assertNotNull(empty);
			assertNotEquals(catalog.textureVariant(empty).orElseThrow().assetPath(),
					catalog.textureVariant(filled).orElseThrow().assetPath(), preset.name());
			assertNotNull(choice(preset, "map/decorations/player"));
			assertEquals(catalog.textureVariant(choice(preset, "map/map_background")).orElseThrow().assetPath(),
					catalog.textureVariant(choice(preset, "map/map_background_checkerboard")).orElseThrow().assetPath());
		}
		var current = BuiltInPresets.resolve(catalog, HistoricalVersion.parse("26.3").orElseThrow());
		assertNull(choice(current, "item/filled_map"));
		assertNull(choice(current, "item/map"));
		for (var pair : Map.of("map_item_je1_be1_png", "1.4.2", "map_item_be2_png", "1.14",
				"map_item_je4_be3_png", "26.3-snapshot-7").entrySet()) {
			catalog.textureVariant(pair.getKey()).ifPresent(filled -> {
				var edition = HistoricalVersion.parseEdition("Bedrock " + filled.bedrockVersion()).orElseThrow();
				var bedrock = BuiltInPresets.resolve(catalog, edition);
				assertEquals(filled.id(), choice(bedrock, path));
				assertEquals(choice(build(pair.getValue()), "item/map"), choice(bedrock, "item/map"));
			});
		}
	}

	@Test
	void oldSheepAndZombieVillagersSuppressOnlyIncompatibleLayers() {
		var old = presets.get(5).textureChoices();
		var blank = dev.historicaltextures.catalog.LegacyTextureFixes.layersToBlank(old, catalog);
		assertTrue(blank.contains("textures/entity/sheep/sheep_wool_undercoat.png"));
		assertTrue(blank.contains("textures/entity/zombie_villager/type/plains.png"));
		assertTrue(blank.contains("textures/entity/zombie_villager/profession/farmer.png"));
		assertTrue(blank.contains("textures/entity/zombie_villager/profession_level/stone.png"));
		assertTrue(dev.historicaltextures.catalog.LegacyModels.filesFor("minecraft:textures/entity/zombie_villager/zombie_villager.png",
				choice(presets.get(5), "entity/zombie_villager/zombie_villager")).containsKey("optifine/cem/zombie_villager.jem"));
		var modern = BuiltInPresets.resolve(catalog, HistoricalVersion.parse("1.21.5").orElseThrow());
		assertTrue(dev.historicaltextures.catalog.LegacyTextureFixes.layersToBlank(modern.textureChoices(), catalog)
				.stream().noneMatch(path -> path.contains("zombie_villager/") || path.contains("sheep/")));
	}

	@Test
	void animatedSpritesKeepTheirFrameMetadata() throws Exception {
		for (String block : List.of("fire_0", "fire_1", "water_still", "water_flow", "lantern", "soul_lantern", "copper_lantern")) {
			String target = "minecraft:textures/block/" + block + ".png";
			for (var variant : catalog.textureVariantsForTarget(target)) {
				try (var png = catalog.openAsset(variant.assetPath()); var metadata = catalog.openMetadata(variant)) {
					var image = ImageIO.read(png);
					if (image.getHeight() == image.getWidth()) continue;
					assertNotNull(metadata, variant.id());
					var animation = com.google.gson.JsonParser.parseString(new String(metadata.readAllBytes(),
							java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("animation");
					assertNotNull(animation, variant.id());
					if (block.equals("lantern")) assertEquals(8, animation.get("frametime").getAsInt());
					if (block.equals("fire_0")) assertEquals(32, animation.getAsJsonArray("frames").size());
				}
			}
		}
		assertNotNull(choice(presets.get(5), "block/fire_0"));
		assertEquals(catalog.releaseChoices().get("1.16").get("minecraft:textures/block/soul_lantern.png"),
				choice(presets.getFirst(), "block/soul_lantern"));
	}

	@Test
	void sharedSpawnEggsHaveIndependentJavaAndBedrockDates() {
		var cow = catalog.textureVariant("cow_spawn_egg_je2_be1_png");
		if (cow.isEmpty()) return; // Optional wiki export.
		assertEquals("12w01a", cow.get().javaVersion());
		assertEquals("0.7.0", cow.get().bedrockVersion());
		assertEquals("12w01a / 0.7.0", cow.get().versionLabel());
		for (Preset preset : presets) {
			assertEquals(cow.get().id(), choice(preset, "item/cow_spawn_egg"), preset.name());
		}
		var bedrock = BuiltInPresets.resolve(catalog, HistoricalVersion.parseBuild("Bedrock 0.7.0").orElseThrow());
		assertEquals(cow.get().id(), choice(bedrock, "item/cow_spawn_egg"));
		var redesign = BuiltInPresets.resolve(catalog, HistoricalVersion.parse("25w08a").orElseThrow());
		assertEquals("cow_spawn_egg_je3_be2_png", choice(redesign, "item/cow_spawn_egg"));
	}

	@Test
	void javaPresetsUseTheTwoLayerEggsUntilTheRedesignWithOrWithoutWikiArt() throws Exception {
		var old = BuiltInPresets.resolve(catalog, HistoricalVersion.parse("25w07a").orElseThrow());
		var modern = BuiltInPresets.resolve(catalog, HistoricalVersion.parse("25w08a").orElseThrow());
		long redesign = HistoricalVersion.orderOf("25w08a");
		int classic = 0;
		for (var entry : old.textureChoices().entrySet()) {
			String target = entry.getKey();
			if (!target.endsWith("_spawn_egg.png")) continue;
			var variant = catalog.textureVariant(entry.getValue()).orElseThrow();
			long date = HistoricalVersion.orderOf(variant.javaVersion());
			assertTrue(date >= 0 && BuiltInPresets.isJavaVariant(variant), target);
			if (date >= redesign) continue; // Mobs added after the redesign.
			classic++;
			try (var stream = catalog.openAsset(variant.assetPath())) {
				assertNotNull(ImageIO.read(stream), target);
			}
			String replacement = modern.textureChoices().get(target);
			if (replacement != null) {
				assertTrue(HistoricalVersion.orderOf(catalog.textureVariant(replacement).orElseThrow().javaVersion()) >= redesign, target);
			}
		}
		assertEquals(81, classic);
		assertEquals("12w01a", eggVersion("1.2.5", "enderman"));
		assertEquals("17w13a", eggVersion("1.12.2", "parrot"));
		assertEquals("18w43a", eggVersion("1.14", "pillager"));
	}

	@Test
	void eggRecolorsSwitchAtTheirJavaBuilds() {
		assertEquals("18w07a", eggVersion("18w18a", "phantom"));
		assertEquals("18w19a", eggVersion("18w19a", "phantom"));
		assertEquals("19w34a", eggVersion("19w40a", "bee"));
		assertEquals("19w41a", eggVersion("19w41a", "bee"));
		assertEquals("16w20a", eggVersion("1.19.2", "polar_bear"));
		assertEquals("22w44a", eggVersion("1.19.3", "polar_bear"));
		assertEquals("23w07a", eggVersion("23w07a", "sniffer"));
		assertEquals("1.19.4-pre1", eggVersion("1.19.4", "sniffer"));
	}

	private String eggVersion(String version, String mob) {
		var preset = BuiltInPresets.resolve(catalog, HistoricalVersion.parse(version).orElseThrow());
		return catalog.textureVariant(choice(preset, "item/" + mob + "_spawn_egg")).orElseThrow().javaVersion();
	}

	@Test
	void verifiedArtIsNeverLabelledLaterThanItsRelease() {
		assertTrue(catalog.releaseChoices().keySet().containsAll(BuiltInPresets.CUTOFFS));
		for (String cutoff : catalog.releaseChoices().keySet()) {
			var release = catalog.releaseChoices().get(cutoff);
			assertNotNull(release, cutoff);
			assertFalse(release.isEmpty(), cutoff);
			for (String id : release.values()) {
				String label = catalog.textureVariant(id).orElseThrow().javaVersion();
				int key = ReleaseTimeline.releaseKey(label);
				assertTrue(key >= 0 && key <= ReleaseTimeline.releaseKey(cutoff), id + " dated " + label + " in " + cutoff);
			}
		}
	}

	@Test
	void sandstonePickerNeverOffersAnIncompleteSet() {
		var members = List.of("minecraft:textures/block/sandstone.png", "minecraft:textures/block/sandstone_top.png",
				"minecraft:textures/block/sandstone_bottom.png");
		var versions = TextureGroups.versions(members, catalog.texturesByTarget(), catalog.releaseChoices());
		for (var version : versions) {
			assertTrue(version.choices().keySet().containsAll(members), version.toString());
		}
		for (var preset : presets.subList(1, presets.size())) {
			assertTrue(versions.stream().anyMatch(version -> TextureGroups.matches(version, members,
					preset.textureChoices()::get)), preset.name());
		}
	}

	@Test
	void earlyPresetsExcludeLaterSoundsAndUseSharedLogEnds() {
		var beta = presets.get(1);
		assertFalse(beta.soundChoices().containsKey("block.iron_trapdoor.open"));
		assertFalse(beta.soundChoices().containsKey("block.fence_gate.close"));
		assertFalse(beta.soundChoices().values().stream().flatMap(List::stream).anyMatch(id -> id.contains("2023_mob_vote")));
		assertNotNull(choice(beta, "block/birch_log_top"));
		assertNotNull(choice(beta, "block/spruce_log_top"));
		assertEquals("release_block_birch_log_top_ffb081a8215d419f", choice(presets.getFirst(), "block/birch_log_top"));
		assertFalse(catalog.releaseChoices().get("Alpha v1.2.6").containsKey("minecraft:textures/block/birch_log_top.png"));
		assertNotNull(choice(presets.getLast(), "entity/cow/cow_warm_baby"));
	}

	@Test
	void sharedToggleClipsHaveIndependentOpenAndCloseChoices() {
		for (var opening : catalog.soundVariants()) {
			String event = opening.soundEvent();
			if (!event.startsWith("block.") || !event.endsWith(".open") || !opening.wikiFile().contains("toggle")) {
				continue;
			}
			String closing = event.replace(".open", ".close");
			assertTrue(catalog.soundVariantsForEvent(closing).stream().anyMatch(variant ->
					variant.assetPath().equals(opening.assetPath()) && !variant.id().equals(opening.id())), closing);
			assertTrue(presets.stream().noneMatch(preset -> preset.soundChoices().containsKey(closing)), closing);
		}
	}

	@Test
	void bothDoorActionsSampleTheCorrectPairAndExplosionsChangeAtTheSoundUpdate() {
		if (catalog.soundVariant("door_opening_old_ogg").isEmpty()) return;
		var beta = presets.get(1);
		var rc = BuiltInPresets.resolve(catalog, HistoricalVersion.parse("1.0-rc1").orElseThrow());
		var split = BuiltInPresets.resolve(catalog, HistoricalVersion.parse("15w43a").orElseThrow());
		for (String block : List.of("wooden_door", "wooden_trapdoor", "iron_door", "iron_trapdoor", "fence_gate")) {
			for (String action : List.of("open", "close")) {
				String event = "block." + block + "." + action;
				if (!block.equals("iron_trapdoor") && !block.equals("fence_gate")) {
					assertEquals(List.of("Door closing old.ogg", "Door opening old.ogg"), clips(beta, event));
				}
				assertEquals(List.of("Door close.ogg", "Door open.ogg"), clips(presets.get(5), event));
				assertFalse(split.soundChoices().containsKey(event));
			}
		}
		assertEquals(List.of("Explosion Old.ogg"), clips(beta, "entity.generic.explode"));
		for (Preset preset : List.of(rc, presets.get(5))) {
			assertEquals(List.of("Explosion1.ogg", "Explosion2.ogg", "Explosion3.ogg", "Explosion4.ogg"),
					clips(preset, "entity.generic.explode"));
		}
	}

	private List<String> clips(Preset preset, String event) {
		return preset.soundChoices().getOrDefault(event, List.of()).stream().map(id -> {
			var variant = catalog.soundVariant(id).orElseThrow();
			assertEquals(event, variant.soundEvent());
			return variant.wikiFile();
		}).sorted().toList();
	}

	@Test
	void releaseArtCoversAllThreeFacesWithFirstKnownFallback() throws Exception {
		assertEquals("release_block_sandstone_b3c12f74c756a006", choice(presets.getFirst(), "block/sandstone"));
		assertFalse(catalog.releaseChoices().get("Alpha v1.2.6").containsKey("minecraft:textures/block/sandstone.png"));
		for (Preset preset : presets.subList(1, presets.size())) {
			for (String suffix : List.of("", "_top", "_bottom")) {
				String id = choice(preset, "block/sandstone" + suffix);
				assertNotNull(id, preset.name() + suffix);
				var variant = catalog.textureVariant(id).orElseThrow();
				try (var stream = catalog.openAsset(variant.assetPath())) {
					assertNotNull(ImageIO.read(stream));
				}
			}
		}
		assertEquals("release_block_red_sandstone_3f94de6decfa1df6", choice(presets.get(4), "block/red_sandstone"));
		assertFalse(catalog.releaseChoices().get("1.6.4").containsKey("minecraft:textures/block/red_sandstone.png"));
		assertNotNull(choice(presets.get(5), "block/red_sandstone"));
	}

	@Test
	void sharedLeavesAndVillagerUseRealReleaseArt() {
		Preset last = presets.getLast();
		for (String wood : List.of("oak", "birch", "dark_oak", "acacia")) {
			assertNotNull(choice(last, "block/" + wood + "_leaves"), wood);
		}
		assertNotNull(choice(last, "entity/villager/villager"));
		assertTrue(catalog.textureVariant("villager_texture_je1_png").isEmpty());
		assertEquals("release_entity_villager_villager_f96cc96f8bec253d", choice(presets.get(1), "entity/villager/villager"));
		assertFalse(catalog.releaseChoices().get("Beta 1.7.3").containsKey("minecraft:textures/entity/villager/villager.png"));
	}

	@Test
	void cachedReleaseChoicesAreValidAndExcludeAtlasPlaceholders() {
		for (Preset preset : presets) {
			for (var choice : preset.textureChoices().entrySet()) {
				if (choice.getValue().equals("legacy_baby")) {
					continue;
				}
				var variant = catalog.textureVariant(choice.getValue()).orElseThrow();
				assertTrue(variant.targets().contains(choice.getKey()), choice.toString());
			}
		}
		assertEquals("release_block_emerald_block_153af9ebc2b3aed9", choice(presets.getFirst(), "block/emerald_block"));
		String blaze = catalog.textureVariant("blaze_powder_je1_png").isPresent()
				? "blaze_powder_je1_png" : "release_item_blaze_powder_b4447d40a764613b";
		assertEquals(blaze, choice(presets.get(1), "item/blaze_powder"));
		assertFalse(catalog.releaseChoices().get("Alpha v1.2.6").containsKey("minecraft:textures/block/emerald_block.png"));
		assertFalse(catalog.releaseChoices().get("Beta 1.7.3").containsKey("minecraft:textures/item/blaze_powder.png"));
		assertEquals("legacy_baby", choice(presets.getLast(), "entity/cow/cow_temperate_baby"));
		assertEquals("legacy_baby", choice(presets.getFirst(), "entity/cow/cow_temperate_baby"));
	}

	@Test
	void previewPacksNeverMasqueradeAsJavaReleases() {
		for (var variant : catalog.textureVariants()) {
			if (variant.textureTags().stream().anyMatch(tag -> tag.startsWith("TU"))) {
				assertEquals("", variant.javaVersion());
				assertTrue(variant.versionLabel().startsWith("Texture Update Preview"));
				assertTrue(presets.stream().noneMatch(preset -> preset.textureChoices().containsValue(variant.id())));
			}
		}
	}
}
