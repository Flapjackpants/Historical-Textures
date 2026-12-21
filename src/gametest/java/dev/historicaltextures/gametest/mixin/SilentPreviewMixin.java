package dev.historicaltextures.gametest.mixin;

import dev.historicaltextures.client.SoundPreviewPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The preview bypasses OpenAL. Decode the actual Ogg, then silence only the test client's PCM output. */
@Mixin(SoundPreviewPlayer.class)
abstract class SilentPreviewMixin {
	@ModifyArg(method = "load", at = @At(value = "INVOKE",
			target = "Ljavax/sound/sampled/Clip;open(Ljavax/sound/sampled/AudioFormat;[BII)V"), index = 1)
	private static byte[] silence(byte[] pcm) {
		return new byte[pcm.length];
	}
}
