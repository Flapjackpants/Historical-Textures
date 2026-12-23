package dev.historicaltextures.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.catalog.LegacyChest;
import dev.historicaltextures.catalog.PocketBlocks;
import dev.historicaltextures.catalog.TextureTarget;
import dev.historicaltextures.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Uses the world's baked vertices and sprite coordinates, without having to
 * reload the world atlas every time the user clicks a different variant. */
public record BlockPreview(ModelPart part, List<Face> faces, int tileSize) {
	public record Face(String target, String choice, Direction direction, int left, int top) {}
	private record Sprite(String target, String choice, int tint) {}
	record Result(NativeImage image, BlockPreview model) {}

	boolean sharedFacesChanged(TextureTarget target) {
		for (var face : faces) {
			if (!target.members().contains(face.target()) && !target.resourcePath().equals(face.target())
					&& !java.util.Objects.equals(face.choice(), ModConfig.get().getTextureChoice(face.target()))) return true;
		}
		return false;
	}

	static Result build(TextureTarget target, Map<String, String> choices) throws IOException {
		var block = BuiltInRegistries.BLOCK.getOptional(target.registryId()).orElse(null);
		if (block == null) return null;
		boolean chest = block == Blocks.CHEST;
		if (chest && !choices.keySet().containsAll(LegacyChest.TARGETS)) {
			var model = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.CHEST);
			// ChestModel is authored in block space, with the hinge at the back.
			model.xRot = (float) Math.PI;
			model.setInitialPose(model.storePose());
			var image = CatalogThumbnailCache.face("minecraft:textures/entity/chest/normal.png", null);
			return new Result(image, new BlockPreview(model, List.of(), 0));
		}
		// These unit cubes may not be part of the loaded resource pack yet.
		boolean water = block == Blocks.WATER;
		boolean stonecutter = block == Blocks.STONECUTTER && choices.entrySet().containsAll(PocketBlocks.STONECUTTER.choices().entrySet());
		var state = (chest || water || stonecutter ? Blocks.STONE : block).defaultBlockState();
		List<BakedQuad> quads = quads(state);
		if (quads.isEmpty()) {
			// Multipart models such as vines can have no connected faces by default.
			for (var candidate : block.getStateDefinition().getPossibleStates()) {
				quads = quads(candidate);
				if (!quads.isEmpty()) {
					state = candidate;
					break;
				}
			}
		}
		if (quads.isEmpty()) return null;
		Map<Sprite, Integer> slots = new LinkedHashMap<>();
		List<Sprite> sprites = new ArrayList<>();
		for (var quad : quads) {
			var material = quad.materialInfo();
			var name = material.sprite().contents().name();
			String path = name.getPath();
			if (chest) path = LegacyChest.face("single", quad.direction().getName());
			if (stonecutter) path = "block/stonecutter_" + switch (quad.direction()) {
				case UP -> "top";
				case DOWN -> "bottom";
				default -> "side";
			};
			if (water) path = quad.direction().getAxis().isVertical() ? "block/water_still" : "block/water_flow";
			String resource = name.getNamespace() + ":textures/" + path + ".png";
			String choice = choices.get(resource);
			// A shared face (for example the dirt below grass) belongs to its own
			// picker. Respect that selection without adding it to this group.
			if (choice == null && !target.members().contains(resource) && !resource.equals(target.resourcePath())) {
				choice = ModConfig.get().getTextureChoice(resource);
			}
			int tint = -1;
			if (water) {
				var variant = HistoricalCatalog.get().textureVariant(choice);
				if (variant.isEmpty() || HistoricalVersion.orderOf(variant.get().javaVersion()) >= HistoricalVersion.orderOf("18w15a")) {
					tint = 0xff3f76e4;
				}
			} else if (material.isTinted()) {
				var source = Minecraft.getInstance().getBlockColors().getTintSource(state, material.tintIndex());
				if (source != null) tint = source.color(state) | 0xff000000;
			}
			var sprite = new Sprite(resource, choice, tint);
			slots.putIfAbsent(sprite, slots.size());
			sprites.add(sprite);
		}

		int columns = (int) Math.ceil(Math.sqrt(slots.size()));
		int rows = Math.ceilDiv(slots.size(), columns);
		List<NativeImage> images = new ArrayList<>();
		try {
			int size = 16;
			for (var sprite : slots.keySet()) {
				var image = CatalogThumbnailCache.face(sprite.target(), sprite.choice());
				images.add(image);
				// Preserve high resolution packs while bounding preview texture memory.
				size = Math.max(size, Math.min(128, image.getWidth()));
			}
			var atlas = new NativeImage(columns * size, rows * size, true);
			try {
				for (var entry : slots.entrySet()) {
					int slot = entry.getValue();
					copyFrame(images.get(slot), atlas, slot % columns * size, slot / columns * size, size, entry.getKey().tint());
				}
				List<ModelPart.Cube> geometry = new ArrayList<>();
				List<Face> faces = new ArrayList<>();
				for (int i = 0; i < quads.size(); i++) {
					var sprite = sprites.get(i);
					int slot = slots.get(sprite);
					var quad = quads.get(i);
					var face = new Face(sprite.target(), sprite.choice(), quad.direction(), slot % columns * size, slot / columns * size);
					faces.add(face);
					geometry.add(polygon(quad, atlas, face, size));
				}
				return new Result(atlas, new BlockPreview(new ModelPart(geometry, Map.of()), List.copyOf(faces), size));
			} catch (RuntimeException exception) {
				atlas.close();
				throw exception;
			}
		} finally {
			images.forEach(NativeImage::close);
		}
	}

	private static List<BakedQuad> quads(BlockState state) {
		var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		var model = models.get(state);
		if (model == models.missingModel()) return List.of();
		List<BlockStateModelPart> parts = new ArrayList<>();
		model.collectParts(RandomSource.create(42L), parts);
		List<BakedQuad> quads = new ArrayList<>();
		for (var part : parts) {
			for (var direction : Direction.values()) quads.addAll(part.getQuads(direction));
			quads.addAll(part.getQuads(null));
		}
		return quads;
	}

	private static void copyFrame(NativeImage source, NativeImage atlas, int left, int top, int size, int tint) {
		int height = Math.min(source.getHeight(), source.getWidth());
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				int color = source.getPixel(x * source.getWidth() / size, y * height / size);
				atlas.setPixel(left + x, top + y, tint == -1 ? color : ARGB.multiply(color, tint));
			}
		}
	}

	private static ModelPart.Cube polygon(BakedQuad quad, NativeImage atlas, Face face, int size) {
		var sprite = quad.materialInfo().sprite();
		var vertices = new ModelPart.Vertex[4];
		for (int i = 0; i < 4; i++) {
			var p = quad.position(i);
			long uv = quad.packedUV(i);
			float u = (UVPair.unpackU(uv) - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
			float v = (UVPair.unpackV(uv) - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
			// Block space is y-up, entity model space is y-down. Flipping x too
			// preserves the winding and the orientation of lettering on the front.
			vertices[i] = new ModelPart.Vertex(8 - p.x() * 16, 8 - p.y() * 16, p.z() * 16 - 8,
					(face.left() + u * size) / atlas.getWidth(), (face.top() + v * size) / atlas.getHeight());
		}
		var normal = new Vector3f(quad.direction().getUnitVec3f()).mul(-1, -1, 1);
		return new BakedFace(new ModelPart.Polygon(vertices, normal));
	}

	// The face can be slanted, tinted or use just part of a sprite. Render its
	// actual vertices: optimized cube renderers may cache the constructor's
	// zero-size cuboid and never read the polygon used for GUI bounds.
	private static final class BakedFace extends ModelPart.Cube {
		BakedFace(ModelPart.Polygon polygon) {
			super(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 16, 16, Set.of(Direction.NORTH));
			polygons[0] = polygon;
		}

		@Override
		public void compile(PoseStack.Pose pose, VertexConsumer output, int light, int overlay, int color) {
			var face = polygons[0];
			for (var vertex : face.vertices()) {
				output.addVertex(pose, vertex.worldX(), vertex.worldY(), vertex.worldZ())
						.setColor(color).setUv(vertex.u(), vertex.v()).setOverlay(overlay).setLight(light)
						.setNormal(pose, face.normal());
			}
		}
	}
}
