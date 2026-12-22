package dev.historicaltextures.client;

import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.MusicOutput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class MusicDevices {
	private static final SystemToast.SystemToastId DEVICE_WARNING = new SystemToast.SystemToastId();
	private static boolean warned;

	private MusicDevices() {}

	/** The saved choice, or the headphones found by automatic recording. */
	public static MusicOutput output() {
		var saved = ModConfig.get().musicOutput();
		String headphones = RecordingDevice.headphones();
		return headphones == null ? saved : new MusicOutput(true, headphones, saved.includeDiscs());
	}

	// A default-device alias could move to the recorded output. Duplicate names are ambiguous too.
	private static Map<String, Mixer.Info> uniqueOutputs() {
		Map<String, Mixer.Info> outputs = new HashMap<>();
		for (Mixer.Info info : AudioSystem.getMixerInfo()) {
			String name = info.getName();
			if (name.isBlank() || name.equals(RecordingDevice.NAME) || name.toLowerCase(Locale.ROOT).startsWith("default")
					|| name.equalsIgnoreCase("Primary Sound Driver")) continue;
			try {
				if (AudioSystem.getMixer(info).isLineSupported(new Line.Info(SourceDataLine.class))) {
					outputs.put(name, outputs.containsKey(name) ? null : info);
				}
			} catch (IllegalArgumentException ignored) {
				// Device was unplugged between enumeration and lookup.
			}
		}
		outputs.values().removeIf(java.util.Objects::isNull);
		return outputs;
	}

	public static List<String> names() {
		return uniqueOutputs().keySet().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
	}

	static StreamingPlayer.Output named(String name) {
		return format -> {
			Mixer.Info info = uniqueOutputs().get(name);
			if (info == null) throw new LineUnavailableException("Music device unavailable: " + name);
			return AudioSystem.getSourceDataLine(format, info);
		};
	}

	static void warn(MusicOutput output, Exception error) {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			if (warned || !output.equals(output())) return;
			warned = true;
			HistoricalTextures.LOGGER.warn("Music muted: could not stream to {}", output.device(), error);
			SystemToast.addOrUpdate(client.gui.toastManager(), DEVICE_WARNING,
					Component.literal("Music muted"), Component.literal("Check the selected music output."));
		});
	}

	public static void apply(MusicOutput saved, boolean automatic) {
		var config = ModConfig.get();
		boolean automaticChanged = config.automaticRecording() != automatic;
		if (config.musicOutput().equals(saved) && !automaticChanged) return;
		var previous = output();
		var client = Minecraft.getInstance();
		SoundPreviewPlayer.stop();
		var sounds = client.getSoundManager();
		config.setMusicOutput(saved);
		config.setAutomaticRecording(automatic);
		config.save();
		if (automaticChanged) {
			client.getMusicManager().stopPlaying();
			sounds.reload();
		}
		var output = output();
		boolean deviceChanged = !previous.device().equals(output.device());
		if (previous.separate() != output.separate() || output.separate() && deviceChanged) {
			client.getMusicManager().stopPlaying();
			sounds.stop(null, SoundSource.MUSIC);
		}
		if (previous.routes(true) != output.routes(true) || output.routes(true) && deviceChanged) {
			for (var id : sounds.getAvailableSounds()) {
				if (id.getPath().startsWith("music_disc.")) sounds.stop(id, null);
			}
		}
		warned = false;
		if (output.separate() && !names().contains(output.device())) warn(output, new LineUnavailableException());
	}

	/** A short test chime goes only to the chosen hardware, never the system default. */
	public static CompletableFuture<Void> test(String device) {
		return CompletableFuture.runAsync(() -> {
			AudioFormat format = new AudioFormat(44100, 16, 2, true, false);
			try (var line = named(device).open(format)) {
				line.open(format);
				line.start();
				byte[] bytes = new byte[44100 / 2 * 4];
				for (int i = 0; i < bytes.length / 4; i++) {
					double t = i / 44100.0;
					double envelope = Math.min(1, Math.min(t, 0.5 - t) * 40);
					int sample = (int) (3000 * envelope * Math.sin(2 * Math.PI * (t < 0.25 ? 440 : 660) * t));
					bytes[i * 4] = bytes[i * 4 + 2] = (byte) sample;
					bytes[i * 4 + 1] = bytes[i * 4 + 3] = (byte) (sample >> 8);
				}
				line.write(bytes, 0, bytes.length);
				line.drain();
			} catch (LineUnavailableException exception) {
				throw new CompletionException(exception);
			}
		});
	}
}
