package dev.historicaltextures.mixin;

import dev.historicaltextures.client.MusicLibrary;
import dev.historicaltextures.client.MusicPlayback;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

@Mixin(SoundBufferLibrary.class)
public abstract class LegacyMusicStreamMixin {
	@Inject(method = "getStream", at = @At("HEAD"), cancellable = true)
	private void historicalTextures$legacyMusic(Identifier file, boolean loop,
			CallbackInfoReturnable<CompletableFuture<AudioStream>> result) {
		if (!file.equals(Sound.SOUND_LISTER.idToFile(MusicPlayback.LEGACY))) return;
		result.setReturnValue(CompletableFuture.supplyAsync(() -> {
			try {
				return MusicLibrary.decode(MusicLibrary.calm4());
			} catch (IOException exception) {
				throw new CompletionException(exception);
			}
		}, Util.nonCriticalIoPool()));
	}
}
