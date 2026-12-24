package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.events.Heads;
import dev.lockout.events.Shape;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

/** Bends the models of creatures: bellies, heads and bodies that lean over. Armour and capes follow, because they use the same names. */
public final class Bodies {
	/** What the picture of one creature looks like in this frame. */
	private record Look(float width, float head, float roll, float wobble, float flat) {
	}

	private static final class Body {
		private float width = 1, goal = 1, speed;
		private float roll, lean;
		private float head = 1;
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:look");
	private static final Map<Integer, Body> BODIES = new HashMap<>();
	/** Who has been jumped on, and when. */
	private static final Map<Integer, Float> FLAT = new HashMap<>();

	private Bodies() {
	}

	static void clear() {
		BODIES.clear();
		FLAT.clear();
		Shape.forget(true);
	}

	static boolean accept(String what, CompoundTag tag) {
		int id = tag.getIntOr("entity", -1);
		switch (what) {
			case "shape" -> BODIES.computeIfAbsent(id, i -> new Body()).goal = tag.getFloatOr("w", 1);
			case "lean" -> BODIES.computeIfAbsent(id, i -> new Body()).lean = tag.getIntOr("side", 0);
			case "flat" -> FLAT.put(id, EventView.now());
			default -> {
				return false;
			}
		}
		return true;
	}

	static void lean(int entity, int side) {
		BODIES.computeIfAbsent(entity, i -> new Body()).lean = side;
	}

	static void tick() {
		Heads.set(true, ClientMatch.present && ClientMatch.isEvents() && EventView.active("big_heads"));
		if (BODIES.isEmpty()) return;
		boolean fat = EventView.active("diet"), wall = EventView.active("wall_run");
		var level = Minecraft.getInstance().level;
		BODIES.entrySet().removeIf(e -> {
			Body b = e.getValue();
			if (!fat) b.goal = 1;
			if (!wall) b.lean = 0;
			// A belly swings a little further than it should, and back.
			b.speed = (b.speed + (b.goal - b.width) * 0.22F) * 0.72F;
			b.width += b.speed;
			b.roll += (b.lean * 34 - b.roll) * 0.35F;
			Entity entity = level.getEntity(e.getKey());
			if (entity != null) Shape.set(entity, b.goal);
			return b.goal == 1 && b.lean == 0 && Math.abs(b.width - 1) < 0.01F && Math.abs(b.roll) < 0.5F;
		});
	}

	/** Notes down what belongs to this creature, as long as it is still known who it is. */
	public static void extract(Entity entity, EntityRenderState state) {
		Body body = BODIES.get(entity.getId());
		float big = ClientMatch.present && ClientMatch.isEvents() && Heads.has(entity) ? EventView.strength("big_heads", 14, 10) : 0;
		float flat = FLAT.containsKey(entity.getId()) ? Math.min(1, (EventView.now() - FLAT.get(entity.getId())) / 4) : 0;
		if (body == null && big <= 0 && flat <= 0) {
			state.setData(LOOK, null);
			return;
		}
		float head = big <= 0 ? 1 : 1 + (Heads.SIZE - 1) * Style.easeBack(Math.min(1, big));
		state.setData(LOOK, new Look(body == null ? 1 : body.width, head, body == null ? 0 : body.roll, big, flat));
		// It does not fall over, it is already as low as it gets.
		if (flat > 0 && state instanceof LivingEntityRenderState living) living.deathTime = 0;
	}

	/** Right after the creature has been turned to where it looks. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look look = state.getData(LOOK);
		if (look == null) return;
		if (look.flat > 0) pose.scale(1 + 0.7F * look.flat, 1 - 0.93F * look.flat, 1 + 0.7F * look.flat);
		if (look.roll != 0) {
			pose.rotate(Axis.ZP.rotationDegrees(look.roll));
			pose.translate(0, Math.abs(look.roll) * -0.004F, 0);
		}
	}

	private static ModelPart part(ModelPart root, String name) {
		return root.hasChild(name) ? root.getChild(name) : null;
	}

	/** After the game has put arms and legs in place. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof LivingEntityRenderState living)) return;
		Look look = living.getData(LOOK);
		if (look == null) return;
		ModelPart root = model.root();
		ModelPart head = part(root, "head");
		if (head != null && look.head != 1) {
			float nod = 1 + 0.05F * look.wobble * Mth.sin(living.ageInTicks * 0.35F);
			head.xScale *= look.head;
			head.yScale *= look.head * nod;
			head.zScale *= look.head;
		}
		float w = look.width;
		if (Math.abs(w - 1) < 0.005F) return;
		ModelPart body = part(root, "body");
		if (body == null) return;
		boolean fat = w > 1;
		float deep = fat ? 1 + (w - 1) * 1.7F : w, limb = fat ? 1 + (w - 1) * 0.42F : w * 0.95F;
		body.xScale *= fat ? 1 + (w - 1) * 0.95F : w * w;
		body.zScale *= deep;
		if (head != null) {
			// Cheeks, but not many.
			float face = fat ? 1 + (w - 1) * 0.16F : 0.55F + 0.45F * w;
			head.xScale *= face;
			head.zScale *= face;
			head.yScale *= fat ? 1 : 1.06F;
		}
		float side = fat ? 1 + (w - 1) * 0.95F : w * w;
		for (String name : new String[]{"right_arm", "left_arm", "right_leg", "left_leg"}) {
			ModelPart limbs = part(root, name);
			if (limbs == null) continue;
			boolean arm = name.endsWith("arm");
			limbs.x = arm ? Math.signum(limbs.x) * (4 * side + limb) : limbs.x * (fat ? 1 + (w - 1) * 0.6F : w);
			limbs.xScale *= limb;
			limbs.zScale *= limb;
			// Arms have to go around the belly.
			if (arm && fat) limbs.zRot += (limbs.x < 0 ? 1 : -1) * (w - 1) * 0.28F;
		}
	}
}
