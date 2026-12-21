package dev.historicaltextures.indexer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class SnapshotTexturesTest {
	@Test
	void cachedSectionsAndFullClientsBothRequireThePinnedBytes(@TempDir Path cache) throws Exception {
		byte[] expected = {2, 3, 4};
		String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(expected));
		String client = "a".repeat(40);
		String pin = client + " 1 3 " + hash;
		Path part = cache.resolve(hash + ".part");
		Files.write(part, new byte[]{2, 0, 4});
		assertThrows(IOException.class, () -> SnapshotTextures.section(null, cache, true, pin));
		Path archive = cache.resolve(client + ".jar");
		Files.write(archive, new byte[]{1, 2, 3, 4, 5});
		assertArrayEquals(expected, SnapshotTextures.section(null, cache, true, pin));
		Files.delete(archive);
		assertArrayEquals(expected, SnapshotTextures.section(null, cache, true, pin));
		Files.delete(part);
		Files.write(archive, new byte[]{1, 2, 0, 4, 5});
		assertThrows(IOException.class, () -> SnapshotTextures.section(null, cache, true, pin));
	}
}
