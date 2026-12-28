package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Cows that move like bulls, and zombies that move like cows. */
final class RolesView {
	private record Move(String act, float since, int ticks) {
	}

	/** @param tame a monster that has nothing against anybody */
	private record Look(String act, float age, int ticks, EntityType<?> type, boolean tame) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:roles");
	private static final Identifier STAR = Lockout.id("textures/entity/sick_star.png");
	private static final Map<Integer, Move> MOVES = new HashMap<>();

	private RolesView() {
	}

	static void clear() {
		MOVES.clear();
	}

	static void accept(CompoundTag tag, float now) {
		MOVES.put(tag.getIntOr("entity", -1), new Move(tag.getStringOr("act", "none"), now, tag.getIntOr("ticks", 0)));
	}

	static void tick(ClientLevel level, float now) {
		if (MOVES.isEmpty()) return;
		if (EventView.get("role_swap") == null) MOVES.clear();
		else MOVES.keySet().removeIf(id -> level.getEntity(id) == null);
	}

	static void extract(Entity entity, EntityRenderState state) {
		if (!(state instanceof LivingEntityRenderState)) return;
		state.setData(LOOK, null);
		if (!EventView.active("role_swap")) return;
		boolean tame = entity instanceof Enemy && !(entity instanceof EnderDragon) && !(entity instanceof WitherBoss);
		Move move = MOVES.get(entity.getId());
		if (move == null && !tame) return;
		state.setData(LOOK, new Look(move == null ? "none" : move.act, move == null ? 0 : EventView.now() - move.since, move == null ? 0 : move.ticks, entity.getType(), tame));
	}

	private static float in(float age, float ticks) {
		return Style.easeInOut(Math.clamp(age / ticks, 0, 1));
	}

	/** How far down a grazing one is, 0 to 1. */
	private static float down(Look l) {
		return l.act.equals("graze") ? Math.min(in(l.age, 10), in(l.ticks - l.age, 9)) : 0;
	}

	// ------------------------------------------------------------------ whole body

	/** In blocks, before the model. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look l = state.getData(LOOK);
		if (l == null) return;
		switch (l.act) {
			case "charge" -> {
				if (l.type == EntityTypes.CHICKEN || EventView.calm()) return;
				// The back goes up and down with every bound.
				float beat = stride(l), strong = in(l.age, 3) * in(l.ticks + 6 - l.age, 6);
				pose.translate(0, Math.max(0, Mth.sin(beat)) * 0.11F * strong, 0);
				pose.rotate(Axis.XP.rotationDegrees(Mth.cos(beat) * 7 * strong));
			}
			case "stun" -> {
				float weak = in(l.age, 4) * in(l.ticks - l.age, 8);
				if (!EventView.calm()) pose.rotate(Axis.ZP.rotationDegrees(Mth.sin(l.age * 0.28F) * 5 * weak));
			}
			case "fuse" -> {
				// Swells like a creeper, slowly first and then all at once.
				float g = Math.clamp(l.age / 30, 0, 1), wobble = 1 + Mth.sin(g * 100) * g * 0.01F;
				g *= g;
				g *= g;
				pose.scale((1 + g * 0.4F) * wobble, (1 + g * 0.1F) / wobble, (1 + g * 0.4F) * wobble);
			}
			case "warn" -> {
				if (l.type == EntityTypes.CHICKEN) pose.scale(1 + 0.12F * in(l.age, 5), 1 - 0.22F * in(l.age, 5), 1 + 0.12F * in(l.age, 5));
			}
			default -> {
			}
		}
	}

	private static float stride(Look l) {
		return l.age * (l.type == EntityTypes.COW ? 0.95F : 1.2F);
	}

	/** White flashes before the bang, 0 for none. */
	public static float flash(LivingEntityRenderState state) {
		Look l = state.getData(LOOK);
		if (l == null || !l.act.equals("fuse")) return 0;
		float g = l.age / 28;
		return (int) (g * 10) % 2 == 0 ? 0 : Math.clamp(g, 0.5F, 1);
	}

	// ------------------------------------------------------------------ limbs

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof LivingEntityRenderState s)) return;
		Look l = s.getData(LOOK);
		if (l == null) return;
		if (model instanceof HumanoidModel<?> human) {
			if (l.tame) human(human, s, l);
			return;
		}
		ModelPart root = model.root();
		if (!root.hasChild("head")) return;
		ModelPart head = root.getChild("head");
		if (l.tame) {
			float k = down(l), chew = k * Mth.sin(l.age * 0.75F);
			if (root.hasChild("body") && l.type == EntityTypes.CREEPER) {
				// Bends over at the hips, which are its feet.
				ModelPart body = root.getChild("body");
				float lean = 1.55F * k, hip = body.y + 12;
				body.xRot = lean;
				body.y = hip - 12 * Mth.cos(lean);
				body.z = -12 * Mth.sin(lean);
				head.y = body.y;
				head.z = body.z;
				head.xRot = Mth.lerp(k, head.xRot, 1.25F + chew * 0.12F);
				head.yRot *= 1 - k;
			} else {
				head.xRot = Mth.lerp(k, head.xRot, 0.6F + chew * 0.12F);
				head.y += 1.5F * k;
			}
			return;
		}
		if (!root.hasChild("right_front_leg")) return;
		ModelPart fr = root.getChild("right_front_leg"), fl = root.getChild("left_front_leg"), hr = root.getChild("right_hind_leg"), hl = root.getChild("left_hind_leg");
		boolean cow = l.type == EntityTypes.COW;
		switch (l.act) {
			case "warn" -> {
				float k = in(l.age, 6), beat = l.age % 9;
				head.y += (cow ? 5 : 4) * k;
				head.z -= k;
				head.xRot = Mth.lerp(k, head.xRot, cow ? 0.6F : 0.75F);
				head.yRot *= 1 - k;
				if (!cow) return;
				// The hoof goes up to the front, tears back over the ground, and comes home.
				float swing = beat < 3 ? Mth.lerp(beat / 3, 0, -0.75F) : beat < 6 ? Mth.lerp(Style.easeInOut((beat - 3) / 3), -0.75F, 0.8F) : Mth.lerp((beat - 6) / 3, 0.8F, 0);
				float lift = beat < 3 ? Mth.sin(beat / 3 * Mth.PI) * 2.2F : beat < 6 ? 0 : Mth.sin((beat - 6) / 3 * Mth.PI) * 1.2F;
				fr.xRot = swing * k;
				fr.y -= lift * k;
				fl.xRot = -0.12F * k;
				// The head throws itself along.
				head.xRot += (beat >= 3 && beat < 7 ? Mth.sin((beat - 3) / 4 * Mth.PI) * 0.22F : 0) * k;
				head.zRot = Mth.sin(l.age * 0.7F) * 0.06F * k;
			}
			case "charge" -> {
				float b = stride(l), k = in(l.age, 3) * in(l.ticks + 6 - l.age, 6);
				// Gallop: both front legs reach out while both hind legs push.
				fr.xRot = Mth.lerp(k, fr.xRot, Mth.cos(b) * 1.1F);
				fl.xRot = Mth.lerp(k, fl.xRot, Mth.cos(b - 0.55F) * 1.1F);
				hr.xRot = Mth.lerp(k, hr.xRot, -Mth.cos(b + 0.2F) * 1.1F);
				hl.xRot = Mth.lerp(k, hl.xRot, -Mth.cos(b - 0.35F) * 1.1F);
				// The head has been down since the warning.
				float low = in(l.ticks + 6 - l.age, 6);
				head.y += (cow ? 4.5F : 3.5F) * low + Mth.sin(b) * 0.6F * k;
				head.z -= 1.3F * low;
				head.xRot = Mth.lerp(low, head.xRot, cow ? 0.65F : 0.8F);
				head.yRot *= 1 - low;
			}
			case "hunt" -> {
				// Comes up again after the hit.
				float low = 1 - in(l.age, 7);
				if (l.type == EntityTypes.PIG) return;
				head.y += 4 * low;
				head.xRot = Mth.lerp(low, head.xRot, 0.65F);
			}
			case "stun" -> {
				float k = in(l.age, 4) * in(l.ticks - l.age, 8);
				head.xRot = Mth.lerp(k, head.xRot, 0.35F);
				head.y += 2 * k;
				head.yRot = Mth.lerp(k, head.yRot, Mth.sin(l.age * 0.28F + 0.8F) * 0.35F);
				head.zRot = Mth.cos(l.age * 0.28F) * 0.22F * k;
				fr.xRot = Mth.lerp(k, fr.xRot, -0.3F);
				fl.xRot = Mth.lerp(k, fl.xRot, 0.12F);
				fr.zRot = 0.14F * k;
				fl.zRot = -0.14F * k;
			}
			case "butt" -> {
				// Down, up into the target, back.
				float a = in(l.age, 3.5F) * in(12 - l.age, 5), hit = Mth.sin(Math.clamp((l.age - 3) / 4, 0, 1) * Mth.PI);
				head.y += 3.5F * a - 4 * hit;
				head.z -= 3 * hit;
				head.xRot = Mth.lerp(a, head.xRot, 0.65F) - 0.8F * hit;
			}
			case "fuse" -> {
				head.xRot = Mth.lerp(in(l.age, 6), head.xRot, -0.15F);
				if (!EventView.calm()) head.zRot = Mth.sin(l.age * 2.6F) * 0.05F * Math.min(1, l.age / 15);
			}
			default -> {
			}
		}
	}

	/** No outstretched arms any more, and for eating down on hands and knees. */
	private static void human(HumanoidModel<?> m, LivingEntityRenderState s, Look l) {
		float walk = s.walkAnimationPos * 0.6662F, k = down(l);
		m.rightArm.xRot = Mth.cos(walk + Mth.PI) * s.walkAnimationSpeed;
		m.leftArm.xRot = Mth.cos(walk) * s.walkAnimationSpeed;
		m.rightArm.yRot = m.leftArm.yRot = 0;
		m.rightArm.zRot = 0.05F;
		m.leftArm.zRot = -0.05F;
		if (k <= 0) return;
		float long0 = 24 - m.rightLeg.y, hip = m.rightLeg.y, back = hip - m.body.y;
		// Those with very long legs cannot kneel, they fold up.
		boolean kneels = long0 < 14;
		float lower = kneels ? (long0 - 2.2F) * k : 0, lean = (kneels ? 1.12F : 1.75F) * k, y = hip + lower - back * Mth.cos(lean), z = -back * Mth.sin(lean);
		m.body.xRot = lean;
		m.body.y = y;
		m.body.z = z;
		m.head.y = y - Mth.sin(lean) * 0.5F;
		m.head.z = z;
		float chew = Mth.sin(l.age * 0.75F);
		m.head.xRot = Mth.lerp(k, m.head.xRot, (kneels ? 0.75F : 1.3F) + chew * 0.13F);
		m.head.yRot *= 1 - k * 0.8F;
		for (int side = -1; side <= 1; side += 2) {
			ModelPart arm = side < 0 ? m.rightArm : m.leftArm, leg = side < 0 ? m.rightLeg : m.leftLeg;
			arm.y = y + 2 * Mth.cos(lean);
			arm.z = z + 2 * Mth.sin(lean);
			arm.xRot = Mth.lerp(k, arm.xRot, kneels ? -0.12F : -0.3F);
			arm.zRot = -side * 0.12F * k;
			if (!kneels) continue;
			leg.y = hip + lower;
			leg.xRot = Mth.lerp(k, leg.xRot, 1.5F);
			leg.yRot = -side * 0.08F * k;
		}
	}

	// ------------------------------------------------------------------ stars

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		MOVES.forEach((id, m) -> {
			if (!m.act.equals("stun") || !(level.getEntity(id) instanceof LivingEntity e) || !e.isAlive()) return;
			float age = now - m.since, k = Math.min(in(age, 5), in(m.ticks - age, 6));
			if (k <= 0.02F) return;
			Vec3 head = e.getPosition(partial).add(Vec3.directionFromRotation(0, e.yBodyRot).scale(e.getBbWidth() * 0.65)).add(0, e.getBbHeight() + 0.12, 0);
			for (int i = 0; i < 4; i++) {
				double a = age * 0.22 + i * Math.PI / 2;
				World3D.sprite(pose, out, camera, STAR, head.add(Math.cos(a) * 0.42, Math.sin(a * 2) * 0.05, Math.sin(a) * 0.42), 0.24F * k, Mth.sin(age * 0.2F + i) * 0.3F, 0xFFFFFFFF, LightCoordsUtil.FULL_BRIGHT);
			}
		});
	}
}
