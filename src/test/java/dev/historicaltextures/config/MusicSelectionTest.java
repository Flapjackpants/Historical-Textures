package dev.historicaltextures.config;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MusicSelectionTest {
	@TempDir Path dir;

	@Test
	void historicalPresetsAlwaysApplyMusicEvenWithALegacyOptOut() throws Exception {
		Path file = dir.resolve("config.json");
		Files.writeString(file, "{\"matchMusic\":false}");
		ModConfig config = ModConfig.load(file);
		var old = new MusicSelection(null, Set.of("records/cat"));
		config.setMusic(old);
		var preset = BuiltInPresets.resolve(HistoricalCatalog.get(), HistoricalVersion.parse("1.18").orElseThrow());
		assertEquals(57, preset.music().paths(false).size());
		config.applyPreset(preset);
		assertEquals("1.18", config.music().version());
		assertTrue(config.music().paths(false).contains("records/otherside"));
		assertFalse(config.music().paths(false).contains("records/5"));
		config.save();
		var restored = ModConfig.load(file);
		assertEquals(config.music(), restored.music());
		assertFalse(Files.readString(file).contains("matchMusic"));
		restored.applyPreset(BuiltInPresets.resolve(HistoricalCatalog.get(), HistoricalVersion.parse("26.3").orElseThrow()));
		assertEquals(MusicSelection.VANILLA, restored.music());
		restored.clearAll();
		assertEquals(MusicSelection.VANILLA, restored.music());
		assertFalse(restored.hasChoices());
	}

	@Test
	void oldAndImportedPresetsLeaveMusicAlone() throws Exception {
		Path file = dir.resolve("presets.json");
		Files.writeString(file, "{\"presets\":[{\"name\":\"old\"}]}");
		var config = new ModConfig(dir.resolve("config.json"));
		var original = new MusicSelection(null, Set.of("records/cat"));
		config.setMusic(original);
		config.applyPreset(new PresetStore(file).userPresets().getFirst());
		assertEquals(original, config.music());
		config.applyPreset(new Preset("pack", Map.of(), Map.of(), true, false));
		assertEquals(original, config.music());
	}

	@Test
	void customSelectionIncludingSilenceSurvivesSaveAndReload() {
		Path file = dir.resolve("presets.json");
		var config = new ModConfig(dir.resolve("config.json"));
		var paths = new HashSet<>(Set.of("music/game/sweden", "records/cat"));
		var custom = new MusicSelection("Beta 1.7.3", paths);
		paths.clear();
		assertEquals(2, custom.paths(false).size());
		for (var music : List.of(custom, new MusicSelection(null, Set.of()), MusicSelection.VANILLA)) {
			config.setMusic(music);
			new PresetStore(file).save(config.snapshot("custom"));
			config.clearAll();
			config.applyPreset(new PresetStore(file).userPresets().getFirst());
			assertEquals(music, config.music());
			assertEquals(music.paths(false), config.music().paths(false));
		}
	}
}
