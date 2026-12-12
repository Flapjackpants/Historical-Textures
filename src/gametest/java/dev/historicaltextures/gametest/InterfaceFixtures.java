package dev.historicaltextures.gametest;

import net.fabricmc.loader.api.FabricLoader;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class InterfaceFixtures implements AutoCloseable {
	static final String PANORAMA = "minecraft:textures/gui/title/background/panorama_";
	static final String TOOLTIP = "minecraft:textures/gui/sprites/tooltip/background.png";
	private final List<Path> owned = new ArrayList<>();

	void create() throws IOException {
		Path config = FabricLoader.getInstance().getConfigDir().toAbsolutePath().normalize();
		if (!config.toString().contains("build/run/clientGameTest/")) throw new IOException("Fixtures require isolated clientGameTest config: " + config);
		Path versions = config.resolve("historical_textures/versions");
		Files.createDirectories(versions);
		for (String edition : List.of("console-tu12", "bedrock-1.2.0")) {
			Path root = versions.resolve(edition);
			Files.createDirectory(root);
			owned.add(root);
			int color = edition.startsWith("console") ? 0xff48a0d0 : 0xffd09048;
			for (int face = 0; face < 6; face++) png(root, "gui/title/background/panorama_" + face, 16, 16, color + face * 256);
			png(root, "gui/title/minecraft", 256, 64, color);
			png(root, "gui/sprites/widget/button", 200, 20, color);
			png(root, "gui/sprites/tooltip/background", 100, 100, color);
		}
	}

	private void png(Path root, String target, int width, int height, int color) throws IOException {
		Path file = root.resolve(target + ".png");
		Files.createDirectories(file.getParent());
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, color);
		try (var output = Files.newOutputStream(file, java.nio.file.StandardOpenOption.CREATE_NEW)) {
			ImageIO.write(image, "png", output);
		}
	}

	@Override
	public void close() throws IOException {
		for (Path root : owned) {
			try (var paths = Files.walk(root)) {
				for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
			}
		}
	}
}
