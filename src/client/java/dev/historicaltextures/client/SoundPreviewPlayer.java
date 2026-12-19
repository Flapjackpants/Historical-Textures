package dev.historicaltextures.client;

import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.music.MusicCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.sounds.SoundSource;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import java.io.IOException;
import java.nio.ByteBuffer;

public final class SoundPreviewPlayer {
	private static Clip clip;
	private static MusicPreview music;
	private static AudioFormat format;
	private static String loadedVariantId;
	private static String failedKey;

	private SoundPreviewPlayer() {
	}

	public static synchronized boolean loadMusic(MusicCatalog.Track track) {
		if (music != null && track.path().equals(loadedVariantId)) return music.loaded();
		if (track.path().equals(failedKey)) return false;
		stop();
		try {
			music = new MusicPreview(MusicLibrary.source(track), track.disc());
			loadedVariantId = track.path();
			failedKey = null;
			return true;
		} catch (IOException exception) {
			failedKey = track.path();
			HistoricalTextures.LOGGER.warn("Failed to open music preview {}", track.path(), exception);
			return false;
		}
	}

	public static synchronized boolean musicPlaying() {
		return music != null && music.playing();
	}

	public static synchronized boolean load(String variantId, String assetPath) {
		if (variantId == null) {
			stop();
			return false;
		}
		if (variantId.equals(loadedVariantId)) {
			return music != null ? music.loaded() : clip != null;
		}
		String key = variantId + "|" + assetPath;
		if (key.equals(failedKey)) {
			return false;
		}
		stop();
		// Some older wiki catalogs also expose music events in the Sounds tab.
		String event = HistoricalCatalog.get().soundVariant(variantId).map(v -> v.soundEvent()).orElse("");
		if (event.startsWith("music.") || event.startsWith("music_disc.")) {
			music = new MusicPreview(MusicLibrary.catalogSource(assetPath), event.startsWith("music_disc."));
			loadedVariantId = variantId;
			failedKey = null;
			return true;
		}
		try {
			byte[] bytes;
			AudioFormat decodedFormat;
			try (JOrbisAudioStream stream = MusicLibrary.decode(MusicLibrary.catalogSource(assetPath))) {
				decodedFormat = stream.getFormat();
				ByteBuffer buffer = stream.readAll();
				bytes = new byte[buffer.remaining()];
				buffer.get(bytes);
			}
			Clip newClip = AudioSystem.getClip();
			newClip.open(decodedFormat, bytes, 0, bytes.length);
			clip = newClip;
			format = decodedFormat;
			loadedVariantId = variantId;
			failedKey = null;
			applyVolume();
			return true;
		} catch (IOException | LineUnavailableException | IllegalArgumentException | NullPointerException e) {
			failedKey = key;
			HistoricalTextures.LOGGER.warn("Failed to preview sound {}: {}", variantId, e.toString());
			return false;
		}
	}

	public static synchronized void toggle() {
		if (music != null) {
			music.toggle();
			return;
		}
		if (clip == null) {
			return;
		}
		if (clip.isRunning()) {
			clip.stop();
			return;
		}
		applyVolume();
		if (clip.getFrameLength() > 0 && clip.getFramePosition() >= clip.getFrameLength()) {
			clip.setFramePosition(0);
		}
		clip.start();
	}

	public static synchronized void seek(float fraction) {
		float clamped = Math.clamp(fraction, 0, 1);
		if (music != null) music.seek(clamped);
		else if (clip != null) clip.setFramePosition(Math.round(clamped * clip.getFrameLength()));
	}

	public static synchronized void stop() {
		if (music != null) {
			music.stop();
			music = null;
		}
		if (clip != null) {
			clip.stop();
			clip.close();
			clip = null;
		}
		format = null;
		loadedVariantId = null;
	}

	public static synchronized boolean isLoaded(String variantId) {
		return (clip != null || music != null) && variantId != null && variantId.equals(loadedVariantId);
	}

	public static synchronized boolean isPlaying() {
		return music != null ? music.playing() : clip != null && clip.isRunning();
	}

	public static synchronized float positionSeconds() {
		if (music != null) return music.position();
		if (clip == null || format == null) {
			return 0.0f;
		}
		return clip.getFramePosition() / format.getFrameRate();
	}

	public static synchronized float durationSeconds() {
		if (music != null) return music.duration();
		if (clip == null || format == null) {
			return 0.0f;
		}
		return clip.getFrameLength() / format.getFrameRate();
	}

	private static void applyVolume() {
		if (clip == null) {
			return;
		}
		try {
			FloatControl control = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
			Minecraft minecraft = Minecraft.getInstance();
			float volume = minecraft != null
					? minecraft.options.getFinalSoundSourceVolume(SoundSource.MASTER)
					: 1.0f;
			float gainDb = (float) (20.0 * Math.log10(Math.max(volume, 0.0001)));
			control.setValue(Math.min(Math.max(gainDb, control.getMinimum()), control.getMaximum()));
		} catch (IllegalArgumentException | ClassCastException ignored) {
		}
	}
}
