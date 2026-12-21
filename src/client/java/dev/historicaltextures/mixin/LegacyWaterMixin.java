package dev.historicaltextures.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.config.ModConfig;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashMap;
import java.util.Map;

@Mixin(FluidStateModelSet.class)
abstract class LegacyWaterMixin {
	// Before 18w15a the blue was baked into the sprite. Applying a second,
	// biome-dependent tint makes it too dark, especially along flowing faces.
	@ModifyReturnValue(method = "bake", at = @At("RETURN"))
	private static Map<Fluid, FluidModel> historicalTextures$water(Map<Fluid, FluidModel> models) {
		for (String name : new String[]{"water_flow", "water_still"}) {
			String target = "minecraft:textures/block/" + name + ".png";
			String id = ModConfig.get().getTextureChoice(target);
			var variant = HistoricalCatalog.get().textureVariant(id).orElse(null);
			if (variant == null || !variant.targets().contains(target)) return models;
			long date = HistoricalVersion.orderOf(variant.javaVersion());
			if (date < 0 || date >= HistoricalVersion.orderOf("18w15a")) return models;
		}
		var water = models.get(Fluids.WATER);
		var untinted = new FluidModel(water.layer(), water.stillMaterial(), water.flowingMaterial(), null, null);
		var result = new HashMap<>(models);
		// Still and flowing water share a baked model. 26.4 also shares the fluid ID.
		result.replaceAll((fluid, model) -> model == water ? untinted : model);
		return Map.copyOf(result);
	}
}
