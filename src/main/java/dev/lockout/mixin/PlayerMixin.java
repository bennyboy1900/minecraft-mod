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

	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getDesiredPose", at = @At("RETURN"))
	private net.minecraft.world.entity.Pose lockout$squeeze(net.minecraft.world.entity.Pose pose) {
		return dev.lockout.events.Shape.gap((Player) (Object) this) ? net.minecraft.world.entity.Pose.SWIMMING : dev.lockout.events.Crawl.pose((Player) (Object) this, pose);
	}
}
