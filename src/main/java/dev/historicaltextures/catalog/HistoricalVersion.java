package dev.historicaltextures.catalog;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record HistoricalVersion(String id, String label, Era era, String family, long order, boolean snapshot) {
	public enum Era { CLASSIC, ALPHA, BETA, RELEASE, BEDROCK, CONSOLE }

	public CatalogEdition edition() {
		return era == Era.BEDROCK ? CatalogEdition.BE : era == Era.CONSOLE ? CatalogEdition.LCE : CatalogEdition.JE;
	}

	public static Optional<HistoricalVersion> parseEdition(String value) {
		if (value == null) return Optional.empty();
		String text = value.trim().toLowerCase(Locale.ROOT);
		Matcher console = Pattern.compile("^(?:(?:console|lce)[ -]+)?tu([1-9][0-9]{0,3})$").matcher(text);
		if (console.matches()) {
			String id = "Console TU" + console.group(1);
			return Optional.of(descriptor(id, Era.CONSOLE, "Title Updates", Long.parseLong(console.group(1)), false));
		}
		Matcher bedrock = Pattern.compile("^(?:bedrock|be)[ -]+((?:0|[1-9][0-9]{0,3})(?:\\.(?:0|[1-9][0-9]{0,3})){1,3})$").matcher(text);
		if (!bedrock.matches()) return Optional.empty();
		String numeric = bedrock.group(1);
		String[] parts = numeric.split("\\.");
		long order = 0;
		for (int index = 0; index < 4; index++) order = order * 10_000 + (index < parts.length ? Integer.parseInt(parts[index]) : 0);
		return Optional.of(descriptor("Bedrock " + numeric, Era.BEDROCK, family(numeric), order, false));
	}

	public static Optional<HistoricalVersion> parseBuild(String value) {
		return parseEdition(value).or(() -> parse(value));
	}

	private static final long SCALE = 1_000_000_000L;
	private static final Pattern NUMBER = Pattern.compile("^(1|26)\\.(0|[1-9]\\d?)(?:\\.(0|[1-9]\\d?))?$");
	private static final Pattern CLASSIC = Pattern.compile("^0\\.(0|[1-9]\\d?)(?:\\.(0|[1-9]\\d?))?([a-z])?(?:_([0-9]{1,2})([a-z])?)?$");
	private static final Pattern PREVIEW = Pattern.compile("^(.+?)(?:[- ](?:pre[- ]?release|prerelease|pre|release candidate|rc|snapshot))[- ]?([1-9]\\d{0,3})$", Pattern.CASE_INSENSITIVE);
	private static final Pattern WEEKLY = Pattern.compile("^(\\d{2})w(\\d{2})([a-z])$");

	public static Optional<HistoricalVersion> parse(String value) {
		if (value == null || value.isBlank()) {
			return Optional.empty();
		}
		String text = value.trim().toLowerCase(Locale.ROOT);
		if (text.matches("rd-[0-9]{6}") || text.equals("rd-20090515")) {
			return Optional.of(descriptor(text, Era.CLASSIC, "Pre-Classic", ReleaseTimeline.releaseKey(text) * SCALE, false));
		}
		if (text.equals("inf-20100618")) {
			return Optional.of(descriptor(text, Era.CLASSIC, "Infdev", orderOf("20100618"), false));
		}
		if (text.equals("1.rv-pre1")) text = "1.RV-Pre1";
		if (text.equals("3d shareware v1.34")) text = "3D Shareware v1.34";
		if (ReleaseTimeline.special(text)) {
			var base = parse(ReleaseTimeline.SPECIAL_BUILDS.get(text)).orElseThrow();
			return Optional.of(descriptor(text, Era.RELEASE, base.family(), base.order() + 1, true));
		}
		Matcher weekly = WEEKLY.matcher(text);
		if (weekly.matches()) {
			String id = text;
			return ReleaseTimeline.snapshotTarget(text).map(target -> descriptor(id, Era.RELEASE, family(target),
					(ReleaseTimeline.releaseKey(target) - 1L) * SCALE
							+ Integer.parseInt(weekly.group(1)) * 100_000L
							+ Integer.parseInt(weekly.group(2)) * 100L + weekly.group(3).charAt(0) - 'a', true));
		}

		Era era = Era.RELEASE;
		if (text.startsWith("alpha ") || text.matches("[av]1\\..*")) {
			era = Era.ALPHA;
			text = text.replaceFirst("^alpha\\s+", "").replaceFirst("^[av]", "");
		} else if (text.startsWith("beta ") || text.matches("b1\\..*")) {
			era = Era.BETA;
			text = text.replaceFirst("^beta\\s+", "").replaceFirst("^b", "");
		} else if (text.startsWith("classic ") || text.startsWith("c0.") || text.startsWith("0.")) {
			era = Era.CLASSIC;
			text = text.replaceFirst("^classic\\s+", "").replaceFirst("^c", "");
		}
		if (era == Era.CLASSIC) {
			text = text.replaceFirst(" \\(multiplayer test [1-9]\\d*\\)$", "").replaceFirst(" survival test$", "");
			Matcher classic = CLASSIC.matcher(text);
			if (!classic.matches() || Integer.parseInt(classic.group(1)) > 31) {
				return Optional.empty();
			}
			return Optional.of(descriptor(text, era, "0." + classic.group(1), ReleaseTimeline.releaseKey(text) * SCALE, false));
		}

		Matcher preview = PREVIEW.matcher(text);
		String base = preview.matches() ? preview.group(1) : text;
		int revisionOffset = 0;
		String numeric = base;
		if (era == Era.ALPHA && (base.equals("1.2.2a") || base.equals("1.2.2b"))
				|| era == Era.BETA && base.equals("1.3b")) {
			numeric = base.substring(0, base.length() - 1);
			revisionOffset = base.charAt(base.length() - 1) - 'a' + 1;
		} else if (era == Era.ALPHA && base.matches("1\\.[0-2]\\.[0-9]{1,2}_[0-9]{2}")) {
			revisionOffset = Integer.parseInt(base.substring(base.indexOf('_') + 1));
			numeric = base.substring(0, base.indexOf('_'));
		} else if (era == Era.BETA && base.matches("1\\.[0-9]_[0-9]{2}")) {
			numeric = base.replace('_', '.').replaceFirst("\\.0([0-9])$", ".$1");
		}
		Matcher number = NUMBER.matcher(numeric);
		if (!number.matches()) {
			return Optional.empty();
		}
		int major = Integer.parseInt(number.group(1));
		int minor = Integer.parseInt(number.group(2));
		int patch = number.group(3) == null ? 0 : Integer.parseInt(number.group(3));
		if (era == Era.ALPHA && (major != 1 || minor > 2)
				|| era == Era.BETA && (major != 1 || minor > 9)
				|| era == Era.RELEASE && (base.contains("_") || major == 1 && minor > 21
						|| major == 26 && (minor < 1 || minor > 3 || patch > (minor == 1 ? 2 : 0)))) {
			return Optional.empty();
		}
		String prefix = era == Era.ALPHA ? "Alpha v" : era == Era.BETA ? "Beta " : "";
		long order = ReleaseTimeline.releaseKey(prefix + (era == Era.ALPHA ? numeric : base)) * SCALE + revisionOffset;
		String id = prefix + base;
		if (preview.matches()) {
			String marker = text.substring(base.length(), text.length() - preview.group(2).length());
			boolean snapshot = marker.contains("snapshot");
			boolean rc = marker.contains("rc") || marker.contains("candidate");
			int revision = Integer.parseInt(preview.group(2));
			if (snapshot && (era != Era.RELEASE || major != 26)) {
				return Optional.empty();
			}
			order -= SCALE;
			order += (snapshot ? 100_000_000L : rc ? 700_000_000L : 500_000_000L) + revision;
			id += era == Era.BETA ? " Prerelease " + revision
					: snapshot ? "-snapshot-" + revision : (rc ? "-rc" : "-pre") + (major == 26 ? "-" : "") + revision;
		}
		return Optional.of(descriptor(id, era, family(numeric), order, preview.matches()));
	}

	/** Release in which the last build of this development cycle shipped. */
	public long firstReleaseOrder() {
		if (edition() != CatalogEdition.JE || ReleaseTimeline.special(id)) return order;
		if (era == Era.BETA && snapshot && family.equals("1.9")) return orderOf("1.0");
		long release = snapshot ? (order / SCALE + 1) * SCALE : order;
		// These cycles first shipped under a patch number. The timeline also
		// accepts their shorter family names, e.g. 1.7 for the 1.7.2 release.
		if (era == Era.RELEASE) {
			if (release == orderOf("1.7.3")) return orderOf("1.7.4");
			String first = switch (family) {
				case "1.2", "1.3", "1.6" -> family + ".1";
				case "1.4", "1.7" -> family + ".2";
				default -> null;
			};
			if (first != null) release = Math.max(release, orderOf(first));
		}
		return release;
	}

	public static long orderOf(String value) {
		Optional<HistoricalVersion> parsed = parse(value);
		if (parsed.isPresent()) {
			return parsed.get().order();
		}
		if (value == null) {
			return -1;
		}
		String text = value.trim();
		if (text.matches("(?i)(?:(?:indev|infdev)[ -])?[0-9]{8}(?:-[0-2][0-9][0-5][0-9])?")) {
			String date = text.replaceFirst("(?i)^(?:indev|infdev)[ -]", "").substring(0, 8);
			try {
				LocalDate parsedDate = LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE);
				if (!parsedDate.isBefore(LocalDate.of(2009, 12, 23)) && !parsedDate.isAfter(LocalDate.of(2010, 6, 30))) {
					return ReleaseTimeline.releaseKey(date) * SCALE;
				}
			} catch (java.time.DateTimeException ignored) {
			}
		}
		return -1;
	}

	private static HistoricalVersion descriptor(String id, Era era, String family, long order, boolean snapshot) {
		return new HistoricalVersion(id, id.replace("Alpha v", "Alpha "), era, family, order, snapshot);
	}

	private static String family(String numeric) {
		String[] parts = numeric.split("\\.");
		return parts[0] + "." + parts[1];
	}
}
