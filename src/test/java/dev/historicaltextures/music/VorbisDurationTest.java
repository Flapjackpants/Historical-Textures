package dev.historicaltextures.music;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class VorbisDurationTest {
	@Test
	void readsGranuleAndRateAcrossPagesWithoutDecodingSamples() throws IOException {
		ByteBuffer data = ByteBuffer.allocate(72).order(ByteOrder.LITTLE_ENDIAN);
		page(data, 2, 0, 16);
		data.put(new byte[]{1, 'v', 'o', 'r', 'b', 'i', 's'}).putInt(0).put((byte) 2).putInt(48000);
		page(data, 4, 120000, 0);
		assertEquals(2.5f, VorbisDuration.seconds(new ByteArrayInputStream(data.array())));
		assertThrows(IOException.class, () -> VorbisDuration.seconds(new ByteArrayInputStream(data.array(), 0, 71)));
	}

	private static void page(ByteBuffer data, int flags, long samples, int size) {
		data.put(new byte[]{'O', 'g', 'g', 'S', 0, (byte) flags}).putLong(samples).put(new byte[12]).put((byte) 1).put((byte) size);
	}
}
