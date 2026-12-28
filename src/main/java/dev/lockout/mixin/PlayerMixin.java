package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.lockout.game.Hooks;
import dev.lockout.game.Marks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Player.class)
abstract class PlayerMixin {
	@WrapMethod(method = "interactOn")
	private InteractionResult lockout$interact(Entity entity, InteractionHand hand, Vec3 location, Operation<InteractionResult> original) {
		if (!((Object) this instanceof ServerPlayer player)) return original.call(entity, hand, location);
		ItemStack used = player.getItemInHand(hand).copy();
		if (Marks.locked(used)) return InteractionResult.FAIL;
		boolean fed = entity instanceof Animal animal && animal.isFood(used);
		InteractionResult result = original.call(entity, hand, location);
		if (result.consumesAction()) Hooks.run(player, m -> m.onInteract(player, entity, used, fed));
		return result;
	}

	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float lockout$exhaustion(float amount) {
		return (Object) this instanceof ServerPlayer player ? Hooks.ask(player, m -> m.exhaustion(player, amount), amount) : amount;
	}

	/** Who lies there with the sneak key held rolls over every edge. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "isStayingOnGroundSurface", at = @At("RETURN"))
	private boolean lockout$roll(boolean original) {
		return original && !dev.lockout.events.Ragdoll.is((Player) (Object) this);
	}

	/** A bow under the spell of an event shoots without arrows. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getProjectile", at = @At("RETURN"))
	private ItemStack lockout$endless(ItemStack arrow, ItemStack weapon) {
		return arrow.isEmpty() && dev.lockout.events.MagicBow.endless(weapon) ? new ItemStack(net.minecraft.world.item.Items.ARROW) : arrow;
	}

	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getDesiredPose", at = @At("RETURN"))
	private net.minecraft.world.entity.Pose lockout$squeeze(net.minecraft.world.entity.Pose pose) {
		return dev.lockout.events.Shape.gap((Player) (Object) this) ? net.minecraft.world.entity.Pose.SWIMMING : dev.lockout.events.Crawl.pose((Player) (Object) this, pose);
	}

	/** One heart for every heart of damage buries the whole view when an event makes a blow ten times as strong. */
	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "damageStatsAndHearts", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"), index = 4, require = 0)
	private int lockout$hearts(int count) {
		return Math.min(count, 6);
	}
}
