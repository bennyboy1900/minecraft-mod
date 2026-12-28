package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.events.EventBends;
import dev.lockout.client.events.WideView;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import dev.lockout.client.events.EventCamera;
import dev.lockout.client.render.WorldLoad;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import dev.lockout.client.tutorial.TutorialClient;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.sugar.Local;

/** Nobody sees the inside of the head whose eyes are borrowed. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
	private boolean lockout$hide(boolean original, @Local(argsOnly = true) Entity entity) {
		return (original || dev.lockout.client.events.HeroView.wide(entity)) && entity.getId() != EventCamera.hidden() && !dev.lockout.client.events.EventShow.hides(entity.getId()) && !dev.lockout.client.events.StatView.hides(entity) && !dev.lockout.client.events.SkyView.hides(entity) && !dev.lockout.client.events.DroneView.hides(entity) && !WorldLoad.hides(entity) && !dev.lockout.client.mole.MoleView.hides(entity) && !dev.lockout.client.events.CrewView.hides(entity.getId())
				&& !(TutorialClient.active() && entity instanceof Player);
	}

	@WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
	private void lockout$wide(EntityRenderer<?, ?> renderer, EntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, Operation<Void> original) {
		pose.pushPose();
		WideView.thing(state, pose);
		original.call(renderer, state, pose, collector, camera);
		pose.popPose();
	}

	@ModifyReturnValue(method = "extractEntity", at = @At("RETURN"))
	private EntityRenderState lockout$toy(EntityRenderState original, @Local(argsOnly = true) Entity entity) {
		dev.lockout.client.events.Bodies.extract(entity, original);
		dev.lockout.client.events.Morphs.extract(entity, original);
		dev.lockout.client.events.Bending.extract(entity, original);
		dev.lockout.client.events.DreamView.extract(entity, original);
		dev.lockout.client.events.TempoView.extract(entity, original);
		dev.lockout.client.events.HardwareView.extract(entity, original);
		dev.lockout.client.events.FeastView.extract(entity, original);
		dev.lockout.client.events.MixerView.extract(entity, original);
		dev.lockout.client.events.CrewView.extract(entity, original);
		dev.lockout.client.events.HeroView.extract(entity, original);
		dev.lockout.client.events.PiggyView.extract(entity, original);
		dev.lockout.client.events.TossView.extract(entity, original);
		dev.lockout.client.events.ChainView.extract(entity, original);
		dev.lockout.client.events.DuoView.extract(entity, original);
		dev.lockout.client.events.SurfView.extract(entity, original);
		dev.lockout.client.events.RideView.extract(entity, original);
		dev.lockout.client.events.SkyView.extract(entity, original);
		dev.lockout.client.events.DroneView.extract(entity, original);
		dev.lockout.client.events.ExoView.extract(entity, original);
		dev.lockout.client.events.CrawlView.extract(entity, original);
		dev.lockout.client.events.RagdollView.extract(entity, original);
		dev.lockout.client.events.FatView.extract(entity, original);
		dev.lockout.client.events.SickView.extract(entity, original);
		dev.lockout.client.events.GeneView.extract(entity, original);
		dev.lockout.client.events.BodyPowers.extract(entity, original);
		dev.lockout.client.events.StatView.extract(entity, original);
		dev.lockout.client.events.HabitView.extract(entity, original);
		dev.lockout.client.events.NanoArmor.extract(entity, original);
		dev.lockout.client.mole.MoleView.extract(entity, original);
		if (original instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState human && (dev.lockout.client.events.ChairsView.seated(entity) || dev.lockout.client.events.Slides.rides(entity))) human.isPassenger = true;
		int aura = dev.lockout.client.events.Morphs.aura(entity);
		if (aura != 0) original.outlineColor = aura;
		if (EventBends.danger(entity)) original.outlineColor = EventBends.DANGER;
		else if (original.outlineColor == 0) original.outlineColor = dev.lockout.client.events.Trip.aura(entity);
		return EventBends.toy(entity, original);
	}
}
