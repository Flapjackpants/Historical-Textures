package dev.historicaltextures.config;

import dev.historicaltextures.catalog.PresetPackReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PresetStoreTest {
	@TempDir
	Path dir;

	private PresetStore store() {
		return new PresetStore(dir.resolve("presets.json"));
	}

	private PresetPackReader.Result imported(boolean hide) {
		return new PresetPackReader.Result(Map.of(
				"minecraft:textures/block/stone.png", "stone_je1",
				"minecraft:textures/block/dirt.png", "current:dirt"), hide, 7);
	}

	@Test
	void importedChoicesRoundTripWithoutSourceOrSounds() throws Exception {
		PresetStore store = store();
		for (boolean hide : List.of(true, false)) {
			Preset preset = store.createImported("Pack " + hide, imported(hide)).orElseThrow();
			assertEquals(imported(hide).textureChoices(), preset.textureChoices());
			assertEquals(Map.of(), preset.soundChoices());
			assertEquals(hide, preset.hideVillagerHood());
			assertFalse(preset.builtIn());
			assertTrue(store().userPresets().contains(preset));
		}
		String json = Files.readString(dir.resolve("presets.json"));
		assertFalse(json.contains("skipped"));
		assertFalse(json.contains("pngData"));
	}

	@Test
	void importUsesFirstFreeCaseInsensitiveNameWithoutReplacing() throws Exception {
		PresetStore store = store();
		Preset original = new Preset("PACK", Map.of("old", "choice"), Map.of("e", List.of("s")), false, false);
		store.save(original);
		store.save(new Preset("pack (2)", Map.of(), Map.of(), true, false));
		store.save(new Preset("Pack (4)", Map.of(), Map.of(), true, false));
		assertEquals("Pack (3)", store.createImported(" Pack ", imported(true)).orElseThrow().name());
		assertTrue(store().userPresets().contains(original));
		assertEquals(4, store().userPresets().size());
	}

	@Test
	void importedNamesAreSafeAndFitUtf16Limit() throws Exception {
		PresetStore store = store();
		assertEquals("CleanName", store.createImported(" \u00a7aClean\n\u0000\u202eName\u00a7 ", imported(true)).orElseThrow().name());
		assertEquals("Imported Pack", store.createImported(" \t\u00a7b\u200b ", imported(true)).orElseThrow().name());
		String stem = "x".repeat(31);
		assertEquals(stem, store.createImported(stem + "😀tail", imported(true)).orElseThrow().name());
		String full = "x".repeat(26) + "😀😀😀";
		assertEquals(full, store.createImported(full, imported(true)).orElseThrow().name());
		assertEquals("x".repeat(26) + "😀 (2)", store.createImported(full, imported(true)).orElseThrow().name());
	}

	@Test
	void emptyImportNeverTouchesMissingExistingOrUnreadableStore() throws Exception {
		var empty = new PresetPackReader.Result(Map.of(), false, 4);
		assertTrue(store().createImported("Empty", empty).isEmpty());
		assertFalse(Files.exists(dir.resolve("presets.json")));
		for (String contents : List.of("{\"presets\":[]}", "broken json")) {
			Files.writeString(dir.resolve("presets.json"), contents);
			PresetStore store = store();
			assertTrue(store.createImported("Empty", empty).isEmpty());
			assertTrue(store.userPresets().isEmpty());
			assertEquals(contents, Files.readString(dir.resolve("presets.json")));
		}
		try (var files = Files.list(dir)) {
			assertEquals(List.of("presets.json"), files.map(p -> p.getFileName().toString()).toList());
		}
	}

	@Test
	void failedImportWithNonDirectoryParentCreatesNoPhantom() throws Exception {
		Path parent = dir.resolve("blocked");
		Files.writeString(parent, "keep");
		PresetStore store = new PresetStore(parent.resolve("presets.json"));
		assertThrows(IOException.class, () -> store.createImported("Pack", imported(true)));
		assertTrue(store.userPresets().isEmpty());
		assertEquals("keep", Files.readString(parent));
	}

	@Test
	void blockedCorruptBackupPreservesDiskAndMemoryAndCleansTemporaryOutput() throws Exception {
		Path file = dir.resolve("presets.json");
		Files.writeString(file, "broken json");
		Path backup = Files.createDirectory(dir.resolve("presets.json.bak"));
		Files.writeString(backup.resolve("blocker"), "keep");
		PresetStore store = store();
		assertThrows(IOException.class, () -> store.createImported("Pack", imported(true)));
		assertEquals("broken json", Files.readString(file));
		assertTrue(store.userPresets().isEmpty());
		try (var files = Files.list(dir)) {
			assertEquals(2, files.count());
		}
	}

	@Test
	void corruptImportBacksUpBeforeReplacement() throws Exception {
		Files.writeString(dir.resolve("presets.json"), "broken json");
		Preset preset = store().createImported("Pack", imported(false)).orElseThrow();
		assertEquals("broken json", Files.readString(dir.resolve("presets.json.bak")));
		assertEquals(List.of(preset), store().userPresets());
	}

	@Test
	void importRejectsDirectoryAndSymlinkTargets() throws Exception {
		Path file = Files.createDirectory(dir.resolve("presets.json"));
		PresetStore directoryStore = store();
		assertThrows(IOException.class, () -> directoryStore.createImported("Pack", imported(true)));
		assertTrue(directoryStore.userPresets().isEmpty());
		Files.delete(file);
		Path target = dir.resolve("target.json");
		Files.writeString(target, "{\"presets\":[]}");
		Files.createSymbolicLink(file, target);
		PresetStore linkedStore = store();
		assertThrows(IOException.class, () -> linkedStore.createImported("Pack", imported(true)));
		assertTrue(linkedStore.userPresets().isEmpty());
		assertTrue(Files.isSymbolicLink(file));
		assertEquals("{\"presets\":[]}", Files.readString(target));
	}

	@Test
	void failedReplacementKeepsPreviouslyLoadedPresets() throws Exception {
		PresetStore store = store();
		Preset original = new Preset("Old", Map.of("old", "value"), Map.of(), true, false);
		store.save(original);
		Path file = dir.resolve("presets.json");
		Files.delete(file);
		Files.createDirectory(file);
		Files.writeString(file.resolve("blocker"), "keep");
		assertThrows(IOException.class, () -> store.createImported("Pack", imported(true)));
		assertEquals(List.of(original), store.userPresets());
		assertEquals("keep", Files.readString(file.resolve("blocker")));
		try (var files = Files.list(dir)) {
			assertEquals(1, files.count());
		}
	}

	@Test
	void encodingFailurePreservesExistingDiskAndMemoryWithoutTemporaryOutput() throws Exception {
		PresetStore store = store();
		Preset original = new Preset("Old", Map.of("old", "value"), Map.of(), true, false);
		store.save(original);
		String contents = Files.readString(dir.resolve("presets.json"));
		var malformed = new PresetPackReader.Result(Map.of("texture", "\ud800"), true, 0);
		assertThrows(IOException.class, () -> store.createImported("Pack", malformed));
		assertEquals(contents, Files.readString(dir.resolve("presets.json")));
		assertEquals(List.of(original), store.userPresets());
		assertEquals(List.of(original), store().userPresets());
		try (var files = Files.list(dir)) {
			assertEquals(List.of("presets.json"), files.map(p -> p.getFileName().toString()).toList());
		}
	}

	@Test
	void competingImportsCreateDistinctPersistedPresets() throws Exception {
		PresetStore store = store();
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> store.createImported("Pack", imported(true)).orElseThrow());
			var second = executor.submit(() -> store.createImported("Pack", imported(false)).orElseThrow());
			assertEquals(java.util.Set.of("Pack", "Pack (2)"), java.util.Set.of(first.get().name(), second.get().name()));
		}
		assertEquals(store.userPresets(), store().userPresets());
		assertEquals(2, store.userPresets().size());
	}

	@Test
	void saveLoadRoundTrip() {
		store().save(new Preset(
				"Mine",
				Map.of("minecraft:textures/block/stone.png", "stone_je1"),
				Map.of("entity.cow.ambient", List.of("cow_old")),
				false,
				false
		));

		List<Preset> presets = store().userPresets();
		assertEquals(1, presets.size());
		Preset preset = presets.get(0);
		assertEquals("Mine", preset.name());
		assertEquals(Map.of("minecraft:textures/block/stone.png", "stone_je1"), preset.textureChoices());
		assertEquals(Map.of("entity.cow.ambient", List.of("cow_old")), preset.soundChoices());
		assertFalse(preset.hideVillagerHood());
		assertFalse(preset.builtIn());
	}

	@Test
	void sameNameSaveReplacesCaseInsensitive() {
		PresetStore store = store();
		store.save(new Preset("My Preset", Map.of("a", "1"), Map.of(), true, false));
		store.save(new Preset("MY PRESET", Map.of("b", "2"), Map.of("e", List.of("s")), false, false));

		List<Preset> presets = store.userPresets();
		assertEquals(1, presets.size());
		assertEquals(Map.of("b", "2"), presets.get(0).textureChoices());
		assertEquals(Map.of("e", List.of("s")), presets.get(0).soundChoices());
		assertFalse(presets.get(0).hideVillagerHood());
	}

	@Test
	void deleteAndExists() {
		PresetStore store = store();
		assertFalse(store.exists("X"));
		store.save(new Preset("X", Map.of(), Map.of(), true, false));
		assertTrue(store.exists("x"));
		assertTrue(store.delete("X"));
		assertFalse(store.exists("X"));
		assertFalse(store.delete("X"));
		assertTrue(store().userPresets().isEmpty());
	}

	@Test
	void userPresetsSortedByNameCaseInsensitive() {
		PresetStore store = store();
		store.save(new Preset("charlie", Map.of(), Map.of(), true, false));
		store.save(new Preset("Alpha", Map.of(), Map.of(), true, false));
		store.save(new Preset("bravo", Map.of(), Map.of(), true, false));

		assertEquals(List.of("Alpha", "bravo", "charlie"),
				store.userPresets().stream().map(Preset::name).toList());
	}

	@Test
	void legacyStringSoundChoiceLoadsAsSingletonList() throws Exception {
		Files.writeString(dir.resolve("presets.json"), """
				{"presets":[{"name":"Old","textureChoices":{},"soundChoices":{"entity.cow.ambient":"cow_old"},"hideVillagerHood":false}]}
				""");

		List<Preset> presets = store().userPresets();

		assertEquals(1, presets.size());
		assertEquals(Map.of("entity.cow.ambient", List.of("cow_old")), presets.get(0).soundChoices());
	}

	@Test
	void severalSoundIdsRoundTrip() {
		PresetStore store = store();
		store.save(new Preset("Mine", Map.of(), Map.of("entity.cow.ambient", List.of("cow1", "cow2")), true, false));

		Preset preset = store().userPresets().get(0);
		assertEquals(Map.of("entity.cow.ambient", List.of("cow1", "cow2")), preset.soundChoices());
	}

	@Test
	void corruptFileStartsEmptyKeepsFileAndBacksUp() throws Exception {
		Path file = dir.resolve("presets.json");
		Files.writeString(file, "{ this is not json !!!");

		PresetStore store = store();
		assertTrue(store.userPresets().isEmpty());
		assertEquals("{ this is not json !!!", Files.readString(file));

		store.save(new Preset("Ok", Map.of("t", "v"), Map.of(), true, false));
		assertTrue(Files.readString(file).contains("\"Ok\""));
		Path backup = dir.resolve("presets.json.bak");
		assertTrue(Files.isRegularFile(backup));
		assertEquals("{ this is not json !!!", Files.readString(backup));
		assertEquals(1, store().userPresets().size());
	}
}
