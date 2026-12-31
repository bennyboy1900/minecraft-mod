package dev.lockout.manhunt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The three places in the middle of the mode Warlord, and what each of them is good for: A is a gold mine and pays, B has
 * a machine that throws stones at the other castle, and from C the dead come back sooner, with somebody new now and then.
 */
final class Outposts {
	static final int MINE = 0, ENGINE = 1, CAMP = 2;
	/** What the mine pays on top, how many of them come for nothing, and how often. */
	static final int GOLD = 6, SOONER = 20 * 6, RECRUITS = 4, DRAFT = 20 * 45;
	private static final int LOAD = 20 * 14, FLIGHT = 56;

	private final class Stone {
		final Display.BlockDisplay thing;
		final Vec3 from, to;
		final int team;
		int age;

		Stone(Vec3 from, Vec3 to, int team) {
			this.from = from;
			this.to = to;
			this.team = team;
			thing = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, war.field().level);
			thing.setBlockState(Blocks.MAGMA_BLOCK.defaultBlockState());
			thing.setTransformation(new com.mojang.math.Transformation(new org.joml.Vector3f(-0.7F, -0.7F, -0.7F), null, new org.joml.Vector3f(1.4F, 1.4F, 1.4F), null));
			thing.setPosRotInterpolationDuration(2);
			thing.snapTo(from.x, from.y, from.z);
			war.field().level.addFreshEntity(thing);
		}
	}

	private final Warlord war;
	private final List<Stone> stones = new ArrayList<>();
	/** Ticks until it throws again, and since it has thrown. */
	private int load = LOAD, thrown = 999, draft;
	private final int[] drafted = new int[2];

	Outposts(Warlord war) {
		this.war = war;
	}

	int owner(int i) {
		return war.flags.size() > i ? war.flags.get(i).owner : -1;
	}

	boolean all(int team) {
		return owner(0) == team && owner(1) == team && owner(2) == team;
	}

	private int loading() {
		return all(owner(ENGINE)) ? LOAD * 3 / 5 : LOAD;
	}

	/** How far it is loaded, from 0 to 100. */
	int loaded() {
		return owner(ENGINE) < 0 ? 0 : Math.clamp(100 - load * 100 / loading(), 0, 100);
	}

	void tick() {
		stones.removeIf(this::fly);
		if (thrown < 999 && ++thrown == 16) paint();
		if (!war.open() || war.time() < 0) return;
		int gunner = owner(ENGINE);
		if (gunner < 0 || war.camps[1 - gunner].bed <= 0 && prey(gunner) == null) load = Math.min(loading(), load + 1);
		else if (--load <= 0) {
			load = loading();
			shoot(gunner);
		}
		int host = owner(CAMP);
		if (host < 0 || war.camps[host].bed <= 0 || drafted[host] >= RECRUITS) draft = 0;
		else if (++draft >= DRAFT) {
			draft = 0;
			drafted[host]++;
			int squad = 1;
			for (int s = 2; s < 4; s++) if (count(host, s) < count(host, squad)) squad = s;
			if (war.enlist(war.camps[host], squad)) war.news("iron_sword", "lockout.warlord.news.recruit", war.side(host).getDisplayName());
		}
	}

	private long count(int team, int squad) {
		return war.army(team).stream().filter(t -> war.duty(t).squad == squad).count();
	}

	/** Whoever is left of them, once there is no bed to throw at. */
	private Troop prey(int team) {
		return war.all.stream().filter(t -> t.team != team && t.alive()).findFirst().orElse(null);
	}

	private Vec3 mouth() {
		BlockPos e = war.field().engine;
		return e == null ? war.flags.get(ENGINE).mid().add(0, 7, 0) : Vec3.atCenterOf(e.above(9));
	}

	private void shoot(int team) {
		Camp enemy = war.camps[1 - team];
		Vec3 to = enemy.bed > 0 ? enemy.bedside() : prey(team).pos;
		to = to.add(war.random.nextDouble() * 3 - 1.5, 0, war.random.nextDouble() * 3 - 1.5);
		Vec3 from = mouth();
		stones.add(new Stone(from, to, team));
		thrown = 0;
		paint();
		ServerLevel w = war.field().level;
		w.playSound(null, from.x, from.y, from.z, SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 3, 0.5F);
		w.playSound(null, from.x, from.y, from.z, SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 2, 0.6F);
		w.sendParticles(ParticleTypes.CLOUD, from.x, from.y - 2, from.z, 14, 0.6, 0.6, 0.6, 0.05);
	}

	/** @return whether it has come down */
	private boolean fly(Stone s) {
		ServerLevel w = war.field().level;
		double t = ++s.age / (double) FLIGHT, high = 12 + s.from.distanceTo(s.to) * 0.3;
		Vec3 at = s.from.lerp(s.to, t).add(0, 4 * high * t * (1 - t), 0);
		s.thing.setPos(at.x, at.y, at.z);
		s.thing.setYRot(s.age * 14);
		w.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, at.x, at.y, at.z, 2, 0.2, 0.2, 0.2, 0.01);
		w.sendParticles(ParticleTypes.FLAME, true, true, at.x, at.y, at.z, 3, 0.3, 0.3, 0.3, 0.02);
		if (s.age < FLIGHT) return false;
		s.thing.discard();
		w.sendParticles(ParticleTypes.EXPLOSION, true, true, at.x, at.y + 0.6, at.z, 5, 1, 0.5, 1, 0);
		w.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.5, at.z, 18, 0.8, 0.3, 0.8, 0);
		w.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3, 0.8F);
		for (Troop o : war.around(at, 3.4)) if (o.team != s.team) {
			o.body.hurtServer(w, w.damageSources().explosion(null, null), 6);
			Vec3 away = o.pos.subtract(at).multiply(1, 0, 1).normalize().scale(0.5);
			o.body.push(away.x, 0.3, away.z);
		}
		Camp c = war.camps[1 - s.team];
		if (c.bed <= 0 || war.curtain >= 0) return true;
		war.camps[s.team].shots++;
		// Whoever has built walls gets something for it: they break first.
		int walls = c.breach(4);
		war.strikeBed(c, walls >= 4 ? 1.5F : 5, null);
		return true;
	}

	// ------------------------------------------------------------------ what one sees

	private static String color(int owner, String thing) {
		return (owner < 0 ? "white_" : owner == 0 ? "red_" : "blue_") + thing;
	}

	/** Banners, light and edge in the colour of whoever holds it, and everything that was blown up is back. */
	void paint() {
		Field f = war.field();
		f.kept.forEach((p, s) -> {
			if (!f.level.getBlockState(p).is(s.getBlock()) && f.trims.stream().noneMatch(l -> l.contains(p))) f.level.setBlock(p, s, 2 | 16 | 32);
		});
		for (int i = 0; i < f.lights.size(); i++) {
			int o = owner(i);
			f.paint(f.lights.get(i), color(o, "stained_glass"));
			for (Field.Cloth c : f.banners.get(i)) f.paint(c.at(), color(o, "wall_banner") + "[facing=" + c.way() + "]");
			for (BlockPos p : f.trims.get(i)) f.paint(p, o < 0 ? "polished_andesite" : o == 0 ? "red_nether_bricks" : "lapis_block");
		}
		engine(f, owner(ENGINE));
	}

	/** The arm lies back while it is loaded and stands up when it has thrown. */
	private void engine(Field f, int owner) {
		if (f.engine == null) return;
		int way = owner == 1 ? -1 : 1;
		boolean up = owner >= 0 && thrown < 16;
		List<BlockPos> arm = new ArrayList<>();
		BlockPos axle = f.engine.above(4);
		String log = "stripped_dark_oak_log", front = "iron_block";
		for (int k = 1; k < 5; k++) arm.add(up ? axle.offset(0, k, 0) : axle.offset(-way * k, owner < 0 ? 0 : -k / 2, 0));
		List<BlockPos> weight = up ? List.of(axle.below(), axle.below(2)) : List.of(axle.offset(way, owner < 0 ? 0 : 1, 0), axle.offset(way * 2, owner < 0 ? 0 : 1, 0));
		for (int dx = -4; dx <= 4; dx++) for (int y = -3; y <= 5; y++) {
			BlockPos p = axle.offset(dx, y, 0);
			if (p.equals(axle)) f.paint(p, log + "[axis=z]");
			else if (arm.contains(p)) f.paint(p, p.equals(arm.getLast()) ? "magma_block" : log + (up ? "[axis=y]" : "[axis=x]"));
			else if (weight.contains(p)) f.paint(p, p.equals(weight.getLast()) ? owner < 0 ? "white_wool" : color(owner, "wool") : front);
			else if (y > -3 || dx != 0) if (!f.level.getBlockState(p).isAir()) f.paint(p, "air");
		}
	}

	Component name(int i) {
		return Component.translatable("lockout.warlord.post." + i);
	}
}
