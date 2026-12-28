package dev.lockout.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.render.Sip;
import dev.lockout.client.events.FeastView;
import dev.lockout.client.events.TempoView;
import dev.lockout.events.Boeller;
import dev.lockout.events.Stuff;
import dev.lockout.game.Marks;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What the dealer sells has its own way to the mouth. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandsAndItemsRendererMixin {
	/** Heroes have arms of their own. */
	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void lockout$hero(float partial, PoseStack pose, SubmitNodeCollector out, PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
		if (playerState.avatarRenderState != null && dev.lockout.client.mole.Tablet.hold(pose, out, playerState.avatarRenderState.lightCoords, playerState.avatarRenderState,
				(p, arm) -> submitPlayerHand(p, out, playerState.avatarRenderState.lightCoords, arm, playerState))) ci.cancel();
		else if (playerState.avatarRenderState != null && dev.lockout.client.events.HeroArms.draw(pose, out, playerState.avatarRenderState.lightCoords)) ci.cancel();
		// So has whoever carries a friend.
		else if (playerState.avatarRenderState != null && dev.lockout.client.events.TossView.arms(pose, out, playerState.avatarRenderState)) ci.cancel();
		else if (playerState.avatarRenderState != null && dev.lockout.client.events.SickView.arms(pose, out, playerState.avatarRenderState)) ci.cancel();
	}

	@org.spongepowered.asm.mixin.Shadow
	private void submitPlayerHand(PoseStack pose, SubmitNodeCollector out, int light, HumanoidArm arm, PlayerRenderState playerState) {
		throw new AssertionError();
	}

	/** The watch is on the wrist, so looking at it takes both arms. */
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void lockout$watch(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		var avatar = playerState.avatarRenderState;
		if (avatar == null || !state.mainHandItem.is(Marks.TEMPO_WATCH)) return;
		if (hand == InteractionHand.MAIN_HAND && !avatar.isInvisible) {
			TempoView.hold(pose, out, light, avatar, inverseArmHeight, (p, arm) -> submitPlayerHand(p, out, light, arm, playerState));
		}
		ci.cancel();
	}

	/** A tool that has grown. The grip stays in the hand. */
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V", ordinal = 1))
	private void lockout$big(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		if (hand == InteractionHand.MAIN_HAND) dev.lockout.client.events.BigTools.own(pose, stack);
	}

	/** Every blow of a series comes from another side. */
	@com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "submitArmWithItem")
	private void lockout$chain(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		boolean blow = hand == InteractionHand.MAIN_HAND && playerState.avatarRenderState != null && dev.lockout.client.events.StrikeView.swings();
		pose.pushPose();
		dev.lockout.client.events.SickView.hand(pose, hand == InteractionHand.MAIN_HAND);
		if (playerState.avatarRenderState != null && dev.lockout.client.events.BodyPowers.reach(pose, out, light, playerState.avatarRenderState, hand == InteractionHand.MAIN_HAND, attack, stack.isEmpty())) {
			pose.popPose();
			return;
		}
		if (blow) dev.lockout.client.events.StrikeView.blow(pose, playerState.avatarRenderState.mainArm == HumanoidArm.RIGHT ? 1 : -1);
		if (playerState.avatarRenderState != null) {
			dev.lockout.client.events.HabitView.arm(pose, hand == InteractionHand.MAIN_HAND, (playerState.avatarRenderState.mainArm == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND) ? 1 : -1);
			dev.lockout.client.events.HabitView.heat(hand == InteractionHand.MAIN_HAND ? playerState.avatarRenderState.id : -1);
		}
		original.call(playerState, state, partial, xRot, hand, blow ? 0F : attack, stack, blow ? 0F : inverseArmHeight, pose, out, light);
		dev.lockout.client.events.HabitView.heat(-1);
		pose.popPose();
	}

	/** Hands that meet the hand or the mouth of a friend. */
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void lockout$duo(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		var avatar = playerState.avatarRenderState;
		if (avatar != null && dev.lockout.client.events.DuoView.hands(pose, out, avatar, hand == InteractionHand.MAIN_HAND, (p, arm) -> submitPlayerHand(p, out, light, arm, playerState))) ci.cancel();
	}

	/** Machines need both hands. */
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void lockout$machine(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		if (playerState.avatarRenderState == null) return;
		if (hand == InteractionHand.MAIN_HAND ? dev.lockout.client.events.HardwareView.hands(pose, out, playerState.avatarRenderState, inverseArmHeight) : dev.lockout.client.events.HardwareView.both()) ci.cancel();
	}

	/** Nobody holds what they stand on. */
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void lockout$board(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		if (dev.lockout.client.events.SurfView.hides(hand)) ci.cancel();
	}

	/** The mixing desk is held so that it can be read. */
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void lockout$desk(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		var avatar = playerState.avatarRenderState;
		if (avatar == null || !state.mainHandItem.is(Marks.MIXER)) return;
		if (hand == InteractionHand.MAIN_HAND && !avatar.isInvisible) {
			dev.lockout.client.events.MixerView.hold(pose, out, light, avatar, stack, inverseArmHeight, (p, arm) -> submitPlayerHand(p, out, light, arm, playerState));
		}
		ci.cancel();
	}

	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void lockout$sip(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		var avatar = playerState.avatarRenderState;
		if (!(stack.getItem() instanceof Stuff.Treat treat) || avatar == null || !avatar.isUsingItem || state.useItemRemainingTicks <= 0 || avatar.useItemHand != hand) return;
		boolean main = hand == InteractionHand.MAIN_HAND;
		HumanoidArm arm = main ? avatar.mainArm : avatar.mainArm.getOpposite();
		pose.pushPose();
		float used = treat.ticks - (state.useItemRemainingTicks - partial + 1);
		Sip.pose(pose, treat, used, arm == HumanoidArm.RIGHT ? 1 : -1);
		// This one takes both hands.
		if (treat == Stuff.DOENER && !avatar.isInvisible) FeastView.hands(pose, used, avatar, (p, side) -> submitPlayerHand(p, out, light, side, playerState));
		(main ? state.mainHandRenderState : state.offHandRenderState).submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
		ci.cancel();
	}

	/** A lit fuse in a hand that would rather be somewhere else. */
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void lockout$fuse(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partial, float xRot, InteractionHand hand, float attack, ItemStack stack,
			float inverseArmHeight, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		var avatar = playerState.avatarRenderState;
		var player = net.minecraft.client.Minecraft.getInstance().player;
		if (!(stack.getItem() instanceof Boeller) || avatar == null || player == null || !avatar.isUsingItem || avatar.useItemHand != hand) return;
		float lit = FeastView.lit(player, partial);
		if (lit < 0) return;
		boolean main = hand == InteractionHand.MAIN_HAND;
		HumanoidArm arm = main ? avatar.mainArm : avatar.mainArm.getOpposite();
		pose.pushPose();
		FeastView.fuse(pose, lit, player.getTicksUsingItem(partial), arm == HumanoidArm.RIGHT ? 1 : -1, inverseArmHeight);
		(main ? state.mainHandRenderState : state.offHandRenderState).submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
		ci.cancel();
	}
}
