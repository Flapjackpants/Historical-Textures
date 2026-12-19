package dev.historicaltextures.client;

import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.music.MusicCatalog;
import dev.historicaltextures.music.VorbisDuration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;

import javax.sound.sampled.AudioSystem;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;

final class MusicPreview {
	private final IoSupplier<InputStream> source;
	private final SoundSource category;
	private volatile float duration;
	private volatile boolean failed;
	private StreamingPlayer player;
	private float offset;

	MusicPreview(MusicCatalog.Track track) throws IOException {
		category = track.disc() ? SoundSource.RECORDS : SoundSource.MUSIC;
		if (track.path().equals(MusicCatalog.CALM4)) {
			var catalog = HistoricalCatalog.get();
			String asset = catalog.soundVariant("calm4_ogg").orElseThrow().assetPath();
			source = () -> catalog.openAsset(asset);
		} else {
			var id = Identifier.withDefaultNamespace("sounds/" + track.path() + ".ogg");
			source = Minecraft.getInstance().getResourceManager().getResourceOrThrow(id)::open;
		}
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
		player = new StreamingPlayer(() -> {
			InputStream input = source.get();
			try {
				return new JOrbisAudioStream(input);
			} catch (IOException | RuntimeException exception) {
				input.close();
				throw exception;
			}
		}, AudioSystem::getSourceDataLine, offset, client.options.getFinalSoundSourceVolume(category), this::fail);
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
