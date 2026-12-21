package dev.historicaltextures.indexer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WikiSoundUtilTest {
	@Test
	void xpChimeIsDatedOnlyForLevelUpsInExistingAndFreshExports() {
		var mapping = WikiSoundUtil.mapFile("XP Old.ogg").orElseThrow();
		assertEquals("entity.player.levelup", mapping.soundEvent());
		for (String event : java.util.List.of("entity.experience_orb.pickup", mapping.soundEvent())) {
			var original = new com.google.gson.JsonObject();
			original.addProperty("id", "xp_old_ogg");
			original.addProperty("soundEvent", event);
			original.addProperty("wikiFile", "XP Old.ogg");
			original.addProperty("assetPath", "xp.ogg");
			var sounds = new com.google.gson.JsonArray();
			sounds.add(original);
			ReleaseCatalog.dateHistoricalSounds(sounds);
			assertEquals(2, sounds.size());
			assertEquals("entity.experience_orb.pickup", original.get("soundEvent").getAsString());
			assertEquals("Custom (legacy assignment)", original.get("javaVersion").getAsString());
			var levelUp = sounds.get(1).getAsJsonObject();
			assertEquals("entity.player.levelup", levelUp.get("soundEvent").getAsString());
			assertEquals("12w38a – 13w23b", levelUp.get("javaVersion").getAsString());
			assertEquals("sounds/random/levelup.ogg", levelUp.get("vanillaSoundPath").getAsString());
		}
	}

	@Test
	void datesTheTwoGenerationsOfDoorRecordings() {
		var oldClose = WikiSoundUtil.mapFile("Door closing old.ogg").orElseThrow();
		var modernClose = WikiSoundUtil.mapFile("Door close.ogg").orElseThrow();
		assertEquals("block.wooden_door.close", oldClose.soundEvent());
		assertEquals("block.wooden_door.close", modernClose.soundEvent());
		assertTrue(oldClose.vanillaSoundPath().contains("door_close"));
		assertEquals("sounds/random/door_close.ogg", modernClose.vanillaSoundPath());
		assertEquals("20100607 – Beta 1.9 Prerelease 6", oldClose.versionHint());
		assertEquals("1.0-rc1 – 15w42a", modernClose.versionHint());
	}

	@Test
	void infersVersionFromFileName() {
		assertEquals("Alpha v1.0.8 – Alpha v1.0.8", WikiSoundUtil.inferVersionLabel("Cow Hurt Old.ogg", ""));
		assertEquals("1.0-rc1 – 15w42a", WikiSoundUtil.inferVersionLabel("Door close.ogg", ""));
	}

	@Test
	void returnsExtraEventsForWaterSplashOld() {
		assertEquals(
				java.util.List.of("entity.player.splash", "entity.generic.splash"),
				WikiSoundUtil.extraEvents("Water Splash Old.ogg")
		);
		assertEquals(
				java.util.List.of("entity.player.splash", "entity.generic.splash"),
				WikiSoundUtil.extraEvents("Water_Splash_Old.ogg")
		);
		assertEquals(
				java.util.List.of(),
				WikiSoundUtil.extraEvents("Water splash1.ogg")
		);
	}
}
