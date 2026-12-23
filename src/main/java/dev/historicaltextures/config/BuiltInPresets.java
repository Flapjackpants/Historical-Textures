package dev.historicaltextures.config;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.catalog.HappyGhastLayers;
import dev.historicaltextures.catalog.CatalogEdition;
import dev.historicaltextures.catalog.LegacyBabies;
import dev.historicaltextures.catalog.LegacyChest;
import dev.historicaltextures.catalog.PocketBlocks;
import dev.historicaltextures.catalog.ReleaseTimeline;
import dev.historicaltextures.catalog.SoundFolders;
import dev.historicaltextures.catalog.SoundVariant;
import dev.historicaltextures.catalog.TextureVariant;
import dev.historicaltextures.music.MusicCatalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class BuiltInPresets {
	public static final List<String> CUTOFFS = List.of(
			"Alpha v1.2.6",
			"Beta 1.7.3",
			"1.2.5",
			"1.4.7",
			"1.6.4",
			"1.8.9",
			"1.12.2",
			"1.13.2"
	);

	// Offer both the first build with each song and familiar releases, even without texture archives.
	public static final List<String> MUSIC_MILESTONES = Stream.of(
			CUTOFFS.stream(),
			MusicCatalog.tracks(false).stream().map(MusicCatalog.Track::since),
			Stream.of("0.0.23a", "1.0", "1.7.3", "1.7.4", "1.16", "1.18", "1.19", "1.20", "1.21",
					"1.21.6", "1.21.7", "26.2", MusicCatalog.CURRENT)
	).flatMap(stream -> stream).distinct().sorted(Comparator.comparingLong(HistoricalVersion::orderOf)).toList();

	private static final Pattern JE_TAG = Pattern.compile("JE(\\d+)");
	private static final Pattern RANGE = Pattern.compile("^(.+?)\\s+[–-]\\s+(.+?)$");
	private static final long UNDATED_SOUNDS_END = HistoricalVersion.orderOf("1.9");
	private static final long SPAWN_EGG_REDESIGN = HistoricalVersion.orderOf("25w08a");

	private BuiltInPresets() {
	}

	public static List<Preset> create(List<TextureVariant> textures, List<SoundVariant> sounds) {
		return create(textures, sounds, Map.of());
	}

	private static List<Preset> create(List<TextureVariant> textures, List<SoundVariant> sounds,
			Map<String, Map<String, String>> releases) {
		List<Preset> presets = new ArrayList<>();
		for (String cutoff : CUTOFFS) {
			presets.add(resolve(textures, sounds, releases, HistoricalVersion.parse(cutoff).orElseThrow()));
		}
		return List.copyOf(presets);
	}

	public static Preset resolve(HistoricalCatalog catalog, HistoricalVersion version) {
		return resolve(catalog.textureVariants(), catalog.soundVariants(), catalog.releaseChoices(), version);
	}

	private record Observation(TextureVariant variant, long order, boolean verified, CatalogEdition edition, long releaseOrder) {}

	private static Preset resolve(List<TextureVariant> textures, List<SoundVariant> sounds,
			Map<String, Map<String, String>> releases, HistoricalVersion version) {
		Map<String, TextureVariant> byId = new LinkedHashMap<>();
		Map<String, Long> orders = new LinkedHashMap<>();
		Map<String, Long> firstReleases = new LinkedHashMap<>();
		Map<String, Observation> prior = new LinkedHashMap<>();
		Map<String, Observation> later = new LinkedHashMap<>();
		for (TextureVariant variant : textures) {
			if (!variant.mapped()) continue;
			if (ReleaseTimeline.special(variant.javaVersion()) && !version.id().equals(variant.javaVersion())) continue;
			byId.put(variant.id(), variant);
			if (!supportsEdition(variant, version.edition())) continue;
			long order = version.edition() == CatalogEdition.JE
					? orders.computeIfAbsent(variant.javaVersion(), HistoricalVersion::orderOf)
					: editionDate(variant, version.edition()).map(HistoricalVersion::order).orElse(-1L);
			if (order < 0) continue;
			long releaseOrder = version.edition() == CatalogEdition.JE
					? firstReleases.computeIfAbsent(variant.javaVersion(),
							id -> HistoricalVersion.parse(id).map(HistoricalVersion::firstReleaseOrder).orElse(order))
					: order;
			for (String target : variant.targets()) {
				observe(target, new Observation(variant, order, false, version.edition(), releaseOrder), version.order(), prior, later);
			}
		}
		for (var release : releases.entrySet()) {
			if (ReleaseTimeline.special(release.getKey()) && !version.id().equals(release.getKey())) continue;
			Optional<HistoricalVersion> build = HistoricalVersion.parseBuild(release.getKey());
			if (build.isPresent() && build.get().edition() != version.edition()) continue;
			long order = version.edition() == CatalogEdition.JE
					? orders.computeIfAbsent(release.getKey(), HistoricalVersion::orderOf)
					: build.filter(v -> v.edition() == version.edition()).map(HistoricalVersion::order).orElse(-1L);
			if (order < 0) continue;
			long releaseOrder = build.map(HistoricalVersion::firstReleaseOrder).orElse(order);
			for (var choice : release.getValue().entrySet()) {
				TextureVariant variant = byId.get(choice.getValue());
				if (variant != null && supportsEdition(variant, version.edition()) && variant.targets().contains(choice.getKey())) {
					observe(choice.getKey(), new Observation(variant, order, true, version.edition(), releaseOrder), version.order(), prior, later);
				}
			}
		}
		Map<String, String> choices = new TreeMap<>();
		later.forEach((target, observation) -> choices.put(target, observation.variant().id()));
		prior.forEach((target, observation) -> choices.put(target, observation.variant().id()));
		// A missing layer means it did not exist on these models. It must not
		// receive a future overlay from a newer model.
		if (version.edition() == CatalogEdition.JE) {
			if (version.order() < HistoricalVersion.orderOf("1.14") && applyPocketBlock(PocketBlocks.STONECUTTER, byId, choices)) {
				choices.remove(PocketBlocks.SAW);
			}
			if (version.order() < HistoricalVersion.orderOf("1.16")) applyPocketBlock(PocketBlocks.REACTOR, byId, choices);
			if (version.order() < HistoricalVersion.orderOf("1.21.6")) {
				for (String path : HappyGhastLayers.PATHS) applyAdaptation(path, "classic", byId, choices);
			}
			if (version.order() < HistoricalVersion.orderOf("1.14")) {
				String rock = "minecraft:textures/block/netherrack.png";
				String first = releases.getOrDefault("Alpha v1.2.6", Map.of()).get(rock);
				String style = first != null && first.equals(choices.get(rock)) ? "alpha" : "classic";
				for (String kind : List.of("crimson", "warped")) {
					applyAdaptation("block/" + kind + "_nylium_side", style, byId, choices);
				}
			}
			// Older jars shipped an unused or feature-flagged bundle. Leave those
			// sprites selectable by hand, but use the first playable one in presets.
			if (version.order() < HistoricalVersion.orderOf("1.21.2")) {
				String bundle = "minecraft:textures/item/bundle.png";
				String shipped = releases.getOrDefault("1.21.2", Map.of()).get(bundle);
				if (shipped != null && byId.containsKey(shipped) && byId.get(shipped).targets().contains(bundle)) {
					choices.put(bundle, shipped);
				}
			}
			if (version.order() >= HistoricalVersion.orderOf("Beta 1.8")) {
				choices.keySet().removeAll(LegacyChest.TARGETS);
			}
			String undercoat = "minecraft:textures/entity/sheep/sheep_wool_undercoat.png";
			if (!prior.containsKey(undercoat)) choices.remove(undercoat);
			if (version.order() >= HistoricalVersion.orderOf("26.3")) {
				choices.keySet().removeIf(target -> (target.startsWith("minecraft:textures/map/")
						|| target.startsWith("minecraft:textures/gui/title/")
						|| target.startsWith("minecraft:textures/gui/sprites/widget/button")
						|| target.startsWith("minecraft:textures/gui/menu_")
						|| target.startsWith("minecraft:textures/gui/inworld_menu_")
						|| target.equals("minecraft:textures/gui/pack.png")
						|| target.equals("minecraft:textures/item/filled_map.png") || target.equals("minecraft:textures/item/map.png"))
						&& !releases.getOrDefault(version.id(), Map.of()).containsKey(target));
			}
		}
		boolean verifiedHistory = prior.values().stream().anyMatch(Observation::verified);
		if (version.edition() == CatalogEdition.JE && version.order() < HistoricalVersion.orderOf("26.1")) {
			for (var baby : LegacyBabies.entries()) {
				// Baby skins rolled out in several snapshots. Once a dated skin exists it
				// stays in use, including snapshots that did not change that particular mob.
				if (prior.containsKey(baby.babyTexture())) continue;
				// A preset can predate the mob itself. Fall back to its first
				// baby model, just as we do for other future textures. Ghastlings
				// and nautiluses already had distinct young when introduced.
				boolean legacy = !baby.emfModel().equals("happy_ghast_baby") && !baby.emfModel().equals("nautilus_baby");
				if (legacy && verifiedHistory) {
					choices.put(baby.babyTexture(), LegacyBabies.VARIANT_ID);
				} else if (!legacy) {
					choices.remove(baby.babyTexture());
				}
			}
		}
		Map<String, List<String>> soundChoices = new TreeMap<>();
		if (version.edition() == CatalogEdition.JE) {
			for (var entry : groupSoundsByEvent(sounds).entrySet()) {
				SoundVariant best = bestSound(entry.getValue(), version.order());
				if (best != null) soundChoices.put(entry.getKey(), folderIds(entry.getValue(), best));
			}
		}
		boolean hideHood = version.edition() == CatalogEdition.JE && version.order() < HistoricalVersion.orderOf("18w50a");
		return new Preset(version.label(), choices, soundChoices, hideHood, true, MusicSelection.historical(version));
	}

	private static void applyAdaptation(String path, String style, Map<String, TextureVariant> byId, Map<String, String> choices) {
		var variant = byId.get("release_" + style + "_" + path.replace('/', '_'));
		String target = "minecraft:textures/" + path + ".png";
		if (variant != null && isJavaVariant(variant) && variant.targets().contains(target)) choices.put(target, variant.id());
	}

	private static boolean applyPocketBlock(PocketBlocks.Option option, Map<String, TextureVariant> byId, Map<String, String> choices) {
		var faces = option.choices();
		for (var face : faces.entrySet()) {
			var variant = byId.get(face.getValue());
			if (variant == null || !variant.editions().contains(CatalogEdition.BE) || !variant.targets().contains(face.getKey())) return false;
		}
		choices.putAll(faces);
		return true;
	}

	private static void observe(String target, Observation candidate, long cutoff,
			Map<String, Observation> prior, Map<String, Observation> later) {
		// Without a dated replacement, let vanilla supply the redesigned egg.
		if (candidate.edition() == CatalogEdition.JE && cutoff >= SPAWN_EGG_REDESIGN
				&& candidate.order() < SPAWN_EGG_REDESIGN && target.startsWith("minecraft:textures/item/")
				&& target.endsWith("_spawn_egg.png")) return;
		boolean before = candidate.order() <= cutoff;
		Map<String, Observation> pool = before ? prior : later;
		Observation best = pool.get(target);
		// For artwork that did not exist yet, replay its first release
		// cycle. The last revision wins, including an explicit release reversion
		// to a much earlier sprite. Never let a later cycle supersede that art.
		if (best != null && !before && candidate.edition() == CatalogEdition.JE) {
			if (candidate.releaseOrder() < best.releaseOrder()
					|| candidate.releaseOrder() == best.releaseOrder() && (candidate.order() > best.order()
					|| candidate.order() == best.order() && preferred(candidate, best))) pool.put(target, candidate);
			return;
		}
		if (best == null || (before ? candidate.order() > best.order() : candidate.order() < best.order())
				|| candidate.order() == best.order() && preferred(candidate, best)) {
			pool.put(target, candidate);
		}
	}

	private static boolean preferred(Observation candidate, Observation best) {
		if (candidate.verified() != best.verified()) return candidate.verified();
		int je = maxTag(candidate.variant().textureTags(), candidate.edition());
		int bestJe = maxTag(best.variant().textureTags(), best.edition());
		return je > bestJe || je == bestJe && candidate.variant().id().compareTo(best.variant().id()) < 0;
	}

	public static List<Preset> create(HistoricalCatalog catalog) {
		return create(catalog.textureVariants(), catalog.soundVariants(), catalog.releaseChoices());
	}

	public static List<HistoricalVersion> browserVersions(HistoricalCatalog catalog) {
		Map<String, HistoricalVersion> entries = new LinkedHashMap<>();
		for (HistoricalVersion version : versions(catalog)) entries.put(version.id(), version);
		for (String id : MUSIC_MILESTONES) entries.putIfAbsent(id, HistoricalVersion.parse(id).orElseThrow());
		return entries.values().stream().sorted(Comparator.comparing(HistoricalVersion::edition)
				.thenComparingLong(HistoricalVersion::order).thenComparing(HistoricalVersion::id)).toList();
	}

	public static List<HistoricalVersion> versions(HistoricalCatalog catalog) {
		return versions(catalog.textureVariants(), catalog.releaseChoices());
	}

	static List<HistoricalVersion> versions(List<TextureVariant> textures, Map<String, Map<String, String>> releases) {
		Map<String, HistoricalVersion> versions = new LinkedHashMap<>();
		for (var release : releases.entrySet()) {
			if (!release.getValue().isEmpty()) {
				HistoricalVersion.parseBuild(release.getKey()).filter(version -> version.edition() == CatalogEdition.JE
						|| textures.stream().anyMatch(variant -> variant.mapped() && supportsEdition(variant, version.edition())
								&& variant.targets().stream().anyMatch(target -> variant.id().equals(release.getValue().get(target)))))
						.ifPresent(version -> versions.put(version.id(), version));
			}
		}
		for (TextureVariant variant : textures) {
			if (variant.mapped() && !variant.targets().isEmpty()) {
				for (CatalogEdition edition : List.of(CatalogEdition.BE, CatalogEdition.LCE)) {
					editionDate(variant, edition).ifPresent(version -> versions.put(version.id(), version));
				}
			}
			boolean javaEdition = variant.editions() == null || variant.editions().isEmpty()
					|| variant.editions().contains(CatalogEdition.JE);
			if (variant.mapped() && !variant.targets().isEmpty() && javaEdition && isJavaVariant(variant)) {
				HistoricalVersion.parse(variant.javaVersion()).ifPresent(version -> versions.put(version.id(), version));
			}
		}
		return versions.values().stream().sorted(Comparator.comparing(HistoricalVersion::edition).thenComparingLong(HistoricalVersion::order)
				.thenComparing(HistoricalVersion::id)).toList();
	}

	private static boolean supportsEdition(TextureVariant variant, CatalogEdition edition) {
		if (edition == CatalogEdition.JE) return isJavaVariant(variant);
		if (edition == CatalogEdition.LCE) return variant.editions() != null && variant.editions().contains(CatalogEdition.LCE);
		if (variant.editions() != null && variant.editions().contains(CatalogEdition.LCE)) return false;
		if (variant.textureTags() != null && variant.textureTags().stream().anyMatch(tag -> tag != null && tag.matches("(?i)TU[0-9]+"))) return false;
		return variant.editions() != null && variant.editions().contains(CatalogEdition.BE)
				|| editionDate(variant, CatalogEdition.BE).isPresent();
	}

	private static Optional<HistoricalVersion> editionDate(TextureVariant variant, CatalogEdition edition) {
		if (edition == CatalogEdition.LCE) {
			if (variant.editions() == null || !variant.editions().contains(CatalogEdition.LCE)) return Optional.empty();
			return HistoricalVersion.parseEdition(variant.displayVersion()).filter(v -> v.edition() == CatalogEdition.LCE);
		}
		if (variant.editions() != null && variant.editions().contains(CatalogEdition.LCE)
				|| variant.textureTags() != null && variant.textureTags().stream().anyMatch(tag -> tag != null && tag.matches("(?i)TU[0-9]+"))) return Optional.empty();
		return HistoricalVersion.parseEdition("Bedrock " + variant.bedrockVersion()).filter(v -> v.edition() == CatalogEdition.BE);
	}

	private static Map<String, List<SoundVariant>> groupSoundsByEvent(List<SoundVariant> sounds) {
		Map<String, List<SoundVariant>> byEvent = new LinkedHashMap<>();
		for (SoundVariant variant : sounds) {
			byEvent.computeIfAbsent(variant.soundEvent(), key -> new ArrayList<>()).add(variant);
		}
		return byEvent;
	}

	static TextureVariant bestTexture(List<TextureVariant> candidates, int cutoffKey) {
		TextureVariant best = null;
		int bestKey = -1;
		int bestJe = -1;
		for (TextureVariant variant : candidates) {
			if (!isJavaVariant(variant)) {
				continue;
			}
			int key = ReleaseTimeline.releaseKey(variant.javaVersion());
			if (key < 0 || key > cutoffKey) {
				continue;
			}
			int je = maxJeTag(variant.textureTags());
			if (best == null
					|| key > bestKey
					|| (key == bestKey && je > bestJe)
					|| (key == bestKey && je == bestJe && variant.id().compareTo(best.id()) < 0)) {
				best = variant;
				bestKey = key;
				bestJe = je;
			}
		}
		return best;
	}

	public static boolean isJavaVariant(TextureVariant variant) {
		if (variant.editions() != null && !variant.editions().isEmpty()
				&& !variant.editions().contains(CatalogEdition.JE)) return false;
		List<String> tags = variant.textureTags();
		if (tags == null || tags.isEmpty()) {
			return true;
		}
		for (String tag : tags) {
			if (tag != null && JE_TAG.matcher(tag).matches()) {
				return true;
			}
		}
		return false;
	}

	private static int maxJeTag(List<String> textureTags) {
		return maxTag(textureTags, CatalogEdition.JE);
	}

	private static int maxTag(List<String> textureTags, CatalogEdition edition) {
		int best = -1;
		if (textureTags != null) {
			for (String tag : textureTags) {
				Matcher matcher = (edition == CatalogEdition.JE ? JE_TAG : Pattern.compile(edition == CatalogEdition.BE ? "BE(\\d+)" : "TU(\\d+)"))
						.matcher(tag == null ? "" : tag);
				if (matcher.matches()) {
					try { best = Math.max(best, Integer.parseInt(matcher.group(1))); }
					catch (NumberFormatException ignored) { }
				}
			}
		}
		return best;
	}

	private static SoundVariant bestSound(List<SoundVariant> candidates, long cutoffKey) {
		List<SoundVariant> ranged = new ArrayList<>();
		List<SoundVariant> historical = new ArrayList<>();
		for (SoundVariant variant : candidates) {
			if (matchesRange(variant.javaVersion(), cutoffKey) || matchesRange(variant.displayVersion(), cutoffKey)) {
				ranged.add(variant);
			} else if (cutoffKey < UNDATED_SOUNDS_END && (isHistorical(variant.javaVersion()) || isHistorical(variant.displayVersion()))) {
				historical.add(variant);
			}
		}
		List<SoundVariant> pool = ranged.isEmpty() ? historical : ranged;
		return pool.stream().min(Comparator.comparing(SoundVariant::id)).orElse(null);
	}

	private static List<String> folderIds(List<SoundVariant> variants, SoundVariant best) {
		String key = SoundFolders.folderKey(best.wikiFile());
		for (SoundFolders.SoundFolder folder : SoundFolders.group(variants)) {
			if (folder.key().equals(key)) {
				return folder.members().stream().map(SoundVariant::id).toList();
			}
		}
		return List.of(best.id());
	}

	private static boolean isHistorical(String version) {
		if (version == null) {
			return false;
		}
		String value = version.trim().toLowerCase(Locale.ROOT);
		return value.equals("historical (old)");
	}

	private static boolean matchesRange(String version, long cutoffKey) {
		if (version == null) {
			return false;
		}
		Matcher matcher = RANGE.matcher(version.trim());
		if (!matcher.matches()) {
			return false;
		}
		long start = HistoricalVersion.orderOf(matcher.group(1).trim());
		long end = HistoricalVersion.orderOf(matcher.group(2).trim());
		return start >= 0 && end >= start && cutoffKey >= start && cutoffKey <= end;
	}
}
