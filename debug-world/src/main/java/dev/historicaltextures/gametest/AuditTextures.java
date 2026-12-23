package dev.historicaltextures.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import dev.historicaltextures.catalog.CatalogEdition;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.catalog.LegacyBabies;
import dev.historicaltextures.catalog.LegacyChest;
import dev.historicaltextures.catalog.LegacyModels;
import dev.historicaltextures.catalog.LegacyTextureFixes;
import dev.historicaltextures.catalog.TextureVariant;
import dev.historicaltextures.catalog.ReleaseTimeline;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.Preset;
import dev.historicaltextures.music.MusicCatalog;
import dev.historicaltextures.pack.LegacyBabyResolver;
import dev.historicaltextures.pack.OverlayPackManager;
import dev.historicaltextures.pack.OverlayResourcePackProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

import java.io.IOException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

import static dev.historicaltextures.catalog.HistoricalVersion.orderOf;

/** Index the sources once, independently of the preset resolver. A later archive can revert to an older ID. */
final class AuditTextures {
	private record Evidence(String id, long shipped, int revision) {}
	private final Map<CatalogEdition, Map<String, NavigableMap<Long, Evidence>>> history = new EnumMap<>(CatalogEdition.class);
	private final Map<String, Map<String, String>> special = new TreeMap<>();
	private final HistoricalCatalog catalog;

	AuditTextures(HistoricalCatalog catalog) {
		this.catalog = catalog;
		for (var edition : CatalogEdition.values()) history.put(edition, new TreeMap<>());
		for (var variant : catalog.textureVariants()) {
			if (!variant.mapped()) continue;
			var tags = variant.textureTags();
			if (variant.editions().contains(CatalogEdition.JE) && (tags.isEmpty() || tags.stream().anyMatch(t -> t.matches("JE[0-9]+")))) {
				if (ReleaseTimeline.special(variant.javaVersion())) {
					var overrides = special.computeIfAbsent(variant.javaVersion(), key -> new TreeMap<>());
					for (String target : variant.targets()) overrides.put(target, variant.id());
				}
				long order = orderOf(variant.javaVersion());
				if (order >= 0 && !ReleaseTimeline.special(variant.javaVersion())) index(variant, CatalogEdition.JE, order, HistoricalVersion.parse(variant.javaVersion())
						.map(HistoricalVersion::firstReleaseOrder).orElse(order));
			}
			if (variant.editions().contains(CatalogEdition.LCE)) {
				HistoricalVersion.parseEdition(variant.displayVersion()).filter(v -> v.edition() == CatalogEdition.LCE)
						.ifPresent(v -> index(variant, v.edition(), v.order(), v.order()));
			} else if (tags.stream().noneMatch(t -> t.startsWith("TU"))) {
				HistoricalVersion.parseEdition("Bedrock " + variant.bedrockVersion())
						.ifPresent(v -> index(variant, v.edition(), v.order(), v.order()));
			}
		}
		catalog.releaseChoices().forEach((id, choices) -> {
			if (ReleaseTimeline.special(id)) return;
			var build = HistoricalVersion.parseBuild(id).orElseThrow();
			choices.forEach((target, choice) -> history.get(build.edition()).computeIfAbsent(target, key -> new TreeMap<>())
					.put(build.order(), new Evidence(choice, build.firstReleaseOrder(), 0)));
		});

	}

	private void index(TextureVariant variant, CatalogEdition edition, long order, long shipped) {
		String prefix = edition == CatalogEdition.LCE ? "TU" : edition.name();
		int revision = variant.textureTags().stream().filter(t -> t.matches(prefix + "[0-9]+"))
				.mapToInt(t -> Integer.parseInt(t.substring(2))).max().orElse(-1);
		for (String target : variant.targets()) {
			history.get(edition).computeIfAbsent(target, key -> new TreeMap<>())
					.merge(order, new Evidence(variant.id(), shipped, revision), (a, b) ->
							a.revision > b.revision || a.revision == b.revision && a.id.compareTo(b.id) < 0 ? a : b);
		}
	}

	void checkChoices(HistoricalVersion version, Preset preset, List<String> issues) {
		var choices = preset.textureChoices();
		var sources = history.get(version.edition());
		var exact = catalog.releaseChoices().getOrDefault(version.id(), Map.of());
		var overrides = special.getOrDefault(version.id(), Map.of());
		boolean java = version.edition() == CatalogEdition.JE;
		long cutoff = version.order();
		long eggUpdate = orderOf("25w08a");
		Map<String, String> ghastLayers = new TreeMap<>();
		if (java && cutoff < orderOf("1.21.6")) {
			for (String path : dev.historicaltextures.catalog.HappyGhastLayers.PATHS) {
				String target = "minecraft:textures/" + path + ".png";
				String id = "release_classic_" + path.replace('/', '_');
				ghastLayers.put(target, id);
				if (!id.equals(choices.get(target))) issues.add("Missing classic Happy Ghast layer: " + target);
			}
		}
		var pocket = history.get(CatalogEdition.BE);
		boolean cutter = cutoff < orderOf("1.14") && pocket.containsKey("minecraft:textures/block/stonecutter_top.png")
				&& pocket.containsKey("minecraft:textures/block/stonecutter_side.png")
				&& pocket.containsKey("minecraft:textures/block/stonecutter_bottom.png");
		boolean reactor = cutoff < orderOf("1.16") && catalog.textureVariant("nether_reactor_core_texture_be1_png").isPresent()
				&& catalog.textureVariant("active_nether_reactor_core_texture_be1_png").isPresent();
		for (var row : sources.entrySet()) {
			String target = row.getKey();
			var timeline = row.getValue();
			if (java && cutoff >= eggUpdate && target.endsWith("_spawn_egg.png")) timeline = timeline.tailMap(eggUpdate, true);
			var prior = timeline.floorEntry(cutoff);
			String actual = choices.get(target);
			String expected = null;
			if (prior != null) expected = prior.getValue().id;
			else if (!timeline.isEmpty()) {
				// A future texture should look as shipped, including revisions and reversions within its first cycle.
				long firstRelease = timeline.firstEntry().getValue().shipped;
				expected = timeline.floorEntry(firstRelease).getValue().id;
			}
			if (java) {
				if (overrides.containsKey(target)) expected = overrides.get(target);
				if (exact.containsKey(target)) expected = exact.get(target);
				if (ghastLayers.containsKey(target)) expected = ghastLayers.get(target);
				if (cutoff < orderOf("1.14") && target.endsWith("_nylium_side.png")) {
					String rock = "minecraft:textures/block/netherrack.png";
					String style = catalog.releaseChoices().get("Alpha v1.2.6").get(rock).equals(choices.get(rock)) ? "alpha" : "classic";
					expected = "release_" + style + "_block_" + (target.contains("/warped_") ? "warped" : "crimson") + "_nylium_side";
				}
				if (cutter && target.startsWith("minecraft:textures/block/stonecutter_")) {
					expected = target.endsWith("_saw.png") ? null : pocket.get(target).firstEntry().getValue().id;
				}
				if (reactor && target.startsWith("minecraft:textures/block/respawn_anchor_")) {
					expected = pocket.get(target).firstEntry().getValue().id;
				}
				if (target.equals("minecraft:textures/item/bundle.png") && cutoff < orderOf("1.21.2")) {
					expected = timeline.floorEntry(orderOf("1.21.2")).getValue().id;
				}
				if (LegacyChest.TARGETS.contains(target) && cutoff >= orderOf("Beta 1.8")) expected = null;
				if (target.endsWith("/sheep_wool_undercoat.png") && prior == null) expected = null;
				if (version.id().equals(MusicCatalog.CURRENT) && (target.startsWith("minecraft:textures/gui/")
						|| target.startsWith("minecraft:textures/map/") || target.endsWith("/map.png") || target.endsWith("/filled_map.png"))
						&& !exact.containsKey(target)) expected = null;
				if (cutoff < orderOf("26.1") && prior == null && LegacyBabies.forBabyTexture(target).isPresent()
						&& (actual == null || LegacyBabies.VARIANT_ID.equals(actual))) continue;
			}
			if (!Objects.equals(expected, actual)) issues.add(target + " expected " + expected + " (" +
					(prior == null ? "first release" : "dated evidence") + "), got " + actual);
		}
		choices.forEach((target, id) -> {
			if (LegacyBabies.VARIANT_ID.equals(id)) {
				if (!java || cutoff >= orderOf("26.1") || LegacyBabies.forBabyTexture(target).isEmpty()) issues.add("Unexpected legacy baby " + target);
			} else if (!sources.containsKey(target) && !id.equals(exact.get(target)) && !id.equals(overrides.get(target))
					&& !id.equals(ghastLayers.get(target))) issues.add("No " + version.edition() + " evidence for " + target + " = " + id);
		});
	}

	void checkLoaded(Minecraft client, HistoricalVersion version, List<String> issues) {
		var choices = ModConfig.get().textureChoices();
		for (var choice : choices.entrySet()) {
			String target = choice.getKey();
			try {
				var resource = client.getResourceManager().getResourceOrThrow(Identifier.parse(target));
				if (!resource.sourcePackId().equals(OverlayResourcePackProvider.PACK_ID)) issues.add("Inactive overlay: " + target);
				String path = Identifier.parse(target).getPath();
				String id = choice.getValue();
				byte[] expected;
				if (LegacyBabies.VARIANT_ID.equals(id)) {
					var baby = LegacyBabies.forBabyTexture(target).orElseThrow();
					expected = LegacyBabyResolver.adultTextureBytes(baby, ModConfig.get()).orElseThrow();
					client.getResourceManager().getResourceOrThrow(Identifier.withDefaultNamespace("optifine/cem/" + baby.emfModel() + ".jem"));
					path = Identifier.parse(baby.adultTexture()).getPath();
				} else {
					var variant = catalog.textureVariant(id).orElseThrow();
					var files = LegacyModels.filesFor(target, id);
					try (var source = files.containsKey(path) ? LegacyModels.open(files.get(path)) : catalog.openAsset(variant.assetPath())) {
						expected = source.readAllBytes();
					}
					try (var meta = catalog.openMetadata(variant)) {
						if (meta != null) {
							try (var loaded = client.getResourceManager().open(Identifier.parse(target + ".mcmeta"))) {
								if (!Arrays.equals(meta.readAllBytes(), loaded.readAllBytes())) issues.add("Wrong metadata: " + target);
							}
						}
					}
				}
				try (var loaded = resource.open()) {
					byte[] bytes = loaded.readAllBytes();
					if (!Arrays.equals(expected, bytes) && !matchesTransformed(expected, bytes, path)) issues.add("Wrong pixels: " + target + " = " + id);
					// An intact 128x128 source sheet on the current horse model leaves most of it invisible.
					if (path.startsWith("textures/entity/horse/") && version.edition() == CatalogEdition.JE
							&& version.order() < orderOf("17w45a")) {
						try (var skin = NativeImage.read(bytes)) {
							if (skin.getWidth() != 64 || skin.getHeight() != 64) issues.add("Unmapped horse skin: " + target);
						}
					}
				}
			} catch (Exception error) {
				issues.add(target + " = " + choice.getValue() + ": " + error);
			}
		}
		if (version.edition() == CatalogEdition.JE) {
			boolean layered = version.order() >= orderOf("18w50a");
			if (ModConfig.get().hideVillagerHood() == layered) issues.add("Wrong villager hood");
			var plains = client.getResourceManager().getResource(Identifier.withDefaultNamespace("textures/entity/villager/type/plains.png"));
			boolean blank = plains.isPresent() && plains.get().sourcePackId().equals(OverlayResourcePackProvider.PACK_ID);
			if (blank == layered && !choices.containsKey("minecraft:textures/entity/villager/type/plains.png")) issues.add("Wrong villager biome layer");
			var models = client.getModelManager();
			var chest = models.getBlockStateModelSet().getParticleMaterial(Blocks.CHEST.defaultBlockState()).sprite().contents().name();
			if (chest.getPath().equals("block/legacy_chest_side") != (version.order() < orderOf("Beta 1.8"))) issues.add("Baked chest: " + chest);
			boolean blue = models.getFluidStateModelSet().get(Fluids.WATER.defaultFluidState()).tintSource() == null;
			if (blue != (version.order() < orderOf("18w15a"))) issues.add("Water tint does not match 18w15a boundary");
			// In these snapshots item/spyglass.png is a model skin, not an inventory sprite.
			var spyglass = client.getResourceManager().getResource(Identifier.withDefaultNamespace("models/item/spyglass.json"));
			boolean model = spyglass.isPresent() && spyglass.get().sourcePackId().equals(OverlayResourcePackProvider.PACK_ID);
			if (model != (version.order() >= orderOf("20w48a") && version.order() < orderOf("21w10a"))) {
				issues.add("Wrong spyglass display model");
			}
		}
	}

	private static boolean matchesTransformed(byte[] expected, byte[] actual, String path) throws IOException {
		try (var source = NativeImage.read(expected); var loaded = NativeImage.read(actual)) {
			if (source.getWidth() != loaded.getWidth() || source.getHeight() != loaded.getHeight()) return false;
			if (OverlayPackManager.isVillagerHoodTarget(path)) OverlayPackManager.clearVillagerHood(source);
			int[] pixels = source.getPixels();
			if (LegacyTextureFixes.isCakeSideTarget(path)) LegacyTextureFixes.shiftTopHalfDown(pixels, source.getWidth(), source.getHeight());
			return Arrays.equals(pixels, loaded.getPixels());
		}
	}
}
