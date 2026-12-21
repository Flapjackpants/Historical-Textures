package dev.historicaltextures.indexer;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** Map the pre-17w45a horse sheet onto the shared adult and pre-26.1 foal UVs. */
final class LegacyHorseSkin {
	// Each cuboid unwraps to two caps above a strip of four sides.
	private record Box(int u, int v, int width, int height, int depth) {}

	private final BufferedImage source;
	private final BufferedImage result = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
	private final Graphics2D graphics = result.createGraphics();

	private LegacyHorseSkin(BufferedImage source) {
		this.source = source;
		graphics.setComposite(AlphaComposite.Src);
		graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
	}

	static BufferedImage convert(BufferedImage source, boolean longEars) {
		if (source.getWidth() != 128 || source.getHeight() != 128) throw new IllegalArgumentException("Expected a 128x128 horse skin");
		var skin = new LegacyHorseSkin(source);
		try {
			skin.paint(longEars);
			return skin.result;
		} finally {
			skin.graphics.dispose();
		}
	}

	private void paint(boolean longEars) {
		box(new Box(0, 0, 5, 5, 7), new Box(0, 13, 6, 5, 7)); // head
		box(new Box(0, 12, 4, 14, 8), new Box(0, 35, 4, 12, 7)); // neck
		box(new Box(58, 0, 2, 16, 4), new Box(56, 36, 2, 16, 2)); // mane
		box(new Box(0, 34, 10, 10, 24), new Box(0, 32, 10, 10, 22)); // body
		box(new Box(0, 0, 2, 3, 1), new Box(19, 16, 2, 3, 1)); // ears
		if (longEars) {
			box(new Box(0, 12, 2, 7, 1), new Box(0, 12, 2, 7, 1));
			box(new Box(0, 34, 8, 8, 3), new Box(26, 21, 8, 8, 3)); // chest
		}

		// The current muzzle is a single cuboid. Keep the old jaw below the nose.
		var mouth = new Box(0, 25, 4, 5, 5);
		segment(new Box(24, 18, 4, 3, 6), mouth, 0, 3);
		segment(new Box(24, 27, 4, 2, 5), mouth, 3, 2);

		// All four legs now share the same strip, including the enlarged foal legs.
		var leg = new Box(48, 21, 4, 11, 4);
		segment(new Box(44, 29, 3, 8, 4), leg, 0, 5);
		segment(new Box(44, 41, 3, 5, 3), leg, 5, 4);
		segment(new Box(44, 51, 4, 3, 4), leg, 9, 2);

		// The old tail extended along Z. Rotate the two long sections down the new tail.
		copy(45, 14, 3, 4, 46, 36, 3, 4);
		copy(41, 10, 3, 4, 49, 36, 3, 4);
		tail(38, 7, 40);
		tail(24, 3, 47);
	}

	private void tail(int u, int v, int y) {
		copy(u + 10, v, 3, 7, 46, y, 3, 7);
		copy(u + 7, v, 3, 7, 53, y, 3, 7);
		for (int j = 0; j < 7; j++) for (int i = 0; i < 4; i++) {
			result.setRGB(42 + i, y + j, source.getRGB(u + 6 - j, v + 7 + i));
			result.setRGB(49 + i, y + j, source.getRGB(u + 10 + j, v + 10 - i));
		}
	}

	private void box(Box from, Box to) {
		segment(from, to, 0, to.height);
	}

	private void segment(Box from, Box to, int start, int height) {
		if (start == 0) copy(from.u + from.depth, from.v, from.width, from.depth,
				to.u + to.depth, to.v, to.width, to.depth);
		if (start + height == to.height) copy(from.u + from.depth + from.width, from.v, from.width, from.depth,
				to.u + to.depth + to.width, to.v, to.width, to.depth);
		int u = from.u, x = to.u;
		for (int face = 0; face < 4; face++) {
			int width = face % 2 == 0 ? from.depth : from.width;
			int destWidth = face % 2 == 0 ? to.depth : to.width;
			copy(u, from.v + from.depth, width, from.height, x, to.v + to.depth + start, destWidth, height);
			u += width;
			x += destWidth;
		}
	}

	private void copy(int u, int v, int w, int h, int x, int y, int width, int height) {
		graphics.drawImage(source, x, y, x + width, y + height, u, v, u + w, v + h, null);
	}
}
