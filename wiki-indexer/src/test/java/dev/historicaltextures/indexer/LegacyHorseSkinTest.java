package dev.historicaltextures.indexer;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class LegacyHorseSkinTest {
	@Test
	void mapsFacesSeparatelyAndKeepsTheJawHoofAndTail() {
		var original = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
			original.setRGB(x, y, 0xff000000 | x << 8 | y);
		}
		var result = LegacyHorseSkin.convert(original, false);
		assertEquals(64, result.getWidth());
		assertEquals(64, result.getHeight());
		assertEquals(original.getRGB(4, 8), result.getRGB(4, 21)); // eye
		assertEquals(original.getRGB(30, 24), result.getRGB(5, 30)); // upper muzzle
		assertEquals(original.getRGB(29, 32), result.getRGB(5, 33)); // lower jaw
		assertEquals(original.getRGB(24, 58), result.getRGB(22, 54)); // body front
		assertEquals(original.getRGB(48, 55), result.getRGB(52, 34)); // hoof
		assertEquals(original.getRGB(44, 14), result.getRGB(42, 40)); // rotated tail
		assertEquals(original.getRGB(24, 13), result.getRGB(45, 53));
		assertEquals(original.getRGB(1, 1), result.getRGB(20, 17));
		assertEquals(0, result.getRGB(1, 13));
		var donkey = LegacyHorseSkin.convert(original, true);
		assertEquals(original.getRGB(1, 13), donkey.getRGB(1, 13)); // long ear
		assertEquals(original.getRGB(2, 37), donkey.getRGB(28, 24)); // chest
	}

	@Test
	void preservesTransparencyAndRejectsModernSheets() {
		var original = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
		original.setRGB(4, 8, 0x7f6c503b);
		var result = LegacyHorseSkin.convert(original, false);
		assertEquals(0x7f6c503b, result.getRGB(4, 21));
		assertEquals(0, result.getRGB(5, 21));
		assertThrows(IllegalArgumentException.class, () -> LegacyHorseSkin.convert(result, false));
	}
}
