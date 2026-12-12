package dev.historicaltextures.pack;

import dev.historicaltextures.config.Preset;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.catalog.HistoricalCatalog;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class PresetPackExporter {
	private PresetPackExporter() {}

	public static Result export(Preset preset, Path resourcePacks) throws IOException {
		if (preset == null || resourcePacks == null) throw new IOException("A preset and resource-pack directory are required");
		Path packs = resourcePacks.toAbsolutePath().normalize();
		checkRoot(packs);
		Files.createDirectories(packs);
		checkRoot(packs);
		Path directory = Files.createTempDirectory(packs, ".historical-export-");
		Path archive = null;
		try {
			ModConfig config = new ModConfig(directory.resolve("unused-config.json"));
			config.applyPreset(preset);
			var result = OverlayPackManager.writePack(directory, config, HistoricalCatalog.get(), false);
			if (result.texturesWritten() == 0) throw new IOException("Preset contains no exportable textures (skipped " + result.skipped() + ")");
			archive = Files.createTempFile(packs, ".historical-export-", ".tmp");
			try (var output = new ZipOutputStream(Files.newOutputStream(archive)); var paths = Files.walk(directory)) {
				for (Path file : paths.filter(Files::isRegularFile).sorted().toList()) {
					String name = directory.relativize(file).toString().replace('\\', '/');
					output.putNextEntry(new ZipEntry(name));
					Files.copy(file, output);
					output.closeEntry();
				}
			}
			deleteOwnedDirectory(directory);
			String base = basename(preset.name());
			for (int suffix = 0; ; suffix++) {
				Path file = packs.resolve(base + (suffix == 0 ? "" : "-" + suffix) + ".zip");
				try {
					Files.move(archive, file);
					return new Result(file, result.texturesWritten(), result.skipped());
				} catch (FileAlreadyExistsException collision) {
					continue;
				}
			}
		} finally {
			try {
				if (archive != null) Files.deleteIfExists(archive);
			} finally {
				deleteOwnedDirectory(directory);
			}
		}
	}

	private static void checkRoot(Path root) throws IOException {
		for (Path path = root; path != null; path = path.getParent()) {
			if (Files.isSymbolicLink(path)) throw new IOException("Resource-pack directory must not follow symbolic links: " + path);
			if (Files.exists(path, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
				throw new IOException("Resource-pack destination is not a directory: " + path);
			}
		}
	}

	private static String basename(String name) {
		String safe = name == null ? "Preset" : name.replaceAll("[^A-Za-z0-9_-]+", "_");
		if (safe.isBlank()) safe = "Preset";
		return "Historical-" + safe.substring(0, Math.min(64, safe.length()));
	}

	private static void deleteOwnedDirectory(Path root) throws IOException {
		if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return;
		try (var paths = Files.walk(root)) {
			for (Path file : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
		}
	}

	public record Result(Path file, int texturesWritten, int skipped) {}
}
