package dev.lockout.mole;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Everybody who lives here without having a part in it, and the carts that go round in the mine. */
final class Life {
	private static final int CARTS = 4;
	/** Blocks a tick, about as fast as a sprinting horse. */
	private static final double SPEED = 0.36;

	private final MoleMode mode;
	private final ServerLevel level;
	private final List<AbstractMinecart> carts = new ArrayList<>();
	private final List<Villager> people = new ArrayList<>();
	private final List<Mob> animals = new ArrayList<>();
	private int graves;

	Life(MoleMode mode) {
		this.mode = mode;
		level = mode.level();
	}

	void populate() {
		person(8.6, -7.6, 0, VillagerProfession.FARMER);
		person(-8.4, 7.2, 180, VillagerProfession.FISHERMAN);
		person(36, 27, 90, VillagerProfession.WEAPONSMITH);
		person(-44, -3, 90, VillagerProfession.CLERIC);
		animal(EntityTypes.CAT, 4, 0, 6, 7);
		animal(EntityTypes.CAT, -14, 0, 9, 7);
		for (int i = 0; i < 4; i++) animal(EntityTypes.CHICKEN, -32 + i, 0, -26, 6);
		animal(EntityTypes.IRON_GOLEM, 3, 0, -13, 6);
		for (int i = 0; i < 3; i++) animal(EntityTypes.AXOLOTL, -3 + i, Town.DEEP - 1, 26, 4);
		for (int i = 0; i < 4; i++) animal(EntityTypes.TROPICAL_FISH, -10 + i * 3, -2, 37, 10);
		animal(EntityTypes.FROG, -12, 0, 29, 6);
		for (int i = 0; i < 3; i++) animal(EntityTypes.BAT, 6 + i, Town.DEEP + 6, -4, 12);
		for (int i = 0; i < 2; i++) animal(EntityTypes.BEE, 12 + i, 3, 13, 7);
		for (int i = 0; i < CARTS; i++) {
			int[] at = Town.LOOP[Town.LOOP.length * i / CARTS + 3];
			AbstractMinecart cart = EntityTypes.MINECART.create(level, EntitySpawnReason.EVENT);
			if (cart == null) continue;
			Vec3 p = Town.vec(at[0], Town.DEEP + 0.1, at[1]);
			cart.setInitialPos(p.x, p.y, p.z);
			cart.setPermanentlyInvulnerable(true);
			level.addFreshEntity(cart);
			carts.add(cart);
		}
	}

	private void person(double x, double z, float yaw, ResourceKey<VillagerProfession> work) {
		Villager v = put(EntityTypes.VILLAGER, x, 0, z, yaw);
		if (v == null) return;
		v.setNoAi(true);
		v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), work));
		people.add(v);
	}

	private void animal(EntityType<? extends Mob> type, double x, double y, double z, int home) {
		Mob mob = put(type, x, y, z, 0);
		if (mob == null) return;
		mob.setHomeTo(BlockPos.containing(Town.vec(x, y, z)), home);
		animals.add(mob);
	}

	private <T extends Mob> T put(EntityType<T> type, double x, double y, double z, float yaw) {
		T mob = type.create(level, EntitySpawnReason.EVENT);
		if (mob == null) return null;
		Vec3 at = Town.vec(x, y, z);
		mob.snapTo(at.x, at.y, at.z, yaw, 0);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
		mob.setPersistenceRequired();
		mob.setPermanentlyInvulnerable(true);
		level.addFreshEntity(mob);
		return mob;
	}

	void tick() {
		for (AbstractMinecart cart : carts) drive(cart);
		if (mode.now() % 10 == 0) for (Villager v : people) mode.greet(v);
		// Nobody gets lost, and the fish stay in the water.
		if (mode.now() % 100 == 0) for (Mob mob : animals) {
			if (!mob.hasHome() || mob.isWithinHome()) continue;
			BlockPos home = mob.getHomePosition();
			if (mob.blockPosition().distSqr(home) > 4 * mob.getHomeRadius() * mob.getHomeRadius()) mob.teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
		}
	}

	/** Always on to the next piece of rail, whatever has slowed it down. */
	private void drive(AbstractMinecart cart) {
		Vec3 at = Town.local(cart.position());
		int next = 0;
		double best = Double.MAX_VALUE;
		int[][] way = Town.LOOP;
		for (int i = 0; i < way.length; i++) {
			double d = Math.hypot(way[i][0] - at.x, way[i][1] - at.z);
			if (d < best) {
				best = d;
				next = i;
			}
		}
		int[] here = way[next], there = way[(next + 1) % way.length];
		if (best > 2) {
			Vec3 back = Town.vec(here[0], Town.DEEP + 0.1, here[1]);
			cart.setPos(back.x, back.y, back.z);
		}
		Vec3 v = cart.getDeltaMovement();
		int dx = there[0] - here[0], dz = there[1] - here[1];
		// In a curve the rail itself turns the cart round.
		if (Math.hypot(v.x, v.z) < SPEED * 0.8 || v.x * dx + v.z * dz < -0.05) cart.setDeltaMovement(dx * SPEED, v.y, dz * SPEED);
	}

	boolean ride(Miner m, net.minecraft.world.entity.Entity target) {
		return m.player != null && target instanceof AbstractMinecart cart && carts.contains(cart) && cart.getPassengers().isEmpty() && m.player.startRiding(cart);
	}

	/** A sign in the row next to the chapel, for as long as the shift lasts. */
	void bury(Miner m, boolean lava) {
		if (graves >= 6) return;
		int x = -38 + graves++ * 2;
		BlockPos at = Town.pos(x, 0, 6);
		level.setBlock(at, Blocks.DARK_OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 0), Ground.FLAGS);
		if (!(level.getBlockEntity(at) instanceof SignBlockEntity sign)) return;
		List<Component> lines = List.of(Component.empty(), Component.literal(m.name), Component.translatable("lockout.mole.grave." + (lava ? "lava" : "killed")), Component.empty());
		sign.setText(new SignText(lines, lines, DyeColor.WHITE, true), SignTextSlot.FRONT);
		level.sendBlockUpdated(at, sign.getBlockState(), sign.getBlockState(), Ground.FLAGS);
	}
}
