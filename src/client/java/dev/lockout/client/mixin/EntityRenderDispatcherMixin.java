package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.client.events.EventCamera;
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
		return original && entity.getId() != EventCamera.hidden() && !dev.lockout.client.events.EventShow.hides(entity.getId())
				&& !(TutorialClient.active() && entity instanceof Player);
	}
}
