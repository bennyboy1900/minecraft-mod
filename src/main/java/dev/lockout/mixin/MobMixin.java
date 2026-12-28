package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.events.RoleSwap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

@Mixin(Mob.class)
abstract class MobMixin {
	/** Whoever has swapped roles drops what belongs to the new one. */
	@ModifyReturnValue(method = "getLootTable", at = @At("RETURN"))
	private Optional<ResourceKey<LootTable>> lockout$loot(Optional<ResourceKey<LootTable>> original) {
		return RoleSwap.loot((Mob) (Object) this, original);
	}
}
