package dev.lockout.mole;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fills the shift when there are too few players: walks to its work, does it, is afraid of dead bodies and votes for
 * whom it has seen. When it is the mole itself it waits for somebody who is alone.
 */
final class Apprentice {
	static final String[] NAMES = {"Emil", "Frieda", "Karl", "Ida", "Oskar", "Hilde", "Anton", "Greta"};
	private static final String[] FACES = {"kai", "alex", "steve", "zuri", "efe", "noor", "ari", "sunny"};
	private static final double WALK = 0.2, RUN = 0.27;

	final Miner me;
	final Mannequin body;
	private final MoleMode mode;
	/** Whom it is after, as a mole, for how long, and how much longer than necessary it waits. */
	private Miner prey;
	private int preyUntil, patience;
	/** How sure it is that somebody is a mole. */
	final Map<Miner, Double> suspicion = new HashMap<>();
	Miner saw;
	private MoleMode.Body found;
	private int reportAt = -1;
	private List<Vec3> way = List.of();
	private int at, work, rest, stuck;
	private Quest quest;
	private Runnable then;
	private boolean hurry;
	private int help = -1, helpAt;
	private Vec3 spot = Vec3.ZERO;
	/** Where it last had something to do, for the talk at the table. */
	String told = "plaza";

	Apprentice(MoleMode mode, Miner me, int face) {
		this.mode = mode;
		this.me = me;
		ServerLevel level = mode.level();
		body = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.EVENT);
		body.setComponent(DataComponents.PROFILE, face(face));
		body.setHideDescription(true);
		body.setNoGravity(true);
		body.setPermanentlyInvulnerable(true);
		body.setSilent(true);
		body.setCustomName(Component.literal(me.name));
		body.setCustomNameVisible(true);
		rest = 30 + mode.random.nextInt(60);
	}

	static ResolvableProfile face(int number) {
		CompoundTag tag = new CompoundTag();
		tag.putString("texture", "minecraft:entity/player/wide/" + FACES[Math.floorMod(number, FACES.length)]);
		return ResolvableProfile.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
	}

	void put(Vec3 local, float yaw) {
		spot = local;
		Vec3 p = Town.vec(local.x, local.y, local.z);
		body.snapTo(p.x, p.y, p.z, yaw, 0);
		body.setYHeadRot(yaw);
		body.setYBodyRot(yaw);
		way = List.of();
		then = null;
		quest = null;
		help = -1;
		rest = 20 + mode.random.nextInt(50);
		body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
	}

	Vec3 spot() {
		return spot;
	}

	private boolean walk(double x, double y, double z, boolean fast, Runnable arrived) {
		int[] from = mode.nav.near(spot.x, spot.y, spot.z, 1), to = mode.nav.near(x, y, z, 2);
		List<Vec3> path = mode.nav.path(from, to);
		if (path == null) {
			rest = 40;
			return false;
		}
		way = path;
		at = 0;
		hurry = fast;
		then = arrived;
		return true;
	}

	void tick() {
		if (!me.alive) return;
		// The carts in the mine would carry them off.
		if (body.isPassenger()) body.stopRiding();
		if (reportAt >= 0 && mode.now() >= reportAt && found != null) {
			reportAt = -1;
			MoleMode.Body corpse = found;
			found = null;
			if (!corpse.gone()) walk(corpse.at().x, corpse.at().y, corpse.at().z, true, () -> mode.report(me, corpse));
		}
		if (me.mole && prowl()) return;
		if (at < way.size()) {
			step();
			return;
		}
		if (then != null) {
			Runnable now = then;
			then = null;
			now.run();
			return;
		}
		if (work > 0) {
			if (--work % 7 == 0) body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			if (work == 0) {
				body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				if (quest != null && !quest.finished()) mode.works.complete(me, quest);
				quest = null;
				rest = 15 + mode.random.nextInt(35);
			}
			return;
		}
		if (help >= 0) {
			assist();
			return;
		}
		if (rest > 0) {
			rest--;
			if (rest % 23 == 0) turn(body.getYRot() + (mode.random.nextFloat() - 0.5F) * 120, 0);
			return;
		}
		next();
	}

	private void step() {
		Vec3 goal = way.get(at), to = goal.subtract(spot);
		double speed = hurry ? RUN : WALK, far = Math.hypot(to.x, to.z);
		if (far < speed) {
			spot = goal;
			at++;
		} else {
			Vec3 next = spot.add(to.x / far * speed, 0, to.z / far * speed);
			// Something that was not there when the way was planned, a shut door or fallen rock.
			if (!mode.free(Town.vec(goal.x, goal.y, goal.z))) {
				if (++stuck > 60) {
					stuck = 0;
					way = List.of();
					then = null;
					rest = 30;
				}
				return;
			}
			stuck = 0;
			// Up first and then over the edge, down only behind it.
			double y = spot.y + Math.clamp(goal.y - spot.y, -0.3, 0.25);
			spot = new Vec3(next.x, y, next.z);
			turn((float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0);
		}
		Vec3 p = Town.vec(spot.x, spot.y, spot.z);
		body.setSprinting(hurry);
		body.setPos(p.x, p.y, p.z);
	}

	private void turn(float yaw, float pitch) {
		float now = body.getYRot(), by = net.minecraft.util.Mth.wrapDegrees(yaw - now);
		float to = now + Math.clamp(by, -28, 28);
		body.setYRot(to);
		body.setXRot(pitch);
		body.setYHeadRot(to);
		body.setYBodyRot(to);
	}

	void look(Vec3 target) {
		Vec3 d = target.subtract(body.getEyePosition());
		turn((float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
	}

	private void next() {
		quest = me.open();
		if (quest == null) {
			// Everything done: strolls around, preferably where others are.
			List<Miner> others = mode.miners.stream().filter(m -> m != me && m.here()).toList();
			if (others.isEmpty()) return;
			Vec3 p = Town.local(others.get(mode.random.nextInt(others.size())).body().position());
			walk(p.x + mode.random.nextInt(9) - 4, p.y, p.z + mode.random.nextInt(9) - 4, false, () -> rest = 60 + mode.random.nextInt(100));
			return;
		}
		Quest q = quest;
		int[] place = q.now().places()[mode.random.nextInt(q.now().places().length)];
		if (!walk(place[0], place[1], place[2], false, () -> begin(q, place))) quest = null;
	}

	private void begin(Quest q, int[] place) {
		told = Town.room(body.position().add(0, 0.2, 0)).id();
		if (q.finished()) return;
		quest = q;
		work = q.now().kind().equals("wait") ? 300 : 280 + 50 * Math.min(8, q.now().goal());
		body.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Works.item(switch (q.now().kind()) {
			case "mine" -> "iron_pickaxe";
			case "shear" -> "shears";
			case "fish" -> "fishing_rod";
			case "vermin" -> "iron_sword";
			case "shoot" -> "bow";
			case "dig" -> "brush";
			case "candles" -> "flint_and_steel";
			default -> q.now().item();
		})));
		look(Town.vec(place).add(0, 0.6, 0));
	}

	// ---- trouble

	/** Something is broken and this one goes there. */
	void call(int place) {
		if (!me.alive || help >= 0 || me.mole && mode.random.nextInt(3) > 0) return;
		help = place;
		helpAt = -1;
		way = List.of();
		then = null;
		work = 0;
		quest = null;
	}

	private void assist() {
		List<int[]> places = mode.sabotage.places();
		if (places.isEmpty()) {
			help = -1;
			rest = 20;
			return;
		}
		int[] goal = places.get(Math.min(help, places.size() - 1));
		if (spot.distanceTo(new Vec3(goal[0], goal[1], goal[2])) > 3.2) {
			if (!walk(goal[0], goal[1], goal[2], true, () -> helpAt = mode.now() + 25)) help = -1;
			return;
		}
		if (mode.now() < helpAt) return;
		body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
		int[][] both = mode.sabotage.is("boiler") ? Town.RELIEF : Town.FANS;
		mode.sabotage.help(me, java.util.Arrays.equals(goal, both[1]) ? 1 : 0);
		helpAt = mode.now() + 26;
	}

	/** It has seen somebody being killed. */
	void witness(Miner killer, MoleMode.Body corpse) {
		saw = killer;
		suspicion.merge(killer, 5.0, Double::sum);
		notice(corpse, 34 + mode.random.nextInt(30));
	}

	void notice(MoleMode.Body corpse, int ticks) {
		if (found != null || me.mole && mode.random.nextInt(4) > 0) return;
		found = corpse;
		reportAt = mode.now() + ticks;
		work = 0;
		rest = ticks;
		way = List.of();
		then = null;
	}

	// ---- as a mole

	/** Looks around all the time while it pretends to work. @return true when it has struck */
	private boolean prowl() {
		int now = mode.now();
		if (now % 20 == 0 && now >= mode.sabotage.readyAt + 160 && mode.random.nextInt(11) == 0) {
			List<String> ideas = dev.lockout.core.Settings.MOLE_SABOTAGES.stream().filter(s -> !s.equals("doors") && mode.on("mo_s_" + s)).toList();
			if (!ideas.isEmpty()) mode.sabotage.start(ideas.get(mode.random.nextInt(ideas.size())), "");
		}
		if (now < me.killAt + patience || help >= 0) return false;
		if (prey != null) {
			if (!prey.here() || prey.net >= 0 || now > preyUntil) {
				prey = null;
				patience += 80;
				return false;
			}
			if (prey.body().position().distanceTo(body.position()) < mode.reach() && lonely(prey) && mode.sees(body, prey.body(), 6)) {
				way = List.of();
				then = null;
				patience = 60 + mode.random.nextInt(200);
				if (mode.kill(me, prey)) rest = 50;
				prey = null;
				return true;
			}
			// They do not stand still, so the way is planned again and again.
			if (now % 25 == 0) follow();
			return false;
		}
		if (now % 20 != 0) return false;
		double near = 46;
		for (Miner m : mode.miners) {
			if (!m.here() || m.mole || m.net >= 0) continue;
			double far = m.body().position().distanceTo(body.position());
			if (far < near && lonely(m)) {
				near = far;
				prey = m;
			}
		}
		if (prey == null) return false;
		preyUntil = now + 20 * 25;
		work = 0;
		rest = 0;
		quest = null;
		body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		follow();
		return false;
	}

	private void follow() {
		Vec3 p = Town.local(prey.body().position());
		if (!walk(p.x, p.y, p.z, body.position().distanceTo(prey.body().position()) > 14, () -> rest = 1)) preyUntil = 0;
	}

	private boolean lonely(Miner prey) {
		for (Miner m : mode.miners) if (m != me && m != prey && !m.mole && m.here() && mode.sees(m.body(), prey.body(), 18)) return false;
		return true;
	}

	/** Whom it wants to be rid of, or {@link Meeting#SKIP}. */
	int choose(Meeting meeting) {
		Miner best = null;
		double most = me.mole ? 0.2 : 0.75;
		for (Miner m : meeting.seats) {
			if (m == me || !m.alive || me.mole && m.mole) continue;
			double sure = suspicion.getOrDefault(m, 0.0) + mode.random.nextDouble() * (me.mole ? 0.9 : 0.8);
			if (sure > most) {
				most = sure;
				best = m;
			}
		}
		return best == null ? Meeting.SKIP : best.index;
	}
}
