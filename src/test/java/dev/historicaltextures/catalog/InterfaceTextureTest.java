package dev.historicaltextures.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class InterfaceTextureTest {
	@TempDir Path directory;
	private static final String BUTTON = "gui/sprites/widget/button";
	private static final String LOGO = "gui/title/minecraft";
	private record Texture(byte[] png, byte[] metadata) {}

	@Test void looseConsoleAndBedrockRootsMatchZipWithoutForeignAtlasGuessing() throws Exception {
		var reader = new LocalTextureArchive(List.of(BUTTON, "block/stone"), List.of("block/stone stone 1"));
		var entries = Map.of("Common/res/textures/gui/sprites/widget/button.png", png(200, 20, 0xff123456),
				"Common/res/terrain.png", png(256, 256, 0xff654321));
		var loose = read(reader, entries, true, "console-tu12");
		var zipped = read(reader, entries, false, "console-tu12");
		assertEquals(Set.of(BUTTON), loose.keySet());
		assertArrayEquals(loose.get(BUTTON).png(), zipped.get(BUTTON).png());
		assertArrayEquals(loose.get(BUTTON).metadata(), zipped.get(BUTTON).metadata());
		assertTrue(new String(loose.get(BUTTON).metadata()).contains("nine_slice"));
		assertEquals(1, read(reader, Map.of("textures/blocks/stone.png", png(16,16,1)), false, "bedrock-1.9").size());
	}

	@Test void panoramaIsAtomicSquareAndRejectsPlaceholderWhileOverlayIsIndependent() throws Exception {
		var targets = new ArrayList<String>();
		for (int i=0;i<6;i++) targets.add("gui/title/background/panorama_"+i);
		targets.add("gui/title/background/panorama_overlay");
		var reader = new LocalTextureArchive(targets, List.of());
		var entries = new HashMap<String,byte[]>();
		entries.put("gui/title/background/panorama_overlay.png", png(16,32,1));
		for (int i=0;i<5;i++) entries.put("title/bg/panorama"+i+".png",png(16,16,1));
		assertEquals(1, read(reader,entries,false,"1.8").size());
		entries.put("title/bg/panorama5.png",png(32,32,1));
		assertEquals(1, read(reader,entries,false,"1.8").size());
		entries.put("title/bg/panorama5.png",png(16,16,1));
		assertEquals(7, read(reader,entries,false,"1.8").size());
		for (int i=0;i<6;i++) entries.put("title/bg/panorama"+i+".png",png(1,1,1));
		assertEquals(1, read(reader,entries,false,"1.8").size());
	}

	@Test void localFilledMapUsesTheTintedMarkings() throws Exception {
		var reader = new LocalTextureArchive(List.of("item/filled_map"), List.of("item/filled_map map_filled"));
		for (String stem : List.of("textures/items/map_filled", "textures/item/filled_map")) {
			var result = read(reader, Map.of(stem + ".png", png(16,16,0xffaabbcc),
					stem + "_markings.png", png(16,16,0xffffffff)), false, "1.12");
			assertEquals(0xff000000 | 4603950, image(result.get("item/filled_map")).getRGB(0,0));
		}
	}

	@Test void widgetsLogoAndSafeRectangularGuiMetadata() throws Exception {
		var reader = new LocalTextureArchive(List.of(BUTTON,BUTTON+"_disabled",BUTTON+"_highlighted",LOGO,
				"gui/sprites/tooltip/background","gui/sprites/container/slot_highlight_front"),List.of());
		var sheet = new BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB);
		for(int y=0;y<256;y++) for(int x=0;x<256;x++) sheet.setRGB(x,y,0xff000000|y);
		var entries = new HashMap<String,byte[]>();
		entries.put("gui/gui.png",encode(sheet));
		entries.put("title/mclogo.png",encode(sheet));
		entries.put("textures/gui/sprites/tooltip/background.png",png(100,100,1));
		entries.put("gui/sprites/container/slot_highlight_front.png",png(24,24,1));
		var result=read(reader,entries,false,"1.8");
		assertEquals(6,result.size());
		assertEquals(0xff000042,image(result.get(BUTTON)).getRGB(0,0));
		assertEquals(0xff00002e,image(result.get(BUTTON+"_disabled")).getRGB(0,0));
		assertEquals(0xff000056,image(result.get(BUTTON+"_highlighted")).getRGB(0,0));
		assertEquals(256,image(result.get(LOGO)).getWidth());
		assertEquals(64,image(result.get(LOGO)).getHeight());
		assertEquals(0xff00002d,image(result.get(LOGO)).getRGB(200,0));
		entries.put("textures/gui/sprites/widget/button.png",png(200,20,0xffabcdef));
		assertEquals(0xffabcdef,image(read(reader,entries,false,"1.8").get(BUTTON)).getRGB(0,0));
		entries.put("textures/gui/sprites/widget/button.png.mcmeta","{\"unsafe\":{}}".getBytes());
		assertEquals(0xff000042,image(read(reader,entries,false,"1.8").get(BUTTON)).getRGB(0,0));
	}

	@Test void nestedCacheEditsRemovalAndSymlinks() throws Exception {
		Path root=Files.createDirectories(directory.resolve("console-tu12/Common/res/textures/blocks"));
		Path stone=root.resolve("stone.png");
		Files.write(stone,png(16,16,0xff123456));
		var first=LocalVersionCatalog.load(directory);
		assertTrue(first.releaseChoices().containsKey("Console TU12"));
		Files.write(stone,png(32,32,0xff654321));
		assertNotSame(first,LocalVersionCatalog.load(directory));
		Files.createSymbolicLink(root.resolve("dirt.png"),stone);
		assertEquals(1,LocalVersionCatalog.load(directory).variants().size());
		Path outside=Files.createTempDirectory(directory,"outside");
		Files.write(outside.resolve("stone.png"),png(16,16,1));
		Files.createSymbolicLink(root.resolve("linked"),outside);
		assertEquals(1,LocalVersionCatalog.load(directory).variants().size());
		Files.move(stone,root.resolve("dirt-real.png"));
		assertTrue(LocalVersionCatalog.load(directory).variants().isEmpty());
		Files.move(root.resolve("dirt-real.png"),stone);
		Files.delete(stone);
		assertTrue(LocalVersionCatalog.load(directory).variants().isEmpty());
	}

	@Test void safeGuiSidecarsAndUnknownLayouts() throws Exception {
		String hud="gui/sprites/hud/heart/full";
		var reader=new LocalTextureArchive(List.of(hud,LOGO,BUTTON,"gui/sprites/tooltip/frame"),List.of());
		String path="textures/"+hud+".png";
		byte[] safe="{\"gui\":{\"scaling\":{\"type\":\"nine_slice\",\"width\":20,\"height\":10,\"border\":{\"left\":1,\"right\":2,\"top\":1,\"bottom\":2}}}}".getBytes();
		assertArrayEquals(safe,read(reader,Map.of(path,png(40,20,1),path+".mcmeta",safe),false,"1.8").get(hud).metadata());
		for(String invalid:List.of("{}","{","{\"gui\":{\"scaling\":{\"type\":\"unknown\"}}}",
				"{\"gui\":{\"scaling\":{\"type\":\"tile\",\"width\":0,\"height\":1}}}",
				"{\"gui\":{\"scaling\":{\"type\":\"stretch\",\"extra\":true}}}",
				"{\"gui\":{},\"gui\":{}}","{\"gui\":{\"scaling\":{\"type\":\"stretch\"}}}{}")) {
			assertTrue(read(reader,Map.of(path,png(40,20,1),path+".mcmeta",invalid.getBytes()),false,"1.8").isEmpty(),invalid);
		}
		assertTrue(read(reader,Map.of("title/mclogo.png",png(128,128,1),"gui/gui.png",png(256,128,1)),false,"1.8").isEmpty());
		var scaled=read(reader,Map.of("gui/gui.png",png(512,512,0xff123456)),false,"1.8");
		assertEquals(400,image(scaled.get(BUTTON)).getWidth());
		assertEquals(40,image(scaled.get(BUTTON)).getHeight());
		var modern=read(reader,Map.of("gui/title/minecraft.png",png(256,64,0xff123456),"gui/sprites/tooltip/frame.png",png(100,100,1)),false,"1.8");
		assertEquals(0xff123456,image(modern.get(LOGO)).getRGB(0,0));
		assertTrue(new String(modern.get("gui/sprites/tooltip/frame").metadata()).contains("\"stretch_inner\":true"));
	}

	@Test void importedGuiUsesEditionExactPriorAndFirstLaterChoices() throws Exception {
		String target="minecraft:textures/"+BUTTON+".png";
		for(String version:List.of("1.8","bedrock-1.9","bedrock-1.11","console-tu12","console-tu14")) {
			Path root=Files.createDirectories(directory.resolve(version+"/textures/gui/sprites/widget"));
			Files.write(root.resolve("button.png"),png(200,20,0xff000000|version.hashCode()));
		}
		var local=LocalVersionCatalog.load(directory);
		var catalog=HistoricalCatalog.parseStream(new java.io.ByteArrayInputStream("{}".getBytes()),local);
		for(String[] pair:new String[][]{{"bedrock-1.8","Bedrock 1.9"},{"bedrock-1.9","Bedrock 1.9"},
				{"bedrock-1.10","Bedrock 1.9"},{"bedrock-1.12","Bedrock 1.11"},
				{"console-tu9","Console TU12"},{"console-tu13","Console TU12"},{"console-tu14","Console TU14"},{"1.8","1.8"}}) {
			var preset=dev.historicaltextures.config.BuiltInPresets.resolve(catalog,HistoricalVersion.parseBuild(pair[0]).orElseThrow());
			assertEquals(local.releaseChoices().get(pair[1]).get(target),preset.textureChoices().get(target),pair[0]);
		}
	}

	private Map<String,Texture> read(LocalTextureArchive reader,Map<String,byte[]> entries,boolean loose,String version) throws Exception {
		Path path=loose?Files.createTempDirectory(directory,"pack"):Files.createTempFile(directory,"pack",".zip");
		if(loose) { for(var e:entries.entrySet()){Path file=path.resolve(e.getKey());Files.createDirectories(file.getParent());Files.write(file,e.getValue());} }
		else try(var zip=new ZipOutputStream(Files.newOutputStream(path))){for(var e:entries.entrySet()){zip.putNextEntry(new ZipEntry(e.getKey()));zip.write(e.getValue());zip.closeEntry();}}
		Map<String,Texture> result=new HashMap<>();
		reader.read(path,HistoricalVersion.parseBuild(version).orElseThrow(),(target,png,metadata)->result.put(target.substring("minecraft:textures/".length(),target.length()-4),new Texture(png,metadata)));
		return result;
	}
	private BufferedImage image(Texture texture)throws Exception{return ImageIO.read(new java.io.ByteArrayInputStream(texture.png()));}
	private byte[] png(int w,int h,int color)throws Exception{var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);for(int y=0;y<h;y++)for(int x=0;x<w;x++)image.setRGB(x,y,color);return encode(image);}
	private byte[] encode(BufferedImage image)throws Exception{var out=new ByteArrayOutputStream();ImageIO.write(image,"png",out);return out.toByteArray();}
}
