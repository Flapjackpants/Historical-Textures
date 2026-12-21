package dev.historicaltextures.music;

import dev.historicaltextures.catalog.HistoricalVersion;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MusicCatalogTest {
	private static HistoricalVersion build(String id) {
		return HistoricalVersion.parseBuild(id).orElseThrow();
	}

	private static List<String> pool(String version, String event) {
		return MusicCatalog.resolve(build(version), false, null).get(event).stream().map(e -> e.track().name()).toList();
	}

	private static Set<String> tracks(String version) {
		return MusicCatalog.paths(MusicCatalog.resolve(build(version), false, null));
	}

	@Test
	void coversEveryJava263TrackDiscAndEvent() {
		assertEquals(92, MusicCatalog.tracks(false).size());
		assertEquals(22, MusicCatalog.tracks(false).stream().filter(MusicCatalog.Track::disc).count());
		assertEquals(54, MusicCatalog.events().size());
		assertEquals(92, tracks("26.3").size());
		assertEquals(32, pool("26.3", "music.game").size());
		assertEquals(38, pool("26.3", "music.creative").size());
		assertEquals(14, pool("26.3", "music.overworld.sulfur_caves").size());
		assertTrue(pool("26.3", "music.nether.warped_forest").isEmpty());
	}

	@Test
	void earlyMusicGapsAndDiscsAreIndependent() {
		assertTrue(tracks("0.0.21a").isEmpty());
		assertEquals(Set.of("music/game/clark", "music/game/minecraft", "music/game/sweden"), tracks("0.0.22a"));
		assertEquals(4, MusicCatalog.paths(MusicCatalog.resolve(build("0.0.22a"), true, null)).size());
		assertEquals(3, MusicCatalog.paths(MusicCatalog.resolve(build("0.0.23a"), true, null)).size());
		assertTrue(tracks("inf-20100618").isEmpty());
		assertTrue(tracks("Alpha v1.0.13").isEmpty());
		assertEquals(8, tracks("Alpha v1.0.14").size());
		assertEquals(14, tracks("Beta 1.7.3").size());
		assertEquals(23, tracks("Beta 1.9 Prerelease 2").size());
		assertEquals(23, tracks("1.2.5").size());
		assertEquals(24, tracks("1.4.7").size());
		assertEquals(24, tracks("1.7.2").size());
		assertEquals(41, tracks("13w47a").size());
		assertEquals(pool("1.7.4", "music.menu"), pool("13w47a", "music.menu"));
		assertEquals(41, tracks("1.8.9").size());
		assertTrue(pool("Beta 1.7.3", "music.menu").isEmpty());
		assertEquals(List.of("cat"), pool("Beta 1.7.3", "music_disc.cat"));
		assertTrue(pool("Beta 1.7.3", "music_disc.blocks").isEmpty());
	}

	@Test
	void neighboringSnapshotsDoNotShareTheReleaseAssetIndexCutoff() {
		assertFalse(tracks("18w22c").contains("music/game/water/axolotl"));
		assertTrue(tracks("1.13-pre1").contains("music/game/water/axolotl"));
		assertFalse(tracks("20w15a").contains("records/pigstep"));
		assertTrue(tracks("20w16a").contains("records/pigstep"));
		assertEquals(48, tracks("21w41a").size());
		assertEquals(57, tracks("21w42a").size());
		assertEquals(62, tracks("1.19").size());
		assertEquals(67, tracks("1.20").size());
		assertEquals(79, tracks("1.21").size());
		assertEquals(85, tracks("1.21.6").size());
		assertEquals(86, tracks("1.21.7").size());
		assertEquals(86, tracks("26.2-snapshot-6").size());
		assertEquals(92, tracks("26.2-snapshot-7").size());
	}

	@Test
	void swampTracksAreQuieterStartingWithAssetIndexTwo() {
		for (String version : List.of("22w44a", "22w45a", "1.19.3", "1.19.4")) {
			var pools = MusicCatalog.resolve(build(version), false, null);
			for (String event : List.of("music.menu", "music.overworld.jungle", "music.overworld.lush_caves",
					"music.overworld.old_growth_taiga", "music.overworld.swamp")) {
				var tracks = pools.get(event).stream().filter(e -> e.track().path().contains("/swamp/")).toList();
				assertEquals(3, tracks.size(), event);
				for (var entry : tracks) assertEquals(version.equals("22w44a") ? 1f : 0.4f, entry.volume(), version + " " + event);
			}
		}
	}

	@Test
	void usesContemporaryPoolsAndNeverRepopulatesAnExplicitlyEmptySelection() {
		assertEquals(pool("1.8.9", "music.game"), pool("1.8.9", "music.overworld.cherry_grove"));
		assertEquals(4, pool("1.8.9", "music.nether.basalt_deltas").size());
		assertEquals(3, pool("1.13.2", "music.under_water").size());
		assertTrue(pool("1.18", "music.menu").contains("wending"));
		assertFalse(pool("1.19", "music.menu").contains("wending"));
		assertTrue(pool("1.19", "music.menu").contains("aerie"));
		assertFalse(pool("1.20", "music.menu").contains("aerie"));
		var restricted = MusicCatalog.resolve(build("1.16"), false, Set.of("music/game/sweden", "records/5"));
		assertEquals(Set.of("music/game/sweden"), MusicCatalog.paths(restricted));
		assertTrue(restricted.get("music_disc.5").isEmpty());
		assertTrue(restricted.get("music.under_water").isEmpty());
		assertTrue(MusicCatalog.paths(MusicCatalog.resolve(build("26.3"), true, Set.of())).isEmpty());
	}

	@Test
	void mapsOtherEditionsUsingTheirOwnDiscAndMusicDates() {
		assertEquals(14, tracks("Console TU1").size());
		assertEquals(24, tracks("Console TU5").size());
		assertEquals(29, tracks("Bedrock 1.0.0").size());
		assertEquals(41, tracks("Bedrock 1.2.0").size());
		assertEquals(48, tracks("Bedrock 1.16").size());
		assertTrue(pool("Bedrock 1.20", "music.menu").contains("aerie"));
		assertFalse(pool("Bedrock 1.20.30", "music.menu").contains("aerie"));
		assertFalse(tracks("Bedrock 1.21.90").contains("records/lava_chicken"));
		assertTrue(tracks("Bedrock 1.21.93").contains("records/lava_chicken"));
	}
}
