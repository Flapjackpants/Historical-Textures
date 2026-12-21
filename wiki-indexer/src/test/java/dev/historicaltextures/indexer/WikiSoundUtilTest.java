package dev.historicaltextures.indexer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WikiSoundUtilTest {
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
		assertEquals("Historical (old)", WikiSoundUtil.inferVersionLabel("Cow Hurt Old.ogg", ""));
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
