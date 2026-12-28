package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.events.FatView;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** One's own arm in front of the eyes is as fat as the rest. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
	@WrapOperation(method = "submitHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/UvMapping;)V"))
	private void lockout$fat(SubmitNodeCollector out, ModelPart arm, PoseStack pose, RenderType type, int light, int overlay, UvMapping mapping, Operation<Void> original) {
		if (dev.lockout.client.events.MorphArm.hand(arm, pose, out, light)) return;
		dev.lockout.client.events.GeneView.swell(arm);
		dev.lockout.client.events.BodyPowers.swell(arm);
		if (!dev.lockout.client.events.GeneView.replaced(arm) && !FatView.hand(arm, pose, out, type, light)) original.call(out, arm, pose, type, light, overlay, mapping);
		var spots = dev.lockout.client.events.SickView.spots();
		if (spots != null) out.submitModelPart(arm, pose, net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(spots), light, overlay, null);
		dev.lockout.client.events.StatView.hand(arm, pose, out, light);
		dev.lockout.client.events.HabitView.hand(arm, pose, out, light);
		dev.lockout.client.events.GeneView.hand(arm, pose, out, light);
		dev.lockout.client.events.NanoArmor.hand(arm, pose, out, light);
	}

	@WrapOperation(method = "getArmPose(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/world/entity/HumanoidArm;)Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Avatar;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;", ordinal = 0))
	private static net.minecraft.world.item.ItemStack lockout$forgotten(net.minecraft.world.entity.Avatar avatar, net.minecraft.world.InteractionHand hand, Operation<net.minecraft.world.item.ItemStack> original) {
		return dev.lockout.client.events.Forget.held(avatar, original.call(avatar, hand));
	}
}
