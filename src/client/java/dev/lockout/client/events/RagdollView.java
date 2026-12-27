package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.mixin.ModelPartAccessor;
import dev.lockout.events.Doll;
import dev.lockout.events.Ragdoll;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Bodies without any strength, as they are drawn. No creature is known by name: head, arms, legs and wings are found in the
 * model, everything else is the trunk, and each of them becomes a box of the {@link Doll} with exactly the same size.
 */
public final class RagdollView {
	/** Ticks from lying to standing. */
	private static final float RISE = 18;
	private static final int LOCKED = 8;

	/** In blocks of the model: y goes down. */
	private static final class Box {
		final Vector3f min = new Vector3f(Float.MAX_VALUE), max = new Vector3f(-Float.MAX_VALUE);

		void add(Vector3f v) {
			min.min(v);
			max.max(v);
		}

		boolean empty() {
			return min.x > max.x;
		}

		Vector3f middle() {
			return new Vector3f(min).add(max).mul(0.5F);
		}

		Vector3d half(double scale) {
			return new Vector3d(max).sub(new Vector3d(min)).mul(0.5 * scale).max(new Vector3d(0.02));
		}
	}

	/** @param above how the parts above it are turned, @param usual its own turn when the model stands still */
	private record Limb(String name, Quaternionf above, Quaternionf usual, Vector3f joint, Box box) {
	}

	private static final class Body {
		Doll doll;
		final List<Limb> limbs = new ArrayList<>();
		/** Middle of the trunk in the model, and how big one block of the model is. */
		Vector3f middle;
		float size;
		/** Stands on two legs. */
		boolean two;
		/** What has happened before anybody has looked. */
		final List<CompoundTag> waiting = new ArrayList<>();
		int age, thud;
		float up = -1;
		Vec3 last;

		/** Undoes the turn the head has had at the beginning. */
		Quaterniond straight;
		final Quaternionf felt = new Quaternionf();

		Doll.Part head() {
			for (int i = 0; i < limbs.size(); i++) if (RagdollView.head(limbs.get(i).name)) return doll.limbs.get(i);
			return doll.trunk;
		}

		boolean rising() {
			return up >= 0;
		}
	}

	private static final class Look {
		final Body body;
		final float partial, up, ground;
		/** Seen through its own eyes, a head would only be in the way. */
		final boolean headless;
		/** Turn of every limb against the trunk. */
		Quaternionf[] turns;

		Look(Body body, float partial, float up, float ground, boolean headless) {
			this.headless = headless;
			this.body = body;
			this.partial = partial;
			this.up = up;
			this.ground = ground;
		}
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:ragdoll");
	private static final Map<Integer, Body> BODIES = new HashMap<>();
	private static final Map<Model<?>, Map<String, ModelPart>> PARTS = new WeakHashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static float mix, yaw, pitch, roll, wide;
	private static Vec3 focus;

	private RagdollView() {
	}

	static void clear() {
		BODIES.clear();
		Ragdoll.forget();
		mix = 0;
		focus = null;
	}

	private static Body own() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p == null || BODIES.isEmpty() ? null : BODIES.get(p.getId());
	}

	/** Whether the player lies around somewhere. */
	static boolean limp() {
		Body b = own();
		return b != null && !b.rising();
	}

	static boolean any() {
		return mix > 0.001F || own() != null;
	}

	/** Only whether the sneak key is held still counts. */
	static Input walk(Input in) {
		Body b = own();
		if (b == null || b.rising() && b.age - b.up > LOCKED) return in;
		return new Input(false, false, false, false, !b.rising() && in.jump(), !b.rising() && in.shift(), false);
	}

	// ------------------------------------------------------------------ what the server says

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("ragdoll")) return false;
		Minecraft client = Minecraft.getInstance();
		int id = tag.getIntOr("entity", -1);
		if (!(client.level.getEntity(id) instanceof LivingEntity e)) return true;
		Body b = BODIES.get(id);
		if (!tag.getBooleanOr("on", false)) {
			if (b != null && !b.rising()) b.up = b.age;
			Ragdoll.client(e, false, null);
			// Feet in the ground, and the momentum is gone.
			if (e == client.player && b != null) e.setDeltaMovement(e.getDeltaMovement().multiply(0.15, 0.5, 0.15));
			return true;
		}
		if (b == null || b.rising()) {
			b = new Body();
			b.last = e.position();
			BODIES.put(id, b);
			if (e == client.player) stand(b, client.player);
			Ragdoll.client(e, true, e == client.player ? b.doll : null);
			if (b.doll != null) b.doll.push(e.getDeltaMovement());
		}
		if (!tag.getBooleanOr("now", false)) return true;
		if (b.doll != null) blow(b, e, tag);
		else b.waiting.add(tag);
		return true;
	}

	private static Vec3 read(CompoundTag tag, String name) {
		Vec3 v = EventView.point(tag.getCompoundOrEmpty(name));
		return v == null ? Vec3.ZERO : v;
	}

	private static void blow(Body b, Entity e, CompoundTag tag) {
		if (tag.contains("where")) b.doll.hit(read(tag, "where").add(e.position()), read(tag, "by"));
		else b.doll.push(read(tag, "by"));
		b.doll.spin(read(tag, "spin"));
	}

	// ------------------------------------------------------------------ from the model to the doll

	private static boolean head(String name) {
		return name.equals("head") || name.equals("head_parts");
	}

	private static boolean limb(String name) {
		return head(name) || name.endsWith("_arm") || name.endsWith("_leg") || name.endsWith("_wing");
	}

	/** Clothes and everything soft. */
	private static boolean soft(String name) {
		return name.contains("hat") || name.contains("ear") || name.contains("tail") || name.contains("cape") || name.contains("cloak") || name.contains("jacket") || name.contains("sleeve") || name.contains("pants");
	}

	private static void cubes(ModelPart part, PoseStack pose, Box box) {
		for (ModelPart.Cube c : ((ModelPartAccessor) (Object) part).lockout$cubes()) {
			for (int i = 0; i < 8; i++) box.add(pose.last().pose().transformPosition(new Vector3f((i & 1) == 0 ? c.minX : c.maxX, (i & 2) == 0 ? c.minY : c.maxY, (i & 4) == 0 ? c.minZ : c.maxZ).div(16)));
		}
	}

	private static void all(ModelPart part, PoseStack pose, Box box) {
		if (!part.visible) return;
		if (!part.skipDraw) cubes(part, pose, box);
		((ModelPartAccessor) (Object) part).lockout$children().forEach((name, child) -> {
			if (soft(name)) return;
			pose.pushPose();
			child.translateAndRotate(pose);
			all(child, pose, box);
			pose.popPose();
		});
	}

	private static void measure(ModelPart part, String name, PoseStack pose, Box trunk, List<Limb> limbs) {
		if (!part.visible || soft(name)) return;
		Quaternionf above = pose.last().pose().getNormalizedRotation(new Quaternionf());
		pose.pushPose();
		part.translateAndRotate(pose);
		Box box = new Box();
		if (limb(name)) all(part, new PoseStack(), box);
		if (!box.empty()) limbs.add(new Limb(name, above, turn(part), pose.last().pose().transformPosition(new Vector3f()), box));
		else {
			if (!part.skipDraw) cubes(part, pose, trunk);
			((ModelPartAccessor) (Object) part).lockout$children().forEach((child, p) -> measure(p, child, pose, trunk, limbs));
		}
		pose.popPose();
	}

	private static Quaternionf turn(ModelPart part) {
		return new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
	}

	private static ModelPart part(Model<?> model, String name) {
		return PARTS.computeIfAbsent(model, m -> {
			Map<String, ModelPart> all = new HashMap<>();
			collect(m.root(), all);
			return all;
		}).get(name);
	}

	private static void collect(ModelPart part, Map<String, ModelPart> all) {
		((ModelPartAccessor) (Object) part).lockout$children().forEach((name, child) -> {
			all.putIfAbsent(name, child);
			collect(child, all);
		});
	}

	@SuppressWarnings("unchecked")
	private static void animate(Model<?> model, Object state) {
		((Model<Object>) model).setupAnim(state);
	}

	/**
	 * Builds the doll in exactly the pose in which somebody is drawn.
	 *
	 * @param to   from the model to the world, seen from the origin
	 */
	private static void build(Body b, Model<?> model, LivingEntityRenderState state, Matrix4f to, Vec3 origin) {
		model.resetPose();
		Box trunk = new Box();
		b.limbs.clear();
		measure(model.root(), "root", new PoseStack(), trunk, b.limbs);
		if (trunk.empty()) {
			// Nothing but a head, or something that is not there at all.
			b.limbs.clear();
			all(model.root(), new PoseStack(), trunk);
			if (trunk.empty()) {
				trunk.add(new Vector3f(-0.25F, 0.5F, -0.25F));
				trunk.add(new Vector3f(0.25F, 1, 0.25F));
			}
		}
		b.middle = trunk.middle();
		b.size = to.transformDirection(new Vector3f(1, 0, 0)).length();
		Quaterniond turn = new Quaterniond(to.getNormalizedRotation(new Quaternionf()));
		b.doll = new Doll(world(to, b.middle, origin), turn, trunk.half(b.size));
		animate(model, state);
		boolean two = b.two = b.limbs.stream().filter(l -> l.name.endsWith("_leg")).count() == 2;
		for (Limb l : b.limbs) {
			ModelPart part = part(model, l.name);
			Quaternionf usual = new Quaternionf(l.above).mul(l.usual), now = new Quaternionf(l.above).mul(turn(part));
			Vector3f middle = l.box.middle(), rest = usual.transform(new Vector3f(middle));
			float side = Math.signum(l.joint.x);
			double cone;
			if (head(l.name)) cone = 0.6;
			else if (l.name.endsWith("_arm")) {
				// Everywhere but through the own chest.
				rest.set(side, 0.3F, -0.4F);
				cone = 1.7;
			} else if (l.name.endsWith("_wing")) cone = 1.3;
			else if (two) {
				rest.set(side * 0.15F, 1, -0.35F);
				cone = 1.15;
			} else cone = 1;
			if (rest.lengthSquared() < 1e-6F) rest.set(0, 1, 0);
			Vector3f at = now.transform(new Vector3f(middle)).add(l.joint);
			b.doll.limb(world(to, at, origin), new Quaterniond(turn).mul(new Quaterniond(now)), l.box.half(b.size), world(to, l.joint, origin), new Vector3d(rest), cone, new Quaterniond(usual), head(l.name) ? 0.4 : 0.85);
		}
	}

	private static Vector3d world(Matrix4f to, Vector3f v, Vec3 origin) {
		Vector3f at = to.transformPosition(new Vector3f(v));
		return new Vector3d(at.x + origin.x, at.y + origin.y, at.z + origin.z);
	}

	/** The own body has to fall right away, whether it is drawn or not. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void stand(Body b, LocalPlayer p) {
		LivingEntityRenderer renderer = (LivingEntityRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p);
		LivingEntityRenderState state = (LivingEntityRenderState) renderer.createRenderState(p, 1F);
		float size = p.getScale() * 0.9375F;
		PoseStack pose = new PoseStack();
		pose.scale(size, size, size);
		pose.rotateDegrees(Axis.YP, 180 - p.yBodyRot);
		pose.scale(-1, -1, 1);
		pose.translate(0, -1.501F, 0);
		build(b, renderer.getModel(), state, new Matrix4f(pose.last().pose()), p.position());
		b.straight = new Quaterniond(b.head().turn).conjugate();
		focus = null;
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		if (BODIES.isEmpty()) return;
		LocalPlayer own = Minecraft.getInstance().player;
		boolean active = EventView.active("ragdoll") || EventView.get("ragdoll") != null;
		BODIES.entrySet().removeIf(entry -> {
			Body b = entry.getValue();
			if (!(level.getEntity(entry.getKey()) instanceof LivingEntity e) || e.isRemoved()) return true;
			b.age++;
			if (!active && !b.rising()) {
				b.up = b.age;
				Ragdoll.client(e, false, null);
			}
			if (b.rising()) {
				if (b.doll != null) b.doll.freeze();
				return b.age - b.up >= RISE || b.doll == null;
			}
			if (b.doll == null) return false;
			if (e != own) {
				Vec3 at = e.position();
				b.doll.lead(at.add(0, b.doll.low(), 0), at.subtract(b.last));
				b.last = at;
				Ragdoll.tick(b.doll, e);
			}
			thud(level, b, e == own);
			if (b.doll.grounded && b.doll.speed().length() > 0.25) dust(level, b.doll.center().subtract(0, b.doll.low(), 0), 3, 0.05);
			return false;
		});
	}

	private static void thud(ClientLevel level, Body b, boolean own) {
		double fast = b.doll.impact;
		if (b.thud > 0) b.thud--;
		if (fast < 0.24 || b.thud > 0) return;
		b.thud = 4;
		Vec3 at = b.doll.impactAt;
		float loud = (float) Math.min(1, fast * 0.8);
		level.playLocalSound(at.x, at.y, at.z, fast > 0.65 ? SoundEvents.GENERIC_BIG_FALL : SoundEvents.GENERIC_SMALL_FALL, SoundSource.PLAYERS, loud, 0.75F + RANDOM.nextFloat() * 0.3F, false);
		if (own) EventCamera.shake((float) Math.min(0.8, fast * 0.5));
		dust(level, at, (int) Math.min(24, fast * 22), 0.1);
	}

	private static void dust(ClientLevel level, Vec3 at, int many, double wild) {
		BlockState state = level.getBlockState(BlockPos.containing(at.x, at.y - 0.1, at.z));
		if (state.isAir()) return;
		for (int i = 0; i < many; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x + RANDOM.nextGaussian() * 0.2, at.y + 0.1, at.z + RANDOM.nextGaussian() * 0.2, RANDOM.nextGaussian() * wild, 0.1, RANDOM.nextGaussian() * wild);
	}

	// ------------------------------------------------------------------ the picture

	public static void extract(Entity entity, EntityRenderState state) {
		Body b = BODIES.isEmpty() ? null : BODIES.get(entity.getId());
		if (b == null || !(state instanceof LivingEntityRenderState)) {
			state.setData(LOOK, null);
			return;
		}
		float partial = Math.clamp(state.ageInTicks - entity.tickCount, 0, 1);
		state.setData(LOOK, new Look(b, partial, b.rising() ? Math.clamp((b.age + partial - b.up) / RISE, 0, 1) : 0, (float) state.y, entity == Minecraft.getInstance().player && eyes() && shows()));
		if (state instanceof AvatarRenderState p) p.isCrouching = false;
	}

	/** Puts the trunk where the doll has it. While somebody gets up, the way from there to the usual pose. */
	public static void pose(Model<?> model, LivingEntityRenderState state, PoseStack pose, Vec3 camera) {
		Look l = state.getData(LOOK);
		if (l == null) return;
		Body b = l.body;
		Matrix4f usual = new Matrix4f(pose.last().pose());
		if (b.doll == null) {
			if (b.rising()) return;
			build(b, model, state, usual, camera);
			// Whoever has been lying there for a while already does it when they come into view.
			if (b.age < 10) for (CompoundTag tag : b.waiting) {
				if (tag.contains("where")) b.doll.hit(read(tag, "where").add(state.x, state.y, state.z), read(tag, "by"));
				else b.doll.push(read(tag, "by"));
				b.doll.spin(read(tag, "spin"));
			}
			else {
				Minecraft client = Minecraft.getInstance();
				for (int i = 0; i < 30; i++) Ragdoll.tick(b.doll, client.player);
			}
			b.waiting.clear();
		}
		float up = Style.easeInOut(l.up);
		Quaternionf turn = new Quaternionf(b.doll.trunk.turn(l.partial));
		Vector3d at = b.doll.trunk.at(l.partial).sub(camera.x, camera.y, camera.z);
		l.turns = new Quaternionf[b.limbs.size()];
		for (int i = 0; i < l.turns.length; i++) l.turns[i] = new Quaternionf(turn).conjugate().mul(new Quaternionf(b.doll.limbs.get(i).turn(l.partial)));
		if (up > 0) {
			animate(model, state);
			turn.slerp(usual.getNormalizedRotation(new Quaternionf()), up);
			at.lerp(new Vector3d(usual.transformPosition(new Vector3f(b.middle))), up);
			// First the hands push the ground away, then the feet find it.
			float hands = 0.85F * Mth.square(Mth.sin(up * Mth.PI)), feet = 0.95F * Math.min(Style.easeInOut(Math.min(1, up / 0.45F)), Style.easeInOut(Math.min(1, (1 - up) / 0.3F)));
			Vector3f down = turn.transformInverse(new Vector3f(0, -1, 0));
			for (int i = 0; i < l.turns.length; i++) {
				Limb limb = b.limbs.get(i);
				ModelPart part = part(model, limb.name);
				if (part != null) l.turns[i].slerp(new Quaternionf(limb.above).mul(turn(part)), up);
				boolean arm = limb.name.endsWith("_arm"), leg = b.two && limb.name.endsWith("_leg");
				if (!arm && !leg) continue;
				Vector3f now = l.turns[i].transform(limb.box.middle()).normalize();
				l.turns[i].set(new Quaternionf().slerp(new Quaternionf().rotationTo(now, down), arm ? hands : feet).mul(l.turns[i]));
			}
			// Always on the ground, neither in it nor above it.
			double low = lowest(b, turn, at, l.turns) + camera.y, hold = Math.min(1, Math.min(l.up, 1 - l.up) * 4);
			at.y += (l.ground - low) * hold;
		}
		Matrix4f wanted = new Matrix4f().translation((float) at.x, (float) at.y, (float) at.z).rotate(turn).scale(b.size).translate(-b.middle.x, -b.middle.y, -b.middle.z);
		pose.mulPose(usual.invert().mul(wanted));
	}

	private static double lowest(Body b, Quaternionf turn, Vector3d at, Quaternionf[] turns) {
		Vector3f y = turn.transformInverse(new Vector3f(0, 1, 0));
		Vector3d half = b.doll.trunk.half;
		double low = -(Math.abs(y.x) * half.x + Math.abs(y.y) * half.y + Math.abs(y.z) * half.z);
		for (int i = 0; i < turns.length; i++) {
			Limb limb = b.limbs.get(i);
			Vector3f middle = turns[i].transform(limb.box.middle()).add(limb.joint).sub(b.middle).mul(b.size), own = turns[i].transformInverse(new Vector3f(y));
			Vector3d h = b.doll.limbs.get(i).half;
			low = Math.min(low, middle.dot(y) - Math.abs(own.x) * h.x - Math.abs(own.y) * h.y - Math.abs(own.z) * h.z);
		}
		return at.y + low;
	}

	/** After the game has put arms and legs in place, armour included. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof LivingEntityRenderState creature)) return;
		Look l = creature.getData(LOOK);
		if (l == null || l.turns == null) return;
		if (l.up <= 0) model.resetPose();
		for (int i = 0; i < l.turns.length; i++) {
			Limb limb = l.body.limbs.get(i);
			ModelPart part = part(model, limb.name);
			if (part == null) continue;
			Quaternionf own = new Quaternionf(limb.above).conjugate().mul(l.turns[i]);
			Vector3f a = new Matrix3f().set(own).getEulerAnglesZYX(new Vector3f());
			part.setRotation(a.x, a.y, a.z);
			if (l.headless && head(limb.name)) part.xScale = part.yScale = part.zScale = 0;
		}
	}

	// ------------------------------------------------------------------ camera

	/** Through the eyes of the body that falls. Whoever wants a calm picture watches from behind instead. */
	private static boolean eyes() {
		return !EventView.calm();
	}

	static void frame(float seconds) {
		Minecraft client = Minecraft.getInstance();
		Body b = own();
		if (b == null || b.doll == null) {
			mix = 0;
			focus = null;
			roll = wide = 0;
			return;
		}
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true), up = b.rising() ? Math.clamp((b.age + partial - b.up) / RISE, 0, 1) : 0;
		LocalPlayer p = client.player;
		if (!eyes()) {
			mix = !b.rising() || up < 0.45F ? 1 : 0;
			Vector3d at = b.doll.trunk.at(partial);
			Vec3 now = new Vec3(at.x, at.y, at.z);
			// Follows softly, so that not every tumble shakes the picture.
			focus = focus == null || focus.distanceToSqr(now) > 36 ? now : focus.lerp(now, 1 - Math.exp(-seconds * 11));
			return;
		}
		mix = 1 - Style.easeInOut(up);
		Doll.Part head = b.head();
		// How the head has turned since it has lost its strength. The mouse still looks around within that.
		Quaternionf turned = new Quaternionf(head.turn(partial).mul(b.straight));
		if (focus == null) b.felt.identity();
		b.felt.slerp(turned, 1 - (float) Math.exp(-seconds * 18));
		// Close behind the face, there the chest is not in the way all the time. In the model up and ahead are both negative.
		Vector3d at = head.turn(partial).transform(new Vector3d(0, -0.4, -0.4).mul(head.half)).add(head.at(partial));
		focus = new Vec3(at.x, at.y, at.z);
		Quaternionf view = new Quaternionf().slerp(b.felt, mix).mul(new Quaternionf().rotationYXZ(Mth.PI - p.getViewYRot(partial) * Mth.DEG_TO_RAD, -p.getViewXRot(partial) * Mth.DEG_TO_RAD, 0));
		Vector3f angles = view.getEulerAnglesYXZ(new Vector3f());
		yaw = 180 - angles.y * Mth.RAD_TO_DEG;
		pitch = -angles.x * Mth.RAD_TO_DEG;
		roll = angles.z * Mth.RAD_TO_DEG;
		wide += ((b.rising() ? 0 : (float) Math.min(14, b.doll.speed().length() * 14)) - wide) * (1 - (float) Math.exp(-seconds * 5));
	}

	static float roll() {
		return shows() ? roll : 0;
	}

	/** Right before the end nobody wants to see the own neck. */
	static boolean inside() {
		return eyes() && mix < 0.75F;
	}

	private static boolean shows() {
		Minecraft client = Minecraft.getInstance();
		return mix > 0.001F && focus != null && ClientOptions.get().cameraEvents && client.options.getCameraType().isFirstPerson();
	}

	static CameraRig.Shot shot(LocalPlayer p, float partial) {
		if (!shows()) return null;
		Minecraft client = Minecraft.getInstance();
		if (eyes()) return new CameraRig.Shot(p.getEyePosition(partial).lerp(focus, mix), yaw, pitch, client.options.fov().get() + wide);
		Vec3 look = p.getViewVector(partial), from = focus.add(0, 0.35, 0), goal = from.subtract(look.scale(3.6 * Math.max(0.4, p.getScale()))).add(0, 0.35, 0);
		var hit = client.level.clip(new ClipContext(from, goal, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
		if (hit.getType() != HitResult.Type.MISS) goal = hit.getLocation().lerp(from, 0.12);
		return new CameraRig.Shot(goal, p.getViewYRot(partial), p.getViewXRot(partial), client.options.fov().get());
	}
}
