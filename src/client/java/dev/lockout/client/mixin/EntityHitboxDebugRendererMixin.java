package dev.lockout.client.mixin;

import dev.lockout.events.Heads;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** F3+B also shows the second box around a big head. */
@Mixin(EntityHitboxDebugRenderer.class)
abstract class EntityHitboxDebugRendererMixin {
	@Inject(method = "showHitboxes", at = @At("TAIL"))
	private void lockout$head(Entity entity, float partial, boolean server, CallbackInfo ci) {
		var head = Heads.of(entity);
		if (head != null) Gizmos.cuboid(head.move(entity.getPosition(partial).subtract(entity.position())), GizmoStyle.stroke(server ? -16711936 : -1));
	}
}
