package dev.historicaltextures.client;

import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;

/** 26.3 requires an explicit silence slot for an intentionally empty event. */
final class MusicEventPool {
	static WeighedSoundEvents create(Identifier id, boolean silent) {
		var pool = new WeighedSoundEvents(id, null);
		if (silent) pool.addSound(SoundManager.INTENTIONALLY_EMPTY_SOUND);
		return pool;
	}
}
