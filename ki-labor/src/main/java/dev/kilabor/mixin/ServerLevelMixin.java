package dev.kilabor.mixin;

import dev.kilabor.play.Near;
import dev.kilabor.play.Puppet;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kilabor.play.Lane;
import dev.kilabor.play.Tape;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a recording plays, nothing in the world happens on its own. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	/** Every lane is made from a seed of its own. */
	@ModifyExpressionValue(method = {"<init>", "getSeed"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/WorldGenSettings;options()Lnet/minecraft/world/level/levelgen/WorldOptions;"))
	private WorldOptions kilabor$seed(WorldOptions options) {
		Long own = Lane.seed(((ServerLevel) (Object) this).dimension());
		return own == null ? options : new WorldOptions(own, options.generateStructures(), false);
	}

	@Inject(method = "tickFluid", at = @At("HEAD"), cancellable = true)
	private void kilabor$fluid(BlockPos pos, Fluid fluid, CallbackInfo ci) {
		if (Lane.still((ServerLevel) (Object) this)) ci.cancel();
	}

	@Inject(method = "tickBlock", at = @At("HEAD"), cancellable = true)
	private void kilabor$block(BlockPos pos, Block block, CallbackInfo ci) {
		if (Lane.still((ServerLevel) (Object) this)) ci.cancel();
	}

	@Inject(method = "tickChunk", at = @At("HEAD"), cancellable = true)
	private void kilabor$chunk(LevelChunk chunk, int speed, CallbackInfo ci) {
		if (Lane.still((ServerLevel) (Object) this) || !Near.hot((ServerLevel) (Object) this, chunk.getPos().pack())) ci.cancel();
	}

	@Inject(method = "tickCustomSpawners", at = @At("HEAD"), cancellable = true)
	private void kilabor$spawners(boolean enemies, CallbackInfo ci) {
		if (Lane.still((ServerLevel) (Object) this)) ci.cancel();
	}

	@Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
	private void kilabor$entity(Entity entity, CallbackInfo ci) {
		if (!Lane.still((ServerLevel) (Object) this)) {
			// A cow nobody can see need not think.
			if (entity instanceof Mob && !(entity instanceof EnderDragon) && !(entity instanceof Puppet) && !Near.hot((ServerLevel) (Object) this, ChunkPos.pack(entity.blockPosition()))) ci.cancel();
			return;
		}
		if (entity instanceof Player) return;
		entity.setOldPosAndRot();
		entity.tickCount++;
		ci.cancel();
	}

	@Inject(method = "broadcastEntityEvent", at = @At("HEAD"))
	private void kilabor$event(Entity entity, byte event, CallbackInfo ci) {
		Tape.event(entity, event);
	}

	@Inject(method = "broadcastDamageEvent", at = @At("HEAD"))
	private void kilabor$hurt(Entity entity, DamageSource source, CallbackInfo ci) {
		Tape.hurt(entity);
	}

	@Inject(method = "explode", at = @At("HEAD"))
	private void kilabor$boom(Entity source, DamageSource damage, net.minecraft.world.level.ExplosionDamageCalculator calculator, double x, double y, double z, float radius, boolean fire, net.minecraft.world.level.Level.ExplosionInteraction kind, net.minecraft.core.particles.ParticleOptions small, net.minecraft.core.particles.ParticleOptions large, net.minecraft.util.random.WeightedList<net.minecraft.core.particles.ExplosionParticleInfo> blocks, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound, CallbackInfo ci) {
		Tape.boom((ServerLevel) (Object) this, x, y, z);
	}
}
