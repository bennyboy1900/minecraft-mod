package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import dev.lockout.events.Upside;
import dev.lockout.events.Shape;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float lockout$damage(float damage, ServerLevel level, DamageSource source) {
		LivingEntity self = (LivingEntity) (Object) this;
		float result = damage;
		if (source.getEntity() instanceof ServerPlayer attacker && attacker != self) {
			float before = result;
			result = Hooks.ask(attacker, m -> m.damageDealt(attacker, self, source, before), before);
		}
		if (self instanceof ServerPlayer victim) {
			float before = result;
			result = Hooks.ask(victim, m -> m.damageTaken(victim, source, before), before);
		}
		return Hooks.harm(self, source, result);
	}

	@Inject(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Z)V", at = @At("TAIL"))
	private void lockout$fatLoot(ServerLevel level, DamageSource source, boolean byPlayer, CallbackInfo ci) {
		dev.lockout.events.Fat.loot((LivingEntity) (Object) this, level, source, byPlayer);
	}

	/** Whoever sits on a back or flies through walls is in nobody's way. */
	@ModifyReturnValue(method = "isPushable", at = @At("RETURN"))
	private boolean lockout$pushable(boolean original) {
		return original && !dev.lockout.events.Phase.ghosts((LivingEntity) (Object) this);
	}

	/** And pushes nobody away. On a back that would be a shove with every step. */
	@Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
	private void lockout$noPush(CallbackInfo ci) {
		if (dev.lockout.events.Phase.ghosts((LivingEntity) (Object) this)) ci.cancel();
	}

	@ModifyVariable(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private double lockout$knockback(double power, double power2, double x, double z, DamageSource source) {
		return Hooks.knockback((LivingEntity) (Object) this, source, power);
	}

	@ModifyReturnValue(method = "getVisibilityPercent", at = @At("RETURN"))
	private double lockout$visibility(double original, ServerLevel level, Entity looker) {
		return (Object) this instanceof ServerPlayer player ? original * Hooks.ask(player, m -> m.visibility(player, looker), 1.0) : original;
	}

	@ModifyReturnValue(method = "getDimensions", at = @At("RETURN"))
	private EntityDimensions lockout$wide(EntityDimensions original, net.minecraft.world.entity.Pose pose) {
		return Shape.measure((LivingEntity) (Object) this, pose, original);
	}

	/** Without any strength nobody thinks, walks or jumps. */
	@ModifyReturnValue(method = "isImmobile", at = @At("RETURN"))
	private boolean lockout$limp(boolean original) {
		return original || dev.lockout.events.Ragdoll.still((LivingEntity) (Object) this);
	}

	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;travel(Lnet/minecraft/world/phys/Vec3;)V"))
	private void lockout$fall(LivingEntity self, Vec3 input, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		if (!dev.lockout.events.Ragdoll.travel(self)) original.call(self, input);
	}

	/** Jumping always leads away from the ground, wherever that is. */
	@Inject(method = "jumpFromGround", at = @At("TAIL"))
	private void lockout$jump(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!Upside.down(self)) return;
		Vec3 motion = self.getDeltaMovement();
		self.setDeltaMovement(motion.x, -Math.abs(motion.y), motion.z);
	}

	/** Momentum carries a shield over a bump. */
	@ModifyReturnValue(method = "maxUpStep", at = @At("RETURN"))
	private float lockout$bump(float original) {
		return dev.lockout.events.Board.step((LivingEntity) (Object) this, original);
	}

	/** Not only while the round runs: a connection that was made before it would stay. */
	@ModifyReturnValue(method = "makeWaypointConnectionWith", at = @At("RETURN"))
	private java.util.Optional<net.minecraft.world.waypoints.WaypointTransmitter.Connection> lockout$locate(java.util.Optional<net.minecraft.world.waypoints.WaypointTransmitter.Connection> original, ServerPlayer viewer) {
		if (original.isEmpty()) return original;
		dev.lockout.game.Match match = dev.lockout.game.Match.of(viewer);
		return match == null || match.mode() == null || match.mode().locates(viewer, (LivingEntity) (Object) this) ? original : java.util.Optional.empty();
	}

	/** An echo is only air: the crosshair goes through it. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "isPickable", at = @At("RETURN"))
	private boolean lockout$echo(boolean pickable) {
		LivingEntity self = (LivingEntity) (Object) this;
		return pickable && !(self instanceof net.minecraft.world.entity.decoration.Mannequin && self.isInvisible());
	}
}
