package dev.historicaltextures.client;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.TextureTargetRegistry;
import dev.historicaltextures.music.MusicCatalog;
import net.minecraft.network.chat.Component;

public final class MusicLibrary {
	private MusicLibrary() {}

	public static boolean hasCalm4() {
		return HistoricalCatalog.get().soundVariant("calm4_ogg").isPresent();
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
