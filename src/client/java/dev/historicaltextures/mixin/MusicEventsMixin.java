package dev.historicaltextures.mixin;

import dev.historicaltextures.client.MusicPlayback;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public abstract class MusicEventsMixin {
	@Inject(method = "getSoundEvent", at = @At("HEAD"), cancellable = true)
	private void historicalTextures$music(Identifier id, CallbackInfoReturnable<WeighedSoundEvents> result) {
		WeighedSoundEvents pool = MusicPlayback.override(id);
		if (pool != null) result.setReturnValue(pool);
	}
}
