package dev.lockout.manhunt;

import dev.lockout.Lockout;
import dev.lockout.core.GameState;
import dev.lockout.events.Faces;
import dev.lockout.events.Human;
import dev.lockout.game.Match;
import dev.lockout.game.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Two armies of bots, from one against one up to five hundred against five hundred. First they take the place apart and
 * arm themselves, then the truce ends, and whoever has somebody left standing has won.
 */
public final class War extends ShowMode {
	/** What an army has agreed on. */
	enum Tactic {
		/** Quick, before the others are dressed. */
		STORM(0.7),
		/** Stays at home until the others come. */
		WALL(1.2),
		/** From two sides at once, half of them below. */
		PINCER(1),
		/** Better equipment first, and then all of them. */
		HOARD(1.8),
		/** Whoever holds the treasury in the middle holds the mace. */
		VAULT(1);

		final String id = name().toLowerCase(java.util.Locale.ROOT);
		/** How much longer than usual they dig. */
		final double greed;

		Tactic(double greed) {
			this.greed = greed;
		}
	}

	private record Trap(int team, Troop by) {
	}

	private record Puddle(BlockPos pos, BlockState was, int until) {
	}

	private static final int CELL = 8;
	private final List<Troop> all = new ArrayList<>();
	private final Map<Entity, Troop> bodies = new IdentityHashMap<>();
	private final Tactic[] tactics = new Tactic[2];
	private final Map<String, ResolvableProfile> faces = new HashMap<>();
	private final Map<Field.Good, Set<BlockPos>> claimed = new HashMap<>();
	private final Map<BlockPos, Trap> traps = new HashMap<>();
	private final List<Puddle> puddles = new ArrayList<>();
	private final ArrayDeque<Arrow> arrows = new ArrayDeque<>();
	private final Map<Integer, List<Troop>> grid = new HashMap<>();
	private Field field;
	private int prep, heads, spawned, switched, cost, fallen;
	private boolean told;
	private final int[] sizes = new int[2];
	private ArmorTrim[] trims;

	public War(Match match) {
		super(match);
	}

	Field field() {
		return field;
	}

	// ------------------------------------------------------------------ the place

	@Override
	public boolean ownsPlace() {
		return true;
	}

	@Override
	public void prepare(long seed, int round) {
		if (field != null) return;
		String map = match.settings.get("bt_map");
		if (map.equals("random")) map = List.of("ant", "ant", "island", "canyon", "sky", "colosseum").get(random.nextInt(6));
		for (int i = 0; i < 2; i++) {
			String side = i == 0 ? "bt_r_" : "bt_b_";
			bots[i] = sizes[i] = match.settings.getInt(side + "size");
			for (int k = 1; k <= 3; k++) if (!match.settings.get(side + "beast" + k).equals("none")) sizes[i] += match.settings.getInt(side + "count" + k);
		}
		field = new Field(match.server.getLevel(Lockout.STAGE), match.server.overworld(), map, seed, sizes[0] + sizes[1], match.settings.getInt("bt_distance"), map.equals("world") ? land(round) : BlockPos.ZERO,
				match.settings.get("bt_look"), match.settings.getInt("bt_extent") / 100.0, match.settings.get("bt_rich"));
		for (int i = 0; i < 2; i++) {
			String wish = match.settings.get(i == 0 ? "bt_r_tactic" : "bt_b_tactic");
			tactics[i] = wish.equals("random") ? Tactic.values()[random.nextInt(Tactic.values().length)] : Tactic.valueOf(wish.toUpperCase(java.util.Locale.ROOT));
		}
	}

	/** Dry land, and every time somewhere else. */
	private BlockPos land(int round) {
		ServerLevel w = match.server.overworld();
		var biomes = w.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(w.getChunkSource().randomState());
		BlockPos o = new BlockPos(3000 + round * 700, 64, -2500 - random.nextInt(3000));
		String wish = match.settings.get("bt_biome");
		if (!wish.equals("random")) {
			// First with big steps to where that kind of land is.
			BlockPos p = o;
			search:
			for (int ring = 0; ring < 60; ring++) for (int k = 0; k < Math.max(1, ring * 6); k++) {
				double turn = k * Math.PI * 2 / Math.max(1, ring * 6);
				p = o.offset((int) (Math.cos(turn) * ring * 128), 0, (int) (Math.sin(turn) * ring * 128));
				int hits = 0;
				for (int dx = -40; dx <= 40; dx += 40) for (int dz = -40; dz <= 40; dz += 40) if (suits(biomes.getNoiseBiome(p.getX() + dx >> 2, 18, p.getZ() + dz >> 2), wish)) hits++;
				if (hits < 9) continue;
				return p;
			}
		}
		for (int t = 0; t < 120; t++, o = o.offset(56, 0, 24)) {
			boolean wet = false;
			for (int dx = -48; dx <= 48; dx += 48) for (int dz = -48; dz <= 48; dz += 48) {
				var b = biomes.getNoiseBiome(o.getX() + dx >> 2, 16, o.getZ() + dz >> 2);
				wet |= b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_BEACH);
			}
			if (!wet) break;
		}
		return o;
	}

	private static boolean suits(Holder<net.minecraft.world.level.biome.Biome> b, String wish) {
		String id = b.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
		return switch (wish) {
			case "plains" -> id.endsWith("plains") && !id.startsWith("snowy") || id.equals("meadow");
			case "forest" -> id.endsWith("forest") || id.equals("cherry_grove");
			case "taiga" -> id.endsWith("taiga");
			case "snowy" -> id.startsWith("snowy") || id.startsWith("frozen") && !id.contains("ocean") && !id.contains("river") || id.equals("ice_spikes");
			case "mountain" -> id.endsWith("peaks") || id.startsWith("windswept") || id.equals("grove") || id.endsWith("slopes");
			default -> id.contains(wish);
		};
	}

	@Override
	public boolean placeReady() {
		return field != null && field.work(14_000_000) && loaded();
	}

	private boolean loaded() {
		hold();
		return field.level.isPositionEntityTicking(field.mid) && field.level.isPositionEntityTicking(BlockPos.containing(field.home(0))) && field.level.isPositionEntityTicking(BlockPos.containing(field.home(1)));
	}

	/** Nobody has to stand next to them for them to fight. */
	private void hold() {
		field.level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(field.mid), field.reach / 16 + 3);
	}

	@Override
	public void begin() {
		prep = match.settings.getInt("bt_prep") * 20;
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	@Override
	public void setUp() {
		var registry = match.server.registryAccess();
		var patterns = registry.lookupOrThrow(Registries.TRIM_PATTERN);
		var materials = registry.lookupOrThrow(Registries.TRIM_MATERIAL);
		trims = new ArmorTrim[2];
		for (int i = 0; i < 2; i++) trims[i] = new ArmorTrim(materials.getOrThrow(ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.withDefaultNamespace(i == 0 ? "redstone" : "lapis"))), patterns.getOrThrow(ResourceKey.create(Registries.TRIM_PATTERN, Identifier.withDefaultNamespace(i == 0 ? "sentry" : "coast"))));
		GameRules rules = match.server.getGameRules();
		breaks = match.settings.on("bt_break");
		loot = match.settings.on("bt_loot");
		healing = switch (match.settings.get("bt_regen")) {
			case "off" -> 0;
			case "fast" -> 15;
			default -> 60;
		};
		back = match.settings.getInt("bt_respawn") * 20;
		weird = match.settings.get("bt_events").equals("off") ? 0 : match.settings.getInt("bt_events") * 20;
		rules.set(GameRules.MOB_GRIEFING, breaks, match.server);
		if (field.map.equals("world")) {
			String sky = match.settings.get("bt_weather");
			match.server.setWeatherParameters(sky.equals("clear") ? 24000 : 0, sky.equals("clear") ? 0 : 24000, !sky.equals("clear"), sky.equals("thunder"));
			match.clock(switch (match.settings.get("bt_time")) {
				case "noon" -> 6000;
				case "sunset" -> 12200;
				case "night" -> 14000;
				default -> 1000;
			});
		}
		rules.set(GameRules.TNT_EXPLODES, true, match.server);
		rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, match.server);
		for (int team = 0; team < 2; team++) {
			String side = team == 0 ? "bt_r_" : "bt_b_", level = match.settings.get(side + "level"), kind = match.settings.get(side + "kind");
			fond[team] = match.settings.get(side + "weapon").equals("standard") ? null : item(match.settings.get(side + "weapon"));
			power[team] = match.settings.getInt(side + "power") / 100F;
			int lives = match.settings.getInt(side + "lives") - 1, number = 0;
			// The creatures stand in front, that is what they are for.
			for (int k = 1; k <= 3; k++) {
				String beast = match.settings.get(side + "beast" + k);
				if (!beast.equals("none")) for (int i = match.settings.getInt(side + "count" + k); i > 0; i--) all.add(new Beast(this, all.size(), team, number++, beast));
			}
			List<Role> roles = kind.equals("mixed") ? Role.army(bots[team], random) : java.util.Collections.nCopies(bots[team], Role.of(kind));
			for (int i = 0; i < bots[team]; i++) {
				int skill = level.equals("mixed") ? random.nextInt(4) : List.of("easy", "normal", "hard", "brutal").indexOf(level);
				all.add(new Troop(this, all.size(), team, number++, roles.get(i), skill));
			}
			for (Troop t : all) if (t.team == team) {
				t.lives = lives;
				equip(t);
			}
		}
	}

	private static net.minecraft.world.item.Item item(String id) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
	}

	/** Fills his pockets with what his army starts with. */
	void equip(Troop t) {
		if (t instanceof Beast) return;
		String side = t.team == 0 ? "bt_r_" : "bt_b_";
		var set = match.settings;
		List<ItemStack> list = kit(set.get(side + "gear"));
		if (fond[t.team] != null) {
			list.removeIf(s -> s.is(net.minecraft.tags.ItemTags.SWORDS) || s.is(Items.MACE));
			list.add(new ItemStack(fond[t.team]));
		}
		String armor = set.get(side + "armor"), off = set.get(side + "off");
		if (!armor.equals("standard")) {
			list.removeIf(s -> Agent.ARMOR.stream().anyMatch(slot -> Pack.armor(s, slot) > 0));
			if (!armor.equals("none")) for (String part : List.of("helmet", "chestplate", "leggings", "boots")) list.add(new ItemStack(item(armor + "_" + part)));
		}
		if (!off.equals("standard")) {
			list.removeIf(s -> s.is(Items.SHIELD) || off.equals("none") && s.is(Items.TOTEM_OF_UNDYING));
			if (off.equals("shield")) list.add(new ItemStack(Items.SHIELD));
			if (off.equals("totem")) list.add(new ItemStack(Items.TOTEM_OF_UNDYING));
		}
		int wind = set.getInt(side + "wind");
		// A mace without a way up is only a heavy stick.
		if (wind == 0 && fond[t.team] == Items.MACE) wind = 16;
		add(list, Items.WIND_CHARGE, wind);
		add(list, Items.GOLDEN_APPLE, set.getInt(side + "gapple"));
		add(list, Items.ENCHANTED_GOLDEN_APPLE, set.getInt(side + "napple"));
		add(list, Items.TOTEM_OF_UNDYING, set.getInt(side + "totem"));
		add(list, Items.ENDER_PEARL, set.getInt(side + "pearl"));
		add(list, Items.TNT, set.getInt(side + "tnt"));
		if (set.getInt(side + "tnt") > 0) add(list, Items.FLINT_AND_STEEL, 1);
		add(list, Items.COOKED_BEEF, set.getInt(side + "food"));
		add(list, Items.COBBLESTONE, set.getInt(side + "blocks"));
		add(list, Items.LAVA_BUCKET, set.getInt(side + "lava"));
		if (set.getInt(side + "arrows") > 0) {
			if (list.stream().noneMatch(s -> s.is(Items.BOW))) add(list, Items.BOW, 1);
			add(list, Items.ARROW, set.getInt(side + "arrows"));
		}
		set.bag().forEach((what, n) -> {
			if (what.charAt(0) == (t.team == 0 ? 'r' : 'b')) add(list, item(what.substring(2)), n);
		});
		String spells = set.get(side + "spells");
		if (!spells.equals("none")) for (ItemStack s : list) enchant(s, spells.equals("most"));
		for (ItemStack s : list) t.pack.add(s);
	}

	private static void add(List<ItemStack> list, net.minecraft.world.item.Item what, int n) {
		int most = new ItemStack(what).getMaxStackSize();
		for (; n > 0; n -= most) list.add(new ItemStack(what, Math.min(n, most)));
	}

	private void enchant(ItemStack s, boolean most) {
		var book = match.server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		if (s.is(net.minecraft.tags.ItemTags.SWORDS) || s.is(net.minecraft.tags.ItemTags.AXES)) s.enchant(book.getOrThrow(Enchantments.SHARPNESS), most ? 5 : 2);
		if (s.is(net.minecraft.tags.ItemTags.SWORDS) && most) s.enchant(book.getOrThrow(Enchantments.FIRE_ASPECT), 2);
		if (s.is(Items.MACE)) {
			s.enchant(book.getOrThrow(Enchantments.DENSITY), most ? 5 : 2);
			if (most) s.enchant(book.getOrThrow(Enchantments.WIND_BURST), 1);
		}
		if (s.is(Items.BOW)) s.enchant(book.getOrThrow(Enchantments.POWER), most ? 5 : 2);
		if (s.is(Items.TRIDENT)) s.enchant(book.getOrThrow(Enchantments.IMPALING), most ? 5 : 2);
		if (Agent.ARMOR.stream().anyMatch(slot -> Pack.armor(s, slot) > 0)) s.enchant(book.getOrThrow(Enchantments.PROTECTION), most ? 4 : 2);
		if (s.is(net.minecraft.tags.ItemTags.FOOT_ARMOR)) s.enchant(book.getOrThrow(Enchantments.FEATHER_FALLING), most ? 4 : 2);
		if (s.isDamageableItem()) s.enchant(book.getOrThrow(Enchantments.UNBREAKING), most ? 3 : 1);
	}

	/** Puts somebody at his place, for the first time or once more. */
	void join(Troop t) {
		t.enter(field.spawn(t.team, t.number, sizes[t.team]), all.size() <= 24);
		bodies.put(t.body, t);
		match.server.getScoreboard().addPlayerToTeam(t.body.getScoreboardName(), side(t.team));
		String side = t.team == 0 ? "bt_r_" : "bt_b_", glow = match.settings.get("bt_glow");
		scale(t, Attributes.MAX_HEALTH, match.settings.getInt(side + "life"));
		scale(t, Attributes.MOVEMENT_SPEED, match.settings.getInt(side + "speed"));
		scale(t, Attributes.FLYING_SPEED, match.settings.getInt(side + "speed"));
		scale(t, Attributes.GRAVITY, match.settings.getInt("bt_gravity"));
		int size = match.settings.getInt(side + "scale");
		// Behind glass nobody can get any wider.
		scale(t, Attributes.SCALE, field.flat ? Math.min(size, t instanceof Beast ? 100 : 145) : size);
		if (size > 100) t.body.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(0.6 * size / 100);
		t.body.setHealth(t.body.getMaxHealth());
		if (glow.equals("all") || glow.equals("beasts") && t instanceof Beast) t.body.setGlowingTag(true);
	}

	private static void scale(Troop t, Holder<net.minecraft.world.entity.ai.attributes.Attribute> what, int percent) {
		var a = t.body.getAttribute(what);
		if (a != null && percent != 100) a.setBaseValue(a.getBaseValue() * percent / 100);
	}

	private final net.minecraft.world.item.Item[] fond = new net.minecraft.world.item.Item[2];
	private final float[] power = {1, 1};
	private final int[] bots = new int[2];
	private boolean breaks = true, loot = true;
	private int healing = 60, back, weird;

	/** The weapon everybody in that army was given, and no other will do. */
	net.minecraft.world.item.Item fond(int team) {
		return fond[team];
	}

	boolean breaks() {
		return breaks;
	}

	boolean loot() {
		return loot;
	}

	/** Ticks for half a heart, 0 for never. */
	int healing() {
		return healing;
	}

	int back() {
		return back;
	}

	/** Somebody for a creature that sees nobody. */
	Troop prey(Troop t) {
		Troop best = null;
		double least = 1e9;
		for (int i = 0; i < 24; i++) {
			Troop o = all.get((t.id * 31 + i * 17 + match.runningTicks() / 200) % all.size());
			if (o.team == t.team || !o.alive()) continue;
			double d = o.pos.distanceTo(t.pos);
			if (d >= least) continue;
			least = d;
			best = o;
		}
		if (best == null) for (Troop o : all) if (o.team != t.team && o.alive()) return o;
		return best;
	}

	/** What everybody has with him from the start. */
	static List<ItemStack> kit(String gear) {
		List<ItemStack> list = new ArrayList<>();
		switch (gear) {
			case "stone" -> list.addAll(List.of(new ItemStack(Items.STONE_SWORD), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE), new ItemStack(Items.COBBLESTONE, 32), new ItemStack(Items.BREAD, 4), new ItemStack(Items.OAK_LOG, 4)));
			case "iron" -> list.addAll(List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_AXE), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_BOOTS),
					new ItemStack(Items.SHIELD), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 8), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.OAK_LOG, 4)));
			case "diamond" -> list.addAll(List.of(new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.DIAMOND_AXE), new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_BOOTS),
					new ItemStack(Items.SHIELD), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 12), new ItemStack(Items.GOLDEN_APPLE, 3), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.ENDER_PEARL, 2), new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 32)));
			case "op" -> list.addAll(List.of(new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.NETHERITE_PICKAXE), new ItemStack(Items.NETHERITE_AXE), new ItemStack(Items.NETHERITE_CHESTPLATE), new ItemStack(Items.NETHERITE_LEGGINGS), new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.NETHERITE_BOOTS),
					new ItemStack(Items.MACE), new ItemStack(Items.WIND_CHARGE, 32), new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.SHIELD), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 16), new ItemStack(Items.GOLDEN_APPLE, 8), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.ENDER_PEARL, 8), new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 64)));
			default -> {
			}
		}
		return list;
	}

	@Override
	public void arrive(ServerPlayer player, PlayerData data) {
		Vec3 at = field.view();
		player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
		player.teleportTo(field.level, at.x, at.y, at.z, Set.of(), 180, field.flat ? 6 : 32, true);
	}

	@Override
	public void enter(GameState state) {
		// Whoever has fallen down while everybody was waiting gets his seat back.
		if (state == GameState.COUNTDOWN || state == GameState.RUNNING) for (ServerPlayer p : match.online()) arrive(p, match.data(p));
		if (state == GameState.RUNNING) {
			for (Troop t : all) if (t.body == null) join(t);
			spawned = all.size();
			news("clock", prep > 0 ? "lockout.show.news.prep" : "lockout.show.news.go", prep / 20);
			for (int i = 0; i < 2; i++) if (bots[i] > 0) news(i == 0 ? "redstone" : "lapis_lazuli", "lockout.show.news.tactic", side(i).getDisplayName(), Component.translatable("lockout.show.plan." + tactics[i].id));
		}
	}

	private PlayerTeam side(int team) {
		var board = match.server.getScoreboard();
		String id = team == 0 ? "lockout_red" : "lockout_blue";
		PlayerTeam t = board.getPlayerTeam(id);
		if (t == null) {
			t = board.addPlayerTeam(id);
			t.setDisplayName(Component.translatable("lockout.show.team." + team).withColor(team == 0 ? 0xFF6A5C : 0x6AB4FF));
			t.setColor(java.util.Optional.of(team == 0 ? net.minecraft.world.scores.TeamColor.RED : net.minecraft.world.scores.TeamColor.BLUE));
		}
		return t;
	}

	@Override
	public int roundTicks() {
		String limit = match.settings.get("bt_limit");
		return limit.equals("off") ? -1 : Integer.parseInt(limit) * 1200 + prep;
	}

	// ------------------------------------------------------------------ one tick

	int time() {
		return match.runningTicks() - prep - stopped;
	}

	/** The truce is over. */
	boolean open() {
		return time() >= 0 && curtain < 0 && !fate.truce();
	}

	@Override
	void play() {
		if (match.runningTicks() % 20 == 0) hold();
		if (curtain >= 0 && curtain > 200) return;
		if (time() == 0 || !told && time() > 0) {
			told = true;
			news("iron_sword", "lockout.show.news.go");
			match.sound(net.minecraft.sounds.SoundEvents.RAID_HORN.value(), 1, 1);
			match.effect("show_go", new CompoundTag());
		}
		if (match.runningTicks() % 5 == 0) sweep();
		if (weird > 0 && time() > 0 && curtain < 0 && time() % weird == 0) fate.event(null, Fate.EVENTS.get(random.nextInt(Fate.EVENTS.size())));
		long start = System.nanoTime();
		for (int i = 0; i < all.size(); i++) {
			Troop t = all.get(i);
			try {
				t.tick();
			} catch (RuntimeException e) {
				// One of many stumbles. The others go on.
				Lockout.LOGGER.error("A soldier stumbled", e);
			}
		}
		cost = (int) ((System.nanoTime() - start) / 1000);
		puddles.removeIf(p -> {
			if (match.runningTicks() < p.until) return false;
			field.level.setBlockAndUpdate(p.pos, p.was);
			return true;
		});
		while (!arrows.isEmpty() && (arrows.size() > 300 || !arrows.peekFirst().isAlive() || arrows.peekFirst().tickCount > 100)) arrows.pollFirst().discard();
		if (match.runningTicks() % 20 == 0) decide();
	}

	/** With hundreds of them nobody hears a single pickaxe, and nobody has to be told about it. */
	boolean loud() {
		return all.size() <= 160;
	}

	int cost() {
		return cost;
	}

	private void decide() {
		if (curtain >= 0) return;
		int[] alive = alive();
		if (time() > 0 && time() % 200 == 0) for (int team = 0; team < 2; team++) {
			// Nobody waits behind a wall for somebody who does not come, and nobody storms with nothing left.
			Tactic was = tactics[team];
			if (time() > 20 * 90 + switched && was == Tactic.WALL || time() > 20 * 240 && was == Tactic.HOARD || alive[team] > alive[1 - team] * 2 && was != Tactic.STORM) tactics[team] = Tactic.STORM;
			else if (alive[team] * 2 < alive[1 - team] && was == Tactic.STORM && time() - switched > 20 * 60 && alive[team] > 3) tactics[team] = Tactic.WALL;
			if (tactics[team] == was || bots[team] == 0) continue;
			switched = time();
			news(team == 0 ? "redstone" : "lapis_lazuli", "lockout.show.news.tactic", side(team).getDisplayName(), Component.translatable("lockout.show.plan." + tactics[team].id));
		}
		if (alive[0] > 0 && alive[1] > 0) return;
		over(alive);
	}

	private int[] alive() {
		int[] alive = new int[2];
		for (Troop t : all) if (t.left()) alive[t.team]++;
		return alive;
	}

	private void over(int[] alive) {
		int winner = alive[0] == alive[1] ? -1 : alive[0] > alive[1] ? 0 : 1;
		Troop best = null;
		for (Troop t : all) if (best == null || t.kills * 20 + t.dealt > best.kills * 20 + best.dealt) best = t;
		curtain(winner, best);
	}

	@Override
	public void timeUp(GameState state) {
		if (state.isPlaying() && curtain < 0) over(alive());
	}

	@Override
	public float harm(LivingEntity victim, DamageSource source, float amount) {
		Troop v = bodies.get(victim);
		if (v == null) return amount;
		if (source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD) || source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) return amount;
		if (time() < 0 || curtain >= 0 || v instanceof Beast && source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) return 0;
		Troop by = bodies.get(source.getEntity());
		if (by == null) return amount;
		if (by != v && (by.team == v.team || fate.truce())) return 0;
		amount *= power[by.team];
		if (by instanceof Beast) by.dealt += Math.min(amount, v.body.getHealth());
		return amount;
	}

	// ------------------------------------------------------------------ what soldiers ask

	Tactic tactic(int team) {
		return tactics[team];
	}

	ArmorTrim trim(int team) {
		return trims == null ? null : trims[team];
	}

	ResolvableProfile face(Troop t) {
		return faces.computeIfAbsent(t.face(), Faces::skin);
	}

	boolean held(Troop t) {
		return fate.holds(t);
	}

	private int cell(double x, double z) {
		return ((int) Math.floor(x) >> 3) * 4096 + ((int) Math.floor(z) >> 3);
	}

	private void sweep() {
		grid.values().forEach(List::clear);
		for (Troop t : all) if (t.alive()) grid.computeIfAbsent(cell(t.body.getX(), t.body.getZ()), k -> new ArrayList<>()).add(t);
	}

	/** Everybody around there. */
	List<Troop> around(Vec3 at, double far) {
		List<Troop> list = new ArrayList<>();
		int r = (int) (far / CELL) + 1;
		for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
			List<Troop> in = grid.get(cell(at.x + dx * CELL, at.z + dz * CELL));
			if (in != null) for (Troop t : in) if (t.alive() && t.body.position().distanceTo(at) <= far) list.add(t);
		}
		return list;
	}

	/** The one to go for: near, and rather somebody who is nearly done than somebody who is not. */
	Troop nearest(Troop me, double far) {
		if (far <= 0) return null;
		Troop best = null;
		double least = far;
		Vec3 at = me.body.position();
		int most = (int) (far / CELL) + 1;
		for (int r = 0; r <= most; r++) {
			if (best != null && (r - 1) * CELL > least) break;
			for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
				if (Math.max(Math.abs(dx), Math.abs(dz)) != r || field.flat && dz != 0) continue;
				List<Troop> in = grid.get(cell(at.x + dx * CELL, at.z + dz * CELL));
				if (in == null) continue;
				for (Troop t : in) {
					if (t.team == me.team || !t.alive()) continue;
					double d = t.body.position().distanceTo(at) + (t.health() - 1) * (me.role == Role.NINJA ? 14 : 4) * (me.skill > 1 ? 1 : 0.2) - (t == me.foe ? 3 : 0);
					if (d >= least) continue;
					least = d;
					best = t;
				}
			}
		}
		return best;
	}

	/** Where he goes when nobody is around. */
	Vec3 goal(Troop t) {
		Vec3 home = field.home(t.team);
		int row = t.number % 9 - 4;
		Vec3 post = field.flat ? home.add(t.number % 14 - 7, 0, 0) : home.add(0, 0, row * 2);
		if (!open()) return field.flat ? field.ground((int) (post.x - field.mid.getX()), 0) : field.ground((int) (post.x - field.mid.getX()), (int) (post.z - field.mid.getZ()));
		if (t.role == Role.BLASTER || t.role == Role.WRECKER || tactics[t.team] == Tactic.VAULT) if (time() < 20 * 60 && any(t, Field.Good.CHEST) && t.body.position().distanceTo(Vec3.atCenterOf(field.mid)) > 14) return vault();
		switch (tactics[t.team]) {
			case WALL -> {
				if (t.number % 5 > 0) return field.ground((int) (post.x - field.mid.getX()) + (t.team == 0 ? 5 : -5), (int) (post.z - field.mid.getZ()));
			}
			case PINCER -> {
				if (time() < 20 * 40 && Math.abs(t.body.getX() - field.mid.getX() - 0.5) > 8) {
					if (field.flat) return t.number % 2 == 0 ? new Vec3(field.mid.getX(), field.mid.getY() - 24, field.mid.getZ() + 0.5) : field.ground(0, 0);
					return field.ground(0, (t.number % 2 == 0 ? 1 : -1) * field.reach / 2);
				}
			}
			default -> {
			}
		}
		Troop to = t.foe;
		if (to == null || !to.alive()) {
			double least = 1e9;
			for (int i = 0; i < 14; i++) {
				Troop o = all.get((t.id * 31 + i * 17 + match.runningTicks() / 200) % all.size());
				if (o.team == t.team || !o.alive()) continue;
				double d = o.body.position().distanceTo(t.body.position());
				if (d < least) {
					least = d;
					to = o;
				}
			}
			if (to == null || !to.alive()) for (Troop o : all) if (o.team != t.team && o.alive()) {
				to = o;
				break;
			}
		}
		return to == null || !to.alive() ? post : to.body.position();
	}

	private Vec3 vault() {
		List<BlockPos> table = field.goods.get(Field.Good.TABLE);
		return table.isEmpty() ? field.ground(0, 0) : Vec3.atBottomCenterOf(table.getFirst().above());
	}

	// ------------------------------------------------------------------ what lies in the ground

	private Set<BlockPos> claims(Field.Good good) {
		return claimed.computeIfAbsent(good, k -> new java.util.HashSet<>());
	}

	boolean any(Troop t, Field.Good good) {
		return good == Field.Good.TABLE ? !field.goods.get(good).isEmpty() : field.goods.get(good).size() > claims(good).size();
	}

	/** The next one of these that nobody else is after. */
	BlockPos claim(Troop t, Field.Good good, Vec3 at, double far) {
		List<BlockPos> list = field.goods.get(good);
		Set<BlockPos> taken = claims(good);
		BlockPos best = null;
		double least = far * far;
		int side = t.team == 0 ? -1 : 1;
		for (int i = 0; i < list.size(); i++) {
			BlockPos p = list.get(i);
			double dy = (p.getY() - at.y) * 1.4, d = Mth(p.getX() + 0.5 - at.x) + dy * dy + Mth(p.getZ() + 0.5 - at.z);
			// While the truce lasts everybody stays on his side.
			if (time() < 0 && (p.getX() - field.mid.getX()) * side < -4) continue;
			if (d >= least || taken.contains(p)) continue;
			least = d;
			best = p;
		}
		if (best != null && good != Field.Good.TABLE) taken.add(best);
		return best;
	}

	private static double Mth(double d) {
		return d * d;
	}

	void release(BlockPos p) {
		if (p != null) claimed.values().forEach(s -> s.remove(p));
	}

	/** Gone for good. */
	void taken(BlockPos p) {
		if (p == null) return;
		release(p);
		for (Field.Good g : Field.Good.values()) if (g != Field.Good.TABLE) {
			List<BlockPos> list = field.goods.get(g);
			int i = list.indexOf(p);
			if (i < 0) continue;
			list.set(i, list.getLast());
			list.removeLast();
		}
	}

	@Override
	void bait(BlockPos chest) {
		field.goods.get(Field.Good.CHEST).add(chest);
	}

	// ------------------------------------------------------------------ traps, puddles, arrows

	void trap(BlockPos pos, Troop by) {
		traps.put(pos.immutable(), new Trap(by.team, by));
	}

	boolean trapped(BlockPos pos) {
		return traps.containsKey(pos);
	}

	/** Knows that this is no ground to walk on: his own people told him, or he has seen a few of those. */
	boolean fears(Troop t, BlockPos pos) {
		Trap trap = traps.get(pos);
		return trap != null && (trap.team == t.team || t.skill > 1 && (t.id + pos.hashCode()) % 3 == 0);
	}

	void splash(BlockPos pos, BlockState what, int ticks) {
		BlockState was = field.level.getBlockState(pos);
		if (!was.getFluidState().isEmpty()) return;
		field.level.setBlockAndUpdate(pos, what);
		puddles.add(new Puddle(pos.immutable(), Blocks.AIR.defaultBlockState(), match.runningTicks() + ticks));
	}

	void shot(Arrow arrow) {
		arrows.addLast(arrow);
	}

	// ------------------------------------------------------------------ big heads

	/** Somebody who watches is near enough to notice how he fights, or there are only a few of them anyhow. */
	boolean stage(Troop t) {
		if (all.size() <= 24) return true;
		for (ServerPlayer p : match.online()) if (p.level() == field.level && p.position().distanceTo(t.body.position()) < 34) return true;
		return false;
	}

	int heads() {
		return Math.min(24, Math.max(10, 40 - all.size() / 10)) - heads;
	}

	void head(int n) {
		heads += n;
	}

	Human.Hands hands(Troop t) {
		return new Human.Hands() {
			@Override
			public void put(ServerLevel level, BlockPos pos, BlockState state) {
				level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), 3);
			}

			@Override
			public void take(ServerLevel level, BlockPos pos) {
				BlockState s = level.getBlockState(pos);
				ItemStack tool = t.body.getMainHandItem();
				if (!s.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(s)) Block.getDrops(s, level, pos, level.getBlockEntity(pos), t.body, tool).forEach(t.pack::add);
				level.destroyBlock(pos, false);
				taken(pos);
				t.sort();
			}
		};
	}

	/** What the table gives him. The better he is, the better he knows what to look for. */
	void spell(ItemStack s, int skill, RandomSource random) {
		var all = match.server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		boolean sharp = s.is(net.minecraft.tags.ItemTags.SWORDS) || s.is(net.minecraft.tags.ItemTags.AXES);
		if (s.is(Items.MACE)) s.enchant(all.getOrThrow(random.nextBoolean() ? Enchantments.DENSITY : Enchantments.WIND_BURST), 1 + random.nextInt(2 + skill / 2));
		else {
			Holder<Enchantment> what = all.getOrThrow(sharp ? random.nextInt(4) == 0 ? Enchantments.FIRE_ASPECT : Enchantments.SHARPNESS : Enchantments.PROTECTION);
			s.enchant(what, Math.min(what.value().getMaxLevel(), 1 + random.nextInt(2 + skill)));
		}
	}

	// ------------------------------------------------------------------ the dead

	@Override
	Star owner(Entity e) {
		return bodies.get(e);
	}

	void fallen(Troop t, Troop by, Component how) {
		DamageSource last = t.body.getLastDamageSource();
		Trap trap = null;
		if (last != null && (last.is(net.minecraft.world.damagesource.DamageTypes.STALAGMITE) || last.is(net.minecraft.world.damagesource.DamageTypes.FALL) || last.is(net.minecraft.world.damagesource.DamageTypes.EXPLOSION) || last.is(net.minecraft.world.damagesource.DamageTypes.FREEZE))) {
			for (var e : traps.entrySet()) if (e.getValue().team != t.team && e.getKey().closerThan(t.body.blockPosition(), 7)) trap = e.getValue();
		}
		if (trap != null && by != trap.by) {
			if (by != null) by.kills--;
			by = trap.by;
			by.kills++;
		}
		bodies.remove(t.body);
		fallen++;
		if (all.size() <= 120) t.spill(8);
		else if (by != null && by.alive()) by.inherit(t);
		else t.spill(2);
		fate.fallen(t, by);
		if (trap != null) news("pointed_dripstone", "lockout.show.news.trapped", colored(t), colored(by));
		else if (by != null) news(by.weaponIcon(), "lockout.show.news.killed", colored(by), colored(t));
		else news("bone", how);
	}

	@Override
	String shortName(Star s) {
		return Names.of(s.id());
	}

	// ------------------------------------------------------------------ for the screens

	@Override
	List<Troop> stars() {
		return all;
	}

	@Override
	void tell(CompoundTag tag) {
		tag.putString("kind", "battle");
		tag.putInt("prep", Math.max(0, -time()));
		tag.putString("map", field.map);
		tag.putString("look", field.look());
		tag.putString("plan0", tactics[0].id);
		tag.putString("plan1", tactics[1].id);
		tag.putInt("cost", cost);
	}

	@Override
	void more(CompoundTag tag, Star s) {
		Troop t = (Troop) s;
		tag.putInt("dug", t.dug);
		tag.putInt("dealt", (int) t.dealt);
	}

	@Override
	Vec3 near(Star s, LivingEntity to) {
		return field.flat ? to.position().add(0, 1.6, 7) : super.near(s, to);
	}

	@Override
	float yaw(Star s, LivingEntity to) {
		return field.flat ? 180 : super.yaw(s, to);
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		CompoundTag t = new CompoundTag();
		if (field != null) t.putFloat("built", field.progress());
		tag.put("show", t);
	}

	@Override
	public void end() {
		super.end();
		for (Troop t : all) t.quit();
		all.clear();
		bodies.clear();
		var board = match.server.getScoreboard();
		for (String id : List.of("lockout_red", "lockout_blue")) if (board.getPlayerTeam(id) != null) board.removePlayerTeam(board.getPlayerTeam(id));
		if (field != null && !field.map.equals("world")) {
			field.wipe(null);
			LEFT.add(field);
		}
	}

	/** Old places that still have to be cleared away. */
	private static final List<Field> LEFT = new ArrayList<>();

	/** Called every tick, whether there is a round or not. */
	public static void clean() {
		LEFT.removeIf(f -> f.work(6_000_000));
	}
}
