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
	void outputStaysOnThisMachineWhenChangingPresetsOrClearingChoices() throws Exception {
		Path configFile = dir.resolve("config.json");
		Path presetFile = dir.resolve("presets.json");
		Files.writeString(configFile, "{}");
		var config = ModConfig.load(configFile);
		assertEquals(MusicOutput.DEFAULT, config.musicOutput());
		assertFalse(config.musicOutput().routes(false));
		var headphones = new MusicOutput(true, "Studio headphones", false);
		config.setMusicOutput(headphones);
		assertTrue(config.automaticRecording());
		config.setAutomaticRecording(false);
		config.save();
		var restored = ModConfig.load(configFile);
		assertEquals(headphones, restored.musicOutput());
		assertFalse(restored.automaticRecording());
		assertTrue(restored.musicOutput().routes(false));
		assertFalse(restored.musicOutput().routes(true));
		new PresetStore(presetFile).save(restored.snapshot("library"));
		assertFalse(Files.readString(presetFile).contains("Studio headphones"));
		assertFalse(Files.readString(presetFile).contains("musicOutput"));
		var otherDevice = new MusicOutput(true, "Other headphones", true);
		restored.setMusicOutput(otherDevice);
		restored.applyPreset(new PresetStore(presetFile).userPresets().getFirst());
		assertEquals(otherDevice, restored.musicOutput());
		restored.clearAll();
		assertEquals(otherDevice, restored.musicOutput());
		assertFalse(restored.hasChoices());
	}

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
