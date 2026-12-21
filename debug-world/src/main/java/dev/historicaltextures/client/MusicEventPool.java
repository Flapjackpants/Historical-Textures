package dev.historicaltextures.client;

import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;

/** 26.4 removed the event ID argument and represents silence with an empty pool. */
final class MusicEventPool {
	static WeighedSoundEvents create(Identifier id, boolean silent) {
		return new WeighedSoundEvents(null);
	}
}
