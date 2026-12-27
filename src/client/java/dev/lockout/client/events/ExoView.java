package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.core.Grips;
import dev.lockout.core.Tendril;
import dev.lockout.events.Exoskeleton;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The exoskeleton on every screen. The server says what an arm has to do; how it gets there, bends, strikes and lets go happens here. */
public final class ExoView {
	private static final int CLAW = 0, DRILL = 1, BLOCK = 2, WEAPON = 3;
	private static final int CYAN = 0xFF58E6FF, AMBER = 0xFFFFA63C;

	private enum Task {IDLE, GRIP, CARRY, DRILL, READY, STRIKE, FOLD}

	private record Edge(Vec3 low, Vec3 high, float when) {
	}

	private static final class Arm {
		final Tendril hose = new Tendril();
		Task task = Task.IDLE;
		/** When the task began, and how long the hand is on its way to its new place. */
		float since, way = 6;
		/** Where the hand was before, seen from the body, and which way it pointed. */
		Vec3 from = Vec3.ZERO, fromDir = new Vec3(0, 1, 0), fromSide = new Vec3(0, 0, 1), bump = Vec3.ZERO;
		/** The hand now, in the world, the way it points and its upper side. */
		Vec3 tip = Vec3.ZERO, dir = new Vec3(0, 1, 0), side = new Vec3(0, 0, 1);
		/** What the task is about. */
		Vec3 goal = Vec3.ZERO, face = Vec3.ZERO, aim = Vec3.ZERO, ahead = Vec3.ZERO;
		int kind, other = -1;
		boolean arrived, hit;
		int tool = CLAW, next = CLAW;
		float grown = 1, open = 0.4F, turn, spin, want = 0.4F, load;
		ItemStackRenderState look, nextLook;
		final ArrayDeque<Edge> trail = new ArrayDeque<>();
	}

	private static final class Rig {
		final Arm[] arms = new Arm[Exoskeleton.ARMS];
		final float born;
		float folded = -1, yaw, last, open, turn, work, seen = -100;
		boolean walks, fights;
		int heard;
		Vec3 at, speed = Vec3.ZERO;
		/** The back of the body as it was really drawn, from the feet. */
		Matrix4f back;
		float hand;
		float noise = -10;

		Rig(Vec3 at, float now) {
			this.at = at;
			born = last = now;
			for (int i = 0; i < arms.length; i++) arms[i] = new Arm();
		}
	}

	private record Impact(Vec3 at, float when, boolean heavy) {
	}

	/** What the drawing of a body has to know. */
	private record Gear(Rig rig, int entity, float time, boolean air) {
	}

	private static final Map<Integer, Rig> RIGS = new HashMap<>();
	private static final List<Impact> IMPACTS = new ArrayList<>();
	private static final RenderStateDataKey<Gear> GEAR = RenderStateDataKey.create(() -> "lockout exoskeleton");
	private static final RandomSource RANDOM = RandomSource.create();

	private ExoView() {
	}

	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Backpack(avatar));
		});
	}

	static void clear() {
		RIGS.clear();
		IMPACTS.clear();
		ExoMotion.stop();
	}

	static boolean any() {
		return !RIGS.isEmpty();
	}

	private static Rig own() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p == null ? null : RIGS.get(p.getId());
	}

	/** Whether an arm of the own backpack has nothing to do for the server, so that it can hold on to something. */
	static boolean spare(int arm) {
		Rig r = own();
		if (r == null || r.folded >= 0) return false;
		Task t = r.arms[arm].task;
		return t == Task.IDLE || t == Task.GRIP;
	}

	static boolean worn() {
		Rig r = own();
		return r != null && r.folded < 0;
	}

	/** Whether the own arms are just putting something somewhere. */
	static boolean builds() {
		Rig r = own();
		if (r != null) for (Arm a : r.arms) if (a.task == Task.CARRY) return true;
		return false;
	}

	static void hints(List<EventKeys.Hint> list) {
		if (!worn()) return;
		var o = Minecraft.getInstance().options;
		if (ExoMotion.walks()) {
			list.add(new EventKeys.Hint(o.keyUp, "exo_swing"));
			list.add(new EventKeys.Hint(o.keyJump, "up"));
			list.add(new EventKeys.Hint(o.keyShift, "exo_down"));
		} else {
			list.add(new EventKeys.Hint(o.keyShift, "exo_walk"));
			list.add(new EventKeys.Hint(o.keyUse, "exo_build"));
		}
		Rig r = own();
		list.add(new EventKeys.Hint(Keys.SKILL, r != null && r.fights ? "exo_peace" : "exo_fight"));
	}

	// ------------------------------------------------------------------ messages

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (!what.equals("exo") && !what.startsWith("exo_")) return false;
		int id = tag.getIntOr("entity", -1);
		ClientLevel level = Minecraft.getInstance().level;
		Entity e = level == null ? null : level.getEntity(id);
		Rig r = RIGS.get(id);
		if (what.equals("exo")) {
			boolean mine = e == Minecraft.getInstance().player;
			if (!tag.getBooleanOr("on", false)) {
				if (r != null) fold(e, r, now);
				if (mine) ExoMotion.stop();
				return true;
			}
			if (e == null) return true;
			if (r == null || r.folded >= 0) {
				RIGS.put(id, r = new Rig(e.position(), now));
				HardwareView.play(e, "exo.deploy", 0.9F, 1);
			}
			r.heard = 0;
			if (!mine && r.walks && !tag.getBooleanOr("walks", false)) for (Arm a : r.arms) if (a.task == Task.GRIP) start(r, a, Task.IDLE, now, 7);
			r.walks = tag.getBooleanOr("walks", false);
			r.fights = tag.getBooleanOr("fights", false);
			return true;
		}
		if (what.equals("exo_land")) {
			if (e != null && e == Minecraft.getInstance().player) ExoMotion.land();
			return true;
		}
		int arm = tag.getIntOr("arm", -1);
		if (r == null || e == null || r.folded >= 0 || arm < 0 || arm >= Exoskeleton.ARMS) return true;
		Arm a = r.arms[arm];
		Direction face = Direction.from3DDataValue(tag.getIntOr("face", 1));
		if (e == Minecraft.getInstance().player && !what.equals("exo_idle")) ExoMotion.lose(arm);
		switch (what) {
			case "exo_idle", "exo_free" -> {
				if (a.task != Task.IDLE && (what.equals("exo_idle") || a.task == Task.GRIP)) start(r, a, Task.IDLE, now, 7);
				if (a.tool != CLAW || a.next != CLAW) tool(a, CLAW, null);
			}
			case "exo_grip" -> {
				if (at != null && (a.task != Task.GRIP || a.goal.distanceToSqr(at) > 0.01)) grip(r, a, at, Vec3.atLowerCornerOf(face.getUnitVec3i()), now);
			}
			case "exo_build" -> {
				if (at == null) return true;
				start(r, a, Task.CARRY, now, Exoskeleton.CARRY);
				a.goal = at;
				a.face = Vec3.ZERO;
				tool(a, BLOCK, look(stack(tag, level), ItemDisplayContext.NONE, level));
				a.grown = 0.25F;
				a.tool = BLOCK;
				a.look = a.nextLook;
				servo(e, r, now, 1.15F);
			}
			case "exo_drill" -> {
				if (at == null) return true;
				start(r, a, Task.DRILL, now, a.task == Task.DRILL ? 3 : Exoskeleton.SWING_OUT);
				a.face = Vec3.atLowerCornerOf(face.getUnitVec3i());
				a.goal = at.add(a.face.scale(0.5));
				tool(a, DRILL, null);
				servo(e, r, now, 0.9F);
			}
			case "exo_weapon" -> {
				ItemStack s = stack(tag, level);
				if (a.task != Task.READY && a.task != Task.STRIKE) start(r, a, Task.READY, now, 7 + arm);
				ItemStackRenderState look = s.isEmpty() ? null : look(s, ItemDisplayContext.GUI, level);
				if (look == null) tool(a, CLAW, null);
				else if (a.next == WEAPON) a.look = a.nextLook = look;
				else tool(a, WEAPON, look);
			}
			case "exo_strike" -> {
				start(r, a, Task.STRIKE, now, 3);
				a.kind = tag.getIntOr("kind", 0);
				a.other = tag.getIntOr("other", -1);
				a.trail.clear();
				Entity prey = level.getEntity(a.other);
				a.aim = prey == null ? e.getEyePosition().add(e.getLookAngle().scale(3)) : prey.getBoundingBox().getCenter();
				a.ahead = a.aim.subtract(e.position().add(0, 1.3, 0)).normalize();
				if (now - r.noise > 1.5F) {
					r.noise = now;
					HardwareView.play(e, "exo.whoosh", 0.55F, 0.8F + RANDOM.nextFloat() * 0.45F);
				}
			}
			default -> {
			}
		}
		return true;
	}

	private static ItemStack stack(CompoundTag tag, ClientLevel level) {
		return tag.read("item", ItemStack.CODEC, level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
	}

	private static ItemStackRenderState look(ItemStack stack, ItemDisplayContext how, ClientLevel level) {
		if (stack.isEmpty()) return null;
		ItemStackRenderState state = new ItemStackRenderState();
		Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, how, level, null, 0);
		return state;
	}

	private static void tool(Arm a, int tool, ItemStackRenderState look) {
		a.next = tool;
		a.nextLook = look;
	}

	private static void servo(Entity e, Rig r, float now, float pitch) {
		if (now - r.noise < 2.5F) return;
		r.noise = now;
		HardwareView.play(e, "exo.servo", 0.13F, pitch + RANDOM.nextFloat() * 0.25F - 0.12F);
	}

	/** Every new task begins where the hand is right now, and it gets there in a bow. */
	private static void start(Rig r, Arm a, Task task, float now, float way) {
		a.from = a.tip.subtract(r.at);
		a.fromDir = a.dir;
		a.fromSide = a.side;
		a.task = task;
		a.since = now;
		a.way = Math.max(1, way);
		a.arrived = a.hit = false;
		a.bump = new Vec3(RANDOM.nextGaussian() * 0.12, 0.45 + RANDOM.nextDouble() * 0.2, RANDOM.nextGaussian() * 0.12);
	}

	private static void fold(Entity e, Rig r, float now) {
		if (r.folded >= 0) return;
		r.folded = now;
		r.walks = r.fights = false;
		for (int i = 0; i < r.arms.length; i++) {
			start(r, r.arms[i], Task.FOLD, now + i * 1.6F, 15);
			tool(r.arms[i], CLAW, null);
		}
	}

	private static void grip(Rig r, Arm a, Vec3 at, Vec3 face, float now) {
		start(r, a, Task.GRIP, now, (float) ExoMotion.reach(at.distanceTo(a.tip)));
		a.goal = at;
		a.face = face;
		a.bump = a.bump.add(face.scale(0.7));
		tool(a, CLAW, null);
	}

	/** The own body has found something to hold on to. */
	static void grip(int arm, Vec3 at, Vec3 face) {
		Rig r = own();
		if (r == null) return;
		grip(r, r.arms[arm], at, face, EventView.now());
		servo(Minecraft.getInstance().player, r, EventView.now(), 1);
	}

	static void free(int arm) {
		Rig r = own();
		if (r != null && r.arms[arm].task == Task.GRIP) start(r, r.arms[arm], Task.IDLE, EventView.now(), 6);
	}

	/** How hard an arm has to pull right now. */
	static void load(int arm, double load) {
		Rig r = own();
		if (r != null) r.arms[arm].load = (float) load;
	}

	// ------------------------------------------------------------------ how it moves

	static void tick(ClientLevel level) {
		float now = EventView.now();
		IMPACTS.removeIf(i -> now - i.when > 12);
		LocalPlayer me = Minecraft.getInstance().player;
		RIGS.entrySet().removeIf(entry -> {
			Rig r = entry.getValue();
			if (!(level.getEntity(entry.getKey()) instanceof Player p) || !p.isAlive() || now < r.born - 5) return true;
			if (r.folded >= 0) return now - r.folded > Exoskeleton.FOLD;
			// Nobody has said anything about it for a while: it is gone.
			if (++r.heard > 70) {
				fold(p, r, now);
				if (p == me) ExoMotion.stop();
			}
			HardwareView.loop(p, "exo.hum", 0.04F + r.work * 0.05F, () -> RIGS.get(p.getId()) == r && r.folded < 0);
			boolean drills = false;
			for (Arm a : r.arms) if (a.task == Task.DRILL && a.arrived) {
				BlockPos pos = BlockPos.containing(a.goal.subtract(a.face.scale(0.5)));
				BlockState state = level.getBlockState(pos);
				if (state.isAir()) continue;
				drills = true;
				Vec3 at = a.goal.add(a.face.scale(0.06));
				for (int i = 0; i < 2; i++) {
					Vec3 v = a.face.scale(0.12 + RANDOM.nextDouble() * 0.2).add(RANDOM.nextGaussian() * 0.12, RANDOM.nextDouble() * 0.12, RANDOM.nextGaussian() * 0.12);
					level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x + RANDOM.nextGaussian() * 0.15, at.y + RANDOM.nextGaussian() * 0.15, at.z + RANDOM.nextGaussian() * 0.15, v.x, v.y, v.z);
				}
				if (RANDOM.nextInt(2) == 0) level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, a.face.x * 0.5 + RANDOM.nextGaussian() * 0.5, a.face.y * 0.5 + RANDOM.nextDouble() * 0.6, a.face.z * 0.5 + RANDOM.nextGaussian() * 0.5);
				if (RANDOM.nextInt(5) == 0) level.addParticle(new BlockParticleOption(ParticleTypes.DUST_PILLAR, state), at.x, at.y, at.z, a.face.x * 0.1, 0.05, a.face.z * 0.1);
				if (RANDOM.nextInt(9) == 0) level.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, a.face.x * 0.05, 0.03, a.face.z * 0.05);
			}
			if (drills) {
				HardwareView.loop(p, "exo.drill", 0.28F, () -> RIGS.get(p.getId()) == r && drilling(r));
				if (p == me) EventCamera.shake(0.05F);
			}
			return false;
		});
	}

	private static boolean drilling(Rig r) {
		for (Arm a : r.arms) if (a.task == Task.DRILL && a.arrived) return true;
		return false;
	}

	/** From the pixels of the body, turned upside down like every model, to blocks around the feet. */
	private static Matrix4f back(Rig r, LivingEntity e, float partial, float now, boolean first) {
		if (!first && r.back != null && now - r.seen < 2) return r.back;
		float yaw = first ? e.getViewYRot(partial) : Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot), s = 0.9375F * e.getScale();
		return new Matrix4f().rotateY((180 - yaw) * Mth.DEG_TO_RAD).scale(s).scale(-1, -1, 1).translate(0, -1.501F, 0);
	}

	private static double hermite(double t) {
		t = Math.clamp(t, 0, 1);
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	private static void step(Rig r, Player e, float now, float partial, boolean first) {
		Vec3 pos = e.getPosition(partial), moved = pos.subtract(r.at);
		float dt = Math.clamp(now - r.last, 0, 4);
		r.last = now;
		if (moved.lengthSqr() > 36) for (Arm a : r.arms) {
			a.hose.shift(moved.x, moved.y, moved.z);
			a.tip = a.tip.add(moved);
		} else if (dt > 0.001F) r.speed = r.speed.lerp(moved.scale(1 / dt), 1 - Math.exp(-dt * 0.35));
		r.at = pos;
		boolean calm = EventView.calm();
		float age = now - r.born, gone = r.folded < 0 ? -1 : now - r.folded;
		r.open = gone < 0 ? Math.min(1, age / 8) : 1 - Math.clamp((gone - 27) / 7, 0, 1);
		int busy = 0;
		for (Arm a : r.arms) if (a.task != Task.IDLE && a.task != Task.FOLD) busy++;
		r.work += (busy / 8F - r.work) * (1 - (float) Math.exp(-dt * 0.12));
		r.turn += dt * (0.05F + r.work * 0.35F);
		Matrix4f back = back(r, e, partial, now, first);
		float yaw = (first ? e.getViewYRot(partial) : Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot)) * Mth.DEG_TO_RAD;
		Vec3 ahead = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)), up = new Vec3(0, 1, 0);
		Vec3 middle = pos.add(0, e.getBbHeight() * 0.72, 0), eye = e.getEyePosition(partial), look = e.getViewVector(partial);
		double[] avoid = {eye.x, eye.y, eye.z, first ? 0.85 : 0.5};
		for (int i = 0; i < r.arms.length; i++) {
			Arm a = r.arms[i];
			Vector3f port = ExoModel.port(i).mul(1 / 16F), way = ExoModel.way(i);
			back.transformPosition(port);
			back.transformDirection(way).normalize();
			Vec3 root = pos.add(port.x, port.y, port.z), out = new Vec3(way.x, way.y, way.z);
			// Through the own eyes the arms bow forward first, where they can be seen.
			if (first && a.task != Task.FOLD) out = ahead.scale(0.4).add(right.scale(i % 2 == 0 ? 0.6 : -0.6)).add(up.scale(0.8 - i / 2 * 0.35)).normalize();
			// The hose already leaves the backpack the way it has to go. Tools and weapons reach over the shoulders in a high bow.
			Vec3 bow = a.task == Task.GRIP ? a.goal.subtract(root).normalize().scale(0.9) : a.task == Task.IDLE || a.task == Task.FOLD ? Vec3.ZERO : new Vec3(0, first ? 0.3 : 0.8, 0);
			out = out.add(bow).lengthSqr() < 0.05 ? out : out.add(bow).normalize();
			// One arm after the other comes out of its hatch.
			float grow = Math.clamp((age - 4 - i * 1.7F) / 10, 0, 1);
			if (grow <= 0) {
				a.tip = root;
				a.dir = out;
				a.from = root.subtract(pos);
				a.fromDir = out;
				a.since = now;
				a.way = 13;
				a.hose.rest(root.x, root.y, root.z);
				continue;
			}
			double s = i % 2 == 0 ? 1 : -1, row = i / 2, t = now - a.since, slack = 1.3;
			Vec3 goal, dir, side = null;
			float open = 0.35F;
			switch (a.task) {
				case GRIP -> {
					goal = a.goal.add(a.face.scale(0.13));
					dir = a.face.scale(-1);
					side = Math.abs(a.face.y) > 0.5 ? ahead : up;
					open = t < a.way ? 1 : 0.12F;
					slack = t < a.way ? 1.2 : (first ? 1.16 : 1.1) - a.load * 0.07;
					if (t >= a.way && !a.arrived) {
						a.arrived = true;
						if (e.distanceTo(Minecraft.getInstance().player) < 40) {
							e.level().playLocalSound(goal.x, goal.y, goal.z, HardwareView.sound("exo.clank"), net.minecraft.sounds.SoundSource.PLAYERS, 0.18F, 0.9F + RANDOM.nextFloat() * 0.25F, false);
							BlockState state = e.level().getBlockState(BlockPos.containing(a.goal.subtract(a.face.scale(0.3))));
							if (!state.isAir()) for (int k = 0; k < 6; k++) e.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), goal.x, goal.y, goal.z, a.face.x * 0.15 + RANDOM.nextGaussian() * 0.1, 0.1 + a.face.y * 0.1, a.face.z * 0.15 + RANDOM.nextGaussian() * 0.1);
						}
					}
				}
				case CARRY -> {
					dir = a.goal.subtract(middle).normalize();
					goal = a.goal.subtract(dir.scale(0.62));
					open = 0.5F;
					if (t >= a.way) {
						// Let go, and back for the next one.
						a.tool = a.next = CLAW;
						a.look = a.nextLook = null;
						a.open = 1;
						start(r, a, Task.IDLE, now, 7);
						t = 0;
					}
				}
				case DRILL -> {
					dir = a.face.scale(-1);
					side = up;
					double shake = calm ? 0 : 0.02;
					goal = a.goal.add(a.face.scale(0.5 - 0.15 * Math.min(1, Math.max(0, t - a.way) / 12))).add(Math.sin(now * 5.1 + i) * shake, Math.sin(now * 6.3 + i * 2) * shake, Math.cos(now * 5.7 + i) * shake);
					a.arrived = t >= a.way;
					a.spin += dt * 1.9F;
				}
				case READY, STRIKE -> {
					// Held high around the body like the feathers of a peacock, and pointing at whatever is in front.
					double wide = first ? 1.95 + row * 0.25 : 0.75 + row * 0.35, sway = calm ? 0 : Math.sin(now * 0.11 + i * 1.3) * 0.06;
					goal = middle.add(right.scale(s * wide)).add(up.scale((first ? 1.25 : 2) - row * 0.42 + sway)).add(ahead.scale(first ? row < 2 ? 1.6 : 0.1 : 0.5 + row * 0.15)).subtract(r.speed.scale(0.5));
					dir = up.scale(0.55 - row * 0.12).add(right.scale(s * 0.12)).add(ahead.scale(0.8)).normalize();
					slack = 1.32;
					side = right.scale(s);
					open = 0.05F;
					if (a.task == Task.STRIKE) {
						if (t >= 8.6) {
							start(r, a, Task.READY, now, 5);
							t = 0;
							break;
						}
						Entity prey = e.level().getEntity(a.other);
						if (prey != null && t < Exoskeleton.BLOW) a.aim = prey.getPosition(partial).add(0, prey.getBbHeight() * 0.6, 0);
						Vec3 to = a.aim.subtract(middle).normalize(), beside = to.cross(up).lengthSqr() < 0.01 ? right : to.cross(up).normalize(), over = beside.cross(to);
						Vec3 sweep = switch (a.kind) {
							case Exoskeleton.CHOP -> over.add(beside.scale(s * 0.25));
							case Exoskeleton.UPPERCUT -> over.scale(-1).add(beside.scale(s * 0.45));
							case Exoskeleton.CROSS -> over.add(beside.scale(s));
							default -> beside.scale(s).add(over.scale(0.2));
						};
						sweep = sweep.normalize();
						double blow = Exoskeleton.BLOW, u;
						if (a.kind == Exoskeleton.THRUST) {
							u = t < 3.2 ? -1.25 * hermite(t / 3.2) : t < blow ? Mth.lerp(Math.pow((t - 3.2) / (blow - 3.2), 2.2), -1.25, 0.35) : 0.35 - 0.5 * hermite((t - blow) / 3);
							goal = a.aim.add(to.scale(u - (a.next == WEAPON ? 1.05 : 0.1))).add(sweep.scale(0.12));
							dir = to;
							side = sweep;
						} else {
							u = t < 3.2 ? 1.1 + 1.15 * hermite(t / 3.2) : t < blow ? Mth.lerp(Math.pow((t - 3.2) / (blow - 3.2), 2), 2.25, 0) : -1.75 * (1 - Math.pow(1 - Math.min(1, (t - blow) / 2.4), 2));
							Vec3 round = to.scale(Math.cos(u)).add(sweep.scale(Math.sin(u)));
							goal = a.aim.subtract(to.scale(1.45)).add(round.scale(0.62));
							dir = round;
							side = to.cross(sweep);
						}
						if (t >= blow && !a.hit) {
							a.hit = true;
							IMPACTS.add(new Impact(a.aim.subtract(to.scale(0.25)), now, a.kind == Exoskeleton.CHOP || a.kind == Exoskeleton.UPPERCUT));
							if (e == Minecraft.getInstance().player) EventCamera.shake(0.1F);
						}
					}
				}
				case FOLD -> {
					goal = root.add(out.scale(0.05));
					dir = out;
					open = 0.1F;
					slack = 1.05;
				}
				default -> {
					// Whoever has nothing to do is not in the way: the lower four wait inside the backpack.
					if (row >= 2) {
						goal = root.add(out.scale(0.04));
						dir = out;
						open = 0;
						slack = 1.02;
						break;
					}
					double wave = calm ? 0 : Math.sin(now * 0.09 + i * 1.7), wave2 = calm ? 0 : Math.cos(now * 0.071 + i * 2.3);
					// The upper four bow over the shoulders and look ahead like the tail of a scorpion, the lower four rest close to the body.
					boolean high = true;
					double rest = r.walks ? 0.5 : 1;
					if (first) goal = high ? middle.add(right.scale(s * (1.75 + row * 0.35 + wave * 0.04))).add(up.scale(1.15 - row * 0.75 + wave2 * 0.04)).add(ahead.scale(1.7)) : middle.add(right.scale(s * 0.75)).add(up.scale(-0.35 - row * 0.1)).add(ahead.scale(-0.35));
					else goal = high ? middle.add(right.scale(s * (0.6 + row * 0.5 + wave * 0.04))).add(up.scale(1.2 - row * 0.4 + wave2 * 0.06)).add(ahead.scale(0.75 - row * 0.1)) : middle.add(right.scale(s * (0.85 + (row - 2) * 0.1 + wave * 0.03))).add(up.scale(0.05 - (row - 2) * 0.6 + wave2 * 0.04)).add(ahead.scale(0.35));
					goal = goal.subtract(r.speed.scale(first ? 0.2 : 0.7 * rest));
					dir = high ? ahead.scale(0.9).add(up.scale(-0.25 + wave * 0.08)).subtract(right.scale(s * 0.15)).normalize() : ahead.scale(0.7).add(up.scale(-0.45)).subtract(right.scale(s * 0.2)).normalize();
					side = up;
					open = 0.3F + 0.25F * (float) wave2;
					slack = high ? 1.3 : 1.15;
				}
			}
			if (side == null) side = up;
			// Hands that want to hold on shoot out and are slow only at the very end.
			double k = a.task == Task.GRIP ? 1 - Math.pow(1 - Math.clamp(t / a.way, 0, 1), 2.4) : hermite(t / a.way);
			if (t < a.way) {
				Vec3 from = pos.add(a.from);
				double far = Math.min(1.4, goal.distanceTo(from) * 0.22);
				goal = from.lerp(goal, k).add(a.bump.scale(far * Math.sin(Math.PI * k)));
				dir = a.fromDir.lerp(dir, k);
				side = a.fromSide.lerp(side, k);
				dir = dir.lengthSqr() < 1e-4 ? out : dir.normalize();
			}
			if (a.task == Task.GRIP) {
				// It flies straight ahead and only turns towards the wall when it takes hold.
				Vec3 flight = goal.subtract(root).normalize();
				dir = flight.lerp(a.face.scale(-1), 0.6 * Math.pow(Math.clamp(t / a.way, 0, 1), 4));
				dir = dir.lengthSqr() < 0.01 ? flight : dir.normalize();
			}
			a.tip = goal;
			a.dir = dir;
			a.side = side;
			// Tools are changed inside the wrist: one gets small, the other one grows.
			if (a.tool != a.next) {
				a.grown -= dt * 0.32F;
				if (a.grown <= 0) {
					a.tool = a.next;
					a.look = a.nextLook;
					a.grown = 0;
				}
			} else a.grown = Math.min(1, a.grown + dt * (a.tool == BLOCK ? 0.13F : 0.28F));
			a.open += (open - a.open) * (1 - (float) Math.exp(-dt * 0.55));
			a.turn += dt * (a.task == Task.GRIP && t < a.way ? 0.25F : 0) + (a.task == Task.IDLE && !calm ? dt * 0.01F * Mth.sin(now * 0.05F + i) : 0);
			double want = Math.max(0.3, root.distanceTo(goal) * slack + (a.task == Task.GRIP || a.task == Task.FOLD ? 0.05 : 0.25));
			// Never so much hose that it lies in loops.
			a.want = (float) Math.min(a.want, root.distanceTo(goal) * 1.45 + 0.3);
			a.want += (float) ((want - a.want) * (1 - Math.exp(-dt * (a.task == Task.FOLD ? 1.2 : 0.85))));
			// A body in motion takes most of the arm with it.
			if (a.task != Task.GRIP && moved.lengthSqr() <= 36) a.hose.shift(moved.x * 0.8, moved.y * 0.8, moved.z * 0.8);
			// In front of the own eyes nothing may swing across the picture only because the head has turned.
			if (first && a.task != Task.GRIP) a.hose.turn(pos.x, pos.z, yaw - r.yaw);
			a.hose.move(dt, xyz(root), xyz(out), xyz(goal), xyz(dir), a.want, avoid);
			if (a.task == Task.STRIKE && t > 2.6) a.trail.addLast(new Edge(goal.add(dir.scale(a.next == WEAPON ? 0.75 : 0)), goal.add(dir.scale(a.next == WEAPON ? 1.65 : 0.5)), now));
			while (!a.trail.isEmpty() && now - a.trail.getFirst().when > 3.4F) a.trail.removeFirst();
		}
		r.yaw = yaw;
	}

	private static double[] xyz(Vec3 v) {
		return new double[]{v.x, v.y, v.z};
	}

	// ------------------------------------------------------------------ how it looks

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (RIGS.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		float now = EventView.now();
		RIGS.forEach((id, r) -> {
			if (!(client.level.getEntity(id) instanceof Player p) || p.isSpectator()) return;
			boolean first = p == client.player && !client.gameRenderer.mainCamera().isDetached() && camera.distanceToSqr(p.getEyePosition(partial)) < 4;
			step(r, p, now, partial, first);
			if (p.isInvisible() || camera.distanceToSqr(r.at) > 128 * 128) return;
			float gone = r.folded < 0 ? 0 : now - r.folded;
			for (int i = 0; i < r.arms.length; i++) {
				Arm a = r.arms[i];
				if (now - r.born < 4 + i * 1.7F) continue;
				float size = Math.min(1, (now - r.born - 3.5F - i * 1.7F) / 3);
				if (r.folded >= 0) size = Math.min(size, 1 - Math.clamp((gone - i * 1.6F - 12) / 3.5F, 0, 1));
				// What is folded up inside the backpack has no hand outside of it.
				if (a.task == Task.IDLE && i >= 4) size *= Math.clamp(1 - (now - a.since - a.way * 0.6F) / (a.way * 0.4F), 0, 1);
				if (first) size *= 0.8F;
				if (size > 0.01F) arm(pose, out, camera, client.level, r, a, size, now, p == client.player);
			}
		});
		if (IMPACTS.isEmpty()) return;
		World3D.lights(pose, out, camera, to -> {
			for (Impact i : IMPACTS) {
				float t = (now - i.when) / 6;
				if (t < 0 || t >= 1) continue;
				RandomSource random = RandomSource.create((long) (i.at.x * 991 + i.when * 13));
				for (int k = 0; k < 5; k++) {
					Vec3 way = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
					double far = Style.easeOut(t) * (i.heavy ? 1.7 : 1.15);
					World3D.ray(to, camera, i.at.add(way.scale(far * 0.45)), i.at.add(way.scale(far)), 0.05 * (1 - t), Style.alpha(0xFFFFF2D0, 1 - t), Style.alpha(AMBER, 0));
				}
			}
		});
		for (Impact i : IMPACTS) {
			float t = (now - i.when) / 4;
			if (t >= 0 && t < 1) World3D.flare(pose, out, camera, i.at, (i.heavy ? 0.5F : 0.35F) * (0.4F + t * 0.6F), Style.alpha(0xFFFFE9B8, 0.8F * (1 - t)), Style.alpha(AMBER, 0));
		}
	}

	private static void arm(PoseStack pose, SubmitNodeCollector out, Vec3 camera, ClientLevel level, Rig r, Arm a, float size, float now, boolean own) {
		ExoModel.Line line = new ExoModel.Line(a.hose, camera);
		int[] lights = new int[3];
		for (int k = 0; k < 3; k++) {
			int j = k == 0 ? 1 : k == 1 ? Tendril.JOINTS / 2 : Tendril.JOINTS - 1;
			Vec3 at = new Vec3(a.hose.x(j), a.hose.y(j), a.hose.z(j));
			// A hand in the stone still gets the light from in front of it.
			if (k == 2) at = at.subtract(a.dir.scale(0.45));
			lights[k] = LightCoordsUtil.getLightCoords(level, BlockPos.containing(at));
		}
		float back = a.task == Task.DRILL && a.arrived ? 0.02F * Mth.sin(now * 7) : 0;
		Matrix4f hand = ExoModel.basis(a.tip.subtract(camera).add(a.dir.scale(back)), a.dir, a.side);
		int tool = a.tool;
		float grown = a.grown, open = a.open, turn = a.turn, spin = a.spin, load = a.load;
		boolean alarm = r.fights;
		out.submitCustomGeometry(pose, ExoModel.type(), (p, to) -> {
			ExoModel.Mesh g = new ExoModel.Mesh(p, to);
			ExoModel.hose(g, line, lights, size, now, load, alarm);
			g.light = lights[2];
			if (tool == DRILL) ExoModel.drill(g, hand, size * Math.max(0.2F, grown), spin, alarm);
			else ExoModel.claw(g, hand, size * (tool == CLAW ? Math.max(0.3F, grown) : 1), tool == BLOCK ? 0.75F : open, turn, alarm);
		});
		if (a.look != null && grown > 0.02F) {
			pose.pushPose();
			pose.mulPose(hand);
			if (tool == WEAPON) {
				// Pictures of weapons lie from the lower left to the upper right. The claw has the lower end.
				float s = 1.25F * grown;
				pose.translate(0, 0.14F + 0.5F * s, 0);
				pose.rotate(Axis.ZP.rotationDegrees(45));
				pose.scale(s, s, s);
			} else {
				float s = 0.32F + 0.66F * (float) hermite(grown);
				pose.translate(0, 0.12F + 0.5F * s, 0);
				// Turns into the grid of the world on its way.
				var q = hand.getNormalizedRotation(new org.joml.Quaternionf()).conjugate();
				pose.rotate(new org.joml.Quaternionf().slerp(q, (float) hermite(grown)));
				pose.scale(s, s, s);
			}
			a.look.submit(pose, out, lights[2], OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		if (a.trail.size() > 1) {
			List<Edge> edges = List.copyOf(a.trail);
			World3D.lights(pose, out, camera, to -> {
				for (int i = 1; i < edges.size(); i++) {
					Edge one = edges.get(i - 1), two = edges.get(i);
					float s1 = Math.max(0, 1 - (now - one.when) / 3.4F), s2 = Math.max(0, 1 - (now - two.when) / 3.4F), bright = (s1 + s2) / 2;
					Vec3 m1 = one.low.lerp(one.high, 0.72), m2 = two.low.lerp(two.high, 0.72);
					to.quad(one.high, two.high, m2, m1, Style.alpha(0xFFFFFFFF, 0.75F * bright * bright), Style.alpha(CYAN, 0.45F * bright));
					to.quad(m1, m2, two.low, one.low, Style.alpha(CYAN, 0.45F * bright), Style.alpha(CYAN, 0));
				}
			});
		}
		// Where the block will be, in lines of light.
		if (own && a.task == Task.CARRY) {
			float shine = Math.min(1, (now - a.since) / 3) * 0.7F;
			World3D.lights(pose, out, camera, to -> {
				for (int axis = 0; axis < 3; axis++) for (int c = 0; c < 4; c++) {
					double u = (c & 1) - 0.5, v = (c >> 1) - 0.5;
					Vec3 from = axis == 0 ? new Vec3(-0.5, u, v) : axis == 1 ? new Vec3(u, -0.5, v) : new Vec3(u, v, -0.5);
					Vec3 end = axis == 0 ? new Vec3(0.5, u, v) : axis == 1 ? new Vec3(u, 0.5, v) : new Vec3(u, v, 0.5);
					World3D.ray(to, camera, a.goal.add(from), a.goal.add(end), 0.025, Style.alpha(CYAN, shine), Style.alpha(CYAN, shine));
				}
			});
		}
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(state instanceof AvatarRenderState body)) return;
		Rig r = RIGS.isEmpty() ? null : RIGS.get(entity.getId());
		state.setData(GEAR, r == null ? null : new Gear(r, entity.getId(), EventView.now(), r.walks && !entity.onGround()));
		if (r != null) body.showCape = false;
	}

	/** Whoever is carried hangs from the backpack and leans into the swing. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Gear g = state.getData(GEAR);
		if (g == null) return;
		float goal = g.air ? 1 : 0;
		g.rig.hand += (goal - g.rig.hand) * 0.12F;
		if (g.rig.hand < 0.01F) return;
		float yaw = state.bodyRot * Mth.DEG_TO_RAD;
		Vec3 v = g.rig.speed;
		double ahead = v.x * -Mth.sin(yaw) + v.z * Mth.cos(yaw), right = v.x * -Mth.cos(yaw) + v.z * -Mth.sin(yaw);
		float k = g.rig.hand;
		pose.translate(0, 1.25F, 0);
		pose.rotate(Axis.XP.rotationDegrees((float) Math.clamp(-ahead * 34, -26, 20) * k));
		pose.rotate(Axis.ZP.rotationDegrees((float) Math.clamp(-right * 26, -18, 18) * k));
		pose.translate(0, -1.25F, 0);
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel m)) return;
		Gear g = body.getData(GEAR);
		if (g == null || g.rig.hand < 0.01F) return;
		float k = g.rig.hand, t = EventView.calm() ? 0 : g.time, swing = (float) Math.min(0.6, g.rig.speed.length() * 0.7);
		m.rightLeg.xRot = Mth.lerp(k, m.rightLeg.xRot, 0.22F + swing + 0.12F * Mth.sin(t * 0.13F));
		m.leftLeg.xRot = Mth.lerp(k, m.leftLeg.xRot, 0.02F + swing * 0.6F + 0.12F * Mth.sin(t * 0.13F + 1.8F));
		m.rightLeg.zRot = Mth.lerp(k, m.rightLeg.zRot, 0.06F);
		m.leftLeg.zRot = Mth.lerp(k, m.leftLeg.zRot, -0.06F);
		if (body.swingAnimation > 0) return;
		m.leftArm.zRot = Mth.lerp(k, m.leftArm.zRot, -0.4F - 0.08F * Mth.sin(t * 0.11F));
		m.rightArm.zRot = Mth.lerp(k, m.rightArm.zRot, 0.4F + 0.08F * Mth.sin(t * 0.12F));
	}

	private static final class Backpack extends RenderLayer<AvatarRenderState, PlayerModel> {
		Backpack(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
			Gear g = state.getData(GEAR);
			if (g == null || state.isInvisible) return;
			Rig r = g.rig;
			float gone = r.folded < 0 ? -1 : g.time - r.folded;
			float size = gone < 0 ? Style.easeBack(Math.clamp((g.time - r.born) / 7, 0, 1)) : 1 - Style.easeInOut(Math.clamp((gone - 35) / 8, 0, 1));
			if (size <= 0.01F) return;
			PlayerModel model = getParentModel();
			pose.pushPose();
			model.root().translateAndRotate(pose);
			model.body.translateAndRotate(pose);
			seen(r, g, state, pose.last().pose());
			pose.translate(0, 0.35F * (1 - size), 0.15F * (1 - size));
			pose.scale(size, size, size);
			float thick = state.chestEquipment.isEmpty() ? 0 : 1;
			boolean alarm = r.fights;
			float open = r.open, turn = r.turn, work = r.work;
			out.submitCustomGeometry(pose, ExoModel.type(), (p, to) -> {
				ExoModel.Mesh mesh = new ExoModel.Mesh(p, to);
				mesh.light = light;
				ExoModel.pack(mesh, g.time, open, turn, work, alarm, thick);
			});
			pose.popPose();
		}

		/** Remembers where the back really is, so that the arms grow out of their hatches in every pose. */
		private static void seen(Rig r, Gear g, AvatarRenderState state, Matrix4f m) {
			Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
			Matrix4f back = new Matrix4f().translation((float) (camera.x - state.x), (float) (camera.y - state.y), (float) (camera.z - state.z)).mul(m);
			Vector3f at = back.transformPosition(new Vector3f(0, 0.4F, 0.2F)), size = back.transformDirection(new Vector3f(1, 0, 0));
			// The little figure in the inventory is somewhere else entirely.
			if (at.y < -0.5F || at.y > 2.6F * state.scale || at.x * at.x + at.z * at.z > 2.5F * state.scale || Math.abs(size.length() / state.scale - 0.9375F) > 0.15F) return;
			r.back = back;
			r.seen = g.time;
		}
	}
}
