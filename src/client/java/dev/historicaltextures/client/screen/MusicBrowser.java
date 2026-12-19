package dev.historicaltextures.client.screen;

import dev.historicaltextures.client.MusicLibrary;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.MusicSelection;
import dev.historicaltextures.config.SoundChoices;
import dev.historicaltextures.music.MusicCatalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Supplies the same target and file lists as Sounds. A track can occur in many contexts. */
final class MusicBrowser {
	static final String ALL = "All songs";
	private final boolean legacy = MusicLibrary.hasCalm4();
	private final Map<String, List<Song>> groups = new LinkedHashMap<>();
	private final MusicSelection era;
	private final Set<String> defaults;
	private Set<String> enabled;

	record Song(MusicCatalog.Track track, String title, String artist, String contexts) {
		String subtitle() {
			return artist + " • " + track.since();
		}
		boolean matches(String query) {
			return (title + " " + subtitle() + " " + contexts + " " + track.path()).toLowerCase(Locale.ROOT).contains(query);
		}
	}

	MusicBrowser() {
		MusicSelection selection = ModConfig.get().music();
		era = new MusicSelection(selection.version(), null);
		defaults = era.paths(legacy);
		enabled = selection.paths(legacy);
		Map<String, List<MusicCatalog.Track>> categories = new TreeMap<>();
		era.pools(legacy).forEach((event, entries) -> {
			for (var entry : entries) {
				categories.computeIfAbsent(MusicLibrary.contextName(event), key -> new ArrayList<>()).add(entry.track());
			}
		});
		if (legacy && selection.version() == null) {
			categories.put("Historical", MusicCatalog.tracks(true).stream().filter(t -> t.path().equals(MusicCatalog.CALM4)).toList());
		}
		Map<MusicCatalog.Track, Song> songs = new LinkedHashMap<>();
		for (var track : MusicCatalog.tracks(legacy)) {
			List<String> contexts = categories.entrySet().stream().filter(entry -> entry.getValue().contains(track))
					.map(Map.Entry::getKey).toList();
			if (contexts.isEmpty()) continue;
			String[] label = MusicLibrary.label(track).split(" - ", 2);
			songs.put(track, new Song(track, label[label.length - 1], label.length == 2 ? label[0] : "Minecraft",
					String.join(", ", contexts)));
		}
		Comparator<Song> order = Comparator.comparing(Song::title, String.CASE_INSENSITIVE_ORDER);
		groups.put(ALL, songs.values().stream().sorted(order).toList());
		for (String key : List.of("Overworld", "Creative", "Menu", "Jukebox")) {
			if (categories.containsKey(key)) groups.put(key, categories.remove(key).stream().map(songs::get).sorted(order).toList());
		}
		categories.forEach((key, value) -> groups.put(key, value.stream().map(songs::get).sorted(order).toList()));
	}

	Map<String, List<Song>> matching(String query) {
		Map<String, List<Song>> matches = new LinkedHashMap<>();
		groups.forEach((key, songs) -> {
			List<Song> filtered = key.toLowerCase(Locale.ROOT).contains(query) ? songs
					: songs.stream().filter(song -> song.matches(query)).toList();
			if (!filtered.isEmpty()) matches.put(key, filtered);
		});
		return matches;
	}

	boolean chosen(String path) {
		return enabled.contains(path);
	}

	void toggle(List<String> paths) {
		enabled = new HashSet<>(SoundChoices.toggleAll(List.copyOf(enabled), paths));
		ModConfig.get().setMusic(enabled.equals(defaults) ? era : new MusicSelection(era.version(), enabled));
		ModConfig.get().save();
	}
}
