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

	public static BufferedImage button(BufferedImage image, String target) throws IOException {
		int scale = image.getWidth() / 256;
		if (scale < 1 || image.getWidth() != 256 * scale || image.getHeight() != 256 * scale) throw new IOException("Unknown widget sheet");
		int y = target.endsWith("_disabled") ? 46 : target.endsWith("_highlighted") ? 86 : 66;
		return image.getSubimage(0, y * scale, 200 * scale, 20 * scale);
	}

	public static BufferedImage logo(BufferedImage image) throws IOException {
		int scale = image.getWidth() / 256;
		if (scale < 1 || image.getWidth() != 256 * scale) throw new IOException("Unknown logo width");
		if (image.getHeight() == 256 * scale) {
			var joined = new BufferedImage(275 * scale, 44 * scale, BufferedImage.TYPE_INT_ARGB);
			var graphics = joined.createGraphics();
			try {
				graphics.drawImage(image.getSubimage(0, 0, 155 * scale, 44 * scale), 0, 0, null);
				graphics.drawImage(image.getSubimage(0, 45 * scale, 120 * scale, 44 * scale), 155 * scale, 0, null);
			} finally { graphics.dispose(); }
			var canvas = new BufferedImage(256 * scale, 64 * scale, BufferedImage.TYPE_INT_ARGB);
			graphics = canvas.createGraphics();
			try { graphics.drawImage(joined, 0, 0, 256 * scale, 44 * scale, null); }
			finally { graphics.dispose(); }
			image = canvas;
		} else if (image.getHeight() != 64 * scale) throw new IOException("Unknown logo layout");
		return image;
	}
}
