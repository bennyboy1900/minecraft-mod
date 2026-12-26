package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import dev.lockout.events.Upside;
import dev.lockout.events.Shape;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class EntityMixin {
	@ModifyReturnValue(method = "getMaxAirSupply", at = @At("RETURN"))
	private int lockout$air(int original) {
		// Also asked while the player object is still being created, before it has a level or a connection.
		if (!((Object) this instanceof ServerPlayer player) || player.connection == null) return original;
		return (int) (original * Hooks.ask(player, m -> m.lungs(player), 1F));
	}

	/** Too heavy to fly fast. */
	@org.spongepowered.asm.mixin.injection.ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
	private net.minecraft.world.phys.Vec3 lockout$heavy(net.minecraft.world.phys.Vec3 delta) {
		double slow = dev.lockout.events.Fat.flight((Entity) (Object) this);
		return slow == 1 ? delta : delta.scale(slow);
	}

	/** Being wide must not mean suffocating in every narrow tunnel. */
	@ModifyExpressionValue(method = "isInWall", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityDimensions;width()F"))
	private float lockout$breathe(float width) {
		Entity self = (Entity) (Object) this;
		return Shape.body(self) != null ? Math.min(0.6F, width) : width / Math.max(1, Shape.width(self));
	}

	/** Monsters that squeeze through a gap do not crawl, and on all fours nobody lies on the belly. */
	@ModifyReturnValue(method = "isVisuallySwimming", at = @At("RETURN"))
	private boolean lockout$squeeze(boolean original) {
		return original && Shape.body((Entity) (Object) this) == null && !((Object) this instanceof net.minecraft.world.entity.player.Player player && dev.lockout.events.Crawl.crawls(player));
	}

	/** With gravity turned around, the ceiling is the ground. */
	@ModifyExpressionValue(method = "move", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;verticalCollisionBelow:Z", opcode = Opcodes.GETFIELD, ordinal = 0))
	private boolean lockout$ceiling(boolean below) {
		Entity self = (Entity) (Object) this;
		return Upside.down(self) ? self.verticalCollision && !below : below;
	}

	/** At the bottom of the sea all of the air counts as water, only that one can breathe it. */
	@ModifyReturnValue(method = {"isInWater", "isUnderWater", "isInSwimmableLiquid"}, at = @At("RETURN"))
	private boolean lockout$deep(boolean original) {
		return original || dev.lockout.events.Atlantis.on((Entity) (Object) this);
	}

	@ModifyExpressionValue(method = "updateSwimming", at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"), @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z")})
	private boolean lockout$swim(boolean original) {
		return original || dev.lockout.events.Atlantis.on((Entity) (Object) this);
	}
}
