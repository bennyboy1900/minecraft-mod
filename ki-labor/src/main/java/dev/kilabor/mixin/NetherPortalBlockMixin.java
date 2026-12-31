package dev.kilabor.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kilabor.play.Lane;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A portal leads into the other world of the same lane. */
@Mixin(net.minecraft.world.level.block.NetherPortalBlock.class)
abstract class NetherPortalBlockMixin {
	@ModifyExpressionValue(method = "getPortalDestination", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;dimension()Lnet/minecraft/resources/ResourceKey;"))
	private ResourceKey<Level> kilabor$kind(ResourceKey<Level> key) {
		return Lane.canon(key);
	}

	@WrapOperation(method = "getPortalDestination", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
	private ServerLevel kilabor$beside(MinecraftServer server, ResourceKey<Level> to, Operation<ServerLevel> get, ServerLevel from, Entity entity, BlockPos pos) {
		return Lane.canon(from.dimension()) == from.dimension() ? get.call(server, to) : Lane.beside(from, to);
	}
}
