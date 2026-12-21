package dev.historicaltextures.gametest;

import dev.historicaltextures.catalog.CatalogEdition;
import dev.historicaltextures.catalog.HistoricalVersion;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Weighted event slots from archived sounds.json files, independent of MusicCatalog. */
final class ArchiveMusic {
	private final NavigableMap<Long, Map<String, List<String>>> changes = new TreeMap<>();

	ArchiveMusic() throws IOException {
		try (var reader = new BufferedReader(new InputStreamReader(
				ArchiveMusic.class.getResourceAsStream("/historical-music.txt"), StandardCharsets.UTF_8))) {
			var events = new TreeMap<String, List<String>>();
			for (String line : reader.lines().toList()) {
				if (line.isBlank() || line.startsWith("#")) continue;
				if (line.startsWith("@")) {
					long order = HistoricalVersion.parse(line.substring(1)).orElseThrow().order();
					if (!changes.isEmpty() && order <= changes.lastKey()) throw new IOException("Out-of-order music date " + line);
					events = new TreeMap<>(events);
					changes.put(order, events);
				} else {
					String[] fields = line.split(" ", 2);
					events.put(fields[0], fields[1].equals("-") ? List.of() : List.of(fields[1].split(" ")));
				}
			}
		}
	}

	int check(HistoricalVersion version, Map<String, List<String>> actual, List<String> issues) {
		if (version.edition() != CatalogEdition.JE) return 0;
		var observation = changes.floorEntry(version.order());
		if (observation == null) return 0;
		var expected = observation.getValue();
		expected.forEach((event, slots) -> {
			var pool = actual.get(event);
			// Music files were renamed in 23w43a. The reference uses the modern names, matched by asset hash.
			var names = pool == null ? null : pool.stream().map(s -> s.substring(s.lastIndexOf('/') + 1)).sorted().toList();
			if (!slots.equals(names)) issues.add("Archived " + event + " expected " + slots + ", got " + names);
		});
		actual.forEach((event, slots) -> {
			if (event.startsWith("music_disc.") && !slots.isEmpty() && !expected.containsKey(event)) {
				issues.add("Disc predates its first archived event: " + event);
			}
		});
		return expected.size();
	}
}
