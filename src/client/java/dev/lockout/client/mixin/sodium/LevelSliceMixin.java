package dev.lockout.client.mixin.sodium;

import dev.lockout.client.render.GlassFloor;
import dev.lockout.client.render.WorldLoad;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same for Sodium, which builds its chunks from its own copy of the world. Without Sodium this does nothing. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
abstract class LevelSliceMixin {
	@Shadow(remap = false)
	private BlockState[][] blockArrays;
	@Shadow(remap = false)
	private int originBlockX;
	@Shadow(remap = false)
	private int originBlockY;
	@Shadow(remap = false)
	private int originBlockZ;

	@Inject(method = "copyData", at = @At("TAIL"), remap = false, require = 0)
	private void lockout$missing(CallbackInfo ci) {
		boolean glass = GlassFloor.near(originBlockX, originBlockZ, originBlockX + 47, originBlockZ + 47);
		if (!WorldLoad.active() && !glass) return;
		// Three sections in each direction, the origin is the corner of the first one.
		for (int section = 0; section < blockArrays.length; section++) {
			BlockState[] states = blockArrays[section];
			if (states == null) continue;
			int sx = originBlockX + section % 3 * 16, sz = originBlockZ + section / 3 % 3 * 16, sy = originBlockY + section / 9 * 16;
			for (int i = 0; i < states.length; i++) {
				if (states[i] == null) continue;
				int x = sx + (i & 15), y = sy + (i >> 8 & 15), z = sz + (i >> 4 & 15);
				if (WorldLoad.active() && WorldLoad.missing(x, y, z)) states[i] = WorldLoad.air();
				else if (glass) states[i] = GlassFloor.see(states[i], x, y, z);
			}
		}
	}
}
