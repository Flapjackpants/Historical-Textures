package dev.historicaltextures.catalog;

import dev.historicaltextures.HistoricalTextures;
import net.fabricmc.loader.api.FabricLoader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class LocalVersionCatalog {
	private static final long LIMIT = 128L * 1024 * 1024;
	private static final LocalVersionCatalog EMPTY = new LocalVersionCatalog(List.of(), Map.of(), Map.of());
	private static Path cachedDirectory;
	private static List<FileStamp> cachedScan;
	private static LocalVersionCatalog cached = EMPTY;
	private final List<TextureVariant> variants;
	private final Map<String, Map<String, String>> choices;
	private final Map<String, byte[]> assets;

	private record FileStamp(String name, long size, FileTime modified, List<LocalTextureSource.Stamp> children) {}
	private record Imported(String target, String content, String png, String metadata) {}

	private LocalVersionCatalog(List<TextureVariant> variants, Map<String, Map<String, String>> choices, Map<String, byte[]> assets) {
		this.variants = List.copyOf(variants);
		this.choices = Map.copyOf(choices);
		this.assets = Map.copyOf(assets);
	}

	static LocalVersionCatalog runtime() {
		try {
			return load(FabricLoader.getInstance().getConfigDir().resolve("historical_textures/versions"));
		} catch (Exception | LinkageError exception) {
			return EMPTY;
		}
	}

	static synchronized LocalVersionCatalog load(Path directory) {
		Path normalized = directory.toAbsolutePath().normalize();
		try {
			if (!Files.isDirectory(normalized, LinkOption.NOFOLLOW_LINKS)) return EMPTY;
			List<FileStamp> scan;
			try (var files = Files.list(normalized)) {
				scan = files.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
						.filter(path -> !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || HistoricalVersion.parseBuild(path.getFileName().toString()).isPresent()).map(path -> {
					try {
						List<LocalTextureSource.Stamp> children = List.of();
						if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
							try { children = LocalTextureSource.scan(path); }
							catch (IOException | RuntimeException exception) { children = List.of(new LocalTextureSource.Stamp("", -1, FileTime.fromMillis(0))); }
						}
						return new FileStamp(path.getFileName().toString(), Files.size(path), Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS), children);
					} catch (IOException exception) { throw new java.io.UncheckedIOException(exception); }
				}).sorted(Comparator.comparing(FileStamp::name)).toList();
			}
			if (normalized.equals(cachedDirectory) && scan.equals(cachedScan)) return cached;
			LocalVersionCatalog result = read(normalized, scan);
			cachedDirectory = normalized;
			cachedScan = scan;
			cached = result;
			return result;
		} catch (IOException | RuntimeException exception) {
			HistoricalTextures.LOGGER.warn("Skipping local texture directory {}: {}", normalized, exception.toString());
			return EMPTY;
		}
	}

	private static LocalVersionCatalog read(Path directory, List<FileStamp> scan) throws IOException {
		if (scan.isEmpty()) return EMPTY;
		LocalTextureArchive reader = LocalTextureArchive.bundled();
		Map<String, HistoricalVersion> versions = new HashMap<>();
		for (FileStamp file : scan) {
			String name = file.name();
			if (Files.isDirectory(directory.resolve(name), LinkOption.NOFOLLOW_LINKS)) HistoricalVersion.parseBuild(name).ifPresent(version -> versions.put(name, version));
			if (name.endsWith(".jar") || name.endsWith(".zip") || name.endsWith(".mcpack")) {
				HistoricalVersion.parseBuild(name.substring(0, name.lastIndexOf('.')))
						.filter(version -> !name.endsWith(".mcpack") || version.edition() == CatalogEdition.BE)
						.ifPresent(version -> versions.put(name, version));
			}
			if (!versions.containsKey(name)) HistoricalTextures.LOGGER.info("Skipping unrecognized local texture archive {}", name);
		}
		List<String> names = versions.keySet().stream().sorted(Comparator.<String>comparingLong(name -> versions.get(name).order()).thenComparing(Comparator.naturalOrder())).toList();
		Map<String, byte[]> blobs = new HashMap<>();
		Map<String, byte[]> assets = new HashMap<>();
		Map<String, TextureVariant> variants = new LinkedHashMap<>();
		Map<String, Map<String, String>> choices = new LinkedHashMap<>();
		long used = 0;
		for (String name : names) {
			HistoricalVersion version = versions.get(name);
			if (choices.containsKey(version.id())) {
				HistoricalTextures.LOGGER.info("Skipping duplicate local version {} from {}", version.id(), name);
				continue;
			}
			Map<String, byte[]> pending = new HashMap<>();
			List<Imported> imported = new ArrayList<>();
			long[] pendingSize = {0};
			long available = LIMIT - used;
			try {
				var report = reader.read(directory.resolve(name), version, (target, png, metadata) -> {
					String pngHash = intern(png, blobs, pending, pendingSize, available);
					String metadataHash = metadata == null ? "" : intern(metadata, blobs, pending, pendingSize, available);
					String content = hash((pngHash + ":" + metadataHash).getBytes(StandardCharsets.UTF_8));
					imported.add(new Imported(target, content, pngHash, metadataHash));
				});
				HistoricalTextures.LOGGER.info("Local texture archive {}: matched {}, unmatched {}, incompatible {}", name, report.matched(), report.unmatched(), report.incompatible());
			} catch (IOException | RuntimeException exception) {
				HistoricalTextures.LOGGER.warn("Skipping local texture archive {}: {}", name, exception.toString());
				continue;
			}
			blobs.putAll(pending);
			used += pendingSize[0];
			if (imported.isEmpty()) continue;
			Map<String, String> exact = new HashMap<>();
			for (Imported texture : imported) {
				String asset = "local/" + texture.content() + ".png";
				String identity = (version.edition() == CatalogEdition.JE ? "" : version.edition() + ":") + texture.target() + ":" + texture.content();
				String id = "local_" + hash(identity.getBytes(StandardCharsets.UTF_8));
				assets.put(asset, blobs.get(texture.png()));
				if (!texture.metadata().isEmpty()) assets.put(asset + ".mcmeta", blobs.get(texture.metadata()));
				variants.putIfAbsent(id, new TextureVariant(id, "", List.of(version.edition()), version.id(), asset,
						List.of(texture.target()), version.label(), true, List.of(),
						version.edition() == CatalogEdition.JE ? version.id() : "",
						version.edition() == CatalogEdition.BE ? version.id().substring("Bedrock ".length()) : "", version.label()));
				exact.put(texture.target(), id);
			}
			choices.put(version.id(), Map.copyOf(exact));
		}
		return new LocalVersionCatalog(new ArrayList<>(variants.values()), choices, assets);
	}

	private static String intern(byte[] bytes, Map<String, byte[]> blobs, Map<String, byte[]> pending, long[] size, long available) throws IOException {
		String hash = hash(bytes);
		if (!blobs.containsKey(hash) && !pending.containsKey(hash)) {
			if (size[0] + bytes.length > available) throw new IOException("Local texture memory limit exceeded");
			pending.put(hash, bytes);
			size[0] += bytes.length;
		}
		return hash;
	}

	private static String hash(byte[] bytes) {
		try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
		catch (NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
	}

	List<TextureVariant> variants() { return variants; }
	Map<String, Map<String, String>> releaseChoices() { return choices; }
	InputStream openAsset(String assetPath) {
		if (assetPath == null) return null;
		byte[] bytes = assets.get(assetPath);
		return bytes == null ? null : new ByteArrayInputStream(bytes);
	}
}
