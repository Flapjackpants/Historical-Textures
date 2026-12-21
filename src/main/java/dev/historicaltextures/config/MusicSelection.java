package dev.historicaltextures.config;

import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.music.MusicCatalog;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Null allowed follows the whole era. An empty set is an explicit request for silence. */
public record MusicSelection(String version, Set<String> allowed) {
	public static final MusicSelection VANILLA = new MusicSelection(null, null);

	public MusicSelection {
		if (version != null && HistoricalVersion.parseBuild(version).isEmpty()) {
			version = null;
			allowed = Set.of();
		}
		if (allowed != null) allowed = Set.copyOf(allowed);
	}

	public static MusicSelection historical(HistoricalVersion version) {
		return MusicCatalog.CURRENT.equals(version.id()) ? VANILLA : new MusicSelection(version.id(), null);
	}

	public Map<String, List<MusicCatalog.Entry>> pools(boolean hasCalm4) {
		HistoricalVersion cutoff = HistoricalVersion.parseBuild(version == null ? MusicCatalog.CURRENT : version).orElseThrow();
		return MusicCatalog.resolve(cutoff, hasCalm4, allowed);
	}

	public Set<String> paths(boolean hasCalm4) {
		return MusicCatalog.paths(pools(hasCalm4));
	}
}
