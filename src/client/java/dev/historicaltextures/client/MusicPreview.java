package dev.historicaltextures.client;

import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.music.VorbisDuration;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;

import javax.sound.sampled.AudioSystem;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;

final class MusicPreview {
	private final IoSupplier<InputStream> source;
	private final SoundSource category;
	private volatile float duration;
	private volatile boolean failed;
	private StreamingPlayer player;
	private float offset;

	MusicPreview(IoSupplier<InputStream> source, boolean disc) {
		this.source = source;
		category = disc ? SoundSource.RECORDS : SoundSource.MUSIC;
		CompletableFuture.runAsync(() -> {
			try (InputStream input = source.get()) {
				duration = VorbisDuration.seconds(input);
			} catch (Exception exception) {
				fail(exception);
			}
		}, Util.nonCriticalIoPool());
	}

	private void fail(Exception error) {
		failed = true;
		HistoricalTextures.LOGGER.warn("Could not preview music", error);
	}

	private void play() {
		var client = Minecraft.getInstance();
		client.getMusicManager().stopPlaying();
		var settings = ModConfig.get().musicOutput();
		boolean separate = settings.routes(category == SoundSource.RECORDS);
		StreamingPlayer.Output output = separate ? MusicDevices.named(settings.device()) : AudioSystem::getSourceDataLine;
		player = new StreamingPlayer(() -> MusicLibrary.decode(source), output, offset,
				client.options.getFinalSoundSourceVolume(category), error -> {
			if (separate) MusicDevices.warn(settings, error);
			fail(error);
		});
	}

	void toggle() {
		if (player != null && player.active()) {
			player.pause(player.playing());
		} else {
			if (player != null || offset >= duration) offset = 0;
			play();
		}
	}

	void seek(float fraction) {
		boolean resume = playing();
		stop();
		offset = fraction * duration;
		if (resume && fraction < 1) play();
	}

	void stop() {
		if (player != null) player.stop();
		player = null;
	}

	boolean loaded() { return !failed; }
	boolean playing() { return player != null && player.playing(); }
	float duration() { return duration; }
	float position() { return player == null ? offset : player.active() ? player.position() : duration; }
}
