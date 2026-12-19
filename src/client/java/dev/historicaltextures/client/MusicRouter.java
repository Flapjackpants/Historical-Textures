package dev.historicaltextures.client;

import com.mojang.blaze3d.audio.ListenerTransform;
import dev.historicaltextures.config.ModConfig;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** Owned by one SoundEngine. Only opted-in music leaves the normal OpenAL channel path. */
public final class MusicRouter {
	private static final int MAX_STREAMS = 8;
	private final Map<SoundInstance, StreamingPlayer> streams = new IdentityHashMap<>();

	public static boolean routes(SoundInstance instance) {
		var output = ModConfig.get().musicOutput();
		if (!output.separate()) return false;
		String id = instance.getIdentifier().getPath();
		if (id.startsWith("music_disc.") || instance.getSound().getLocation().getPath().startsWith("records/")) {
			return output.includeDiscs();
		}
		return instance.getSource() == SoundSource.MUSIC || id.startsWith("music.");
	}

	public SoundEngine.PlayResult play(SoundInstance instance, SoundBufferLibrary buffers, float gain, ListenerTransform listener) {
		stop(instance);
		if (streams.size() >= MAX_STREAMS) return SoundEngine.PlayResult.NOT_STARTED;
		var output = ModConfig.get().musicOutput();
		var source = buffers.getStream(instance.getSound().getPath(), instance.isLooping() && instance.getDelay() == 0);
		var stream = new StreamingPlayer(source::join, MusicDevices.named(output.device()), 0, 0,
				error -> MusicDevices.warn(output, error));
		levels(instance, stream, gain, listener);
		streams.put(instance, stream);
		return gain == 0 ? SoundEngine.PlayResult.STARTED_SILENTLY : SoundEngine.PlayResult.STARTED;
	}

	private static void levels(SoundInstance instance, StreamingPlayer stream, float gain, ListenerTransform listener) {
		float pan = 0;
		if (!instance.isRelative() && instance.getAttenuation() == SoundInstance.Attenuation.LINEAR) {
			var source = new Vec3(instance.getX(), instance.getY(), instance.getZ());
			var delta = source.subtract(listener.position());
			float range = instance.getSound().getAttenuationDistance(instance.getVolume());
			gain *= range <= 0 ? 0 : (float) Math.max(0, 1 - delta.length() / range);
			pan = (float) Math.clamp(delta.normalize().dot(listener.right()), -1, 1);
		}
		stream.setLevels(gain, pan);
	}

	public void tick(ToDoubleFunction<SoundInstance> gain, ListenerTransform listener) {
		if (streams.isEmpty()) return;
		streams.values().removeIf(stream -> !stream.active());
		streams.forEach((instance, player) -> levels(instance, player, (float) gain.applyAsDouble(instance), listener));
	}

	public boolean active(SoundInstance instance) {
		var stream = streams.get(instance);
		return stream != null && stream.active();
	}

	public void stop(SoundInstance instance) {
		var stream = streams.remove(instance);
		if (stream != null) stream.stop();
	}

	public void stop(Identifier id, SoundSource category) {
		streams.entrySet().removeIf(entry -> {
			SoundInstance instance = entry.getKey();
			if (category != null && category != instance.getSource()) return false;
			if (id != null && !id.equals(instance.getIdentifier())) return false;
			entry.getValue().stop();
			return true;
		});
	}

	public void pauseExcept(SoundSource[] exceptions) {
		var keepPlaying = Arrays.asList(exceptions);
		streams.forEach((key, stream) -> stream.pause(!keepPlaying.contains(key.getSource())));
	}

	public void resume() {
		streams.values().forEach(stream -> stream.pause(false));
	}
}
