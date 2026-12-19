package dev.historicaltextures.client;

import net.minecraft.client.sounds.AudioStream;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import java.io.IOException;
import java.nio.ByteOrder;
import java.util.function.Consumer;

/** One bounded PCM stream. Decoding, seeking and audio-device I/O stay off the render thread. */
final class StreamingPlayer {
	@FunctionalInterface
	interface Source {
		AudioStream open() throws IOException;
	}

	@FunctionalInterface
	interface Output {
		SourceDataLine open(AudioFormat format) throws LineUnavailableException;
	}

	private volatile boolean stopped;
	private volatile boolean paused;
	private volatile float position;
	private volatile float gain;
	private volatile float pan;

	StreamingPlayer(Source source, Output output, float start, float volume, Consumer<Exception> failure) {
		position = start;
		gain = volume;
		Thread.ofPlatform().daemon().name("Historical Textures music").start(() -> {
			try (AudioStream stream = source.open()) {
				if (!stopped) pump(stream, output, start);
			} catch (Exception exception) {
				if (!stopped) failure.accept(exception);
			} finally {
				stopped = true;
			}
		});
	}

	void setLevels(float volume, float balance) {
		gain = volume;
		pan = balance;
	}

	void pause(boolean value) { paused = value; }
	void stop() { stopped = true; }
	boolean active() { return !stopped; }
	boolean playing() { return !paused && !stopped; }
	float position() { return position; }

	private void pump(AudioStream stream, Output output, float start) throws IOException, LineUnavailableException, InterruptedException {
		AudioFormat format = stream.getFormat();
		int channels = format.getChannels();
		if (format.getSampleSizeInBits() != 16 || channels < 1 || channels > 2 || format.isBigEndian()) {
			throw new IOException("Expected 16-bit little-endian mono or stereo audio");
		}
		float rate = format.getSampleRate();
		int frameSize = format.getFrameSize();
		long skip = (long) (start * rate);
		AudioFormat stereo = new AudioFormat(rate, 16, 2, true, false);
		try (SourceDataLine line = output.open(stereo)) {
			if (stopped) return;
			line.open(stereo, Math.round(rate / 10) * 4);
			line.start();
			byte[] bytes = new byte[8192];
			long stalled = 0;
			while (!stopped) {
				var pcm = stream.read(4096).order(ByteOrder.LITTLE_ENDIAN);
				if (!pcm.hasRemaining()) break;
				int discard = (int) Math.min(skip, pcm.remaining() / frameSize);
				pcm.position(pcm.position() + discard * frameSize);
				skip -= discard;
				while (pcm.remaining() >= frameSize && !stopped) {
					if (paused) {
						line.stop();
						stalled = 0;
						while (paused && !stopped) Thread.sleep(10);
						if (stopped) return;
						line.start();
					}
					int frames = Math.min(Math.min(pcm.remaining() / frameSize, bytes.length / 4), line.available() / 4);
					if (!line.isOpen()) throw new IOException("Music output closed");
					if (frames == 0) {
						if (stalled == 0) stalled = System.nanoTime();
						if (System.nanoTime() - stalled > 2_000_000_000L) throw new IOException("Music output stopped responding");
						Thread.sleep(5);
						continue;
					}
					stalled = 0;
					float left = gain * Math.min(1, 1 - pan);
					float right = gain * Math.min(1, 1 + pan);
					for (int i = 0; i < frames; i++) {
						short a = pcm.getShort();
						short b = channels == 2 ? pcm.getShort() : a;
						int l = Math.round(a * left);
						int r = Math.round(b * right);
						bytes[i * 4] = (byte) l;
						bytes[i * 4 + 1] = (byte) (l >> 8);
						bytes[i * 4 + 2] = (byte) r;
						bytes[i * 4 + 3] = (byte) (r >> 8);
					}
					if (line.write(bytes, 0, frames * 4) != frames * 4) throw new IOException("Music output interrupted");
					position = start + line.getLongFramePosition() / rate;
				}
			}
			if (!stopped) line.drain();
			line.stop();
			line.flush();
		}
	}
}
