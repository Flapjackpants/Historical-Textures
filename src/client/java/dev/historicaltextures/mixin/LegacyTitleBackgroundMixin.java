package dev.historicaltextures.mixin;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.config.ModConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Panorama;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Panorama.class)
abstract class LegacyTitleBackgroundMixin {
	// The original title screen tiled a darkened 32-pixel dirt texture. Keep
	// it in the same six-face selection so changing panoramas also clears it.
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void historicalTextures$background(GuiGraphicsExtractor graphics, int width, int height, CallbackInfo ci) {
		String face = "minecraft:textures/gui/title/background/panorama_0.png";
		String choice = ModConfig.get().getTextureChoice(face);
		if (choice == null || !choice.startsWith("release_")) return;
		var variant = HistoricalCatalog.get().textureVariant(choice).orElse(null);
		if (variant == null || !variant.targets().contains(face)
				|| HistoricalVersion.orderOf(variant.javaVersion()) >= HistoricalVersion.orderOf("Beta 1.8")) return;
		Identifier tile = Identifier.parse(face);
		for (int y = 0; y < height; y += 32) {
			for (int x = 0; x < width; x += 32) {
				graphics.blit(RenderPipelines.GUI_TEXTURED, tile, x, y, 0, 0, 32, 32, 32, 32, 0xff404040);
			}
		}
		ci.cancel();
	}
}
