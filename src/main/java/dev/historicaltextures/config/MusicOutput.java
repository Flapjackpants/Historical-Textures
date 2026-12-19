package dev.historicaltextures.config;

/** A machine preference. Never part of an exported pack or a preset. */
public record MusicOutput(boolean separate, String device, boolean includeDiscs) {
	public static final MusicOutput DEFAULT = new MusicOutput(false, "", true);

	public MusicOutput {
		if (device == null) device = "";
	}

	public boolean routes(boolean disc) {
		return separate && (!disc || includeDiscs);
	}
}
