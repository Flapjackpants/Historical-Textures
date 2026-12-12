package dev.historicaltextures.catalog;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.zip.*;

final class LocalTextureSource implements AutoCloseable {
	private static final int ENTRY_LIMIT = 100_000;
	private static final long BYTE_LIMIT = 256L * 1024 * 1024;
	private final Path directory;
	private final ZipFile zip;
	private final Set<String> names;
	private long bytesRead;
	record Stamp(String name, long size, FileTime modified) {}

	static List<Stamp> scan(Path directory) throws IOException {
		List<Stamp> result = new ArrayList<>();
		try (var paths = Files.walk(directory, 32)) {
			var iterator = paths.iterator();
			int count = 0;
			while (iterator.hasNext()) {
				Path path = iterator.next();
				if (++count > ENTRY_LIMIT) throw new IOException("Too many directory entries");
				if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue;
				String name = directory.relativize(path).toString().replace(path.getFileSystem().getSeparator(), "/");
				if (name.endsWith(".png") || name.endsWith(".png.mcmeta")) result.add(new Stamp(name, Files.size(path), Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS)));
			}
		}
		return result.stream().sorted(Comparator.comparing(Stamp::name)).toList();
	}

	LocalTextureSource(Path path) throws IOException {
		if (Files.isSymbolicLink(path)) throw new IOException("Symlink pack");
		directory = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) ? path : null;
		zip = directory == null ? new ZipFile(path.toFile()) : null;
		names = new TreeSet<>();
		try {
			if (zip == null) for (Stamp stamp : scan(directory)) names.add(stamp.name());
			else {
				if (zip.size() > ENTRY_LIMIT) throw new IOException("Too many archive entries");
				var entries = zip.entries();
				while (entries.hasMoreElements()) {
					var entry = entries.nextElement();
					if (!names.add(entry.getName())) throw new IOException("Duplicate archive entry: " + entry.getName());
				}
			}
		} catch (IOException | RuntimeException exception) { close(); throw exception; }
	}
	Set<String> names() { return names; }
	void validatePack() throws IOException {
		long remaining = BYTE_LIMIT;
		for (String name : names) {
			String checked = name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
			if (!LocalTextureArchive.safe(checked)) throw new IOException("Unsafe pack path: " + name);
			if (zip != null) {
				long size = zip.getEntry(name).getSize();
				if (size < 0 || size > remaining) throw new IOException("Invalid or oversized resource pack");
				remaining -= size;
			}
		}
		if (directory != null) {
			try (var paths = Files.walk(directory, 32)) {
				var iterator = paths.iterator();
				int count = 0;
				while (iterator.hasNext()) {
					Path path = iterator.next();
					if (++count > ENTRY_LIMIT) throw new IOException("Too many directory entries");
					if (Files.isSymbolicLink(path)) throw new IOException("Symlink pack entry");
					if (!path.equals(directory) && (!LocalTextureArchive.safe(directory.relativize(path).toString().replace(path.getFileSystem().getSeparator(), "/"))
							|| directory.relativize(path).getNameCount() >= 32 && Files.isDirectory(path))) throw new IOException("Unsafe pack directory");
				}
			} catch (java.io.UncheckedIOException exception) { throw exception.getCause(); }
		}
	}
	boolean contains(String name) { return names.contains(name); }
	byte[] bytes(String name, int limit) throws IOException {
		if (!contains(name)) throw new IOException("Missing texture entry");
		if (zip != null) return counted(LocalTextureArchive.bytes(zip, zip.getEntry(name), limit));
		Path path = directory.resolve(name);
		for (Path part = path; !part.equals(directory); part = part.getParent()) {
			if (Files.isSymbolicLink(part)) throw new IOException("Symlink texture");
		}
		if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > limit) throw new IOException("Invalid texture size");
		try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
			byte[] bytes = input.readNBytes(limit + 1);
			if (bytes.length > limit) throw new IOException("Texture size limit");
			return counted(bytes);
		}
	}
	private byte[] counted(byte[] bytes) throws IOException {
		bytesRead += bytes.length;
		if (bytesRead > BYTE_LIMIT) throw new LocalTextureArchive.ArchiveReadException("Texture input byte limit exceeded", null);
		return bytes;
	}
	@Override public void close() throws IOException { if (zip != null) zip.close(); }
}
