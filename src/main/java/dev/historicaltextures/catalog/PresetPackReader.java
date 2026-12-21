package dev.historicaltextures.catalog;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

public final class PresetPackReader {
	private static final String ROOT = "assets/minecraft/textures/";
	private static final String TARGET_ROOT = "minecraft:textures/";
	private static final int IMAGE_LIMIT = 16 * 1024 * 1024;
	private static final int METADATA_LIMIT = 16 * 1024;
	private record Match(String id, String release, int hood) {}
	private record Matches(List<Match> candidates, int size) {}
	private PresetPackReader() {}
	@FunctionalInterface
	public interface SpecialTextures {
		Optional<Reference> find(String target, Map<String,String> matchedChoices, boolean hideVillagerHood) throws IOException;
		default List<Reference> candidates(String target, Map<String,String> matchedChoices, boolean hideVillagerHood) throws IOException {
			return find(target,matchedChoices,hideVillagerHood).stream().toList();
		}
	}
	public record Reference(String variantId, byte[] png, byte[] metadata) {}
	public record Result(Map<String,String> textureChoices, boolean hideVillagerHood, int skipped) {
		public Result { textureChoices = Map.copyOf(textureChoices); }
	}
	public static Result read(Path pack, HistoricalCatalog catalog) throws IOException {
		return read(pack,catalog,(target,choices,hide)->Optional.empty());
	}
	public static Result read(Path pack, HistoricalCatalog catalog, SpecialTextures specials) throws IOException {
		Objects.requireNonNull(catalog);
		Objects.requireNonNull(specials);
		Map<String,String> choices = new TreeMap<>();
		Map<String,Matches> matches = new TreeMap<>();
		List<String> deferred = new ArrayList<>();
		Set<String> supported = new HashSet<>();
		for (String target : LocalTextureArchive.index("modern-targets.txt")) supported.add(TARGET_ROOT + target + ".png");
		for (var baby : LegacyBabies.entries()) supported.add(baby.babyTexture());
		int skipped = 0;
		try (var source = new LocalTextureSource(pack)) {
			source.validatePack();
			for (String name : source.names()) {
				if (!name.endsWith(".png") || !name.matches("assets/[^/]+/textures/.*\\.png")) continue;
				if (!name.startsWith(ROOT)) {
					skipped++;
					continue;
				}
				String target = TARGET_ROOT + name.substring(ROOT.length());
				if (LegacyBabies.forBabyTexture(target).isPresent() || target.startsWith(TARGET_ROOT + "entity/villager/type/")
						|| target.startsWith(TARGET_ROOT + "entity/zombie_villager/") && !target.endsWith("/zombie_villager.png")
						|| target.equals(TARGET_ROOT + "entity/sheep/sheep_wool_undercoat.png")) {
					deferred.add(name);
					continue;
				}
				Matches found = match(source,name,target,catalog,specials,supported,choices,true);
				if (found.candidates().isEmpty()) skipped++;
				else matches.put(target,found);
			}
			int hood = 3;
			for (var entry : matches.entrySet()) if (hoodTarget(entry.getKey())) {
				int allowed = 0;
				for (Match candidate : entry.getValue().candidates()) allowed |= candidate.hood();
				hood &= allowed;
			}
			boolean hide = hood != 1;
			for (var entry : matches.entrySet()) {
				if (panorama(entry.getKey())) continue;
				Match selected = null;
				for (Match candidate : entry.getValue().candidates()) {
					if (!hoodTarget(entry.getKey()) || (candidate.hood() & (hide ? 2 : 1) & hood) != 0) { selected = candidate; break; }
				}
				if (selected == null) skipped++;
				else choices.put(entry.getKey(),selected.id());
			}
			skipped += panoramas(matches,choices,catalog);
			for (String name : deferred) {
				String target = TARGET_ROOT + name.substring(ROOT.length());
				// Older exports also blanked the biome layer on modern villagers with a hidden hood.
				String relative = "textures/" + name.substring(ROOT.length());
				if (LegacyTextureFixes.layersToBlank(choices, catalog).contains(relative)
						|| hide && LegacyTextureFixes.villagerTypeTexturesToBlank(choices).contains(relative)) {
					try {
						byte[] bytes = source.bytes(name,IMAGE_LIMIT);
						BufferedImage image = LocalTextureArchive.image(bytes);
						if (image.getWidth() == 64 && image.getHeight() == 64 && transparent(image) && !source.contains(name + ".mcmeta")) continue;
					} catch (LocalTextureArchive.ArchiveReadException exception) { throw exception; }
					catch (IOException | RuntimeException ignored) {}
				}
				Matches found = match(source,name,target,catalog,specials,supported,choices,hide);
				if (found.candidates().isEmpty()) skipped++;
				else choices.put(target,found.candidates().getFirst().id());
			}
			return new Result(choices,hide,skipped);
		} catch (java.io.UncheckedIOException exception) { throw exception.getCause(); }
	}

	private static Matches match(LocalTextureSource source, String name, String target, HistoricalCatalog catalog,
			SpecialTextures specials, Set<String> supported, Map<String,String> choices, boolean hide) throws IOException {
		byte[] png;
		byte[] metadata;
		try {
			png = source.bytes(name,IMAGE_LIMIT);
			metadata = source.contains(name + ".mcmeta") ? source.bytes(name + ".mcmeta",METADATA_LIMIT) : null;
		} catch (LocalTextureArchive.ArchiveReadException exception) { throw exception; }
		catch (IOException exception) { return new Matches(List.of(),0); }
		BufferedImage input;
		JsonElement inputMetadata;
		try {
			input = LocalTextureArchive.image(png);
			inputMetadata = metadata(metadata,input,target,true);
		} catch (IOException | RuntimeException exception) { return new Matches(List.of(),0); }
		List<Match> result = new ArrayList<>();
		for (TextureVariant candidate : catalog.textureVariantsForTarget(target).stream().sorted(Comparator.comparing(TextureVariant::id)).toList()) {
			try {
				byte[] reference = asset(catalog,candidate.assetPath(),IMAGE_LIMIT);
				if (reference == null) continue;
				String relative = target.substring("minecraft:".length());
				String override = LegacyModels.filesFor(target,candidate.id()).get(relative);
				byte[] sidecar;
				try (var stream = catalog.openMetadata(candidate)) {
					sidecar = stream == null ? null : bounded(stream, METADATA_LIMIT);
				}
				int settings = compare(input,inputMetadata,reference,sidecar,target);
				// Accept both an original sheet from an older export and its repaired layout.
				if (settings == 0 && override != null) try (var stream = LegacyModels.open(override)) {
					if (stream != null) settings = compare(input,inputMetadata,bounded(stream,IMAGE_LIMIT),sidecar,target);
				}
				if (settings != 0) result.add(new Match(candidate.id(),candidate.introducedIn(),settings));
			} catch (IOException | RuntimeException ignored) {}
		}
		// A dated baby skin can have exactly the same pixels as Current. Preserve
		// the resolver's legacy/current priority, with dated art as a fallback.
		var babyEntry = LegacyBabies.forBabyTexture(target);
		boolean baby = babyEntry.isPresent();
		if (baby || result.isEmpty() && (supported.contains(target) || !catalog.textureVariantsForTarget(target).isEmpty())) {
			List<Match> specialMatches = new ArrayList<>();
			for (boolean setting : hoodTarget(target) ? List.of(false,true) : List.of(hide)) {
				List<Reference> references;
				try { references = specials.candidates(target,Map.copyOf(choices),setting); }
				catch (IOException | RuntimeException exception) { continue; }
				for (Reference reference : references) {
					if (HistoricalCatalog.CURRENT_VARIANT_ID.equals(reference.variantId())
							|| LegacyBabies.VARIANT_ID.equals(reference.variantId()) && baby) {
						try {
							if (reference.png() != null && reference.png().length <= IMAGE_LIMIT && (reference.metadata() == null || reference.metadata().length <= METADATA_LIMIT)) {
								BufferedImage image = LocalTextureArchive.image(reference.png());
								if (equal(input,image) && Objects.equals(inputMetadata,metadata(reference.metadata(),image,target,HistoricalCatalog.CURRENT_VARIANT_ID.equals(reference.variantId())))) {
									specialMatches.add(new Match(reference.variantId(),reference.variantId(),hoodTarget(target) ? setting ? 2 : 1 : 3));
								}
							}
						} catch (IOException | RuntimeException ignored) {}
					}
				}
			}
			result.addAll(0, specialMatches);
		}
		// Before the horse layout repair, a legacy foal was exported with its adult's raw sheet.
		if (baby && target.startsWith(TARGET_ROOT + "entity/horse/") && input.getWidth() == 128 && inputMetadata == null) {
			String adult = babyEntry.orElseThrow().adultTexture();
			var variant = catalog.textureVariant(choices.get(adult)).orElse(null);
			if (variant != null && LegacyModels.filesFor(adult,variant.id()).containsKey(adult.substring("minecraft:".length()))) {
				byte[] raw = asset(catalog,variant.assetPath(),IMAGE_LIMIT);
				if (raw != null && equal(input,LocalTextureArchive.image(raw))) {
					result.addFirst(new Match(LegacyBabies.VARIANT_ID,LegacyBabies.VARIANT_ID,3));
				}
			}
		}
		return new Matches(List.copyOf(result),input.getWidth() == input.getHeight() && input.getWidth() >= 2 && !transparent(input) ? input.getWidth() : 0);
	}

	private static byte[] asset(HistoricalCatalog catalog, String path, int limit) throws IOException {
		try (var stream = catalog.openAsset(path)) { return stream == null ? null : bounded(stream,limit); }
	}
	private static byte[] bounded(InputStream input, int limit) throws IOException {
		byte[] result = input.readNBytes(limit + 1);
		if (result.length > limit) throw new IOException("Reference size limit");
		return result;
	}

	private static int compare(BufferedImage input, JsonElement inputMetadata, byte[] png, byte[] sidecar, String target) throws IOException {
		BufferedImage reference = LocalTextureArchive.image(png);
		JsonElement trustedMetadata = metadata(sidecar,reference,target);
		int result = 0;
		if (Objects.equals(inputMetadata,trustedMetadata) && equal(input,reference)) result = hoodTarget(target) ? 1 : 3;
		int width = reference.getWidth(), height = reference.getHeight();
		if (LegacyTextureFixes.isCakeSideTarget(target.substring("minecraft:".length()))) {
			int[] pixels = reference.getRGB(0,0,width,height,null,0,width);
			LegacyTextureFixes.shiftTopHalfDown(pixels,width,height);
			reference.setRGB(0,0,width,height,pixels,0,width);
			if (Objects.equals(inputMetadata,trustedMetadata) && equal(input,reference)) result = 3;
		}
		if (hoodTarget(target)) {
			if (width == 64 && height == 64) {
				for (int y=0;y<64;y++) for (int x=0;x<64;x++) if (x>=32 && y<18 || x>=30 && y>=47) reference.setRGB(x,y,0);
			}
			if (target.startsWith(TARGET_ROOT + "entity/villager/profession/")) trustedMetadata = JsonParser.parseString("{\"villager\":{\"hat\":\"full\"}}");
			if (Objects.equals(inputMetadata,trustedMetadata) && equal(input,reference)) result |= 2;
		}
		return result;
	}

	private static JsonElement metadata(byte[] bytes, BufferedImage image, String target) throws IOException {
		return metadata(bytes,image,target,false);
	}
	private static JsonElement metadata(byte[] bytes, BufferedImage image, String target, boolean authoritative) throws IOException {
		if (bytes == null) return null;
		String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
		var reader = new JsonReader(new StringReader(text));
		reader.setStrictness(Strictness.STRICT);
		LocalTextureArchive.validateJson(reader,0);
		if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing metadata");
		JsonElement parsed = JsonParser.parseString(text);
		if (!parsed.isJsonObject()) throw new IOException("Invalid metadata object");
		var root = parsed.getAsJsonObject();
		if (root.keySet().equals(Set.of("animation"))) LocalTextureArchive.animation(bytes,image.getWidth(),image.getHeight(),!target.contains("textures/entity/"));
		else if (root.keySet().equals(Set.of("gui")) && target.startsWith(TARGET_ROOT + "gui/")) LocalTextureArchive.guiMetadata(bytes);
		else if (!target.startsWith(TARGET_ROOT + "entity/villager/profession/") || !parsed.equals(JsonParser.parseString("{\"villager\":{\"hat\":\"full\"}}"))) {
			if (!authoritative || root.has("animation") || root.has("gui")) throw new IOException("Incompatible texture metadata");
		}
		return parsed;
	}

	private static boolean equal(BufferedImage left, BufferedImage right) {
		if (left.getWidth() != right.getWidth() || left.getHeight() != right.getHeight()) return false;
		for (int y=0;y<left.getHeight();y++) for (int x=0;x<left.getWidth();x++) {
			int a=left.getRGB(x,y), b=right.getRGB(x,y);
			if ((a>>>24) == 0) a=0;
			if ((b>>>24) == 0) b=0;
			if (a != b) return false;
		}
		return true;
	}
	private static boolean transparent(BufferedImage image) {
		for (int y=0;y<image.getHeight();y++) for (int x=0;x<image.getWidth();x++) if ((image.getRGB(x,y)>>>24) != 0) return false;
		return true;
	}
	private static boolean hoodTarget(String target) {
		return target.equals(TARGET_ROOT + "entity/villager/villager.png") || target.startsWith(TARGET_ROOT + "entity/villager/profession/");
	}
	private static boolean panorama(String target) { return target.matches("minecraft:textures/gui/title/background/panorama_[0-5]\\.png"); }
	private static int panoramas(Map<String,Matches> matches, Map<String,String> choices, HistoricalCatalog catalog) {
		var faces = matches.entrySet().stream().filter(entry->panorama(entry.getKey())).toList();
		if (faces.isEmpty()) return 0;
		int size = faces.getFirst().getValue().size();
		if (faces.size() != 6 || size == 0 || faces.stream().anyMatch(face->face.getValue().size() != size)) return faces.size();
		for (String version : new TreeSet<>(catalog.releaseChoices().keySet())) {
			Map<String,String> release = catalog.releaseChoices().get(version);
			if (faces.stream().allMatch(face->face.getValue().candidates().stream().anyMatch(candidate->candidate.id().equals(release.get(face.getKey()))))) {
				for (var face : faces) choices.put(face.getKey(),release.get(face.getKey()));
				return 0;
			}
		}
		Set<String> releases = new TreeSet<>();
		for (Match candidate : faces.getFirst().getValue().candidates()) releases.add(candidate.release());
		for (var face : faces) releases.removeIf(release->face.getValue().candidates().stream().noneMatch(candidate->Objects.equals(candidate.release(),release)));
		String release = releases.isEmpty() ? null : releases.iterator().next();
		for (var face : faces) choices.put(face.getKey(),face.getValue().candidates().stream()
				.filter(candidate->release == null || Objects.equals(candidate.release(),release)).findFirst().orElseThrow().id());
		return 0;
	}
}
