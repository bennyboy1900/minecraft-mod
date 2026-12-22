package dev.lockout.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.EndSpikeFeature;

/** Rounds share one world, so a dragon that an earlier round has beaten has to come back. */
public final class DragonFight {
	/** Implemented by the fight itself. */
	public interface Renewable {
		void lockout$renew();
	}

	private DragonFight() {
	}

	/** The dragon appears as soon as somebody enters the End. */
	public static void renew(MinecraftServer server) {
		ServerLevel end = server.getLevel(Level.END);
		if (end != null && end.getDragonFight() instanceof Renewable fight) fight.lockout$renew();
	}

	public static void restoreCrystals(ServerLevel level) {
		for (EndSpikeFeature.EndSpike spike : EndSpikeFeature.getSpikesForLevel(level)) {
			if (!level.getEntitiesOfClass(EndCrystal.class, spike.getTopBoundingBox()).isEmpty()) continue;
			BlockPos top = new BlockPos(spike.getCenterX(), spike.getHeight(), spike.getCenterZ());
			level.setBlockAndUpdate(top, Blocks.BEDROCK.defaultBlockState());
			level.setBlockAndUpdate(top.above(), Blocks.FIRE.defaultBlockState());
			level.addFreshEntity(new EndCrystal(level, top.getX() + 0.5, top.getY() + 1, top.getZ() + 0.5));
		}
	}
}
