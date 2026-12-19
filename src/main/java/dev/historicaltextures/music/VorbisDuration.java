package dev.historicaltextures.music;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Read the Vorbis sample rate and last Ogg granule, skipping the compressed audio payload. */
public final class VorbisDuration {
	private VorbisDuration() {}

	public static float seconds(InputStream input) throws IOException {
		var data = new DataInputStream(new BufferedInputStream(input));
		int rate = 0;
		long samples = 0;
		while (true) {
			if (data.readInt() != 0x4f676753 || data.readUnsignedByte() != 0) throw new IOException("Invalid Ogg page");
			int flags = data.readUnsignedByte();
			long granule = Long.reverseBytes(data.readLong());
			if (granule >= 0) samples = granule;
			data.skipNBytes(12);
			int segments = data.readUnsignedByte();
			int size = 0;
			for (int i = 0; i < segments; i++) size += data.readUnsignedByte();
			if (rate == 0) {
				if (size < 16 || data.readUnsignedByte() != 1 || data.readInt() != 0x766f7262
						|| data.readUnsignedShort() != 0x6973) throw new IOException("Missing Vorbis header");
				data.skipNBytes(5);
				rate = Integer.reverseBytes(data.readInt());
				if (rate <= 0) throw new IOException("Invalid sample rate");
				size -= 16;
			}
			data.skipNBytes(size);
			if ((flags & 4) != 0) return (float) samples / rate;
		}
	}
}
