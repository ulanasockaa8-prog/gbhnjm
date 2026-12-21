package dev.casino.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Звуки интерфейса казино. */
final class Sfx {
	private Sfx() {
	}

	static void play(SoundEvent event, float pitch, float volume) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
	}

	static void play(Holder<SoundEvent> event, float pitch, float volume) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
	}

	static void ui() {
		play(SoundEvents.UI_BUTTON_CLICK, 1.0F, 1.0F);
	}

	static void tick(float pitch) {
		play(SoundEvents.NOTE_BLOCK_HAT, pitch, 0.8F);
	}

	static void bell() {
		play(SoundEvents.NOTE_BLOCK_BELL, 1.0F, 1.0F);
	}

	static void pling(float pitch) {
		play(SoundEvents.NOTE_BLOCK_PLING, pitch, 1.0F);
	}

	static void bass(float pitch) {
		play(SoundEvents.NOTE_BLOCK_BASS, pitch, 1.0F);
	}

	static void levelUp() {
		play(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
	}

	static void no() {
		play(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
	}

	static void launch() {
		play(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.0F, 1.0F);
	}

	static void blast() {
		play(SoundEvents.FIREWORK_ROCKET_BLAST, 1.0F, 1.0F);
	}

	static void twinkle() {
		play(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0F, 1.0F);
	}
}
