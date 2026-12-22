package dev.historicaltextures.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.audio.Library;
import dev.historicaltextures.client.RecordingDevice;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
public abstract class RecordingDeviceMixin {
	private static final String INIT = "Lcom/mojang/blaze3d/audio/Library;init(Ljava/lang/String;Lcom/mojang/blaze3d/audio/DeviceList;Z)V";
	@Shadow @Final private Library library;

	@ModifyArg(method = "loadLibrary", at = @At(value = "INVOKE", target = INIT), index = 0)
	private String historicalTextures$choose(String preferred) {
		return RecordingDevice.choose(preferred);
	}

	@Inject(method = "loadLibrary", at = @At(value = "INVOKE", target = INIT, shift = At.Shift.AFTER))
	private void historicalTextures$opened(CallbackInfo callback) {
		RecordingDevice.opened(library.currentDeviceName());
	}

	@ModifyExpressionValue(method = "shouldChangeDevice", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/audio/DeviceList;defaultDevice()Ljava/lang/String;"))
	private String historicalTextures$expectedDefault(String current) {
		return RecordingDevice.expectedDefault(current);
	}
}
