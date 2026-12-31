package dev.lockout.manhunt;

import dev.lockout.core.GameState;
import dev.lockout.core.Settings;
import dev.lockout.core.Wares;
import dev.lockout.game.Match;
import dev.lockout.game.PlayerData;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * People against people, but the bots do the fighting. Before the fight everybody tells his bots who fetches what, then
 * three squads do what they are told, and coins that come in all the time buy whatever they lack. A side whose bed is
 * gone gets nobody back, and whoever has nobody left has lost.
 */
public final class Warlord extends War {
	/** Every so many ticks there are coins. */
	static final int PAY = 60;
	private static final int WAGE = 4, RING = 7;
	private static final net.minecraft.resources.Identifier QUICK = dev.lockout.Lockout.id("warlord_speed");

	/** A place that pays whoever holds it. */
	static final class Flag {
		final BlockPos at;
		final Map<BlockPos, BlockState> blocks = new HashMap<>();
		/** From -1 for blue to 1 for red. */
		float pull;
		/** Whose it is, or -1. */
		int owner = -1;

		Flag(BlockPos at) {
			this.at = at;
		}

		Vec3 mid() {
			return Vec3.atBottomCenterOf(at);
		}
	}

	private record Cast(String id, int team, Vec3 at, int from) {
	}

	final Camp[] camps = {new Camp(this, 0), new Camp(this, 1)};
	final List<Flag> flags = new ArrayList<>();
	private final Map<Troop, Camp.Duty> duties = new IdentityHashMap<>();
	private final Map<UUID, Integer> sides = new HashMap<>();
	private final Map<UUID, Boolean> mapped = new HashMap<>();
	private final List<Cast> casts = new ArrayList<>();
	final Prize prize = new Prize(this);
	private int[] picture;
	private int cells;
	private boolean burst, burning;

	public Warlord(Match match) {
		super(match);
		weirdOff();
	}

	private void weirdOff() {
		tactics[0] = tactics[1] = Tactic.VAULT;
	}

	// ------------------------------------------------------------------ what kind of battle it is

	@Override
	String set(String id) {
		var s = match.settings;
		return switch (id) {
			case "bt_map" -> s.get("wl_map").equals("random") ? List.of("island", "island", "canyon", "sky").get(random.nextInt(4)) : s.get("wl_map");
			case "bt_look" -> s.get("wl_look");
			case "bt_distance" -> s.get("wl_distance");
			case "bt_prep" -> s.get("wl_prep");
			case "bt_r_size", "bt_b_size" -> s.get("wl_size");
			case "bt_r_level", "bt_b_level" -> s.get("wl_level");
			case "bt_r_tactic", "bt_b_tactic" -> "vault";
			case "bt_rich" -> "rich";
			case "bt_respawn" -> "20";
			case "bt_regen" -> "normal";
			case "bt_glow", "bt_events", "bt_limit" -> "off";
			default -> id.startsWith("bt_") ? Settings.def(id).fallback() : s.get(id);
		};
	}

	@Override
	boolean plans() {
		return false;
	}

	Camp.Duty duty(Troop t) {
		return duties.computeIfAbsent(t, k -> new Camp.Duty());
	}

	List<Troop> army(int team) {
		return all.stream().filter(t -> t.team == team && !(t instanceof Beast) && t.left()).toList();
	}

	/** Which side somebody commands, or -1. */
	int side(ServerPlayer p) {
		return sides.getOrDefault(p.getUUID(), -1);
	}

	/** The first team of the lobby is red, the second blue, and further ones are shared out. */
	private void sides() {
		boolean together = match.settings.get("wl_versus").equals("computer");
		List<Integer> teams = match.activeTeams().stream().map(t -> t.id).toList();
		for (PlayerData d : match.players()) {
			int i = teams.indexOf(d.team);
			if (i < 0 || sides.containsKey(d.id)) continue;
			int side = together ? 0 : i % 2;
			sides.put(d.id, side);
			camps[side].names.add(d.name);
			camps[side].general = null;
		}
	}

	@Override
	public void setUp() {
		super.setUp();
		sides();
		for (Camp c : camps) {
			c.build();
			c.coins = 60;
			if (c.names.isEmpty()) c.general = new General(c);
		}
		// Whoever fights here is the same on both sides. The rest is up to the people.
		List<Troop> plain = List.copyOf(all);
		all.clear();
		for (int team = 0; team < 2; team++) {
			int number = 0;
			for (Troop o : plain) if (o.team == team) {
				int skill = match.settings.get("wl_level").equals("mixed") ? number % 4 : o.skill;
				Troop t = new Troop(this, all.size(), team, number, Role.of(Wares.ARMY.get(number % Wares.ARMY.size())), skill);
				t.lives = 9999;
				all.add(t);
				number++;
			}
			plan(camps[team], "balanced");
		}
		for (Troop t : all) equip(t);
		int far = Math.clamp(field.reach * 5 / 9, 20, 38);
		for (int i = 0; i < 3; i++) raise((i - 1) * far);
	}

	/** Nobody can command what he cannot see, so the trees around a place have to go. */
	void clear(BlockPos o, int far) {
		for (BlockPos p : BlockPos.betweenClosed(o.offset(-far, 0, -far), o.offset(far, 16, far))) {
			BlockState s = field.level.getBlockState(p);
			if (!fixed(p) && (s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES))) field.level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		}
	}

	/** Puts up a flag there, on solid ground, or on an island of its own when there is none. */
	private void raise(int z) {
		// The treasury is in the middle, so the middle flag stands beside it.
		int x = 0, dz = z == 0 ? 9 : z;
		Vec3 g = field.ground(x, dz);
		boolean none = g.y < 30;
		BlockPos o = none ? new BlockPos(field.mid.getX() + x, 121, field.mid.getZ() + dz) : BlockPos.containing(g);
		ServerLevel w = field.level;
		// In a river it stands on an island, and nobody has to hold his breath to hold it.
		for (int i = 0; i < 12 && (!w.getFluidState(o).isEmpty() || !w.getFluidState(o.below()).isEmpty()); i++) {
			o = o.above();
			none = true;
		}
		Flag f = new Flag(o);
		for (int dx = -5; dx <= 5; dx++) for (int d = -5; d <= 5; d++) {
			double r = Math.hypot(dx, d);
			if (r > 5.3) continue;
			BlockPos p = o.offset(dx, -1, d);
			if (r < 3.4) {
				for (int y = 1; y < 7; y++) if (!w.getBlockState(p.above(y)).isAir()) w.setBlock(p.above(y), Blocks.AIR.defaultBlockState(), 2);
				w.setBlock(p, (r > 2.4 ? Blocks.CONCRETE.white() : Blocks.POLISHED_ANDESITE).defaultBlockState(), 2);
				if (r > 2.4) f.blocks.put(p, Blocks.CONCRETE.white().defaultBlockState());
				for (int y = 1; y < 4; y++) if (!w.getBlockState(p.below(y)).isSolidRender()) w.setBlock(p.below(y), Blocks.STONE.defaultBlockState(), 2);
			} else if (none) {
				w.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				w.setBlock(p.below(), Blocks.STONE.defaultBlockState(), 2);
			}
		}
		clear(o, 9);
		for (int y = 0; y < 6; y++) f.blocks.put(o.above(y), Blocks.STRIPPED_OAK_LOG.defaultBlockState());
		for (int y = 4; y < 6; y++) for (int i = 1; i < 4; i++) f.blocks.put(o.above(y).south(i), Blocks.WOOL.white().defaultBlockState());
		paint(f);
		flags.add(f);
	}

	private void paint(Flag f) {
		f.blocks.forEach((p, s) -> {
			BlockState now = s;
			if (s.is(Blocks.WOOL.white())) now = (f.owner < 0 ? Blocks.WOOL.white() : f.owner == 0 ? Blocks.WOOL.red() : Blocks.WOOL.blue()).defaultBlockState();
			if (s.is(Blocks.CONCRETE.white())) now = (f.owner < 0 ? Blocks.CONCRETE.white() : f.owner == 0 ? Blocks.CONCRETE.red() : Blocks.CONCRETE.blue()).defaultBlockState();
			if (!field.level.getBlockState(p).is(now.getBlock())) field.level.setBlock(p, now, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		});
	}

	@Override
	void equip(Troop t) {
		if (t instanceof Beast || camps[t.team].mid == null) return;
		camps[t.team].kit(t, duty(t));
	}

	@Override
	void join(Troop t) {
		super.join(t);
		speed(t);
		if (time() > 0) {
			// Straight out of bed nobody can be hurt for a moment.
			t.body.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 50, 4));
			field.level.sendParticles(ParticleTypes.REVERSE_PORTAL, t.pos.x, t.pos.y + 1, t.pos.z, 24, 0.3, 0.7, 0.3, 0.05);
		}
	}

	private void speed(Troop t) {
		var a = t.body == null ? null : t.body.getAttribute(Attributes.MOVEMENT_SPEED);
		if (a == null) return;
		a.removeModifier(QUICK);
		int level = camps[t.team].level("speed");
		if (level > 0) a.addTransientModifier(new AttributeModifier(QUICK, 0.1 * level, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	}

	@Override
	public void arrive(ServerPlayer player, PlayerData data) {
		if (sides.isEmpty()) sides();
		else if (!sides.containsKey(player.getUUID()) && data.team != PlayerData.SPECTATOR) sides();
		int side = side(player);
		if (side < 0 || camps[side].mid == null) {
			super.arrive(player, data);
			return;
		}
		// Everybody begins behind his own people and looks where it is going to happen.
		player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
		Vec3 at = camps[side].mid.add(camps[side].sign() * 12, 14, 0);
		player.teleportTo(field.level, at.x, at.y, at.z, java.util.Set.of(), side == 0 ? -90 : 90, 38, true);
	}

	// ------------------------------------------------------------------ plans before the fight

	/** Hands out jobs and squads, everybody where he is good. */
	void plan(Camp c, String plan) {
		List<Troop> free = new ArrayList<>(all.stream().filter(t -> t.team == c.team && !(t instanceof Beast)).toList());
		if (free.isEmpty()) return;
		int[] jobs = Wares.share(Wares.jobs(plan), free.size()), squads = Wares.share(Wares.squads(plan), free.size());
		List<Troop> left = new ArrayList<>(free);
		// First whoever is made for something, then whoever is left.
		for (int pass = 0; pass < 2; pass++) for (int j = 0; j < jobs.length; j++) {
			String job = Wares.JOBS.get(j);
			for (var it = left.iterator(); it.hasNext() && jobs[j] > 0; ) {
				Troop t = it.next();
				if (pass == 0 && !Wares.suits(t.role.id, job)) continue;
				assign(t, job);
				jobs[j]--;
				it.remove();
			}
		}
		// Whoever works during the fight is somebody who digs. The doctors and archers are shared out.
		List<Troop> order = new ArrayList<>(free);
		order.sort(java.util.Comparator.comparingInt(t -> List.of("smith", "gems", "iron", "wood", "loot", "build", "trap", "self").indexOf(duty(t).job)));
		for (Troop t : order.subList(0, squads[0])) duty(t).squad = 0;
		List<Troop> fighters = new ArrayList<>(order.subList(squads[0], order.size()));
		fighters.sort(java.util.Comparator.comparingInt(t -> t.role.ordinal()));
		int s = 1;
		for (Troop t : fighters) {
			for (int i = 0; i < 3 && squads[s] == 0; i++) s = s % 3 + 1;
			duty(t).squad = s;
			squads[s]--;
			s = s % 3 + 1;
		}
		List<String> orders = Wares.orders(plan);
		for (int i = 0; i < 3; i++) c.squads[i + 1].order = Camp.Order.of(orders.get(i));
	}

	private void assign(Troop t, String job) {
		Camp.Duty d = duty(t);
		if (d.job.equals(job)) return;
		d.job = job;
		d.full = false;
		d.placed = 0;
		d.since = 0;
		t.tries = 0;
		t.haste = Wares.suits(t.role.id, job) ? 1.7 : 1;
		if (t.at != null) {
			release(t.at);
			t.at = null;
		}
	}

	// ------------------------------------------------------------------ what soldiers ask

	@Override
	boolean directs(Troop t, boolean fights, double far) {
		Camp c = camps[t.team];
		if (c.mid == null) return false;
		Camp.Duty d = duty(t);
		if ((t.age + t.blink) % 20 == 3) c.supply(t, d);
		if (t.age % 10 == 0 && (!fights || far > 4) && t.pos.distanceTo(c.mid) < 9 && t.body.getHealth() < t.body.getMaxHealth()) t.body.heal(1);
		boolean works = d.squad == 0 || time() < -20 * 12;
		if (works) {
			if (fights && far < 9) return false;
			return c.labour(t, d);
		}
		if (time() < 0) {
			t.doing = "waits";
			drop(t);
			c.stand(t);
			return true;
		}
		drop(t);
		Camp.Order o = c.squads[d.squad].order;
		Camp enemy = camps[1 - t.team];
		if (o.kind() == Camp.Kind.BED && enemy.bed > 0 && !(fights && far < 3.4) && t.pos.distanceTo(enemy.bedside()) < (fights ? 5.5 : 9)) return siege(t, enemy);
		if (fights) return false;
		if (crew.helps(t, false, far) || gathers(t, d, o)) return true;
		Vec3 to = post(t);
		if (to == null) return false;
		boolean there = t.pos.distanceTo(to) < 2.4;
		if (there || t.go(to, 1.8)) {
			t.doing = o.kind() == Camp.Kind.BACK ? "rest" : o.kind() == Camp.Kind.FLAG ? "capture" : "guard";
			t.calm();
			c.idle(t);
		} else t.doing = o.kind() == Camp.Kind.BACK ? "back" : "march";
		return true;
	}

	/** Nobody runs into the other camp alone: whoever is far ahead, or the first one out of bed, waits for the others. */
	private boolean gathers(Troop t, Camp.Duty d, Camp.Order o) {
		Camp c = camps[t.team];
		if (t instanceof Beast || o.kind() == Camp.Kind.DEFEND || o.kind() == Camp.Kind.BACK || burning) return false;
		if (t.age < d.patience) return false;
		Vec3 to = point(t.team, o);
		double mine = t.pos.distanceTo(to);
		boolean home = t.pos.distanceTo(c.mid) < 12;
		if (mine < 14) return false;
		boolean wait = false;
		int here = 0;
		for (Troop m : all) if (m != t && m.team == t.team && !(m instanceof Beast) && duty(m).squad == d.squad) {
			if (m.alive()) {
				double way = m.pos.distanceTo(t.pos);
				if (way < 9) here++;
				else if (way < 40 && m.foe == null && m.pos.distanceTo(to) > mine + 9) wait = true;
			} else if (home && m.left() && m.away < 20 * 7) wait = true;
		}
		if (!wait || here >= 4) {
			d.waited = 0;
			return false;
		}
		// Not forever, somebody may be stuck.
		if (++d.waited > 20 * 7) {
			d.waited = 0;
			d.patience = t.age + 20 * 15;
			return false;
		}
		t.doing = "gathers";
		t.calm();
		c.idle(t);
		return true;
	}

	private void drop(Troop t) {
		if (t.at == null) return;
		release(t.at);
		t.at = null;
		t.calm();
	}

	/** Through the wall and then at the bed, with whatever he has in his hand. */
	private boolean siege(Troop t, Camp enemy) {
		t.doing = "siege";
		BlockPos b = t.pos.distanceTo(Vec3.atBottomCenterOf(enemy.foot)) < t.pos.distanceTo(Vec3.atBottomCenterOf(enemy.head)) ? enemy.foot : enemy.head;
		if (Vec3.atCenterOf(b).distanceTo(t.body.getEyePosition()) > 3.9 || !t.clear(b)) {
			// Whatever is in the way goes away.
			var hit = field.level.clip(new net.minecraft.world.level.ClipContext(t.body.getEyePosition(), Vec3.atCenterOf(b), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, t.body));
			if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && enemy.mine.contains(hit.getBlockPos()) && Vec3.atCenterOf(hit.getBlockPos()).distanceTo(t.body.getEyePosition()) < 4.4) t.mine(hit.getBlockPos());
			else t.go(Vec3.atBottomCenterOf(b), 1.2);
			return true;
		}
		t.calm();
		t.look(Vec3.atCenterOf(b));
		t.hold(t.weapon);
		if (t.age % 12 != t.blink % 12) return true;
		t.swing();
		noise(Vec3.atCenterOf(b), Blocks.WOOL.red(), 1.4F, 0.8F);
		field.level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, field.level.getBlockState(b)), b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 10, 0.3, 0.2, 0.3, 0.05);
		strikeBed(enemy, 1.1F, t);
		return true;
	}

	private void noise(Vec3 at, Block like, float loud, float pitch) {
		like.defaultBlockState().getSounds(field.level).breakSound().ifPresent(h -> field.level.playSound(null, at.x, at.y, at.z, h.value(), SoundSource.PLAYERS, loud, pitch));
	}

	/** Somebody or something has hurt a bed. */
	void strikeBed(Camp enemy, float by, Troop who) {
		if (enemy.bed <= 0 || curtain >= 0 || time() < 0) return;
		enemy.alarm = match.runningTicks();
		camps[1 - enemy.team].smashed += Math.min(by, enemy.bed);
		if (match.runningTicks() - enemy.told > 20 * 18) {
			enemy.told = match.runningTicks();
			for (ServerPlayer p : match.online()) if (side(p) == enemy.team) {
				tell(p, "alarm", "");
				match.sound(p, SoundEvents.BELL_BLOCK, 1, 0.8F);
			}
		}
		if (!enemy.hit(by)) return;
		if (who != null) {
			camps[1 - enemy.team].coins += 60;
			news("red_bed", "lockout.warlord.news.bed", colored(who), side(enemy.team).getDisplayName());
		}
		lose(enemy, true);
	}

	private void lose(Camp c, boolean loud) {
		c.bed = 0;
		c.mend();
		for (Troop t : all) if (t.team == c.team) t.lives = 0;
		field.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.bedside().x, c.bedside().y + 0.5, c.bedside().z, 1, 0, 0, 0, 0);
		match.sound(SoundEvents.ENDER_DRAGON_GROWL, 0.6F, 1.2F);
		if (!loud) return;
		shout("bed", Integer.toString(c.team));
		// Whoever has nothing left to lose fights like it, so the round is not over yet.
		c.coins += 60;
		for (Troop t : all) if (t.team == c.team && t.alive()) {
			t.body.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 25, 0));
			t.body.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 25, 0));
			t.body.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 60, 1));
		}
	}

	/** Tells everybody at once. */
	void shout(String what, String text) {
		for (ServerPlayer p : match.online()) tell(p, what, text);
	}

	private void tell(ServerPlayer p, String what, String text) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", what);
		tag.putString("text", text);
		match.effect(p, "warlord_note", tag);
	}

	@Override
	Troop choose(Troop t, Troop wish) {
		Camp.Duty d = duty(t);
		if (!open()) return null;
		if (d.squad == 0) return wish != null && wish.pos.distanceTo(t.pos) < 9 ? wish : null;
		Camp.Order o = camps[t.team].squads[d.squad].order;
		if (o.kind() == Camp.Kind.HUNT && o.whom().alive() && (wish == null || wish.pos.distanceTo(t.pos) > 3)) return o.whom();
		if (wish == null) return null;
		double near = wish.pos.distanceTo(t.pos);
		// An arrow in the back makes everybody angry.
		if (t.body.getLastHurtByMob() == wish.body && near < 18 && o.kind() != Camp.Kind.BACK) return wish;
		return switch (o.kind()) {
			case BED -> camps[1 - t.team].bed <= 0 || near < 11 ? wish : null;
			case BACK -> near < 3.4 ? wish : null;
			case HUNT -> wish;
			default -> {
				Vec3 at = point(t.team, o);
				yield at == null || wish.pos.distanceTo(at) < (o.kind() == Camp.Kind.DEFEND ? 24 : 16) || near < 7 ? wish : null;
			}
		};
	}

	/** The spot an order is about. */
	Vec3 point(int team, Camp.Order o) {
		return switch (o.kind()) {
			case FLAG -> flags.get(o.flag()).mid();
			case DEFEND -> camps[team].mid.add(-camps[team].sign() * 6, 0, 0);
			case BACK -> camps[team].mid.add(-camps[team].sign() * 5, 0, 0);
			case HOLD -> o.to();
			case HUNT -> o.whom().pos;
			case BED -> camps[1 - team].bedside();
		};
	}

	@Override
	Vec3 post(Troop t) {
		Camp c = camps[t.team];
		Camp.Order o = c.squads[duty(t).squad].order;
		if (o.kind() == Camp.Kind.HUNT && !o.whom().alive()) o = c.squads[duty(t).squad].order = new Camp.Order(Camp.Kind.HOLD, 0, o.whom().pos, null);
		if (o.kind() == Camp.Kind.BED) {
			if (camps[1 - t.team].bed > 0) return point(t.team, o);
			// No bed left to break, so the rest of them.
			Troop p = prey(t);
			return p == null ? null : p.pos;
		}
		Vec3 at = c.place(t, point(t.team, o), o.kind() == Camp.Kind.FLAG ? 4 : 3.6);
		if (field.ground((int) Math.floor(at.x) - field.mid.getX(), (int) Math.floor(at.z) - field.mid.getZ()).y < point(t.team, o).y - 4) return point(t.team, o);
		return at;
	}

	@Override
	Vec3 goal(Troop t) {
		if (!open()) return camps[t.team].place(t, camps[t.team].mid.add(-camps[t.team].sign() * 7, 0, 0), 3.5);
		Vec3 to = post(t);
		return to == null ? camps[t.team].mid : to;
	}

	@Override
	Field.Good wish(Troop t) {
		Camp.Duty d = duty(t);
		if (d.job.equals("self") || time() >= 0 && d.squad != 0) return null;
		// Nothing found for a while: iron is never wrong, and wood is everywhere.
		if (t.tries > 3) return t.tries % 2 == 0 ? Field.Good.IRON : Field.Good.WOOD;
		int[] s = camps[t.team].store;
		return switch (d.job) {
			case "wood" -> Field.Good.WOOD;
			case "gems" -> any(t, Field.Good.DIAMOND) && s[Camp.GEMS] <= 16 + s[Camp.GOLD] ? Field.Good.DIAMOND : any(t, Field.Good.LAPIS) && s[Camp.LAPIS] < 9 ? Field.Good.LAPIS : any(t, Field.Good.GOLD) ? Field.Good.GOLD : Field.Good.DIAMOND;
			case "loot" -> any(t, Field.Good.CHEST) ? Field.Good.CHEST : Field.Good.IRON;
			default -> Field.Good.IRON;
		};
	}

	@Override
	boolean fixed(BlockPos pos) {
		for (Camp c : camps) if (c.mid != null && c.belongs(pos)) return true;
		for (Flag f : flags) if (f.blocks.containsKey(pos)) return true;
		return prize.belongs(pos);
	}

	// ------------------------------------------------------------------ one tick

	@Override
	void play() {
		int now = match.runningTicks();
		if (curtain < 0) {
			for (Camp c : camps) {
				if (now % PAY == 0) pay(c);
				if (now % 20 == 9) c.mend();
				if (now % 100 == 50) guard(c);
				if (c.general != null) c.general.tick();
			}
			if (now % 10 == 0) {
				flags();
				crumble();
			}
			if (now % 20 == 11) flags.forEach(this::paint);
			casts();
			prize.tick();
			if (now % 10 == 5 && time() < -100) early();
			clock();
		}
		super.play();
		if (now % 10 == 0) for (ServerPlayer p : match.online()) report(p);
	}

	/** When everybody who commands is done preparing, nobody has to look at the clock. */
	private void early() {
		boolean all = false;
		for (Camp c : camps) {
			if (c.general != null) continue;
			if (!c.set) return;
			all = true;
		}
		if (all) prep += time() + 100 > 0 ? 0 : time() + 100;
	}

	/** Whoever has to go leaves his army to the computer until he is back. */
	private void guard(Camp c) {
		if (c.names.isEmpty()) return;
		boolean here = match.online().stream().anyMatch(p -> side(p) == c.team);
		if (here) c.general = null;
		else if (c.general == null) c.general = new General(c, true);
	}

	int income(Camp c) {
		int n = WAGE + c.level("wage") * 2;
		for (int i = 0; i < flags.size(); i++) if (flags.get(i).owner == c.team) n += prize.is("rich") && prize.flag == i ? 10 : 2;
		double much = switch (match.settings.get("wl_coins")) {
			case "few" -> 0.6;
			case "many" -> 2;
			default -> 1;
		};
		if (c.names.isEmpty()) much *= switch (match.settings.get("wl_ai")) {
			case "easy" -> 0.7;
			case "hard" -> 1.3;
			default -> 1;
		};
		return Math.max(1, (int) Math.round(n * much * (1 + 0.6 * behind(c))));
	}

	/** From 0 to 1, how much less a side has earned than the other one. */
	private float behind(Camp c) {
		int own = c.earned + 150, theirs = camps[1 - c.team].earned + 150;
		return Math.clamp((theirs / (float) own - 1.1F) * 1.6F, 0, 1);
	}

	private void pay(Camp c) {
		int n = income(c);
		c.coins += n;
		c.earned += n;
	}

	private void flags() {
		if (time() < 0) return;
		for (int i = 0; i < flags.size(); i++) {
			Flag f = flags.get(i);
			int red = 0, blue = 0;
			for (Troop t : around(f.mid(), RING + 2)) {
				if (Math.abs(t.pos.y - f.at.getY()) > 6 || t.pos.subtract(f.mid()).horizontalDistance() > RING) continue;
				if (t.team == 0) red++;
				else blue++;
			}
			int more = Math.clamp(red - blue, -4, 4);
			// Whoever takes it away has to pull it down first.
			if (more != 0) f.pull = Math.clamp(f.pull + more * 0.035F, -1, 1);
			else if (red == 0 && f.owner >= 0) f.pull += ((f.owner == 0 ? 1 : -1) - f.pull) * 0.05F;
			int owner = f.pull >= 0.999F ? 0 : f.pull <= -0.999F ? 1 : f.owner == 0 && f.pull <= 0 || f.owner == 1 && f.pull >= 0 ? -1 : f.owner;
			if (owner == f.owner) continue;
			f.owner = owner;
			paint(f);
			if (owner < 0) continue;
			camps[owner].coins += 15;
			camps[owner].taken++;
			news("white_banner", "lockout.warlord.news.flag", side(owner).getDisplayName(), Component.literal(String.valueOf((char) ('A' + i))));
			field.level.playSound(null, f.at, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.5F, 1.2F);
			field.level.sendParticles(ParticleTypes.FIREWORK, f.at.getX() + 0.5, f.at.getY() + 4, f.at.getZ() + 0.5, 40, 1, 1.5, 1, 0.1);
		}
	}

	/** Whoever holds all three flags doesn't even have to go there: the other bed falls to pieces by itself. */
	private void crumble() {
		int all = flags.getFirst().owner;
		if (all >= 0 && flags.stream().anyMatch(f -> f.owner != all)) return;
		if (all < 0 || time() < 0 || camps[1 - all].bed <= 0) return;
		Camp c = camps[1 - all];
		if (match.runningTicks() - c.crumbled > 20 * 30) {
			for (ServerPlayer p : match.online()) tell(p, "crumble", Integer.toString(c.team));
			news(c.team == 0 ? "red_bed" : "blue_bed", "lockout.warlord.news.crumble", side(all).getDisplayName(), side(c.team).getDisplayName());
		}
		c.crumbled = match.runningTicks();
		field.level.sendParticles(ParticleTypes.LARGE_SMOKE, c.bedside().x, c.bedside().y + 0.4, c.bedside().z, 5, 0.6, 0.2, 0.4, 0.01);
		camps[all].smashed += 0.25F;
		if (!c.hit(0.25F)) return;
		news("red_bed", "lockout.warlord.news.crumbled", side(c.team).getDisplayName());
		lose(c, true);
	}

	/** Ticks until the beds go by themselves, or -1. */
	private int fuse() {
		String s = match.settings.get("wl_beds");
		return s.equals("off") ? -1 : Integer.parseInt(s) * 1200;
	}

	private void clock() {
		int fuse = fuse(), t = time();
		if (fuse < 0 || t < 0) return;
		if (!burst && t >= fuse) {
			burst = true;
			news("tnt", "lockout.warlord.news.burst");
			for (Camp c : camps) if (c.bed > 0) lose(c, false);
			shout("burst", "");
		}
		int fire = fuse + 20 * 150;
		if (!burning && t >= fire) {
			burning = true;
			news("campfire", "lockout.warlord.news.burning");
			shout("burning", "");
		}
		// Nobody hides until the other one gets bored. Only around the middle flag it is not hot.
		if (burning && t % 40 == 0) for (Troop s : all) if (s.alive() && s.pos.subtract(flags.get(1).mid()).horizontalDistance() > 12) {
			s.body.hurtServer(field.level, field.level.damageSources().hotFloor(), 1 + (t - fire) / 1200F);
			field.level.sendParticles(ParticleTypes.FLAME, s.pos.x, s.pos.y + 0.1, s.pos.z, 4, 0.3, 0.1, 0.3, 0.01);
		}
	}

	@Override
	public float harm(LivingEntity victim, DamageSource source, float amount) {
		amount = super.harm(victim, source, amount);
		Troop v = bodies.get(victim), by = bodies.get(source.getEntity());
		if (v == null || amount <= 0) return amount;
		if (by != null) amount *= 1 + 0.15F * camps[by.team].level("sharp");
		return amount * (1 - 0.1F * camps[v.team].level("guard"));
	}

	@Override
	void fallen(Troop t, Troop by, Component how) {
		back = 20 * (20 - 4 * camps[t.team].level("back"));
		super.fallen(t, by, how);
		if (by != null && by.team != t.team) {
			// Whoever is behind gets more for it, so that one lost fight is not the whole round.
			int pay = 5 + Math.round(5 * behind(camps[by.team]));
			if (prize.is("blood")) pay *= 2;
			Camp.Duty d = duty(by), lost = duty(t);
			camps[by.team].kills++;
			// Whoever gets too good has a price on his head.
			if (++d.streak == 5) news("golden_sword", "lockout.warlord.news.streak", colored(by), d.streak);
			if (lost.streak >= 5) {
				pay += 25;
				news("gold_ingot", "lockout.warlord.news.bounty", colored(by), colored(t), 25);
			}
			camps[by.team].coins += pay;
			camps[by.team].earned += pay;
		}
		duty(t).streak = 0;
	}

	// ------------------------------------------------------------------ the shop

	/** What it costs now, with everybody who needs it, or -1 when there is nothing more. */
	int price(Camp c, Wares.Ware w, int squad) {
		if (w.shelf() == Wares.Shelf.GEAR) return w.price(w.id().equals("armor") ? c.squads[squad].armor : w.id().equals("weapon") ? c.squads[squad].weapon : 0);
		return w.price(c.level(w.id()));
	}

	/** @return what is in the way, or null when it has been bought */
	String buy(Camp c, String id, int squad) {
		Wares.Ware w = Wares.ALL.get(id);
		if (w == null || w.shelf() == Wares.Shelf.POWER || squad < 1 || squad > 3) return "lockout.warlord.no.what";
		int price = price(c, w, squad);
		if (price < 0) return "lockout.warlord.no.best";
		if (c.coins < price) return "lockout.warlord.no.coins";
		if (w.shelf() == Wares.Shelf.TROOP && all.stream().filter(t -> t.team == c.team && t.left()).count() >= Wares.MOST) return "lockout.warlord.no.room";
		List<Troop> men = army(c.team).stream().filter(t -> duty(t).squad == squad).toList();
		if (w.shelf() == Wares.Shelf.GEAR && !w.lasts() && men.isEmpty()) return "lockout.warlord.no.squad";
		c.coins -= price;
		switch (w.shelf()) {
			case GEAR -> gear(c, id, squad, men);
			case UPGRADE -> {
				c.levels.merge(id, 1, Integer::sum);
				if (id.equals("speed")) all.stream().filter(t -> t.team == c.team).forEach(this::speed);
				if (id.equals("bed")) {
					c.most += 50;
					if (c.bed > 0) c.bed += 50;
				}
			}
			default -> recruit(c, id, squad);
		}
		return null;
	}

	private void gear(Camp c, String id, int squad, List<Troop> men) {
		Camp.Squad s = c.squads[squad];
		if (id.equals("armor")) s.armor++;
		if (id.equals("weapon")) s.weapon++;
		boolean first = true;
		for (Troop t : men) {
			switch (id) {
				case "armor" -> Camp.armor(t, s.armor);
				case "weapon" -> t.pack.add(new ItemStack(s.weapon == 1 ? Items.IRON_SWORD : s.weapon == 2 ? Items.DIAMOND_SWORD : Items.NETHERITE_SWORD));
				case "bow" -> {
					if (t.pack.count(Items.BOW) == 0) t.pack.add(new ItemStack(Items.BOW));
					t.pack.add(new ItemStack(Items.ARROW, 24));
				}
				case "gapple" -> t.pack.add(new ItemStack(Items.GOLDEN_APPLE, 2));
				case "pearl" -> t.pack.add(new ItemStack(Items.ENDER_PEARL, 3));
				case "totem" -> t.pack.add(new ItemStack(Items.TOTEM_OF_UNDYING));
				case "food" -> t.pack.add(new ItemStack(Items.COOKED_BEEF, 6));
				case "mace" -> {
					// One of them is enough, and it is the best one.
					if (!first || !t.alive()) continue;
					t.pack.add(new ItemStack(Items.MACE));
					t.pack.add(new ItemStack(Items.WIND_CHARGE, 14));
				}
				default -> {
				}
			}
			first = false;
			if (!t.alive()) continue;
			t.sort();
			t.dress();
			field.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, t.pos.x, t.pos.y + 1, t.pos.z, 8, 0.3, 0.5, 0.3, 0);
			t.sound(SoundEvents.ARMOR_EQUIP_DIAMOND.value(), 0.6F, 1.1F);
		}
	}

	private void recruit(Camp c, String id, int squad) {
		int number = (int) all.stream().filter(t -> t.team == c.team).count();
		boolean beast = id.equals("iron_golem") || id.equals("ravager");
		int skill = Math.max(0, List.of("easy", "normal", "hard", "brutal").indexOf(match.settings.get("wl_level")));
		if (match.settings.get("wl_level").equals("mixed")) skill = 1 + random.nextInt(3);
		Troop t = beast ? new Beast(this, all.size(), c.team, number, id) : new Troop(this, all.size(), c.team, number, Role.of(id), skill);
		all.add(t);
		duty(t).squad = squad;
		assign(t, beast ? "self" : "iron");
		t.lives = c.bed > 0 && !beast ? 9999 : 0;
		equip(t);
		join(t);
		field.level.sendParticles(ParticleTypes.POOF, t.pos.x, t.pos.y + 1, t.pos.z, 20, 0.4, 0.7, 0.4, 0.03);
	}

	// ------------------------------------------------------------------ powers

	private static final int WAIT = 20 * 8;

	String cast(Camp c, String id, Vec3 at) {
		Wares.Ware w = Wares.ALL.get(id);
		if (w == null || w.shelf() != Wares.Shelf.POWER) return "lockout.warlord.no.what";
		if (!open()) return "lockout.warlord.no.truce";
		if (match.runningTicks() < c.ready.getOrDefault(id, 0)) return "lockout.warlord.no.wait";
		if (c.coins < w.price(0)) return "lockout.warlord.no.coins";
		if (at == null || !field.inside(at)) return "lockout.warlord.no.there";
		c.coins -= w.price(0);
		c.ready.put(id, match.runningTicks() + WAIT);
		casts.add(new Cast(id, c.team, at, match.runningTicks()));
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "cast");
		tag.putString("text", id);
		tag.putInt("team", c.team);
		tag.putDouble("x", at.x);
		tag.putDouble("y", at.y);
		tag.putDouble("z", at.z);
		match.effect("warlord_note", tag);
		return null;
	}

	/** They all give a moment to run away. */
	private void casts() {
		casts.removeIf(k -> {
			int age = match.runningTicks() - k.from;
			ServerLevel w = field.level;
			Vec3 at = k.at;
			switch (k.id) {
				case "heal" -> {
					if (age % 10 == 0) {
						for (Troop t : around(at, 6)) if (t.team == k.team) t.body.heal(2);
						w.sendParticles(ParticleTypes.HEART, at.x, at.y + 1.4, at.z, 9, 2.6, 0.7, 2.6, 0);
						if (age == 0) w.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4F, 1.4F);
					}
					return age >= 100;
				}
				case "rage" -> {
					for (Troop t : around(at, 7)) if (t.team == k.team) {
						t.body.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 15, 1));
						t.body.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 15, 0));
						w.sendParticles(ParticleTypes.ANGRY_VILLAGER, t.pos.x, t.pos.y + 2, t.pos.z, 3, 0.3, 0.2, 0.3, 0);
					}
					w.playSound(null, at.x, at.y, at.z, SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.4F, 1.2F);
					return true;
				}
				case "freeze" -> {
					if (age < 12) return false;
					for (Troop t : around(at, 6)) if (t.team != k.team) {
						t.body.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20 * 7, 3));
						t.body.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20 * 7, 0));
						t.body.setTicksFrozen(260);
					}
					w.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 1, at.z, 160, 3.2, 1, 3.2, 0.05);
					w.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_HURT_FREEZE, SoundSource.PLAYERS, 1.6F, 0.7F);
					noise(at, Blocks.GLASS, 1.4F, 0.6F);
					return true;
				}
				case "bolt" -> {
					if (age < 10) return false;
					fate.bolt(w, at);
					for (Troop t : around(at, 3)) if (t.team != k.team) t.body.hurtServer(w, w.damageSources().lightningBolt(), 7);
					return true;
				}
				case "wall" -> {
					Vec3 to = camps[1 - k.team].mid.subtract(camps[k.team].mid);
					boolean across = Math.abs(to.x) > Math.abs(to.z);
					for (int i = -4; i <= 4; i++) for (int y = 0; y < 3; y++) {
						BlockPos p = BlockPos.containing(at).offset(across ? 0 : i, y, across ? i : 0);
						if (y == 0) for (int down = 0; down < 4 && w.getBlockState(p.below()).canBeReplaced(); down++) w.setBlock(p = p.below(), Blocks.BRICKS.defaultBlockState(), 3);
						BlockPos q = BlockPos.containing(at).offset(across ? 0 : i, y, across ? i : 0);
						if (w.getBlockState(q).canBeReplaced() && w.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(q)).isEmpty()) w.setBlock(q, Blocks.BRICKS.defaultBlockState(), 3);
					}
					noise(at, Blocks.BRICKS, 1.8F, 0.6F);
					w.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 1, at.z, 40, across ? 0.5 : 3, 1, across ? 3 : 0.5, 0.02);
					return true;
				}
				case "crate" -> {
					fate.crate(w, at);
					return true;
				}
				case "tnt" -> {
					if (age % 6 == 0) fate.tnt(w, at.add(random.nextDouble() * 6 - 3, 11, random.nextDouble() * 6 - 3), 34);
					return age >= 30;
				}
				case "meteors" -> {
					if (age % 9 == 0) fate.meteor(w, at.add(random.nextDouble() * 10 - 5, 0, random.nextDouble() * 10 - 5));
					return age >= 80;
				}
				default -> {
					return true;
				}
			}
		});
	}

	// ------------------------------------------------------------------ what the people say

	/** What somebody means who points there: an enemy, a flag, a bed, or simply that place. */
	Camp.Order meant(int team, Troop star, Vec3 at) {
		if (star != null && star.team != team) return new Camp.Order(Camp.Kind.HUNT, 0, null, star);
		if (at.distanceTo(camps[1 - team].bedside()) < 9) return Camp.Order.of("bed");
		if (at.distanceTo(camps[team].bedside()) < 9) return Camp.Order.of("defend");
		if (prize.is("drop") && at.subtract(prize.at).horizontalDistance() < 6) return new Camp.Order(Camp.Kind.HOLD, 0, prize.at, null);
		for (int i = 0; i < flags.size(); i++) if (at.subtract(flags.get(i).mid()).horizontalDistance() < 7) return Camp.Order.of("flag" + i);
		return new Camp.Order(Camp.Kind.HOLD, 0, at, null);
	}

	/** @param squad 1 to 3, or 0 for all three */
	void order(Camp c, int squad, Camp.Order o) {
		for (int i = 1; i <= 3; i++) if (squad == 0 || squad == i) c.squads[i].order = o;
		for (Troop t : all) if (t.team == c.team && t.alive() && (squad == 0 ? duty(t).squad > 0 : duty(t).squad == squad)) {
			t.foe = null;
			t.errand = null;
		}
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		if (!match.state().isPlaying()) return false;
		String what = action.action(), target = action.target();
		// Whoever plays cannot stop the clock or throw things around for nothing.
		if (what.equals("show_tool") || what.equals("show_time")) return false;
		if (!what.startsWith("wl_")) return super.onAction(player, data, action);
		int side = side(player);
		if (side < 0 || curtain >= 0) return false;
		Camp c = camps[side];
		switch (what) {
			case "wl_plan" -> {
				if (Wares.PLANS.contains(target)) plan(c, target);
			}
			case "wl_job", "wl_squad" -> {
				for (String s : target.split(",", 40)) {
					Troop t = number(s, side);
					if (t == null) continue;
					if (what.equals("wl_squad")) duty(t).squad = Math.clamp(action.value(), t instanceof Beast ? 1 : 0, 3);
					else if (!(t instanceof Beast)) assign(t, Wares.JOBS.get(Math.clamp(action.value(), 0, Wares.JOBS.size() - 1)));
				}
			}
			case "wl_ready" -> c.set = time() < 0 && !c.set;
			case "wl_order" -> {
				if (Wares.ORDERS.contains(target)) order(c, Math.clamp(action.value(), 0, 3), Camp.Order.of(target));
			}
			case "wl_point" -> {
				Star star = fate.pointed(player);
				Vec3 at = star == null ? fate.aim(player) : star.at();
				if (field.inside(at)) say(player, c, Math.clamp(action.value(), 0, 3), meant(side, star instanceof Troop t ? t : null, floor(at)));
			}
			case "wl_map", "wl_fly" -> {
				String[] at = target.split(":");
				if (at.length != 2 || !at[0].matches("-?\\d{1,4}") || !at[1].matches("-?\\d{1,4}")) return false;
				Vec3 to = field.ground(Integer.parseInt(at[0]), Integer.parseInt(at[1]));
				if (what.equals("wl_fly")) {
					if (player.getCamera() != player) player.setCamera(player);
					player.teleportTo(field.level, to.x, Math.max(to.y, field.mid.getY()) + 13, to.z + 11, java.util.Set.of(), 180, 48, true);
				} else if (field.inside(to)) say(player, c, Math.clamp(action.value(), 0, 3), meant(side, null, to));
			}
			case "wl_buy" -> {
				String no = buy(c, target, action.value());
				if (no != null) match.deny(player, no);
				else match.sound(player, SoundEvents.VILLAGER_YES, 0.7F, 1.2F);
			}
			case "wl_cast" -> {
				Star star = fate.pointed(player);
				String no = cast(c, target, floor(star == null ? fate.aim(player) : star.at()));
				if (no != null) match.deny(player, no);
			}
			default -> {
				return false;
			}
		}
		for (ServerPlayer p : match.online()) if (side(p) == side) report(p);
		return false;
	}

	/** The ground below that, unless it is far down. */
	private Vec3 floor(Vec3 at) {
		for (int i = 0; i < 12; i++) if (!field.level.getBlockState(BlockPos.containing(at.x, at.y - i - 0.2, at.z)).getCollisionShape(field.level, BlockPos.containing(at.x, at.y - i - 0.2, at.z)).isEmpty()) return new Vec3(at.x, Math.floor(at.y - i - 0.2) + 1, at.z);
		return at;
	}

	private void say(ServerPlayer p, Camp c, int squad, Camp.Order o) {
		order(c, squad, o);
		tell(p, "order", squad + ":" + o.id());
	}

	private Troop number(String s, int side) {
		if (!s.matches("\\d{1,4}")) return null;
		int i = Integer.parseInt(s);
		return i < all.size() && all.get(i).team == side ? all.get(i) : null;
	}

	// ------------------------------------------------------------------ for the screens

	private void report(ServerPlayer p) {
		int side = side(p);
		CompoundTag tag = new CompoundTag();
		tag.putInt("side", side);
		tag.putInt("prep", Math.max(0, -time()));
		tag.putInt("fuse", burst || fuse() < 0 ? -1 : fuse() - Math.max(0, time()));
		tag.putBoolean("burning", burning);
		ListTag camp = new ListTag();
		for (Camp c : camps) {
			CompoundTag t = new CompoundTag();
			t.putFloat("bed", c.bed);
			t.putInt("most", c.most);
			t.putInt("alive", (int) all.stream().filter(o -> o.team == c.team && o.alive()).count());
			t.putBoolean("crumbles", match.runningTicks() - c.crumbled < 20);
			t.putInt("away", (int) all.stream().filter(o -> o.team == c.team && !o.alive() && o.left()).count());
			t.putString("names", String.join(", ", c.names));
			t.putBoolean("set", c.set || c.general != null);
			if (c.mid != null) t.putIntArray("at", new int[]{c.foot.getX(), c.foot.getY(), c.foot.getZ()});
			camp.add(t);
		}
		tag.put("camps", camp);
		tag.put("prize", prize.report());
		int[] f = new int[flags.size() * 5];
		for (int i = 0; i < flags.size(); i++) {
			Flag g = flags.get(i);
			f[i * 5] = g.owner;
			f[i * 5 + 1] = Math.round(g.pull * 100);
			f[i * 5 + 2] = g.at.getX();
			f[i * 5 + 3] = g.at.getY();
			f[i * 5 + 4] = g.at.getZ();
		}
		tag.putIntArray("flags", f);
		tag.putIntArray("mid", new int[]{field.mid.getX(), field.mid.getZ(), field.reach});
		// Everybody: side, squad and job of the own ones, health, place, entity.
		int[] men = new int[all.size() * 5];
		ListTag roles = new ListTag();
		for (int i = 0; i < all.size(); i++) {
			Troop t = all.get(i);
			Camp.Duty d = duty(t);
			boolean own = t.team == side;
			men[i * 5] = t.team | (t.dead ? 2 : 0) | (t.alive() ? 4 : 0) | (own ? d.squad << 3 | Math.max(0, Wares.JOBS.indexOf(d.job)) << 5 : 0) | t.skill << 9;
			men[i * 5 + 1] = Math.round(t.health() * 100) | (t.alive() ? 0 : t.away) << 8;
			men[i * 5 + 2] = (int) Math.floor(t.pos.x);
			men[i * 5 + 3] = (int) Math.floor(t.pos.z);
			men[i * 5 + 4] = t.alive() ? t.body.getId() : -1;
			roles.add(StringTag.valueOf(t.role()));
		}
		tag.putIntArray("men", men);
		tag.put("roles", roles);
		if (side >= 0) {
			Camp c = camps[side];
			tag.putInt("coins", c.coins);
			tag.putInt("income", income(c));
			tag.putIntArray("store", c.store.clone());
			tag.putInt("walls", c.walled());
			CompoundTag levels = new CompoundTag();
			c.levels.forEach(levels::putInt);
			tag.put("levels", levels);
			CompoundTag ready = new CompoundTag();
			c.ready.forEach((k, v) -> {
				if (v > match.runningTicks()) ready.putInt(k, v - match.runningTicks());
			});
			tag.put("ready", ready);
			ListTag squads = new ListTag();
			for (Camp.Squad s : c.squads) {
				CompoundTag t = new CompoundTag();
				int number = squads.size();
				t.putInt("fights", (int) all.stream().filter(m -> m.team == side && m.alive() && m.foe != null && duty(m).squad == number).count());
				t.putInt("armor", s.armor);
				t.putInt("weapon", s.weapon);
				t.putString("order", s.order.id());
				Vec3 at = point(side, s.order);
				t.putIntArray("at", new int[]{(int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z)});
				if (s.order.kind() == Camp.Kind.HUNT) t.putInt("whom", s.order.whom().id);
				squads.add(t);
			}
			tag.put("squads", squads);
		}
		match.effect(p, "warlord", tag);
		if (mapped.putIfAbsent(p.getUUID(), true) == null) map(p);
	}

	/** The whole place from above, as a map in the game would show it. */
	private void map(ServerPlayer p) {
		if (picture == null) {
			cells = 128;
			picture = new int[cells * cells];
			double step = field.reach * 2.0 / cells;
			int[] before = new int[cells];
			for (int z = 0; z < cells; z++) for (int x = 0; x < cells; x++) {
				int wx = field.mid.getX() - field.reach + (int) (x * step), wz = field.mid.getZ() - field.reach + (int) (z * step);
				int y = field.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, wx, wz) - 1;
				BlockPos at = new BlockPos(wx, y, wz);
				var color = y < 22 ? net.minecraft.world.level.material.MapColor.NONE : field.level.getBlockState(at).getMapColor(field.level, at);
				int shade = z == 0 || y == before[x] ? 220 : y > before[x] ? 255 : 180;
				before[x] = y;
				int c = color.col;
				picture[z * cells + x] = color == net.minecraft.world.level.material.MapColor.NONE ? 0 : 0xFF000000 | (c >> 16 & 255) * shade / 255 << 16 | (c >> 8 & 255) * shade / 255 << 8 | (c & 255) * shade / 255;
			}
		}
		CompoundTag tag = new CompoundTag();
		tag.putInt("size", cells);
		tag.putIntArray("data", picture);
		match.effect(p, "warlord_map", tag);
	}

	/** His plan is whatever his commander has told him. */
	@Override
	void more(CompoundTag tag, Star s) {
		super.more(tag, s);
		if (!(s instanceof Troop t)) return;
		Camp.Duty d = duty(t);
		tag.putString("plan", "wl_" + (time() < 0 || d.squad == 0 ? "job_" + d.job : camps[t.team].squads[d.squad].order.id()));
	}

	@Override
	void tell(CompoundTag tag) {
		super.tell(tag);
		tag.putString("kind", "warlord");
		for (int i = 0; i < 2; i++) {
			Camp c = camps[i];
			tag.putString("names" + i, String.join(", ", c.names));
			int dug = 0;
			for (int n : c.brought) dug += n;
			tag.putIntArray("sums" + i, new int[]{c.kills, c.earned, c.taken, Math.round(c.smashed), dug, c.prizes});
		}
	}

	@Override
	public void onLeave(ServerPlayer player) {
		super.onLeave(player);
		mapped.remove(player.getUUID());
	}

	@Override
	public void enter(GameState state) {
		super.enter(state);
		if (state == GameState.RUNNING) news("writable_book", "lockout.warlord.news.start");
	}
}
