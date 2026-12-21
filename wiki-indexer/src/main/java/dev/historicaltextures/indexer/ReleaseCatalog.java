package dev.historicaltextures.indexer;

import com.google.gson.Gson;
import dev.historicaltextures.catalog.LegacyArt;
import dev.historicaltextures.catalog.LegacyChest;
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
			List<String> paths = reference.stream().map(entry -> entry.getName())
					.filter(name -> name.startsWith(ROOT + "block/") || name.startsWith(ROOT + "item/"))
					.filter(name -> name.endsWith(".png"))
					.map(name -> name.substring(ROOT.length(), name.length() - 4)).sorted().toList();
			for (Release release : RELEASES) {
				try (ZipFile archive = new ZipFile(clients.get(release.version()).toFile())) {
					var choices = builder.collect(release, archive, modern, paths);
					builder.menu(choices, release, archive);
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
		}
		root.addProperty("schemaVersion", 3);
		root.add("variants", builder.variants);
		root.add("metadata", builder.metadata);
		root.add("releaseChoices", releases);
		Files.writeString(output.resolve("catalog.json"), GSON.toJson(root));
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
						if (image != null) addSprite(choices, release.label(), target, mapLayers(archive, target, image), modern);
					}
					choices.entrySet().removeIf(entry -> entry.getValue().equals(previous.put(entry.getKey(), entry.getValue())));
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
		for (var element : catalog.getAsJsonArray("variants")) {
			JsonObject variant = element.getAsJsonObject();
			String id = variant.get("id").getAsString();
			if (id.equals("map_item_je1_be1_png")) {
				// The Beta item already contained markings. Empty maps arrived later.
				variant.add("targets", GSON.toJsonTree(List.of("minecraft:textures/item/filled_map.png")));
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
				String hash = fingerprint(image);
				for (var target : variant.getAsJsonArray("targets")) {
					variantIds.putIfAbsent(target.getAsString() + hash, id);
				}
			}
		}
		SpawnEggHistory.fillJavaVersions(variants);
		if (catalog.has("soundVariants")) {
			addDoorEvents(catalog.getAsJsonArray("soundVariants"));
		}
		return catalog;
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
	static void addDoorEvents(JsonArray sounds) {
		var existing = new HashSet<String>();
		for (var element : sounds) {
			var sound = element.getAsJsonObject();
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
			if (mapping == null || !mapping.versionHint().contains(" – ")) continue;
			original.addProperty("vanillaSoundPath", mapping.vanillaSoundPath());
			dateSound(original, mapping.versionHint());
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
					String stem = switch (path) {
						case "item/map" -> "emptyMap";
						case "item/filled_map" -> "map";
						case "block/water_still" -> "water";
						case "block/furnace_front_on" -> "furnace_front_lit";
						case "block/furnace_front", "block/fire_0", "block/fire_1" -> path.substring(6);
						default -> name;
					};
					image = read(archive, "textures/" + (block ? "blocks/" : "items/") + stem + ".png");
				} else {
					image = read(archive, ROOT + (block ? "blocks/" : "items/") + name + ".png");
				}
			}
			if (image != null) {
				addSprite(choices, release.label(), target, mapLayers(archive, target, image), modern);
			}
		}
		maps(choices, release, archive);
		String mob = blocks != null ? "mob/" : ROOT + "entity/";
		for (String part : List.of("sheep", "sheep_fur")) {
			var image = read(archive, mob + (blocks != null ? "" : "sheep/") + part + ".png");
			if (image != null) add(choices, release, "entity/sheep/" + part.replace("_fur", "_wool"), image);
		}
		var zombie = read(archive, mob + "zombie_villager/zombie_villager.png");
		if (zombie == null) zombie = read(archive, mob + (blocks != null ? "" : "zombie/") + "zombie_villager.png");
		if (zombie != null) add(choices, release, "entity/zombie_villager/zombie_villager", zombie);

		for (var robe : new TreeMap<>(ROBES).entrySet()) {
			BufferedImage image = read(archive, (blocks != null ? "mob/" : ROOT + "entity/") + "villager/" + robe.getKey() + ".png");
			if (image != null) {
				for (String target : robe.getValue()) {
					add(choices, release, "entity/villager/" + target, image);
				}
			}
		}
		return choices;
	}

	private static final String PANORAMA = "gui/title/background/panorama_";

	private void panorama(Map<String, String> choices, Release release, int face, BufferedImage image) throws Exception {
		if (image == null || image.getWidth() < 2 || image.getWidth() != image.getHeight()) {
			throw new IOException("Invalid panorama face " + face + " for " + release.label());
		}
		add(choices, release, PANORAMA + face, image);
	}

	private void menu(Map<String, String> choices, Release release, ZipFile archive) throws Exception {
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
