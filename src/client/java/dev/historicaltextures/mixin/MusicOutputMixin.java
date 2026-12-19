package dev.historicaltextures.mixin;

import com.mojang.blaze3d.audio.ListenerTransform;
import dev.historicaltextures.client.MusicRouter;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
public abstract class MusicOutputMixin {
	@Shadow @Final private SoundBufferLibrary soundBuffers;
	@Shadow protected abstract float calculateVolume(SoundInstance instance);
	@Shadow public abstract ListenerTransform getListenerTransform();
	@Unique private final MusicRouter historicalTextures$router = new MusicRouter();

	// By this point vanilla has resolved the actual track, checked silence and notified listeners.
	@Inject(method = "play", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/ChannelAccess;createHandle(Lcom/mojang/blaze3d/audio/Library$Pool;)Ljava/util/concurrent/CompletableFuture;"), cancellable = true)
	private void historicalTextures$route(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> result) {
		if (MusicRouter.routes(instance)) {
			result.setReturnValue(historicalTextures$router.play(instance, soundBuffers, calculateVolume(instance), getListenerTransform()));
		}
	}

	@Inject(method = "isActive", at = @At("HEAD"), cancellable = true)
	private void historicalTextures$active(SoundInstance instance, CallbackInfoReturnable<Boolean> result) {
		if (historicalTextures$router.active(instance)) result.setReturnValue(true);
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void historicalTextures$tick(boolean paused, CallbackInfo callback) {
		historicalTextures$router.tick(this::calculateVolume, getListenerTransform());
	}

	@Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
	private void historicalTextures$stop(SoundInstance instance, CallbackInfo callback) {
		historicalTextures$router.stop(instance);
	}

	@Inject(method = "stop(Lnet/minecraft/resources/Identifier;Lnet/minecraft/sounds/SoundSource;)V", at = @At("HEAD"))
	private void historicalTextures$stopMatching(Identifier id, SoundSource source, CallbackInfo callback) {
		historicalTextures$router.stop(id, source);
	}

	@Inject(method = {"stopAll", "emergencyShutdown"}, at = @At("HEAD"))
	private void historicalTextures$clear(CallbackInfo callback) {
		historicalTextures$router.stop(null, null);
	}

	@Inject(method = "pauseAllExcept", at = @At("HEAD"))
	private void historicalTextures$pause(SoundSource[] exceptions, CallbackInfo callback) {
		historicalTextures$router.pauseExcept(exceptions);
	}

	@Inject(method = "resume", at = @At("HEAD"))
	private void historicalTextures$resume(CallbackInfo callback) {
		historicalTextures$router.resume();
	}
}
