package dev.historicaltextures.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.historicaltextures.catalog.CatalogEdition;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.client.MusicLibrary;
import dev.historicaltextures.client.MusicPlayback;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.MusicSelection;
import dev.historicaltextures.music.MusicCatalog;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static dev.historicaltextures.catalog.HistoricalVersion.orderOf;

/** Exercise the game's actual weighted events. Selecting each slot avoids probabilistic misses. */
final class AuditAudio {
	private final HistoricalCatalog catalog;
	private final ArchiveMusic archive = new ArchiveMusic();
	private int archivedEvents;
	private final Path output;
	private final JsonObject assets;
	private final Map<String, String> effectHashes = new TreeMap<>();
	private final Set<String> verifiedEffects = new HashSet<>();
	private final Set<String> decoded = new HashSet<>();
	private final Set<String> effects = new TreeSet<>();
	private final Map<String, List<Range>> dated = new TreeMap<>();
	private record Range(String id, long start, long end) {}

	AuditAudio(HistoricalCatalog catalog, Path output, Path loom) throws IOException {
		this.catalog = catalog;
		this.output = output;
		String runtime = SharedConstants.getCurrentVersion().id();
		var metadata = loom.resolve(runtime).resolve("mojang_minecraft_info.json");
		var index = JsonParser.parseString(Files.readString(metadata)).getAsJsonObject().getAsJsonObject("assetIndex");
		var file = loom.resolve("assets/indexes/" + runtime + "-" + index.get("id").getAsString() + ".json");
		verify(file, index.get("sha1").getAsString());
		assets = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("objects");
		try (var reader = new BufferedReader(new InputStreamReader(
				AuditAudio.class.getResourceAsStream("/historical-effects.txt"), StandardCharsets.UTF_8))) {
			for (String line : reader.lines().toList()) {
				if (line.isBlank() || line.startsWith("#")) continue;
				String[] fields = line.split(" ", 3);
				effectHashes.put(fields[2], fields[0]);
			}
		}
		Files.createDirectory(output.resolve("audio"));
		Files.writeString(output.resolve("audio.tsv"), "preset\tevent\tpool\n");
		for (var sound : catalog.soundVariants()) {
			String[] interval = sound.javaVersion().split(" – ");
			if (interval.length == 2) {
				effects.add(sound.soundEvent());
				dated.computeIfAbsent(sound.soundEvent(), key -> new ArrayList<>())
						.add(new Range(sound.id(), orderOf(interval[0]), orderOf(interval[1])));
			}
			if (sound.javaVersion().equals("Historical (old)")) effects.add(sound.soundEvent());
		}
	}

	int archivedEvents() { return archivedEvents; }

	int verifiedEffects() { return verifiedEffects.size(); }

	int check(Minecraft client, HistoricalVersion version, List<String> issues) {
		var active = ModConfig.get();
		if (!active.music().equals(MusicSelection.historical(version))) issues.add("Wrong music version: " + active.music());
		boolean java = version.edition() == CatalogEdition.JE;
		if (!java && !active.soundChoices().isEmpty()) issues.add("Java effects in " + version.edition());
		for (var row : dated.entrySet()) {
			var expected = new TreeSet<String>();
			for (var range : row.getValue()) {
				if (java && version.order() >= range.start && version.order() <= range.end) expected.add(range.id);
			}
			var actual = active.getSoundChoices(row.getKey());
			if (!expected.equals(new TreeSet<>(actual))) issues.add(row.getKey() + " date range expected " + expected + ", got " + actual);
		}
		effects.addAll(active.soundChoices().keySet());
		for (String event : effects) {
			try {
				var pool = client.getSoundManager().getSoundEvent(Identifier.withDefaultNamespace(event));
				var selected = active.getSoundChoices(event);
				List<String> actual = new ArrayList<>();
				if (pool == null) {
					issues.add("Missing effect event " + event);
					continue;
				}
				for (int i = 0; i < pool.getWeight(); i++) {
					var sound = slot(pool, i);
					String path = sound.getLocation().getPath();
					if (!path.startsWith("historical_textures/")) {
						if (!selected.isEmpty()) issues.add("Vanilla sound leaked into " + event + ": " + path);
						continue;
					}
					String id = path.substring("historical_textures/".length());
					actual.add(id);
					var source = catalog.soundVariant(id).orElseThrow();
					if (!source.soundEvent().equals(event)) issues.add("Wrong effect event for " + id);
					try (var expected = catalog.openAsset(source.assetPath()); var loaded = client.getResourceManager().open(sound.getPath())) {
						if (!Arrays.equals(expected.readAllBytes(), loaded.readAllBytes())) issues.add("Wrong Ogg for " + id);
					}
					decode(client, sound);
				}
				if (!actual.equals(selected)) issues.add(event + " expected " + selected + ", got " + actual);
				record(version, event, actual.isEmpty() ? List.of("vanilla") : actual);
			} catch (Exception error) {
				issues.add(event + ": " + error);
			}
		}

		boolean vanilla = version.id().equals(MusicCatalog.CURRENT);
		var expected = MusicCatalog.resolve(version, MusicLibrary.hasCalm4(), null);
		var playable = new TreeSet<String>();
		var pools = new TreeMap<String, List<String>>();
		for (var row : new TreeMap<>(expected).entrySet()) {
			String event = row.getKey();
			try {
				var id = Identifier.withDefaultNamespace(event);
				var pool = client.getSoundManager().getSoundEvent(id);
				if (vanilla && MusicPlayback.override(id) != null) issues.add("Unexpected music override for " + event);
				if (pool == null) {
					issues.add("Missing music event " + event);
					continue;
				}
				var actual = new ArrayList<String>();
				for (int i = 0; i < pool.getWeight(); i++) {
					var sound = slot(pool, i);
					String path = sound.getLocation().getPath();
					playable.add(path);
					if (!sound.shouldStream()) issues.add("Non-streaming track " + path);
					actual.add(path + "@" + sound.getVolume().sample(new LegacyRandomSource(0)));
					decode(client, sound);
				}
				List<String> slots = new ArrayList<>();
				for (var entry : row.getValue()) {
					for (int i = 0; i < entry.weight(); i++) slots.add(entry.track().path() + "@" + entry.volume());
				}
				// The vanilla creative event nests music.game. Order is immaterial, multiplicity and gain are not.
				if (vanilla) {
					actual.sort(String::compareTo);
					slots.sort(String::compareTo);
				}
				if (!actual.equals(slots)) issues.add(event + " expected " + slots + ", got " + actual);
				if (slots.isEmpty() && slot(pool, 0) != null) issues.add("Unexpected playback: " + event);
				pools.put(event, actual);
				record(version, event, actual);
			} catch (Exception error) {
				issues.add(event + ": " + error);
			}
		}
		archivedEvents += archive.check(version, pools, issues);
		if (java) {
			// Independent of event construction: a track must be reachable exactly during its era.
			for (var track : MusicCatalog.tracks(MusicLibrary.hasCalm4())) {
				boolean available = version.order() >= orderOf(track.since());
				if (track.path().equals(MusicCatalog.CALM4)) available = version.id().equals("0.0.22a");
				if (version.order() >= orderOf("20100227") && version.order() < orderOf("Alpha v1.0.14")) available = false;
				if (available != playable.contains(track.path())) issues.add("Track availability: " + track.path() + " expected " + available);
			}
		}
		return playable.size();
	}

	private static Sound slot(WeighedSoundEvents pool, int slot) {
		return pool.getSound(new LegacyRandomSource(0) {
			@Override public int nextInt(int bound) { return slot % bound; }
		});
	}

	private void decode(Minecraft client, Sound sound) throws IOException {
		String path = sound.getLocation().getPath();
		if (decoded.contains(path)) return;
		try (var input = sound.getLocation().equals(MusicPlayback.LEGACY) ? MusicLibrary.calm4().get()
				: client.getResourceManager().open(sound.getPath())) {
			Path copy = output.resolve("audio").resolve(path + ".ogg");
			Files.createDirectories(copy.getParent());
			Files.copy(input, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			if (path.startsWith("historical_textures/")) {
				String file = catalog.soundVariant(path.substring("historical_textures/".length())).orElseThrow().wikiFile();
				if (effectHashes.containsKey(file)) {
					verify(copy, effectHashes.get(file));
					verifiedEffects.add(file);
				}
			} else if (!path.equals(MusicCatalog.CALM4)) {
				var asset = assets.getAsJsonObject("minecraft/sounds/" + path + ".ogg");
				if (asset == null) throw new IOException("Unlisted soundtrack asset " + path);
				verify(copy, asset.get("hash").getAsString());
			}
			try (var audio = new JOrbisAudioStream(Files.newInputStream(copy))) {
				if (!audio.read(8192).hasRemaining()) throw new IOException("No samples for " + path);
			}
		}
		decoded.add(path);
	}

	private static void verify(Path file, String expected) throws IOException {
		try {
			var digest = MessageDigest.getInstance("SHA-1");
			try (var input = Files.newInputStream(file)) {
				var buffer = new byte[32768];
				for (int n; (n = input.read(buffer)) != -1;) digest.update(buffer, 0, n);
			}
			if (!HexFormat.of().formatHex(digest.digest()).equals(expected)) throw new IOException("Asset hash mismatch: " + file);
		} catch (NoSuchAlgorithmException impossible) {
			throw new AssertionError(impossible);
		}
	}

	private void record(HistoricalVersion version, String event, List<String> pool) throws IOException {
		Files.writeString(output.resolve("audio.tsv"), version.id() + "\t" + event + "\t" + String.join(" ", pool) + "\n",
				StandardOpenOption.APPEND);
	}
}
