package dev.historicaltextures.client;

import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.MusicSelection;
import dev.historicaltextures.music.MusicCatalog;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.valueproviders.ConstantFloat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Replace only the music event's choices. Vanilla still schedules, streams and spatializes each sound. */
public final class MusicPlayback {
	public static final Identifier LEGACY = Identifier.fromNamespaceAndPath(HistoricalTextures.MOD_ID, MusicCatalog.CALM4);
	private static MusicSelection cached;
	private static boolean cachedLegacy;
	private static final Map<String, WeighedSoundEvents> events = new HashMap<>();

	private MusicPlayback() {}

	public static WeighedSoundEvents override(Identifier id) {
		String name = id.getPath();
		if (!id.getNamespace().equals("minecraft") || !(name.startsWith("music.") || name.startsWith("music_disc."))) {
			return null;
		}
		MusicSelection selection = ModConfig.get().music();
		if (selection.equals(MusicSelection.VANILLA)) return null;
		boolean legacy = MusicLibrary.hasCalm4();
		if (!selection.equals(cached) || cachedLegacy != legacy) {
			events.clear();
			selection.pools(legacy).forEach((key, entries) ->
					events.put(key, pool(Identifier.withDefaultNamespace(key), entries)));
			cached = selection;
			cachedLegacy = legacy;
		}
		return events.computeIfAbsent(name, key -> pool(id, List.of()));
	}

	private static WeighedSoundEvents pool(Identifier event, List<MusicCatalog.Entry> entries) {
		WeighedSoundEvents pool = new WeighedSoundEvents(event, null);
		if (entries.isEmpty()) pool.addSound(SoundManager.INTENTIONALLY_EMPTY_SOUND);
		for (var entry : entries) {
			String path = entry.track().path();
			Identifier file = path.equals(MusicCatalog.CALM4) ? LEGACY : Identifier.withDefaultNamespace(path);
			pool.addSound(new Sound(file, ConstantFloat.of(entry.volume()), ConstantFloat.of(1),
					entry.weight(), Sound.Type.FILE, true, false, 16));
		}
		return pool;
	}
}
