package dev.lockout.tutorial;

import dev.lockout.tutorial.Film.Actor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The scenes of the trailer for Lucky Pillars, played on {@link Heights}. */
final class PillarScenes {
	private static final int[] SHIRTS = {0xE5483F, 0x3F7BE5, 0x4FBF45, 0xF2B632, 0xB057E0, 0x35C2C9};
	/** What luck gives you: nobody builds with the same block twice. */
	private static final String[] BLOCKS = {"oak_planks", "melon", "stone", "red_wool", "hay_block", "bookshelf", "cobblestone", "pumpkin", "birch_log", "glass", "bricks", "honeycomb_block", "blue_wool", "oak_planks", "gold_block"};
	private static final int BRIDGE = 20;
	private static final int NORTH = 180;
	private static final int SOUTH = 0;

	private final Film f;
	private final List<Actor> cast = new ArrayList<>();
	private final List<Entity> things = new ArrayList<>();
	private final Random random = new Random();
	private int t;
	/** Where the rope caught somebody in the air. */
	private double hookX, hookY, hookZ;

	PillarScenes(Film film) {
		f = film;
	}

	void play(String id, int tick) {
		t = tick;
		if (t == 0) {
			cast.clear();
			things.clear();
			random.setSeed(id.hashCode());
		}
		switch (id) {
			case "pillars_start" -> start();
			case "pillars_items" -> items();
			case "pillars_bridge" -> bridge();
			case "pillars_fight" -> fight();
			case "pillars_clutch" -> clutch();
			case "pillars_tricks" -> tricks();
			case "pillars_end" -> end();
			default -> throw new IllegalArgumentException("No scene " + id);
		}
	}

	private Actor a(int i) {
		return cast.get(i);
	}

	private Actor join(double x, double y, double z, float yaw) {
		Actor actor = f.actor(cast.size(), x, y, z, yaw).team(SHIRTS[cast.size() % SHIRTS.length]);
		cast.add(actor);
		return actor;
	}

	/** Somebody on every pillar, looking at the middle. */
	private void everybody() {
		for (int[] p : Heights.PILLARS) join(p[0], 0, p[1], 0).look(0, 1.6, 0);
	}

	private void start() {
		if (t == 0) everybody();
		for (int i = 0; i < cast.size(); i++) {
			Actor actor = a(i);
			double angle = Math.sin(t * 0.07 + i * 2.1) * 9;
			if (i > 0 || t < 104) actor.look(angle, 1.4, -angle * 0.6);
		}
		if (t >= 104) {
			// Right at the edge, a careful look down.
			a(0).z = 22 - Math.min(1, (t - 104) / 10.0) * 0.95;
			a(0).yaw = NORTH;
			a(0).pitch = Math.min(72, (t - 104) * 5);
		}
		if (t == 118) a(0).sneak(true);
		if (t == 124) {
			f.sound(0, 0, 21, "block.gravel.break", 1, 0.8);
			for (int i = 0; i < 4; i++) f.drop("gravel", (random.nextDouble() - 0.5), -0.6, 20.1, 0.08);
		}
		if (t == 70) f.sound(0, 0, 20, "item.elytra.flying", 0.12, 0.7);
	}

	/** An item appears above somebody and sinks into the hand. */
	private void gift(int at, Actor who, String item, double size) {
		if (t == at) {
			things.add(f.item(item, who.x, 3.5, who.z, size));
			f.particles(ParticleTypes.WAX_ON, who.x, 3.5, who.z, 14, 0.35, 0.6);
			f.sound(who.x, 2, who.z, "block.note_block.chime", 1.2, 1.2);
		}
	}

	private void items() {
		if (t == 0) {
			everybody();
			a(0).yaw = NORTH;
		}
		gift(6, a(0), "diamond_sword", 1.1);
		if (t > 6 && t < 26) turn(things.getFirst(), 14, 0);
		if (t >= 26 && t < 32) turn(things.getFirst(), 14, -0.3);
		a(0).pitch = t < 32 ? -32 : 0;
		if (t == 32) {
			things.getFirst().discard();
			a(0).hold("diamond_sword");
			f.sound(0, 1, 21, "entity.item.pickup", 1, 1);
		}
		a(0).cheer(34);
		Actor unlucky = a(1);
		if (t == 54) things.clear();
		gift(60, unlucky, "dead_bush", 1.1);
		if (t > 60 && t < 80) turn(things.getFirst(), 14, 0);
		if (t >= 80 && t < 86) turn(things.getFirst(), 14, -0.3);
		if (t >= 56 && t < 112) {
			unlucky.look(0, 1.6, 0);
			unlucky.pitch = t < 86 ? -32 : 34;
			if (t > 94) unlucky.yaw += (float) Math.sin((t - 94) * 0.7) * 28;
		}
		if (t == 86) {
			things.getFirst().discard();
			unlucky.hold("dead_bush");
			f.sound(19, 1, 11, "entity.item.pickup", 1, 1);
		}
		if (t == 95) f.sound(17, 1, 10, "entity.villager.no", 1, 1);
		if (t == 112) things.clear();
		String[] luck = {"cooked_chicken", "tnt", "iron_chestplate", "red_bed", "fishing_rod", "lockout:giant_mushroom"};
		for (int i = 0; i < cast.size(); i++) gift(118 + i * 5, a(i), luck[i], 3);
		if (t > 118) for (Entity thing : things) turn(thing, 9, 0);
		for (int i = 0; i < cast.size(); i++) a(i).jump(136 + i * 5, 11, 1);
	}

	private void turn(Entity thing, float degrees, double up) {
		thing.snapTo(thing.getX(), thing.getY() + up, thing.getZ(), thing.getYRot() + degrees, 0);
	}

	/** The way from the southern pillar to the island. */
	private void lay(int from, int to) {
		for (int i = from; i <= to; i++) f.blocks.set(0, -1, BRIDGE - i, BLOCKS[i % BLOCKS.length]);
	}

	private void bridge() {
		if (t == 0) {
			join(0, 0, 22, NORTH);
			for (int i = 3; i < 6; i++) {
				Actor other = join(Heights.PILLARS[i][0], 0, Heights.PILLARS[i][1], 0);
				other.look(0, 1.6, 0);
			}
		}
		Actor builder = a(0);
		int step = (t - 4) / 5;
		if (t >= 4 && (t - 4) % 5 == 0 && step < 14) {
			lay(step, step);
			builder.hold(BLOCKS[(step + 1) % BLOCKS.length]);
			builder.swing();
			var sound = f.blocks.state(BLOCKS[step]).getSounds(f.level).placeSound();
			f.sound(0, 0, BRIDGE - step, net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getKey(sound.orElseThrow().value()).toString(), 1.2, 0.9);
		}
		builder.run(6, 78, 0, 7.2);
		builder.body.setSprinting(false);
		if (t <= 78) builder.pitch = 52;
		if (t == 92) {
			builder.x = 0;
			builder.y = Heights.ISLAND;
			builder.z = 4;
			builder.pitch = 25;
			builder.hold("air");
		}
		builder.run(93, 100, 0, 1.9);
		if (t > 100) builder.look(0, t < 122 ? 1.6 : 3.4, 0);
		if (t == 102) {
			builder.swing();
			f.level.blockEvent(f.pos(0, Heights.ISLAND, 0), Blocks.CHEST, 1, 1);
			f.sound(0, 1, 0, "block.chest.open", 1.2, 1);
		}
		String[] loot = {"diamond_chestplate", "golden_apple", "ender_pearl", "lockout:giant_mushroom"};
		if (t == 108) {
			for (String item : loot) things.add(f.item(item, 0, 1.7, 0, 0.75));
			f.particles(ParticleTypes.END_ROD, 0, 1.8, 0, 30, 0.3, 0.12);
			f.sound(0, 1, 0, "entity.player.levelup", 1, 1.2);
		}
		if (t > 108) {
			double s = Math.min(1, (t - 108) / 14.0);
			double ease = 1 - (1 - s) * (1 - s);
			for (int i = 0; i < things.size(); i++) {
				f.place(things.get(i), (i - 1.5) * 0.85 * ease, 1.7 + (1.5 - Math.abs(i - 1.5) * 0.25) * ease + Math.sin(t * 0.15 + i) * 0.05, 0, t * 6 + i * 40);
			}
		}
		builder.cheer(126);
	}

	private void fight() {
		if (t == 0) {
			lay(0, 13);
			join(0, 0, 10, SOUTH).hold("iron_sword").offhand("shield");
			join(0, 0, 13, NORTH).hold("stone_axe");
		}
		Actor winner = a(0);
		Actor loser = a(1);
		if (t < 46) {
			double sway = Math.sin(t * 0.28) * 0.35;
			winner.z = 10.2 + sway;
			loser.z = 12.6 + sway;
			winner.look(0, 1.5, 13);
			loser.look(0, 1.5, 10);
		}
		if (t == 8 || t == 26 || t == 43) winner.swing();
		if (t == 17 || t == 34) loser.swing();
		if (t == 10 || t == 28) clash(loser);
		if (t == 19 || t == 36) f.sound(0, 1, 10, "item.shield.block", 1, 1);
		if (t == 45) {
			clash(loser);
			f.sound(0, 1, 12, "entity.player.attack.knockback", 1.4, 0.8);
		}
		if (t > 45 && t < 112) {
			int since = t - 45;
			loser.x = Math.min(5, since * 0.2);
			loser.z = 12.7 + Math.min(4, since * 0.12);
			loser.y = 0.36 * since - 0.032 * since * since;
			loser.yaw += 17;
			loser.pitch = -50;
			if (since % 5 == 0) loser.swing();
			winner.look(loser.x, loser.y, loser.z);
			winner.pitch = Math.min(70, winner.pitch);
		}
		if (t == 62) f.sound(3, -4, 14, "entity.villager.hurt", 1, 0.6);
		if (t == 100) {
			f.particles(ParticleTypes.POOF, loser.x, loser.y, loser.z, 40, 0.6, 0.06);
			loser.leave();
		}
		if (t == 112) {
			winner.yaw = SOUTH - 35;
			winner.pitch = 0;
		}
		if (t == 122) f.sound(0, 1, 10, "entity.villager.yes", 1, 0.8);
		winner.cheer(118);
	}

	private void clash(Actor victim) {
		victim.hurt();
		f.particles(ParticleTypes.CRIT, victim.x, 1.2, victim.z, 16, 0.3, 0.4);
		f.sound(victim.x, 1, victim.z, "entity.player.attack.strong", 1, 1);
	}

	/** Falling is not the end, if there is a pearl in the pocket. */
	private void clutch() {
		if (t == 0) join(4, 2, 20, SOUTH).hold("ender_pearl");
		Actor actor = a(0);
		if (t < 54) {
			actor.y = 2.5 - 0.3 * t - 0.0085 * t * t;
			actor.yaw += t < 24 ? 15 : 0;
			actor.pitch = t < 24 ? 20 : -60;
			if (t % 6 == 0) f.particles(ParticleTypes.CLOUD, 4, actor.y + 2, 20, 4, 0.4, 0.02);
			if (t == 2) f.sound(4, 0, 20, "item.elytra.flying", 0.5, 1.2);
		}
		if (t >= 24 && t < 54) actor.look(0, actor.y + 20, 22);
		if (t == 28) {
			actor.swing();
			actor.hold("air");
			things.add(f.item("ender_pearl", 4, actor.y + 2, 20, 0.7));
			f.sound(4, actor.y, 20, "entity.ender_pearl.throw", 1.6, 0.9);
		}
		if (t > 28 && t <= 54) {
			double s = (t - 28) / 26.0;
			double from = -11;
			f.place(things.getFirst(), 4 * (1 - s), from + (0.3 - from) * s + 5.5 * 4 * s * (1 - s) * 0.8, 20 + 1.6 * s, t * 30);
			f.particles(ParticleTypes.PORTAL, 4 * (1 - s), from + (0.3 - from) * s + 5.5 * 4 * s * (1 - s) * 0.8, 20 + 1.6 * s, 4, 0.1, 0.1);
		}
		if (t == 54) {
			things.getFirst().discard();
			f.particles(ParticleTypes.REVERSE_PORTAL, 0, 1, 22, 90, 0.35, 0.18);
			f.particles(ParticleTypes.PORTAL, 0, 1, 22, 60, 0.4, 0.6);
			f.sound(0, 1, 22, "entity.player.teleport", 1.6, 1);
			actor.x = 0;
			actor.y = 0;
			actor.z = 22;
			actor.yaw = 330;
			actor.pitch = 40;
			actor.sneak(true);
		}
		if (t == 58) {
			actor.hurt();
			f.sound(0, 0, 22, "entity.player.small_fall", 1, 1);
		}
		if (t == 72) actor.sneak(false);
		if (t > 72 && t < 90) actor.pitch = Math.max(0, 40 - (t - 72) * 4);
		if (t >= 90) {
			actor.yaw = NORTH;
			actor.pitch = t < 112 ? (float) Math.sin((t - 90) * 0.28) * 14 : 0;
		}
		if (t == 98) f.sound(0, 1, 21, "entity.player.breath", 1.4, 0.9);
		actor.cheer(112);
	}

	private void tricks() {
		if (t == 0) {
			lay(0, 13);
			join(0, 0, 8, SOUTH);
			join(0, 0, 19, NORTH).hold("bow");
		}
		Actor hero = a(0);
		Actor other = a(1);
		if (t < 84) {
			hero.look(0, 1.6, 19);
			other.look(0, 1.8, 8);
			if (t == 12) hero.swing();
			// The same shape as in the mode: five wide, higher in the middle.
			if (t >= 14 && t <= 20 && t % 2 == 0) {
				int y = (t - 14) / 2 - 1;
				for (int x = -2; x <= 2; x++) {
					int high = 3 - Math.abs(x) / 2;
					if (y < high && !(y == -1 && x == 0)) f.blocks.set(x, y, 10, y == high - 1 ? "deepslate_tiles" : (x + y & 1) == 0 ? "deepslate_bricks" : "cracked_deepslate_bricks");
				}
				f.sound(0, 1, 10, "block.deepslate_bricks.place", 1.5, 0.5 + y * 0.08);
				f.particles(ParticleTypes.POOF, 0, y + 0.5, 10.6, 10, 0.9, 0.03);
			}
			for (int shot : new int[] {26, 40, 54, 66}) {
				if (t != shot) continue;
				other.swing();
				f.sound(0, 1, 18, "entity.arrow.shoot", 1.3, 1);
				double x = (random.nextDouble() - 0.5) * 1.4;
				double y = 1.2 + random.nextDouble() * 0.7;
				things.add(f.entity("{id:\"minecraft:arrow\",NoGravity:1b,pickup:0b,Motion:[0d,0d,-1.4d]}", x, y, 17.8));
			}
			hero.cheer(58);
		}
		if (t == 84) {
			things.forEach(Entity::discard);
			things.clear();
			for (int x = -2; x <= 2; x++) for (int y = -1; y < 3; y++) if (y >= 0 || x != 0) f.blocks.set(x, y, 10, "air");
			hero.z = 14;
			hero.yaw = SOUTH;
			hero.hold("lockout:grappling_hook");
			other.z = 16;
			other.hold("iron_sword");
		}
		if (t >= 84) {
			if (t == 90) {
				other.swing();
				hero.hurt();
				f.sound(0, 1, 14, "entity.player.attack.knockback", 1.4, 0.9);
				f.particles(ParticleTypes.CRIT, 0, 1.2, 14, 16, 0.3, 0.4);
			}
			if (t > 90 && t < 112) {
				int since = t - 90;
				hero.x = Math.min(3.4, since * 0.24);
				hero.z = 14 - Math.min(2, since * 0.12);
				hero.y = 0.28 * since - 0.03 * since * since;
				hero.look(0, 0, 11);
				other.look(hero.x, hero.y, hero.z);
			}
			if (t == 104) {
				hero.swing();
				things.add(f.entity("{id:\"minecraft:item_display\",item:{id:\"lockout:grappling_hook\",count:1,components:{\"minecraft:item_model\":\"lockout:grappling_claw\"}},item_display:\"none\",teleport_duration:2}", hero.x, hero.y + 1.2, hero.z));
				f.rope(hero.body, things.getFirst(), 0xCFA863, 24);
				f.sound(3, hero.y, 12, "item.crossbow.shoot", 1.4, 1.3);
			}
			if (t > 104 && t <= 110) {
				double s = (t - 104) / 6.0;
				double from = hero.y + 1.2;
				f.place(things.getFirst(), hero.x + (0.6 - hero.x) * s, from + (-0.5 - from) * s, hero.z + (10.5 - hero.z) * s, 240);
			}
			if (t == 110) {
				f.sound(0, 0, 11, "item.trident.hit_ground", 1.4, 1.4);
				f.drop("oak_planks", 0.6, -0.4, 10.5, 0.1);
			}
			if (t == 112) {
				hookX = hero.x;
				hookY = hero.y;
				hookZ = hero.z;
			}
			if (t >= 112 && t <= 132) {
				// Up on the rope, then over the edge.
				double s = (t - 112) / 20.0;
				hero.x = hookX * (1 - s);
				hero.y = hookY * (1 - s) + 4 * s * s * (1 - s) * 2.6;
				hero.z = hookZ + (9 - hookZ) * s;
				if (t % 4 == 0) f.sound(hero.x, hero.y, hero.z, "item.crossbow.loading_middle", 0.8, 1 + s * 0.6);
			}
			if (t == 126) {
				things.getFirst().discard();
				f.sound(0, 0, 11, "block.chain.break", 1, 1.2);
			}
			if (t == 133) f.sound(0, 0, 9, "entity.player.small_fall", 1.4, 1);
			if (t > 132) hero.look(0, 1.6, 16);
			if (t >= 112) other.look(hero.x, hero.y, hero.z);
			if (t == 140) f.sound(0, 1, 16, "entity.villager.no", 1, 1);
			hero.cheer(150);
		}
	}

	private void end() {
		if (t == 0) {
			((Heights) f.set).sky("sky_ruins");
			join(0, 0, 22, NORTH).hold("netherite_sword");
			join(19, 0, 11, 0).look(0, 1.6, 22);
		}
		Actor winner = a(0);
		Actor loser = a(1);
		if (t == 6 || t == 13) f.sound(17, 0, 13, "block.deepslate.break", 2, 0.5);
		if (t < 20) {
			winner.look(19, 0.5, 11);
			if (t > 6) {
				loser.x = 19 + Math.sin(t * 2.4) * 0.07;
				loser.pitch = 60;
				f.particles(ParticleTypes.CAMPFIRE_COSY_SMOKE, 19, -1.5, 11, 2, 0.9, 0.01);
			}
		}
		if (t >= 20 && t < 60) crumble(19, 11, -(t - 20) * 2 - 1);
		if (t >= 22 && t < 66) {
			int since = t - 22;
			loser.y = -0.03 * since * since;
			loser.yaw += 13;
			loser.pitch = -40;
			winner.look(19, loser.y, 11);
		}
		if (t == 26) f.sound(17, -2, 12, "entity.villager.hurt", 1.4, 0.7);
		if (t == 20) f.sound(17, -2, 12, "entity.generic.explode", 1, 0.6);
		if (t == 60) {
			loser.leave();
			int[] left = {0, 0, -9, -20, -13, -16};
			for (int i = 2; i < 6; i++) {
				for (int y = left[i]; y < 0; y++) f.blocks.box(Heights.PILLARS[i][0] - 1, y, Heights.PILLARS[i][1] - 1, Heights.PILLARS[i][0] + 1, y, Heights.PILLARS[i][1] + 1, "air");
			}
		}
		if (t >= 66) winner.yaw = NORTH + (t < 100 ? -20 : 0);
		if (t == 72) f.sound(0, 2, 20, "ui.toast.challenge_complete", 1, 1);
		if (t >= 66) winner.pitch = 0;
		winner.cheer(70);
		if (t >= 78 && t % 9 == 0) {
			int[] colors = {0xFFC83D, 0xE5483F, 0x3F7BE5, 0x4FBF45, 0xC77DFF};
			f.firework((random.nextDouble() - 0.5) * 26, 4 + random.nextDouble() * 5, 6 + (random.nextDouble() - 0.5) * 14, colors[random.nextInt(colors.length)], 0xFFFFFF, t % 2 == 0 ? "large_ball" : "star");
		}
	}

	/** Two layers of a pillar break and fall. */
	private void crumble(int cx, int cz, int y) {
		for (int k = 0; k < 2; k++) {
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					var pos = f.pos(cx + x, y - k, cz + z);
					var state = f.level.getBlockState(pos);
					if (state.isAir()) continue;
					if (y > -16 && random.nextInt(2) == 0) {
						var falling = net.minecraft.world.entity.item.FallingBlockEntity.fall(f.level, pos, state);
						falling.setDeltaMovement((random.nextDouble() - 0.5) * 0.25, 0.1 - random.nextDouble() * 0.2, (random.nextDouble() - 0.5) * 0.25);
						falling.disableDrop();
					}
					f.level.destroyBlock(pos, false);
				}
			}
		}
	}
}
