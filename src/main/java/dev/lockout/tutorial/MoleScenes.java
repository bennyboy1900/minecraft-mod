package dev.lockout.tutorial;

import dev.lockout.mole.MoleSet;
import dev.lockout.mole.Town;
import dev.lockout.quiz.Tags;
import dev.lockout.tutorial.Film.Actor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The scenes of the trailer for the mole. They play in the town itself, and the crimes are those of a real shift. */
final class MoleScenes {
	private static final int[] COLORS = {0xE0333B, 0x2F6FE4, 0xF4C430, 0x37B34A, 0xF07C22, 0x9B4BD0};
	private static final String[] NAMES = {"Greta", "Oskar", "Hilde", "Emil", "Frieda", "Anton"};
	private static final int DEEP = Town.DEEP;

	private final Film f;
	private final MoleSet town;
	private final List<Actor> cast = new ArrayList<>();
	private final Random random = new Random();
	private Entity cart;
	private int t;

	MoleScenes(Film film, MoleSet town) {
		f = film;
		this.town = town;
	}

	void play(String id, int tick) {
		t = tick;
		if (t == 0) {
			cast.clear();
			cart = null;
			random.setSeed(id.hashCode());
		}
		switch (id) {
			case "mole_town" -> town();
			case "mole_work" -> work();
			case "mole_traitor" -> traitor();
			case "mole_kills" -> kills();
			case "mole_tablet" -> tablet();
			case "mole_meeting" -> meeting();
			case "mole_vote" -> vote();
			case "mole_end" -> end();
			default -> throw new IllegalArgumentException("No scene " + id);
		}
	}

	private Actor a(int i) {
		return cast.get(i);
	}

	/** Somebody in the leather of the shift. The first one is the mole. */
	private Actor join(double x, double y, double z, float yaw) {
		int n = cast.size(), color = COLORS[n % COLORS.length];
		Actor actor = f.actor(n, x, y, z, yaw);
		wear(actor, EquipmentSlot.HEAD, "leather_helmet", color);
		wear(actor, EquipmentSlot.CHEST, "leather_chestplate", color);
		wear(actor, EquipmentSlot.LEGS, "leather_leggings", color);
		wear(actor, EquipmentSlot.FEET, "leather_boots", 0x3A3530);
		cast.add(actor);
		town.cast(actor.body.getId(), NAMES[n % NAMES.length], color, n == 0);
		return actor;
	}

	private static void wear(Actor actor, EquipmentSlot slot, String item, int color) {
		ItemStack stack = Film.stack(item);
		stack.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
		actor.body.setItemSlot(slot, stack);
	}

	private void everybody() {
		while (cast.size() < 6) join(-3 + cast.size() * 1.2, 0, 14, 180);
	}

	private void set(int x, int y, int z, String block) {
		town.touch(x, y, z);
		f.blocks.set(x, y, z, block);
	}

	private void kill(String style, double x, double y, double z, float yaw, int killer, int victim) {
		var at = Town.vec(x, y, z);
		f.effect("mole", Tags.of("what", "kill", "style", style, "at", at, "yaw", yaw, "killer", killer, "victim", victim, "as", killer, "ticks", 46));
	}

	/** Everybody comes to work, with a lamp and a pickaxe. */
	private void town() {
		if (t == 0) {
			String[] tools = {"lantern", "iron_pickaxe", "bucket", "iron_shovel", "lantern", "iron_pickaxe"};
			double[][] from = {{-9, 11}, {3, 13}, {-11, 0}, {11, 0}, {-2, 13}, {-0.5, 14}};
			for (double[] p : from) join(p[0], 0, p[1], 0).hold(tools[cast.size() - 1]);
			for (int i = 0; i < 3; i++) f.mob(EntityTypes.CHICKEN, 12 + i, 0, 1 + i * 1.3, 40 * i);
			f.mob(EntityTypes.CAT, -5, 0, 7.5, 200);
		}
		for (int i = 0; i < 6; i++) {
			double angle = Math.toRadians(30 + i * 60);
			a(i).run(118 + i * 4, 176 + i * 5, Math.sin(angle) * 3.4, Math.cos(angle) * 3.4);
			if (t > 176 + i * 5) a(i).look(0, 1.6, 0);
		}
		if (t == 190) f.sound(0, 1, 0, "block.bell.use", 1.4, 0.9);
	}

	private void work() {
		if (t == 0) {
			for (int x = -5; x <= 1; x++) for (int y = 0; y < 4; y++) {
				set(x, DEEP + y, -23, "deepslate");
				set(x, DEEP + y, -24, (x + y * 2) % 3 != 0 ? "deepslate_iron_ore" : "deepslate");
				if (y < 3) for (int z = -27; z < -24; z++) set(x, DEEP + y, z, "air");
			}
			join(-3.2, DEEP, -25.6, 0).hold("iron_pickaxe");
			join(-0.8, DEEP, -25.7, 0).hold("iron_pickaxe");
		}
		if (t < 62) {
			for (int i = 0; i < 2; i++) {
				a(i).look(i * 2 - 3, DEEP + 1.3, -24);
				a(i).work(2 + i * 3, 60);
			}
			f.mine(4, 24, -3, DEEP + 1, -24, "raw_iron");
			f.mine(10, 34, -1, DEEP + 1, -24, "raw_iron");
			f.mine(28, 50, -3, DEEP, -24, "raw_iron");
		}
		if (t == 62) {
			join(-41, 0, -20.6, 90).hold("iron_hoe");
			join(-39, 0, -18, 90).hold("iron_hoe");
		}
		if (t >= 62 && t < 112) {
			for (int i = 2; i < 4; i++) {
				Actor actor = a(i);
				actor.run(62, 112, actor.x - (t == 62 ? 6 : 0), actor.z);
				if ((t - 62) % 6 == 0) {
					actor.swing();
					int x = (int) Math.round(actor.x) - 1, z = (int) Math.round(actor.z);
					for (int dz = -1; dz <= 1; dz++) if (f.level.getBlockState(f.pos(x, 0, z + dz)).is(net.minecraft.world.level.block.Blocks.WHEAT)) {
						town.touch(x, 0, z + dz);
						f.level.destroyBlock(f.pos(x, 0, z + dz), false);
						f.drop("wheat", x, 0.4, z + dz, 0.12);
					}
				}
			}
		}
		if (t == 112) {
			Actor rider = join(8, DEEP + 0.1, -5, 180).hold("lantern");
			cart = f.entity("{id:\"minecraft:minecart\",NoGravity:1b,Invulnerable:1b}", 8, DEEP + 0.06, -5);
			rider.body.startRiding(cart, true, false);
		}
		if (t >= 112 && t < 166 && cart != null) {
			f.place(cart, 8, DEEP + 0.06, -5 - (t - 112) * 0.38, 90);
			if (t % 16 == 0) f.sound(8, DEEP, -14, "entity.minecart.riding", 0.5, 1.1);
		}
		if (t == 166) join(-2, DEEP, 31.6, 0);
		if (t >= 166) {
			Actor actor = cast.getLast();
			actor.look(-2, DEEP + 1.3, 34);
			if (t == 186 || t == 200) {
				actor.swing();
				f.sound(-2, DEEP + 1, 34, "block.iron_trapdoor.open", 1, 0.7);
				f.particles(ParticleTypes.SPLASH, -2, DEEP + 1.4, 33.6, 30, 0.3, 0.2);
			}
		}
	}

	/** All of them in a row, and one hides something behind the back. */
	private void traitor() {
		if (t == 0) {
			for (int i = 0; i < 6; i++) join(new double[] {0.7, -3.3, -2, -0.65, 2, 3.3}[i], 0, 4.6, 0);
			a(0).hold("iron_pickaxe");
		}
		if (t < 96) for (int i = 0; i < 6; i++) a(i).look(a(i).x + Math.sin(t * 0.05 + i) * 1.4, 1.5, 12);
		if (t == 60) f.sound(0, 1, 5, "lockout:mole_reveal_mole", 1, 1);
		if (t > 62 && t < 96) a(0).look(a(0).x - 1.35, 1.55, 4.6);
		if (t == 96) {
			for (int i = 0; i < 20; i++) set(19, DEEP + i % 4, -7 + i / 4, i % 3 == 0 ? "deepslate" : "deepslate_gold_ore");
			a(1).x = 18;
			a(1).y = DEEP;
			a(1).z = -5;
			a(0).x = 15;
			a(0).y = DEEP;
			a(0).z = -5;
			a(1).yaw = a(0).yaw = -90;
			a(1).hold("iron_pickaxe");
		}
		if (t >= 96 && t < 128) {
			a(1).work(98, 124);
			a(0).run(104, 128, 16.2, -5);
			if (t % 6 == 2) f.sound(19, DEEP + 1, -5, "block.deepslate.hit", 1, 0.8);
		}
		if (t == 128) kill("pickaxe", 18, DEEP, -5, -90, 0, 1);
		if (t == 174) town.tell("bodies", List.of(Tags.of("who", 1, "at", new net.minecraft.world.phys.Vec3(18, DEEP, -5), "yaw", -90F)));
		// From now on the double lies there.
		if (t == 134) a(1).y = -40;
	}

	private void kills() {
		if (t == 0) {
			everybody();
			// Nobody watches.
			for (Actor actor : cast) actor.y = -40;
			a(2).y = a(3).y = a(4).y = 0;
			a(2).x = 3;
			a(2).z = 19;
			a(2).yaw = 140;
			a(2).hold("bucket");
			a(3).x = -6;
			a(3).z = 17;
			a(3).yaw = 0;
			a(4).x = 24;
			a(4).z = 11;
			a(4).yaw = 90;
		}
		if (t == 12) kill("ground", 3, 0, 19, 140, 0, 2);
		if (t == 84) kill("cart", 24, 0, 11, 90, 0, 4);
		if (t == 146) kill("dynamite", -6, 0, 17, 0, 0, 3);
		if (t == 18) a(2).y = -40;
		if (t == 90) a(4).y = -40;
		if (t == 152) a(3).y = -40;
	}

	private void tablet() {
		if (t == 0) {
			everybody();
			CompoundTag slate = Tags.of("at", new net.minecraft.world.phys.Vec3(0, 13, 16), "yaw", 0F, "size", 5F, "page", "map");
			town.tell("phase", "play", "me", 0, "bar", 0.35F, "slate", slate, "special", "smoke", "style", "dynamite",
					"quests", List.of(quest("iron", "raw_iron", 0, 3, Town.SMELTER), quest("bread", "wheat", 1, 3, new int[] {-38, 0, -20}), quest("pipes", "copper_ingot", 0, 2, Town.PIPES[1])),
					"sab", Tags.of("id", "", "ready", 0, "doorsReady", 0));
			for (int i = 1; i < 6; i++) {
				a(i).x = -6 + i * 2;
				a(i).z = i % 2 == 0 ? 11 : 8.5;
			}
		}
		if (t == 56) page("mole");
		if (t == 98) {
			f.sound(0, 10, 16, "lockout:mole_press", 1.2, 1);
			town.tell("sab", Tags.of("id", "lights", "ready", 0, "at", List.of(Town.SWITCHES[2])));
			f.sound(0, 6, 0, "block.beacon.deactivate", 1.4, 0.7);
		}
		if (t == 112) {
			town.tell("me", 1, "slate", new CompoundTag());
			for (int i = 1; i < 6; i++) a(i).hold("lantern");
		}
		if (t > 112 && t < 172) for (int i = 1; i < 6; i++) a(i).look(a(i).x + Math.sin(t * 0.2 + i * 2) * 5, 1.5, a(i).z + Math.cos(t * 0.17 + i) * 5);
		if (t == 172) {
			town.tell("me", 0, "sab", Tags.of("id", "boiler", "at", List.of(Town.RELIEF[0], Town.RELIEF[1])));
			a(1).x = 40;
			a(1).z = -1;
			a(2).x = 38;
			a(2).z = 1;
			f.sound(41, 2, -3, "block.fire.extinguish", 2, 0.6);
		}
		if (t > 172) {
			for (int i = 1; i < 3; i++) a(i).run(176, 216, 30 + i, -6 + i);
			for (int i = 0; i < 3; i++) f.particles(ParticleTypes.CLOUD, 40 + random.nextInt(5), 5.5, -7 + random.nextInt(9), 5, 0.3, 0.14);
			if (t % 9 == 0) f.sound(41, 3, -3, "block.lava.extinguish", 0.7, 0.6 + random.nextDouble() * 0.4);
		}
	}

	private void page(String name) {
		CompoundTag slate = Tags.of("at", new net.minecraft.world.phys.Vec3(0, 13, 16), "yaw", 0F, "size", 5F, "page", name);
		// It hangs there already.
		town.tell("slate", slate);
		slate.putInt("since", slate.getIntOr("since", 0) - 60);
	}

	private static CompoundTag quest(String id, String item, int step, int steps, int[] at) {
		return Tags.of("id", id, "item", item, "kind", "use", "step", step, "steps", steps, "progress", 0, "goal", 1, "done", false, "at", List.of(at));
	}

	private void meeting() {
		if (t == 0) {
			everybody();
			a(1).y = -40;
			for (int i : new int[] {0, 3, 4, 5}) sit(i);
			town.tell("bodies", List.of(Tags.of("who", 1, "at", new net.minecraft.world.phys.Vec3(-17, DEEP, -4), "yaw", 40F)));
			a(2).x = -10;
			a(2).y = DEEP;
			a(2).z = -4;
			a(2).hold("lantern");
		}
		if (t < 74) {
			a(2).run(4, 34, -14.6, -4);
			if (t > 34) a(2).look(-17, DEEP + 0.2, -4);
			a(2).jump(38, 9, 0.7);
			if (t == 38) f.sound(-15, DEEP, -4, "lockout:mole_body", 1, 1);
		}
		if (t == 74) {
			sit(2);
			town.tell("bodies", List.of());
			f.sound(0, 1, -28, "lockout:mole_bell", 1, 1);
		}
		if (t >= 74) {
			int[] speaker = {2, 0, 4, 3, 0, 5, 2};
			int who = speaker[Math.min(speaker.length - 1, (t - 74) / 14)];
			for (int i = 0; i < 6; i++) {
				if (i == 1) continue;
				if (i == who) a(i).look(a(who == 0 ? 2 : 0).x, 1.6, a(who == 0 ? 2 : 0).z);
				else a(i).look(a(who).x, 1.6, a(who).z);
			}
			if ((t - 74) % 14 == 3) a(who).swing();
		}
		if (t == 146) {
			CompoundTag slate = Tags.of("at", new net.minecraft.world.phys.Vec3(0, 3.2, -28), "yaw", 0F, "size", 3.2F, "page", "vote");
			ballot(0);
			town.tell("me", 2, "slate", slate);
		}
		if (t == 170 || t == 182 || t == 190 || t == 200) {
			f.sound(0, 1, -28, "lockout:mole_stamp", 0.7, 1);
			ballot(t == 170 ? 1 : t == 182 ? 2 : t == 190 ? 4 : 5);
		}
	}

	private void sit(int i) {
		double angle = Math.PI * 2 * i / 6;
		a(i).x = Town.TABLE[0] + Math.sin(angle) * 4.6;
		a(i).y = 0;
		a(i).z = Town.TABLE[2] + Math.cos(angle) * 4.6;
	}

	private void ballot(int count) {
		int[] order = {2, 4, 3, 5, 0};
		int[] voted = java.util.Arrays.copyOf(order, count);
		CompoundTag m = Tags.of("phase", "vote", "until", 20 * 21 - t, "caller", 2, "victim", 1, "voted", voted);
		if (count > 0) m.putInt("mine", 0);
		town.tell("phase", "meeting", "meeting", m);
	}

	private void vote() {
		if (t == 0) {
			everybody();
			for (int i = 0; i < 6; i++) {
				double angle = Math.PI * 2 * i / 6;
				a(i).x = Town.TABLE[0] + Math.sin(angle) * 5;
				a(i).z = Town.TABLE[2] + Math.cos(angle) * 5;
			}
			town.tell("phase", "meeting", "meeting", Tags.of("phase", "verdict", "out", 0));
		}
		for (int i = 1; i < 6; i++) a(i).look(0, t > 66 ? -2 : 1.5, -28);
		if (t == 64) town.trap(true);
		if (t == 92) {
			f.sound(0, 0, -28, "block.lava.extinguish", 2, 0.7);
			f.particles(ParticleTypes.LAVA, 0, -8, -28, 30, 0.8, 0.1);
		}
		for (int i = 1; i < 6; i++) a(i).cheer(112 + i * 2);
	}

	private void end() {
		if (t == 0) {
			everybody();
			town.tell("phase", "over", "winner", "crew");
		}
		if (t > 60 && t % 14 == 0) f.firework(random.nextInt(30) - 15, 10 + random.nextInt(8), random.nextInt(24) - 12, new int[] {0xFFC83D, 0xFF5C9E, 0x63D3FF}[random.nextInt(3)], 0xFFFFFF, "large_ball");
	}
}
