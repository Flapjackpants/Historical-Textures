package dev.historicaltextures.music;

import com.google.gson.JsonParser;
import dev.historicaltextures.catalog.CatalogEdition;
import dev.historicaltextures.catalog.HistoricalVersion;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** Track IDs are vanilla sound paths, independent of translations and the optional wiki export. */
public final class MusicCatalog {
	public static final String CALM4 = "music/game/calm4";
	public static final String CURRENT = "26.3";
	private static final String GAME = "music.game";
	private static final String JUNGLE_FOREST = "music.overworld.jungle_and_forest";
	private static final Set<String> FORMER_JUNGLE_FOREST = Set.of("music.overworld.jungle",
			"music.overworld.bamboo_jungle", "music.overworld.sparse_jungle", "music.overworld.forest",
			"music.overworld.flower_forest");

	public record Track(String path, String since) {
		public boolean disc() {
			return path.startsWith("records/");
		}

		public String name() {
			return path.substring(path.lastIndexOf('/') + 1);
		}

		public String translationKey() {
			return disc() ? "jukebox_song.minecraft." + name() : path.replace('/', '.');
		}
	}

	public record Entry(Track track, int weight, float volume) {
		public Entry {
			Objects.requireNonNull(track);
			if (weight <= 0 || !(volume > 0)) throw new IllegalArgumentException("Invalid music entry " + track);
		}
	}

	private record Change(long order, Map<String, List<Entry>> pools) {}

	private static final Map<String, Long> BOUNDARIES = new ConcurrentHashMap<>();
	private static final List<Track> TRACKS;
	private static final List<Change> CHANGES;
	private static final Set<String> EVENTS;

	static {
		Map<String, Track> byName = new LinkedHashMap<>();
		List<Change> changes = new ArrayList<>();
		Set<String> events = new HashSet<>();
		try (var input = MusicCatalog.class.getResourceAsStream("/assets/historical_textures/music-history.json")) {
			var data = JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(input), StandardCharsets.UTF_8))
					.getAsJsonObject();
			for (var row : data.getAsJsonObject("tracks").entrySet()) {
				Track track = new Track(row.getKey(), row.getValue().getAsString());
				if (byName.put(track.name(), track) != null || HistoricalVersion.parse(track.since()).isEmpty()) {
					throw new IllegalStateException("Duplicate track or invalid date: " + track);
				}
				if (track.disc()) events.add("music_disc." + track.name());
			}
			for (var stage : data.getAsJsonObject("changes").entrySet()) {
				Map<String, List<Entry>> pools = new HashMap<>();
				for (var event : stage.getValue().getAsJsonObject().entrySet()) {
					List<Entry> entries = new ArrayList<>();
					for (var item : event.getValue().getAsJsonObject().entrySet()) {
						// Each pair is the selection weight and playback volume for this event.
						var pair = item.getValue().getAsJsonArray();
						entries.add(new Entry(byName.get(item.getKey()), pair.get(0).getAsInt(), pair.get(1).getAsFloat()));
					}
					pools.put(event.getKey(), List.copyOf(entries));
					events.add(event.getKey());
				}
				changes.add(new Change(HistoricalVersion.parse(stage.getKey()).orElseThrow().order(), Map.copyOf(pools)));
			}
		} catch (IOException exception) {
			throw new ExceptionInInitializerError(exception);
		}
		events.remove("music.nether");
		events.remove(JUNGLE_FOREST);
		EVENTS = Set.copyOf(events);
		byName.put("calm4", new Track(CALM4, "0.0.22a"));
		TRACKS = List.copyOf(byName.values());
		CHANGES = changes.stream().sorted(Comparator.comparingLong(Change::order)).toList();
	}

	private MusicCatalog() {}

	public static List<Track> tracks(boolean hasCalm4) {
		return hasCalm4 ? TRACKS : TRACKS.subList(0, TRACKS.size() - 1);
	}

	public static Set<String> events() {
		return EVENTS;
	}

	/** Resolve the historical event first, then apply manual restrictions. Empty pools mean silence. */
	public static Map<String, List<Entry>> resolve(HistoricalVersion version, boolean hasCalm4, Set<String> allowed) {
		long cutoff = musicCutoff(version);
		Map<String, List<Entry>> historical = new HashMap<>();
		// The original twelve overworld tracks arrived in three waves before event-based music.
		historical.put(GAME, CHANGES.getFirst().pools().get(GAME));
		for (Change change : CHANGES) {
			if (change.order() > cutoff) break;
			historical.putAll(change.pools());
		}
		if (version.edition() == CatalogEdition.BE && cutoff == order("23w17a") && beforeBedrock(version, "1.20.30")) {
			historical.put("music.menu", changesAt("22w16a").get("music.menu"));
		}
		List<Entry> game = new ArrayList<>(historical.get(GAME));
		for (Track track : tracks(hasCalm4)) {
			if (track.disc()) {
				historical.put("music_disc." + track.name(), List.of(new Entry(track, 1, 1)));
			} else if (track.path().equals(CALM4) && (version.id().equals("0.0.22a")
					|| version.id().equals(CURRENT) && allowed != null && allowed.contains(CALM4))) {
				game.add(new Entry(track, 1, 1));
			}
		}
		historical.put(GAME, game);
		// Creative references music.game as a nested event, in addition to its own tracks.
		List<Entry> creative = new ArrayList<>(historical.getOrDefault("music.creative", List.of()));
		creative.addAll(game);
		historical.put("music.creative", creative);

		Map<String, List<Entry>> result = new HashMap<>();
		for (String event : EVENTS) {
			List<Entry> pool = historical.get(event);
			if (pool == null && FORMER_JUNGLE_FOREST.contains(event)) pool = historical.get(JUNGLE_FOREST);
			if (pool == null && (event.startsWith("music.overworld.") || event.equals("music.under_water"))) pool = game;
			if (pool == null && event.startsWith("music.nether.") && !event.equals("music.nether.warped_forest")) {
				pool = historical.getOrDefault("music.nether", game);
			}
			result.put(event, pool == null ? List.of() : pool.stream()
					.filter(entry -> existed(entry.track(), version, cutoff))
					.filter(entry -> allowed == null || allowed.contains(entry.track().path())).toList());
		}
		return Map.copyOf(result);
	}

	public static Set<String> paths(Map<String, List<Entry>> pools) {
		return pools.values().stream().flatMap(List::stream).map(entry -> entry.track().path()).collect(Collectors.toUnmodifiableSet());
	}

	private static Map<String, List<Entry>> changesAt(String version) {
		long order = order(version);
		return CHANGES.stream().filter(change -> change.order() == order).findFirst().orElseThrow().pools();
	}

	private static boolean existed(Track track, HistoricalVersion version, long cutoff) {
		if (version.edition() == CatalogEdition.JE && version.era() == HistoricalVersion.Era.ALPHA
				&& cutoff < order("Alpha v1.0.14")) return false;
		if (version.edition() == CatalogEdition.LCE && track.disc()) {
			return version.order() >= 5 ? order(track.since()) <= order("1.4.3")
					: track.name().equals("13") || track.name().equals("cat");
		}
		if (version.edition() == CatalogEdition.BE && track.disc() && beforeBedrock(version, "1.2")) return false;
		return order(track.since()) <= cutoff;
	}

	// The other editions use the closest supported Java pools, with their own release boundaries.
	private static long musicCutoff(HistoricalVersion version) {
		if (version.edition() == CatalogEdition.JE) return version.order();
		if (version.edition() == CatalogEdition.LCE) {
			return order(version.order() >= 69 ? "1.13" : version.order() >= 19 ? "1.7.4" : "Beta 1.7.3");
		}
		if (beforeBedrock(version, "0.12")) return -1;
		if (beforeBedrock(version, "1.16")) return order("1.7.4");
		if (beforeBedrock(version, "1.18")) return order("1.16");
		if (beforeBedrock(version, "1.19")) return order("1.18");
		if (beforeBedrock(version, "1.20")) return order("1.19");
		if (beforeBedrock(version, "1.21")) return order("23w17a");
		if (beforeBedrock(version, "1.21.90")) return order("1.21");
		if (beforeBedrock(version, "1.21.93")) return order("1.21.6");
		if (beforeBedrock(version, "26.30")) return order("1.21.7");
		return order(CURRENT);
	}

	private static boolean beforeBedrock(HistoricalVersion version, String boundary) {
		return version.order() < HistoricalVersion.parseEdition("Bedrock " + boundary).orElseThrow().order();
	}

	private static long order(String version) {
		return BOUNDARIES.computeIfAbsent(version, HistoricalVersion::orderOf);
	}
}
