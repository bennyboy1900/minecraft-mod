package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Bleeding;
import dev.lockout.events.WindUp;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Arms that wind up or shrink, lungs and wounds, a shell, the target on every back, and whatever has just hit somebody in the face. */
public final class HabitView {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Identifier EDGE = Lockout.id("textures/event/dark_edge.png"), RIM = Lockout.id("textures/event/shell_rim.png"),
			SHELL = Identifier.withDefaultNamespace("textures/entity/turtle/turtle.png"), TARGET = Identifier.withDefaultNamespace("textures/block/target_top.png");
	private static final Identifier[] CUTS = new Identifier[Bleeding.MOST], BANDS = new Identifier[Bleeding.MOST];
	private static final int SPLAT = 90, THROWN = 26;

	static {
		for (int i = 0; i < Bleeding.MOST; i++) {
			CUTS[i] = Lockout.id("textures/entity/wound/cut" + i + ".png");
			BANDS[i] = Lockout.id("textures/entity/wound/band" + i + ".png");
		}
	}

	/** Everything that slides from one look to the other, now and one tick ago. */
	private static final class Body {
		static final int CHARGE = 0, STUB = 1, TIRED = 2, SHELL = 3, BREATH = 4;
		final float[] now = new float[5], before = new float[5];
		float loose = -1000, knocked = -100;
		int stage, open, closed;

		float at(int what, float t) {
			return Mth.lerp(t, before[what], now[what]);
		}
	}

	private record Look(float charge, float stub, float tired, float shell, float breath, float loose, float knocked, int open, int closed, float time) {
	}

	private static final class Drop {
		Vec3 at, way;
		float size, landed = -1, since;
	}

	private static final class Thrown {
		ItemStack stack;
		Vec3 at, before, way;
		float since, spin, turn;
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:habits");
	/** How long ago the target on this back has been hit. */
	private static final RenderStateDataKey<Float> BACK = RenderStateDataKey.create(() -> "lockout:back");
	private static final Map<Integer, Body> BODIES = new HashMap<>();
	private static final Map<Integer, Float> STRUCK = new HashMap<>();
	private static final List<Drop> DROPS = new ArrayList<>();
	private static final List<Thrown> THROWS = new ArrayList<>();
	private static Item used;
	private static float usedAt = -100, drip = -100, bandaged = -100;
	private static ModelPart shell;
	/** How hot the item is that is about to be drawn. */
	private static float heat;

	private HabitView() {
	}

	static void clear() {
		BODIES.clear();
		STRUCK.clear();
		DROPS.clear();
		THROWS.clear();
		used = null;
		usedAt = drip = bandaged = -100;
	}

	private static boolean on(String id) {
		return !CameraRig.onStage() && EventView.active(id);
	}

	private static LocalPlayer own() {
		return Minecraft.getInstance().player;
	}

	private static boolean eyes() {
		return Minecraft.getInstance().options.getCameraType().isFirstPerson();
	}

	private static Body body(int id) {
		return BODIES.computeIfAbsent(id, i -> new Body());
	}

	// ------------------------------------------------------------------ news

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		int entity = tag.getIntOr("entity", -1);
		boolean me = own() != null && own().getId() == entity;
		switch (what) {
			case "wind_loose" -> {
				Body b = body(entity);
				b.loose = now;
				b.stage = 0;
			}
			case "wounds" -> {
				Body b = body(entity);
				b.open = tag.getIntOr("open", 0);
				b.closed = tag.getIntOr("closed", 0);
				Entity e = Minecraft.getInstance().level.getEntity(entity);
				String how = tag.getStringOr("how", "");
				if (e != null && !(me && eyes())) for (int i = 0; i < (how.equals("hit") ? 7 : how.equals("drip") ? 2 + b.open : 0); i++) bleed(e, now, how.equals("hit") ? 0.09 : 0.03);
				if (me && how.equals("drip")) drip = now;
				if (me && how.equals("bandage")) bandaged = now;
			}
			case "shell_hit" -> {
				body(entity).knocked = now;
				if (me) EventCamera.shake(0.22F);
			}
			case "bullseye" -> {
				STRUCK.put(entity, now);
				if (me) EventCamera.shake(0.5F);
			}
			case "slap" -> {
				Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(tag.getStringOr("item", "minecraft:air")));
				if (me) {
					used = item;
					usedAt = now;
				}
				Entity by = Minecraft.getInstance().level.getEntity(entity);
				if (by == null || item == net.minecraft.world.item.Items.AIR || tag.getDoubleOr("worth", 0) < 1) return true;
				// It bounces off to the side, so that it does not fly into anybody's eyes.
				Vec3 way = at.subtract(by.position()).multiply(1, 0, 1).normalize(), side = way.yRot(Mth.HALF_PI).scale(RANDOM.nextBoolean() ? 1 : -1);
				Thrown t = new Thrown();
				t.stack = new ItemStack(item);
				t.at = t.before = at.subtract(way.scale(0.3));
				t.way = side.scale(0.1 + RANDOM.nextDouble() * 0.05).add(way.scale(-0.02)).add(0, 0.28, 0);
				t.since = now;
				t.turn = (RANDOM.nextBoolean() ? 1 : -1) * (26 + RANDOM.nextFloat() * 14);
				t.spin = RANDOM.nextFloat() * 360;
				THROWS.add(t);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void bleed(Entity e, float now, double hard) {
		Drop d = new Drop();
		Vec3 out = new Vec3(RANDOM.nextGaussian(), 0, RANDOM.nextGaussian()).normalize();
		d.at = e.position().add(0, e.getBbHeight() * (0.35 + RANDOM.nextDouble() * 0.4), 0).add(out.scale(0.24));
		d.way = out.scale(hard * (0.4 + RANDOM.nextDouble())).add(0, hard * RANDOM.nextDouble(), 0);
		d.size = 0.028F + RANDOM.nextFloat() * 0.02F;
		d.since = now;
		DROPS.add(d);
		if (DROPS.size() > 160) DROPS.removeFirst();
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level, float now) {
		boolean charge = on("wind_up"), stub = on("trex_arms"), air = on("out_of_breath"), wounds = on("bleeding"), turtle = on("turtle");
		DROPS.removeIf(d -> d.landed >= 0 ? now - d.landed > SPLAT : now - d.since > 60 || now < d.since - 5);
		for (Drop d : DROPS) if (d.landed < 0) {
			Vec3 to = d.at.add(d.way);
			BlockPos pos = BlockPos.containing(to);
			var shape = level.getBlockState(pos).getCollisionShape(level, pos);
			double top = shape.isEmpty() ? -1 : pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
			if (top > to.y) {
				to = new Vec3(to.x, top + 0.004 + RANDOM.nextDouble() * 0.004, to.z);
				d.landed = now;
			}
			d.at = to;
			d.way = d.way.scale(0.98).add(0, -0.045, 0);
		}
		THROWS.removeIf(t -> now - t.since > THROWN || now < t.since - 5);
		for (Thrown t : THROWS) {
			t.before = t.at;
			Vec3 to = t.at.add(t.way);
			BlockPos pos = BlockPos.containing(to.x, to.y - 0.15, to.z);
			if (t.way.y < 0 && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
				t.way = new Vec3(t.way.x * 0.6, -t.way.y * 0.4, t.way.z * 0.6);
				t.turn *= 0.5F;
			} else t.at = to;
			t.way = t.way.scale(0.97).add(0, -0.045, 0);
			t.spin += t.turn;
		}
		STRUCK.values().removeIf(s -> now - s > 20);
		if (!charge && !stub && !air && !wounds && !turtle && BODIES.isEmpty()) return;
		boolean any = charge || stub || air || wounds || turtle;
		EventView.Live live = EventView.get("wind_up");
		for (AbstractClientPlayer p : level.players()) {
			Body b = body(p.getId());
			boolean there = p.isAlive() && !p.isSpectator(), me = p == own();
			System.arraycopy(b.now, 0, b.before, 0, b.now.length);
			if (charge && b.loose < -500) b.loose = now;
			float wound = charge && there ? Math.clamp((now - b.loose) / WindUp.FULL, 0, 1) : 0;
			// Up slowly, down in a moment.
			b.now[Body.CHARGE] = wound >= b.now[Body.CHARGE] ? wound : Math.max(wound, b.now[Body.CHARGE] - 0.34F);
			if (charge && there) stages(level, p, b, wound, me);
			b.now[Body.STUB] += ((stub && there ? 1 : 0) - b.now[Body.STUB]) * 0.25F;
			b.now[Body.SHELL] += Math.clamp((turtle && there && p.isShiftKeyDown() && !p.isPassenger() ? 1 : 0) - b.now[Body.SHELL], -0.22F, 0.26F);
			float left = Math.clamp(p.getAirSupply() / (float) p.getMaxAirSupply(), 0, 1);
			b.now[Body.TIRED] += ((air && there && !p.isUnderWater() ? 1 - left : 0) - b.now[Body.TIRED]) * 0.2F;
			b.now[Body.BREATH] += 0.055F + 0.085F * b.now[Body.TIRED];
			if (air && there) breathe(level, p, b, me);
			if (!wounds) b.open = b.closed = 0;
			else if (there && b.open > 0 && !(me && eyes()) && RANDOM.nextInt(60) < b.open * (p.isShiftKeyDown() ? 1 : 3)) bleed(p, now, 0.015);
			any |= b.now[Body.CHARGE] > 0.004F || b.now[Body.STUB] > 0.004F || b.now[Body.TIRED] > 0.004F || b.now[Body.SHELL] > 0.004F;
		}
		if (!any) BODIES.clear();
	}

	/** Three clicks on the way up, the last one rings. */
	private static void stages(ClientLevel level, AbstractClientPlayer p, Body b, float wound, boolean me) {
		int stage = wound >= 1 ? 3 : wound >= 0.66F ? 2 : wound >= 0.33F ? 1 : 0;
		if (stage <= b.stage) return;
		b.stage = stage;
		SoundEvent sound = stage == 1 ? SoundEvents.CROSSBOW_QUICK_CHARGE_1.value() : stage == 2 ? SoundEvents.CROSSBOW_QUICK_CHARGE_2.value() : SoundEvents.RESPAWN_ANCHOR_CHARGE;
		level.playLocalSound(p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, me ? 0.55F : 0.3F, stage == 3 ? 1.5F : 0.9F + stage * 0.15F, false);
	}

	private static void breathe(ClientLevel level, AbstractClientPlayer p, Body b, boolean me) {
		float tired = b.now[Body.TIRED];
		// Out with every full turn.
		if (Mth.floor(b.now[Body.BREATH] - 0.5F) == Mth.floor(b.before[Body.BREATH] - 0.5F) || tired < 0.35F) return;
		if (me) level.playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.25F + 0.4F * tired, 1.25F + RANDOM.nextFloat() * 0.1F, false);
		if (me && eyes()) return;
		Vec3 look = Vec3.directionFromRotation(p.getXRot() * 0.5F, p.getYHeadRot()), mouth = p.getEyePosition().add(look.scale(0.36)).add(0, -0.2 - 0.25 * bent(tired), 0).add(look.multiply(1, 0, 1).scale(0.1));
		for (int i = 0; i < 1 + Math.round(tired * 2); i++) {
			var puff = Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.WHITE_SMOKE, mouth.x, mouth.y, mouth.z,
					look.x * (0.05 + RANDOM.nextDouble() * 0.04) + RANDOM.nextGaussian() * 0.008, 0.004 + RANDOM.nextDouble() * 0.012, look.z * (0.05 + RANDOM.nextDouble() * 0.04) + RANDOM.nextGaussian() * 0.008);
			if (puff == null) continue;
			puff.scale(0.4F + RANDOM.nextFloat() * 0.15F);
			if (puff instanceof SingleQuadParticle quad) quad.setColor(0.86F, 0.9F, 0.95F);
		}
	}

	/** From here on the hands go to the knees. */
	private static float bent(float tired) {
		return Style.easeInOut((tired - 0.55F) / 0.3F);
	}

	// ------------------------------------------------------------------ bodies

	public static void extract(Entity entity, EntityRenderState state) {
		if (state instanceof LivingEntityRenderState && !(entity instanceof EnderDragon))
			state.setData(BACK, on("bullseye") && entity.isAlive() ? EventView.now() - STRUCK.getOrDefault(entity.getId(), -1000F) : null);
		if (state instanceof AvatarRenderState) state.setData(LOOK, look(BODIES.get(entity.getId())));
	}

	private static Look look(Body b) {
		if (b == null) return null;
		float t = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), now = EventView.now();
		return new Look(b.at(Body.CHARGE, t), b.at(Body.STUB, t), b.at(Body.TIRED, t), b.at(Body.SHELL, t), b.at(Body.BREATH, t), now - b.loose, now - b.knocked, b.open, b.closed, now);
	}

	private static Look look(Object state) {
		return state instanceof EntityRenderState s ? s.getData(LOOK) : null;
	}

	private static Look mine() {
		return own() == null ? null : look(BODIES.get(own().getId()));
	}

	public static void model(Model<?> model, Object state) {
		Look l = look(state);
		if (l == null || !(model instanceof HumanoidModel<?> m) || !(state instanceof AvatarRenderState s)) return;
		if (l.tired > 0.05F) pant(m, s, l);
		if (l.charge > 0.02F) wind(m, s, l);
		if (l.stub > 0.01F) stubs(m, s, l);
		if (l.shell > 0.01F) hide(m, l);
	}

	private static float tremble(Look l) {
		float k = Math.clamp((l.charge - 0.45F) / 0.55F, 0, 1);
		return k * k * (Mth.sin(l.time * 3.1F) + 0.5F * Mth.sin(l.time * 5.3F + 1));
	}

	/** The arm goes up and far back, the shoulders turn with it, the other hand points at whoever is going to get it. */
	private static void wind(HumanoidModel<?> m, AvatarRenderState s, Look l) {
		if (s.swingAnimation > 0 && l.loose > 1 || s.isUsingItem) return;
		boolean right = s.mainArm == HumanoidArm.RIGHT;
		int side = right ? 1 : -1;
		ModelPart arm = right ? m.rightArm : m.leftArm, other = right ? m.leftArm : m.rightArm;
		float k = Style.easeInOut(l.charge), shake = tremble(l), turn = 0.55F * k * side;
		m.body.yRot += turn;
		// Both shoulders hang on the body.
		for (ModelPart a : new ModelPart[]{m.rightArm, m.leftArm}) {
			float x = a.x, z = a.z;
			a.x = x * Mth.cos(turn) + z * Mth.sin(turn);
			a.z = z * Mth.cos(turn) - x * Mth.sin(turn);
		}
		arm.xRot = Mth.lerp(k, arm.xRot, -3.0F) + 0.035F * shake;
		arm.yRot = Mth.lerp(k, arm.yRot, turn * 0.6F);
		arm.zRot = Mth.lerp(k, arm.zRot, side * 0.3F) + 0.025F * shake;
		other.xRot = Mth.lerp(k, other.xRot, -1.15F);
		other.yRot = Mth.lerp(k, other.yRot, turn * 0.35F);
		// A step back with one leg, but only while standing.
		float still = k * (1 - Math.min(1, s.walkAnimationSpeed * 2.5F));
		(right ? m.rightLeg : m.leftLeg).xRot += 0.34F * still;
		(right ? m.leftLeg : m.rightLeg).xRot -= 0.26F * still;
	}

	/** Held in front of the chest, and never quite calm. */
	private static void stubs(HumanoidModel<?> m, AvatarRenderState s, Look l) {
		float k = l.stub, size = Mth.lerp(Style.easeInOut(k), 1, 0.5F);
		for (int i = -1; i <= 1; i += 2) {
			ModelPart arm = i > 0 ? m.leftArm : m.rightArm;
			boolean busy = (s.mainArm == HumanoidArm.LEFT) == i > 0 && s.swingAnimation > 0;
			arm.xScale = arm.yScale = arm.zScale = size;
			arm.x -= i * 0.55F * k;
			arm.y += 0.9F * k;
			arm.z -= 0.9F * k;
			if (busy) continue;
			float run = Math.min(1, s.walkAnimationSpeed), wiggle = 0.09F * Mth.sin(l.time * 0.35F + i) + run * 0.3F * Mth.sin(l.time * 1.5F + i * 0.8F);
			arm.xRot = Mth.lerp(k, arm.xRot, -1.0F + wiggle);
			arm.yRot = Mth.lerp(k, arm.yRot, i * 0.18F);
			arm.zRot = Mth.lerp(k, arm.zRot, i * -0.05F);
		}
	}

	/** The chest goes up and down, and in the end the hands go to the knees. */
	private static void pant(HumanoidModel<?> m, AvatarRenderState s, Look l) {
		if (s.isVisuallySwimming || s.isPassenger || s.isFallFlying) return;
		float breath = Mth.sin(l.breath * Mth.TWO_PI), still = 1 - Math.min(1, s.walkAnimationSpeed * 2.2F), low = bent(l.tired) * still * (s.isCrouching ? 0 : 1);
		float bend = 0.62F * low + 0.05F * l.tired * breath, back = 12 * Mth.sin(bend), sink = 12 * (1 - Mth.cos(bend));
		m.body.xRot += bend;
		// The feet stay where they are, the shoulders come forward.
		float shift = back * 0.75F, lift = 0.4F * l.tired * breath;
		for (ModelPart part : new ModelPart[]{m.body, m.head, m.leftArm, m.rightArm}) {
			part.z -= shift;
			part.y += sink;
		}
		m.leftLeg.z += back - shift;
		m.rightLeg.z += back - shift;
		m.head.xRot += low * 0.3F - 0.1F * l.tired * breath;
		m.head.y -= lift * 0.5F;
		for (int i = -1; i <= 1; i += 2) {
			ModelPart arm = i > 0 ? m.leftArm : m.rightArm;
			arm.y -= lift;
			if ((s.mainArm == HumanoidArm.LEFT) == i > 0 && s.swingAnimation > 0) continue;
			arm.xRot = Mth.lerp(low, arm.xRot, 0.32F);
			arm.yRot = Mth.lerp(low, arm.yRot, 0);
			arm.zRot = Mth.lerp(low, arm.zRot, i * -0.12F) - i * 0.05F * l.tired * breath * (1 - low);
		}
	}

	/** Down on the belly, everything pulled in, only the eyes look out. */
	private static void hide(HumanoidModel<?> m, Look l) {
		float k = Style.easeInOut(l.shell), jolt = l.knocked < 8 ? (1 - l.knocked / 8) * Mth.sin(l.knocked * 2.4F) : 0;
		place(m.body, k, 0, 17.6F, -6.5F, Mth.HALF_PI + 0.1F * jolt, 1);
		m.body.yRot = Mth.lerp(k, m.body.yRot, 0);
		m.body.zRot = 0.07F * jolt * k;
		float peek = 1.6F + 0.5F * Mth.sin(l.time * 0.13F) - 3 * Math.abs(jolt);
		place(m.head, k, 0, 21.4F, -3.6F - peek, m.head.xRot, 0.82F);
		for (int i = -1; i <= 1; i += 2) {
			place(i > 0 ? m.leftArm : m.rightArm, k, i * 5.6F, 20.4F, -3.5F, -1.2F, 0.5F);
			place(i > 0 ? m.leftLeg : m.rightLeg, k, i * 4.6F, 20.6F, 6.5F, 1.2F, 0.42F);
		}
	}

	private static void place(ModelPart p, float k, float x, float y, float z, float xRot, float size) {
		p.x = Mth.lerp(k, p.x, x);
		p.y = Mth.lerp(k, p.y, y);
		p.z = Mth.lerp(k, p.z, z);
		p.xRot = Mth.lerp(k, p.xRot, xRot);
		p.yRot = Mth.lerp(k, p.yRot, 0);
		p.zRot = Mth.lerp(k, p.zRot, 0);
		p.xScale = p.yScale = p.zScale = Mth.lerp(k, 1, size);
	}

	// ------------------------------------------------------------------ on the skin

	public static void skin(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light) {
		if (state.isInvisible) return;
		Float back = state.getData(BACK);
		if (back != null && !(state instanceof AvatarRenderState) && model instanceof EntityModel<?> m) {
			// Until it is drawn the model still stands like the last creature that used it.
			setup(m, state);
			target(state, m, pose, out, light, back);
		}
		Look l = look(state);
		if (l == null || !(model instanceof PlayerModel player) || !(state instanceof AvatarRenderState body)) return;
		for (int i = 0; i < Math.min(Bleeding.MOST, l.open + l.closed); i++)
			out.submitModel(player, body, pose, RenderTypes.entityCutout(i < l.closed ? BANDS[i] : CUTS[i]), light, OverlayTexture.NO_OVERLAY, -1, null, 0);
	}

	@SuppressWarnings("unchecked")
	private static <S extends LivingEntityRenderState> void setup(EntityModel<?> model, S state) {
		((EntityModel<S>) model).setupAnim(state);
	}

	/** What players carry on their backs. Called as soon as the limbs are where they belong. */
	public static void wear(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out) {
		if (state.isInvisible || !(state instanceof AvatarRenderState) || !(model instanceof PlayerModel player)) return;
		Float back = state.getData(BACK);
		if (back != null) target(state, player, pose, out, state.lightCoords, back);
		Look l = look(state);
		if (l != null && (on("turtle") || l.shell > 0.01F)) shell(player, l, pose, out, state.lightCoords);
	}

	/** The very shell of the animal, buckled on like a backpack. */
	private static void shell(PlayerModel player, Look l, PoseStack pose, SubmitNodeCollector out, int light) {
		if (shell == null) shell = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.TURTLE).getChild("body");
		float k = Style.easeInOut(l.shell), size = Mth.lerp(k, 0.55F, 0.94F);
		pose.pushPose();
		player.root().translateAndRotate(pose);
		player.body.translateAndRotate(pose);
		pose.translate(0, Mth.lerp(k, 0.3F, -1.8F) / 16, Mth.lerp(k, 1.9F, -4.2F) / 16);
		pose.scale(size, size, size);
		pose.translate(0, -3 / 16F, 13 / 16F);
		shell.setPos(0, 0, 0);
		shell.setRotation(0, 0, 0);
		out.submitModelPart(shell, pose, RenderTypes.entityCutout(SHELL), light, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
	}

	/** Finds the back of any creature: the side of its biggest box that looks away from its face. */
	private static void target(LivingEntityRenderState state, EntityModel<?> model, PoseStack pose, SubmitNodeCollector out, int light, float since) {
		float[] best = {0};
		Matrix4f[] where = {null};
		ModelPart.Cube[] box = {null};
		boolean human = model instanceof HumanoidModel<?>;
		if (human && state instanceof AvatarRenderState && look(state) != null && look(state).shell > 0.01F) return;
		model.root().visit(new PoseStack(), (p, path, index, cube) -> {
			float volume = (cube.maxX - cube.minX) * (cube.maxY - cube.minY) * (cube.maxZ - cube.minZ);
			if (path.contains("head") || path.contains("hat")) volume *= 0.01F;
			if (human && path.endsWith("body")) volume *= 100;
			if (volume <= best[0]) return;
			best[0] = volume;
			where[0] = new Matrix4f(p.pose());
			box[0] = cube;
		});
		if (box[0] == null) return;
		Vector3f low = new Vector3f(box[0].minX, box[0].minY, box[0].minZ).div(16), high = new Vector3f(box[0].maxX, box[0].maxY, box[0].maxZ).div(16), middle = new Vector3f(low).add(high).mul(0.5F), half = new Vector3f(high).sub(low).mul(0.5F);
		int axis = 2, sign = 1;
		float most = -2;
		for (int a = 0; a < 3; a++) for (int s = -1; s <= 1; s += 2) {
			Vector3f n = where[0].transformDirection(new Vector3f(a == 0 ? s : 0, a == 1 ? s : 0, a == 2 ? s : 0)).normalize();
			if (n.z > most) {
				most = n.z;
				axis = a;
				sign = s;
			}
		}
		int u = (axis + 1) % 3, v = (axis + 2) % 3;
		float room = Math.min(half.get(u), half.get(v)), size = Math.min(0.42F, room * 0.86F), lift = state instanceof net.minecraft.client.renderer.entity.state.SheepRenderState ? 0.13F : state instanceof AvatarRenderState a && !a.chestEquipment.isEmpty() ? 0.075F : 0.03F;
		if (size < 0.03F) return;
		if (since < 9) size *= 1 + 0.45F * Mth.sin(since / 9 * Mth.PI) * (1 - since / 18);
		Vector3f n = unit(axis, sign), x = unit(u, 1).mul(size), y = unit(v, 1).mul(size), at = new Vector3f(middle).add(new Vector3f(n).mul(half.get(axis) + lift)), low1 = new Vector3f(n).mul(-0.045F);
		int overlay = since < 6 ? OverlayTexture.pack(OverlayTexture.u(0.7F * (1 - since / 6)), OverlayTexture.v(false)) : OverlayTexture.NO_OVERLAY;
		pose.pushPose();
		pose.mulPose(where[0]);
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(TARGET), (p, buffer) -> {
			Vector3f a = new Vector3f(at).sub(x).sub(y), b = new Vector3f(at).add(x).sub(y), c = new Vector3f(at).add(x).add(y), d = new Vector3f(at).sub(x).add(y);
			face(p, buffer, a, b, c, d, n, 0, 0, 1, 1, light, overlay);
			// A board, not a sticker.
			Vector3f[] corner = {a, b, c, d}, out1 = {new Vector3f(y).negate().normalize(), new Vector3f(x).normalize(), new Vector3f(y).normalize(), new Vector3f(x).negate().normalize()};
			for (int i = 0; i < 4; i++) {
				Vector3f e = corner[i], f = corner[(i + 1) % 4];
				face(p, buffer, e, f, new Vector3f(f).add(low1), new Vector3f(e).add(low1), out1[i], 0, 0, 1, 1 / 16F, light, overlay);
			}
		});
		pose.popPose();
	}

	private static Vector3f unit(int axis, float length) {
		return new Vector3f(axis == 0 ? length : 0, axis == 1 ? length : 0, axis == 2 ? length : 0);
	}

	private static void face(PoseStack.Pose p, VertexConsumer to, Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f n, float u0, float v0, float u1, float v1, int light, int overlay) {
		Vector3f[] at = {a, b, c, d};
		for (int i = 0; i < 4; i++)
			to.addVertex(p, at[i].x, at[i].y, at[i].z).setColor(-1).setUv(i == 0 || i == 3 ? u0 : u1, i < 2 ? v0 : v1).setOverlay(overlay).setLight(light).setNormal(p, n.x, n.y, n.z);
	}

	/** The own arm in front of the eyes. */
	public static void hand(ModelPart arm, PoseStack pose, SubmitNodeCollector out, int light) {
		Look l = mine();
		if (l == null) return;
		if (l.open + l.closed > 0) out.submitModelPart(arm, pose, RenderTypes.entityCutout(l.closed > 0 ? BANDS[0] : CUTS[0]), light, OverlayTexture.NO_OVERLAY, null);
		float hot = hot(l);
		if (hot > 0.01F) out.submitModelPart(arm, pose, RenderTypes.eyes(own().getSkin().body().texturePath()), light, OverlayTexture.NO_OVERLAY, null, glow(hot, l.time), 0);
	}

	// ------------------------------------------------------------------ in front of the eyes

	/** Moves the hand and whatever is in it. */
	public static void arm(PoseStack pose, boolean main, int side) {
		Look l = mine();
		if (l == null) return;
		if (l.shell > 0.01F) pose.translate(0, -0.9F * Style.easeInOut(l.shell), 0);
		if (l.tired > 0.05F && !EventView.calm()) pose.translate(0, 0.035F * l.tired * Mth.sin(l.breath * Mth.TWO_PI - 0.6F), 0);
		if (l.stub > 0.01F) {
			float k = Style.easeInOut(l.stub), size = 1 - 0.45F * k, x = side * 0.56F, y = -0.52F, z = -0.72F;
			pose.translate(-side * 0.1F * k, -0.02F * k, 0.02F * k);
			pose.translate(x, y, z);
			pose.scale(size, size, size);
			pose.translate(-x, -y, -z);
		}
		if (!main || l.charge < 0.02F || own().isUsingItem()) return;
		float k = Style.easeInOut(l.charge), shake = EventView.calm() ? 0 : tremble(l);
		pose.translate(side * (-0.06F * k + 0.004F * shake), 0.3F * k + 0.005F * shake, 0.04F * k);
		pose.translate(side * 0.56F, -0.52F, -0.72F);
		pose.rotate(Axis.XP.rotationDegrees(14 * k + shake * 0.5F));
		pose.rotate(Axis.ZP.rotationDegrees(-side * 10 * k + shake * 0.6F));
		pose.translate(-side * 0.56F, 0.52F, 0.72F);
	}

	private static float hot(Look l) {
		return l.charge < 0.3F ? 0 : (l.charge - 0.3F) / 0.7F;
	}

	/** The metal itself: dark red like iron out of the fire, then a bright orange. */
	private static int metal(float hot) {
		return Style.alpha(hot < 0.5F ? Style.mix(0xFFD02808, 0xFFFF6A10, hot * 2) : Style.mix(0xFFFF6A10, 0xFFFF9A2A, hot * 2 - 1), Math.min(1, hot * 1.6F));
	}

	/** The light on top of it. */
	private static int glow(float hot, float time) {
		float bright = hot * hot * (hot > 0.97F ? 0.62F + 0.26F * Mth.sin(time * 0.8F) : 0.34F);
		return Style.mix(0xFF000000, 0xFFFF5A10, bright);
	}

	/** Called before the item in the main hand of a player is drawn, and with -1 afterwards. */
	public static void heat(int entity) {
		Look l = entity < 0 || BODIES.isEmpty() ? null : look(BODIES.get(entity));
		heat = l == null ? 0 : hot(l);
	}

	/** The same shape once more, only light. */
	public static void item(PoseStack pose, SubmitNodeCollector out, ItemQuads quads) {
		if (heat <= 0.01F || quads.isEmpty()) return;
		int color = glow(heat, EventView.now()), metal = metal(heat);
		Map<Identifier, List<BakedQuad>> sheets = new HashMap<>();
		for (BakedQuad q : quads.all()) sheets.computeIfAbsent(q.materialInfo().sprite().atlasLocation(), s -> new ArrayList<>()).add(q);
		sheets.forEach((sheet, list) -> {
			out.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(sheet), (p, buffer) -> shape(p, buffer, list, metal));
			out.order(2).submitCustomGeometry(pose, RenderTypes.energySwirl(sheet, 0, 0), (p, buffer) -> shape(p, buffer, list, color));
		});
	}

	private static void shape(PoseStack.Pose p, VertexConsumer buffer, List<BakedQuad> quads, int color) {
		for (BakedQuad q : quads) for (int i = 0; i < 4; i++) {
			var at = q.position(i);
			buffer.addVertex(p, at.x(), at.y(), at.z()).setColor(color).setUv(UVPair.unpackU(q.packedUV(i)), UVPair.unpackV(q.packedUV(i))).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
		}
	}

	// ------------------------------------------------------------------ in the world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		if (!DROPS.isEmpty()) World3D.tints(pose, out, camera, 25, to -> {
			for (Drop d : DROPS) {
				if (d.landed < 0) {
					Vec3 at = d.at.add(d.way.scale(partial - 1));
					World3D.ray(to, camera, at.add(0, d.size, 0), at.add(0, -d.size, 0), d.size, 0xFFB01820, 0xFF7E0E16);
					continue;
				}
				// A few square pixels on the ground that dry up.
				float t = (now - d.landed) / SPLAT, a = 0.85F * (1 - Style.easeInOut((t - 0.5F) / 0.5F));
				int color = Style.alpha(Style.mix(0xFF9A141C, 0xFF4A0A0E, t), a);
				double s = d.size * 1.3;
				for (int i = 0; i < 3; i++) {
					double x = d.at.x + (i == 0 ? 0 : i == 1 ? s * 2 : -s), z = d.at.z + (i == 0 ? 0 : i == 1 ? s : s * 2), r = i == 0 ? s * 1.4 : s * 0.7;
					to.quad(new Vec3(x - r, d.at.y, z - r), new Vec3(x - r, d.at.y, z + r), new Vec3(x + r, d.at.y, z + r), new Vec3(x + r, d.at.y, z - r), color, color);
				}
			}
		});
		for (Thrown t : THROWS) {
			float age = now - t.since, size = 0.75F * Style.easeOut(age / 2) * (1 - Style.easeInOut((age - THROWN + 7) / 7));
			if (size > 0.02F) World3D.item(pose, out, camera, t.before.lerp(t.at, partial), t.stack, size, t.spin + t.turn * partial);
		}
	}

	// ------------------------------------------------------------------ on the screen

	public static void cover(Draw d) {
		Look l = mine();
		if (l == null) return;
		if (l.tired > 0.4F) {
			// The picture closes in with every breath.
			float k = Math.clamp((l.tired - 0.4F) / 0.6F, 0, 1), breath = EventView.calm() ? 0 : 0.5F + 0.5F * Mth.sin(l.breath * Mth.TWO_PI);
			edge(d, 1.24F - 0.2F * k + 0.05F * k * breath, Style.alpha(0xFF05070C, k * (0.72F + 0.2F * (1 - breath))));
		}
		if (l.open > 0) {
			float beat = Math.max(0, 1 - (EventView.now() - drip) / 14);
			edge(d, 1.22F - 0.03F * l.open, Style.alpha(0xFF8A0A12, 0.1F * l.open + 0.35F * beat));
		}
		if (l.shell > 0.01F && eyes()) {
			float k = Style.easeInOut(l.shell), jolt = l.knocked < 8 && !EventView.calm() ? (1 - l.knocked / 8) * Mth.sin(l.knocked * 2.4F) : 0;
			int w = Math.round(d.width() * (1.7F - 0.66F * k)), h = Math.round(d.height() * (2.3F - 1.26F * k));
			d.g.blit(GuiPipeline.TEXTURED, RIM, (d.width() - w) / 2, (d.height() - h) / 2 + Math.round(jolt * 5), 0, 0, w, h, 320, 180, 320, 180, -1);
		}
	}

	private static void edge(Draw d, float grow, int color) {
		int w = Math.round(d.width() * grow), h = Math.round(d.height() * grow);
		d.g.blit(GuiPipeline.TEXTURED, EDGE, (d.width() - w) / 2, (d.height() - h) / 2, 0, 0, w, h, 320, 180, 320, 180, color);
	}

	/** What has just been used looks used. */
	public static void slot(GuiGraphicsExtractor g, int x, int y, ItemStack stack) {
		if (used == null || !on("variety") || own() == null || stack.isEmpty() || stack.getItem() != used) return;
		float a = Style.easeOut((EventView.now() - usedAt) / 5);
		g.fill(x, y, x + 16, y + 16, Style.alpha(0xFF2A2A30, 0.72F * a));
	}
}
