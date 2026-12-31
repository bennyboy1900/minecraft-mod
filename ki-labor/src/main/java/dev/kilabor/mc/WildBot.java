package dev.kilabor.mc;

import dev.kilabor.lab.Bot;
import dev.kilabor.lab.Brain;
import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.Item;
import dev.kilabor.macro.Lore;
import dev.kilabor.macro.MacroSim;
import dev.kilabor.macro.Milestone;
import dev.kilabor.macro.Quest;
import dev.kilabor.macro.Survivor;
import dev.kilabor.macro.Survivor.Sight;
import dev.kilabor.sim.Act;
import dev.kilabor.sim.Arena;
import dev.kilabor.sim.Body;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Goal;
import dev.kilabor.sim.Grid;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.Senses;
import dev.kilabor.sim.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/**
 * A bot that lives in the real world. Its strategy network decides what it wants, its movement and fighting networks
 * press the keys, and this class carries out what needs a lot of blocks: digging, building and finding things.
 */
final class WildBot {
	private static final int STEPS = 32;
	private static final net.minecraft.sounds.SoundEvent STONE = BuiltInRegistries.SOUND_EVENT.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("block.stone.place"));

	private enum End {RUNNING, DONE, FAILED}

	final WildSession session;
	final int index;
	final Survivor s = new Survivor();
	BotEntity body;
	Linked me;
	private McGrid grid;
	private Arena arena;
	private ServerLevel level;
	private final Goal goal = new Goal();
	private final Goal none = new Goal();
	private final float[] scratch = new float[Senses.SIZE];
	private final int[] act = new int[Act.HEADS.length];

	// The errand it is on.
	Deed deed;
	private int since, count, phase, wait, tries;
	private float worth;
	private BlockPos target;
	private LivingEntity prey;
	private Vec3 wander;
	private float healthBefore;
	private int home;

	// The way it follows.
	private Path path;
	private int at, stuck, replans;
	private Predicate<BlockPos> there;
	private Vec3 heading;
	private BlockPos digging;
	private float dug;
	private boolean fighting;

	private Batch batch;
	private int step, version, started;
	int rest;
	private int tick;
	private BlockPos portal, nether, fortress, stronghold;
	private int hungerTimer;
	/** What it decided on, while {@link #deed} is what really comes of it. */
	private Vec3 course;
	private Deed chosen;
	private Lore.Option idea;
	private boolean clueless;
	/** The ruin it has seen, the portal it is working on, the lava it takes, and what holds the lava until it is hard. */
	private Ring ruin, ring;
	private BlockPos source;
	private boolean carries;
	private final List<BlockPos> mold = new java.util.ArrayList<>();
	private int needBefore;
	/** Ticks in which a rule and not the network moved it. */
	private int helped;
	/** Chests of bastions that are empty by now, and gold that is not yet a whole ingot. */
	private final List<BlockPos> emptied = new java.util.ArrayList<>();
	private int nuggets;
	private int loadBefore, dimBefore, crystalsBefore;

	WildBot(WildSession session, int index) {
		this.session = session;
		this.index = index;
		tick = index * 7;
	}

	private Lore lore() {
		return session.group().lore;
	}

	private float learn(int what) {
		return lore().learn(what, bot().name, session.group().last().number);
	}

	private Bot bot() {
		return session.group().bots[index % session.group().bots.length];
	}

	String doing() {
		if (deed != null && clueless) return "weiß nicht, wie das geht";
		if (idea != null) return "probiert: " + idea.text();
		return deed == null ? "überlegt" : deed.title + (s.dim == Survivor.NETHER ? " (Nether)" : s.dim == Survivor.END ? " (Ende)" : "");
	}

	// ------------------------------------------------------------------ life and death

	void born(ServerLevel level, BlockPos pos) {
		s.reset();
		s.lore = lore();
		s.mode = session.mode;
		s.quest = session.group().config.quest;
		emptied.clear();
		nuggets = 0;
		s.genes = bot().genes;
		s.clock = (int) (level.getOverworldClockTime() % 24000);
		started = session.time;
		portal = nether = fortress = stronghold = null;
		ruin = ring = null;
		enter(level, Vec3.atBottomCenterOf(pos));
		sense();
		deed = null;
	}

	/** Gets a body in this world. Going through a portal means getting a new one. */
	private void enter(ServerLevel to, Vec3 pos) {
		float health = body == null || body.isDeadOrDying() ? 20 : body.getHealth();
		if (body != null) body.discard();
		level = to;
		body = new BotEntity(level, bot().name, session.group().config.color, index);
		body.show(pos, 0);
		body.setHealth(health);
		body.addTag(Live.TAG);
		level.addFreshEntity(body);
		grid = new McGrid(level, BlockPos.ZERO, Blocks.COBBLESTONE.defaultBlockState());
		arena = new Arena(grid, session.rng);
		arena.watcher = new Arena.Watcher() {
			@Override
			public void shot(dev.kilabor.sim.Arrow a) {
				a.gone = true;
				shoot(new Vec3(a.vx, a.vy, a.vz));
			}
		};
		me = new Linked(body, true);
		me.team = 0;
		me.genes = bot().genes;
		me.pace = session.group().config.pace;
		me.place(pos.x, pos.y, pos.z, 0);
		arena.fighters.add(me);
		path = null;
		dress();
	}

	private void shoot(Vec3 v) {
		var e = EntityTypes.ARROW.create(level, EntitySpawnReason.EVENT);
		if (e == null) return;
		e.setOwner(body);
		e.setPos(body.getX(), body.getEyeY() - 0.1, body.getZ());
		e.shoot(v.x, v.y, v.z, (float) v.length(), 0);
		level.addFreshEntity(e);
		s.inv[Item.ARROW.ordinal()] = Math.max(0, s.inv[Item.ARROW.ordinal()] - 1);
	}

	void close() {
		if (body != null) body.discard();
	}

	private Kit kit() {
		return new Kit(s.sword(), 0, s.has(Item.BOW) > 0 && s.has(Item.ARROW) > 0, s.has(Item.ARROW), s.has(Item.SHIELD) > 0, s.has(Item.NETHERITE_ARMOR) >= 2 ? 5 : s.has(Item.DIAMOND_ARMOR) >= 2 ? 4 : s.has(Item.ARMOR) >= 2 ? 3 : 0, Math.min(64, s.has(Item.COBBLE)), s.has(Item.WATER) > 0, 0);
	}

	private void dress() {
		me.arm(kit());
		body.wear(me.kit);
	}

	// ------------------------------------------------------------------ every tick

	void tick() {
		tick++;
		if (rest > 0) {
			if (--rest == 0) session.rebirth(this);
			return;
		}
		level.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL, body.chunkPosition(), 3);
		if (!level.hasChunk(body.chunkPosition().x(), body.chunkPosition().z())) return;
		grid.fresh();
		me.pull();
		s.health = me.health;
		s.time = session.time - started;
		if (me.dead || body.isRemoved()) {
			die();
			return;
		}
		s.clock = (int) (level.getOverworldClockTime() % 24000);
		live();
		if (tick % 5 == 0) pick();
		if (deed == null) decide();
		since++;
		End end = End.RUNNING;
		me.forward = me.strafe = 0;
		me.hand = 0;
		me.turnYaw = me.turnPitch = 0;
		body.busy = false;
		if (deed != null) end = run();
		if (me.dead) return;
		if (s.dim == Survivor.OVERWORLD && level.dimension() != Level.OVERWORLD) s.dim = level.dimension() == Level.NETHER ? Survivor.NETHER : Survivor.END;
		me.turn(me.turnYaw, me.turnPitch);
		me.hands(arena);
		me.habits();
		me.physics(grid);
		if (me.landed > 3) me.lose(arena, null, (float) Math.ceil(me.landed - 3));
		if (me.lava && tick % 10 == 0) {
			me.lose(arena, null, 4);
			body.igniteForSeconds(5);
		}
		if (me.y < level.getMinY() - 20) me.lose(arena, null, 1000);
		body.follow(me, 0, 0, 0);
		if (digging == null) body.hold(me);
		if (end != End.RUNNING) finish(end == End.DONE);
		else if (since > limit()) finish(worth > 0);
	}

	private int limit() {
		return switch (deed) {
			case FIND_STRONGHOLD, FIND_FORTRESS -> 12000;
			case DIAMOND_ORE, IRON_ORE, COAL_ORE, OBSIDIAN_BLOCK, HIT_DRAGON -> 4800;
			case SHELTER -> 6000;
			case CAST, REPAIR, FIND_BASTION, LOOT_BASTION, DEBRIS, BLAST_DEBRIS -> 12000;
			case GOLD_ORE -> 4800;
			default -> 2400;
		};
	}

	/** Hunger and healing like a player. */
	private void live() {
		if (++hungerTimer >= 75) {
			hungerTimer = 0;
			s.food = Math.max(0, s.food - 0.05F);
			if (s.food >= 17 && me.health < me.maxHealth) body.heal(1);
			else if (s.food <= 0 && me.health > 1) body.hurtServer(level, level.damageSources().starve(), 1);
		}
	}

	private void die() {
		if (batch != null && step > 0) {
			batch.reward[step - 1] -= session.mode == MacroSim.SURVIVE ? 2 : 1;
			batch.done[step - 1] = 1;
		}
		s.dead = true;
		over(false);
	}

	private void over(boolean success) {
		send();
		s.time = session.time - started;
		session.over(this, success);
		body.discard();
		rest = 60;
	}

	/** Items that lie around end up in the pockets. */
	private void pick() {
		for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, body.getBoundingBox().inflate(2, 1, 2))) if (e.isAlive()) {
			float w = loot(e.getItem());
			if (w >= 0) {
				worth += w;
				body.take(e, e.getItem().getCount());
				e.discard();
			}
		}
	}

	/** @return worth, or -1 if it is of no use */
	private float loot(ItemStack st) {
		Item i;
		if (st.is(ItemTags.LOGS)) i = Item.LOG;
		else if (st.is(ItemTags.PLANKS)) i = Item.PLANK;
		else if (st.is(ItemTags.STONE_CRAFTING_MATERIALS)) i = Item.COBBLE;
		else if (st.is(Items.COAL)) i = Item.COAL;
		else if (st.is(Items.RAW_IRON)) i = Item.RAW_IRON;
		else if (st.is(Items.DIAMOND)) i = Item.DIAMOND;
		else if (st.is(Items.FLINT)) i = Item.FLINT;
		else if (st.is(Items.OBSIDIAN)) i = Item.OBSIDIAN;
		else if (st.is(Items.FLINT_AND_STEEL) || st.is(Items.FIRE_CHARGE)) i = Item.LIGHTER;
		else if (st.is(Items.IRON_INGOT)) i = Item.IRON;
		else if (st.is(Items.STRING)) i = Item.STRING;
		else if (st.is(Items.FEATHER)) i = Item.FEATHER;
		else if (st.is(Items.ARROW)) i = Item.ARROW;
		else if (st.is(Items.BLAZE_ROD)) i = Item.ROD;
		else if (st.is(Items.ENDER_PEARL)) i = Item.PEARL;
		else if (st.is(Items.BEEF) || st.is(Items.PORKCHOP) || st.is(Items.MUTTON) || st.is(Items.CHICKEN) || st.is(Items.RABBIT)) i = Item.RAW_MEAT;
		else i = rare(st);
		if (st.is(Items.GOLD_NUGGET) && s.quest != Quest.SPEEDRUN) {
			nuggets += st.getCount();
			int whole = nuggets / 9;
			nuggets %= 9;
			return s.gain(Item.GOLD, whole);
		}
		if (i == null) return -1;
		return s.gain(i, st.getCount());
	}

	/** What only matters for netherite and for the effects. */
	private Item rare(ItemStack st) {
		if (s.quest == Quest.SPEEDRUN || s.quest == Quest.PVP) return null;
		if (st.is(Items.GOLD_INGOT) || st.is(Items.RAW_GOLD)) return Item.GOLD;
		if (st.is(Items.ANCIENT_DEBRIS)) return Item.DEBRIS;
		if (st.is(Items.NETHERITE_SCRAP)) return Item.SCRAP;
		if (st.is(Items.NETHERITE_INGOT)) return Item.NETHERITE;
		if (st.is(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE)) return Item.TEMPLATE;
		if (st.is(Items.DIAMOND_HELMET) || st.is(Items.DIAMOND_CHESTPLATE) || st.is(Items.DIAMOND_LEGGINGS) || st.is(Items.DIAMOND_BOOTS)) return Item.DIAMOND_ARMOR;
		if (st.is(ItemTags.WOOL)) return Item.WOOL;
		if (st.is(Items.NETHER_WART)) return Item.WART;
		if (st.is(Items.GLOWSTONE_DUST)) return Item.GLOW;
		if (st.is(Items.WITHER_SKELETON_SKULL)) return Item.SKULL;
		if (st.is(Items.GOLDEN_APPLE)) return Item.APPLE;
		return null;
	}

	// ------------------------------------------------------------------ deciding

	private void decide() {
		if (batch == null) {
			batch = new Batch(1, STEPS, MacroSim.OBS, 1);
			step = 0;
			version = session.group().policy[Brain.PLAN.ordinal()].updates;
		}
		sense();
		int k = step;
		s.observe(batch.x, k * batch.obs);
		Net net = session.group().live[Brain.PLAN.ordinal()];
		batch.logp[k] = Policy.sample(MacroSim.HEADS, net.forward(batch.x, k * batch.obs, session.planPass), session.rng, false, batch.act, k);
		Deed urge = lore().urge(s, session.rng);
		if (urge != null) batch.act[k] = urge.ordinal();
		batch.use[k] = urge == null;
		batch.gamma[k] = 0.997F;
		deed = chosen = Deed.values()[batch.act[k]];
		idea = null;
		clueless = !lore().knows(deed);
		loadBefore = s.load();
		dimBefore = s.dim;
		crystalsBefore = s.crystals;
		needBefore = s.ruinNeed;
		source = null;
		carries = false;
		mold.clear();
		since = count = phase = tries = replans = 0;
		wait = 0;
		worth = 0;
		target = null;
		prey = null;
		wander = null;
		path = null;
		digging = null;
		healthBefore = me.health;
		s.steps++;
	}

	private void finish(boolean ok) {
		float r = -0.003F + worth - Math.max(0, healthBefore - me.health) * 0.015F;
		if (!ok) r -= 0.02F;
		if (ok && idea != null && idea.hidden() >= 0 && proof()) r += learn(idea.hidden());
		if (s.fortress) r += learn(Deed.FIND_FORTRESS.ordinal());
		if (s.bastion) r += learn(Deed.FIND_BASTION.ordinal());
		idea = null;
		dress();
		r += s.check() * (session.mode == MacroSim.SURVIVE ? 0.4F : session.mode == MacroSim.RESOURCE ? 0.3F : 1);
		if (session.mode == MacroSim.SURVIVE) r += 0.01F;
		session.count(chosen, ok);
		s.fails = ok ? 0 : s.fails + 1;
		s.last = chosen.ordinal();
		s.lastFailed = !ok;
		deed = null;
		digging = null;
		fighting = false;
		boolean won = s.won();
		if (won) r += 3;
		batch.reward[step] = r;
		batch.done[step] = (byte) (won ? 1 : 0);
		if (++step >= STEPS) {
			sense();
			s.observe(batch.tail, 0);
			send();
		}
		if (won) over(true);
	}

	private void send() {
		if (batch == null || step == 0) return;
		if (session.group().config.learnLive) {
			session.group().liveSamples += step;
			session.group().inbox.add(new dev.kilabor.lab.Group.Live(Brain.PLAN, batch, version));
			Live.lab().work(session.group());
		}
		batch = null;
		step = 0;
	}

	/** What is around, as far as a few looks can tell. */
	private void sense() {
		s.dim = level.dimension() == Level.NETHER ? Survivor.NETHER : level.dimension() == Level.END ? Survivor.END : Survivor.OVERWORLD;
		s.enemies = 0;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(14, 6, 14))) if (danger(e)) s.enemies++;
		for (Sight k : Sight.values()) {
			if (k == Sight.ANIMAL) {
				LivingEntity a = nearest(e -> e instanceof Animal, 24);
				s.near[k.ordinal()] = a == null ? -1 : a.distanceTo(body);
			} else if (k == Sight.RUIN) {
				continue;
			} else if (k == Sight.ENDERMAN) {
				LivingEntity a = nearest(e -> e instanceof Enderman, 32);
				s.near[k.ordinal()] = a == null ? -1 : a.distanceTo(body);
			} else if (s.dim == Survivor.OVERWORLD || k == Sight.LAVA) {
				BlockPos p = scan(matcher(k), k == Sight.TREE || k == Sight.WATER ? 24 : 12, true);
				s.near[k.ordinal()] = p == null ? -1 : (float) Math.sqrt(p.distToCenterSqr(body.position()));
			} else s.near[k.ordinal()] = -1;
		}
		boolean wants = s.dim == Survivor.OVERWORLD && ruin == null && !s.frame && !s.portal;
		if (s.dim != Survivor.END && (wants || !lore().knows(Lore.RING))) {
			BlockPos p = scan(b -> b.is(Blocks.CRYING_OBSIDIAN), 32, true);
			if (p != null) {
				worth += learn(Lore.RING);
				if (wants) {
					ruin = Ring.best(level, p);
					s.ruinLooted = false;
					if (ruin == null) session.avoid(p);
				}
			}
		}
		look(s.dim == Survivor.OVERWORLD && !s.frame && !s.portal);
		if (s.dim == Survivor.NETHER && !s.fortress && scan(b -> b.is(Blocks.NETHER_BRICKS), 32, false) != null) s.fortress = true;
		if (s.dim == Survivor.NETHER && !s.bastion && lore().quest.has(Deed.FIND_BASTION)) {
			BlockPos p = scan(WildBot::bastion, 32, false);
			s.bastion = p != null && emptied.stream().allMatch(e -> e.distSqr(p) > 110 * 110);
		}
		s.mates = session.bots.size() - 1;
		if (session.mode == MacroSim.COOP) {
			java.util.Arrays.fill(s.team, 0);
			Item[] watched = {Item.LOG, Item.COBBLE, Item.COAL, Item.RAW_IRON, Item.IRON, Item.MEAT, Item.TABLE};
			for (WildBot o : session.bots) for (int i = 0; i < watched.length; i++) s.team[i] += o.s.has(watched[i]);
		}
		if (s.dim == Survivor.END) {
			s.crystals = level.getEntitiesOfClass(EndCrystal.class, new AABB(-80, 40, -80, 80, 130, 80)).size();
			EnderDragon d = dragon();
			if (d != null) s.dragon = d.getHealth();
		}
	}

	/** What it remembers of the ruin. */
	private void look(boolean useful) {
		boolean there = useful && ruin != null;
		s.near[Sight.RUIN.ordinal()] = there ? (float) Math.sqrt(ruin.corner().distToCenterSqr(body.position())) : -1;
		if (!there) s.ruinNeed = s.ruinCry = 0;
		else if (level.isLoaded(ruin.corner())) {
			s.ruinNeed = Math.min(10, ruin.need(level).size());
			s.ruinCry = ruin.crying(level);
		}
	}

	private static boolean danger(LivingEntity e) {
		return e instanceof Enemy && e.isAlive() && (!(e instanceof Enderman m) || m.isCreepy()) && !(e instanceof EnderDragon);
	}

	private static Predicate<BlockState> matcher(Sight k) {
		return switch (k) {
			case TREE -> b -> b.is(BlockTags.LOGS);
			case STONE -> b -> b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(Blocks.COBBLESTONE);
			case COAL -> b -> b.is(net.minecraft.tags.BlockItemTags.COAL_ORES.block());
			case IRON -> b -> b.is(BlockTags.IRON_ORES);
			case DIAMOND -> b -> b.is(net.minecraft.tags.BlockItemTags.DIAMOND_ORES.block());
			case GRAVEL -> b -> b.is(Blocks.GRAVEL);
			case WATER -> b -> b.getFluidState().is(FluidTags.WATER) && b.getFluidState().isSource() && b.is(Blocks.WATER);
			default -> b -> b.is(Blocks.LAVA) && b.getFluidState().isSource();
		};
	}

	/** The nearest block of a kind. Looks into whole sections first, most of them do not have it at all. */
	private BlockPos scan(Predicate<BlockState> what, int radius, boolean high) {
		BlockPos c = body.blockPosition();
		int down = high ? 10 : radius;
		BlockPos best = null;
		double near = Double.MAX_VALUE;
		for (int cx = c.getX() - radius >> 4; cx <= c.getX() + radius >> 4; cx++) for (int cz = c.getZ() - radius >> 4; cz <= c.getZ() + radius >> 4; cz++) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
			if (chunk == null) continue;
			for (int sy = Math.max(level.getMinSectionY(), c.getY() - down >> 4); sy <= Math.min(level.getMaxSectionY(), c.getY() + down >> 4); sy++) {
				var section = chunk.getSection(level.getSectionIndexFromSectionY(sy));
				if (section.hasOnlyAir() || !section.maybeHas(what)) continue;
				for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
					int px = (cx << 4) + x, py = (sy << 4) + y, pz = (cz << 4) + z;
					double dx = px + 0.5 - me.x, dy = py + 0.5 - me.y, dz = pz + 0.5 - me.z, q = dx * dx + dy * dy * 2 + dz * dz;
					if (q >= near || Math.abs(dx) > radius || Math.abs(dz) > radius || Math.abs(dy) > down) continue;
					if (!what.test(section.getBlockState(x, y, z))) continue;
					BlockPos p = new BlockPos(px, py, pz);
					if (session.taken(p, this) || !open(p)) continue;
					near = q;
					best = p;
				}
			}
		}
		return best;
	}

	/** Nobody sees through walls. Only that there is stone further down is something one can know. */
	private boolean open(BlockPos p) {
		if (lore().knows(Deed.STONE) && level.getBlockState(p).is(BlockTags.BASE_STONE_OVERWORLD)) return true;
		for (Direction d : Direction.values()) if (!level.getBlockState(p.relative(d)).isSolidRender()) return true;
		return false;
	}

	/** Whether what was tried really led to something. */
	private boolean proof() {
		return switch (deed) {
			case EAT, FIND_STRONGHOLD, HIT_DRAGON, ENTER_END -> true;
			case PORTAL -> s.dim != dimBefore;
			case FILL -> s.has(Item.WATER) > 0;
			case CRYSTALS -> s.crystals < crystalsBefore;
			case CAST -> s.frame;
			case REPAIR -> s.frame || s.ruinNeed < needBefore || s.ruinCry == 0;
			default -> deed.crafts() || idea.hidden() >= Deed.COUNT || s.load() > loadBefore;
		};
	}

	private LivingEntity nearest(Predicate<LivingEntity> what, double radius) {
		LivingEntity best = null;
		double near = radius * radius;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(radius, radius / 2, radius))) {
			if (e == body || !e.isAlive() || !what.test(e)) continue;
			double q = e.distanceToSqr(body);
			if (q < near) {
				near = q;
				best = e;
			}
		}
		return best;
	}

	private EnderDragon dragon() {
		var all = level.getDragons();
		return all.isEmpty() ? null : all.getFirst();
	}

	// ------------------------------------------------------------------ carrying it out

	/** Picks something it does not understand and sees what happens. */
	private End attempt() {
		if (idea == null) {
			if (since > 1) return no();
			idea = lore().pick(s, deed, session.rng);
			if (idea == null) return no();
			if (idea.hidden() >= 0 && idea.hidden() < Deed.COUNT) {
				deed = Deed.values()[idea.hidden()];
				return End.RUNNING;
			}
		}
		if (idea.hidden() == Lore.POUR) {
			if (target == null) target = scan(matcher(Sight.LAVA), 28, false);
			if (target == null) return End.FAILED;
			End e = near(target, 4);
			if (e != End.DONE) return e;
			face(Vec3.atCenterOf(target));
			level.setBlock(target, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
			level.levelEvent(1501, target, 0);
			return End.DONE;
		}
		if (deed != Deed.TRY_BREAK) body.busy = true;
		else if (since % 5 == 0) body.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		if (since < (deed == Deed.TRY_BREAK ? 100 : 30)) return End.RUNNING;
		level.sendParticles(ParticleTypes.SMOKE, me.x, me.y + 1.8, me.z, 5, 0.2, 0.2, 0.2, 0.01);
		worth += lore().miss(idea);
		return End.DONE;
	}

	/** Down in stairs, to see what is there. */
	private End digDown() {
		if (wander == null) wander = new Vec3(me.x + session.rng.range(-18, 18), Math.max(-54, me.y - (s.pick() > 0 ? 28 : 8)), me.z + session.rng.range(-18, 18));
		Vec3 to = wander;
		End e = go(to, p -> Math.abs(p.getX() - to.x) + Math.abs(p.getZ() - to.z) < 5 && Math.abs(p.getY() - to.y) < 4, true);
		return e == End.RUNNING && since > 1200 ? End.DONE : e;
	}

	private End run() {
		if (clueless) return since > 8 ? End.FAILED : End.RUNNING;
		if (deed.crafts()) {
			boolean fire = deed == Deed.SMELT || deed == Deed.COOK || deed == Deed.SMELT_DEBRIS;
			if (phase == 0) {
				if (!s.can(deed)) return since > 20 ? End.FAILED : End.RUNNING;
				phase = 1;
			}
			body.busy = true;
			if (since % 8 == 0) {
				level.sendParticles(fire ? ParticleTypes.FLAME : ParticleTypes.CRIT, me.x, me.y + 1.2, me.z, 3, 0.3, 0.2, 0.3, 0.01);
			}
			// Smelting takes as long as in a real furnace, ten seconds each.
			if (since < (fire ? 200 * Math.min(deed.times, s.has(deed.from[0])) : 20)) return End.RUNNING;
			worth += Math.max(0, s.craft(deed));
			return End.DONE;
		}
		boolean home = s.dim == Survivor.OVERWORLD;
		return switch (deed) {
			case EXPLORE -> explore(50);
			case DIG -> home ? digDown() : no();
			case TRY_BREAK, TRY_HIT, TRY_USE, TRY_MIX -> attempt();
			case WOOD -> home ? mine(Sight.TREE, 5, 0, 200) : End.FAILED;
			case STONE -> home && s.pick() >= 1 ? mine(Sight.STONE, 12, 1, 200) : no();
			case COAL_ORE -> home && s.pick() >= 1 ? mine(Sight.COAL, 5, 1, 44) : no();
			case IRON_ORE -> home && s.pick() >= 2 ? mine(Sight.IRON, 5, 2, 16) : no();
			case DIAMOND_ORE -> home && s.pick() >= 3 ? mine(Sight.DIAMOND, 4, 3, -54) : no();
			case GRAVEL -> home ? mine(Sight.GRAVEL, 1, 0, 200) : no();
			case OBSIDIAN_BLOCK -> home && s.pick() >= 4 && s.has(Item.WATER) > 0 ? obsidian() : no();
			case FILL -> home && s.has(Item.BUCKET) > 0 && s.has(Item.WATER) == 0 ? fill() : no();
			case HUNT -> hunt(e -> e instanceof Animal, 3, 40, Item.RAW_MEAT);
			case FIGHT -> hunt(WildBot::danger, 1, 20, null);
			case FLEE -> s.enemies == 0 ? no() : explore(22);
			case SHELTER -> shelter();
			case EAT -> {
				if (phase == 0 && (s.has(Item.MEAT) + s.has(Item.RAW_MEAT) == 0 || s.food > 19)) yield no();
				phase = 1;
				if (since % 4 == 0) body.playSound(SoundEvents.GENERIC_EAT.value(), 0.5F, 1);
				if (since < 32) yield End.RUNNING;
				worth += Math.max(0, s.eat());
				yield End.DONE;
			}
			case PORTAL -> portal();
			case CAST -> home && !s.frame && !s.portal && s.has(Item.WATER) > 0 && (s.has(Item.COBBLE) >= 8 || ring != null) ? cast() : no();
			case REPAIR -> home && !s.frame && !s.portal && ruin != null ? repair() : no();
			case FIND_FORTRESS -> s.dim == Survivor.NETHER && !s.fortress ? fortress(b -> b.is(Blocks.NETHER_BRICKS)) : no();
			case BLAZES -> s.dim == Survivor.NETHER && s.fortress ? hunt(e -> e instanceof Blaze, 1, 48, Item.ROD) : no();
			case ENDERMEN -> hunt(e -> e instanceof Enderman, 1, 48, Item.PEARL);
			case FIND_STRONGHOLD -> home && !s.stronghold && s.has(Item.EYE) >= 1 ? stronghold() : no();
			case ENTER_END -> home && s.stronghold && s.has(Item.EYE) >= 1 ? enter() : no();
			case CRYSTALS -> s.dim == Survivor.END && s.crystals > 0 ? crystals() : no();
			case HIT_DRAGON -> s.dim == Survivor.END ? hitDragon() : no();
			case GIVE -> session.mode == MacroSim.COOP ? session.give(this) ? End.DONE : End.FAILED : no();
			case GOLD_ORE -> s.dim == Survivor.NETHER ? s.pick() >= 1 ? mine(b -> b.is(Blocks.NETHER_GOLD_ORE) || b.is(Blocks.GILDED_BLACKSTONE), true, 4, 200, 6) : no()
					: home && s.pick() >= 3 ? mine(b -> b.is(BlockTags.GOLD_ORES), false, 3, -16, 6) : no();
			case FIND_BASTION -> s.dim == Survivor.NETHER && !s.bastion ? fortress(WildBot::bastion) : no();
			case LOOT_BASTION -> s.dim == Survivor.NETHER && s.bastion ? plunder() : no();
			case DEBRIS -> s.dim == Survivor.NETHER && s.pick() >= 4 ? mine(WildBot::debris, false, 2, 15, 14) : no();
			case BLAST_DEBRIS -> s.dim == Survivor.NETHER && s.pick() >= 4 && (s.has(Item.BED) > 0 || count > 0) ? blast() : no();
			case WARTS -> s.dim == Survivor.NETHER && s.fortress ? mine(b -> b.is(Blocks.NETHER_WART), true, 6, 200, 6) : no();
			case GLOWSTONE -> s.dim == Survivor.NETHER ? mine(b -> b.is(Blocks.GLOWSTONE), true, 2, 200, 6) : no();
			case SKULLS -> s.dim == Survivor.NETHER && s.fortress ? hunt(e -> e instanceof net.minecraft.world.entity.monster.skeleton.WitherSkeleton, 1, 48, Item.SKULL) : no();
			default -> End.FAILED;
		};
	}

	private static boolean bastion(BlockState b) {
		return b.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || b.is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
	}

	private static boolean debris(BlockState b) {
		return b.is(Blocks.ANCIENT_DEBRIS);
	}

	/** From chest to chest, as long as there are any in sight. Whoever built them does not like that. */
	private End plunder() {
		if (target == null) {
			if (wander == null || since % 20 == 0) {
				if (session.mayScan()) {
					target = count >= 5 ? null : scan(b -> b.is(Blocks.CHEST), 48, false);
					if (target != null || wander == null) path = null;
				} else if (wander == null) return End.RUNNING;
			}
			if (target == null) {
				if (count == 0) {
					// Nothing in sight from here, so it goes closer to the walls first.
					if (wander == null) {
						BlockPos p = scan(WildBot::bastion, 48, false);
						if (p == null || ++phase > 4) return leave(End.FAILED);
						wander = Vec3.atCenterOf(p);
					}
					Vec3 to = wander;
					if (go(to, q -> to.distanceToSqr(q.getX(), q.getY(), q.getZ()) < 25, true) != End.RUNNING) {
						session.avoid(BlockPos.containing(to));
						wander = null;
					}
					return End.RUNNING;
				}
				return leave(End.DONE);
			}
		}
		End e = near(target, 3.5);
		if (e == End.RUNNING) return e;
		if (e == End.DONE) empty(target);
		else phase++;
		session.avoid(target);
		emptied.add(target);
		count++;
		target = null;
		return phase > 6 ? leave(End.DONE) : End.RUNNING;
	}

	private End leave(End how) {
		s.bastion = false;
		if (count > 0) worth += s.reach(Milestone.BASTION);
		if (emptied.isEmpty()) emptied.add(body.blockPosition());
		return how;
	}

	/** Takes everything of use out of a chest. */
	private void empty(BlockPos p) {
		if (!(level.getBlockEntity(p) instanceof net.minecraft.world.RandomizableContainer c)) return;
		c.unpackLootTable(null);
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack st = c.getItem(i);
			float w = st.is(Items.IRON_NUGGET) ? s.gain(Item.IRON, st.getCount() / 9) : loot(st);
			if (w < 0) continue;
			worth += w;
			c.setItem(i, ItemStack.EMPTY);
		}
		level.playSound(null, p, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1, 1);
	}

	/** Beds explode in the Nether, and ancient debris is what is left standing. */
	private End blast() {
		if (count == 0) {
			if (me.y > 19) {
				if (wander == null) wander = new Vec3(me.x + session.rng.range(-20, 20), 15, me.z + session.rng.range(-20, 20));
				Vec3 to = wander;
				End e = go(to, p -> Math.abs(p.getX() - to.x) + Math.abs(p.getZ() - to.z) < 5 && Math.abs(p.getY() - to.y) < 4, true);
				if (e == End.FAILED) {
					wander = null;
					if (++phase > 5) return e;
				}
				return End.RUNNING;
			}
			double sin = Math.sin(me.yaw * Body.DEG), cos = Math.cos(me.yaw * Body.DEG);
			s.inv[Item.BED.ordinal()]--;
			level.explode(body, me.x - sin * 5, me.y + 1, me.z + cos * 5, 5, true, Level.ExplosionInteraction.BLOCK);
			body.hurtServer(level, level.damageSources().generic(), 3);
			grid.fresh();
			path = null;
			wander = null;
			count = 1;
			wait = 20;
			return End.RUNNING;
		}
		if (wait > 0) {
			wait--;
			return End.RUNNING;
		}
		if (count >= 3) return End.DONE;
		if (target == null) target = scan(WildBot::debris, 12, false);
		if (target == null) return End.DONE;
		if (!debris(level.getBlockState(target))) {
			target = null;
			count++;
			return End.RUNNING;
		}
		if (Vec3.atCenterOf(target).distanceToSqr(me.x, me.eyeY(), me.z) < 18) {
			dig(target);
			return End.RUNNING;
		}
		if (near(target, 3.6) == End.FAILED) return End.DONE;
		return End.RUNNING;
	}

	/** Something that can not work. It still costs a moment. */
	private End no() {
		return since > 20 ? End.FAILED : End.RUNNING;
	}

	/** Lets the movement network walk along a way, digs and builds in between. */
	private End go(Vec3 to, Predicate<BlockPos> goalTest, boolean digs) {
		BlockPos here = BlockPos.containing(me.x, me.y + 0.2, me.z);
		if (goalTest.test(here)) {
			path = null;
			return End.DONE;
		}
		if (path != null && heading != null && heading.distanceToSqr(to) > 9) path = null;
		if (path == null) {
			if (!session.mayPlan()) return End.RUNNING;
			if (++replans > 60) return End.FAILED;
			heading = to;
			path = new Path(grid, digs ? s.pick() : 0, digs ? s.has(Item.COBBLE) + s.has(Item.PLANK) : 0);
			path.find(here, goalTest, p -> Math.abs(p.getX() + 0.5 - to.x) + Math.abs(p.getY() - to.y) * 0.8 + Math.abs(p.getZ() + 0.5 - to.z), 2500);
			at = stuck = 0;
			if (path.steps.isEmpty()) {
				path = null;
				tries++;
				return tries > 3 ? End.FAILED : End.RUNNING;
			}
		}
		if (at >= path.steps.size()) {
			BlockPos last = path.complete ? path.steps.getLast().pos() : null;
			double dx = last == null ? 9 : last.getX() + 0.5 - me.x, dz = last == null ? 9 : last.getZ() + 0.5 - me.z;
			if (dx * dx + dz * dz < 2 && ++stuck < 40) {
				// Half a step short of it.
				me.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
				me.forward = 1;
				me.wantSneak = me.wantSprint = me.jump = false;
				return End.RUNNING;
			}
			path = null;
			return End.RUNNING;
		}
		if (++stuck > 160) {
			path = null;
			return End.RUNNING;
		}
		Path.Step now = path.steps.get(at);
		// Whoever has cut a corner does not go back for it.
		for (int i = Math.min(path.steps.size() - 1, at + 5); i >= at; i--) {
			Path.Step st = path.steps.get(i);
			double dx = st.pos().getX() + 0.5 - me.x, dz = st.pos().getZ() + 0.5 - me.z;
			boolean clean = true;
			for (int k = at; k <= i; k++) clean &= clear(path.steps.get(k));
			if (clean && dx * dx + dz * dz < 0.4 && Math.abs(st.pos().getY() - me.y) < 0.9) {
				at = i + 1;
				stuck = 0;
				digging = null;
				return End.RUNNING;
			}
		}
		for (BlockPos p : now.dig()) if (Grid.solid(grid.get(p.getX(), p.getY(), p.getZ()))) {
			if (dig(p)) stuck = 0;
			return End.RUNNING;
		}
		digging = null;
		if (now.place() != null && !Grid.solid(grid.get(now.place().getX(), now.place().getY(), now.place().getZ()))) {
			build(now.place(), now.pos().getX() == here.getX() && now.pos().getZ() == here.getZ());
			return End.RUNNING;
		}
		int far = at;
		while (far + 1 < path.steps.size() && far < at + 5 && path.steps.get(far + 1).plain() && straight(at, far + 1)) far++;
		BlockPos a = path.steps.get(far).pos(), b = path.steps.get(Math.min(path.steps.size() - 1, far + 3)).pos();
		if (me.water) {
			// None of the exercises has deep water, so swimming is not left to the network.
			double dx = a.getX() + 0.5 - me.x, dz = a.getZ() + 0.5 - me.z;
			me.yaw = Body.wrap(me.yaw + Math.clamp(Body.wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - me.yaw), -40, 40));
			me.pitch = 0;
			me.forward = 1;
			me.wantSneak = false;
			me.jump = a.getY() > me.y - 0.6;
			return End.RUNNING;
		}
		if (stuck > 40) {
			// The network does not get out of here, tight stairs for example. A simple rule helps it past that spot.
			double dx = now.pos().getX() + 0.5 - me.x, dz = now.pos().getZ() + 0.5 - me.z;
			me.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			me.forward = 1;
			me.wantSneak = me.wantSprint = false;
			me.jump = now.pos().getY() > me.y + 0.5 && dx * dx + dz * dz < 2.6;
			helped++;
			return End.RUNNING;
		}
		goal.task = Task.RUN.ordinal();
		goal.set(a.getX() + 0.5, a.getY(), a.getZ() + 0.5, b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
		think(Brain.MOVE, goal);
		return End.RUNNING;
	}

	private boolean clear(Path.Step st) {
		for (BlockPos p : st.dig()) if (Grid.solid(grid.get(p.getX(), p.getY(), p.getZ()))) return false;
		return st.place() == null || Grid.solid(grid.get(st.place().getX(), st.place().getY(), st.place().getZ()));
	}

	/** Whether nothing gets skipped by walking there directly. */
	private boolean straight(int from, int to) {
		BlockPos z = path.steps.get(to).pos();
		double dx = z.getX() + 0.5 - me.x, dz = z.getZ() + 0.5 - me.z, len = Math.sqrt(dx * dx + dz * dz) + 1e-6;
		for (int i = from; i < to; i++) {
			BlockPos p = path.steps.get(i).pos();
			if (p.getY() != z.getY()) return false;
			double px = p.getX() + 0.5 - me.x, pz = p.getZ() + 0.5 - me.z;
			if (Math.abs(px * dz - pz * dx) / len > 0.6) return false;
		}
		return true;
	}

	private float turnYaw, turnPitch;

	private void think(Brain brain, Goal to) {
		if (tick % Act.TICKS == 0) {
			if (brain == Brain.MOVE) {
				// The movement exercises had no enemies in them.
				List<Fighter> all = List.copyOf(arena.fighters);
				arena.fighters.clear();
				arena.fighters.add(me);
				Senses.fill(scratch, 0, me, arena, to);
				arena.fighters.clear();
				arena.fighters.addAll(all);
			} else Senses.fill(scratch, 0, me, arena, to);
			Act.calm(me, session.group().live[brain.ordinal()].forward(scratch, 0, session.pass), session.rng, act);
			turnYaw = me.turnYaw;
			turnPitch = me.turnPitch;
		} else {
			Act.apply(me, act, 0);
			me.turnYaw = turnYaw;
			me.turnPitch = turnPitch;
		}
		if (brain == Brain.MOVE) me.hand = 0;
		else me.sensible(arena);
	}

	private void face(Vec3 to) {
		double dx = to.x - me.x, dy = to.y - me.eyeY(), dz = to.z - me.z;
		me.yaw = Body.wrap(me.yaw + Math.clamp(Body.wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - me.yaw), -30, 30));
		me.pitch = Math.clamp((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), -90, 90);
	}

	private ItemStack tool(BlockState b) {
		if (b.is(BlockTags.MINEABLE_WITH_PICKAXE)) return new ItemStack(switch (s.pick()) {
			case 1 -> Items.WOODEN_PICKAXE;
			case 2 -> Items.STONE_PICKAXE;
			case 3 -> Items.IRON_PICKAXE;
			case 4 -> Items.DIAMOND_PICKAXE;
			default -> Items.AIR;
		});
		return ItemStack.EMPTY;
	}

	/** Works on a block as long as a player would. @return true once it is gone */
	private boolean dig(BlockPos p) {
		BlockState b = level.getBlockState(p);
		if (b.isAir()) {
			digging = null;
			return true;
		}
		float hard = b.getDestroySpeed(level, p);
		if (hard < 0) {
			path = null;
			return false;
		}
		me.forward = me.strafe = 0;
		me.jump = me.water;
		me.wantSneak = false;
		face(Vec3.atCenterOf(p));
		ItemStack tool = tool(b);
		if (!p.equals(digging)) {
			digging = p;
			dug = 0;
			body.setItemSlot(EquipmentSlot.MAINHAND, tool.copy());
		}
		boolean right = !b.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(b);
		dug += hard == 0 ? 1 : (tool.isEmpty() ? 1 : tool.getDestroySpeed(b)) / hard / (right ? 30 : 100) / (me.ground || me.water ? 1 : 5);
		if (tick % 5 == 0) {
			body.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
			level.destroyBlockProgress(body.getId(), p, (int) (dug * 10));
		}
		if (dug < 1) return false;
		level.destroyBlockProgress(body.getId(), p, -1);
		if (right) for (ItemStack st : Block.getDrops(b, level, p, level.getBlockEntity(p), body, tool)) worth += Math.max(0, loot(st));
		level.levelEvent(2001, p, Block.getId(b));
		level.setBlock(p, b.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
		grid.fresh();
		digging = null;
		return true;
	}

	private void build(BlockPos p, boolean up) {
		boolean stone = s.has(Item.COBBLE) > 0;
		if (!stone && s.has(Item.PLANK) == 0) {
			path = null;
			return;
		}
		me.forward = me.strafe = 0;
		face(Vec3.atCenterOf(p));
		if (up) {
			// Whoever stands at the edge falls off the pillar.
			me.wantSneak = true;
			double dx = p.getX() + 0.5 - me.x, dz = p.getZ() + 0.5 - me.z;
			if (me.ground && dx * dx + dz * dz > 0.04) {
				me.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
				me.forward = 1;
				me.jump = false;
				return;
			}
		} else me.wantSneak = false;
		me.jump = up;
		if (up && me.y < p.getY() + 1) return;
		if (!up && !me.ground && !me.water) return;
		level.setBlock(p, (stone ? Blocks.COBBLESTONE : Blocks.OAK_PLANKS).defaultBlockState(), Block.UPDATE_ALL);
		level.playSound(null, p, STONE, SoundSource.BLOCKS, 0.8F, 1);
		s.inv[(stone ? Item.COBBLE : Item.PLANK).ordinal()]--;
		grid.fresh();
	}

	private End explore(int far) {
		if (wander == null) {
			double a = session.rng.range(0, 6.28F);
			wander = new Vec3(me.x + Math.cos(a) * far, me.y, me.z + Math.sin(a) * far);
		}
		int x = Body.floor(wander.x), z = Body.floor(wander.z);
		double y = s.dim == Survivor.NETHER || !level.hasChunk(x >> 4, z >> 4) || me.y < 50 ? me.y : level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		End e = go(new Vec3(wander.x, y, wander.z), p -> Math.abs(p.getX() - x) + Math.abs(p.getZ() - z) < 5, true);
		return e == End.RUNNING && since > far * 22 ? End.DONE : e;
	}

	private End mine(Sight sight, int most, int pick, int depth) {
		return mine(matcher(sight), sight == Sight.TREE || sight == Sight.GRAVEL || sight == Sight.STONE, most, depth, 6);
	}

	/**
	 * @param open whether it is seen from afar
	 * @param depth where it is common, 200 for everywhere
	 * @param patience how often it goes on somewhere else before it gives up
	 */
	private End mine(Predicate<BlockState> what, boolean open, int most, int depth, int patience) {
		if (count >= most) return End.DONE;
		if (target != null && !what.test(level.getBlockState(target))) {
			count++;
			target = null;
			path = null;
			if (count >= most) return End.DONE;
		}
		if (target == null) {
			// Whoever is on the way to a better place looks around from time to time, and does not stop for it.
			if (wander == null || since % 20 == 0) {
				if (session.mayScan()) {
					target = scan(what, open ? 28 : 12, open);
					if (target != null) path = null;
					if (target != null || wander == null) replans = 0;
				} else if (wander == null) return End.RUNNING;
			}
		}
		if (target == null) {
			if (count > 0) return End.DONE;
			if (depth < 200 && me.y > depth + 4) {
				// Down to where it is common, in stairs.
				if (wander == null) wander = new Vec3(me.x + session.rng.range(-20, 20), depth, me.z + session.rng.range(-20, 20));
			} else if (wander == null || Math.abs(wander.x - me.x) + Math.abs(wander.z - me.z) < 6) {
				if (++phase > patience) return End.FAILED;
				double a = session.rng.range(0, 6.28F);
				wander = new Vec3(me.x + Math.cos(a) * 28, depth < 200 ? me.y : me.y, me.z + Math.sin(a) * 28);
			}
			Vec3 to = wander;
			End e = go(to, p -> Math.abs(p.getX() - to.x) + Math.abs(p.getZ() - to.z) < 5 && (depth >= 200 || Math.abs(p.getY() - to.y) < 5), true);
			if (e != End.RUNNING) {
				wander = null;
				if (e == End.FAILED && ++phase > patience) return End.FAILED;
			}
			return End.RUNNING;
		}
		wander = null;
		Vec3 c = Vec3.atCenterOf(target);
		if (c.distanceToSqr(me.x, me.eyeY(), me.z) < 18 && (digging != null && digging.equals(target) || me.ground || me.water)) {
			path = null;
			dig(target);
			return End.RUNNING;
		}
		BlockPos t = target;
		End e = go(c, p -> Vec3.atCenterOf(t).distanceToSqr(p.getX() + 0.5, p.getY() + 1.6, p.getZ() + 0.5) < 14, true);
		if (e == End.FAILED) {
			session.avoid(t);
			target = null;
			path = null;
			if (++phase > 5) return End.FAILED;
		}
		return End.RUNNING;
	}

	private End near(BlockPos p, double reach) {
		return go(Vec3.atCenterOf(p), q -> Vec3.atCenterOf(p).distanceToSqr(q.getX() + 0.5, q.getY() + 1.2, q.getZ() + 0.5) < reach * reach, true);
	}

	/** Looks for something that is usually deep down, and goes there if it is not in sight. @return DONE once there is a target */
	private End seek(Predicate<BlockState> what) {
		if (target != null) return End.DONE;
		if (wander == null || since % 20 == 0) {
			if (session.mayScan()) target = scan(what, 28, false);
			else if (wander == null) return End.RUNNING;
		}
		if (target != null) {
			path = null;
			return End.DONE;
		}
		// Deep down there are lakes of lava.
		if (me.y > -48) {
			if (wander == null) wander = new Vec3(me.x + session.rng.range(-20, 20), -52, me.z + session.rng.range(-20, 20));
		} else if (wander == null || Math.abs(wander.x - me.x) + Math.abs(wander.z - me.z) < 6) {
			if (++phase > 5) return worth > 0 ? End.DONE : End.FAILED;
			double a = session.rng.range(0, 6.28F);
			wander = new Vec3(me.x + Math.cos(a) * 40, -52, me.z + Math.sin(a) * 40);
		}
		Vec3 to = wander;
		if (go(to, p -> Math.abs(p.getX() - to.x) + Math.abs(p.getZ() - to.z) < 5 && Math.abs(p.getY() - to.y) < 5, true) != End.RUNNING) {
			wander = null;
			if (++phase > 8) return End.FAILED;
		}
		return End.RUNNING;
	}

	/** Water on lava makes obsidian. */
	private End obsidian() {
		if (s.has(Item.OBSIDIAN) >= 10) return End.DONE;
		if (target == null) {
			End e = seek(b -> b.is(Blocks.OBSIDIAN) || b.is(Blocks.LAVA) && b.getFluidState().isSource());
			if (target == null) return e;
		}
		BlockState b = level.getBlockState(target);
		if (Vec3.atCenterOf(target).distanceToSqr(me.x, me.eyeY(), me.z) > 18) {
			End e = near(target, 3.6);
			if (e == End.FAILED) {
				session.avoid(target);
				target = null;
				if (++phase > 5) return End.FAILED;
			}
			return End.RUNNING;
		}
		path = null;
		if (b.is(Blocks.LAVA)) {
			face(Vec3.atCenterOf(target));
			if (++wait < 10) return End.RUNNING;
			wait = 0;
			for (BlockPos p : BlockPos.betweenClosed(target.offset(-1, 0, -1), target.offset(1, 0, 1))) if (level.getBlockState(p).is(Blocks.LAVA) && level.getFluidState(p).isSource()) level.setBlock(p, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
			level.levelEvent(1501, target, 0);
			return End.RUNNING;
		}
		if (!b.is(Blocks.OBSIDIAN)) {
			target = null;
			return End.RUNNING;
		}
		dig(target);
		return End.RUNNING;
	}

	/** Fetches lava from the nearest puddle and turns it into obsidian where it belongs. The bucket is empty as long as the water stands. */
	private End pour(BlockPos to) {
		if (!carries) {
			if (source == null || !matcher(Sight.LAVA).test(level.getBlockState(source))) {
				if (!session.mayScan()) return End.RUNNING;
				source = scan(matcher(Sight.LAVA), 28, false);
				wait = 0;
				path = null;
				if (source == null) return End.FAILED;
			}
			if (Vec3.atCenterOf(source).distanceToSqr(me.x, me.eyeY(), me.z) > 22) {
				End e = near(source, 4);
				if (e == End.FAILED) {
					session.avoid(source);
					source = null;
					return ++tries > 6 ? End.FAILED : End.RUNNING;
				}
				return End.RUNNING;
			}
			path = null;
			face(Vec3.atCenterOf(source));
			if (++wait < 8) return End.RUNNING;
			wait = 0;
			level.setBlock(source, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			level.playSound(null, source, SoundEvents.BUCKET_FILL_LAVA, SoundSource.PLAYERS, 1, 1);
			grid.fresh();
			source = null;
			carries = true;
			body.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.LAVA_BUCKET));
			return End.RUNNING;
		}
		if (Vec3.atCenterOf(to).distanceToSqr(me.x, me.eyeY(), me.z) > 24) {
			End e = near(to, 4.4);
			return e == End.FAILED ? e : End.RUNNING;
		}
		path = null;
		face(Vec3.atCenterOf(to));
		if (++wait < 10) return End.RUNNING;
		wait = 0;
		carries = false;
		level.setBlock(to, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
		level.playSound(null, to, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.PLAYERS, 1, 1);
		level.levelEvent(1501, to, 0);
		grid.fresh();
		body.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WATER_BUCKET));
		return End.DONE;
	}

	/** Clears what is in the way and fills in what is missing, with obsidian it has or with lava. @return DONE once it is a portal */
	private End complete(Ring r) {
		if (!carries) {
			List<BlockPos> clutter = r.clutter(level);
			if (!clutter.isEmpty()) {
				BlockPos p = digging != null && clutter.contains(digging) ? digging : clutter.getFirst();
				boolean crying = level.getBlockState(p).is(Blocks.CRYING_OBSIDIAN);
				if (crying && s.pick() == 0 || level.getBlockState(p).getDestroySpeed(level, p) < 0) return End.FAILED;
				if (!level.getFluidState(p).isEmpty() && level.getBlockState(p).canBeReplaced()) {
					// A plug takes care of water and lava that ran in.
					if (s.has(Item.COBBLE) == 0) return End.FAILED;
					if (Vec3.atCenterOf(p).distanceToSqr(me.x, me.eyeY(), me.z) > 24) return near(p, 4.4) == End.FAILED ? End.FAILED : End.RUNNING;
					level.setBlock(p, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
					s.inv[Item.COBBLE.ordinal()]--;
					grid.fresh();
					return ++tries > 40 ? End.FAILED : End.RUNNING;
				}
				if (Vec3.atCenterOf(p).distanceToSqr(me.x, me.eyeY(), me.z) > 24) return near(p, 4.4) == End.FAILED ? End.FAILED : End.RUNNING;
				path = null;
				if (dig(p)) count++;
				return End.RUNNING;
			}
		}
		List<BlockPos> need = r.need(level);
		if (need.isEmpty()) return End.DONE;
		BlockPos p = need.getFirst();
		if (!carries && s.has(Item.OBSIDIAN) > 0) {
			if (Vec3.atCenterOf(p).distanceToSqr(me.x, me.eyeY(), me.z) > 24) return near(p, 4.4) == End.FAILED ? End.FAILED : End.RUNNING;
			path = null;
			face(Vec3.atCenterOf(p));
			if (++wait % 6 != 0) return End.RUNNING;
			level.setBlock(p, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
			level.playSound(null, p, STONE, SoundSource.BLOCKS, 1, 0.8F);
			grid.fresh();
			s.inv[Item.OBSIDIAN.ordinal()]--;
			wait = 0;
			count++;
			return End.RUNNING;
		}
		if (s.has(Item.WATER) == 0) return End.FAILED;
		End e = pour(p);
		if (e == End.DONE) count++;
		return e == End.FAILED ? e : End.RUNNING;
	}

	/** A portal without a diamond: a mold of stone next to a lake of lava, then bucket after bucket. */
	private End cast() {
		if (ring == null) {
			End e = seek(matcher(Sight.LAVA));
			if (target == null) return e;
			// It has to be in sight first, from far away nobody can judge the place.
			if (Vec3.atCenterOf(target).distanceToSqr(me.x, me.eyeY(), me.z) > 100) {
				e = near(target, 8);
				if (e == End.FAILED) {
					session.avoid(target);
					target = null;
					return ++tries > 4 ? End.FAILED : End.RUNNING;
				}
				return End.RUNNING;
			}
			ring = Ring.site(level, target);
			path = null;
			if (ring == null) {
				session.avoid(target);
				target = null;
				return ++tries > 4 ? End.FAILED : End.RUNNING;
			}
			tries = replans = count = 0;
		}
		if (ring.clutter(level).isEmpty() && mold.isEmpty() && since % 4 == 0) {
			Direction back = ring.axis() == Direction.Axis.X ? Direction.NORTH : Direction.WEST;
			if (near(ring.corner(), 4.4) == End.RUNNING) return End.RUNNING;
			for (BlockPos p : ring.inside()) {
				BlockPos q = p.relative(back);
				if (!level.getBlockState(q).isAir() || s.has(Item.COBBLE) < 2) continue;
				level.setBlock(q, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
				s.inv[Item.COBBLE.ordinal()]--;
				mold.add(q);
			}
			level.playSound(null, ring.corner(), STONE, SoundSource.BLOCKS, 1, 0.8F);
			grid.fresh();
			if (mold.isEmpty()) mold.add(ring.corner().relative(back));
		}
		End e = complete(ring);
		if (e == End.RUNNING) return e;
		for (BlockPos p : mold) if (level.getBlockState(p).is(Blocks.COBBLESTONE)) {
			level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			s.inv[Item.COBBLE.ordinal()]++;
		}
		grid.fresh();
		if (e == End.FAILED) {
			// What stands so far stays, and the next attempt goes on with it.
			if (count == 0) ring = null;
			return e;
		}
		s.frame = true;
		worth += s.reach(Milestone.CAST);
		return End.DONE;
	}

	/** What others left behind: empty the chest, break the crying blocks out of the way and close the gaps. */
	private End repair() {
		if (phase == 0) {
			if (Vec3.atCenterOf(ruin.corner()).distanceToSqr(me.x, me.y, me.z) > 64) {
				End e = near(ruin.corner(), 7);
				return e == End.DONE ? End.RUNNING : e;
			}
			phase = 1;
			path = null;
			target = s.ruinLooted ? null : scan(b -> b.is(Blocks.CHEST), 12, true);
		}
		if (phase == 1) {
			if (target != null) {
				End e = near(target, 3.5);
				if (e == End.RUNNING) return e;
				if (e == End.DONE) empty(target);
			}
			s.ruinLooted = true;
			target = null;
			phase = 2;
			path = null;
			count = 0;
		}
		End e = complete(ruin);
		look(true);
		if (e == End.RUNNING) return e;
		if (e == End.FAILED) return count > 0 ? End.DONE : e;
		ring = ruin;
		s.frame = true;
		worth += s.reach(Milestone.RUIN);
		return End.DONE;
	}

	private End fill() {
		if (target == null) {
			if (wander == null || since % 20 == 0) {
				if (session.mayScan()) target = scan(matcher(Sight.WATER), 40, true);
				else if (wander == null) return End.RUNNING;
			}
			if (target == null) {
				End e = explore(40);
				if (e != End.RUNNING) {
					wander = null;
					if (++phase > 4) return End.FAILED;
				}
				return End.RUNNING;
			}
			path = null;
		}
		End e = near(target, 4);
		if (e != End.DONE) return e;
		s.inv[Item.BUCKET.ordinal()]--;
		worth += s.gain(Item.WATER, 1);
		level.playSound(null, target, SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1, 1);
		return End.DONE;
	}

	/** Goes for living things. The fighting itself is all up to the network. */
	private End hunt(Predicate<LivingEntity> what, int most, double radius, Item loot) {
		if (prey != null && !prey.isAlive()) {
			worth += 0.04F;
			prey = null;
			count++;
			wait = 30;
		}
		if (wait > 0) {
			// Something may have dropped.
			wait--;
			ItemEntity drop = null;
			for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, body.getBoundingBox().inflate(7, 3, 7))) if (e.isAlive() && useful(e.getItem())) drop = e;
			if (drop != null && since < limit() - 100) {
				wait = Math.max(wait, 2);
				BlockPos p = drop.blockPosition();
				if (go(drop.position(), q -> q.distManhattan(p) < 2, false) == End.FAILED) wait = 0;
				if (++phase > 200) {
					phase = 0;
					wait = 0;
				}
			}
			return End.RUNNING;
		}
		if (count >= most) return End.DONE;
		if (prey == null) {
			prey = nearest(what, radius);
			fighting = false;
			path = null;
			if (prey == null) {
				if (count > 0) return End.DONE;
				if (loot == null) return no();
				if (deed == Deed.BLAZES && s.fortress) {
					BlockPos spawner = scan(b -> b.is(Blocks.SPAWNER), 48, false);
					if (spawner != null) return near(spawner, 5) == End.FAILED ? End.FAILED : End.RUNNING;
				}
				End e = explore(36);
				if (e != End.RUNNING) {
					wander = null;
					if (++tries > 3) return End.FAILED;
				}
				return End.RUNNING;
			}
			arena.fighters.clear();
			arena.fighters.add(me);
			Linked l = new Linked(prey, false);
			l.team = 1;
			l.arena = arena;
			l.foe = me;
			arena.fighters.add(l);
			wander = null;
		}
		double dist = prey.distanceTo(body);
		if (dist > radius * 1.5) {
			prey = null;
			return End.RUNNING;
		}
		for (Fighter f : arena.fighters) if (f instanceof Linked l && l != me) l.pull();
		boolean sees = body.hasLineOfSight(prey);
		if (dist < 7 && sees || fighting && dist < 10 && sees) {
			fighting = true;
			path = null;
			think(Brain.FIGHT, none);
			return End.RUNNING;
		}
		fighting = false;
		BlockPos p = prey.blockPosition();
		End e = go(prey.position(), q -> q.distManhattan(p) < 3, true);
		if (e == End.FAILED) {
			prey = null;
			if (++tries > 3) return End.FAILED;
		}
		return End.RUNNING;
	}

	private boolean useful(ItemStack st) {
		return st.is(Items.BLAZE_ROD) || st.is(Items.ENDER_PEARL) || st.is(Items.STRING) || st.is(Items.FEATHER) || st.is(Items.ARROW) || st.is(Items.BEEF) || st.is(Items.PORKCHOP) || st.is(Items.MUTTON) || st.is(Items.CHICKEN) || st.is(Items.RABBIT);
	}

	/** Digs in and waits, at night until the morning. */
	private End shelter() {
		if (s.dim == Survivor.END) return no();
		if (phase == 0) {
			if (s.pick() == 0 && s.has(Item.COBBLE) + s.has(Item.PLANK) < 6) return no();
			target = body.blockPosition();
			phase = 1;
		}
		if (phase <= 2) {
			// Two down, then close the lid.
			BlockPos down = target.below(phase);
			if (Grid.solid(grid.get(down.getX(), down.getY(), down.getZ()))) {
				if (level.getBlockState(down).getDestroySpeed(level, down) < 0 || grid.get(down.getX(), down.getY() - 1, down.getZ()) == Grid.LAVA) return End.FAILED;
				dig(down);
				return End.RUNNING;
			}
			if (me.y > down.getY() + 0.2 && since < 600) return End.RUNNING;
			phase++;
			return End.RUNNING;
		}
		if (phase == 3) {
			BlockPos lid = target;
			if (!Grid.solid(grid.get(lid.getX(), lid.getY(), lid.getZ()))) {
				boolean stone = s.has(Item.COBBLE) > 0;
				if (stone || s.has(Item.PLANK) > 0) {
					s.inv[(stone ? Item.COBBLE : Item.PLANK).ordinal()]--;
					level.setBlock(lid, (stone ? Blocks.COBBLESTONE : Blocks.OAK_PLANKS).defaultBlockState(), Block.UPDATE_ALL);
				} else level.setBlock(lid, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
			}
			phase = 4;
			wait = 0;
		}
		wait++;
		return s.night() ? End.RUNNING : wait > 300 ? End.DONE : End.RUNNING;
	}

	// ------------------------------------------------------------------ other dimensions

	private End portal() {
		if (s.dim == Survivor.END) return no();
		if (s.dim == Survivor.NETHER) {
			if (nether == null) return End.FAILED;
			End e = near(nether, 2);
			if (e == End.DONE) travel(level.getServer().overworld(), Vec3.atBottomCenterOf(portal));
			return e;
		}
		if (portal == null && s.frame && ring != null) {
			if (s.has(Item.LIGHTER) == 0) return no();
			End e = near(ring.corner(), 4);
			if (e != End.DONE) return e;
			if (!ring.light(level)) {
				// Something has broken it in the meantime.
				s.frame = false;
				ring = null;
				return End.FAILED;
			}
			level.playSound(null, ring.corner(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
			s.portal = true;
			portal = ring.corner();
			path = null;
			return End.RUNNING;
		}
		if (portal == null) {
			if (s.has(Item.OBSIDIAN) < 10 || s.has(Item.LIGHTER) == 0) return no();
			if (phase == 0) {
				target = body.blockPosition().relative(Direction.EAST, 2);
				phase = 1;
			}
			if (++wait % 4 != 0) return End.RUNNING;
			// The frame without corners, ten blocks.
			int[][] frame = {{1, -1}, {2, -1}, {0, 0}, {3, 0}, {0, 1}, {3, 1}, {0, 2}, {3, 2}, {1, 3}, {2, 3}};
			int n = phase - 1;
			if (n < frame.length) {
				BlockPos p = target.offset(frame[n][0], frame[n][1], 0);
				level.setBlock(p, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
				level.playSound(null, p, STONE, SoundSource.BLOCKS, 1, 0.8F);
				face(Vec3.atCenterOf(p));
				phase++;
				return End.RUNNING;
			}
			light(level, target);
			s.inv[Item.OBSIDIAN.ordinal()] -= 10;
			s.portal = true;
			portal = target.offset(1, 0, 0);
			path = null;
			return End.RUNNING;
		}
		End e = near(portal, 2.2);
		if (e != End.DONE) return e;
		ServerLevel to = level.getServer().getLevel(Level.NETHER);
		if (to == null) return End.FAILED;
		if (nether == null) {
			BlockPos p = ground(to, new BlockPos(portal.getX() / 8, 70, portal.getZ() / 8));
			for (int x = -1; x <= 4; x++) for (int z = -2; z <= 2; z++) for (int y = -1; y <= 3; y++) {
				BlockPos q = p.offset(x, y, z);
				if (y < 0) {
					if (!to.getBlockState(q).isSolid()) to.setBlock(q, Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_ALL);
				} else if (!to.getBlockState(q).is(Blocks.BEDROCK)) to.setBlock(q, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
			for (int x = 0; x < 4; x++) for (int y = -1; y < 4; y++) if (x == 0 || x == 3 || y == -1 || y == 3) to.setBlock(p.offset(x, y, 0), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
			light(to, p);
			nether = p.offset(1, 0, 1);
		}
		travel(to, Vec3.atBottomCenterOf(nether));
		return End.DONE;
	}

	private static void light(ServerLevel level, BlockPos p) {
		for (int x = 1; x <= 2; x++) for (int y = 0; y < 3; y++) level.setBlock(p.offset(x, y, 0), Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, Direction.Axis.X), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		level.playSound(null, p, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
	}

	/** A place to stand near there that is not above lava. */
	private static BlockPos ground(ServerLevel level, BlockPos near) {
		for (int r = 0; r < 24; r += 3) for (int x = -r; x <= r; x += 3) for (int z = -r; z <= r; z += 3) {
			if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
			level.getChunk(near.getX() + x >> 4, near.getZ() + z >> 4);
			for (int y = 100; y > 32; y--) {
				BlockPos p = new BlockPos(near.getX() + x, y, near.getZ() + z);
				if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && level.getBlockState(p.below()).isSolid()) return p;
			}
		}
		return near;
	}

	private void travel(ServerLevel to, Vec3 pos) {
		level.playSound(null, body.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.3F, 1);
		to.getChunk(Body.floor(pos.x) >> 4, Body.floor(pos.z) >> 4);
		enter(to, pos);
		s.dim = to.dimension() == Level.NETHER ? Survivor.NETHER : to.dimension() == Level.END ? Survivor.END : Survivor.OVERWORLD;
		s.enemies = 0;
	}

	/** @param walls what the building is made of */
	private End fortress(Predicate<BlockState> walls) {
		// Nobody knows where they are. One direction, long enough, and the eyes open.
		if (course == null) {
			double a = session.rng.range(0, 6.28F);
			course = new Vec3(Math.cos(a), 0, Math.sin(a));
		}
		if (wander == null) wander = new Vec3(me.x + course.x * 60, 64, me.z + course.z * 60);
		Vec3 f = wander;
		End e = go(f, p -> Math.abs(p.getX() - f.x) + Math.abs(p.getZ() - f.z) < 10, true);
		if (e != End.RUNNING) {
			wander = null;
			if (e == End.FAILED) {
				course = null;
				if (++phase > 5) return End.FAILED;
			}
			e = End.RUNNING;
		}
		if (since % 40 == 0) {
			BlockPos seen = scan(walls, 48, false);
			if (seen != null && emptied.stream().noneMatch(p -> p.distSqr(seen) < 110 * 110)) {
				if (deed == Deed.FIND_FORTRESS) fortress = seen;
				e = End.DONE;
			}
		}
		if (e == End.DONE) {
			if (deed == Deed.FIND_FORTRESS) s.fortress = true;
			else s.bastion = true;
		}
		return e;
	}

	private End stronghold() {
		if (stronghold == null) {
			stronghold = level.findNearestMapStructure(net.minecraft.tags.StructureTags.EYE_OF_ENDER_LOCATED, body.blockPosition(), 100, false);
			if (stronghold == null) return End.FAILED;
		}
		if (phase == 0) {
			BlockPos f = stronghold;
			End e = go(new Vec3(f.getX(), 30, f.getZ()), p -> Math.abs(p.getX() - f.getX()) + Math.abs(p.getZ() - f.getZ()) < 10, true);
			if (e == End.DONE) {
				phase = 1;
				path = null;
			}
			return e == End.FAILED ? e : End.RUNNING;
		}
		// The eyes point to the portal room, so it is looked for in the whole area.
		if (target == null) {
			level.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL, body.chunkPosition(), 9);
			if (since % 40 == 0) target = scan(b -> b.is(Blocks.END_PORTAL_FRAME), 128, false);
			return ++wait > 2400 ? End.FAILED : End.RUNNING;
		}
		End e = near(target, 5);
		if (e == End.DONE) {
			s.stronghold = true;
			stronghold = target;
		}
		return e;
	}

	private End enter() {
		End e = near(stronghold, 5);
		if (e != End.DONE && phase == 0) return e;
		phase = 1;
		if (++wait % 6 != 0) return End.RUNNING;
		int empty = 0, all = 0;
		long sx = 0, sz = 0;
		for (BlockPos p : BlockPos.betweenClosed(stronghold.offset(-5, -1, -5), stronghold.offset(5, 1, 5))) {
			BlockState b = level.getBlockState(p);
			if (!b.is(Blocks.END_PORTAL_FRAME)) continue;
			all++;
			sx += p.getX();
			sz += p.getZ();
			if (b.getValue(EndPortalFrameBlock.HAS_EYE)) continue;
			if (empty++ > 0) continue;
			// Even a single one shows that they fit.
			if (s.has(Item.EYE) == 0) return count > 0 ? End.DONE : End.FAILED;
			s.inv[Item.EYE.ordinal()]--;
			count++;
			level.setBlock(p, b.setValue(EndPortalFrameBlock.HAS_EYE, true), Block.UPDATE_ALL);
			level.playSound(null, p, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1, 1);
			face(Vec3.atCenterOf(p));
		}
		if (all < 12) return End.FAILED;
		if (empty > 0) return End.RUNNING;
		BlockPos c = new BlockPos((int) Math.floorDiv(sx, (long) all), stronghold.getY(), (int) Math.floorDiv(sz, (long) all));
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-1, 0, -1), c.offset(1, 0, 1))) level.setBlock(p, Blocks.END_PORTAL.defaultBlockState(), Block.UPDATE_CLIENTS);
		ServerLevel to = level.getServer().getLevel(Level.END);
		if (to == null) return End.FAILED;
		BlockPos at = ServerLevel.END_SPAWN_POINT;
		to.getChunk(at.getX() >> 4, at.getZ() >> 4);
		net.minecraft.world.level.levelgen.feature.EndPlatformFeature.createEndPlatform(to, at.below(), true);
		travel(to, Vec3.atBottomCenterOf(at));
		return End.DONE;
	}

	/** Shoots them from the ground, with the aim worked out and not learned. */
	private End crystals() {
		session.end(level);
		List<EndCrystal> all = level.getEntitiesOfClass(EndCrystal.class, new AABB(-80, 40, -80, 80, 130, 80));
		EndCrystal c = null;
		double near = Double.MAX_VALUE;
		for (EndCrystal e : all) {
			double q = e.distanceToSqr(body);
			if (q < near) {
				near = q;
				c = e;
			}
		}
		if (c == null) return level.hasChunk(0, 0) && since > 100 ? End.DONE : End.RUNNING;
		double flat = Math.sqrt((c.getX() - me.x) * (c.getX() - me.x) + (c.getZ() - me.z) * (c.getZ() - me.z));
		Vec3 to = c.position();
		if (s.has(Item.BOW) == 0 || s.has(Item.ARROW) == 0) {
			// Without a bow it has to climb.
			End e = go(to, p -> to.distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5) < 9, true);
			if (e != End.DONE) return e;
			c.hurtServer(level, level.damageSources().mobAttack(body), 1);
			worth += 0.12F;
			return End.DONE;
		}
		if (flat > 34 || flat < 14 || !body.hasLineOfSight(c)) {
			double want = 24, dx = (me.x - to.x) / Math.max(0.1, flat), dz = (me.z - to.z) / Math.max(0.1, flat);
			double turn = replans * 0.7, tx = to.x + (dx * Math.cos(turn) - dz * Math.sin(turn)) * want, tz = to.z + (dz * Math.cos(turn) + dx * Math.sin(turn)) * want;
			if (phase == 0 || path == null) wander = new Vec3(tx, level.getHeight(Heightmap.Types.MOTION_BLOCKING, Body.floor(tx), Body.floor(tz)), tz);
			phase = 1;
			Vec3 w = wander;
			End e = go(w, p -> Math.abs(p.getX() - w.x) + Math.abs(p.getZ() - w.z) < 4, true);
			if (e == End.DONE) path = null;
			return e == End.FAILED ? e : End.RUNNING;
		}
		path = null;
		me.forward = me.strafe = 0;
		me.jump = false;
		me.select(Fighter.BOW);
		Vec3 aim = aim(to.add(0, 1, 0).subtract(me.x, me.eyeY() - 0.1, me.z));
		me.yaw = Body.wrap((float) Math.toDegrees(Math.atan2(-aim.x, aim.z)));
		me.pitch = (float) -Math.toDegrees(Math.atan2(aim.y, Math.sqrt(aim.x * aim.x + aim.z * aim.z)));
		me.hand = me.using < 22 ? Fighter.USE : Fighter.NONE;
		if (all.size() < count) {
			worth += 0.12F;
			return End.DONE;
		}
		count = all.size();
		return since > 900 ? End.FAILED : End.RUNNING;
	}

	/** The direction in which an arrow at full speed arrives there. */
	private static Vec3 aim(Vec3 d) {
		double flat = Math.sqrt(d.x * d.x + d.z * d.z), best = 1e9, pick = 0;
		for (double a = -10; a < 80; a += 0.5) {
			double vx = 3 * Math.cos(Math.toRadians(a)), vy = 3 * Math.sin(Math.toRadians(a)), x = 0, y = 0;
			for (int t = 0; t < 80 && x < flat; t++) {
				double part = Math.min(1, (flat - x) / Math.max(1e-6, vx));
				x += vx * part;
				y += vy * part;
				vx *= 0.99;
				vy = vy * 0.99 - 0.05;
			}
			if (x >= flat - 0.01 && Math.abs(y - d.y) < best) {
				best = Math.abs(y - d.y);
				pick = a;
			}
		}
		double c = Math.cos(Math.toRadians(pick));
		return new Vec3(d.x / flat * c, Math.sin(Math.toRadians(pick)), d.z / flat * c);
	}

	private End hitDragon() {
		session.end(level);
		EnderDragon d = dragon();
		if (d == null || !d.isAlive() || d.dragonDeathTime > 0) {
			if (d != null && (d.dragonDeathTime > 0 || d.getHealth() <= 0)) {
				s.dragon = 0;
				return End.DONE;
			}
			return since > 400 ? End.FAILED : End.RUNNING;
		}
		s.dragon = d.getHealth();
		if (prey != d) {
			prey = d;
			healthBefore = me.health;
			arena.fighters.clear();
			arena.fighters.add(me);
			Linked l = new Linked(d, false);
			// The wings do not count, only the body can be hit.
			l.width = 5;
			l.height = 3;
			l.team = 1;
			l.arena = arena;
			l.foe = me;
			arena.fighters.add(l);
			wander = new Vec3(0, 0, 0);
		}
		for (Fighter f : arena.fighters) if (f instanceof Linked l && l != me) l.pull();
		double dist = d.distanceTo(body);
		boolean bow = me.kit.bow();
		if (dist < (bow ? 45 : 12) && body.hasLineOfSight(d)) {
			path = null;
			think(Brain.FIGHT, none);
			// Nobody steps off the island.
			if (me.x * me.x + me.z * me.z > 50 * 50) {
				face(new Vec3(0, me.eyeY(), 0));
				me.forward = 1;
				me.strafe = 0;
				me.hand = 0;
			}
		} else {
			End e = go(new Vec3(5, 64, 5), p -> Math.abs(p.getX()) + Math.abs(p.getZ()) < 14, true);
			if (e == End.FAILED) return e;
		}
		return End.RUNNING;
	}

	/** For testing: starts right before a step. */
	void skip(Milestone to) {
		for (Item i : Item.values()) if (i != Item.EYE && i.ordinal() <= Item.BOW.ordinal()) s.inv[i.ordinal()] = Math.max(s.inv[i.ordinal()], i == Item.OBSIDIAN && to.ordinal() > Milestone.NETHER.ordinal() ? 0 : i.need);
		if (to.ordinal() > Milestone.EYES.ordinal()) s.inv[Item.EYE.ordinal()] = 12;
		if (to.ordinal() < Milestone.EYES.ordinal()) s.inv[Item.PEARL.ordinal()] = s.inv[Item.POWDER.ordinal()] = s.inv[Item.ROD.ordinal()] = 0;
		for (int i = 0; i < Item.COUNT; i++) s.most[i] = s.inv[i];
		s.inv[Item.BUCKET.ordinal()] = 0;
		s.check();
		dress();
		deed = null;
	}

	/** For testing: does this next. */
	void order(Deed d) {
		if (batch == null || deed == null) decide();
		batch.act[step] = d.ordinal();
		deed = chosen = d;
		idea = null;
		clueless = false;
		since = count = phase = tries = replans = wait = 0;
		worth = 0;
		target = null;
		prey = null;
		wander = null;
		path = null;
	}

	String debug() {
		StringBuilder b = new StringBuilder();
		for (Item i : Item.values()) if (s.has(i) > 0) b.append(i).append(' ').append(s.has(i)).append(", ");
		return bot().name + " " + (body == null ? "" : body.blockPosition().toShortString()) + " hp " + Math.round(s.health) + " food " + Math.round(s.food) + " " + doing() + " since " + since + " helped " + helped + "/" + tick + " phase " + phase + " reached " + s.reached() + " frame " + s.frame + " ruin " + ruin + " needs " + s.ruinNeed + "/" + s.ruinCry + " ring " + ring + " [" + b + "] target " + target + " path " + (path == null ? "-" : at + "/" + path.steps.size() + (path.complete ? "" : "?")) + " prey " + prey + " " + step();
	}

	private String step() {
		if (path == null || at >= path.steps.size()) return "";
		Path.Step st = path.steps.get(at);
		StringBuilder b = new StringBuilder("next " + st.pos().toShortString() + " place " + st.place() + " stuck " + stuck + " dug " + dug + " digging " + digging);
		for (BlockPos p : st.dig()) b.append(" ").append(p.toShortString()).append("=").append(level.getBlockState(p).getBlock());
		return b.toString();
	}
}
