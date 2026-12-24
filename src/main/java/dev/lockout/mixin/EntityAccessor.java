package dev.lockout.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface EntityAccessor {
	/** 0 as long as the entity is being created, when getId() throws. */
	@Accessor("id")
	int lockout$rawId();
}
