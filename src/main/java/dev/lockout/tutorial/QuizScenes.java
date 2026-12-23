package dev.lockout.tutorial;

import dev.lockout.Sounds;
import dev.lockout.quiz.Backlot;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Demo;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Studio;
import dev.lockout.tutorial.Film.Actor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The scenes of the trailer for the quiz. The studio, the host and the screen are those of a real show, which does here
 * what the script says. The arenas are the real ones as well, only the players in them are actors.
 */
final class QuizScenes {
	private static final int[] SHIRTS = {0xE5483F, 0x3F7BE5, 0x4FBF45, 0xF2B632, 0xB057E0, 0x35C2C9};
	private static final int NORTH = 180;
	private static final int SOUTH = 0;

	private final Film f;
	private final Show show;
	private final List<Actor> cast = new ArrayList<>();
	private final List<Entity> things = new ArrayList<>();
	private final List<Mob> mobs = new ArrayList<>();
	private final Random random = new Random();
	private int t;
	/** Middle of the arena the current scene plays in. */
	private int ox, oz;

	QuizScenes(Film film, Show show) {
		f = film;
		this.show = show;
	}

	void play(String id, int tick) {
		t = tick;
		if (t == 0) {
			clear();
			random.setSeed(id.hashCode());
		}
		switch (id) {
			case "quiz_open" -> open();
			case "quiz_studio" -> studio();
			case "quiz_formats" -> formats();
			case "quiz_bid" -> bid();
			case "quiz_lab" -> lab();
			case "quiz_games" -> games();
			case "quiz_finale" -> finale();
			case "quiz_end" -> end();
			default -> throw new IllegalArgumentException("No scene " + id);
		}
	}

	private void clear() {
		cast.forEach(Actor::leave);
		things.forEach(Entity::discard);
		mobs.forEach(Entity::discard);
		cast.clear();
		things.clear();
		mobs.clear();
	}

	// ------------------------------------------------------------------ tools

	private void go(int[] arena) {
		ox = arena[0];
		oz = arena[1];
	}

	private Actor join(double x, double y, double z, float yaw) {
		Actor actor = f.actor(cast.size() + 1, ox + x, y, oz + z, yaw).team(SHIRTS[cast.size() % SHIRTS.length]);
		cast.add(actor);
		return actor;
	}

	private void cue(int at, SoundEvent sound) {
		if (t == at) show.cue(sound);
	}

	private void crowd(int at, String mood, double power) {
		if (t == at) show.crowd(mood, power);
	}

	private void noise(double x, double y, double z, String sound, double volume, double pitch) {
		f.sound(ox + x, y, oz + z, sound, volume, pitch);
	}

	private void block(int x, int y, int z, String state) {
		f.level.setBlock(f.pos(ox + x, y, oz + z), f.blocks.state(state), 2);
	}

	/** Takes a floor block away and lets it crumble. */
	private void crumble(int x, int y, int z, boolean loud) {
		var pos = f.pos(ox + x, y, oz + z);
		if (f.level.getBlockState(pos).isAir()) return;
		f.particles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, f.level.getBlockState(pos)), ox + x, y + 0.6, oz + z, 6, 0.3, 0.05);
		block(x, y, z, "air");
		if (loud) noise(x, y, z, "block.sand.break", 0.9, 0.9 + random.nextDouble() * 0.3);
	}

	private Entity shoot(String what, double x, double y, double z, double dx, double dy, double dz) {
		Entity e = f.entity("{id:\"minecraft:" + what + "\",Silent:1b,Motion:[" + dx + "," + dy + "," + dz + "]}", ox + x, y, oz + z);
		things.add(e);
		return e;
	}

	// ------------------------------------------------------------------ the show

	private void open() {
		if (t == 0) {
			show.music("silence");
			show.light("dark", 0);
			show.spotlight("host");
			show.card("dark");
			show.hostAt(0, 6.6, 0);
			show.hostLook("desks", "talk");
			show.crowd("count", 0.5);
		}
		if (t == 36) f.sound(0, 3, 8, "block.lever.click", 1, 0.6);
		if (t == 38) f.sound(0, 3, 8, "block.beacon.activate", 0.5, 1.6);
	}

	private void studio() {
		if (t == 0) {
			show.spotlight("");
			show.music("opening");
			show.light("gold", 1);
			show.crowd("cheer", 1);
			show.card("dark");
			f.sound(0, 6, 0, "block.beacon.power_select", 1, 1.2);
		}
		if (t == 72) {
			show.card("title", "text", "Q U I Z", "sub", "mit Rainer Zufall");
			show.cue(Sounds.QZ_THEME);
		}
		if (t == 76) show.hostAt(-6.5, -7, 0);
		crowd(120, "clap", 0.9);
	}

	private void formats() {
		if (t == 0) {
			show.light("blue", 0.9);
			show.card("scale", "text", "Wie hoch ist ein {entity.minecraft.enderman}?", "icon", "enderman_spawn_egg", "min", 0, "max", 60, "decimals", 1, "unit", "Blöcke", "points", 100,
					"truth", 29, "solved", show.now(), "ruler", Demo.ruler("ruler:enderman"));
			show.music("fast");
			show.props.down(1);
		}
		if (t == 2) {
			Demo.put(show, "ruler:enderman");
			show.props.up(26);
			show.cue(Sounds.QZ_LIFT);
		}
		if (t == 34) f.sound(0, 3, 0, "entity.enderman.ambient", 1, 1);
		if (t == 58) {
			show.card("craft", "text", "Rezept: {block.minecraft.piston}. Was fehlt?", "grid",
					List.of("oak_planks", "oak_planks", "oak_planks", "cobblestone", "iron_ingot", "cobblestone", "cobblestone", "?", "cobblestone"), "result", "piston",
					"answers", List.of("{item.minecraft.redstone}", "{item.minecraft.slime_ball}", "{item.minecraft.gold_ingot}", "{block.minecraft.lever}"),
					"icons", List.of("redstone", "slime_ball", "gold_ingot", "lever"), "points", 50);
			show.cue(Sounds.QZ_FORMAT);
		}
		if (t == 104) {
			show.card("zoom", "texture", "block/jack_o_lantern", "x", 0.35, "y", 0.4, "ticks", 36, "start", show.now() + 4, "points", 100, "answers",
					List.of("{block.minecraft.magma_block}", "{block.minecraft.jack_o_lantern}", "{block.minecraft.shroomlight}", "{block.minecraft.honeycomb_block}"));
			show.cue(Sounds.QZ_FORMAT);
			show.hostAt(6.5, -13.2, 0);
		}
		if (t == 150) show.cue(Sounds.QZ_QUESTION);
		int[] seats = {3, 1, 4, 0, 2};
		for (int i = 0; i < 5; i++) if (t == 158 + i * 7) {
			show.effect(i == 0 ? "buzz" : "answered", "seat", seats[i]);
			if (i == 0) show.cue(Sounds.QZ_BUZZ, 0.6F, 1.2F);
		}
		crowd(176, "cheer", 0.8);
	}

	private static final int[][] BIDS = {{14, 0, 8}, {40, 2, 12}, {62, 4, 14}, {84, 1, 20}};

	private void bid() {
		if (t == 0) {
			show.light("violet", 0.9);
			show.music("think");
			show.card("dare", "title", "Wie viele Zombies besiegst du gleichzeitig?", "rules", "Alle kommen gleichzeitig. Zwei Minuten Zeit.", "unit", "Gegner", "icon", "zombie_spawn_egg", "gear", List.of("iron_sword", "leather_chestplate"),
					"points", 100, "bonus", 50, "from", 11, "lower", false, "luck", false, "bids", List.of());
			show.cue(Sounds.QZ_FORMAT);
		}
		List<int[]> history = new ArrayList<>();
		for (int i = 0; i < BIDS.length; i++) {
			if (t < BIDS[i][0]) continue;
			history.add(new int[] {BIDS[i][1], BIDS[i][2]});
			if (t > BIDS[i][0]) continue;
			show.show("bids", history, "high", BIDS[i][1], "value", BIDS[i][2], "hard", BIDS[i][2] > 11, "bidAt", show.now());
			show.cue(Sounds.QZ_PLING, 1, 1 + i * 0.15F);
			show.crowd(i == 3 ? "gasp" : "clap", i == 3 ? 1 : 0.4);
			show.effect("answered", "seat", BIDS[i][1]);
		}
		if (t == 118) {
			show.music("silence");
			show.effect("buzz", "seat", 3);
			show.cue(Sounds.QZ_BUZZ);
			show.light("red", 0.8);
			show.show("doubt", 3);
		}
		if (t == 146) {
			show.gates(true);
			show.light("red", 0.35);
			show.hostLook("gate", "point");
		}
		if (t == 170) show.music("arena");
		horde(150);
	}

	/** Twenty of them, and one who had a big mouth. */
	private void horde(int from) {
		if (t < from) return;
		if (t == from) {
			go(Backlot.HALL);
			join(0, 0, 8, NORTH).hold("iron_sword").offhand("shield");
			for (int i = 0; i < 20; i++) {
				double x = (i % 7 - 3) * 2.1 + random.nextDouble(), z = -13 - i / 7 * 2.2 - random.nextDouble();
				mobs.add(f.mob(i % 6 == 5 ? EntityTypes.HUSK : EntityTypes.ZOMBIE, ox + x, 0, oz + z, SOUTH));
			}
		}
		Actor hero = cast.getFirst();
		int s = t - from;
		hero.look(ox + Math.sin(s * 0.08) * 3, 1.4, oz - 4);
		if (s > 104 && s % 9 == 0) hero.swing();
		for (int i = 0; i < mobs.size(); i++) {
			Mob m = mobs.get(i);
			if (m.isRemoved()) continue;
			double dx = hero.x - m.getX() + 0.5, dz = hero.z - m.getZ() + Studio.Z + 0.5, way = Math.hypot(dx, dz), speed = 0.15 + i % 5 * 0.018;
			float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			m.setAggressive(true);
			if (way < 1.7) speed = 0;
			f.place(m, m.getX() - 0.5 + dx / way * speed, 0, m.getZ() - Studio.Z - 0.5 + dz / way * speed, yaw);
			if ((s + i * 7) % 34 == 0) f.sound(m.getX(), 1, m.getZ() - Studio.Z, "entity.zombie.ambient", 1.6, 0.8 + i % 5 * 0.08);
			if (way < 2.4 && s > 104 && s % 9 == 0 && i % 4 == s / 9 % 4) f.hit(m, -dx / way * 1.6, -dz / way * 1.6);
		}
		crowd(from + 70, "cheer", 1);
	}

	// ------------------------------------------------------------------ experiments

	private void lab() {
		if (t == 0) {
			go(Backlot.HALL);
			show.gates(true);
			show.music("fast");
			show.light("violet", 0.8);
			mobs.add(f.mob(EntityTypes.WARDEN, ox - 6, 0, oz, -90));
			for (int i = 0; i < 3; i++) mobs.add(f.mob(EntityTypes.IRON_GOLEM, ox + 6.5 + i % 2 * 1.5, 0, oz - 4 + i * 4, 90));
			noise(-6, 1, 0, "entity.warden.roar", 1.6, 1);
		}
		if (t < 96) duel();
		if (t == 96) {
			clear();
			show.gates(false);
			show.light("blue", 1);
			show.props.down(1);
			show.card("format", "title", "Was passiert, wenn?", "rule", "Erst tippen, dann ausprobieren.", "icon", "tnt");
		}
		if (t == 98) {
			tank();
			show.props.up(34);
			show.cue(Sounds.QZ_LIFT);
			show.crowd("gasp", 0.7);
		}
		if (t > 104 && t < 146 && t % 4 == 0) f.particles(ParticleTypes.SPLASH, 0, 4.6 + show.props.height(), 0, 20, 1.2, 0.1);
		if (t == 146) {
			go(Backlot.HALL);
			wall(-6, "oak_planks");
			wall(0, "bricks");
			wall(6, "glass");
			for (int x = -6; x <= 6; x += 6) things.add(f.entity("{id:\"minecraft:tnt\",fuse:200}", ox + x, 0, oz + 2.2));
			noise(0, 1, 2, "entity.tnt.primed", 1.6, 1);
		}
		if (t >= 172 && t <= 180 && (t - 172) % 4 == 0) {
			int k = (t - 172) / 4;
			things.get(k).discard();
			f.boom(ox - 6 + k * 6, 0.6, oz + 1.6, 4);
			noise(-6 + k * 6, 1, 1.6, "entity.generic.explode", 4, 0.8 + k * 0.1);
			f.particles(ParticleTypes.EXPLOSION_EMITTER, ox - 6 + k * 6, 1.5, oz + 1, 2, 0.6, 0);
			f.particles(ParticleTypes.FLAME, ox - 6 + k * 6, 1, oz + 1, 40, 0.4, 0.25);
		}
		if (t == 200) {
			show.card("scale", "text", "Wie viele Blöcke fehlen jetzt?", "icon", "tnt", "min", 0, "max", 120, "decimals", 0, "unit", "Blöcke", "points", 100,
					"tips", List.of(new int[] {0, 35}, new int[] {1, 60}, new int[] {2, 72}, new int[] {3, 18}, new int[] {4, 90}), "tipsAt", show.now(), "truth", 71, "solved", show.now() + 8);
			show.light("gold", 1);
		}
		cue(224, Sounds.QZ_RIGHT);
		crowd(226, "stand", 1);
		if (t == 238) show.effect("confetti", "power", 0.6);
	}

	private void duel() {
		Mob warden = mobs.getFirst();
		double wx = -6 + Math.min(1, t / 26.0) * 6.6;
		f.place(warden, ox + wx, 0, oz, -90 + (float) Math.sin(t * 0.2) * 14);
		for (int i = 1; i < 4; i++) {
			Mob golem = mobs.get(i);
			if (golem.isRemoved()) continue;
			double side = (i - 2) * 1.9, near = Math.min(1, t / (24.0 + i * 3));
			double x = 6.5 + (3.1 - 6.5) * near + (i == 2 && t > 60 ? (t - 60) * 0.5 : 0), z = -8 + i * 4 + (side - (-8 + i * 4)) * near;
			f.place(golem, ox + x, i == 2 && t > 60 ? Math.sin(Math.min(1, (t - 60) / 14.0) * Math.PI) * 1.6 : 0, oz + z, 90);
			if (t > 28 && (t + i * 6) % 18 == 0) {
				f.level.broadcastEntityEvent(golem, (byte) 4);
				f.level.broadcastDamageEvent(warden, f.level.damageSources().generic());
				noise(x, 1, z, "entity.iron_golem.attack", 1.3, 1);
			}
			if (i == 2 && t == 76) {
				noise(x, 1, z, "entity.iron_golem.death", 1.4, 1);
				f.vanish(golem);
			}
		}
		if (t == 32 || t == 48 || t == 84) {
			f.level.broadcastEntityEvent(warden, (byte) 4);
			Mob victim = mobs.get(t == 48 ? 3 : 1);
			f.level.broadcastDamageEvent(victim, f.level.damageSources().generic());
			f.particles(ParticleTypes.CRIT, ox + 2.8, 1.6, oz + (t == 48 ? 1.9 : -1.9), 20, 0.4, 0.4);
			noise(1, 1, 0, "entity.warden.attack_impact", 1.6, 1);
		}
		if (t == 50) f.level.broadcastEntityEvent(warden, (byte) 62);
		if (t == 60) {
			noise(0, 1, 0, "entity.warden.sonic_boom", 2, 1);
			for (int i = 1; i < 8; i++) f.particles(ParticleTypes.SONIC_BOOM, ox + 1 + i, 1.8, oz, 1, 0, 0);
		}
	}

	private void tank() {
		var p = show.props;
		p.block("polished_blackstone", 0, 0, 0, 4.4, 0.35, 4.4);
		p.block("blue_stained_glass", 0, 0.36, 0, 3.96, 3.5, 3.96);
		for (int side = 0; side < 4; side++) {
			double a = side * Math.PI / 2;
			boolean along = side % 2 == 0;
			p.block("glass", Math.sin(a) * 2.05, 0.35, Math.cos(a) * 2.05, along ? 4.1 : 0.08, 4, along ? 0.08 : 4.1);
			p.block("gold_block", Math.sin(a) * 2.1, 4.35, Math.cos(a) * 2.1, along ? 4.4 : 0.2, 0.2, along ? 0.2 : 4.4);
		}
		p.block("tube_coral_block", -1, 0.4, -0.8, 1, 0.9, 1);
		p.block("fire_coral_block", 1, 0.4, 0.7, 0.8, 0.6, 0.8);
		p.mob(EntityTypes.AXOLOTL, 0.4, 1.4, 0.9, 60);
		p.mob(EntityTypes.TROPICAL_FISH, -0.9, 2.4, 1, -70);
		p.mob(EntityTypes.TROPICAL_FISH, 0.9, 2.9, 0.6, 110);
		p.mob(EntityTypes.PUFFERFISH, 0, 2, 0.2, 20);
		p.mob(EntityTypes.SQUID, -0.4, 2.7, -0.6, 0);
	}

	private void wall(int x, String of) {
		for (int dx = -2; dx <= 2; dx++) for (int y = 0; y < 5; y++) block(x + dx, y, 0, of);
	}

	// ------------------------------------------------------------------ games

	private static final int[] GAMES = {0, 46, 92, 138, 184, 226};

	private void games() {
		if (t == 0) show.music("arena");
		int part = 0;
		while (part < GAMES.length - 1 && t >= GAMES[part + 1]) part++;
		boolean first = t == GAMES[part];
		if (first) {
			clear();
			go(new int[][] {Backlot.WINTER, Backlot.SPLEEF, Backlot.BOATS, Backlot.TNTRUN, Backlot.RANGE, Backlot.DISCO}[part]);
		}
		int s = t - GAMES[part];
		switch (part) {
			case 0 -> snow(first, s);
			case 1 -> spleef(first, s);
			case 2 -> boats(first, s);
			case 3 -> tntRun(first, s);
			case 4 -> range(first, s);
			default -> dance(first, s);
		}
	}

	private void snow(boolean first, int s) {
		if (first) {
			join(-6, 0, 6, -120).hold("snowball");
			join(5, 0, 7, 140).hold("snowball");
			join(6, 0, -6, 60).hold("snowball");
			join(-5, 0, -5, -60).hold("snowball");
		}
		int[][] at = {{1, 2}, {0, 3}, {3, 0}, {2, 1}};
		for (int i = 0; i < 4; i++) {
			Actor a = cast.get(i), b = cast.get(at[s / 14 % 2 == 0 ? i : 3 - i][0]);
			a.look(b.x, 1, b.z);
			double turn = Math.sin(s * 0.13 + i * 2);
			a.x += Math.cos(s * 0.09 + i) * 0.13;
			a.z += turn * 0.09;
			a.body.setSprinting(true);
			if ((s + i * 4) % 11 == 3) {
				a.swing();
				double dx = b.x - a.x, dz = b.z - a.z, way = Math.hypot(dx, dz);
				shoot("snowball", a.x - ox, 1.6, a.z - oz, dx / way * 1.15, 0.12, dz / way * 1.15);
				noise(a.x - ox, 1, a.z - oz, "entity.snowball.throw", 1, 0.8);
			}
			if ((s + i * 4) % 11 == 10) {
				f.particles(ParticleTypes.SNOWFLAKE, b.x, 1.4, b.z, 16, 0.2, 0.1);
				b.hurt();
			}
		}
	}

	private void spleef(boolean first, int s) {
		if (first) {
			join(-3, 0, 3, -90).hold("diamond_shovel");
			join(3.4, 0, 2, 90).hold("diamond_shovel");
			join(0, 0, -5, 0).hold("diamond_shovel");
		}
		Actor digger = cast.get(0), victim = cast.get(1), other = cast.get(2);
		digger.run(0, 22, ox + 0.6, oz + 2.4);
		digger.work(4, 46);
		if (s < 22) victim.look(digger.x, 0, digger.z);
		if (s >= 4 && s < 24 && s % 4 == 0) crumble((s - 4) / 4 - 2, -1, 1, true);
		if (s == 22) for (int x = 3; x <= 4; x++) for (int z = 1; z <= 3; z++) crumble(x, -1, z, x == 3);
		if (s >= 24) {
			double fall = (s - 24) * 0.055;
			victim.y -= Math.min(1.2, fall);
			victim.pitch = -50;
			victim.body.setPose(net.minecraft.world.entity.Pose.STANDING);
		}
		if (s == 25) victim.hurt();
		if (s > 28) digger.cheer(GAMES[1] + 29);
		other.run(GAMES[1] + 4, GAMES[1] + 40, ox - 6, oz - 1);
		if (s == 26) show.crowd("gasp", 0.9);
	}

	private void boats(boolean first, int s) {
		if (first) for (int i = 0; i < 4; i++) {
			String[] wood = {"oak_boat", "cherry_boat", "mangrove_boat", "bamboo_raft"};
			Entity boat = f.entity("{id:\"minecraft:" + wood[i] + "\",NoGravity:1b}", ox, 0, oz);
			things.add(boat);
			place(boat, i, 0);
			Actor a = join(boat.getX() - 0.5 - ox, 0, boat.getZ() - Studio.Z - 0.5 - oz, 0);
			a.body.startRiding(boat, true, true);
		}
		for (int i = 0; i < 4; i++) {
			place(things.get(i), i, s);
			if (s % 3 == i % 3) f.particles(ParticleTypes.SNOWFLAKE, things.get(i).getX() - 0.5, 0.2, things.get(i).getZ() - Studio.Z - 0.5, 4, 0.4, 0.02);
			if (s % 6 == i) f.sound(things.get(i).getX(), 0, things.get(i).getZ() - Studio.Z, "entity.boat.paddle_land", 0.8, 1.2);
		}
		if (s == 26) f.sound(ox, 1, oz + 20, "entity.boat.paddle_water", 1, 0.7);
	}

	/** Counted from the south, over the finish line and into the bend. The last one overtakes. */
	private void place(Entity boat, int i, int s) {
		double a = Math.toRadians(-40 + i * -9 + s * (1.75 + i * 0.2)), r = 16.6 + i * 2.3 + Math.sin(s * 0.12 + i) * 0.5;
		f.place(boat, ox + Math.sin(a) * r, 0, oz + Math.cos(a) * r, (float) Math.toDegrees(-a) - 90 + (float) Math.sin(s * 0.2 + i) * 9);
		for (Entity rider : boat.getPassengers()) {
			rider.setYRot(boat.getYRot());
			rider.setYHeadRot(boat.getYRot());
			rider.setYBodyRot(boat.getYRot());
		}
	}

	private void tntRun(boolean first, int s) {
		if (first) {
			join(-7, 5, 5, -90);
			join(-9, 5, 1, -90);
			join(-6, 5, -3, -90);
		}
		for (int i = 0; i < 3; i++) {
			Actor a = cast.get(i);
			boolean falls = i == 1 && s > 26;
			if (!falls) {
				a.x += 0.27;
				a.z += Math.sin(s * 0.16 + i * 2) * 0.12;
				a.yaw = -90 - (float) Math.sin(s * 0.16 + i * 2) * 24;
				a.body.setSprinting(true);
				int x = (int) Math.round(a.x - ox - 1.7), z = (int) Math.round(a.z - oz);
				for (int d = -1; d <= 0; d++) crumble(x, 4, z + d, d == 0);
			} else {
				if (s == 27) {
					for (int d = -1; d <= 1; d++) for (int e = -1; e <= 1; e++) crumble((int) Math.round(a.x - ox) + d, 4, (int) Math.round(a.z - oz) + e, true);
					a.hurt();
					show.crowd("aww", 0.8);
				}
				a.x += 0.1;
				a.y -= Math.min(1.1, (s - 26) * 0.07);
				a.pitch = 40;
			}
		}
	}

	private void range(boolean first, int s) {
		if (first) {
			join(-2.4, 0, 11, NORTH).hold("bow");
			join(2.4, 0, 11, NORTH).hold("crossbow");
			for (int i = 0; i < 6; i++) things.add(dev.lockout.quiz.Props.blockDisplay(f.level, i == 3 ? "gold_block" : "target",
					net.minecraft.world.phys.Vec3.atBottomCenterOf(f.pos(ox, 0, oz)).add(-10 + i * 4, i % 3 * 3 + 1, -9 - i % 3 * 3), 1.6, 1.6, 0.5));
		}
		for (int i = 0; i < 6; i++) if (!things.get(i).isRemoved()) f.move(things.get(i), i % 2 == 0 ? 0.13 : -0.13, 0, 0);
		int[] shots = {6, 14, 23, 31};
		for (int k = 0; k < shots.length; k++) {
			Entity mark = things.get(new int[] {2, 3, 1, 4}[k]);
			Actor a = cast.get(k % 2);
			if (s == shots[k] - 5) a.look(mark.getX() - 0.5, mark.getY() - 100, mark.getZ() - Studio.Z - 0.5);
			if (s == shots[k]) {
				a.swing();
				double dx = mark.getX() - 0.5 - a.x, dy = mark.getY() - 100 + 0.6 - 1.5, dz = mark.getZ() - Studio.Z - 0.5 - a.z;
				shoot("arrow", a.x - ox, 1.5, a.z - oz - 0.8, dx / 7, dy / 7 + 0.17, dz / 7);
				noise(a.x - ox, 1.5, a.z - oz, k % 2 == 0 ? "entity.arrow.shoot" : "item.crossbow.shoot", 1, 1);
			}
			if (s == shots[k] + 7) {
				f.particles(ParticleTypes.TOTEM_OF_UNDYING, mark.getX() - 0.5, mark.getY() - 99.4, mark.getZ() - Studio.Z - 0.5, 24, 0.3, 0.3);
				noise(0, 1, 6, "block.target.hit", 1.4, 1);
				show.cue(Sounds.QZ_PLING, 0.8F, 1 + k * 0.12F);
				mark.discard();
			}
		}
	}

	private static final String[] TILES = {"red_glazed_terracotta", "lime_concrete", "light_blue_glazed_terracotta", "yellow_concrete", "purple_wool", "orange_concrete"};

	/** The tile that stays lies in front of the camera, and two of them know it. */
	private void dance(boolean first, int s) {
		if (first) {
			for (int i = 0; i < 64; i++) tile(i, TILES[(i * 5 + i / 8 * 3) % 6]);
			tile(36, "yellow_concrete");
			join(1.5, 0, 1, SOUTH);
			join(-3.5, 0, 2.5, SOUTH);
			join(5.5, 0, 3, SOUTH);
			join(0.4, 0, -4, SOUTH);
		}
		for (int i = 0; i < 4; i++) {
			Actor a = cast.get(i);
			if (s < 18) {
				a.yaw = (float) Math.sin(s * 0.5 + i) * 50;
				a.sneak((s / 4 + i) % 2 == 0);
				if ((s + i * 3) % 8 == 0) a.swing();
			}
			if (s == 18) a.sneak(false);
		}
		if (s % 6 == 0 && s < 18) noise(0, 1, 0, "block.note_block.bass", 1.4, s % 12 == 0 ? 0.8 : 1.2);
		if (s == 18) {
			f.text("GELB!", ox + 1.5, 3.3, oz + 1.5, 3, 0xFFD640);
			noise(0, 2, 0, "block.note_block.bell", 1.6, 1.5);
		}
		// Two make it, one with a jump at the very last moment.
		cast.get(0).look(ox + 1.5, 1, oz + 8);
		cast.get(3).run(GAMES[5] + 20, GAMES[5] + 32, ox + 0.9, oz + 1.4);
		cast.get(2).run(GAMES[5] + 26, GAMES[5] + 38, ox + 2.3, oz + 1.8);
		cast.get(2).jump(GAMES[5] + 27, 11, 1.5);
		if (s == 32) {
			for (int i = 0; i < 64; i++) if (i != 36 && !(i % 8 == 5 && i / 8 == 5)) tile(i, "air");
			tile(37, "air");
			noise(0, 0, 0, "block.beacon.deactivate", 1.5, 1.5);
			show.crowd("gasp", 1);
		}
		if (s >= 32) {
			Actor falls = cast.get(1);
			falls.y -= Math.min(1.2, (s - 32) * 0.06);
			falls.pitch = -60;
			if (s == 33) falls.hurt();
		}
		if (s == 40) show.crowd("cheer", 1);
		if (s > 41) {
			cast.get(0).cheer(GAMES[5] + 42);
			cast.get(2).cheer(GAMES[5] + 46);
		}
	}

	private void tile(int i, String of) {
		int x = -12 + i % 8 * 3, z = -12 + i / 8 * 3;
		for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) block(x + dx, -1, z + dz, of);
	}

	// ------------------------------------------------------------------ the end

	private static final int[] POINTS = {840, 1015, 960, 790, 905};

	private void finale() {
		if (t == 0) {
			show.gates(false);
			show.music("finale");
			show.light("gold", 0.5);
			show.card("title", "text", "F I N A L E", "sub", "Drei Prüfungen, ein Pokal");
			show.cue(Sounds.QZ_FINALE);
			show.hostAt(0, -6, 0);
			show.hostLook("desks", "talk");
			for (int i = 0; i < POINTS.length; i++) show.candidates.get(i).points = POINTS[i];
		}
		if (t == 52) show.card("question", "cat", "Finale", "level", 3, "text", "Wovor hat ein Creeper Angst?", "answers", List.of("{entity.minecraft.wolf}", "{entity.minecraft.cat}", "{entity.minecraft.chicken}", "Rainer Zufall"), "points", 150);
		if (t == 66) {
			show.cue(Sounds.QZ_ROLL);
			show.light("dark", 0.4);
		}
		if (t == 90) {
			show.show("truth", 1, "solved", show.now(), "picks", List.of(new int[] {2, 1}, new int[] {1, 0}));
			show.cue(Sounds.QZ_REVEAL);
			show.light("gold", 1);
		}
		if (t == 112) {
			Candidate c = show.candidates.get(2);
			show.score(c, 150);
			show.cue(Sounds.QZ_POINTS);
			show.crowd("cheer", 1);
		}
		if (t == 146) {
			((Backlot) f.set).podium(List.of(new int[] {2, 0}, new int[] {1, 1}, new int[] {4, 2}));
			show.card("podium", "place", 1, "seat", 2, "points", 1110);
			show.hostAt(-7.5, 2, 0);
			show.hostLook("stage", "point");
		}
		if (t == 166) {
			show.music("awards");
			show.cue(Sounds.QZ_FANFARE);
			show.crowd("stand", 1);
			show.effect("confetti", "power", 1.0);
		}
		if (t == 214) show.hostAt(0, 6.6, 0);
		if (t >= 166 && t < 240 && t % 14 == 0) {
			double a = t * 0.7;
			f.particles(ParticleTypes.FIREWORK, Math.sin(a) * 9, 2.5, Math.cos(a) * 9, 60, 0.2, 0.35);
			f.particles(ParticleTypes.TOTEM_OF_UNDYING, Math.sin(a) * 7, 5, Math.cos(a) * 7, 30, 0.4, 0.4);
			f.sound(0, 6, 0, "entity.firework_rocket.blast", 0.8, 0.9 + random.nextDouble() * 0.3);
		}
	}

	private void end() {
		if (t == 0) {
			show.music("opening");
			show.light("gold", 1);
			show.card("title", "text", "Q U I Z", "sub", "");
			show.cue(Sounds.QZ_THEME);
			show.hostAt(0, 6.6, 0);
			show.hostLook("desks", "talk");
			show.effect("confetti", "power", 1.0);
		}
		if (t == 8) show.crowd("cheer", 1);
		if (t == 118) {
			show.music("silence");
			show.cue(Sounds.QZ_FANFARE);
		}
		// One last word from the audience, so to speak.
		if (t == 140) {
			show.effect("buzz", "seat", 2);
			show.cue(Sounds.QZ_BUZZ);
			show.light("dark", 0);
		}
	}
}
