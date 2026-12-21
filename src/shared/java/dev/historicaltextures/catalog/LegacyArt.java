package dev.historicaltextures.catalog;

import java.awt.image.BufferedImage;
import java.io.IOException;

/** Layout conversions shared by the release indexer and local version imports. */
public final class LegacyArt {
	private LegacyArt() {}

	// From 1.11 through 26.2, tint index 1 in the filled-map item model was
	// minecraft:map_color with default 4603950. The 26.3 item has one layer.
	public static BufferedImage filledMap(BufferedImage base, BufferedImage markings) throws IOException {
		int width = base.getWidth(), height = base.getHeight();
		if (width != markings.getWidth() || height != markings.getHeight() || width != height) {
			throw new IOException("Incompatible map layers");
		}
		var result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		var tinted = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int pixel = markings.getRGB(x, y);
				int color = pixel & 0xff000000;
				for (int shift = 0; shift < 24; shift += 8) {
					color |= ((pixel >> shift & 255) * (4603950 >> shift & 255) / 255) << shift;
				}
				tinted.setRGB(x, y, color);
			}
		}
		var graphics = result.createGraphics();
		try {
			graphics.drawImage(base, 0, 0, null);
			graphics.drawImage(tinted, 0, 0, null);
		} finally { graphics.dispose(); }
		return result;
	}
}
