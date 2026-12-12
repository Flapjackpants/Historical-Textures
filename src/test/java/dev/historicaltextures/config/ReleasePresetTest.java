package dev.historicaltextures.config;

import dev.historicaltextures.catalog.HistoricalCatalog;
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

	@Test
	void verifiedArtIsNeverLabelledLaterThanItsRelease() {
		assertEquals(BuiltInPresets.CUTOFFS.size(), catalog.releaseChoices().size());
		for (String cutoff : BuiltInPresets.CUTOFFS) {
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
		assertNull(choice(presets.getFirst(), "block/birch_log_top"));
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
	void legacyEventsUseOnlyTheMatchingAction() {
		if (catalog.soundVariant("door_opening_old_ogg").isEmpty()) {
			return;
		}
		for (String block : List.of("wooden_door", "wooden_trapdoor", "iron_door", "iron_trapdoor", "fence_gate")) {
			for (var action : Map.of("open", "Door opening old.ogg", "close", "Door closing old.ogg").entrySet()) {
				String event = "block." + block + "." + action.getKey();
				var ids = presets.get(5).soundChoices().get(event);
				assertNotNull(ids, event);
				assertEquals(List.of(action.getValue()), ids.stream().map(id -> catalog.soundVariant(id).orElseThrow().wikiFile()).toList());
				assertTrue(catalog.soundsByEvent().get(event).stream().anyMatch(variant -> ids.contains(variant.id())));
				assertFalse(presets.getLast().soundChoices().containsKey(event));
			}
		}
	}

	@Test
	void releaseArtCoversAllThreeFacesButDoesNotBackdateNewBlocks() throws Exception {
		assertNull(choice(presets.getFirst(), "block/sandstone"));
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
		assertNull(choice(presets.get(4), "block/red_sandstone"));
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
		assertNull(choice(presets.get(1), "entity/villager/villager"));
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
		assertNull(choice(presets.getFirst(), "block/emerald_block"));
		assertNull(choice(presets.get(1), "item/blaze_powder"));
		assertEquals("legacy_baby", choice(presets.getLast(), "entity/cow/cow_temperate_baby"));
		assertNull(choice(presets.getFirst(), "entity/cow/cow_temperate_baby"));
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
