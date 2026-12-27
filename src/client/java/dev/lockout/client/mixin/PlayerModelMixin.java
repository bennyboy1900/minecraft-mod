package dev.lockout.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.events.HeroView;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The arms of heroes have elbows, and what they hold hangs below them. */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
	@Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("TAIL"))
	private void lockout$elbow(AvatarRenderState state, HumanoidArm arm, PoseStack pose, CallbackInfo ci) {
		HeroView.elbow(state, arm, pose);
		dev.lockout.client.events.BodyPowers.hand(state, arm, pose);
	}
}
