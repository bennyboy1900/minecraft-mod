package dev.lockout.mixin;

import dev.lockout.events.EventsMode;
import dev.lockout.game.Match;
import dev.lockout.world.DragonFight;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(EnderDragonFight.class)
abstract class EnderDragonFightMixin implements DragonFight.Renewable {
	@Shadow
	private ServerLevel level;
	@Shadow
	private boolean dragonKilled;
	@Shadow
	private boolean hasPreviouslyKilledDragon;
	@Shadow
	private UUID dragonUUID;

	@Override
	public void lockout$renew() {
		if (!dragonKilled) return;
		dragonKilled = false;
		hasPreviouslyKilledDragon = false;
		dragonUUID = null;
		((EnderDragonFight) (Object) this).setDirty();
	}

	/** Counts however the dragon died: arrows, beds, or falling anvils of an event. */
	@Inject(method = "setDragonKilled", at = @At("HEAD"))
	private void lockout$defeated(EnderDragon dragon, CallbackInfo ci) {
		Match match = Match.of(level.getServer());
		if (match != null && dragon.getUUID().equals(dragonUUID) && match.mode() instanceof EventsMode events) events.dragonDefeated();
	}

	@Inject(method = "createNewDragon", at = @At("RETURN"))
	private void lockout$crystals(CallbackInfoReturnable<EnderDragon> cir) {
		if (Match.of(level.getServer()) != null) DragonFight.restoreCrystals(level);
	}
}
