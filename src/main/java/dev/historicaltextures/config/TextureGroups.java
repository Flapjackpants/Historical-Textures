package dev.historicaltextures.config;

import dev.historicaltextures.catalog.ReleaseTimeline;
import dev.historicaltextures.catalog.CatalogEdition;
import dev.historicaltextures.catalog.PocketBlocks;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.catalog.TextureVariant;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

public final class TextureGroups {
	private static final String BLOCK_TEXTURE_PREFIX = "minecraft:textures/block/";
	private static final String TEXTURE_SUFFIX = ".png";

	private TextureGroups() {
	}

	public record GroupVersion(String label, int releaseKey, Map<String, String> choices) {
		public GroupVersion {
			choices = Map.copyOf(choices);
		}
	}

	public static List<String> members(String blockPath, Set<String> textures, Set<String> allBlockPaths) {
		Set<String> result = new TreeSet<>();
		for (String texture : textures) {
			if (!isOtherBlockTexture(texture, blockPath, allBlockPaths)) {
				result.add(texture);
			}
		}
		return List.copyOf(result);
	}

	public static List<GroupVersion> versions(List<String> members, Map<String, List<TextureVariant>> variantsByTarget) {
		return versions(members, variantsByTarget, Map.of());
	}

	public static List<GroupVersion> versions(List<String> members, Map<String, List<TextureVariant>> variantsByTarget,
			Map<String, Map<String, String>> releases) {
		List<String> memberList = List.copyOf(members);
		Map<String, List<TextureVariant>> eligibleByMember = new LinkedHashMap<>();
		Map<Long, String> labels = new TreeMap<>();
		Map<String, Map<String, String>> javaReleases = new LinkedHashMap<>();
		for (var release : releases.entrySet()) {
			if (order(release.getKey()) < 0) continue;
			Map<String, String> choices = new TreeMap<>();
			for (String target : memberList) {
				String id = release.getValue().get(target);
				if (id != null && variantsByTarget.getOrDefault(target, List.of()).stream().anyMatch(variant -> variant.id().equals(id)
						&& variant.mapped() && BuiltInPresets.isJavaVariant(variant))) choices.put(target, id);
			}
			if (!choices.isEmpty()) javaReleases.put(release.getKey(), choices);
		}
		for (var entry : javaReleases.entrySet()) {
			if (order(entry.getKey()) >= 0 && memberList.stream().anyMatch(entry.getValue()::containsKey)) {
				labels.merge(order(entry.getKey()), entry.getKey(), (a, b) -> a.compareTo(b) <= 0 ? a : b);
			}
		}
		boolean completeSetAvailable = javaReleases.entrySet().stream()
				.anyMatch(entry -> entry.getValue().keySet().containsAll(memberList));
		for (String member : memberList) {
			List<TextureVariant> eligible = new ArrayList<>();
			for (TextureVariant variant : variantsByTarget.getOrDefault(member, List.of())) {
				if (BuiltInPresets.isJavaVariant(variant)
						&& order(variant.javaVersion()) >= 0) {
					eligible.add(variant);
					labels.merge(order(variant.javaVersion()), variant.javaVersion(), (a, b) -> a.compareTo(b) <= 0 ? a : b);
				}
			}
			eligibleByMember.put(member, eligible);
		}

		List<GroupVersion> versions = new ArrayList<>();
		for (String member : memberList) {
			if (!member.endsWith("_nylium_side.png")) continue;
			String top = member.replace("_side.png", ".png");
			String topId = releases.getOrDefault("1.16", Map.of()).get(top);
			if (!memberList.contains(top) || topId == null) continue;
			for (var side : variantsByTarget.getOrDefault(member, List.of())) {
				if (side.mapped() && (side.id().startsWith("release_classic_") || side.id().startsWith("release_alpha_"))) {
					versions.add(new GroupVersion(side.versionLabel(), -1, Map.of(member, side.id(), top, topId)));
				}
			}
		}
		for (var option : PocketBlocks.OPTIONS) {
			if (!memberList.contains(option.sprites().getFirst().targets().getFirst())) continue;
			var faces = option.choices();
			if (!memberList.containsAll(faces.keySet()) || !faces.entrySet().stream().allMatch(face ->
					variantsByTarget.getOrDefault(face.getKey(), List.of()).stream().anyMatch(variant ->
							variant.id().equals(face.getValue()) && variant.mapped() && variant.editions().contains(CatalogEdition.BE)))) continue;
			versions.add(new GroupVersion("Bedrock " + option.version() + " – " + option.name(), -1, faces));
		}
		Map<String, String> previous = null;
		Map<String, String> state = new TreeMap<>();
		for (var event : labels.entrySet()) {
			long key = event.getKey();
			for (String member : memberList) {
				TextureVariant best = BuiltInPresets.bestTexture(eligibleByMember.get(member).stream()
						.filter(variant -> order(variant.javaVersion()) == key).toList(), Integer.MAX_VALUE);
				if (best != null) state.put(member, best.id());
			}
			javaReleases.entrySet().stream().filter(entry -> order(entry.getKey()) == key)
					.sorted(Map.Entry.comparingByKey()).forEach(entry -> entry.getValue().forEach((member, id) -> {
						if (memberList.contains(member)) state.put(member, id);
					}));
			Map<String, String> choices = new TreeMap<>(state);
			if (choices.equals(previous) || (completeSetAvailable && choices.size() < memberList.size())) {
				continue;
			}
			String label = event.getValue();
			versions.add(new GroupVersion(label, ReleaseTimeline.releaseKey(label), choices));
			previous = choices;
		}
		return List.copyOf(versions);
	}

	private static long order(String label) {
		if (HistoricalVersion.parseEdition(label).isPresent()) return -1;
		long precise = HistoricalVersion.orderOf(label);
		return precise >= 0 ? precise : ReleaseTimeline.releaseKey(label) * 1_000_000_000L;
	}

	public static boolean matches(GroupVersion version, List<String> members, Function<String, String> currentChoice) {
		for (String member : members) {
			if (!Objects.equals(currentChoice.apply(member), version.choices().get(member))) {
				return false;
			}
		}
		return true;
	}

	private static boolean isOtherBlockTexture(String texture, String blockPath, Set<String> allBlockPaths) {
		if (texture == null
				|| !texture.startsWith(BLOCK_TEXTURE_PREFIX)
				|| !texture.endsWith(TEXTURE_SUFFIX)) {
			return false;
		}
		String block = texture.substring(
				BLOCK_TEXTURE_PREFIX.length(),
				texture.length() - TEXTURE_SUFFIX.length()
		);
		if (block.equals(blockPath) || block.startsWith(blockPath + "_")) {
			return !block.equals(blockPath) && allBlockPaths.contains(block);
		}
		while (!allBlockPaths.contains(block) && block.contains("_")) {
			block = block.substring(0, block.lastIndexOf('_'));
		}
		return allBlockPaths.contains(block);
	}
}
