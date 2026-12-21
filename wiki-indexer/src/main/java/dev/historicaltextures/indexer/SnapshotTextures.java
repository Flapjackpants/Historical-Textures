package dev.historicaltextures.indexer;

import com.google.gson.JsonObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipInputStream;

/** Sparse observations between the full client archives. Only new pixels need a download. */
final class SnapshotTextures {
	private static final String ROOT = "assets/minecraft/textures/";

	@FunctionalInterface
	interface Collector {
		String add(String build, String target, BufferedImage pixels) throws Exception;
	}

	static void collect(JsonObject releases, Path cache, boolean offline, Collector collector) throws Exception {
		try (var input = new BufferedReader(new InputStreamReader(
				SnapshotTextures.class.getResourceAsStream("/snapshot-textures.txt"), StandardCharsets.UTF_8));
				var http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
			String build = null;
			String pin = null;
			Map<String, String> artwork = new LinkedHashMap<>();
			for (String line : input.lines().toList()) {
				if (line.isBlank() || line.startsWith("#")) continue;
				if (line.startsWith("@")) {
					if (!artwork.isEmpty()) readSection(http, cache, offline, pin, build, artwork, releases, collector);
					artwork.clear();
					String[] fields = line.substring(1).split("\t");
					build = fields[0];
					pin = fields.length == 2 ? fields[1] : null;
					if (!releases.has(build)) releases.add(build, new JsonObject());
				} else if (line.startsWith("=")) {
					String[] fields = line.substring(1).split("\t");
					var source = releases.getAsJsonObject(fields[0]);
					for (String path : fields[1].split(" ")) {
						String target = "minecraft:textures/" + path + ".png";
						if (source == null || !source.has(target)) throw new IOException("Missing " + fields[0] + " " + target);
						releases.getAsJsonObject(build).add(target, source.get(target));
					}
				} else {
					String[] fields = line.split(" ");
					if (pin == null || artwork.put(fields[0], fields[fields.length - 1]) != null) {
						throw new IOException("Invalid snapshot mapping " + build + " " + line);
					}
				}
			}
			if (!artwork.isEmpty()) readSection(http, cache, offline, pin, build, artwork, releases, collector);
		}
	}

	private static void readSection(HttpClient http, Path cache, boolean offline, String pin, String build,
			Map<String, String> artwork, JsonObject releases, Collector collector) throws Exception {
		// Each range starts at a local ZIP header and contains complete entries, including data descriptors.
		var images = new HashMap<String, BufferedImage>();
		for (String path : artwork.values()) {
			images.put(path.startsWith("terrain.png#") ? "terrain.png" : ROOT + path + ".png", null);
		}
		try (var zip = new ZipInputStream(new ByteArrayInputStream(section(http, cache, offline, pin)))) {
			for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (images.containsKey(entry.getName())) {
					images.put(entry.getName(), ImageIO.read(new ByteArrayInputStream(zip.readAllBytes())));
				}
			}
		}
		for (var mapping : artwork.entrySet()) {
			String path = mapping.getValue();
			boolean atlas = path.startsWith("terrain.png#");
			BufferedImage image = images.get(atlas ? "terrain.png" : ROOT + path + ".png");
			if (image == null) throw new IOException("Missing " + build + " " + path);
			if (atlas) {
				int tile = Integer.parseInt(path.substring("terrain.png#".length()));
				image = image.getSubimage(tile % 16 * 16, tile / 16 * 16, 16, 16);
			}
			String id = collector.add(build, mapping.getKey(), image);
			releases.getAsJsonObject(build).addProperty("minecraft:textures/" + mapping.getKey() + ".png", id);
		}
	}

	static byte[] section(HttpClient http, Path cache, boolean offline, String pin) throws Exception {
		String[] fields = pin.split(" ");
		String client = fields[0], hash = fields[3];
		int start = Integer.parseInt(fields[1]), end = Integer.parseInt(fields[2]);
		if (!client.matches("[a-f0-9]{40}") || !hash.matches("[a-f0-9]{40}") || start < 0 || end < start) {
			throw new IOException("Invalid client range " + pin);
		}
		Path file = cache.resolve(hash + ".part");
		var digest = MessageDigest.getInstance("SHA-1");
		if (Files.isRegularFile(file)) {
			byte[] data = Files.readAllBytes(file);
			if (data.length == end - start + 1 && hash.equals(HexFormat.of().formatHex(digest.digest(data)))) return data;
		}
		Path jar = cache.resolve(client + ".jar");
		byte[] data;
		if (Files.isRegularFile(jar)) {
			data = Arrays.copyOfRange(Files.readAllBytes(jar), start, end + 1);
		} else {
			if (offline) throw new IOException("Missing or corrupt " + file + ". Run :wiki-indexer:releaseCatalog online once.");
			var request = HttpRequest.newBuilder(URI.create("https://piston-data.mojang.com/v1/objects/" + client + "/client.jar"))
					.timeout(Duration.ofSeconds(90)).header("Range", "bytes=" + start + "-" + end).build();
			var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
			if (response.statusCode() == 206) data = response.body();
			else if (response.statusCode() == 200 && response.body().length > end) {
				data = Arrays.copyOfRange(response.body(), start, end + 1);
			} else throw new IOException("Cannot read client " + client + " (HTTP " + response.statusCode() + ")");
		}
		if (data.length != end - start + 1 || !hash.equals(HexFormat.of().formatHex(digest.digest(data)))) {
			throw new IOException("Unverified client range " + pin);
		}
		Files.write(file, data);
		return data;
	}
}
