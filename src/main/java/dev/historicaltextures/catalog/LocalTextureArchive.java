package dev.historicaltextures.catalog;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class LocalTextureArchive {
	private static final String ROOT = "assets/minecraft/textures/";
	private static final int IMAGE_LIMIT = 16 * 1024 * 1024;
	private static final int METADATA_LIMIT = 16 * 1024;
	private static final Set<String> ALPHA_TILES = Set.of(
			"block/stone", "block/grass_block_top", "block/grass_block_side", "block/dirt", "block/cobblestone",
			"block/oak_planks", "block/oak_log", "block/oak_log_top", "block/oak_leaves", "block/oak_sapling",
			"block/bedrock", "block/sand", "block/gravel", "block/gold_ore", "block/iron_ore", "block/coal_ore",
			"block/diamond_ore", "block/redstone_ore", "block/gold_block", "block/iron_block", "block/diamond_block",
			"block/bricks", "block/bookshelf", "block/obsidian", "block/mossy_cobblestone", "block/glass",
			"block/white_wool", "block/dandelion", "block/poppy", "block/brown_mushroom", "block/red_mushroom",
			"block/torch", "block/ladder", "block/snow", "block/ice", "block/clay", "block/cactus_top",
			"block/cactus_side", "block/cactus_bottom", "block/sugar_cane", "block/netherrack", "block/soul_sand",
			"block/glowstone", "block/tnt_top", "block/tnt_side", "block/tnt_bottom", "item/apple",
			"item/arrow", "item/coal", "item/diamond", "item/iron_ingot", "item/gold_ingot", "item/stick",
			"item/bowl", "item/bread", "item/wheat", "item/string", "item/feather", "item/flint");
	private static final Map<String, String> RENAMES = Map.ofEntries(
			Map.entry("block/grass", "block/short_grass"), Map.entry("block/grass_path_top", "block/dirt_path_top"),
			Map.entry("block/grass_path_side", "block/dirt_path_side"), Map.entry("block/stone_slab_top", "block/smooth_stone"),
			Map.entry("block/stone_slab_side", "block/smooth_stone_slab_side"), Map.entry("block/quartz_pillar", "block/quartz_pillar_side"),
			Map.entry("block/purpur_pillar", "block/purpur_pillar_side"), Map.entry("item/sign", "item/oak_sign"),
			Map.entry("item/scute", "item/turtle_scute"), Map.entry("item/cactus_green", "item/green_dye"),
			Map.entry("item/rose_red", "item/red_dye"), Map.entry("item/dandelion_yellow", "item/yellow_dye"));
	private static final Map<String, String> MOBS = Map.of("creeper", "creeper/creeper", "spider", "spider/spider",
			"cavespider", "spider/cave_spider", "ghast", "ghast/ghast", "ghast_fire", "ghast/ghast_shooting",
			"slime", "slime/slime", "silverfish", "silverfish");
	private final Set<String> targets;
	private final Map<String, List<String>> aliases = new HashMap<>();
	private final Map<String, Legacy> legacy = new TreeMap<>();
	private static final Map<String, String> CLASSIC_FLOORS = Map.ofEntries(
			Map.entry("block/stone", "0.0.12a"), Map.entry("block/dirt", "0.0.12a"),
			Map.entry("block/grass_block_top", "0.0.12a"), Map.entry("block/grass_block_side", "0.0.12a"),
			Map.entry("block/bedrock", "0.0.12a"), Map.entry("block/cobblestone", "0.0.14a"),
			Map.entry("block/oak_planks", "0.0.14a"), Map.entry("block/oak_log", "0.0.14a"),
			Map.entry("block/oak_log_top", "0.0.14a"), Map.entry("block/gravel", "0.0.14a"),
			Map.entry("block/sand", "0.0.14a"), Map.entry("block/coal_ore", "0.0.14a"),
			Map.entry("block/iron_ore", "0.0.14a"), Map.entry("block/gold_ore", "0.0.14a"),
			Map.entry("block/glass", "0.0.19a"), Map.entry("block/obsidian", "0.28"));

	private record Legacy(int tile, long floor) {}
	private record Candidate(String path, int priority, Legacy atlas) {}
	private record Texture(byte[] png, byte[] metadata) {}
	static final class ArchiveReadException extends IOException {
		ArchiveReadException(String message, IOException cause) { super(message, cause); }
	}

	LocalTextureArchive(List<String> targets, List<String> mappings) throws IOException {
		this.targets = new HashSet<>();
		for (String target : targets) {
			if (!target.matches("(?:block|item|entity|gui|map)/[a-z0-9_/-]+") || !safe(target) || !this.targets.add(target)) {
				throw new IOException("Invalid modern target: " + target);
			}
		}
		for (String line : mappings) {
			String[] fields = line.split(" ");
			if (fields.length < 2 || fields.length > 4) throw new IOException("Invalid legacy mapping: " + line);
			String path = fields[0];
			String target = RENAMES.getOrDefault(path, path);
			if (!this.targets.contains(target)) continue;
			try {
				int tile = fields.length > 2 ? Integer.parseInt(fields[2]) : -1;
				long floor = HistoricalVersion.orderOf(fields.length > 3 ? fields[3]
						: CLASSIC_FLOORS.getOrDefault(target, ALPHA_TILES.contains(target) ? "a1.2.6" : "1.4.7"));
				if (tile < -1 || tile > 255 || floor < 0) throw new IllegalArgumentException();
				legacy.put(target, new Legacy(tile, floor));
			} catch (IllegalArgumentException exception) {
				throw new IOException("Invalid legacy mapping: " + line, exception);
			}
			String folder = path.startsWith("block/") ? "blocks/" : "items/";
			alias(ROOT + path + ".png", target);
			alias(ROOT + folder + fields[1] + ".png", target);
			alias("textures/" + folder + fields[1] + ".png", target);
		}
		for (var entry : RENAMES.entrySet()) {
			alias(ROOT + entry.getKey() + ".png", entry.getValue());
			String plural = entry.getKey().replaceFirst("^block/", "blocks/").replaceFirst("^item/", "items/");
			alias(ROOT + plural + ".png", entry.getValue());
			alias("textures/" + plural + ".png", entry.getValue());
		}
		for (String target : this.targets) {
			alias("textures/" + target + ".png", target);
			if (target.startsWith("gui/")) alias(target + ".png", target);
			if (target.startsWith("block/") || target.startsWith("item/")) {
				String plural = target.replaceFirst("^block/", "blocks/").replaceFirst("^item/", "items/");
				alias(ROOT + plural + ".png", target);
				alias("textures/" + plural + ".png", target);
			}
		}
		for (int i = 0; i < 6; i++) {
			alias("title/bg/panorama" + i + ".png", "gui/title/background/panorama_" + i);
			alias("textures/environment/panorama_" + i + ".png", "gui/title/background/panorama_" + i);
		}
		alias("misc/mapbg.png", "map/map_background");
		alias("misc/mapbg.png", "map/map_background_checkerboard");
		alias(ROOT + "map/map_background.png", "map/map_background_checkerboard");
		alias("misc/mapicons.png", "map/decorations/player");
		alias(ROOT + "map/map_icons.png", "map/decorations/player");
		alias("title/mclogo.png", "gui/title/minecraft");
		for (String name : List.of("minecraft", "minceraft", "edition")) alias("title/" + name + ".png", "gui/title/" + name);
		for (String sheet : List.of("gui/gui.png", ROOT + "gui/widgets.png", "textures/gui/widgets.png", "gui/widgets.png")) {
			for (String state : List.of("", "_disabled", "_highlighted")) alias(sheet, "gui/sprites/widget/button" + state);
		}
		for (var entry : MOBS.entrySet()) alias("mob/" + entry.getKey() + ".png", "entity/" + entry.getValue());
	}

	private void alias(String path, String target) {
		if (targets.contains(target)) {
			var values = aliases.computeIfAbsent(path, ignored -> new ArrayList<>());
			if (!values.contains(target)) values.add(target);
		}
	}

	public static LocalTextureArchive bundled() throws IOException {
		return new LocalTextureArchive(index("modern-targets.txt"), index("legacy-paths.txt"));
	}

	static List<String> index(String name) throws IOException {
		try (var input = LocalTextureArchive.class.getResourceAsStream("/assets/historical_textures/catalog/" + name)) {
			if (input == null) throw new IOException("Missing bundled texture index: " + name);
			return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.isBlank()).toList();
		}
	}

	public Report read(Path file, HistoricalVersion version, Sink sink) throws IOException {
		int unmatched = 0;
		int incompatible = 0;
		int matched = 0;
		try (var zip = new LocalTextureSource(file)) {
			Map<String, List<Candidate>> candidates = new TreeMap<>();
			Map<String, BufferedImage> atlases = new HashMap<>();
			for (String name : zip.names()) {
				if (!name.endsWith(".png")) continue;
				if (!safe(name)) { unmatched++; continue; }
				String logical = logical(name);
				if (version.edition() == CatalogEdition.JE && (logical.equals("terrain.png") || logical.equals("gui/items.png"))) {
					for (var mapping : legacy.entrySet()) {
						if (mapping.getValue().tile() >= 0 && mapping.getKey().startsWith(logical.equals("terrain.png") ? "block/" : "item/")) {
							candidates.computeIfAbsent(mapping.getKey(), ignored -> new ArrayList<>()).add(new Candidate(name, 2, mapping.getValue()));
						}
					}
					continue;
				}
				String direct = logical.startsWith(ROOT) ? logical.substring(ROOT.length(), logical.length() - 4) : "";
				if (logical.startsWith("textures/")) direct = logical.substring("textures/".length(), logical.length() - 4);
				else if (logical.startsWith("gui/")) direct = logical.substring(0, logical.length() - 4);
				if (targets.contains(direct)) {
					candidates.computeIfAbsent(direct, ignored -> new ArrayList<>()).add(new Candidate(name, 0, null));
				} else if (!aliases.containsKey(logical)) { unmatched++; }
				for (String target : aliases.getOrDefault(logical, List.of())) {
					if (!target.equals(direct)) candidates.computeIfAbsent(target, ignored -> new ArrayList<>()).add(new Candidate(name, 1, null));
				}
			}
			Map<String, Texture> panoramas = new HashMap<>();
			for (var entry : candidates.entrySet()) {
				entry.getValue().sort(Comparator.comparingInt(Candidate::priority).thenComparing(Candidate::path));
				for (Candidate candidate : entry.getValue()) {
					Texture texture;
					try {
						texture = texture(zip, candidate, entry.getKey(), version, atlases);
					} catch (ArchiveReadException exception) {
						throw exception;
					} catch (IOException | RuntimeException exception) {
						incompatible++;
						continue;
					}
					if (panorama(entry.getKey())) panoramas.put(entry.getKey(), texture);
					else {
						sink.accept("minecraft:textures/" + entry.getKey() + ".png", texture.png(), texture.metadata());
						matched++;
					}
					break;
				}
			}
			if (panoramas.size() == 6) {
				int size = -1;
				boolean valid = true;
				for (Texture texture : panoramas.values()) {
					BufferedImage image = image(texture.png());
					if (size != -1 && size != image.getWidth()) valid = false;
					size = image.getWidth();
				}
				if (valid) for (var entry : panoramas.entrySet()) {
					sink.accept("minecraft:textures/" + entry.getKey() + ".png", entry.getValue().png(), entry.getValue().metadata());
					matched++;
				}
			}
		}
		return new Report(matched, unmatched, incompatible);
	}

	static boolean safe(String path) {
		return !path.startsWith("/") && !path.contains("\\") && !path.contains(":") && !path.contains("\u0000")
				&& java.util.Arrays.stream(path.split("/", -1)).noneMatch(part -> part.isEmpty() || part.equals(".") || part.equals(".."));
	}

	private static String logical(String path) {
		if (path.startsWith("Common/res/")) return path.substring("Common/res/".length());
		if (path.startsWith("res/")) return path.substring("res/".length());
		return path;
	}

	private static boolean panorama(String target) { return target.matches("gui/title/background/panorama_[0-5]"); }

	private static Texture texture(LocalTextureSource zip, Candidate candidate, String target, HistoricalVersion version, Map<String, BufferedImage> atlases) throws IOException {
		if (candidate.atlas() != null && version.order() < candidate.atlas().floor()) throw new IOException("Atlas tile predates mapping");
		BufferedImage image = atlases.get(candidate.path());
		byte[] png = null;
		if (image == null) {
			png = zip.bytes(candidate.path(), IMAGE_LIMIT);
			image = image(png);
			if (candidate.atlas() != null) atlases.put(candidate.path(), image);
		}
		if (candidate.atlas() != null) {
			if (image.getWidth() != 256 || image.getHeight() != 256 && image.getHeight() != 128) throw new IOException("Invalid atlas dimensions");
			int slot = candidate.atlas().tile();
			if (slot / 16 * 16 >= image.getHeight()) throw new IOException("Atlas slot unavailable");
			image = image.getSubimage(slot % 16 * 16, slot / 16 * 16, 16, 16);
			boolean empty = true;
			for (int pixel : image.getRGB(0, 0, 16, 16, null, 0, 16)) {
				if ((pixel >>> 24) != 0 && pixel != 0xff6b3f7f && pixel != 0xffd67fff && pixel != 0xff49a194) { empty = false; break; }
			}
			if (empty) throw new IOException("Empty atlas tile");
			var output = new ByteArrayOutputStream();
			ImageIO.write(image, "png", output);
			return new Texture(output.toByteArray(), null);
		}
		if (target.equals("item/filled_map")) {
			String markings = candidate.path().replace(".png", "_markings.png");
			if (zip.contains(markings)) {
				image = LegacyArt.filledMap(image, image(zip.bytes(markings, IMAGE_LIMIT)));
				png = encode(image);
			}
		}
		if (target.equals("map/decorations/player") && candidate.priority() > 0) {
			if (image.getWidth() != image.getHeight() || image.getWidth() != 32 && image.getWidth() != 128)
				throw new IOException("Unknown map icon sheet");
			return new Texture(encode(image.getSubimage(0, 0, 8, 8)), null);
		}
		String sidecar = candidate.path() + ".mcmeta";
		byte[] metadata = zip.contains(sidecar) ? zip.bytes(sidecar, METADATA_LIMIT) : null;
		if (target.startsWith("gui/")) return gui(image, png, metadata, logical(candidate.path()), target);
		if (metadata != null) animation(metadata, image.getWidth(), image.getHeight(), !target.startsWith("entity/"));
		else if (!target.startsWith("entity/") && image.getWidth() != image.getHeight()) throw new IOException("Missing animation metadata");
		if (target.startsWith("entity/")) entity(target, image, version);
		return new Texture(png, metadata);
	}

	static byte[] bytes(ZipFile zip, ZipEntry entry, int limit) throws IOException {
		if (entry == null || entry.getSize() < 0 || entry.getSize() > limit) throw new IOException("Invalid entry size");
		try (var input = zip.getInputStream(entry)) {
			byte[] bytes = input.readNBytes(limit + 1);
			if (bytes.length > limit || bytes.length != entry.getSize()) throw new ArchiveReadException("Corrupt ZIP entry size: " + entry.getName(), null);
			var crc = new CRC32();
			crc.update(bytes);
			if (crc.getValue() != entry.getCrc()) throw new ArchiveReadException("Corrupt ZIP entry CRC: " + entry.getName(), null);
			return bytes;
		} catch (IOException exception) {
			throw new ArchiveReadException("Cannot read ZIP entry: " + entry.getName(), exception);
		}
	}

	private static Texture gui(BufferedImage image, byte[] png, byte[] metadata, String path, String target) throws IOException {
		if (metadata != null) guiMetadata(metadata);
		if (target.startsWith("gui/sprites/widget/button") && Set.of("gui/gui.png", ROOT + "gui/widgets.png", "textures/gui/widgets.png", "gui/widgets.png").contains(path)) {
			int scale = image.getWidth() / 256;
			if (scale < 1 || image.getWidth() != 256 * scale || image.getHeight() != 256 * scale) throw new IOException("Unknown widget sheet");
			int y = target.endsWith("_disabled") ? 46 : target.endsWith("_highlighted") ? 86 : 66;
			image = image.getSubimage(0, y * scale, 200 * scale, 20 * scale);
			png = encode(image);
		}
		if (panorama(target) && (image.getWidth() < 2 || image.getWidth() != image.getHeight())) throw new IOException("Invalid panorama face");
		if (Set.of("gui/title/minecraft", "gui/title/minceraft").contains(target)) {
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
				png = encode(image);
			} else if (image.getHeight() != 64 * scale) throw new IOException("Unknown logo layout");
		}
		int width = 0, height = 0, border = 0;
		boolean stretch = false;
		if (target.matches("gui/sprites/widget/button(?:_disabled|_highlighted)?")) { width = 200; height = 20; border = 3; }
		if (target.equals("gui/sprites/tooltip/background")) { width = 100; height = 100; border = 9; }
		if (target.equals("gui/sprites/tooltip/frame")) { width = 100; height = 100; border = 10; stretch = true; }
		if (target.matches("gui/sprites/container/slot_highlight_(?:front|back)")) { width = 24; height = 24; border = 4; }
		if (width > 0) {
			int scale = image.getWidth() / width;
			if (scale < 1 || image.getWidth() != width * scale || image.getHeight() != height * scale) throw new IOException("Incompatible GUI dimensions");
			metadata = ("{\"gui\":{\"scaling\":{\"type\":\"nine_slice\",\"width\":" + width + ",\"height\":" + height + ",\"border\":" + border + ",\"stretch_inner\":" + stretch + "}}}").getBytes(StandardCharsets.UTF_8);
		}
		return new Texture(png, metadata);
	}

	private static byte[] encode(BufferedImage image) throws IOException {
		var output = new ByteArrayOutputStream();
		ImageIO.write(image, "png", output);
		return output.toByteArray();
	}

	static void guiMetadata(byte[] bytes) throws IOException {
		try {
			String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
			var reader = new JsonReader(new StringReader(text));
			reader.setStrictness(Strictness.STRICT);
			validateJson(reader, 0);
			if (reader.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT) throw new IOException("Trailing GUI metadata");
			var root = JsonParser.parseString(text).getAsJsonObject();
			if (!root.keySet().equals(Set.of("gui"))) throw new IOException("Unsafe GUI metadata");
			var gui = root.getAsJsonObject("gui");
			if (!gui.keySet().equals(Set.of("scaling"))) throw new IOException("Unsafe GUI fields");
			var scaling = gui.getAsJsonObject("scaling");
			String type = scaling.get("type").getAsString();
			Set<String> keys = switch (type) {
				case "stretch" -> Set.of("type");
				case "tile" -> Set.of("type", "width", "height");
				case "nine_slice" -> Set.of("type", "width", "height", "border", "stretch_inner");
				default -> throw new IOException("Unknown GUI scaling");
			};
			if (!keys.containsAll(scaling.keySet())) throw new IOException("Unsafe scaling fields");
			if (!type.equals("stretch")) {
				int width = integer(scaling.get("width"), 1, 4096);
				int height = integer(scaling.get("height"), 1, 4096);
				if (type.equals("nine_slice")) {
					var border = scaling.get("border");
					if (border.isJsonObject()) {
						var sides = border.getAsJsonObject();
						if (!sides.keySet().equals(Set.of("left", "right", "top", "bottom"))) throw new IOException("Invalid borders");
						int left = integer(sides.get("left"),0,width), right = integer(sides.get("right"),0,width);
						int top = integer(sides.get("top"),0,height), bottom = integer(sides.get("bottom"),0,height);
						if (left + right >= width || top + bottom >= height) throw new IOException("Overlapping borders");
					} else integer(border, 0, (Math.min(width, height) - 1) / 2);
					if (scaling.has("stretch_inner") && (!scaling.get("stretch_inner").isJsonPrimitive() || !scaling.getAsJsonPrimitive("stretch_inner").isBoolean())) throw new IOException("Invalid inner stretch");
				}
			}
		} catch (RuntimeException exception) { throw new IOException("Malformed GUI metadata", exception); }
	}

	static BufferedImage image(byte[] png) throws IOException {
		try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
			var readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) throw new IOException("Invalid PNG");
			var reader = readers.next();
			try {
				if (!reader.getFormatName().equalsIgnoreCase("png")) throw new IOException("Not PNG");
				reader.setInput(input, true, true);
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				if (width < 1 || height < 1 || width > 4096 || height > 4096 || (long) width * height > 4_194_304) throw new IOException("Invalid image dimensions");
				return reader.read(0);
			} finally { reader.dispose(); }
		}
	}

	private static void entity(String target, BufferedImage image, HistoricalVersion version) throws IOException {
		int width = image.getWidth();
		int height = image.getHeight();
		if ((target.contains("/zombie/") || target.contains("/zombie_villager/")) && width != height) throw new IOException("Legacy zombie layout");
		if (target.startsWith("entity/villager/") && version.order() < HistoricalVersion.orderOf("1.14")
				|| target.startsWith("entity/horse/") && version.order() < HistoricalVersion.orderOf("1.13")
				|| target.startsWith("entity/chest/") && version.order() < HistoricalVersion.orderOf("1.15")) throw new IOException("Incompatible legacy entity layout");
		if (target.equals("entity/creeper/creeper") && (width % 64 != 0 || height * 2 != width)) throw new IOException("Invalid creeper layout");
		if (MOBS.containsValue(target.substring("entity/".length())) && (width % 64 != 0 || height * 2 != width)) throw new IOException("Invalid legacy mob dimensions");
	}

	static void animation(byte[] bytes, int width, int height, boolean square) throws IOException {
		try {
			String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
			var reader = new JsonReader(new StringReader(text));
			reader.setStrictness(Strictness.STRICT);
			validateJson(reader, 0);
			if (reader.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT) throw new IOException("Trailing metadata");
			JsonObject root = JsonParser.parseString(text).getAsJsonObject();
			if (root.size() != 1 || !root.has("animation")) throw new IOException("Unsafe metadata");
			JsonObject animation = root.getAsJsonObject("animation");
			for (String key : animation.keySet()) if (!Set.of("width", "height", "frametime", "frames", "interpolate").contains(key)) throw new IOException("Unknown animation field");
			int frameWidth = animation.has("width") ? integer(animation.get("width"), 1, width) : animation.has("height") ? width : Math.min(width, height);
			int frameHeight = animation.has("height") ? integer(animation.get("height"), 1, height) : animation.has("width") ? height : Math.min(width, height);
			if (width % frameWidth != 0 || height % frameHeight != 0 || square && frameWidth != frameHeight) throw new IOException("Invalid frame dimensions");
			int count = width / frameWidth * (height / frameHeight);
			if (count > 4096) throw new IOException("Too many frames");
			if (animation.has("frametime")) integer(animation.get("frametime"), 1, Integer.MAX_VALUE);
			if (animation.has("interpolate") && (!animation.get("interpolate").isJsonPrimitive() || !animation.getAsJsonPrimitive("interpolate").isBoolean())) throw new IOException("Invalid interpolation");
			if (animation.has("frames")) {
				var frames = animation.getAsJsonArray("frames");
				if (frames.isEmpty() || frames.size() > 4096) throw new IOException("Invalid frames");
				for (var frame : frames) {
					if (frame.isJsonObject()) {
						var object = frame.getAsJsonObject();
						if (!object.has("index") || object.keySet().stream().anyMatch(key -> !key.equals("index") && !key.equals("time"))) throw new IOException("Invalid frame");
						integer(object.get("index"), 0, count - 1);
						if (object.has("time")) integer(object.get("time"), 1, Integer.MAX_VALUE);
					} else integer(frame, 0, count - 1);
				}
			}
		} catch (CharacterCodingException | RuntimeException exception) {
			throw new IOException("Malformed animation metadata", exception);
		}
	}

	static void validateJson(JsonReader reader, int depth) throws IOException {
		if (depth > 16) throw new IOException("Metadata nesting limit");
		switch (reader.peek()) {
			case BEGIN_OBJECT -> {
				reader.beginObject();
				Set<String> keys = new HashSet<>();
				while (reader.hasNext()) {
					if (!keys.add(reader.nextName())) throw new IOException("Duplicate metadata field");
					validateJson(reader, depth + 1);
				}
				reader.endObject();
			}
			case BEGIN_ARRAY -> {
				reader.beginArray();
				while (reader.hasNext()) validateJson(reader, depth + 1);
				reader.endArray();
			}
			case STRING, NUMBER -> reader.nextString();
			case BOOLEAN -> reader.nextBoolean();
			case NULL -> reader.nextNull();
			default -> throw new IOException("Invalid metadata token");
		}
	}

	private static int integer(JsonElement element, int min, int max) throws IOException {
		if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber() || !element.getAsString().matches("0|[1-9][0-9]*")) throw new IOException("Invalid animation integer");
		long value = Long.parseLong(element.getAsString());
		if (value < min || value > max) throw new IOException("Animation integer out of range");
		return (int) value;
	}

	public record Report(int matched, int unmatched, int incompatible) {}
	@FunctionalInterface
	public interface Sink { void accept(String target, byte[] png, byte[] metadata) throws IOException; }
}
