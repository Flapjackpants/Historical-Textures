package dev.historicaltextures.client;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.TextureTargetRegistry;
import dev.historicaltextures.music.MusicCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.IOException;
import java.io.InputStream;

public final class MusicLibrary {
	private MusicLibrary() {}

	public static boolean hasCalm4() {
		return HistoricalCatalog.get().soundVariant("calm4_ogg").isPresent();
	}

	static IoSupplier<InputStream> source(MusicCatalog.Track track) throws IOException {
		if (track.path().equals(MusicCatalog.CALM4)) return calm4();
		var id = Identifier.withDefaultNamespace("sounds/" + track.path() + ".ogg");
		return Minecraft.getInstance().getResourceManager().getResourceOrThrow(id)::open;
	}

	public static IoSupplier<InputStream> calm4() throws IOException {
		var variant = HistoricalCatalog.get().soundVariant("calm4_ogg")
				.orElseThrow(() -> new IOException("Missing Calm4 resource"));
		return catalogSource(variant.assetPath());
	}

	static IoSupplier<InputStream> catalogSource(String asset) {
		var catalog = HistoricalCatalog.get();
		return () -> {
			InputStream input = catalog.openAsset(asset);
			if (input == null) throw new IOException("Missing music resource " + asset);
			return input;
		};
	}

	public static JOrbisAudioStream decode(IoSupplier<InputStream> source) throws IOException {
		InputStream input = source.get();
		try {
			return new JOrbisAudioStream(input);
		} catch (IOException | RuntimeException error) {
			try { input.close(); } catch (IOException close) { error.addSuppressed(close); }
			throw error;
		}
	}

	public static String label(MusicCatalog.Track track) {
		if (track.path().equals(MusicCatalog.CALM4)) return "Notch - Magnetic Circuit (Calm4)";
		return Component.translatableWithFallback(track.translationKey(), TextureTargetRegistry.humanize(track.name())).getString();
	}

	public static String contextName(String event) {
		if (event.startsWith("music_disc.")) return "Jukebox";
		return switch (event) {
			case "music.game" -> "Overworld";
			case "music.credits" -> "End credits";
			case "music.dragon" -> "Ender Dragon";
			case "music.under_water" -> "Underwater";
			case "music.end" -> "The End";
			default -> (event.startsWith("music.nether.") ? "Nether / " : "")
					+ TextureTargetRegistry.humanize(event.substring(event.lastIndexOf('.') + 1));
		};
	}
}
