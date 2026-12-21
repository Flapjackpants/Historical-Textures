package dev.historicaltextures.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.historicaltextures.catalog.LegacyChest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChestRenderer.class)
abstract class LegacyChestMixin {
	@Inject(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/ChestRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At("HEAD"), cancellable = true)
	private void historicalTextures$skipLid(ChestRenderState state, PoseStack poses, SubmitNodeCollector collector,
			CameraRenderState camera, CallbackInfo ci) {
		if (state.blockEntityType != BlockEntityTypes.CHEST) return;
		// Check the actual baked model. A pending preset, failed reload or another
		// pack overriding our model must never make a normal chest disappear.
		var sprite = Minecraft.getInstance().getModelManager().getBlockStateModelSet()
				.getParticleMaterial(Blocks.CHEST.defaultBlockState()).sprite().contents().name();
		if (sprite.getPath().equals(LegacyChest.PREFIX + "side") && sprite.getNamespace().equals("minecraft")) ci.cancel();
	}
}
