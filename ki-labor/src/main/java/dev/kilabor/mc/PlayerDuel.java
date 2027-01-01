package dev.kilabor.mc;

import dev.kilabor.lab.Bot;
import dev.kilabor.lab.Brain;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Skill;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.lab.Template;
import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Rng;
import dev.kilabor.sim.Act;
import dev.kilabor.sim.Arrow;
import dev.kilabor.sim.Body;
import dev.kilabor.sim.Cart;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.Senses;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** A real player against a bot, with the damage rules of the real game on both sides. */
public final class PlayerDuel implements Session {
	private static final int WAIT = 80, STEPS = 128;

	public enum State {COUNTDOWN, FIGHT, OVER}

	/** How it went, for both sides: index 0 is the player and 1 the bot. */
	public static final class Report {
		public boolean won, draw;
		public int seconds;
		public final int[] swings = new int[2], hits = new int[2], combo = new int[2], blocks = new int[2];
		public final float[] dealt = new float[2];
		public int crits, sprintHits;
		/** How often blows of the player in reach missed because the bot moved away. */
		public float dodge;
		public final List<String> player = new ArrayList<>(), bot = new ArrayList<>();
	}

	private final Group group;
	public final Snapshot generation;
	public final Bot bot;
	public final int botIndex;
	public final Kit.Preset preset;
	public final Template place;
	private final Net net;
	private final Net.Pass pass;
	private final ServerPlayer player;
	private final ServerLevel level;
	private final McGrid grid;
	private final BlockPos origin;
	private final DuelEnv env;
	private final Linked me, foe;
	private final BotEntity body;
	private final Rng rng = new Rng(System.nanoTime());
	private final GameType before;
	private final List<ItemStack> pockets = new ArrayList<>();
	private final Vec3 cameFrom;
	private final ServerLevel cameLevel;
	public State state = State.COUNTDOWN;
	public Report report;
	private int wait = WAIT;
	private long time;
	private Batch batch;
	private int step, version;
	// For the evaluation.
	private int idle, backs, alone, near, noStrafe, early;
	private double aim;
	private int seenSwings;
	private boolean restored;

	public PlayerDuel(Group group, Snapshot generation, int botIndex, Kit.Preset preset, Template place, ServerPlayer player, ServerLevel level) {
		this.group = group;
		this.generation = generation;
		this.botIndex = botIndex;
		this.preset = preset;
		this.place = place;
		this.player = player;
		this.level = level;
		bot = group.bots[botIndex];
		net = generation.nets[Brain.FIGHT.ordinal()];
		pass = net.pass();
		before = player.gameMode();
		cameFrom = player.position();
		cameLevel = player.level();
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) pockets.add(player.getInventory().getItem(i).copy());
		int[] at = place == null ? null : where(place);
		origin = at == null ? new BlockPos(0, 60, -200) : new BlockPos(at[0], at[1], at[2]);
		grid = new McGrid(level, origin, Live.block(group.config.color));
		body = new BotEntity(level, bot.name + " G" + generation.number, group.config.color, botIndex);
		env = new DuelEnv(grid, 2, 2, Skill.DUEL.ordinal(), rng);
		// Whoever wants to be surprised gets one of the kits everybody knows.
		env.preset = preset.many() ? DuelEnv.ARTS[rng.below(DuelEnv.ARTS.length)] : preset;
		env.patience = 3;
		env.pace = group.config.pace;
		me = new Linked(body, true);
		foe = new Linked(player, false);
		me.genes = bot.genes;
		me.arena = foe.arena = env.arena;
		me.foe = foe;
		foe.foe = me;
		me.start = (x, y, z, yaw) -> body.show(new Vec3(x + origin.getX(), y + origin.getY(), z + origin.getZ()), yaw);
		foe.start = (x, y, z, yaw) -> player.teleportTo(level, x + origin.getX(), y + origin.getY(), z + origin.getZ(), Set.<Relative>of(), yaw, 0, true);
		env.bots[0] = me;
		env.bots[1] = foe;
		if (place != null) {
			env.custom = true;
			env.spawns = place.spawns();
		}
		env.arena.watcher = new dev.kilabor.sim.Arena.Watcher() {
			@Override
			public void shot(Arrow a) {
				shoot(a);
			}

			@Override
			public void rail(int x, int y, int z) {
				BlockPos at = origin.offset(x, y, z);
				if (level.getBlockState(at).isAir()) level.setBlock(at, Blocks.RAIL.defaultBlockState(), QUIET);
			}

			@Override
			public void cart(Cart c) {
				c.ghost = true;
				level.addFreshEntity(new LabCart(level, c.x + origin.getX(), c.y + origin.getY(), c.z + origin.getZ(), true));
			}

			@Override
			public void burst(double x, double y, double z, dev.kilabor.sim.Arena.Burst kind) {
				Gear.burst(level, x + origin.getX(), y + origin.getY(), z + origin.getZ(), kind);
			}
		};
		level.getChunk(origin.getX() >> 4, origin.getZ() >> 4);
		for (int x = -1; x <= 4; x++) for (int z = -1; z <= 4; z++) level.getChunk((origin.getX() >> 4) + x, (origin.getZ() >> 4) + z);
		if (place == null) grid.plan();
		if (place != null) for (BlockPos p : around()) if (level.getBlockState(p).is(Blocks.RAIL)) before(p);
		env.reset();
		if (place == null) {
			grid.commit();
			grid.build(Integer.MAX_VALUE);
			if (env.kind.kit.flies()) fence(Blocks.BARRIER.defaultBlockState());
		}
		body.blown = () -> {
			me.lifted = me.y;
			me.ground = false;
		};
		level.addFreshEntity(body);
		body.wear(me.kit);
		body.hold(me);
		player.setGameMode(GameType.ADVENTURE);
		player.getInventory().clearContent();
		give(me.kit);
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.connection.send(new ClientboundSetTitlesAnimationPacket(0, 18, 4));
	}

	static int[] where(Template t) {
		String[] p = t.place().split(" ");
		return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
	}

	private void give(Kit k) {
		var inv = player.getInventory();
		Kit.Arms arms = k.arms();
		int slot = 0;
		if (k.sword() > 0) inv.setItem(slot++, Gear.sword(level, k));
		if (arms.spear()) inv.setItem(slot++, Gear.spear(level));
		if (arms.mace()) inv.setItem(slot++, Gear.mace(level, k));
		if (k.axe() > 0) inv.setItem(slot++, Gear.axe(level, k));
		if (k.bow()) {
			inv.setItem(slot++, Gear.bow(level, k));
			inv.setItem(9, new ItemStack(Items.ARROW, k.arrows()));
		}
		if (arms.carts() > 0) {
			// Whoever is not allowed to build may still put these down.
			var anywhere = new AdventureModePredicate(List.of(BlockPredicate.Builder.block().build()));
			ItemStack rails = new ItemStack(Items.RAIL, Math.min(64, arms.carts() * 2));
			rails.set(DataComponents.CAN_PLACE_ON, anywhere);
			inv.setItem(slot++, rails);
			for (int i = 0; i < arms.carts(); i++) {
				ItemStack cart = new ItemStack(Items.TNT_MINECART);
				cart.set(DataComponents.CAN_PLACE_ON, anywhere);
				inv.setItem(slot < 6 ? slot++ : 10 + i, cart);
			}
		}
		if (arms.wind() > 0) inv.setItem(slot++, new ItemStack(Items.WIND_CHARGE, arms.wind()));
		for (int i = 0; i < arms.totems(); i++) {
			if (i == 0 && !k.shield()) player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
			else inv.setItem(slot < 8 ? slot++ : 26 + i, new ItemStack(Items.TOTEM_OF_UNDYING));
		}
		if (k.apples() > 0) inv.setItem(slot, new ItemStack(Items.GOLDEN_APPLE, k.apples()));
		if (k.shield()) player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		// The same armor as the bot.
		for (EquipmentSlot s : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) player.setItemSlot(s, body.getItemBySlot(s).copy());
	}

	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE;
	private final Set<BlockPos> old = new java.util.HashSet<>();

	private void before(BlockPos p) {
		old.add(p.immutable());
	}

	private Iterable<BlockPos> around() {
		int size = place == null ? DuelEnv.SIZE : place.cells().w;
		return BlockPos.betweenClosed(origin, origin.offset(size, 25, size));
	}

	/** Nobody sees it, but nobody flies over it either. */
	private void fence(BlockState what) {
		for (int y = DuelEnv.FLOOR + 7; y < DuelEnv.FLOOR + 40; y++) for (int i = 0; i < DuelEnv.SIZE; i++) {
			int far = DuelEnv.SIZE - 1;
			for (BlockPos p : new BlockPos[]{origin.offset(i, y, 0), origin.offset(i, y, far), origin.offset(0, y, i), origin.offset(far, y, i)}) {
				BlockState now = level.getBlockState(p);
				if (now.isAir() || now.is(Blocks.BARRIER)) level.setBlock(p, what, QUIET);
			}
		}
	}

	/** Takes away everything the fight has left behind. */
	private void tidy() {
		if (env.kind.kit.arms().carts() > 0) for (BlockPos p : around()) if (level.getBlockState(p).is(Blocks.RAIL) && !old.contains(p)) level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
		for (Entity e : level.getEntities((Entity) null, box(), e -> e instanceof MinecartTNT || e instanceof Projectile || e instanceof net.minecraft.world.entity.item.ItemEntity)) e.discard();
	}

	private AABB box() {
		int size = place == null ? DuelEnv.SIZE : place.cells().w;
		return new AABB(Vec3.atLowerCornerOf(origin), Vec3.atLowerCornerOf(origin.offset(size, 45, size)));
	}

	private void shoot(Arrow a) {
		// A real arrow does the damage, the simulated one only told where it goes.
		a.ghost = true;
		if (a.wind) {
			Vec3 way = new Vec3(a.vx, a.vy, a.vz);
			WindCharge w = new WindCharge(level, a.x + origin.getX(), a.y + origin.getY(), a.z + origin.getZ(), way);
			w.setOwner(body);
			w.setDeltaMovement(way);
			level.addFreshEntity(w);
			level.playSound(null, w.getX(), w.getY(), w.getZ(), SoundEvents.WIND_CHARGE_THROW, SoundSource.PLAYERS, 0.5F, 1);
			return;
		}
		var e = EntityTypes.ARROW.create(level, EntitySpawnReason.EVENT);
		if (e == null) return;
		e.setOwner(body);
		e.setPos(a.x + origin.getX(), a.y + origin.getY(), a.z + origin.getZ());
		double speed = Math.sqrt(a.vx * a.vx + a.vy * a.vy + a.vz * a.vz);
		e.shoot(a.vx, a.vy, a.vz, (float) speed, 0);
		e.pickup = AbstractArrow.Pickup.DISALLOWED;
		e.setBaseDamage(a.power);
		if (a.flame) e.setRemainingFireTicks(2000);
		level.addFreshEntity(e);
	}

	private void title(String text, int color) {
		player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(text).withColor(color)));
	}

	@Override
	public void tick() {
		if (state == State.OVER) return;
		if (player.isRemoved() || player.hasDisconnected() || player.level() != level) {
			Live.stop();
			return;
		}
		grid.fresh();
		if (state == State.COUNTDOWN) {
			if (wait % 20 == 0) {
				int n = wait / 20 - 1;
				if (n > 0) {
					title(Integer.toString(n), 0xFFFFC83D);
					level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 1, 1);
				}
			}
			body.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
			if (--wait > 20) return;
			title("Kampf!", 0xFF46E08A);
			level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1, 1.4F);
			state = State.FIGHT;
			me.yaw = Body.wrap(body.getYHeadRot());
			me.x = body.getX() - origin.getX();
			me.y = body.getY() - origin.getY();
			me.z = body.getZ() - origin.getZ();
			body.setDeltaMovement(Vec3.ZERO);
			return;
		}
		// Bots do not heal by themselves, so a full stomach must not do it for the player either.
		var food = player.getFoodData();
		if (food.getFoodLevel() > 17) food.setFoodLevel(17);
		food.setSaturation(0);
		me.pull();
		foe.pull();
		foe.x -= origin.getX();
		foe.y -= origin.getY();
		foe.z -= origin.getZ();
		if (me.dead || player.isDeadOrDying()) {
			finish(me.dead && !player.isDeadOrDying(), false);
			return;
		}
		ghosts();
		boolean decide = time++ % Act.TICKS == 0;
		if (decide) think();
		judge();
		env.tick();
		if (batch != null && (!decide || env.over)) {
			batch.reward[step] = env.reward[0];
			batch.done[step] = env.done[0];
			if (++step >= STEPS || env.over) flush();
		}
		if (state == State.OVER) return;
		body.follow(me, origin.getX(), origin.getY(), origin.getZ());
		body.hold(me);
		if (env.over) finish(false, true);
	}

	private void think() {
		if (batch == null) {
			batch = new Batch(1, STEPS, Senses.SIZE, Act.HEADS.length);
			step = 0;
			version = group.policy[Brain.FIGHT.ordinal()].updates;
		}
		Senses.fill(batch.x, step * batch.obs, me, env.arena, env.goals[0]);
		batch.logp[step] = Policy.sample(Act.HEADS, net.forward(batch.x, step * batch.obs, pass), rng, false, batch.act, step * batch.heads);
		batch.use[step] = true;
		batch.gamma[step] = 0.99F;
		Act.apply(me, batch.act, step * batch.heads);
		me.sensible(env.arena);
		java.util.Arrays.fill(env.reward, 0);
	}

	/** The bot learns from fights against people too, as long as it fights with its newest networks. */
	private void flush() {
		if (batch == null) return;
		if (group.config.learnLive && generation == group.last()) {
			if (!env.over) Senses.fill(batch.tail, 0, me, env.arena, env.goals[0]);
			group.liveSamples += step;
			group.inbox.add(new Group.Live(Brain.FIGHT, batch, version));
			Live.lab().work(group);
		}
		batch = null;
	}

	/** Shows the bot the arrows, wind charges and minecarts of the player. */
	private void ghosts() {
		env.arena.arrows.clear();
		for (AbstractArrow e : level.getEntitiesOfClass(AbstractArrow.class, AABB.ofSize(body.position(), 40, 20, 40))) {
			if (e.getOwner() != player || e.getDeltaMovement().lengthSqr() < 0.05) continue;
			Arrow a = new Arrow();
			a.ghost = true;
			a.by = foe;
			a.x = e.getX() - origin.getX();
			a.y = e.getY() - origin.getY();
			a.z = e.getZ() - origin.getZ();
			a.vx = e.getDeltaMovement().x;
			a.vy = e.getDeltaMovement().y;
			a.vz = e.getDeltaMovement().z;
			env.arena.arrows.add(a);
		}
		if (me.kit.arms().carts() == 0) return;
		env.arena.carts.clear();
		for (MinecartTNT e : level.getEntitiesOfClass(MinecartTNT.class, box())) {
			if (!(e instanceof LabCart l)) {
				// The one of the player would tear the arena apart.
				e.discard();
				level.addFreshEntity(new LabCart(level, e.getX(), e.getY(), e.getZ(), false));
				continue;
			}
			Cart c = new Cart();
			c.ghost = true;
			c.by = l.bot ? me : foe;
			c.x = e.getX() - origin.getX();
			c.y = e.getY() - origin.getY();
			c.z = e.getZ() - origin.getZ();
			c.fuse = e.getFuse();
			env.arena.carts.add(c);
		}
	}

	private void judge() {
		double dx = me.x - foe.x, dz = me.z - foe.z, dist = Math.sqrt(dx * dx + dz * dz) + 1e-6;
		if (dist < 5) {
			near++;
			if (foe.strafe == 0) noStrafe++;
		}
		double face = (-Math.sin(foe.yaw * Body.DEG) * dx + Math.cos(foe.yaw * Body.DEG) * dz) / dist;
		aim += Math.toDegrees(Math.acos(Math.clamp(face, -1, 1)));
		if (foe.forward < 0) backs++;
		if (dist > 8) alone++;
		if (foe.swings > seenSwings) {
			if (dist > 3.6) idle++;
			else if (foe.lastCharge < 0.85F) early++;
			seenSwings = foe.swings;
		}
	}

	private void finish(boolean won, boolean draw) {
		if (state == State.OVER) return;
		state = State.OVER;
		if (batch != null) {
			int k = Math.min(step, STEPS - 1);
			batch.reward[k] += won ? -1 : draw ? 0 : 1.5F;
			batch.done[k] = 1;
			env.over = true;
			step = k + 1;
			flush();
		}
		Report r = new Report();
		r.won = won;
		r.draw = draw;
		r.seconds = (int) (time / 20);
		Fighter[] both = {foe, me};
		for (int i = 0; i < 2; i++) {
			r.swings[i] = both[i].swings;
			r.hits[i] = both[i].hits;
			r.combo[i] = both[i].bestCombo;
			r.dealt[i] = both[i].dealt;
			r.blocks[i] = both[i].shieldBlocks;
		}
		r.crits = me.crits;
		r.sprintHits = me.sprintHits;
		int close = Math.max(1, foe.swings - idle);
		r.dodge = foe.swings - idle < 1 ? 0 : Math.clamp(1 - foe.hits / (float) close, 0, 1);
		float ticks = Math.max(1, time);
		if (idle > foe.swings * 0.3F && idle > 2) r.player.add(idle + "× aus zu großer Entfernung geschlagen");
		if (early > foe.swings * 0.35F && early > 2) r.player.add(early + "× geschlagen, bevor die Waffe aufgeladen war");
		if (near > 40 && noStrafe > near * 0.7F) r.player.add("Im Nahkampf kaum seitlich bewegt");
		if (aim / ticks > 25) r.player.add("Im Schnitt " + Math.round(aim / ticks) + "° am Bot vorbei gezielt");
		if (foe.bestCombo < me.bestCombo) r.player.add("Der Bot hatte die längere Combo: " + me.bestCombo + " Treffer");
		if (backs > ticks * 0.35F) r.player.add("Viel rückwärts gelaufen, das macht langsam");
		if (r.player.isEmpty()) r.player.add("Keine groben Fehler erkannt");
		float rate = me.hits / (float) Math.max(1, me.swings);
		if (rate < 0.25F && me.swings > 4) r.bot.add("Schlägt oft daneben, nur " + Math.round(rate * 100) + " % Treffer");
		if (me.hits > 3 && me.crits < me.hits * 0.15F) r.bot.add("Nutzt kaum kritische Treffer");
		if (me.hits > 3 && me.sprintHits < me.hits * 0.15F) r.bot.add("Setzt den Sprint selten für mehr Rückstoß neu an");
		if (me.kit.shield() && me.shieldBlocks == 0 && foe.hits > 3) r.bot.add("Hat den Schild nie rechtzeitig gehoben");
		if (me.bestCombo >= 3) r.bot.add("Stark: Combo mit " + me.bestCombo + " Treffern");
		if (r.dodge > 0.5F && close > 4) r.bot.add("Stark: " + Math.round(r.dodge * 100) + " % deiner Schläge ausgewichen");
		if (r.bot.isEmpty()) r.bot.add("Unauffällig");
		if (me.smashes > 0) r.bot.add("Mace-Schläge aus der Luft: " + me.smashes);
		if (me.lunges > 2) r.bot.add("Lunge " + me.lunges + "× genutzt");
		if (me.stabs > 0) r.bot.add(me.stabs + "× mit dem Speer aus vollem Tempo getroffen");
		if (me.blasts > 0) r.bot.add("TNT-Loren, die dich getroffen haben: " + me.blasts);
		if (me.saved + foe.saved > 0) r.bot.add("Totems verbraucht: Bot " + me.saved + ", du " + foe.saved);
		report = r;
		body.discard();
		tidy();
		restore();
		title(draw ? "Unentschieden" : won ? "Gewonnen" : "Verloren", won ? 0xFF46E08A : draw ? 0xFFFFC83D : 0xFFFF6B5E);
		Live.reported(this);
	}

	private void restore() {
		if (restored) return;
		restored = true;
		player.setHealth(player.getMaxHealth());
		player.clearFire();
		player.removeAllEffects();
		player.setAbsorptionAmount(0);
		player.setGameMode(before);
		player.getInventory().clearContent();
		for (int i = 0; i < pockets.size(); i++) player.getInventory().setItem(i, pockets.get(i));
	}

	/** @return true if this death only means that the fight is over */
	public boolean died(ServerPlayer who) {
		if (who != player || state != State.FIGHT) return false;
		// Asked before the game has looked for a totem.
		if (who.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || who.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return false;
		player.setHealth(1);
		finish(false, false);
		return true;
	}

	public String debug() {
		double dx = foe.x - me.x, dz = foe.z - me.z, dist = Math.sqrt(dx * dx + dz * dz), face = Math.toDegrees(Math.atan2(-dx, dz));
		return String.format(java.util.Locale.ROOT, "%s Abstand %.1f, zielt %.0f Grad daneben, Pitch %.0f, schwingt %d, trifft %d, Schaden %.1f, Spieler %.1f, Bot %.1f, %s: Smash %d, Lunge %d, Speer %d, Loren %d/%d, Totems %d/%d", state, dist, Math.abs(Body.wrap((float) face - me.yaw)), me.pitch, me.swings, me.hits, me.dealt, foe.health, me.health, env.kind, me.smashes, me.lunges, me.stabs, me.blasts, env.arena.carts.size(), me.totems, foe.totems);
	}

	/** What both really fight with. */
	public Kit.Preset kit() {
		return env.kind;
	}

	/** Whether this is the player whose things are put away for the fight. */
	public boolean safeguards(ServerPlayer who) {
		return who == player;
	}

	/** Whether the player may be hurt right now. */
	public boolean safe(ServerPlayer who) {
		return who == player && state != State.FIGHT;
	}

	@Override
	public Group group() {
		return group;
	}

	@Override
	public String title() {
		return "1 gegen 1";
	}

	@Override
	public ServerLevel level() {
		return level;
	}

	@Override
	public void close() {
		state = State.OVER;
		body.discard();
		tidy();
		restore();
		player.teleportTo(cameLevel, cameFrom.x, cameFrom.y, cameFrom.z, Set.<Relative>of(), player.getYRot(), 0, true);
		if (place == null && env.kind.kit.flies()) fence(Blocks.AIR.defaultBlockState());
		grid.remove();
	}

	@Override
	public Bag bag(int at) {
		return Bag.of(body, views().get(at), Gear.pockets(level, me), -1, -1);
	}

	@Override
	public List<View> views() {
		return List.of(new View(botIndex, bot.name, body.getId(), me.health / me.maxHealth, "Duell", 0, me.dead, 0, body.position(), group));
	}

	@Override
	public Vec3 overview() {
		return new Vec3(origin.getX() + 13, origin.getY() + 24, origin.getZ() - 10);
	}
}
