package dev.lockout.tutorial;

import dev.lockout.core.Settings;
import dev.lockout.quiz.Show;
import dev.lockout.tutorial.Film.Actor;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** What happens in front of the camera, one method per shot, called in every tick. The cameras are in {@link Scripts}. */
final class Scenes {
	private static final int RED = 0xE5483F;
	private static final int BLUE = 0x3F7BE5;
	private static final int GREEN = 0x4FBF45;
	private static final int YELLOW = 0xF2B632;
	private static final int[] TEAMS = {RED, BLUE, GREEN, YELLOW};
	private static final int GOLD = 0xFFC83D;
	private static final int GOOD = 0x6BD65F;
	private static final int BAD = 0xFF6B5E;
	private static final int NORTH = 180;
	private static final int SOUTH = 0;
	private static final String[] BOARD = {"diamond_pickaxe", "bread", "white_wool", "ender_pearl", "iron_chestplate", "cake", "bow", "slime_ball", "golden_apple",
			"saddle", "tnt", "blaze_rod", "diamond", "salmon", "bookshelf", "shield", "honey_bottle", "minecart", "bone", "pumpkin_pie", "clock", "melon_slice", "red_bed", "spyglass", "lava_bucket"};

	private final Film f;
	private final Settings settings;
	private final List<Actor> cast = new ArrayList<>();
	private final List<Entity> things = new ArrayList<>();
	private final List<Mob> mobs = new ArrayList<>();
	private final Random random = new Random();
	private final PillarScenes pillars;
	private final QuizScenes quiz;
	private final MoleScenes mole;
	private int t;

	Scenes(Film film, Settings settings, Show show) {
		this.f = film;
		this.settings = settings;
		pillars = new PillarScenes(film);
		quiz = show == null ? null : new QuizScenes(film, show);
		mole = film.set instanceof dev.lockout.mole.MoleSet town ? new MoleScenes(film, town) : null;
	}

	void play(String id, int tick) {
		t = tick;
		if (t == 0) {
			cast.clear();
			things.clear();
			mobs.clear();
			random.setSeed(id.hashCode());
		}
		switch (id) {
			case "lockout_board" -> lockoutBoard();
			case "lockout_auction" -> lockoutAuction();
			case "lockout_price" -> lockoutPrice();
			case "lockout_tasks" -> lockoutTasks();
			case "lockout_claim" -> lockoutClaim();
			case "lockout_win" -> lockoutWin();
			case "events_calm" -> eventsCalm();
			case "events_warning" -> eventsWarning();
			case "events_madness" -> eventsMadness();
			case "events_luck" -> eventsLuck();
			case "events_dragon", "events_endless" -> eventsDragon();
			case "swap_gather" -> swapGather();
			case "swap_switch" -> swapSwitch();
			case "swap_trap" -> swapTrap();
			case "swap_choice" -> swapChoice();
			case "swap_last" -> swapLast();
			case "market_open" -> marketOpen();
			case "market_sell" -> marketSell();
			case "market_crash" -> marketCrash();
			case "market_tools" -> marketTools();
			case "market_close" -> marketClose();
			case "force_quest" -> forceQuest();
			case "force_race" -> forceRace();
			case "force_kinds" -> forceKinds();
			case "force_harder" -> forceHarder();
			case "force_win" -> forceWin();
			default -> {
				if (quiz != null) quiz.play(id, tick);
				else if (mole != null) mole.play(id, tick);
				else pillars.play(id, tick);
			}
		}
	}

	private Actor join(double x, double z, float yaw) {
		Actor actor = f.actor(cast.size(), x, z, yaw);
		cast.add(actor);
		return actor;
	}

	private Actor a(int i) {
		return cast.get(i);
	}

	private void thing(Entity entity) {
		things.add(entity);
	}

	private void spin(Entity entity, float degrees) {
		entity.snapTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot() + degrees, 0);
	}

	/** A number or word that rises from a place and disappears. */
	private void rising(int at, Component text, double x, double y, double z, int color) {
		if (t == at) thing(f.text(text, x, y, z, 1.6, color));
	}

	private void rise(int first) {
		for (int i = first; i < things.size(); i++) f.move(things.get(i), 0, 0.035, 0);
	}

	private void fireworks(int from, int every, double x, double z, double spread) {
		if (t < from || (t - from) % every != 0) return;
		int[] colors = {0xFFC83D, 0xE5483F, 0x3F7BE5, 0x4FBF45, 0xC77DFF};
		String[] shapes = {"large_ball", "star", "burst"};
		f.firework(x + (random.nextDouble() - 0.5) * spread, 5 + random.nextDouble() * 4, z + (random.nextDouble() - 0.5) * spread / 2, colors[random.nextInt(colors.length)], 0xFFFFFF, shapes[random.nextInt(3)]);
	}

	// ------------------------------------------------------------------ LOCKOUT

	private static int cellX(int i) {
		return (i % 5 - 2) * 4;
	}

	private static int cellY(int i) {
		return 3 + (4 - i / 5) * 4;
	}

	private void panel(int i, String block) {
		int x = cellX(i);
		int y = cellY(i);
		f.blocks.box(x - 1, y - 1, -27, x + 1, y + 1, -27, block);
	}

	private void board(boolean items) {
		f.blocks.box(-11, 0, -28, 11, 22, -28, "polished_blackstone_bricks");
		for (int y = 0; y <= 22; y++) {
			f.blocks.set(-11, y, -27, "polished_blackstone");
			f.blocks.set(11, y, -27, "polished_blackstone");
		}
		for (int x = -10; x <= 10; x += 4) for (int y = 1; y <= 21; y += 4) f.blocks.set(x, y, -27, "ochre_froglight");
		f.blocks.box(-11, 22, -27, 11, 22, -27, "gold_block");
		for (int i = 0; i < 25; i++) {
			panel(i, "gray_concrete");
			if (items) thing(f.item(BOARD[i], cellX(i), cellY(i), -26.2, 2.1));
		}
	}

	private void claim(int cell, String color) {
		panel(cell, color + "_concrete");
		f.particles(ParticleTypes.END_ROD, cellX(cell), cellY(cell), -25.8, 30, 1, 0.12);
	}

	private void lockoutBoard() {
		f.time(23500 + t * 8);
		if (t == 0) {
			board(false);
			for (int i = 0; i < 4; i++) join(-3.6 + i * 2.4, -8, NORTH).team(TEAMS[i]);
		}
		if (t >= 14 && t < 64 && t % 2 == 0) {
			int i = (t - 14) / 2;
			thing(f.item(BOARD[i], cellX(i), cellY(i), -26.2, 2.1));
			f.particles(ParticleTypes.WAX_ON, cellX(i), cellY(i), -25.6, 6, 0.8, 0.5);
			f.sound(0, 8, -20, "block.note_block.xylophone", 1.6, 0.7 + i * 0.045);
		}
		for (int i = 0; i < 4; i++) {
			a(i).look(0, 9, -27);
			a(i).jump(78 + i * 5, 11, 1.1);
		}
	}

	private void hall() {
		for (int x = -9; x <= 9; x++) {
			for (int z = 5; z <= 20; z++) {
				double d = Math.hypot(x, z - 12);
				if (d < 8.6) f.blocks.set(x, -1, z, d < 2.4 ? "gold_block" : d > 7.6 ? "ochre_froglight" : (x + z) % 2 == 0 ? "polished_blackstone" : "deepslate_tiles");
				if (d < 9) f.blocks.box(x, 0, z, x, 2, z, "air");
			}
		}
		f.blocks.box(-1, 0, 11, 1, 0, 13, "smooth_quartz");
		f.blocks.set(0, 0, 12, "sea_lantern");
		for (int side : new int[]{-1, 1}) {
			f.blocks.box(side * 4 - 1, 0, 15, side * 4 + 1, 0, 15, "smooth_quartz");
			f.blocks.box(side * 4 - 1, 1, 15, side * 4 + 1, 1, 15, (side < 0 ? "red" : "blue") + "_carpet");
			f.blocks.box(side * 8, 0, 8, side * 8, 4, 8, "polished_blackstone");
			f.blocks.set(side * 8, 5, 8, "ochre_froglight");
			f.blocks.box(side * 8, 0, 16, side * 8, 4, 16, "polished_blackstone");
			f.blocks.set(side * 8, 5, 16, "ochre_froglight");
		}
		join(-4, 16.6, NORTH).team(RED);
		join(4, 16.6, NORTH).team(BLUE);
		thing(f.item("elytra", 0, 2.1, 12, 1.3));
	}

	private void lockoutAuction() {
		f.time(14500);
		if (t == 0) hall();
		spin(things.getFirst(), 5);
		if (t % 3 == 0) f.particles(ParticleTypes.END_ROD, 0, 1.6, 12, 2, 0.5, 0.03);
		if (t == 4) f.sound(0, 2, 12, "block.beacon.activate", 1.4, 1.2);
		a(0).look(0, 2, 12);
		a(1).look(0, 2, 12);
		a(0).jump(78, 11, 1);
		a(1).jump(92, 11, 1);
		if (t == 80) a(0).swing();
		if (t == 94) a(1).swing();
	}

	private void price(int at, int who, int hearts, double pitch) {
		double x = who == 0 ? -4 : 4;
		if (t == at) {
			a(who).swing();
			f.sound(x, 1, 16, "block.note_block.bell", 1.6, pitch);
		}
		rising(at, Component.literal("-" + hearts + " ❤"), x, 2.35, 16.4, BAD);
	}

	private void lockoutPrice() {
		f.time(14500);
		if (t == 0) hall();
		Entity prize = things.getFirst();
		price(6, 0, 2, 0.9);
		price(22, 0, 3, 1.05);
		price(42, 1, 4, 1.2);
		price(58, 1, 5, 1.4);
		rise(1);
		if (t < 70) spin(prize, 5);
		a(0).look(0, 2, 12);
		a(1).look(0, 2, 12);
		if (t >= 70) a(1).yaw = NORTH + 25;
		if (t == 70) {
			f.sound(4, 1, 16, "entity.player.levelup", 1, 1);
			f.sound(4, 1, 16, "entity.firework_rocket.twinkle", 1, 1);
			f.particles(ParticleTypes.TOTEM_OF_UNDYING, 4, 1.2, 16.4, 70, 0.4, 0.4);
			prize.discard();
			a(1).body.setItemSlot(EquipmentSlot.CHEST, Film.stack("elytra"));
		}
		a(1).jump(72, 12, 1.2);
		if (t == 92 || t == 100 || t == 108) {
			a(1).hurt();
			f.particles(ParticleTypes.DAMAGE_INDICATOR, 4, 1.6, 16.4, 5, 0.3, 0.2);
		}
	}

	private void lockoutTasks() {
		if (t == 0) {
			f.time(3000);
			for (int[] ore : new int[][]{{0, 1}, {1, 1}, {0, 2}, {-1, 0}}) f.blocks.set(ore[0], ore[1], -30, "diamond_ore");
			f.blocks.set(-1, 1, -30, "stone");
			join(0, -28, NORTH).hold("iron_pickaxe").team(RED);
			join(-12.2, 6.6, 105).hold("shears").team(BLUE);
			join(12, 9.4, SOUTH).hold("iron_sword").offhand("shield").team(GREEN);
			mobs.add(f.mob(EntityTypes.SHEEP, -14, 0, 6, 60));
			mobs.add(f.mob(EntityTypes.HUSK, 12, 0, 14.5, NORTH));
		}
		a(0).look(0.2, 1.4, -30);
		a(0).work(0, 44);
		f.mine(2, 22, 0, 1, -30, "diamond");
		f.mine(24, 40, 1, 1, -30, "diamond");
		if (t == 62) a(1).swing();
		if (t == 64) {
			((net.minecraft.world.entity.animal.sheep.Sheep) mobs.get(0)).setSheared(true);
			f.sound(-14, 1, 6, "entity.sheep.shear", 1.2, 1);
			for (int i = 0; i < 4; i++) f.drop("white_wool", -14, 1.2, 6, 0.3);
		}
		Mob husk = mobs.get(1);
		if (t < 100) f.place(husk, 12, 0, 14.5 - t * 0.032, NORTH);
		a(2).look(12, 1.5, 12);
		if (t == 101 || t == 113 || t == 125) a(2).swing();
		if (t == 102 || t == 114) f.hit(husk, 0, 0.6);
		if (t == 126) {
			f.hit(husk, 0, 0.5);
			f.vanish(husk);
		}
	}

	private void lockoutClaim() {
		if (t == 0) {
			f.time(4500);
			board(true);
			claim(6, "red");
			claim(18, "blue");
			join(0, -8.5, NORTH).hold("diamond").team(RED);
			join(-1.2, -1, NORTH).hold("diamond").team(BLUE);
		}
		a(0).run(0, 38, 0, -19.5);
		if (t > 38) a(0).look(0, 11, -27);
		if (t == 46) a(0).swing();
		a(0).jump(44, 12, 1.2);
		if (t == 50) {
			claim(12, "red");
			f.sound(0, 9, -20, "lockout:play.claim", 1.6, 1);
			f.sound(0, 9, -20, "block.anvil.land", 0.6, 0.7);
		}
		if (t > 60) a(0).cheer(60);
		a(1).run(60, 100, -1.2, -13);
		if (t > 100) {
			a(1).look(0, 9, -27);
			a(1).yaw = NORTH + (float) Math.sin((t - 106) * 0.55) * (t > 106 && t < 130 ? 32 : 0);
			if (t > 118) a(1).pitch = 28;
		}
		if (t == 130) a(1).sneak(true);
		if (t == 118) f.sound(-1, 1, -13, "entity.villager.no", 1, 1);
	}

	private void lockoutWin() {
		f.time(11800 + t * 3);
		if (t == 0) {
			board(true);
			for (int cell : new int[]{6, 12, 1, 20}) claim(cell, "red");
			for (int cell : new int[]{18, 4, 9}) claim(cell, "blue");
			join(-1.1, -12, SOUTH).team(RED);
			join(1.1, -12, SOUTH).team(RED);
		}
		int[] order = {0, 24, 8, 14, 11, 16, 3, 7, 22, 13, 17, 2, 21, 5};
		if (t >= 6 && t < 62 && (t - 6) % 4 == 0) {
			int i = (t - 6) / 4;
			claim(order[i], i % 3 == 1 ? "blue" : "red");
			f.sound(cellX(order[i]), cellY(order[i]), -20, "block.note_block.pling", 1.8, 0.8 + i * 0.06);
		}
		a(0).cheer(60);
		a(1).cheer(66);
		if (t == 66) f.sound(0, 2, -10, "ui.toast.challenge_complete", 1, 1);
		fireworks(62, 9, 0, -20, 16);
	}

	// ------------------------------------------------------------------ Random Events

	private void tree(int x, int z, net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.feature.Feature> kind) {
		f.blocks.set(x, 0, z, "air");
		f.level.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(kind).value()
				.place(f.level, f.level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(7), f.pos(x, 0, z));
	}

	private void camp() {
		f.blocks.set(-3, 0, 10, "campfire[lit=true]");
		f.blocks.set(-6, 0, 9, "crafting_table");
		f.blocks.set(-6, 0, 10, "furnace[facing=east]");
		f.blocks.set(0, 0, 11, "chest[facing=west]");
		f.blocks.box(-4, 0, 13, -2, 0, 13, "stripped_oak_log[axis=x]");
		tree(-12, 2, TreeFeatures.OAK);
	}

	private void eventsCalm() {
		if (t == 0) {
			f.time(1500);
			camp();
			join(-12, 3.7, NORTH).hold("stone_axe");
			join(-4.6, 9.2, 100);
			join(-2.4, 12.2, NORTH).hold("cooked_beef");
			mobs.add(f.mob(EntityTypes.COW, 5, 0, 6, 70));
			mobs.add(f.mob(EntityTypes.SHEEP, 8, 0, 11, 200));
			mobs.add(f.mob(EntityTypes.CHICKEN, 2.5, 0, 8, 120));
		}
		f.place(mobs.get(0), 5 - t * 0.02, 0, 6 + t * 0.008, 70);
		f.place(mobs.get(2), 2.5 - t * 0.015, 0, 8 - t * 0.012, 130);
		a(0).look(-12, 1.4, 2);
		a(0).work(0, 160);
		f.mine(60, 118, -12, 1, 2, "oak_log");
		f.mine(122, 158, -12, 2, 2, "oak_log");
		a(1).look(-6, 0.8, 9);
		if (t % 30 == 10) a(1).swing();
		a(2).look(-3, 0.6, 10);
	}

	private void eventsWarning() {
		f.time(t < 30 ? 2000 + t * 370 : 13100);
		if (t == 0) {
			camp();
			Tutorial.weather(f.level, true);
			f.mow(-10, 2, -2, 10);
			f.blocks.set(-3, 0, 10, "campfire[lit=false]");
			f.blocks.box(-6, 0, 9, -6, 0, 10, "air");
			join(-7, 5, SOUTH + 20).hold("stone_axe");
			join(-4.4, 4.2, SOUTH - 20);
		}
		a(0).pitch = -Math.min(50, t * 4);
		a(1).pitch = -Math.min(45, Math.max(0, t - 8) * 4);
		if (t == 4) f.sound(-10, 3, 2, "lockout:event.warn", 1.4, 1);
		if (t == 32) f.lightning(-17, -8);
		if (t == 60) f.lightning(-6, -11);
		if (t == 72) f.lightning(-14, -4);
		if (t > 34) {
			a(0).yaw = 150;
			a(1).yaw = 170;
		}
	}

	private void meteor(int lands, double x, double z, double power) {
		int fall = 24;
		if (t == lands - fall) {
			thing(f.block("magma_block", x + 14, 26, z - 12, 2.6));
			f.sound(x, 8, z, "entity.blaze.shoot", 2, 0.5);
		}
		if (t > lands - fall && t <= lands) {
			double s = (t - lands + fall) / (double) fall;
			Entity stone = things.get(meteorIndex(lands));
			f.place(stone, x + 14 * (1 - s), 26 * (1 - s), z - 12 * (1 - s), 0);
			f.particles(ParticleTypes.FLAME, x + 14 * (1 - s), 26 * (1 - s), z - 12 * (1 - s), 14, 0.7, 0.04);
			f.particles(ParticleTypes.LARGE_SMOKE, x + 14 * (1 - s), 26 * (1 - s) + 1, z - 12 * (1 - s), 5, 0.6, 0.02);
			if (t == lands) {
				stone.discard();
				f.boom(x, 0.5, z, power);
				f.particles(ParticleTypes.LAVA, x, 1, z, 30, 1, 0.2);
			}
		}
	}

	private static int meteorIndex(int lands) {
		return lands == 26 ? 0 : lands == 38 ? 1 : 2;
	}

	private void eventsMadness() {
		f.time(12300);
		if (t == 0) {
			f.mow(0, 6, 9, 13);
			join(-1, 1, SOUTH);
			join(1, 0, SOUTH);
		}
		if (t == 60) {
			// Tiny people beside a normal flower.
			f.blocks.set(4, 0, 8, "poppy");
			f.blocks.set(3, 0, 6, "short_grass");
			f.blocks.set(4, 0, 6, "dandelion");
			join(4.15, 8.8, 20).size(0.16);
			join(3.7, 8.7, 0).size(0.16);
			mobs.add(f.mob(EntityTypes.CHICKEN, 6.2, 0, 7.8, 70));
			a(0).x = -5;
			a(0).z = -4;
			a(1).x = -2.5;
			a(1).z = -5;
		}
		if (t == 111) {
			Mob giant = f.mob(EntityTypes.CHICKEN, -6, 0, -16, SOUTH);
			giant.getAttribute(Attributes.SCALE).setBaseValue(9);
			mobs.add(giant);
			f.mow(-6, -6, 6, 13);
		}
		meteor(26, -2, -2, 3);
		meteor(38, 4, -5, 3);
		meteor(50, -5, 3, 2.6);
		a(0).run(4, 58, 8, 11);
		a(1).run(8, 59, 10, 9);
		if (t < 60) return;
		a(2).cheer(64);
		a(3).cheer(70);
		if (t < 112) f.place(mobs.get(0), 6.2 - Math.max(0, t - 62) * 0.022, 0, 7.8, 80);
		if (t == 84) f.sound(5, 0.5, 8, "entity.chicken.ambient", 1, 0.6);
		a(0).run(112, 182, 1, 6.5);
		a(1).run(112, 180, 3, 5);
		if (t < 112) return;
		Mob giant = mobs.get(1);
		if (t >= 112) f.place(giant, -6, Math.abs(Math.sin((t - 112) * Math.PI / 14)) * 0.5, -16 + (t - 112) * 0.17, SOUTH);
		if (t > 112 && (t - 124) % 14 == 0) {
			f.sound(-5, 1, -8, "entity.generic.explode", 0.7, 0.5);
			f.particles(ParticleTypes.CAMPFIRE_COSY_SMOKE, -6, 0.3, -16 + (t - 112) * 0.17, 14, 1.6, 0.02);
		}
		if (t == 118 || t == 160) f.sound(-5, 6, -8, "entity.chicken.ambient", 3, 0.5);
	}

	private void eventsLuck() {
		if (t == 0) {
			f.time(6500);
			join(-4.9, 6, 150);
			join(-3.1, 6.3, 210);
			mobs.add(f.mob(EntityTypes.CREEPER, -4, 0, -1.5, SOUTH));
		}
		if (t > 4 && t < 66 && t % 2 == 0) {
			String[] loot = {"diamond", "gold_ingot", "emerald", "diamond", "golden_apple"};
			f.drop(loot[t / 2 % loot.length], -4 + (random.nextDouble() - 0.5) * 5, 7, 6 + (random.nextDouble() - 0.5) * 4, 0.1);
			if (t % 6 == 0) f.sound(-4, 1, 6, "entity.experience_orb.pickup", 0.8, 0.8 + t * 0.01);
		}
		if (t == 5) f.sound(-4, 2, 6, "lockout:event.special", 1.2, 1);
		if (t < 66) {
			a(0).cheer(8);
			a(1).cheer(13);
		} else if (t < 108) {
			a(0).yaw = SOUTH - 12;
			a(1).yaw = SOUTH + 12;
			a(0).pitch = a(1).pitch = 0;
		}
		Mob creeper = mobs.getFirst();
		if (t >= 60 && t < 88) f.place(creeper, -4, 0, -1.5 + (t - 60) * 0.21, SOUTH);
		if (t == 84) {
			((net.minecraft.world.entity.monster.Creeper) creeper).setSwellDir(1);
			f.sound(-4, 1, 4.4, "entity.creeper.primed", 1.5, 0.8);
		}
		if (t == 100) {
			a(0).look(-4, 1, 4.4);
			a(1).look(-4, 1, 4.4);
		}
		if (t == 108) {
			creeper.discard();
			f.boom(-4, 0.4, 4.4, 2.6);
		}
		if (t > 108) {
			int fly = t - 108;
			a(0).x -= 0.28;
			a(1).x += 0.3;
			a(0).z += 0.1;
			a(1).z += 0.12;
			a(0).jump(108, 22, 3.6);
			a(1).jump(108, 24, 3.2);
			a(0).pitch = a(1).pitch = Math.min(80, fly * 6);
		}
	}

	private void eventsDragon() {
		f.time(13000);
		if (t == 0) {
			String[] weapons = {"diamond_sword", "bow", "netherite_axe", "iron_sword"};
			String[] armor = {"diamond", "iron", "netherite", "golden"};
			for (int i = 0; i < 4; i++) join(-3.3 + i * 2.2, 5 + (i % 2) * 0.7, NORTH).hold(weapons[i]).armor(armor[i]);
			var dragon = EntityTypes.ENDER_DRAGON.create(f.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
			f.place(dragon, 0, 34, -70, 0);
			dragon.setSilent(true);
			dragon.setPermanentlyInvulnerable(true);
			f.level.addFreshEntity(dragon);
			mobs.add(dragon);
		}
		Mob dragon = mobs.getFirst();
		double x;
		double y;
		double z;
		double heading;
		if (t < 60) {
			double s = t / 60.0;
			x = Math.sin(s * 3) * 6;
			y = 34 - 24 * s;
			z = -70 + 62 * s;
			heading = 0;
		} else {
			double angle = (t - 60) * 0.045;
			x = Math.sin(angle) * 9;
			y = 10 + Math.sin(angle * 2) * 1.5;
			z = -8 - (1 - Math.cos(angle)) * 7;
			heading = Math.toDegrees(-angle) - 90;
		}
		f.place(dragon, x, y, z, (float) heading + 180);
		dragon.setDeltaMovement(0, 0, 0);
		if (t == 14) f.sound(0, 10, -8, "entity.ender_dragon.growl", 3, 0.9);
		if (t == 84) f.sound(0, 8, -4, "entity.ender_dragon.growl", 3, 1.1);
		if (t % 9 == 0) f.sound(x, y, z, "entity.ender_dragon.flap", 2.5, 0.9);
		if (t > 80 && t < 106) {
			f.particles(net.minecraft.core.particles.PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1), x, y - 4, z + 5, 40, 2, 0.05);
		}
		for (int i = 0; i < 4; i++) a(i).look(x, y, z);
		if (t == 40) f.sound(0, 1, 5, "item.armor.equip_netherite", 1.2, 1);
		for (int i = 0; i < 4; i++) {
			if (t == 112 + i * 3) a(i).swing();
			a(i).jump(112 + i * 3, 10, 0.7);
		}
	}

	// ------------------------------------------------------------------ Death Swap

	private void homes() {
		// West: a farm. East: a small smithy. Two places nobody can mix up.
		f.blocks.box(-18, -1, -4, -11, -1, 0, "farmland[moisture=7]");
		f.blocks.box(-18, 0, -4, -11, 0, 0, "wheat[age=7]");
		f.blocks.box(-15, -1, -4, -14, -1, -4, "water");
		f.blocks.box(-15, 0, -4, -14, 0, -4, "air");
		f.blocks.box(-14, 0, 0, -14, 0, 0, "air");
		f.blocks.set(-14, -1, 0, "grass_block");
		f.blocks.box(-18, 0, 1, -18, 1, 2, "hay_block");
		f.blocks.set(-17, 0, 1, "hay_block");
		f.blocks.box(11, -1, -3, 17, -1, 2, "cobblestone");
		f.blocks.box(11, 0, -3, 17, 2, -3, "stone_bricks");
		f.blocks.set(12, 0, -2, "blast_furnace[facing=south,lit=true]");
		f.blocks.set(13, 0, -2, "furnace[facing=south,lit=true]");
		f.blocks.set(16, 0, -2, "anvil[facing=west]");
		f.blocks.set(17, 0, 0, "barrel[facing=up]");
		f.blocks.set(17, 1, 0, "lantern");
		f.blocks.set(11, 3, -3, "lantern");
	}

	private void swapGather() {
		if (t == 0) {
			f.time(2500);
			homes();
			f.blocks.set(13, 1, -30, "iron_ore");
			f.blocks.set(14, 1, -30, "iron_ore");
			f.blocks.set(13, 0, -30, "gold_ore");
			join(-12.4, 1.2, NORTH).hold("iron_hoe").team(RED);
			join(13, -28, NORTH).hold("stone_pickaxe").team(BLUE);
		}
		a(0).run(10, 72, -17, 1.2);
		a(0).yaw = NORTH;
		a(0).pitch = 45;
		if (t >= 10 && t <= 72 && (t - 10) % 11 == 0) {
			a(0).swing();
			int x = (int) Math.round(a(0).x);
			for (int z = -2; z <= 0; z++) f.level.destroyBlock(f.pos(x, 0, z), false);
			f.drop("wheat", x, 0.5, -0.3, 0.15);
			f.drop("wheat", x, 0.5, -1, 0.15);
		}
		a(1).look(13, 1.4, -30);
		a(1).work(70, 128);
		f.mine(76, 98, 13, 1, -30, "raw_iron");
		f.mine(102, 124, 14, 1, -30, "raw_iron");
	}

	private void count(int at, int number, double x, double z) {
		rising(at, Component.literal(Integer.toString(number)), x, 2.3, z, number == 1 ? BAD : GOLD);
	}

	private void swapPuff(double x, double z) {
		f.particles(ParticleTypes.REVERSE_PORTAL, x, 1, z, 90, 0.35, 0.18);
		f.particles(ParticleTypes.PORTAL, x, 1, z, 60, 0.4, 0.6);
		f.sound(x, 1, z, "entity.enderman.teleport", 1.4, 1);
	}

	private void exchange(Actor a, Actor b) {
		swapPuff(a.x, a.z);
		swapPuff(b.x, b.z);
		double[] old = {a.x, a.y, a.z};
		a.x = b.x;
		a.y = b.y;
		a.z = b.z;
		b.x = old[0];
		b.y = old[1];
		b.z = old[2];
	}

	private void swapSwitch() {
		if (t == 0) {
			f.time(9500);
			homes();
			join(-14, 0, 40).hold("bread").team(RED);
			join(14, 0, -40).hold("iron_sword").team(BLUE);
		}
		for (int i = 0; i < 3; i++) {
			count(4 + i * 20, 3 - i, -14, 0);
			count(4 + i * 20, 3 - i, 14, 0);
			if (t == 4 + i * 20) {
				f.sound(-12, 1, 2, "block.note_block.hat", 1.4, 1);
				f.sound(12, 1, 2, "block.note_block.hat", 1.4, 1);
			}
		}
		rise(0);
		if (t == 62) {
			things.forEach(Entity::discard);
			exchange(a(0), a(1));
			f.sound(13, 2, 2, "lockout:swap.swap", 1.2, 1);
		}
		if (t > 66) {
			a(0).yaw = (float) Math.sin((t - 66) * 0.28) * 70 - 20;
			a(1).yaw = (float) Math.sin((t - 80) * 0.28) * 70 + 20;
		}
		a(0).jump(80, 10, 0.8);
		a(1).jump(100, 10, 0.8);
	}

	private void swapTrap() {
		if (t == 0) {
			f.time(10800);
			homes();
			f.mow(-3, 1, 3, 7);
			for (int y = -6; y < 0; y++) f.blocks.box(-2, y, 2, 2, y, 6, "deepslate_bricks");
			join(0, 1.4, SOUTH).hold("iron_shovel").team(RED);
			join(-14, 0, 30).hold("bread").team(BLUE);
			f.blocks.box(-1, -1, 3, 1, -1, 5, "grass_block");
			f.blocks.box(-1, -2, 3, 1, -3, 5, "dirt");
		}
		if (t >= 4 && t <= 40) {
			a(0).work(4, 40);
			int step = (t - 4) / 4;
			if ((t - 4) % 4 == 0 && step < 9) {
				int x = step % 3 - 1;
				int z = 3 + step / 3;
				for (int y = -1; y >= -4; y--) f.level.destroyBlock(f.pos(x, y, z), false);
			}
		}
		if (t == 46) a(0).hold("lava_bucket");
		if (t == 54) {
			a(0).swing();
			f.blocks.box(-1, -4, 3, 1, -4, 5, "lava");
			f.sound(0, 0, 4, "item.bucket.empty_lava", 1.4, 1);
			f.particles(ParticleTypes.LAVA, 0, -2.5, 4, 20, 0.8, 0.1);
			a(0).hold("bucket");
		}
		if (t < 140) a(0).look(0, -2, 4.4);
		if (t == 78) a(0).sneak(true);
		if (t == 92) a(0).sneak(false);
		if (t == 98) a(0).sneak(true);
		if (t == 110) a(0).sneak(false);
		for (int i = 0; i < 3; i++) {
			count(80 + i * 20, 3 - i, 0, 1.4);
			if (t == 80 + i * 20) f.sound(0, 1, 2, "block.note_block.hat", 1.6, 1);
		}
		rise(0);
		if (t == 138) f.sound(0, 1, 2, "entity.ender_pearl.throw", 1, 0.6);
		if (t >= 138 && t < 148) {
			double s = (t - 138) / 10.0;
			a(0).z = 1.4 + 2.6 * s;
			a(0).y = 1.3 * 4 * s * (1 - s);
		}
		if (t == 148) {
			things.forEach(Entity::discard);
			exchange(a(0), a(1));
			f.sound(0, 2, 6, "lockout:swap.swap", 1.2, 1);
			a(0).pitch = 0;
			a(0).yaw = 30;
			a(1).pitch = 20;
		}
		Actor victim = a(1);
		if (t > 148 && t <= 160) {
			victim.y = -3.4 * Math.pow((t - 148) / 12.0, 2);
			victim.yaw += 24;
			victim.body.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		}
		if (t == 159) {
			victim.hurt();
			victim.body.setRemainingFireTicks(100);
			f.sound(0, -2, 4, "entity.generic.burn", 1.5, 1);
			f.particles(ParticleTypes.LAVA, 0, -2, 4, 40, 0.5, 0.2);
		}
		if (t == 168) {
			f.particles(ParticleTypes.POOF, 0, -2, 4, 30, 0.4, 0.05);
			victim.leave();
		}
		a(0).cheer(168);
	}

	private void swapChoice() {
		if (t == 0) {
			f.time(5000);
			join(0, 7, SOUTH).team(RED);
			String[] choices = {"ender_eye", "rabbit_foot", "shield"};
			for (int i = 0; i < 3; i++) {
				thing(f.item(choices[i], (i - 1) * 1.9, 2.5, 8.6, 0.95));
				f.particles(ParticleTypes.ENCHANT, (i - 1) * 1.9, 2.5, 8.6, 30, 0.3, 0.6);
			}
			f.sound(0, 2, 8, "block.enchantment_table.use", 1.2, 1);
			// The way across for the second half.
			f.blocks.box(-1, -2, -2, 2, -2, 2, "stone");
			f.mow(-2, -3, 3, 3);
			f.blocks.box(-1, -1, -2, 2, -1, 2, "lava");
			f.blocks.box(4, 0, -3, 7, 3, 3, "mossy_stone_bricks");
			f.blocks.box(4, 3, -3, 7, 3, 3, "moss_block");
		}
		if (t < 40) {
			a(0).pitch = -10;
			a(0).yaw = (float) Math.sin(t * 0.2) * 35;
			for (Entity thing : things) f.move(thing, 0, Math.sin(t * 0.2) * 0.01, 0);
		}
		if (t == 38) {
			a(0).yaw = 0;
			a(0).swing();
			things.get(0).discard();
			things.get(2).discard();
			f.sound(0, 2, 8, "lockout:play.ability", 1.4, 1);
			f.particles(ParticleTypes.TOTEM_OF_UNDYING, 0, 2, 8, 40, 0.3, 0.3);
		}
		if (t > 38 && t < 50) f.move(things.get(1), 0, -0.09, -0.12);
		if (t == 50) things.get(1).discard();
		if (t == 61) {
			a(0).x = -9;
			a(0).z = 0;
			a(0).pitch = 0;
		}
		a(0).run(62, 78, -4, 0);
		if (t > 78 && t <= 114) {
			double s = (t - 78) / 36.0;
			a(0).x = -4 + 9.6 * s;
			double first = 1.3 * 4 * Math.min(0.5, s * 1.25) * (1 - Math.min(0.5, s * 1.25));
			double second = Math.max(0, s - 0.4) / 0.6;
			a(0).y = second == 0 ? first : 1.3 + 5.4 * second - 2.7 * second * second;
		}
		if (t == 92) {
			f.particles(ParticleTypes.CLOUD, a(0).x, a(0).y, 0, 30, 0.3, 0.08);
			f.sound(a(0).x, 2, 0, "entity.breeze.jump", 1.4, 1.2);
		}
		if (t > 114) a(0).y = 4;
		a(0).cheer(118);
	}

	private void swapLast() {
		if (t == 0) {
			f.time(12400);
			f.mow(-3, 3, 3, 19);
			f.blocks.box(-2, 0, -2, 2, 0, 2, "oak_planks");
			for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) f.blocks.box(c[0], 1, c[1], c[0], 3, c[1], "oak_log");
			f.blocks.box(-1, 1, -2, 1, 3, -2, "oak_planks");
			f.blocks.box(-2, 1, -1, -2, 3, 1, "oak_planks");
			f.blocks.box(2, 1, -1, 2, 3, 1, "oak_planks");
			f.blocks.box(-3, 4, -3, 3, 4, 3, "spruce_slab");
			f.blocks.box(-1, 1, -1, 1, 1, 1, "tnt");
			join(0, 4, SOUTH).hold("flint_and_steel").team(RED);
		}
		a(0).run(1, 119, 0, 12.6);
		a(0).body.setSprinting(false);
		if (t % 4 == 0 && t < 44) f.particles(ParticleTypes.SMOKE, 0, 2.4, 0, 6, 0.6, 0.02);
		if (t == 4) f.sound(0, 1, 2, "entity.tnt.primed", 2, 1);
		if (t == 44) f.boom(0, 1.2, 0, 5);
		if (t == 54) f.boom(-2.5, 0.8, -1, 4);
		if (t == 62) f.boom(2.5, 0.8, 1, 4);
		if (t == 44 || t == 54 || t == 62) {
			f.particles(ParticleTypes.FLAME, 0, 2, 0, 120, 1.6, 0.25);
			f.particles(ParticleTypes.CAMPFIRE_COSY_SMOKE, 0, 2, 0, 30, 1.5, 0.06);
		}
	}

	// ------------------------------------------------------------------ Market

	private void stalls() {
		String[] colors = {"red", "yellow", "light_blue"};
		String[][] goods = {{"melon", "pumpkin", "hay_block"}, {"gold_block", "diamond_block", "emerald_block"}, {"oak_log", "bookshelf", "honeycomb_block"}};
		String[] shelves = {"composter[level=8]", "gold_ore", "chiseled_bookshelf[facing=south,slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]"};
		for (int i = 0; i < 3; i++) {
			int x = (i - 1) * 6;
			f.blocks.box(x - 2, -1, -8, x + 2, -1, -4, "spruce_planks");
			for (int side : new int[]{-2, 2}) {
				f.blocks.box(x + side, 0, -5, x + side, 2, -5, "spruce_fence");
				f.blocks.box(x + side, 0, -8, x + side, 2, -8, "spruce_fence");
			}
			// A wall with shelves behind the keeper, and a counter with a worktop.
			f.blocks.box(x - 1, 0, -8, x + 1, 2, -8, "stripped_spruce_log");
			f.blocks.set(x - 1, 1, -8, shelves[i]);
			f.blocks.set(x + 1, 1, -8, shelves[i]);
			f.blocks.box(x - 2, 0, -5, x + 2, 0, -5, "barrel[facing=up]");
			for (int k = 0; k < 3; k++) f.blocks.set(x - 1 + k, 0, -5, goods[i][k]);
			for (int dx = -2; dx <= 2; dx++) f.blocks.box(x + dx, 3, -8, x + dx, 3, -4, dx % 2 == 0 ? colors[i] + "_wool" : "white_wool");
			// The roof is higher in the middle, and a lamp hangs on each side of the customers.
			for (int dx = -1; dx <= 1; dx++) f.blocks.box(x + dx, 4, -7, x + dx, 4, -5, dx == 0 ? colors[i] + "_wool" : "white_wool");
			for (int side : new int[]{-1, 1}) f.blocks.set(x + side, 2, -6, "lantern[hanging=true]");
			var keeper = f.mob(EntityTypes.VILLAGER, x, 0, -6.6, SOUTH);
			mobs.add(keeper);
		}
		for (int x = -9; x <= 9; x++) for (int z = -3; z <= 1; z++) if ((x * 7 + z * 13) % 5 != 0) f.blocks.set(x, -1, z, (x + z) % 3 == 0 ? "gravel" : "dirt_path");
		for (int x = -9; x <= 9; x++) for (int z = -4; z <= 1; z++) f.blocks.set(x, 0, z, "air");
	}

	private void marketOpen() {
		if (t == 0) {
			f.time(2200);
			stalls();
			join(-5, -3.2, NORTH).team(RED);
			join(0.8, -3.3, NORTH).team(BLUE);
			join(5.4, -3.2, NORTH).team(GREEN);
			join(9, 3, 90).team(YELLOW).hold("bundle");
			mobs.add(f.mob(EntityTypes.CAT, 3, 0, -0.5, 60));
		}
		a(3).run(20, 110, -7.5, -0.6);
		if (t >= 30 && t < 60 && (t - 30) % 10 == 0) {
			int i = (t - 30) / 10;
			Component purse = Component.literal("+" + settings.get("market_start"));
			thing(f.text(purse, a(i).x, 2.4, a(i).z, 1.5, GOLD));
			f.sound(a(i).x, 1, a(i).z, "lockout:market.coin", 1.4, 1);
			f.particles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, Film.stack("gold_nugget").getItem()), a(i).x, 2, a(i).z, 14, 0.3, 0.12);
		}
		if (t > 90) things.forEach(Entity::discard);
		rise(0);
		for (int i = 0; i < 3; i++) {
			if ((t + i * 17) % 44 == 0) a(i).swing();
			Mob keeper = mobs.get(i);
			f.place(keeper, (i - 1) * 6, 0, -6.6, (float) Math.sin(t * 0.06 + i * 2) * 25);
			if (t == 60 + i * 25) f.sound((i - 1) * 6, 1, -6, "entity.villager.yes", 0.9, 1);
		}
	}

	private void marketSell() {
		if (t == 0) {
			f.time(3500);
			stalls();
			for (int[] ore : new int[][]{{0, 1}, {1, 1}, {0, 2}, {-1, 0}, {-1, 2}}) f.blocks.set(ore[0], ore[1], -30, "gold_ore");
			join(0, -28, NORTH).hold("diamond_pickaxe").team(RED);
			Actor seller = join(0, -3.4, NORTH).team(RED).hold("raw_gold");
			seller.pitch = 12;
		}
		a(0).look(0.2, 1.4, -30);
		a(0).work(0, 56);
		f.mine(2, 24, 0, 1, -30, "raw_gold");
		f.mine(28, 46, 1, 1, -30, "raw_gold");
		int[] prices = {96, 94, 91, 87};
		for (int i = 0; i < 4; i++) {
			int at = 66 + i * 13;
			if (t == at) {
				a(1).swing();
				f.sound(0, 1, -4, "lockout:market.coin", 1.6, 1 + i * 0.06);
				f.drop("gold_nugget", 0, 1.4, -4.6, 0.12);
			}
			rising(at, Component.literal("+" + prices[i]), 1.1, 1.35, -3.9 + i * 0.05, GOLD);
		}
		rise(0);
	}

	private void bar(int i, int height, String block, int grown) {
		int x = -9 + i * 3;
		if (grown > height) return;
		f.blocks.box(x, grown - 1, 2, x + 1, grown - 1, 3, block);
	}

	private void marketCrash() {
		if (t == 0) {
			f.time(7000);
			f.blocks.box(-11, -1, 1, 11, -1, 4, "polished_blackstone");
			join(-6, 9, 200).team(BLUE).hold("raw_gold");
			join(-3.5, 8.6, 190).team(GREEN).hold("raw_gold");
			join(8.6, 9, 160).team(RED).hold("gold_block");
			for (int y = 9; y >= 0; y--) f.blocks.box(-9, y, 2, 10, y, 3, "air");
		}
		int[] up = {3, 5, 6, 8, 10};
		if (t >= 2 && t < 46) {
			int i = (t - 2) / 9;
			int grown = (t - 2) % 9 + 1;
			if (i < 5) {
				for (int g = grown; g <= (grown == 9 ? up[i] : grown); g++) bar(i, up[i], "lime_concrete", g);
				if (grown == 1) f.sound(-9 + i * 3, 2, 6, "block.note_block.pling", 1.6, 0.8 + i * 0.15);
			}
		}
		int[][] down = {{60, 5, 5}, {92, 6, 2}};
		for (int[] d : down) {
			if (t != d[0]) continue;
			f.blocks.box(-9 + d[1] * 3, 0, 2, -8 + d[1] * 3, d[2] - 1, 3, "red_concrete");
			f.particles(ParticleTypes.EXPLOSION, -8.5 + d[1] * 3, d[2], 2.5, 6, 1, 0);
			f.sound(4, 2, 8, "block.anvil.land", 1.2, 0.6);
			f.sound(4, 2, 8, "block.note_block.didgeridoo", 2, d[1] == 5 ? 0.9 : 0.6);
		}
		if (t == 62) thing(f.text("-40 %", 6.5, 7.2, 3.8, 3, BAD));
		if (t == 94) thing(f.text("-80 %", 9.5, 4.2, 3.8, 3, BAD));
		if (t < 56) {
			for (Actor a : cast) a.look(-3 + t * 0.12, 5, 2);
			a(0).jump(30, 11, 1);
			a(1).jump(38, 11, 1);
		} else {
			a(2).look(8, 3, 2);
			if (t == 96) a(2).hurt();
			if (t > 100) a(2).pitch = 40;
		}
	}

	private void fell() {
		List<net.minecraft.core.BlockPos> all = new ArrayList<>();
		for (int y = 0; y < 18; y++) {
			for (int x = -18; x <= -8; x++) {
				for (int z = -2; z <= 9; z++) {
					BlockState state = f.level.getBlockState(f.pos(x, y, z));
					if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) all.add(f.pos(x, y, z));
				}
			}
		}
		Collections.shuffle(all, random);
		for (int i = 0; i < all.size(); i++) f.level.destroyBlock(all.get(i), false);
		for (int i = 0; i < 9; i++) f.drop("oak_log", -13, 1 + i * 0.6, 4, 0.35);
	}

	private void marketTools() {
		if (t == 0) {
			f.time(4000);
			f.blocks.box(-1, 0, -30, 1, 2, -30, "stone");
			f.blocks.box(-1, 0, -31, 1, 2, -31, "gold_ore");
			f.blocks.set(0, 1, -31, "diamond_ore");
			f.blocks.box(-1, 0, -32, 1, 2, -32, "deepslate");
			tree(-13, 4, TreeFeatures.FANCY_OAK);
			// Something worth blowing up.
			for (int x = 6; x <= 14; x++) {
				for (int z = -8; z <= 0; z++) {
					for (int y = 0; y < 5; y++) {
						double d = Math.hypot(Math.hypot(x - 10, z + 4), y * 1.1);
						if (d < 4.1) f.blocks.set(x, y, z, random.nextInt(6) == 0 ? "gold_ore" : random.nextInt(3) == 0 ? "andesite" : "stone");
					}
				}
			}
			join(0, -27.6, NORTH).hold("lockout:star_pickaxe").team(RED);
			join(-13, 5.8, NORTH).hold("lockout:star_axe").team(BLUE);
			join(10, 9, NORTH).hold("lockout:blast_charge").team(GREEN);
		}
		a(0).look(0, 1.5, -30);
		for (int layer = 0; layer < 2; layer++) {
			int at = 16 + layer * 18;
			if (t == at - 2) a(0).swing();
			if (t != at) continue;
			for (int x = -1; x <= 1; x++) for (int y = 0; y <= 2; y++) f.level.destroyBlock(f.pos(x, y, -30 - layer), false);
			f.particles(ParticleTypes.END_ROD, 0, 1.5, -29.6 - layer, 30, 0.8, 0.1);
			f.sound(0, 1, -28, "block.amethyst_block.break", 1.4, 0.8);
			if (layer == 1) for (int i = 0; i < 8; i++) f.drop(i == 0 ? "diamond" : "raw_gold", 0, 1.4, -30.6, 0.3);
		}
		a(0).run(20, 30, 0, -28.4);
		a(1).look(-13, 1.6, 4);
		if (t == 58 || t == 64 || t == 70) a(1).swing();
		if (t == 72) {
			fell();
			f.sound(-13, 2, 5, "block.amethyst_block.break", 1.4, 0.7);
		}
		a(2).look(10, 2.5, -4);
		if (t == 116) a(2).swing();
		if (t == 118) {
			a(2).hold("air");
			f.throwCharge(new Vec3(10.3, 1.6, 8.4), 10, 2, -1, 14, 18);
		}
		if (t == 150) f.blastCharge(10, 2, -1);
		if (t >= 150 && t < 156) {
			for (int depth = 0; depth < 5; depth++) {
				for (int x = 7; x <= 13; x++) {
					for (int y = 0; y <= 5; y++) if (Math.hypot(Math.hypot(x - 10, y - 2), depth) <= 7.2 * (t - 149) / 6) f.blocks.set(x, y, -1 - depth, "air");
				}
			}
		}
		if (t == 156) for (int i = 0; i < 14; i++) f.drop(i % 3 == 0 ? "raw_gold" : "cobblestone", 10, 1.5, 0.5, 0.5);
		if (t == 138) a(2).sneak(true);
	}

	private void marketClose() {
		f.time(11800 + t * 4);
		if (t == 0) {
			f.blocks.box(-2, 0, -7, -2, 7, -7, "dark_oak_log");
			f.blocks.box(2, 0, -7, 2, 7, -7, "dark_oak_log");
			f.blocks.box(-3, 7, -8, 3, 7, -6, "dark_oak_planks");
			f.blocks.box(-2, 8, -8, 2, 8, -6, "dark_oak_slab");
			f.blocks.set(0, 6, -7, "bell[attachment=ceiling,facing=north]");
			f.blocks.box(-2, 0, 6, 2, 0, 10, "gold_block");
			f.blocks.box(-1, 1, 7, 1, 1, 9, "gold_block");
			f.blocks.set(0, 2, 8, "gold_block");
			f.blocks.box(-6, 0, 8, -5, 0, 9, "gold_block");
			f.blocks.set(6, 0, 8, "raw_gold_block");
			cast.add(f.actor(0, 0, 3, 8, SOUTH).armor("golden"));
			cast.add(f.actor(1, -5.5, 1, 8.5, -60).team(BLUE));
			cast.add(f.actor(2, 6, 1, 8, 60).team(GREEN));
			for (int i = 0; i < 4; i++) mobs.add(f.mob(EntityTypes.VILLAGER, -4 + i * 2.7, 0, 13 + i % 2, NORTH));
		}
		if (t == 6 || t == 26) {
			BlockState bell = f.level.getBlockState(f.pos(0, 6, -7));
			if (bell.getBlock() instanceof BellBlock block) block.attemptToRing(f.level, f.pos(0, 6, -7), Direction.NORTH);
			f.sound(0, 6, -5, "lockout:market.bell", 1.4, 1);
		}
		a(0).cheer(40);
		a(1).look(0, 4, 8);
		a(2).look(0, 4, 8);
		if (t % 16 == 5) {
			a(1).swing();
			a(2).swing();
		}
		if (t > 40 && t % 4 == 0) f.particles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, Film.stack("gold_nugget").getItem()), 0, 5, 8, 14, 0.8, 0.15);
		fireworks(46, 11, 0, 2, 18);
	}

	// ------------------------------------------------------------------ Force

	private void starters(double z) {
		for (int i = 0; i < 4; i++) join(-3.3 + i * 2.2, z, NORTH).team(TEAMS[i]);
	}

	private void quest(int at, String item, double x, double y, double z) {
		if (t != at) return;
		things.forEach(Entity::discard);
		things.clear();
		thing(f.item(item, x, y, z, 3.4));
		f.particles(ParticleTypes.FIREWORK, x, y, z, 60, 0.6, 0.2);
		f.sound(x, y - 3, z + 5, "lockout:play.lead", 1.2, 1);
	}

	private void forceQuest() {
		if (t == 0) {
			f.time(1800);
			f.mow(-5, 7, 5, 11);
			starters(12);
		}
		quest(68, "diamond", 0, 5.4, 2);
		for (int i = 0; i < 4; i++) {
			if (t < 60) {
				a(i).yaw = NORTH + (float) Math.sin(t * 0.13 + i) * 22;
			} else {
				a(i).look(0, 5.4, 2);
				a(i).jump(84 + i * 5, 11, 1.1);
			}
		}
		if (t > 68) spin(things.getFirst(), 4);
	}

	private void forceRace() {
		if (t == 0) {
			f.time(2600);
			starters(7);
			for (int[] ore : new int[][]{{0, 1}, {1, 2}, {-1, 1}}) f.blocks.set(ore[0], ore[1], -30, "diamond_ore");
		}
		if (t < 52) {
			for (int i = 0; i < 4; i++) {
				a(i).run(0, 51, -3.3 + i * 2.2, -8 - (i == 1 ? 2.5 : i * 0.4));
				a(i).jump(10 + i * 4, 11, 1.2);
				a(i).jump(30 + i * 3, 11, 1.2);
			}
		}
		Actor first = a(1);
		if (t == 51) {
			first.x = 0;
			first.z = -28;
			first.hold("iron_pickaxe");
		}
		if (t > 51 && t < 88) {
			first.look(0, 1.4, -30);
			first.work(52, 84);
		}
		f.mine(56, 82, 0, 1, -30, "diamond");
		if (t == 88) {
			first.yaw = SOUTH;
			first.pitch = 0;
			first.hold("diamond");
			first.swing();
			f.particles(ParticleTypes.TOTEM_OF_UNDYING, 0, 1.4, -28, 60, 0.4, 0.4);
			f.sound(0, 1, -26, "entity.player.levelup", 1.2, 1.1);
		}
		if (t == 90) thing(f.text("+1", 1.1, 1.4, -27.6, 2.4, GOLD));
		if (t > 90 && t < 121) rise(0);
		first.jump(92, 10, 0.6);
		first.jump(104, 10, 0.6);
		for (int i = 0; i < 4; i++) {
			if (i == 1) continue;
			if (t == 119) {
				a(i).x = -2.4 + i * 1.7;
				a(i).z = -2;
			}
			if (t > 119) a(i).look(0, 5, -8);
		}
		quest(124, "red_bed", 0, 5.2, -8);
	}

	private void forceKinds() {
		if (t == 0) {
			f.time(8000);
			f.blocks.set(-12, 0, 8, "crafting_table");
			f.mow(-2, 6, 2, 11);
			f.blocks.box(-1, -3, 7, 1, -3, 9, "stone");
			f.blocks.box(-1, -2, 7, 1, -1, 9, "lava");
			join(-12, 9.6, NORTH).team(RED);
			join(12, 5.6, SOUTH).team(BLUE).hold("diamond_sword");
			join(0, 0, SOUTH).team(GREEN).hold("cobblestone");
			join(0, 4.6, SOUTH).team(YELLOW);
			mobs.add(f.mob(EntityTypes.SKELETON, 12, 0, 10, NORTH));
			mobs.getFirst().setItemSlot(EquipmentSlot.MAINHAND, Film.stack("bow"));
		}
		a(0).look(-12, 0.9, 8);
		a(0).work(0, 20);
		if (t == 22) {
			thing(f.item("diamond_pickaxe", -12, 1.8, 8, 0.9));
			f.particles(ParticleTypes.HAPPY_VILLAGER, -12, 1.6, 8, 20, 0.4, 0.1);
			f.sound(-12, 1, 8, "block.smithing_table.use", 1.2, 1);
		}
		if (t > 22 && t < 40) spin(things.getFirst(), 12);
		Mob skeleton = mobs.getFirst();
		if (t >= 40 && t < 52) f.place(skeleton, 12, 0, 10 - (t - 40) * 0.18, NORTH);
		a(1).look(12, 1.5, 9);
		if (t == 53 || t == 65 || t == 75) a(1).swing();
		if (t == 54 || t == 66) f.hit(skeleton, 0, 0.5);
		if (t == 76) f.vanish(skeleton);
		if (t >= 78 && t < 120 && (t - 78) % 3 == 0) {
			int y = (t - 78) / 3;
			f.blocks.set(0, y, 0, "cobblestone");
			f.sound(0, y, 0, "block.stone.place", 1, 0.8);
			a(2).swing();
			a(2).y = y + 1;
		}
		a(2).pitch = 70;
		a(3).look(0, -0.5, 8);
		if (t == 124 || t == 130) a(3).sneak(true);
		if (t == 127 || t == 133) a(3).sneak(false);
		if (t >= 134 && t <= 146) {
			double s = (t - 134) / 12.0;
			a(3).z = 4.6 + 3.4 * s;
			a(3).y = 1.6 * 4 * s * (1 - s) - 0.6 * s;
		}
		if (t == 145) {
			a(3).hurt();
			a(3).body.setRemainingFireTicks(100);
			f.sound(0, 0, 8, "entity.generic.burn", 1.5, 1);
			f.particles(ParticleTypes.LAVA, 0, 0, 8, 50, 0.6, 0.2);
		}
		if (t > 146) a(3).y = -0.6 - (t - 146) * 0.07;
	}

	private void forceHarder() {
		f.time(12500 + t * 4);
		if (t == 0) {
			f.mow(-5, 2, 4, 14);
			join(0, -6, SOUTH).team(RED).hold("iron_sword");
			for (int i = 0; i < 6; i++) {
				mobs.add(f.mob(i % 3 == 2 ? EntityTypes.SPIDER : EntityTypes.ZOMBIE, (i % 3 - 1) * 1.7, 0, -9.5 - i / 3 * 1.8 - i % 2, SOUTH));
			}
		}
		Actor hero = a(0);
		hero.run(0, 72, 0, 8);
		hero.jump(24, 11, 1.2);
		hero.jump(50, 11, 1.2);
		if (t <= 72) {
			for (int i = 0; i < 6; i++) f.place(mobs.get(i), (i % 3 - 1) * 1.7, 0, -9.5 - i / 3 * 1.8 - i % 2 + t * 0.185, SOUTH);
			if (t % 22 == 4) f.sound(0, 1, 2, "entity.zombie.ambient", 1.4, 0.9);
		}
		if (t == 73) hero.x = 1;
		if (t > 73) {
			hero.look(0.6, 1.2, 4);
			for (int k = 0; k < 4; k++) {
				int at = 80 + k * 13;
				Mob victim = mobs.get(k);
				if (t == at - 1) hero.swing();
				if (t == at) f.hit(victim, 0, -0.8);
				if (t == at + 5) f.vanish(victim);
			}
			for (int i = 0; i < 6; i++) {
				Mob mob = mobs.get(i);
				if (mob.isRemoved()) continue;
				var p = mob.position().subtract(Landscape.MIDDLE);
				if (p.z < 6) f.place(mob, p.x + (0.8 - p.x) * 0.02, 0, p.z + 0.05, SOUTH);
			}
		}
		int left = 5 - (t - 30) / 20;
		if (t >= 30 && (t - 30) % 20 == 0 && left > 0) {
			things.forEach(Entity::discard);
			things.clear();
			thing(f.text("0:0" + left, hero.x, 2.75, hero.z, 1.8, left < 3 ? BAD : GOLD));
			f.sound(hero.x, 2, hero.z, "block.note_block.hat", 1.4, 1.2);
		}
		if (!things.isEmpty()) f.place(things.getFirst(), hero.x, 2.75, hero.z, 0);
	}

	private void forceWin() {
		if (t == 0) {
			f.time(12300);
			f.mow(-5, 8, 5, 13);
			f.blocks.box(-1, 0, 5, 1, 2, 7, "gold_block");
			f.blocks.box(-4, 0, 5, -2, 1, 7, "iron_block");
			f.blocks.box(2, 0, 5, 4, 0, 7, "copper_block");
			cast.add(f.actor(0, 0, 3, 6, SOUTH).team(RED));
			cast.add(f.actor(1, -3, 2, 6, SOUTH).team(BLUE));
			cast.add(f.actor(2, 3, 1, 6, SOUTH).team(GREEN));
			thing(f.text("7", 0, 1.1, 7.7, 4, GOLD));
			thing(f.text("5", -3, 0.6, 7.7, 3, 0xF4EFE3));
			thing(f.text("4", 3, 0.05, 7.7, 2.4, 0xF4EFE3));
			f.sound(0, 2, 10, "ui.toast.challenge_complete", 1.2, 1);
		}
		a(0).cheer(4);
		if (t % 18 == 6) a(1).swing();
		if (t % 18 == 12) a(2).swing();
		a(1).look(0, 4.5, 7);
		a(2).look(0, 4.5, 7);
		fireworks(20, 10, 0, -4, 20);
	}
}
