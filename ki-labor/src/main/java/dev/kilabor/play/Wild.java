package dev.kilabor.play;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressStructure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The game only fills the world around people. Around somebody who plays all alone out there this does it, by the same rules. */
final class Wild {
	private static final int NEAR = 24, FAR = 72, CAP = 18;
	/** Down there nothing hides in caves below him: seventy around a person, and that is the share of this piece of land. */
	private static final int NETHER = 27;

	private Wild() {
	}

	static void tick(ServerLevel level, Vec3 pos, int age) {
		if (age % 4 != 0 || level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().get(GameRules.SPAWN_MOBS)) return;
		// Somebody is here, so the game takes care of it.
		if (level.getNearestPlayer(pos.x, pos.y, pos.z, 96, e -> !e.isSpectator()) != null) return;
		if (age % 200 == 0) for (Mob m : level.getEntitiesOfClass(Mob.class, AABB.ofSize(pos, 320, 256, 320), m -> stray(m) && m.position().distanceTo(pos) > 128)) {
			if (level.getEntitiesOfClass(Puppet.class, m.getBoundingBox().inflate(110)).isEmpty() && m.removeWhenFarAway(1e6) && level.getNearestPlayer(m, 128) == null) m.discard();
		}
		// Around a player those that nobody has bothered with for a while disappear, and others come. Otherwise a crowd in some cave keeps everything else away for ever.
		if (age % 200 == 0) for (Mob m : level.getEntitiesOfClass(Mob.class, AABB.ofSize(pos, 256, 256, 256), m -> stray(m) && m.getTarget() == null && m.position().distanceTo(pos) > 32)) {
			if (level.getRandom().nextInt(5) == 0 && level.getEntitiesOfClass(Puppet.class, m.getBoundingBox().inflate(32)).isEmpty() && m.removeWhenFarAway(4000) && level.getNearestPlayer(m, 32) == null) m.discard();
		}
		if (level.getEntitiesOfClass(Mob.class, AABB.ofSize(pos, FAR * 2, 96, FAR * 2), m -> m instanceof Enemy).size() >= (Lane.kind(level) == net.minecraft.world.level.Level.NETHER ? NETHER : CAP)) return;
		var random = level.getRandom();
		for (int i = 0; i < 14; i++) {
			double angle = random.nextDouble() * Math.PI * 2, far = NEAR + random.nextDouble() * (FAR - NEAR);
			BlockPos p = BlockPos.containing(pos.x + Math.sin(angle) * far, pos.y + random.nextInt(49) - 24, pos.z + Math.cos(angle) * far);
			if (level.isOutsideBuildHeight(p) || !level.isPositionEntityTicking(p) || !level.getBlockState(p).isAir()) continue;
			for (int n = 0; n < 12 && level.getBlockState(p.below()).isAir(); n++) p = p.below();
			group(level, p);
		}
	}

	private static void group(ServerLevel level, BlockPos start) {
		var random = level.getRandom();
		var structures = level.structureManager();
		var from = NaturalSpawner.isInNetherFortressBounds(start, level, MobCategory.MONSTER, structures) ? NetherFortressStructure.FORTRESS_ENEMIES : level.getChunkSource().getGenerator().getMobsAt(level, structures, MobCategory.MONSTER, start);
		MobSpawnSettings.SpawnerData what = from.getRandom(random).orElse(null);
		if (what == null || !what.type().canSummon()) return;
		int amount = what.count().sample(random);
		net.minecraft.world.entity.SpawnGroupData group = null;
		for (int i = 0; i < amount; i++) {
			BlockPos p = i == 0 ? start : start.offset(Mth.nextInt(random, -5, 5), 0, Mth.nextInt(random, -5, 5));
			if (!SpawnPlacements.isSpawnPositionOk(what.type(), level, p) || !SpawnPlacements.checkSpawnRules(what.type(), level, EntitySpawnReason.NATURAL, p, random) || !level.noCollision(what.type().getSpawnAABB(p.getX() + 0.5, p.getY(), p.getZ() + 0.5))) continue;
			if (!(what.type().create(level, EntitySpawnReason.NATURAL) instanceof Mob mob)) return;
			mob.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, random.nextFloat() * 360, 0);
			if (!mob.checkSpawnRules(level, EntitySpawnReason.NATURAL) || !mob.checkSpawnObstruction(level)) continue;
			group = mob.finalizeSpawn(level, level.getCurrentDifficultyAt(p), EntitySpawnReason.NATURAL, group);
			level.addFreshEntityWithPassengers(mob);
		}
	}

	/** Where nobody has been for a while there are no monsters either. That goes for the place where one wakes up again. */
	static void clear(ServerLevel level, Vec3 pos) {
		for (Mob m : level.getEntitiesOfClass(Mob.class, AABB.ofSize(pos, 96, 96, 96), Wild::stray)) if (level.getNearestPlayer(m.getX(), m.getY(), m.getZ(), 48, e -> !e.isSpectator()) == null) m.discard();
	}

	/** Nobody misses a zombie. The dragon would be missed. */
	private static boolean stray(Mob m) {
		return m instanceof Enemy && !m.isPersistenceRequired() && !(m instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) && !(m instanceof net.minecraft.world.entity.boss.wither.WitherBoss);
	}
}
