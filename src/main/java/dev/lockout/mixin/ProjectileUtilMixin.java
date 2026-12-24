package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.events.Heads;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Collection;
import java.util.function.Predicate;

/** Whatever looks for somebody to hit also finds the big heads. */
@Mixin(ProjectileUtil.class)
abstract class ProjectileUtilMixin {
	@ModifyReturnValue(method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;", at = @At("RETURN"))
	private static EntityHitResult lockout$look(EntityHitResult found, Entity except, Vec3 from, Vec3 to, AABB box, Predicate<Entity> matching, double most) {
		return Heads.closer(found, except, from, to, box, matching, most, 0);
	}

	@ModifyReturnValue(method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;", at = @At("RETURN"))
	private static EntityHitResult lockout$shot(EntityHitResult found, Level level, Entity source, Vec3 from, Vec3 to, AABB box, Predicate<Entity> matching, float margin) {
		return Heads.closer(found, source, from, to, box, matching, Double.MAX_VALUE, margin);
	}

	@ModifyReturnValue(method = "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;ZZ)Ljava/util/Collection;", at = @At("RETURN"))
	private static Collection<EntityHitResult> lockout$many(Collection<EntityHitResult> found, Level level, Entity source, Vec3 from, Vec3 to, AABB box, Predicate<Entity> matching, float margin, ClipContext.Block clip, boolean inside, boolean surface) {
		Heads.more(found, source, from, to, box, matching, margin);
		return found;
	}
}
