package dev.historicaltextures.indexer;

import com.google.gson.Gson;
import dev.historicaltextures.catalog.Java15Sprites;
import dev.historicaltextures.catalog.HappyGhastLayers;
import dev.historicaltextures.catalog.LegacyArt;
import dev.historicaltextures.catalog.LegacyChest;
import dev.historicaltextures.catalog.PocketBlocks;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipFile;

public final class ReleaseCatalog {
	private static final String ROOT = "assets/minecraft/textures/";
	private static final Gson GSON = new Gson();
	private static final List<Release> RELEASES = List.of(
			new Release("a1.2.6", "Alpha v1.2.6", "a68c817afd6c05c253ba5462287c2c19bbb57935"),
			new Release("b1.7.3", "Beta 1.7.3", "43db9b498cb67058d2e12d394e6507722e71bb45"),
			new Release("b1.8", "Beta 1.8", "3139e9c29b2c74f59ea04de760ac2af5bc21b410"),
			new Release("1.0", "1.0", "b679fea27f2284836202e9365e13a82552092e5d"),
			new Release("1.1", "1.1", "f690d4136b0026d452163538495b9b0e8513d718"),
			new Release("1.2.1", "1.2.1", "c7662ac43dd04bfd677694a06972a2aaaf426505"),
			new Release("1.2.5", "1.2.5", "4a2fac7504182a97dcbcd7560c6392d7c8139928"),
			new Release("1.3.1", "1.3.1", "33167e71e85ab8e6ddbe168bc67f6ec19d708d62"),
			new Release("1.4.2", "1.4.2", "42d6744cfbbd2958f9e6688dd6e78d86d658d0d4"),
			new Release("1.4.7", "1.4.7", "53ed4b9d5c358ecfff2d8b846b4427b888287028"),
			new Release("1.5", "1.5", "a3da981fc9b875a51975d8f8100cc0c201c2ce54"),
			new Release("1.6.1", "1.6.1", "17e2c28fb54666df5640b2c822ea8042250ef592"),
			new Release("1.6.4", "1.6.4", "1703704407101cf72bd88e68579e3696ce733ecd"),
			new Release("1.7.2", "1.7.2", "0c8689f904922af71c7144dcfb81bce976cadd49"),
			new Release("1.8", "1.8", "d722504db9de2b47f46cc592b8528446272ae648"),
			new Release("1.8.9", "1.8.9", "3870888a6c3d349d3771a3e9d16c9bf5e076b908"),
			new Release("1.9", "1.9", "2f67dfe8953299440d1902f9124f0f2c3a2c940f"),
			new Release("1.10", "1.10", "ba038efbc6d9e4a046927a7658413d0276895739"),
			new Release("1.11", "1.11", "780e46b3a96091a7f42c028c615af45974629072"),
			new Release("1.12", "1.12", "909823f9c467f9934687f136bc95a667a0d19d7f"),
			new Release("1.12.2", "1.12.2", "0f275bc1547d01fa5f56ba34bdc87d981ee12daf"),
			new Release("1.13", "1.13", "c0b970952cdd279912da384cdbfc0c26e6c6090b"),
			new Release("1.13.2", "1.13.2", "30bfe37a8db404db11c7edf02cb5165817afb4d9")
	);
	private static final Map<String, String> RENAMES = Map.ofEntries(
			Map.entry("block/grass", "block/short_grass"),
			Map.entry("block/grass_path_top", "block/dirt_path_top"),
			Map.entry("block/grass_path_side", "block/dirt_path_side"),
			Map.entry("block/stone_slab_top", "block/smooth_stone"),
			Map.entry("block/stone_slab_side", "block/smooth_stone_slab_side"),
			Map.entry("block/quartz_pillar", "block/quartz_pillar_side"),
			Map.entry("block/purpur_pillar", "block/purpur_pillar_side"),
			Map.entry("item/sign", "item/oak_sign"), Map.entry("item/scute", "item/turtle_scute"),
			Map.entry("item/cactus_green", "item/green_dye"), Map.entry("item/rose_red", "item/red_dye"),
			Map.entry("item/dandelion_yellow", "item/yellow_dye")
	);
	private static final Map<String, List<String>> ROBES = Map.of(
			"villager", List.of("villager", "profession/nitwit"),
			"farmer", List.of("profession/farmer", "profession/fisherman", "profession/shepherd", "profession/fletcher"),
			"smith", List.of("profession/armorer", "profession/toolsmith", "profession/weaponsmith"),
			"butcher", List.of("profession/butcher", "profession/leatherworker"),
			"priest", List.of("profession/cleric"), "librarian", List.of("profession/librarian", "profession/cartographer")
	);

	private record Release(String version, String label, String sha1) {
		Path client(Path cache, boolean offline) throws Exception {
			return download(cache, offline, sha1, ".jar", "https://piston-data.mojang.com/v1/objects/" + sha1 + "/client.jar");
		}
	}

	private static Path download(Path cache, boolean offline, String hash, String extension, String url) throws Exception {
		if (!hash.matches("[a-f0-9]{40}")) throw new IOException("Invalid asset hash");
		Path file = cache.resolve(hash + extension);
		MessageDigest digest = MessageDigest.getInstance("SHA-1");
		if (Files.isRegularFile(file) && hash.equals(HexFormat.of().formatHex(digest.digest(Files.readAllBytes(file))))) {
			return file;
		}
		if (offline) throw new IOException("Missing or corrupt " + file + ". Run :wiki-indexer:releaseCatalog once without --offline.");
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(90)).build();
		try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
			var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
			if (response.statusCode() != 200 || !hash.equals(HexFormat.of().formatHex(digest.digest(response.body())))) {
				throw new IOException("Cannot verify Minecraft asset from " + url);
			}
			Files.createDirectories(cache);
			Files.write(file, response.body());
		}
		return file;
	}

	private record LegacyPath(String name, int tile, int firstRelease) {}
	private final Map<String, LegacyPath> legacy = new HashMap<>();
	private final Map<String, String> variantIds = new HashMap<>();
	private final JsonArray variants = new JsonArray();
	private final JsonObject metadata = new JsonObject();
	private final JsonObject textureOverrides = new JsonObject();
	private final Path output;

	private ReleaseCatalog(Path output) throws IOException {
		this.output = output;
		Files.createDirectories(output.resolve("release"));
		try (var reader = new BufferedReader(new InputStreamReader(
				ReleaseCatalog.class.getResourceAsStream("/legacy-paths.txt"), StandardCharsets.UTF_8))) {
			for (String line : reader.lines().toList()) {
				String[] fields = line.split(" ");
				int first = fields.length > 3 ? RELEASES.stream().map(Release::version).toList().indexOf(fields[3]) : 0;
				if (first < 0 || legacy.put(fields[0], new LegacyPath(fields[1],
						fields.length > 2 ? Integer.parseInt(fields[2]) : -1, first)) != null) {
					throw new IOException("Invalid legacy mapping: " + line);
				}
			}
		}
	}

	public static void main(String[] args) throws Exception {
		ImageIO.setUseCache(false);
		Path output = Path.of(args[3]);
		ReleaseCatalog builder = new ReleaseCatalog(output);
		JsonObject root = Boolean.parseBoolean(args[5]) ? builder.readWiki(Path.of(args[2])) : new JsonObject();
		JsonObject releases = new JsonObject();
		Map<String, Path> clients = new HashMap<>();
		for (Release release : RELEASES) {
			clients.put(release.version(), release.client(Path.of(args[0]), Boolean.parseBoolean(args[4])));
		}
		try (ZipFile modern = new ZipFile(args[1]); ZipFile reference = new ZipFile(clients.get("1.13.2").toFile())) {
			List<String> targets = modern.stream().filter(entry -> !entry.isDirectory()).map(entry -> entry.getName())
					.filter(name -> name.startsWith(ROOT + "block/") || name.startsWith(ROOT + "item/") || name.startsWith(ROOT + "entity/") || name.startsWith(ROOT + "gui/") || name.startsWith(ROOT + "map/"))
					.filter(name -> name.endsWith(".png"))
					.map(name -> name.substring(ROOT.length(), name.length() - 4)).distinct().sorted().toList();
			targets = java.util.stream.Stream.concat(targets.stream(), LegacyChest.TILES.keySet().stream()
					.map(name -> LegacyChest.PREFIX + name)).distinct().sorted().toList();
			Files.writeString(output.resolve("modern-targets.txt"), String.join("\n", targets) + "\n", StandardCharsets.UTF_8);
			builder.animationMetadata(Path.of(args[2]), modern);
			builder.addMissingSpawnEggs(reference, modern);
			for (String layer : HappyGhastLayers.PATHS) {
				var source = read(modern, ROOT + layer + ".png");
				builder.adaptation(layer, classicGhastLayer(source), "classic", "Classic (16 px face)");
			}
			List<String> paths = reference.stream().map(entry -> entry.getName())
					.filter(name -> name.startsWith(ROOT + "block/") || name.startsWith(ROOT + "item/"))
					.filter(name -> name.endsWith(".png"))
					.map(name -> name.substring(ROOT.length(), name.length() - 4)).sorted().toList();
			for (Release release : RELEASES) {
				try (ZipFile archive = new ZipFile(clients.get(release.version()).toFile())) {
					var choices = builder.collect(release, archive, modern, paths);
					builder.menu(choices, release, archive);
					var sign = read(archive, ROOT + "entity/sign.png");
					if (sign == null) sign = read(archive, "item/sign.png");
					if (sign != null) builder.add(choices, release, "block/oak_sign", LegacySign.convert(sign, false));
					var dirt = read(archive, "gui/background.png");
					for (int face = 0; face < 6; face++) {
						var image = read(archive, "title/bg/panorama" + face + ".png");
						if (image == null) image = read(archive, ROOT + PANORAMA + face + ".png");
						if (image == null && (release.version().equals("a1.2.6") || release.version().equals("b1.7.3"))) image = dirt;
						builder.panorama(choices, release, face, image);
					}
					releases.add(release.label(), GSON.toJsonTree(choices));
					System.out.println(release.label() + ": " + choices.size() + " verified textures");
				}
			}
			builder.collectModern(releases, modern, targets, Path.of(args[0]), Boolean.parseBoolean(args[4]));
			SnapshotTextures.collect(releases, Path.of(args[0]), Boolean.parseBoolean(args[4]), (version, path, image) -> {
				String id = builder.addVariant(path, image, version, "Java Edition client");
				if (path.startsWith("entity/horse/") && version.equals("13w24a")) {
					builder.horseSkin(path, id, image);
				}
				if ((path.startsWith("block/") || path.startsWith("item/")) && image.getHeight() > image.getWidth()) {
					builder.animation(id, path, image, modern);
				}
				return id;
			});
			builder.dateEmptyMaps(releases);
		}
		root.addProperty("schemaVersion", 3);
		root.add("variants", builder.variants);
		root.add("metadata", builder.metadata);
		root.add("releaseChoices", releases);
		Files.writeString(output.resolve("release/texture-overrides.json"), GSON.toJson(builder.textureOverrides));
		Files.writeString(output.resolve("catalog.json"), GSON.toJson(root));
	}

	// Keep the archived sheet and variant ID intact. All coat colors share a model,
	// so a replacement model for one historical coat would break the other colors.
	private void horseSkin(String path, String id, BufferedImage image) throws IOException {
		boolean longEars = path.endsWith("/donkey") || path.endsWith("/mule");
		String file = "release/" + path.substring("entity/".length()).replace('/', '_') + ".png";
		ImageIO.write(LegacyHorseSkin.convert(image, longEars), "png", output.resolve(file).toFile());
		String dest = "textures/" + path + ".png";
		textureOverrides.add("minecraft:" + dest, GSON.toJsonTree(Map.of(id, Map.of(dest, file))));
	}

	private void collectModern(JsonObject releases, ZipFile modern, List<String> targets, Path cache, boolean offline) throws Exception {
		// Save changes only. In particular, don't add thousands of identical menu
		// entries for artwork that was carried forward from one release to another.
		Map<String, String> previous = new HashMap<>();
		try (var input = new BufferedReader(new InputStreamReader(
				ReleaseCatalog.class.getResourceAsStream("/modern-releases.txt"), StandardCharsets.UTF_8))) {
			for (var line : input.lines().toList()) {
				if (line.isBlank() || line.startsWith("#")) continue;
				String[] fields = line.split(" ");
				if (fields.length != 2 && fields.length != 8) throw new IOException("Invalid release record " + line);
				Release release = new Release(fields[0], fields[0], fields[1]);
				var choices = new TreeMap<String, String>();
				try (ZipFile archive = new ZipFile(release.client(cache, offline).toFile())) {
					menu(choices, release, archive);
					maps(choices, release, archive);
					for (String entity : List.of("sheep/sheep", "sheep/sheep_wool", "sheep/sheep_fur",
							"sheep/sheep_wool_undercoat", "zombie_villager/zombie_villager")) {
						var image = read(archive, ROOT + "entity/" + entity + ".png");
						if (image != null) add(choices, release, "entity/" + entity.replace("_fur", "_wool"), image);
					}
					for (String target : targets) {
						if (!target.startsWith("block/") && !target.startsWith("item/")) continue;
						// The pre-redesign egg layers are dated independently in SpawnEggHistory.
						if (target.endsWith("_spawn_egg")) continue;
						var image = read(archive, ROOT + target + ".png");
						if (image == null && target.startsWith("block/") && target.endsWith("_sign")) {
							boolean hanging = target.endsWith("_hanging_sign");
							String wood = target.substring(6, target.length() - (hanging ? "_hanging_sign" : "_sign").length());
							var sheet = read(archive, ROOT + "entity/signs/" + (hanging ? "hanging/" : "") + wood + ".png");
							if (sheet != null) image = LegacySign.convert(sheet, hanging);
						}
						if (image != null) addSprite(choices, release.label(), target, mapLayers(archive, target, image), modern);
					}
					// Snapshot aliases point to the first block-format signs, even if
					// conversion of the previous entity sheet produced identical pixels.
					choices.entrySet().removeIf(entry -> entry.getValue().equals(previous.put(entry.getKey(), entry.getValue()))
							&& !(release.version().equals("26.2") && entry.getKey().endsWith("_sign.png")));
				}
				// Store all faces together, including faces reused from another panorama.
				if (fields.length == 8) {
					for (int face = 0; face < 6; face++) {
						String hash = fields[face + 2];
						Path file = download(cache, offline, hash, ".png",
								"https://resources.download.minecraft.net/" + hash.substring(0, 2) + "/" + hash);
						panorama(choices, release, face, ImageIO.read(file.toFile()));
					}
				}
				releases.add(release.label(), GSON.toJsonTree(choices));
			}
		}
	}

	private JsonObject readWiki(Path folder) throws Exception {
		Path file = folder.resolve("catalog.json");
		if (!Files.isRegularFile(file)) {
			return new JsonObject();
		}
		JsonObject catalog = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		pocketBlocks(folder, catalog.getAsJsonArray("variants"));
		for (var element : catalog.getAsJsonArray("variants")) {
			JsonObject variant = element.getAsJsonObject();
			String id = variant.get("id").getAsString();
			if (id.equals("map_item_je1_be1_png") || id.equals("map_item_be2_png") || id.equals("map_item_je4_be3_png")) {
				// The wiki's “Map (item)” is filled. Older exports assigned it to the empty map.
				variant.add("targets", GSON.toJsonTree(List.of("minecraft:textures/item/filled_map.png")));
			}
			if (id.equals("piston_top_texture_je1_be1_png") || id.equals("piston_top_texture_je2_be2_png")) {
				// Older exports inferred piston_top from the wiki label for the recessed base.
				variant.add("targets", GSON.toJsonTree(List.of("minecraft:textures/block/piston_inner.png")));
			}
			if (id.equals("villager_texture_je1_png")) {
				continue;
			}
			Path png = folder.resolve(variant.get("assetPath").getAsString());
			if (!Files.isRegularFile(png)) {
				continue;
			}
			variants.add(variant);
			List<String> tags = variant.has("textureTags") ? variant.getAsJsonArray("textureTags").asList().stream()
					.map(tag -> tag.getAsString()).toList() : List.of();
			if (tags.stream().anyMatch(tag -> tag.startsWith("TU"))) {
				String pack = variant.has("javaVersion") ? variant.get("javaVersion").getAsString() : "";
				variant.addProperty("javaVersion", "");
				variant.addProperty("displayVersion", "Texture Update Preview " + (pack.startsWith("2.") || tags.contains("TU2") ? "2" : "1"));
			} else if (tags.stream().anyMatch(tag -> tag.startsWith("JE"))) {
				BufferedImage image = ImageIO.read(png.toFile());
				if (image == null) {
					continue;
				}
				if (id.equals("bat_texture_je1_png") || id.equals("bat_texture_je2_be2_png")) {
					// The old wings were single panels. The JEM has a one-pixel
					// depth, so the rear UVs must read the same silhouette in reverse.
					mirrorPanel(image, 43, 1, 10, 16);
					mirrorPanel(image, 25, 17, 8, 12);
					mirrorPanel(image, 1, 35, 10, 6);
					writeConverted(variant, image);
				}
				for (var target : variant.getAsJsonArray("targets")) {
					String path = target.getAsString();
					if (path.startsWith("minecraft:textures/block/") && path.endsWith("_sign.png")) {
						var square = LegacySign.convert(image, path.endsWith("_hanging_sign.png"));
						if (square != image) {
							image = square;
							writeConverted(variant, image);
						}
					}
					variantIds.putIfAbsent(path + fingerprint(image), id);
				}
			}
		}
		SpawnEggHistory.fillJavaVersions(variants);
		if (catalog.has("soundVariants")) {
			dateHistoricalSounds(catalog.getAsJsonArray("soundVariants"));
		}
		return catalog;
	}

	// Older exports downloaded the cores but dropped their rows because there
	// was no matching vanilla block name. Recover only these known files.
	private static void pocketBlocks(Path folder, JsonArray rows) throws IOException {
		Path assets = folder.resolve("assets");
		if (!Files.isDirectory(assets)) return;
		var byId = new HashMap<String, JsonObject>();
		for (var row : rows) byId.put(row.getAsJsonObject().get("id").getAsString(), row.getAsJsonObject());
		var files = new HashMap<String, Path>();
		try (var paths = Files.find(assets, 2, (path, attr) -> attr.isRegularFile())) {
			paths.filter(path -> path.getFileName().toString().contains("Reactor Core"))
					.forEach(path -> files.put(WikiFilenameUtil.toId(path.getFileName().toString()), path));
		}
		for (var option : PocketBlocks.OPTIONS) for (var sprite : option.sprites()) {
			var row = byId.get(sprite.id());
			if (row == null) {
				var file = files.get(sprite.id());
				if (file == null) continue;
				row = new JsonObject();
				row.addProperty("id", sprite.id());
				row.addProperty("wikiFile", sprite.file());
				row.addProperty("assetPath", folder.relativize(file).toString().replace('\\', '/'));
				rows.add(row);
			}
			row.addProperty("mapped", true);
			row.add("targets", GSON.toJsonTree(sprite.targets()));
			row.add("textureTags", GSON.toJsonTree(WikiFilenameUtil.parseTextureTags(sprite.file())));
			row.add("editions", GSON.toJsonTree(WikiFilenameUtil.parseEditions(sprite.file())));
			row.addProperty("bedrockVersion", option.version());
			if (!sprite.file().contains("JE")) row.addProperty("javaVersion", "");
		}
	}

	private void writeConverted(JsonObject variant, BufferedImage image) throws Exception {
		String asset = "release/" + fingerprint(image) + ".png";
		ImageIO.write(image, "png", output.resolve(asset).toFile());
		variant.addProperty("assetPath", asset);
	}

	private static void mirrorPanel(BufferedImage image, int u, int v, int width, int height) {
		if (image.getWidth() != image.getHeight() || image.getWidth() % 64 != 0) return;
		int scale = image.getWidth() / 64;
		for (int y = v * scale; y < (v + height) * scale; y++) {
			for (int x = 0; x < width * scale; x++) {
				int back = (u + 2 * width + 1) * scale - 1 - x;
				if ((image.getRGB(back, y) >>> 24) == 0) image.setRGB(back, y, image.getRGB(u * scale + x, y));
			}
		}
	}

	private void dateEmptyMaps(JsonObject releases) {
		// Map#History pairs each Bedrock map with a shared empty sprite (JE1 BE1, JE3 BE2, JE4 BE3).
		// Older wiki exports contain only the filled icons. Reuse the matching client sprites.
		Map<String, String> shared = Map.of("map_item_je1_be1_png", "1.4.2", "map_item_be2_png", "1.14",
				"map_item_je4_be3_png", "26.3-snapshot-7");
		Map<String, String> dates = new HashMap<>();
		for (var element : variants) {
			var variant = element.getAsJsonObject();
			String release = shared.get(variant.get("id").getAsString());
			if (release == null || !variant.has("bedrockVersion")) continue;
			String id = releases.getAsJsonObject(release).get("minecraft:textures/item/map.png").getAsString();
			dates.put(id, variant.get("bedrockVersion").getAsString());
		}
		for (var element : variants) {
			var variant = element.getAsJsonObject();
			String date = dates.get(variant.get("id").getAsString());
			if (date == null || date.isBlank()) continue;
			variant.addProperty("bedrockVersion", date);
			variant.add("editions", GSON.toJsonTree(List.of("JE", "BE")));
		}
	}

	private void addMissingSpawnEggs(ZipFile reference, ZipFile modern) throws Exception {
		BufferedImage shell = read(reference, ROOT + "item/spawn_egg.png");
		BufferedImage spots = read(reference, ROOT + "item/spawn_egg_overlay.png");
		if (shell == null || spots == null) throw new IOException("Missing Java 1.13.2 spawn egg layers");
		for (var entry : SpawnEggHistory.missingTints(variants).entrySet()) {
			String path = entry.getKey().path();
			if (modern.getEntry(ROOT + path + ".png") == null) continue;
			var tint = entry.getValue();
			addVariant(path, tint.render(shell, spots), tint.since(), "Java Edition spawn egg colors");
		}
	}

	// The 2011 Sound Update replaced both door clips and the single explosion.
	// Alpha/Beta sampled the two door clips randomly. Java 1.8 sounds.json still
	// assigns *both* random/door_* clips to each action, up to the 15w43a split.
	static void dateHistoricalSounds(JsonArray sounds) {
		var existing = new HashSet<String>();
		for (var element : sounds) {
			var sound = element.getAsJsonObject();
			// Preserve the old ID/event pair in saved custom presets, including after a fresh crawl.
			if (sound.get("id").getAsString().equals("xp_old_ogg")) {
				sound.addProperty("soundEvent", "entity.experience_orb.pickup");
			}
			existing.add(sound.get("soundEvent").getAsString() + ":" + sound.get("assetPath").getAsString());
		}
		for (var element : List.copyOf(sounds.asList())) {
			var original = element.getAsJsonObject();
			String event = original.get("soundEvent").getAsString();
			String file = original.get("wikiFile").getAsString();
			String id = original.get("id").getAsString();
			if (event.startsWith("block.") && event.endsWith(".open") && file.matches("(?i).* toggle[0-9]*[.]ogg")) {
				alias(sounds, existing, original, event.replace(".open", ".close"), id + "_close", null);
			}
			// Re-date existing exports as well as newly crawled files.
			var mapping = WikiSoundUtil.mapFile(file).orElse(null);
			if (mapping == null) continue;
			if (mapping.versionHint().equals("Undated original")) {
				dateSound(original, mapping.versionHint());
				continue;
			}
			if (!mapping.versionHint().contains(" – ")) continue;
			original.addProperty("vanillaSoundPath", mapping.vanillaSoundPath());
			if (id.equals("xp_old_ogg")) {
				// Historical presets use the long chime only when the player levels up.
				alias(sounds, existing, original, mapping.soundEvent(), id + "_levelup", mapping.versionHint());
				original.addProperty("vanillaSoundPath", "sounds/random/orb.ogg");
				dateSound(original, "Custom (legacy assignment)");
				continue;
			}
			dateSound(original, event.equals("entity.fishing_bobber.splash") ? "Alpha v1.1.1 – 12w37a" : mapping.versionHint());
			if (event.equals("entity.skeleton.hurt")) {
				alias(sounds, existing, original, "entity.skeleton.death", id + "_death", mapping.versionHint());
			}
			if (event.equals("entity.cow.hurt")) {
				alias(sounds, existing, original, "entity.cow.death", id + "_death", mapping.versionHint());
			}
			if (!event.startsWith("block.wooden_door.")) continue;
			boolean old = file.toLowerCase(java.util.Locale.ROOT).contains("old");
			Map<String, String> starts = old
					? Map.of("wooden_door", "20100607", "iron_door", "Alpha v1.0.1",
							"wooden_trapdoor", "Beta 1.6", "fence_gate", "Beta 1.8")
					: Map.of("wooden_door", "1.0-rc1", "iron_door", "1.0-rc1", "wooden_trapdoor", "1.0-rc1",
							"fence_gate", "1.0-rc1", "iron_trapdoor", "14w07a");
			for (var block : new TreeMap<>(starts).entrySet()) {
				for (String action : List.of("open", "close")) {
					String target = "block." + block.getKey() + "." + action;
					String aliasId = "legacy_" + block.getKey() + "_" + action;
					if (!old || !event.endsWith("." + action)) aliasId += "_" + id;
					alias(sounds, existing, original, target, aliasId,
							block.getValue() + (old ? " – Beta 1.9 Prerelease 6" : " – 15w42a"));
				}
			}
		}
	}

	private static void alias(JsonArray sounds, java.util.Set<String> existing, JsonObject original,
			String event, String id, String range) {
		if (!existing.add(event + ":" + original.get("assetPath").getAsString())) return;
		var alias = original.deepCopy();
		alias.addProperty("id", id);
		alias.addProperty("soundEvent", event);
		if (range != null) dateSound(alias, range);
		sounds.add(alias);
	}

	private static void dateSound(JsonObject sound, String range) {
		sound.addProperty("javaVersion", range);
		sound.addProperty("displayVersion", range);
		sound.addProperty("label", range + " — " + sound.get("wikiFile").getAsString());
	}

	private Map<String, String> collect(Release release, ZipFile archive, ZipFile modern, List<String> paths) throws Exception {
		Map<String, String> choices = new TreeMap<>();
		BufferedImage blocks = read(archive, "terrain.png");
		BufferedImage items = read(archive, "gui/items.png");
		if (release.version().equals("a1.2.6") || release.version().equals("b1.7.3")) {
			for (var tile : new TreeMap<>(LegacyChest.TILES).entrySet()) {
				int slot = tile.getValue();
				add(choices, release, LegacyChest.PREFIX + tile.getKey(),
						blocks.getSubimage(slot % 16 * 16, slot / 16 * 16, 16, 16));
			}
		}
		for (String path : paths) {
			String target = RENAMES.getOrDefault(path, path);
			if (modern.getEntry(ROOT + target + ".png") == null) {
				continue;
			}
			boolean block = path.startsWith("block/");
			LegacyPath mapping = legacy.get(path);
			BufferedImage image;
			if (blocks != null) {
				if (mapping == null || mapping.tile() < 0 || mapping.firstRelease() > RELEASES.indexOf(release)) {
					continue;
				}
				int slot = mapping.tile();
				image = (block ? blocks : items).getSubimage(slot % 16 * 16, slot / 16 * 16, 16, 16);
				if (emptyTile(image)) {
					continue;
				}
			} else if (release.version().startsWith("1.13")) {
				image = read(archive, ROOT + path + ".png");
			} else {
				String name = mapping == null ? path.substring(path.indexOf('/') + 1) : mapping.name();
				if (release.version().equals("1.5")) {
					image = read(archive, Java15Sprites.source(target, name));
				} else {
					image = read(archive, ROOT + (block ? "blocks/" : "items/") + name + ".png");
				}
			}
			if (image != null) {
				addSprite(choices, release.label(), target, mapLayers(archive, target, image), modern);
				if (target.equals("block/netherrack") && (release.version().equals("a1.2.6") || release.version().equals("1.13.2"))) {
					nylium(modern, image, release.version().equals("a1.2.6"));
				}
			}
		}
		maps(choices, release, archive);
		boolean oldMobs = archive.getEntry("mob/sheep.png") != null;
		String mob = oldMobs ? "mob/" : ROOT + "entity/";
		for (String part : List.of("sheep", "sheep_fur")) {
			var image = read(archive, mob + (oldMobs ? "" : "sheep/") + part + ".png");
			if (image != null) add(choices, release, "entity/sheep/" + part.replace("_fur", "_wool"), image);
		}
		var zombie = read(archive, mob + "zombie_villager/zombie_villager.png");
		if (zombie == null) zombie = read(archive, mob + (oldMobs ? "" : "zombie/") + "zombie_villager.png");
		if (zombie != null) add(choices, release, "entity/zombie_villager/zombie_villager", zombie);

		for (var robe : new TreeMap<>(ROBES).entrySet()) {
			BufferedImage image = read(archive, mob + "villager/" + robe.getKey() + ".png");
			if (image != null) {
				for (String target : robe.getValue()) {
					add(choices, release, "entity/villager/" + target, image);
				}
			}
		}
		return choices;
	}

	private static BufferedImage classicGhastLayer(BufferedImage source) throws IOException {
		if (source == null || source.getWidth() != 128 || source.getHeight() != 128) {
			throw new IOException("Expected a 128×128 Happy Ghast layer");
		}
		// Preserve the square UV layout, including goggles below the body.
		// Sample inward on both halves of each face to keep the eyes symmetric.
		var result = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
			int u = x * 2 + (x % 16 < 8 ? 1 : 0);
			int v = y * 2 + 1;
			int pixel = source.getRGB(u, v);
			// A diagonal strap can cross a 2×2 cell without touching the sample.
			if (pixel >>> 24 == 0) pixel = source.getRGB(u ^ 1, v);
			if (pixel >>> 24 == 0) pixel = source.getRGB(u, v - 1);
			if (pixel >>> 24 == 0) pixel = source.getRGB(u ^ 1, v - 1);
			result.setRGB(x, y, pixel);
		}
		return result;
	}

	private void nylium(ZipFile modern, BufferedImage rock, boolean alpha) throws Exception {
		var crimson = read(modern, ROOT + "block/crimson_nylium_side.png");
		var warped = read(modern, ROOT + "block/warped_nylium_side.png");
		for (String kind : List.of("crimson", "warped")) {
			var growth = kind.equals("crimson") ? crimson : warped;
			var side = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
				// Both fungi share a stone pattern, including the shadowed edge.
				boolean exposed = crimson.getRGB(x, y) == warped.getRGB(x, y);
				side.setRGB(x, y, (exposed ? rock : growth).getRGB(x, y));
			}
			adaptation("block/" + kind + "_nylium_side", side, alpha ? "alpha" : "classic",
					alpha ? "Alpha Netherrack" : "Classic Netherrack");
		}
	}

	// Keep adaptations selectable without inventing an observation in a real release.
	private void adaptation(String path, BufferedImage image, String style, String label) throws Exception {
		var variant = new JsonObject();
		variant.addProperty("id", "release_" + style + "_" + path.replace('/', '_'));
		variant.addProperty("wikiFile", path + ".png");
		variant.addProperty("label", "Adapted client art");
		variant.addProperty("displayVersion", label);
		variant.add("targets", GSON.toJsonTree(List.of("minecraft:textures/" + path + ".png")));
		writeConverted(variant, image);
		variants.add(variant);
	}

	private static final String PANORAMA = "gui/title/background/panorama_";

	private void panorama(Map<String, String> choices, Release release, int face, BufferedImage image) throws Exception {
		if (image == null || image.getWidth() < 2 || image.getWidth() != image.getHeight()) {
			throw new IOException("Invalid panorama face " + face + " for " + release.label());
		}
		add(choices, release, PANORAMA + face, image);
	}

	private void menu(Map<String, String> choices, Release release, ZipFile archive) throws Exception {
		var icon = read(archive, "pack.png");
		if (icon != null) add(choices, release, "gui/pack", icon);
		boolean atlas = archive.getEntry("gui/gui.png") != null;
		var logo = read(archive, atlas ? "title/mclogo.png" : ROOT + "gui/title/minecraft.png");
		if (logo != null) {
			var joined = LegacyArt.logo(logo);
			add(choices, release, "gui/title/minecraft", joined);
			var alternate = read(archive, ROOT + "gui/title/minceraft.png");
			add(choices, release, "gui/title/minceraft", alternate == null ? joined : LegacyArt.logo(alternate));
		}
		var edition = read(archive, ROOT + "gui/title/edition.png");
		if (edition == null) edition = new BufferedImage(128, 16, BufferedImage.TYPE_INT_ARGB);
		else if (edition.getWidth() == 128) {
			// Older screens sampled just the leftmost 98 pixels, centered below the title.
			var centered = new BufferedImage(128, 16, BufferedImage.TYPE_INT_ARGB);
			var graphics = centered.createGraphics();
			try { graphics.drawImage(edition, 15, 0, null); } finally { graphics.dispose(); }
			edition = centered;
		}
		add(choices, release, "gui/title/edition", edition);
		var overlay = read(archive, ROOT + PANORAMA + "overlay.png");
		if (overlay != null) add(choices, release, PANORAMA + "overlay", overlay);
		var sheet = read(archive, atlas ? "gui/gui.png" : ROOT + "gui/widgets.png");
		for (String state : List.of("", "_disabled", "_highlighted")) {
			String name = "gui/sprites/widget/button" + state;
			var button = read(archive, ROOT + name + ".png");
			if (button == null && sheet != null) button = LegacyArt.button(sheet, name);
			if (button == null) continue;
			add(choices, release, name, button);
			String id = choices.get("minecraft:textures/" + name + ".png");
			metadata.add(id, JsonParser.parseString("""
					{"gui":{"scaling":{"type":"nine_slice","width":200,"height":20,"border":3,"stretch_inner":false}}}
					"""));
		}
		var dirt = read(archive, atlas ? "gui/background.png" : ROOT + "gui/options_background.png");
		for (String type : List.of("menu_background", "menu_list_background")) {
			var image = read(archive, ROOT + "gui/" + type + ".png");
			if (image == null && dirt != null) {
				image = new BufferedImage(dirt.getWidth(), dirt.getHeight(), BufferedImage.TYPE_INT_ARGB);
				int shade = type.equals("menu_background") ? 4 : 8;
				for (int y = 0; y < dirt.getHeight(); y++) for (int x = 0; x < dirt.getWidth(); x++) {
					int rgb = dirt.getRGB(x, y);
					image.setRGB(x, y, 0xff000000 | (rgb >> 16 & 255) / shade << 16
							| (rgb >> 8 & 255) / shade << 8 | (rgb & 255) / shade);
				}
			}
			if (image != null) add(choices, release, "gui/" + type, image);
			var inWorld = read(archive, ROOT + "gui/inworld_" + type + ".png");
			if (inWorld == null && dirt != null) inWorld = image;
			if (inWorld != null) add(choices, release, "gui/inworld_" + type, inWorld);
		}
	}

	private static BufferedImage mapLayers(ZipFile archive, String target, BufferedImage image) throws IOException {
		if (!target.equals("item/filled_map")) return image;
		var markings = read(archive, ROOT + "item/filled_map_markings.png");
		if (markings == null) markings = read(archive, ROOT + "items/map_filled_markings.png");
		return markings == null ? image : LegacyArt.filledMap(image, markings);
	}

	private void maps(Map<String, String> choices, Release release, ZipFile archive) throws Exception {
		var paper = read(archive, ROOT + "map/map_background.png");
		if (paper == null) paper = read(archive, "misc/mapbg.png");
		if (paper == null) return;
		add(choices, release, "map/map_background", paper);
		var checker = read(archive, ROOT + "map/map_background_checkerboard.png");
		add(choices, release, "map/map_background_checkerboard", checker == null ? paper : checker);
		var player = read(archive, ROOT + "map/decorations/player.png");
		if (player == null) {
			var sheet = read(archive, ROOT + "map/map_icons.png");
			if (sheet == null) sheet = read(archive, "misc/mapicons.png");
			if (sheet != null) player = sheet.getSubimage(0, 0, 8, 8);
		}
		if (player != null) add(choices, release, "map/decorations/player", player);
	}

	// A bare PNG strip is sampled as one very tall sprite. Use the game's animation
	// order and timings when compatible, otherwise play the historical frames in order.
	private void animationMetadata(Path wiki, ZipFile modern) throws IOException {
		for (var element : variants) {
			var variant = element.getAsJsonObject();
			for (var target : variant.getAsJsonArray("targets")) {
				String path = target.getAsString().replaceFirst("^minecraft:textures/", "").replaceFirst("[.]png$", "");
				if (!path.startsWith("block/") && !path.startsWith("item/")) continue;
				if (modern.getEntry(ROOT + path + ".png.mcmeta") == null) continue;
				var image = ImageIO.read(wiki.resolve(variant.get("assetPath").getAsString()).toFile());
				if (image != null && image.getHeight() > image.getWidth()) {
					animation(variant.get("id").getAsString(), path, image, modern);
				}
			}
		}
	}

	private void addSprite(Map<String, String> choices, String version, String path, BufferedImage image, ZipFile modern) throws Exception {
		if (image.getHeight() % image.getWidth() != 0) return;
		String since = (path.equals("block/water_still") || path.equals("block/water_flow")) && version.startsWith("1.13")
				? "18w15a" : version;
		String id = addVariant(path, image, since, "Java Edition client");
		choices.put("minecraft:textures/" + path + ".png", id);
		if (image.getWidth() != image.getHeight()) animation(id, path, image, modern);
	}

	private void animation(String id, String path, BufferedImage image, ZipFile modern) throws IOException {
		if (metadata.has(id) || image.getHeight() % image.getWidth() != 0) return;
		var entry = modern.getEntry(ROOT + path + ".png.mcmeta");
		JsonObject animation = new JsonObject();
		if (entry != null) {
			try (var stream = new InputStreamReader(modern.getInputStream(entry), StandardCharsets.UTF_8)) {
				var source = JsonParser.parseReader(stream).getAsJsonObject();
				if (source.has("animation")) animation = source.getAsJsonObject("animation");
			}
			var sprite = read(modern, ROOT + path + ".png");
			if (sprite == null || sprite.getHeight() / sprite.getWidth() != image.getHeight() / image.getWidth()) {
				animation.remove("frames");
			}
		}
		JsonObject sidecar = new JsonObject();
		sidecar.add("animation", animation);
		metadata.add(id, sidecar);
	}

	private static BufferedImage read(ZipFile archive, String path) throws IOException {
		var entry = archive.getEntry(path);
		if (entry == null) {
			return null;
		}
		try (var input = archive.getInputStream(entry)) {
			return ImageIO.read(input);
		}
	}

	private static boolean emptyTile(BufferedImage image) {
		for (int pixel : image.getRGB(0, 0, 16, 16, null, 0, 16)) {
			if ((pixel >>> 24) != 0 && pixel != 0xff6b3f7f && pixel != 0xffd67fff && pixel != 0xff49a194) {
				return false;
			}
		}
		return true;
	}

	private static String fingerprint(BufferedImage image) throws Exception {
		image = UpscaleNormalizer.downscaleIfBlockUpscaled(image, 10);
		int width = image.getWidth();
		int height = image.getHeight();
		ByteBuffer pixels = ByteBuffer.allocate(8 + width * height * 4);
		pixels.putInt(width).putInt(height);
		boolean grayscale = image.getColorModel().getNumColorComponents() == 1 && image.getSampleModel().getSampleSize(0) == 8;
		for (int row = 0; row < height; row++) {
			for (int column = 0; column < width; column++) {
				int pixel = image.getRGB(column, row);
				if (grayscale) {
					pixel = (pixel & 0xff000000) | image.getRaster().getSample(column, row, 0) * 0x010101;
				}
				pixels.putInt((pixel >>> 24) == 0 ? 0 : pixel);
			}
		}
		MessageDigest digest = MessageDigest.getInstance("SHA-256");
		digest.update(pixels.flip());
		return HexFormat.of().formatHex(digest.digest());
	}

	private void add(Map<String, String> choices, Release release, String path, BufferedImage image) throws Exception {
		String id = addVariant(path, image, release.label(), "Java Edition client");
		choices.put("minecraft:textures/" + path + ".png", id);
	}

	private String addVariant(String path, BufferedImage image, String javaVersion, String label) throws Exception {
		String target = "minecraft:textures/" + path + ".png";
		String hash = fingerprint(image);
		String id = variantIds.get(target + hash);
		if (id == null) {
			id = "release_" + path.replace('/', '_') + "_" + hash.substring(0, 16);
			String asset = "release/" + hash + ".png";
			ImageIO.write(image, "png", output.resolve(asset).toFile());
			JsonObject variant = new JsonObject();
			variant.addProperty("id", id);
			variant.addProperty("wikiFile", path + ".png");
			variant.addProperty("assetPath", asset);
			variant.addProperty("javaVersion", javaVersion);
			variant.addProperty("label", label);
			variant.add("targets", GSON.toJsonTree(List.of(target)));
			variants.add(variant);
			variantIds.put(target + hash, id);
		}
		return id;
	}
}
