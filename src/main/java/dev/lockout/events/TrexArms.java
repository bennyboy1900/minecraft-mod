package dev.lockout.events;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Arms like the king of the dinosaurs. Everything has to be close enough to smell it. */
final class TrexArms extends BaseStats {
	@Override
	protected void join(ServerPlayer p) {
		multiply(p, Attributes.ENTITY_INTERACTION_RANGE, 0.5);
		multiply(p, Attributes.BLOCK_INTERACTION_RANGE, 0.5);
		sound(p, SoundEvents.PUFFER_FISH_BLOW_OUT, 1, 1.5F);
	}

	@Override
	protected void stop() {
		each(p -> sound(p, SoundEvents.PUFFER_FISH_BLOW_UP, 0.8F, 1.3F));
	}
}
