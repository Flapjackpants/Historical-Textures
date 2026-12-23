package dev.historicaltextures.indexer;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class LegacySignTest {
	@Test
	void preservesDistinctSidesAndCapsAtBothResolutions() {
		for (int scale : new int[]{1, 2}) {
			var sheet = new BufferedImage(64 * scale, 32 * scale, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < sheet.getHeight(); y++) for (int x = 0; x < sheet.getWidth(); x++) {
				sheet.setRGB(x, y, 0xff000000 | x << 8 | y);
			}
			var sign = LegacySign.convert(sheet, false);
			assertEquals(sheet.getRGB(2 * scale, 2 * scale), sign.getRGB(0, 2 * scale));
			assertEquals(sheet.getRGB(28 * scale, 2 * scale), sign.getRGB(0, 16 * scale));
			assertEquals(sheet.getRGB(0, 2 * scale), sign.getRGB(24 * scale, 16 * scale));
			assertEquals(sheet.getRGB(26 * scale, 2 * scale - 1), sign.getRGB(0, 28 * scale));
			assertEquals(sheet.getRGB(6 * scale, 16 * scale), sign.getRGB(28 * scale, 16 * scale));
			assertSame(sign, LegacySign.convert(sign, false));
			var hanging = LegacySign.convert(sheet, true);
			assertEquals(sheet.getRGB(18 * scale, 14 * scale), hanging.getRGB(18 * scale, 16 * scale));
			assertEquals(sheet.getRGB(6 * scale, 7 * scale), hanging.getRGB(28 * scale, 8 * scale));
		}
	}
}
