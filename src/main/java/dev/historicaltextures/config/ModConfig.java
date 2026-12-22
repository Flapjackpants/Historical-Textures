package dev.historicaltextures.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.GamePaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static ModConfig instance;
	private final Path configPath;

	private Map<String, String> textureChoices = new HashMap<>();
	private Map<String, List<String>> soundChoices = new HashMap<>();
	private boolean hideVillagerHood = true;
	private MusicSelection music = MusicSelection.VANILLA;
	private MusicOutput musicOutput = MusicOutput.DEFAULT;
	private boolean automaticRecording = true;

	public ModConfig(Path configPath) {
		this.configPath = configPath;
	}

	public static ModConfig get() {
		if (instance == null) {
			instance = load();
		}
		return instance;
	}

	public static void reload() {
		instance = load();
	}

	private static ModConfig load() {
		return load(GamePaths.configFile());
	}

	static ModConfig load(Path path) {
		ModConfig config = new ModConfig(path);
		if (!Files.isRegularFile(path)) {
			return config;
		}
		try (Reader reader = Files.newBufferedReader(path)) {
			ConfigData data = GSON.fromJson(reader, ConfigData.class);
			if (data != null) {
				if (data.textureChoices != null) {
					config.textureChoices = new HashMap<>(data.textureChoices);
				}
				config.soundChoices = new HashMap<>(SoundChoices.fromJson(data.soundChoices));
				if (data.music != null) config.music = data.music;
				if (data.musicOutput != null) config.musicOutput = data.musicOutput;
				if (data.automaticRecording != null) config.automaticRecording = data.automaticRecording;
				if (data.hideVillagerHood != null) {
					config.hideVillagerHood = data.hideVillagerHood;
				}
			}
		} catch (IOException exception) {
			HistoricalTextures.LOGGER.warn("Could not read config, using defaults", exception);
		}
		return config;
	}

	public void save() {
		try {
			Files.createDirectories(configPath.getParent());
			ConfigData data = new ConfigData();
			data.textureChoices = new HashMap<>(textureChoices);
			data.soundChoices = SoundChoices.toJson(soundChoices);
			data.hideVillagerHood = hideVillagerHood;
			data.music = music;
			data.musicOutput = musicOutput;
			data.automaticRecording = automaticRecording;
			try (Writer writer = Files.newBufferedWriter(configPath)) {
				GSON.toJson(data, writer);
			}
		} catch (IOException exception) {
			HistoricalTextures.LOGGER.error("Failed to save config", exception);
		}
	}

	public String getTextureChoice(String target) {
		return textureChoices.get(target);
	}

	public void setTextureChoice(String target, String variantId) {
		putOrRemove(textureChoices, target, variantId);
	}

	public List<String> getSoundChoices(String event) {
		List<String> choices = soundChoices.get(event);
		return choices == null ? List.of() : choices;
	}

	public void setSoundChoices(String event, Collection<String> variantIds) {
		if (event == null || event.isBlank()) {
			return;
		}
		List<String> ids = SoundChoices.distinct(variantIds);
		if (ids.isEmpty()) {
			soundChoices.remove(event);
		} else {
			soundChoices.put(event, ids);
		}
	}

	private static void putOrRemove(Map<String, String> map, String key, String value) {
		if (value == null || value.isEmpty()) {
			map.remove(key);
		} else {
			map.put(key, value);
		}
	}

	public Map<String, String> textureChoices() {
		return Map.copyOf(textureChoices);
	}

	public Map<String, List<String>> soundChoices() {
		return SoundChoices.copyOf(soundChoices);
	}

	public boolean hideVillagerHood() {
		return hideVillagerHood;
	}

	public void setHideVillagerHood(boolean hideVillagerHood) {
		this.hideVillagerHood = hideVillagerHood;
	}

	public MusicOutput musicOutput() {
		return musicOutput;
	}

	public void setMusicOutput(MusicOutput output) {
		musicOutput = output;
	}

	/** Whether to route audio by itself when a virtual recording device is installed. */
	public boolean automaticRecording() {
		return automaticRecording;
	}

	public void setAutomaticRecording(boolean automatic) {
		automaticRecording = automatic;
	}

	public MusicSelection music() {
		return music;
	}

	public void setMusic(MusicSelection selection) {
		music = selection;
	}

	public void clearAll() {
		music = MusicSelection.VANILLA;
		textureChoices.clear();
		soundChoices.clear();
	}

	public boolean hasChoices() {
		return !textureChoices.isEmpty() || !soundChoices.isEmpty() || !music.equals(MusicSelection.VANILLA);
	}

	public void applyPreset(Preset preset) {
		textureChoices.clear();
		soundChoices.clear();
		// Older and texture-only imported presets have no music field.
		if (preset.music() != null) music = preset.music();
		preset.textureChoices().forEach(this::setTextureChoice);
		preset.soundChoices().forEach(this::setSoundChoices);
		setHideVillagerHood(preset.hideVillagerHood());
	}

	public Preset snapshot(String name) {
		return new Preset(name, textureChoices(), soundChoices(), hideVillagerHood, false, music);
	}

	private static final class ConfigData {
		Map<String, String> textureChoices;
		Map<String, JsonElement> soundChoices;
		Boolean hideVillagerHood;
		MusicSelection music;
		MusicOutput musicOutput;
		Boolean automaticRecording;
	}
}
