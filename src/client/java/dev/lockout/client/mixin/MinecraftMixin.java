package dev.lockout.client.mixin;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.render.WorldEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.lockout.client.events.Hands;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Outlines only the player with Hunter's Vision can see. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void lockout$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (WorldEffects.glows(entity.getId()) || dev.lockout.client.events.HeroView.echo(entity)) cir.setReturnValue(true);
	}

	/** The game asks for its friends list before it hands out keys, and that list lies on O as well. In our worlds the game menu wins. */
	@Inject(method = "toggleFriendsScreen", at = @At("HEAD"), cancellable = true)
	private void lockout$hostMenu(CallbackInfoReturnable<Boolean> cir) {
		Minecraft client = (Minecraft) (Object) this;
		if (ClientMatch.present && client.gui.screen() == null && Keys.HOST_MENU.same(client.options.keyFriends)) cir.setReturnValue(false);
	}

	/** Whoever is challenged to a battle of looks is not saddled, milked or fed at the same time. */
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void lockout$mog(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (dev.lockout.client.events.MogView.use()) ci.cancel();
	}

	/** A click brings back what the hand is holding. */
	@Inject(method = "startUseItem", at = @At("HEAD"))
	private void lockout$remember(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		dev.lockout.client.events.Forget.use();
	}

	@Inject(method = "startAttack", at = @At("HEAD"))
	private void lockout$rememberToo(CallbackInfoReturnable<Boolean> cir) {
		dev.lockout.client.events.Forget.use();
	}

	/** Some events take the hands away, or give them to somebody else. */
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;consumeClick()Z"))
	private boolean lockout$click(KeyMapping key, Operation<Boolean> original) {
		return Hands.click(key, original.call(key));
	}

	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
	private boolean lockout$held(KeyMapping key, Operation<Boolean> original) {
		return Hands.held(key, original.call(key));
	}

	/** The own number keys, but maybe for the hotbar of somebody else. */
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"))
	private void lockout$select(net.minecraft.world.entity.player.Inventory inventory, int slot, Operation<Void> original) {
		if (!Hands.select(slot)) original.call(inventory, slot);
	}

	/** The game never lets its players run faster than usual. While they turn the speed themselves, it does. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getTickTargetMillis", at = @At("RETURN"))
	private float lockout$tempo(float usual) {
		var level = ((Minecraft) (Object) this).level;
		return level == null || !level.tickRateManager().runsNormally() ? usual : dev.lockout.client.events.TempoView.tick(usual, level.tickRateManager().millisecondsPerTick());
	}
}
