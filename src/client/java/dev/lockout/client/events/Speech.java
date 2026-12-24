package dev.lockout.client.events;

import dev.lockout.Lockout;
import dev.lockout.client.ClientOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/** Somebody in the world says a recorded line. It comes out of the mouth, and nobody says two things at once. */
final class Speech extends AbstractTickableSoundInstance {
	private static final Map<Integer, Speech> TALKING = new HashMap<>();

	private final Entity who;

	private Speech(Entity who, SoundEvent line) {
		super(line, SoundSource.VOICE, SoundInstance.createUnseededRandom());
		this.who = who;
		volume = ClientOptions.get().voiceVolume / 100F;
		follow();
	}

	static void say(Entity who, String line) {
		var sounds = Minecraft.getInstance().getSoundManager();
		TALKING.values().removeIf(s -> !sounds.isActive(s));
		if (who == null || sounds.getSoundEvent(Lockout.id(line)) == null) return;
		Speech speech = new Speech(who, SoundEvent.createVariableRangeEvent(Lockout.id(line))), before = TALKING.put(who.getId(), speech);
		if (before != null) sounds.stop(before);
		sounds.play(speech);
	}

	/** Last words are still finished when the body is already gone. */
	@Override
	public void tick() {
		if (!who.isRemoved()) follow();
	}

	private void follow() {
		x = who.getX();
		y = who.getEyeY();
		z = who.getZ();
	}
}
