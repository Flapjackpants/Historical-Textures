package dev.historicaltextures.indexer;

import java.awt.image.BufferedImage;

/** Unwrap the old entity cuboids into the square block sprites used since 26.2. */
final class LegacySign {
	private LegacySign() {}

	static BufferedImage convert(BufferedImage source, boolean hanging) {
		int size = source.getHeight();
		if (source.getWidth() != size * 2 || size % 32 != 0) return source;
		int scale = size / 32;
		var result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		// Source x/y, signed width/height (negative flips that axis), destination x/y.
		int[][] pieces = hanging ? new int[][] {
				{4, 0, 16, 4, 0, 0}, {4, 4, 20, 2, 0, 4}, {24, 4, 16, 2, 0, 7},
				{0, 4, 4, 2, 16, 7}, {20, 2, -16, -2, 0, 9}, // crossbar
				{14, 6, 12, 6, 20, 0}, {0, 6, 3, 6, 22, 7}, {6, 7, 3, 4, 28, 8}, // chains
				{2, 12, 14, 2, 2, 14}, {0, 14, 32, 10, 0, 16}, {16, 12, 14, -2, 2, 26}
		} : new int[][] {
				{2, 0, 24, 14, 0, 0}, {26, 2, 2, 12, 24, 2}, // front and edge
				{28, 2, 24, 12, 0, 16}, {0, 2, 2, 12, 24, 16}, {26, 0, 24, -2, 0, 28}, // back
				{2, 16, 4, 14, 28, 0}, {6, 16, 2, 14, 28, 16}, {0, 16, 2, 14, 30, 16},
				{4, 14, -2, -2, 28, 30} // foot
		};
		for (int[] p : pieces) {
			int width = Math.abs(p[2]) * scale, height = Math.abs(p[3]) * scale;
			for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
				int sx = p[0] * scale + (p[2] < 0 ? width - 1 - x : x);
				int sy = p[1] * scale + (p[3] < 0 ? height - 1 - y : y);
				result.setRGB(p[4] * scale + x, p[5] * scale + y, source.getRGB(sx, sy));
			}
		}
		return result;
	}
}
