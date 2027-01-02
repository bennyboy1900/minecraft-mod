package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.client.CameraRig;
import dev.lockout.client.events.EventCamera;
import dev.lockout.client.render.Charges;
import dev.lockout.client.render.Warp;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets the show move the camera and lets events tilt it. Without an active rig nothing here changes anything. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	@Final
	private Quaternionf rotation;
	@Shadow
	@Final
	private Vector3f forwards;
	@Shadow
	@Final
	private Vector3f up;
	@Shadow
	@Final
	private Vector3f left;
	@Shadow
	private Vec3 position;
	@Shadow
	private boolean detached;
	@Shadow
	private int matrixPropertiesDirty;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void lockout$rig(float partialTicks, CallbackInfo ci) {
		CameraRig.Shot shot = CameraRig.shot();
		if (shot != null) {
			setRotation(shot.yaw(), shot.pitch());
			setPosition(shot.position());
			detached = true;
		}
		Vec3 offset = EventCamera.offset(partialTicks).add(Charges.shake(partialTicks));
		if (shot == null && offset.lengthSqr() > 0) setPosition(position.add(offset));
		float roll = CameraRig.roll();
		if (roll != 0) {
			rotation.rotateZ((float) Math.toRadians(roll));
			new Vector3f(0, 0, -1).rotate(rotation, forwards);
			new Vector3f(0, 1, 0).rotate(rotation, up);
			new Vector3f(-1, 0, 0).rotate(rotation, left);
			matrixPropertiesDirty |= 3;
		}
	}

	/** Passed on and never returned early: the zoom key of other mods changes the same number and would be skipped. */
	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float lockout$fov(float fov) {
		float zoom = CameraRig.zoom();
		if (CameraRig.shot() != null) fov = CameraRig.shot().fov();
		else if (zoom == 1) return fov;
		return Math.clamp(fov * zoom, Math.min(fov, 10), 160);
	}

	/** Tiny players stand closer to walls than the picture normally begins. */
	@ModifyExpressionValue(method = {"update", "createCullFrustum"}, at = @At(value = "CONSTANT", args = "floatValue=0.05"))
	private float lockout$near(float near) {
		LocalPlayer player = Minecraft.getInstance().player;
		return player == null || player.getScale() >= 1 ? near : near * Math.max(0.1F, player.getScale());
	}

	/** In a bent world things show up that lie behind the back or behind a hill. */
	@Inject(method = "createCullFrustum", at = @At("RETURN"), cancellable = true)
	private void lockout$everything(CallbackInfoReturnable<Frustum> cir) {
		if (!Warp.wide()) return;
		Frustum all = new Frustum(new Matrix4f(), new Matrix4f().ortho(-4096, 4096, -4096, 4096, -4096, 4096));
		all.prepare(position.x, position.y, position.z);
		cir.setReturnValue(all);
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void lockout$nothingHidden(CameraRenderState state, DeltaTracker delta, CallbackInfo ci) {
		if (Warp.wide() || dev.lockout.client.events.Morphs.buried()) state.smartCull = false;
	}
}
