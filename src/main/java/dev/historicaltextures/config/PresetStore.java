package dev.historicaltextures.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import dev.historicaltextures.GamePaths;
import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.catalog.PresetPackReader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class PresetStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static PresetStore instance;

	private final Path file;
	private final List<Preset> presets = new ArrayList<>();
	private boolean unreadableFile;

	public PresetStore(Path file) {
		this.file = file;
		load();
	}

	public static PresetStore get() {
		if (instance == null) {
			instance = new PresetStore(GamePaths.presetsFile());
		}
		return instance;
	}

	public synchronized List<Preset> userPresets() {
		return presets.stream()
				.filter(preset -> !preset.builtIn())
				.sorted(Comparator.comparing(Preset::name, String.CASE_INSENSITIVE_ORDER))
				.toList();
	}

	public synchronized void save(Preset preset) {
		presets.removeIf(existing -> existing.name().equalsIgnoreCase(preset.name()));
		presets.add(preset);
		persist();
	}

	public synchronized Optional<Preset> createImported(String suggestedName, PresetPackReader.Result result) throws IOException {
		if (result.textureChoices().isEmpty()) {
			return Optional.empty();
		}
		String cleaned = suggestedName.replaceAll("§.?", "");
		StringBuilder safe = new StringBuilder();
		cleaned.codePoints()
				.filter(codePoint -> !Character.isISOControl(codePoint) && Character.getType(codePoint) != Character.FORMAT)
				.forEach(safe::appendCodePoint);
		String stem = safe.toString().strip();
		if (stem.isBlank()) {
			stem = "Imported Pack";
		}
		String name = truncateName(stem, 32);
		for (int suffix = 2; exists(name); suffix++) {
			String ending = " (" + suffix + ")";
			name = truncateName(stem, 32 - ending.length()) + ending;
		}
		Preset preset = new Preset(name, result.textureChoices(), Map.of(), result.hideVillagerHood(), false);
		List<Preset> proposed = new ArrayList<>(presets);
		proposed.add(preset);
		persist(proposed);
		presets.add(preset);
		return Optional.of(preset);
	}

	private static String truncateName(String name, int limit) {
		int end = Math.min(name.length(), limit);
		if (end > 0 && end < name.length() && Character.isHighSurrogate(name.charAt(end - 1))
				&& Character.isLowSurrogate(name.charAt(end))) {
			end--;
		}
		return name.substring(0, end);
	}

	public synchronized boolean delete(String name) {
		boolean removed = presets.removeIf(preset -> preset.name().equalsIgnoreCase(name));
		if (removed) {
			persist();
		}
		return removed;
	}

	public synchronized boolean exists(String name) {
		return presets.stream().anyMatch(preset -> preset.name().equalsIgnoreCase(name));
	}

	private void load() {
		if (!Files.isRegularFile(file)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(file)) {
			FileData data = GSON.fromJson(reader, FileData.class);
			if (data == null || data.presets == null) {
				throw new IOException("empty presets file");
			}
			for (PresetData entry : data.presets) {
				if (entry == null || entry.name == null || entry.name.isBlank()) {
					continue;
				}
				presets.add(new Preset(
						entry.name,
						entry.textureChoices,
						SoundChoices.fromJson(entry.soundChoices),
						entry.hideVillagerHood == null || entry.hideVillagerHood,
						false,
						entry.music
				));
			}
		} catch (Exception exception) {
			HistoricalTextures.LOGGER.warn("Could not read presets file {}, starting empty", file, exception);
			presets.clear();
			unreadableFile = true;
		}
	}

	private void persist() {
		try {
			persist(presets);
		} catch (IOException exception) {
			HistoricalTextures.LOGGER.error("Failed to save presets file", exception);
		}
	}

	private void persist(List<Preset> proposed) throws IOException {
		Path target = file.toAbsolutePath();
		Path temporary = null;
		try {
			if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)
					&& !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
				throw new IOException("Preset target must be a regular file: " + target);
			}
			FileData data = new FileData();
			data.presets = proposed.stream().map(PresetStore::toData).toList();
			String json = GSON.toJson(data);
			Files.createDirectories(target.getParent());
			temporary = Files.createTempFile(target.getParent(), ".presets-", ".tmp");
			Files.writeString(temporary, json);
			if (unreadableFile && Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
				Path backup = target.resolveSibling(target.getFileName() + ".bak");
				Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
			}
			Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			temporary = null;
			unreadableFile = false;
		} catch (RuntimeException exception) {
			throw new IOException("Could not serialize or persist presets to " + target, exception);
		} finally {
			if (temporary != null) {
				Files.deleteIfExists(temporary);
			}
		}
	}

	private static PresetData toData(Preset preset) {
		PresetData data = new PresetData();
		data.name = preset.name();
		data.textureChoices = preset.textureChoices();
		data.soundChoices = SoundChoices.toJson(preset.soundChoices());
		data.hideVillagerHood = preset.hideVillagerHood();
		data.music = preset.music();
		return data;
	}

	private static final class FileData {
		List<PresetData> presets;
	}

	private static final class PresetData {
		String name;
		Map<String, String> textureChoices;
		Map<String, JsonElement> soundChoices;
		Boolean hideVillagerHood;
		MusicSelection music;
	}
}
