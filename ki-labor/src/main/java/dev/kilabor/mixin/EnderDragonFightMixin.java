package dev.kilabor.mixin;

import dev.kilabor.play.Anew;
import dev.kilabor.play.Near;
import dev.kilabor.play.Lane;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.UUID;

/** The dragon of a recording is the only one. In a race she comes for the runners as well and not only for people. */
@Mixin(EnderDragonFight.class)
abstract class EnderDragonFightMixin implements Anew.Fight {
	@Shadow
	private boolean dragonKilled, hasPreviouslyKilledDragon, needsStateScanning;
	@Shadow
	private UUID dragonUUID;
	@Shadow
	private int ticksSinceDragonSeen;

	@Shadow
	@Final
	private ServerLevel level;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void kilabor$still(CallbackInfo ci) {
		if (Lane.still(level)) ci.cancel();
	}

	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/Collection;isEmpty()Z"))
	private boolean kilabor$runners(Collection<?> people) {
		return people.isEmpty() && !Near.runs(level);
	}

	@Override
	public void kilabor$anew() {
		dragonKilled = hasPreviouslyKilledDragon = needsStateScanning = false;
		dragonUUID = null;
		ticksSinceDragonSeen = 0;
	}
}
