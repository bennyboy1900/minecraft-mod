package dev.lockout.client.events;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/** Something so loud that one hears it from everywhere, without the usual limit of 16 blocks, but still from the right side. */
final class StormRoar extends AbstractTickableSoundInstance {
	/** @param at where it comes from */
	record Now(Vec3 at, float volume, float pitch) {
	}

	private final Supplier<Now> now;

	/** @param now what it sounds like at the moment, or null when it is over */
	StormRoar(String sound, Supplier<Now> now) {
		super(HardwareView.sound(sound), SoundSource.WEATHER, SoundInstance.createUnseededRandom());
		this.now = now;
		looping = true;
		attenuation = Attenuation.NONE;
		volume = 0.01F;
		tick();
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		LocalPlayer player = Minecraft.getInstance().player;
		Now n = now.get();
		if (n == null || player == null) {
			stop();
			return;
		}
		Vec3 ear = player.getEyePosition(), to = n.at.subtract(ear), from = ear.add(to.scale(Math.min(1, 8 / Math.max(1, to.length()))));
		x = from.x;
		y = from.y;
		z = from.z;
		volume += (Math.max(0.01F, n.volume) - volume) * 0.15F;
		pitch = n.pitch;
	}
}
