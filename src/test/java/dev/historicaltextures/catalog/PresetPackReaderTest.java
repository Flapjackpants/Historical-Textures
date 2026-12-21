package dev.historicaltextures.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.*;

import static org.junit.jupiter.api.Assertions.*;

class PresetPackReaderTest {
	@TempDir Path directory;
	private static final String ROOT = "assets/minecraft/textures/";
	private static final String STONE = "minecraft:textures/block/stone.png";
	private static final String DIRT = "minecraft:textures/block/dirt.png";

	@Test void importsRepairedEquineSkinsAndTheirPreviousExports() throws Exception {
		var catalog = HistoricalCatalog.get();
		var archived = catalog.releaseChoices().get("13w24a");
		var originals = new HashMap<String,byte[]>();
		var repaired = new HashMap<String,byte[]>();
		var expected = new TreeMap<String,String>();
		for (var entry : archived.entrySet()) {
			String target = entry.getKey();
			if (!target.startsWith("minecraft:textures/entity/horse/")) continue;
			String file = "assets/" + target.replace(':','/');
			String id = entry.getValue();
			String source = LegacyModels.filesFor(target,id).get(target.substring("minecraft:".length()));
			assertNotNull(source,target);
			try (var raw = catalog.openAsset(catalog.textureVariant(id).orElseThrow().assetPath());
					var mapped = LegacyModels.open(source)) {
				originals.put(file,raw.readAllBytes());
				repaired.put(file,mapped.readAllBytes());
			}
			assertEquals(128,image(originals.get(file)).getWidth());
			assertEquals(64,image(repaired.get(file)).getWidth());
			expected.put(target,id);
		}
		assertEquals(11,expected.size());
		assertEquals(expected,PresetPackReader.read(pack(repaired,false),catalog).textureChoices());
		String horse = "entity/horse/horse_white";
		originals.put(ROOT + horse + "_baby.png",originals.get(ROOT + horse + ".png"));
		expected.put("minecraft:textures/" + horse + "_baby.png",LegacyBabies.VARIANT_ID);
		assertEquals(expected,PresetPackReader.read(pack(originals,true),catalog).textureChoices());
	}

	@Test void recognizesPixelsAtTheirOwnTargetAndIgnoresCustomArt() throws Exception {
		byte[] known = png(16,16,0xff123456);
		var catalog = catalog(Map.of("block/stone.png",known,"block/dirt.png",known));
		var edited = image(known);
		edited.setRGB(0,0,0xff123457);
		var entries = new HashMap<String,byte[]>();
		entries.put(ROOT+"block/stone.png",encode(image(known),0));
		entries.put(ROOT+"block/dirt.png",encode(edited,1));
		entries.put("pack.png",known);
		entries.put("pack.mcmeta","{}".getBytes());
		entries.put("assets/minecraft/models/stone.json","{}".getBytes());
		var before = List.copyOf(catalog.textureVariants());
		for (boolean loose : List.of(false,true)) {
			var result = PresetPackReader.read(pack(entries,loose),catalog);
			assertEquals(Set.of(STONE),result.textureChoices().keySet());
			assertEquals(1,result.skipped());
			assertTrue(result.hideVillagerHood());
			assertThrows(UnsupportedOperationException.class,()->result.textureChoices().put(DIRT,"fake"));
		}
		assertEquals(before,catalog.textureVariants());
		var zero = PresetPackReader.read(pack(Map.of(ROOT+"block/dirt.png",encode(edited,1)),false),catalog);
		assertTrue(zero.textureChoices().isEmpty());
		assertEquals(1,zero.skipped());
	}

	@Test void wrongTargetsMalformedImagesNamespacesAndUnsupportedPathsAreSkipped() throws Exception {
		byte[] known = png(16,16,0xff123456);
		var catalog = catalog(Map.of("block/stone.png",known,"block/dirt.png",png(16,16,0xffabcdef)));
		var result = PresetPackReader.read(pack(Map.of(ROOT+"block/dirt.png",known,
				ROOT+"block/stone.png",new byte[]{1,2,3},"assets/foreign/textures/block/stone.png",known,
				ROOT+"block/nonexistent.png",known,ROOT+"block/stone.png.mcmeta","{}".getBytes()),false),catalog);
		assertTrue(result.textureChoices().isEmpty());
		assertEquals(4,result.skipped());
	}

	@Test void comparesStrictMetadataStructurally() throws Exception {
		byte[] known = png(16,32,0xff123456);
		String metadata = "{\"animation\":{\"frametime\":2,\"interpolate\":false}}";
		var catalog = catalog(Map.of("block/stone.png",known,"block/stone.png.mcmeta",metadata.getBytes()));
		String path = ROOT+"block/stone.png";
		var equivalent = PresetPackReader.read(pack(Map.of(path,known,path+".mcmeta",
				"{ \"animation\": {\"interpolate\":false, \"frametime\":2} }".getBytes()),false),catalog);
		assertEquals(1,equivalent.textureChoices().size());
		for (String invalid : List.of("{}","{\"animation\":{\"frametime\":3}}","{\"animation\":{},\"animation\":{}}",
				metadata+"{}","[".repeat(20)+"0"+"]".repeat(20),"{\"animation\":{\"frametime\":0}}")) {
			var result = PresetPackReader.read(pack(Map.of(path,known,path+".mcmeta",invalid.getBytes()),false),catalog);
			assertEquals(1,result.skipped(),invalid);
			assertTrue(result.textureChoices().isEmpty(),invalid);
		}
		assertTrue(PresetPackReader.read(pack(Map.of(path,known),false),catalog).textureChoices().isEmpty());
	}

	@Test void panoramaRequiresSixMatchedSquareFaces() throws Exception {
		var known = new HashMap<String,byte[]>();
		for(int i=0;i<6;i++) known.put("gui/title/background/panorama_"+i+".png",png(16,16,0xff123450+i));
		var catalog = catalog(known);
		var entries = new HashMap<String,byte[]>();
		known.forEach((key,value)->entries.put(ROOT+key,value));
		assertEquals(6,PresetPackReader.read(pack(entries,false),catalog).textureChoices().size());
		entries.put(ROOT+"gui/title/background/panorama_5.png",png(16,16,0xff998877));
		var result = PresetPackReader.read(pack(entries,false),catalog);
		assertTrue(result.textureChoices().isEmpty());
		assertEquals(6,result.skipped());
		entries.remove(ROOT+"gui/title/background/panorama_5.png");
		assertEquals(5,PresetPackReader.read(pack(entries,false),catalog).skipped());
	}

	@Test void verifiesSpecialBytesAndPermittedIdsAfterAdultChoices() throws Exception {
		byte[] known = png(16,16,0xff123456);
		var catalog = catalog(Map.of("block/stone.png",known));
		String baby = LegacyBabies.entries().getFirst().babyTexture();
		var result = PresetPackReader.read(pack(Map.of(ROOT+"block/stone.png",known,
				"assets/"+baby.replace(':','/'),known),false),catalog,(target,choices,hide)-> {
			assertThrows(UnsupportedOperationException.class,()->choices.put("fake","fake"));
			if (!target.equals(baby)) return Optional.empty();
			assertTrue(choices.containsKey(STONE));
			return Optional.of(new PresetPackReader.Reference(LegacyBabies.VARIANT_ID,known,null));
		});
		assertEquals(2,result.textureChoices().size());
		for(String id:List.of("foreign",HistoricalCatalog.CURRENT_VARIANT_ID)) {
			var rejected = PresetPackReader.read(pack(Map.of(ROOT+"block/dirt.png",known),false),catalog,
					(target,choices,hide)->Optional.of(new PresetPackReader.Reference(id,png(16,16,0xff000000),null)));
			assertTrue(rejected.textureChoices().isEmpty());
		}
	}

	@Test void matchesExportCakeAndHoodWithoutErasingInputChanges() throws Exception {
		var cake = image(png(16,16,0));
		for(int y=0;y<8;y++)for(int x=0;x<16;x++)cake.setRGB(x,y,0xff123456);
		byte[] villager = png(64,64,0xffabcdef);
		var catalog = catalog(Map.of("block/cake_side.png",encode(cake,1),"entity/villager/villager.png",villager));
		int[] pixels = cake.getRGB(0,0,16,16,null,0,16);
		LegacyTextureFixes.shiftTopHalfDown(pixels,16,16);
		cake.setRGB(0,0,16,16,pixels,0,16);
		var hood = image(villager);
		for(int y=0;y<64;y++)for(int x=0;x<64;x++)if(x>=32&&y<18||x>=30&&y>=47)hood.setRGB(x,y,0);
		var entries = new HashMap<String,byte[]>();
		entries.put(ROOT+"block/cake_side.png",encode(cake,1));
		entries.put(ROOT+"entity/villager/villager.png",encode(hood,1));
		var matched = PresetPackReader.read(pack(entries,false),catalog);
		assertEquals(2,matched.textureChoices().size());
		assertTrue(matched.hideVillagerHood());
		hood.setRGB(32,0,0xff000001);
		entries.put(ROOT+"entity/villager/villager.png",encode(hood,1));
		var rejected = PresetPackReader.read(pack(entries,false),catalog);
		assertEquals(1,rejected.textureChoices().size());
		assertEquals(1,rejected.skipped());
		assertFalse(PresetPackReader.read(pack(Map.of(ROOT+"entity/villager/villager.png",villager),false),catalog).hideVillagerHood());
	}

	@Test void rejectsUnsafeContainersAndLinks() throws Exception {
		var catalog = catalog(Map.of("block/stone.png",png(16,16,0xff123456)));
		assertThrows(IOException.class,()->PresetPackReader.read(pack(Map.of("../escape.png",new byte[0]),false),catalog));
		Path invalid = Files.write(directory.resolve("invalid.zip"),new byte[]{1,2,3});
		assertThrows(IOException.class,()->PresetPackReader.read(invalid,catalog));
		Path folder = pack(Map.of(ROOT+"block/stone.png",png(16,16,0xff123456)),true);
		Path link = Files.createSymbolicLink(directory.resolve("linked"),folder);
		assertThrows(IOException.class,()->PresetPackReader.read(link,catalog));
		Files.createSymbolicLink(folder.resolve("nested"),directory);
		assertThrows(IOException.class,()->PresetPackReader.read(folder,catalog));
		Path duplicate = pack(Map.of("one.png",new byte[0],"two.png",new byte[0]),false);
		byte[] bytes = Files.readAllBytes(duplicate);
		String binary = new String(bytes,StandardCharsets.ISO_8859_1).replace("two.png","one.png");
		Files.write(duplicate,binary.getBytes(StandardCharsets.ISO_8859_1));
		assertThrows(IOException.class,()->PresetPackReader.read(duplicate,catalog));
	}

	@Test void guiMetadataTransparentRgbAndStableChoice() throws Exception {
		String button = "gui/sprites/widget/button.png";
		byte[] known = png(200,20,0xff123456);
		var catalog = catalog(Map.of(button,known,"block/stone.png",png(16,16,0)));
		String sidecar = "{\"gui\":{\"scaling\":{\"height\":20,\"type\":\"nine_slice\",\"width\":200,\"stretch_inner\":false,\"border\":3}}}";
		var transparent = image(png(16,16,0));
		transparent.setRGB(0,0,0x00123456);
		var entries = Map.of(ROOT+button,known,ROOT+button+".mcmeta",sidecar.getBytes(),ROOT+"block/stone.png",encode(transparent,1));
		var first = PresetPackReader.read(pack(entries,false),catalog);
		assertEquals(2,first.textureChoices().size());
		assertEquals(first,PresetPackReader.read(pack(entries,true),catalog));
		assertEquals(1,PresetPackReader.read(pack(Map.of(ROOT+button,known),false),catalog).skipped());
	}

	@Test void professionMetadataHoodConflictAndBlankSupportFiles() throws Exception {
		String adult = "entity/villager/villager.png", profession = "entity/villager/profession/farmer.png";
		byte[] known = png(64,64,0xff123456);
		var catalog = catalog(Map.of(adult,known,profession,known));
		var cleared = image(known);
		for(int y=0;y<64;y++)for(int x=0;x<64;x++)if(x>=32&&y<18||x>=30&&y>=47)cleared.setRGB(x,y,0);
		String hat = "{\"villager\":{\"hat\":\"full\"}}";
		var entries = new HashMap<String,byte[]>();
		entries.put(ROOT+adult,encode(cleared,1));
		entries.put(ROOT+profession,encode(cleared,1));
		entries.put(ROOT+profession+".mcmeta",hat.getBytes());
		entries.put(ROOT+"entity/villager/type/plains.png",png(64,64,0));
		var result = PresetPackReader.read(pack(entries,false),catalog);
		assertEquals(2,result.textureChoices().size());
		assertEquals(0,result.skipped());
		assertTrue(result.hideVillagerHood());
		entries.put(ROOT+adult,known);
		result = PresetPackReader.read(pack(entries,false),catalog);
		assertTrue(result.textureChoices().isEmpty());
		assertEquals(3,result.skipped());
	}

	@Test void specialResolverCannotAuthorizeArbitraryIdsOrTargets() throws Exception {
		byte[] known = png(16,16,0xff123456);
		var catalog = catalog(Map.of("block/stone.png",known));
		for(String id:List.of("foreign",LegacyBabies.VARIANT_ID)) {
			var result = PresetPackReader.read(pack(Map.of(ROOT+"block/dirt.png",known),false),catalog,
					(target,choices,hide)->Optional.of(new PresetPackReader.Reference(id,known,null)));
			assertEquals(1,result.skipped());
		}
		var current = PresetPackReader.read(pack(Map.of(ROOT+"block/dirt.png",known),false),catalog,
				(target,choices,hide)->Optional.of(new PresetPackReader.Reference(HistoricalCatalog.CURRENT_VARIANT_ID,known,null)));
		assertEquals(HistoricalCatalog.CURRENT_VARIANT_ID,current.textureChoices().get(DIRT));
		var unsupported = PresetPackReader.read(pack(Map.of(ROOT+"block/nonexistent.png",known),false),catalog,
				(target,choices,hide)-> { fail("Unsupported target must not reach the trusted callback"); return Optional.empty(); });
		assertEquals(1,unsupported.skipped());
	}

	@Test void crcErrorsAbortAndImageLimitsPreserveGoodNeighbors() throws Exception {
		byte[] known = png(16,16,0xff123456);
		var catalog = catalog(Map.of("block/stone.png",known));
		Path file = Files.createTempFile(directory,"crc",".zip");
		String name = ROOT+"block/stone.png";
		try(var zip = new ZipOutputStream(Files.newOutputStream(file))) {
			var entry = new ZipEntry(name);
			var crc = new CRC32();
			crc.update(known);
			entry.setMethod(ZipEntry.STORED);
			entry.setSize(known.length);
			entry.setCrc(crc.getValue());
			zip.putNextEntry(entry);
			zip.write(known);
			zip.closeEntry();
		}
		byte[] bytes = Files.readAllBytes(file);
		bytes[30+name.length()+10] ^= 1;
		Files.write(file,bytes);
		assertThrows(IOException.class,()->PresetPackReader.read(file,catalog));
		var result = PresetPackReader.read(pack(Map.of(name,known,ROOT+"block/dirt.png",png(4097,1,0xff123456)),false),catalog);
		assertEquals(1,result.textureChoices().size());
		assertEquals(1,result.skipped());
		result = PresetPackReader.read(pack(Map.of(name,known,ROOT+"block/dirt.png",new byte[16*1024*1024+1]),false),catalog);
		assertEquals(1,result.textureChoices().size());
		assertEquals(1,result.skipped());
	}

	@Test void oversizedUnrelatedEntriesDoNotDiscardKnownTextures() throws Exception {
		byte[] known = png(16, 16, 0xff123456);
		var catalog = catalog(Map.of("block/stone.png", known));
		byte[] unrelated = new byte[16 * 1024 * 1024 + 1];
		var entries = Map.of(ROOT + "block/stone.png", known, "assets/minecraft/sounds/long.ogg", unrelated,
				"assets/foreign/textures/block/stone.png", unrelated);
		var result = PresetPackReader.read(pack(entries, false), catalog);
		assertEquals(Set.of(STONE), result.textureChoices().keySet());
		assertEquals(1, result.skipped());
	}

	@Test void currentMetadataRequiresAuthoritativeEqualityAndKnownChoicesStayStable() throws Exception {
		byte[] known = png(16,16,0xff123456);
		var catalog = catalog(Map.of("block/stone.png",known));
		String path = ROOT+"block/dirt.png";
		byte[] sidecar = "{\"texture\":{\"blur\":true}}".getBytes();
		PresetPackReader.SpecialTextures current = (target,choices,hide)->Optional.of(
				new PresetPackReader.Reference(HistoricalCatalog.CURRENT_VARIANT_ID,known,sidecar));
		var matched = PresetPackReader.read(pack(Map.of(path,known,path+".mcmeta",sidecar),false),catalog,current);
		assertEquals(Map.of(DIRT,HistoricalCatalog.CURRENT_VARIANT_ID),matched.textureChoices());
		for(byte[] metadata:List.of("{\"texture\":{\"blur\":false}}".getBytes(),new byte[0])) {
			assertEquals(1,PresetPackReader.read(pack(Map.of(path,known,path+".mcmeta",metadata),false),catalog,current).skipped());
		}
		assertEquals(1,PresetPackReader.read(pack(Map.of(path,known,path+".mcmeta",sidecar),false),catalog).skipped());
		var stable = PresetPackReader.read(pack(Map.of(ROOT+"block/stone.png",known),false),catalog,
				(target,choices,hide)-> { fail("Ordinary match should not load Current"); return Optional.empty(); });
		assertEquals(catalog.textureVariantsForTarget(STONE).getFirst().id(),stable.textureChoices().get(STONE));
	}

	@Test void babyReferencesTakePriorityOnlyWhenTheirPixelsMatch() throws Exception {
		String baby = LegacyBabies.entries().getFirst().babyTexture();
		byte[] known = png(64,64,0xff123456);
		var catalog = catalog(Map.of(baby.substring("minecraft:textures/".length()),known));
		String dated = catalog.textureVariantsForTarget(baby).getFirst().id();
		Path input = pack(Map.of("assets/"+baby.replace(':','/'),known),false);
		for (String id : List.of(LegacyBabies.VARIANT_ID, HistoricalCatalog.CURRENT_VARIANT_ID)) {
			var identical = PresetPackReader.read(input,catalog,(target,choices,hide) ->
					Optional.of(new PresetPackReader.Reference(id,known,null)));
			assertEquals(Map.of(baby,id),identical.textureChoices());
			var different = PresetPackReader.read(input,catalog,(target,choices,hide) ->
					Optional.of(new PresetPackReader.Reference(id,png(64,64,0xff123457),null)));
			assertEquals(Map.of(baby,dated),different.textureChoices());
		}
	}

	@Test void specialCandidatesAndUnavailableReferencesAreIsolated() throws Exception {
		byte[] known = png(16,16,0xff123456);
		var catalog = catalog(Map.of("block/stone.png",known));
		String baby = LegacyBabies.entries().getFirst().babyTexture();
		var result = PresetPackReader.read(pack(Map.of(ROOT+"block/dirt.png",known,
				"assets/"+baby.replace(':','/'),known),false),catalog,new PresetPackReader.SpecialTextures() {
			@Override public Optional<PresetPackReader.Reference> find(String target, Map<String,String> choices, boolean hide) throws IOException {
				throw new IOException("Unavailable reference");
			}
			@Override public List<PresetPackReader.Reference> candidates(String target, Map<String,String> choices, boolean hide) throws IOException {
				if (!target.equals(baby)) return PresetPackReader.SpecialTextures.super.candidates(target,choices,hide);
				return List.of(new PresetPackReader.Reference(LegacyBabies.VARIANT_ID,new byte[]{1},null),
						new PresetPackReader.Reference(HistoricalCatalog.CURRENT_VARIANT_ID,known,null));
			}
		});
		assertEquals(Map.of(baby,HistoricalCatalog.CURRENT_VARIANT_ID),result.textureChoices());
		assertEquals(1,result.skipped());
	}

	@Test void cumulativeAndEntryLimitsAbort() throws Exception {
		var catalog = catalog(Map.of("block/stone.png",png(16,16,0xff123456)));
		var entries = new LinkedHashMap<String,byte[]>();
		byte[] chunk = new byte[16*1024*1024];
		for(int i=0;i<17;i++) entries.put("unrelated/"+i+".bin",chunk);
		Path oversized = pack(entries,false);
		assertThrows(IOException.class,()->PresetPackReader.read(oversized,catalog));
		Path many = Files.createTempFile(directory,"many",".zip");
		try(var zip = new ZipOutputStream(Files.newOutputStream(many))) {
			for(int i=0;i<100001;i++) { zip.putNextEntry(new ZipEntry("entry"+i)); zip.closeEntry(); }
		}
		assertThrows(IOException.class,()->PresetPackReader.read(many,catalog));
	}

	@Test void panoramaPrefersAnExplicitCompleteReleaseWhenEquivalentChoicesTie() throws Exception {
		var entries = new HashMap<String,byte[]>();
		for(int i=0;i<6;i++) entries.put("gui/title/background/panorama_"+i+".png",png(16,16,0xff123450+i));
		Path versions = Files.createTempDirectory(directory,"versions");
		Path root = Files.createDirectories(versions.resolve("1.14"));
		for(var entry:entries.entrySet()) {
			Path file = root.resolve(ROOT+entry.getKey());
			Files.createDirectories(file.getParent());
			Files.write(file,entry.getValue());
		}
		var local = LocalVersionCatalog.load(versions);
		var variants = new com.google.gson.JsonArray();
		var release = new com.google.gson.JsonObject();
		for(var variant:local.variants()) {
			String target = variant.targets().getFirst();
			int face = target.charAt(target.length()-5)-'0';
			for(String prefix:List.of("a","z")) {
				var object = new com.google.gson.JsonObject();
				object.addProperty("id",prefix+face);
				object.addProperty("wikiFile","synthetic.png");
				object.addProperty("assetPath",variant.assetPath());
				object.addProperty("introducedIn",prefix.equals("a")?"1.1":"1.2");
				var targets = new com.google.gson.JsonArray();
				targets.add(target);
				object.add("targets",targets);
				variants.add(object);
			}
			release.addProperty(target,(face%2==0?"a":"z")+face);
		}
		var json = new com.google.gson.JsonObject();
		json.add("variants",variants);
		var releases = new com.google.gson.JsonObject();
		releases.add("1.15",release);
		json.add("releaseChoices",releases);
		var catalog = HistoricalCatalog.parseStream(new ByteArrayInputStream(json.toString().getBytes()),local);
		var input = new HashMap<String,byte[]>();
		entries.forEach((target,png)->input.put(ROOT+target,png));
		var matched = PresetPackReader.read(pack(input,false),catalog);
		assertEquals(6,matched.textureChoices().size());
		assertTrue(catalog.releaseChoices().values().stream().anyMatch(choices->choices.equals(matched.textureChoices())));
	}

	private HistoricalCatalog catalog(Map<String,byte[]> entries) throws Exception {
		Path versions = Files.createTempDirectory(directory,"versions");
		Path root = Files.createDirectories(versions.resolve("1.14"));
		for(var entry:entries.entrySet()) {
			Path file = root.resolve("assets/minecraft/textures/"+entry.getKey());
			Files.createDirectories(file.getParent());
			Files.write(file,entry.getValue());
		}
		return HistoricalCatalog.parseStream(new ByteArrayInputStream("{}".getBytes()),LocalVersionCatalog.load(versions));
	}

	private Path pack(Map<String,byte[]> entries,boolean loose) throws Exception {
		Path path = loose ? Files.createTempDirectory(directory,"pack") : Files.createTempFile(directory,"pack",".zip");
		if(loose) for(var entry:entries.entrySet()) {
			Path file = path.resolve(entry.getKey());
			Files.createDirectories(file.getParent());
			Files.write(file,entry.getValue());
		} else try(var zip = new ZipOutputStream(Files.newOutputStream(path))) {
			for(var entry:entries.entrySet()) {
				zip.putNextEntry(new ZipEntry(entry.getKey()));
				zip.write(entry.getValue());
				zip.closeEntry();
			}
		}
		return path;
	}
	private static byte[] png(int width,int height,int color) throws IOException {
		var image = new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
		for(int y=0;y<height;y++)for(int x=0;x<width;x++)image.setRGB(x,y,color);
		return encode(image,1);
	}
	private static BufferedImage image(byte[] png) throws IOException { return ImageIO.read(new ByteArrayInputStream(png)); }
	private static byte[] encode(BufferedImage image,float compression) throws IOException {
		var output = new ByteArrayOutputStream();
		var writer = ImageIO.getImageWritersByFormatName("png").next();
		try(var stream = ImageIO.createImageOutputStream(output)) {
			writer.setOutput(stream);
			var parameters = writer.getDefaultWriteParam();
			parameters.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
			parameters.setCompressionQuality(compression);
			writer.write(null,new javax.imageio.IIOImage(image,null,null),parameters);
		} finally { writer.dispose(); }
		return output.toByteArray();
	}
}
