package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Disease;
import dev.lockout.events.Disease.Symptom;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything that can be seen and heard of the diseases: on the own screen, on the own arms, and on everybody around. */
public final class SickView {
	private static final String ID = "diseases";
	private static final int GREEN = 0x7CC43A;
	private static final int[] VOMIT = {0x9CE03C, 0xB8F04C, 0x7CC830, 0xD8F878, 0x68B028};

	private record Patient(Disease disease, int level, int seed) {
		/** For movements: a bad case shakes harder. */
		float force() {
			return (float) Disease.strength(level);
		}
	}

	/** An attack that is going on. */
	private static final class Fit {
		final Symptom symptom;
		final float at;
		final int seed;
		int done = -1;

		Fit(Symptom symptom, float at, int seed) {
			this.symptom = symptom;
			this.at = at;
			this.seed = seed;
		}

		float age() {
			return EventView.now() - at;
		}
	}

	private record Look(Symptom symptom, float age, float force, float time, int spots, float bare) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:sick");
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Map<String, Patient> PATIENTS = new HashMap<>();
	private static final Map<UUID, Fit> FITS = new HashMap<>();
	private static CompoundTag read;
	private static float breath = 1, breathShown = 1;
	private static boolean winded;
	private static float worse = -100;
	/** How far the own head has been bent down, to be able to take back exactly that. */
	private static float bent;
	private static LocalPlayer neck;
	private static float green, fever, chill, weak;

	private SickView() {
	}

	static void clear() {
		PATIENTS.clear();
		FITS.clear();
		read = null;
		breath = breathShown = 1;
		winded = false;
		worse = -100;
		green = fever = chill = weak = 0;
		bend(Minecraft.getInstance().player, 0);
	}

	private static boolean on() {
		return EventView.active(ID);
	}

	private static Patient patient(UUID who) {
		EventView.Live l = EventView.get(ID);
		if (l == null || !l.started() || l.left() <= 0) return null;
		CompoundTag all = l.data().getCompoundOrEmpty("sick");
		if (all != read) {
			read = all;
			PATIENTS.clear();
			for (String id : all.keySet()) {
				int[] a = all.getIntArray(id).orElse(new int[0]);
				if (a.length == 2 && a[0] >= 0 && a[0] < Disease.values().length) PATIENTS.put(id, new Patient(Disease.values()[a[0]], a[1], id.hashCode() & 0xFFFF));
			}
		}
		return PATIENTS.get(who.toString());
	}

	private static Patient own() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p == null || !on() ? null : patient(p.getUUID());
	}

	private static Fit fit(UUID who) {
		Fit f = FITS.get(who);
		return f == null || f.age() < 0 || f.age() >= f.symptom.ticks ? null : f;
	}

	private static Fit ownFit() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p == null ? null : fit(p.getUUID());
	}

	/** No air left for running. */
	public static boolean breathless() {
		return winded && on();
	}

	/** Muscles that let go again and again must not make the lens jump with them. */
	public static float lens(float usual) {
		Fit f = ownFit();
		return f != null && f.symptom.holds ? Math.max(usual, 0.93F) : usual;
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		switch (what) {
			case "sick_symptom" -> {
				Symptom s = Symptom.values()[Math.clamp(tag.getIntOr("symptom", 0), 0, Symptom.values().length - 1)];
				try {
					FITS.put(UUID.fromString(tag.getStringOr("who", "")), new Fit(s, now, tag.getIntOr("seed", 0)));
				} catch (IllegalArgumentException ignored) {
					// Nobody anybody knows.
				}
			}
			case "sick_breath" -> {
				breath = tag.getFloatOr("left", 1);
				winded = tag.getBooleanOr("winded", false);
			}
			case "sick_worse" -> worse = now;
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ how a movement runs

	/** Grows at the start and goes away at the end. */
	private static float hold(float age, float in, float out, float ticks) {
		return Math.min(Style.easeInOut(age / in), Style.easeInOut((ticks - age) / out));
	}

	/** A jolt: there at once, gone slowly. */
	private static float jolt(float age, float at, float length) {
		float t = (age - at) / length;
		return t <= 0 || t >= 1 ? 0 : t < 0.22F ? Style.easeOut(t / 0.22F) : 1 - Style.easeInOut((t - 0.22F) / 0.78F);
	}

	private static float coughs(float age) {
		float sum = 0;
		for (int at : Disease.COUGHS) sum = Math.max(sum, jolt(age, at, 8));
		return sum;
	}

	private static float heaves(float age) {
		return age < Disease.VOMITS - 2 || age > Disease.VOMITED + 4 ? 0 : Math.max(jolt(age, Disease.VOMITS - 2, 12), jolt(age, Disease.VOMITS + 9, 13));
	}

	/** Trembling that never repeats itself visibly. Slow for those who asked for less movement. */
	private static float tremble(float time, float offset) {
		return EventView.calm() ? 0.3F * Mth.sin(time * 0.5F + offset) : 0.6F * Mth.sin(time * 2.7F + offset) + 0.4F * Mth.sin(time * 4.1F + offset * 2.3F);
	}

	/** Cramps come in jerks: a new position every two ticks, reached at once. */
	private static float jerk(float age, int seed, int part) {
		if (EventView.calm()) return 0.25F * Mth.sin(age * 0.6F + part);
		int step = (int) (age / 2);
		float from = random(seed, step - 1, part), to = random(seed, step, part);
		return Mth.lerp(Math.min(1, (age / 2 - step) * 2.5F), from, to);
	}

	private static float random(int seed, int step, int part) {
		int h = seed * 31 + step * 7919 + part * 104729;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 32768F - 1;
	}

	/** How far the upper body is bent forward, in radians. */
	private static float lean(Symptom s, float age) {
		return switch (s) {
			case VOMIT -> 0.92F * hold(age, 12, 12, s.ticks) + 0.13F * heaves(age);
			case CRAMP -> 0.5F * hold(age, 6, 12, s.ticks) + 0.08F * Mth.sin(age * 0.6F) * hold(age, 8, 12, s.ticks);
			case COUGH -> 0.12F * hold(age, 4, 8, s.ticks) + 0.24F * coughs(age);
			case SNEEZE -> -0.2F * hold(age, 9, 3, Disease.SNEEZES) + 0.5F * jolt(age, Disease.SNEEZES - 1, 13);
			case SHIVER -> 0.14F * hold(age, 8, 10, s.ticks);
			case FEVER -> 0.1F * hold(age, 25, 30, s.ticks);
			case YAWN -> -0.1F * hold(age, 14, 16, s.ticks);
			case WEAK -> 0.3F * hold(age, 14, 16, s.ticks);
			case STIFF -> 0.1F * hold(age, 8, 14, s.ticks);
			case SCRATCH, SPASM -> 0;
		};
	}

	// ------------------------------------------------------------------ the others, and the own body from outside

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player p) || !(state instanceof AvatarRenderState)) return;
		Patient sick = CameraRig.onStage() ? null : patient(p.getUUID());
		Fit f = sick == null || p.isSpectator() || p.isSleeping() ? null : fit(p.getUUID());
		state.setData(LOOK, sick == null ? null : new Look(f == null ? null : f.symptom, f == null ? 0 : f.age(), sick.force(), EventView.now() + sick.seed, sick.disease == Disease.POX ? sick.level : 0, f == null ? 0 : f.seed));
	}

	/** After the game has put arms and legs in place. */
	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState body) || !(model instanceof PlayerModel player)) return;
		Look l = body.getData(LOOK);
		if (l == null || l.symptom == null) return;
		Symptom s = l.symptom;
		float age = l.age, in = hold(age, 6, 8, s.ticks), force = l.force, time = l.time;
		// Whoever sneaks is already bent, and whoever swims or flies has no hips to bend.
		boolean flat = body.swimAmount > 0.1F || body.isFallFlying;
		if (flat) in *= 0.5F;
		hip(player, lean(s, age) * (flat ? 0 : body.isCrouching ? 0.5F : 1));
		boolean leftHanded = body.mainArm == HumanoidArm.LEFT;
		var off = leftHanded ? player.rightArm : player.leftArm;
		var main = leftHanded ? player.leftArm : player.rightArm;
		float side = leftHanded ? -1 : 1;
		switch (s) {
			case COUGH -> {
				float c = coughs(age);
				mouth(off, side, in);
				head(player, in, 0.2F + 0.35F * c, 0);
				main.xRot += 0.25F * c;
				main.zRot += 0.12F * c * side;
			}
			case SNEEZE -> {
				float back = hold(age, 9, 3, Disease.SNEEZES), out = jolt(age, Disease.SNEEZES - 1, 13);
				mouth(off, side, Math.max(back * 0.75F, hold(age, 9, 8, s.ticks)));
				head(player, Math.max(back, out), -0.6F * back + 0.75F * out, 0);
				main.xRot += 0.7F * out;
			}
			case SHIVER -> {
				// Arms around oneself.
				for (int i = -1; i <= 1; i += 2) {
					var arm = i > 0 ? player.leftArm : player.rightArm;
					TempoView.bend(arm, TempoView.aim(new Vector3f(-0.72F * i, 0.42F, -0.62F), new Vector3f(0.5F * i, 0.5F, -0.6F), i), in * 0.92F);
					arm.xRot += tremble(time, i) * 0.05F * force * in;
					arm.zRot += tremble(time, i + 3) * 0.05F * force * in;
				}
				head(player, in * 0.6F, 0.22F, 0);
				shake(player, time, 0.055F * force * in);
				player.leftLeg.zRot -= 0.05F * in;
				player.rightLeg.zRot += 0.05F * in;
			}
			case VOMIT -> {
				float h = heaves(age);
				for (int i = -1; i <= 1; i += 2) {
					// Hands on the knees.
					var arm = i > 0 ? player.leftArm : player.rightArm;
					TempoView.bend(arm, TempoView.aim(new Vector3f(-0.16F * i, 0.94F, 0.3F), new Vector3f(i, 0.1F, -0.3F), i), hold(age, 11, 12, s.ticks));
				}
				head(player, hold(age, 10, 12, s.ticks), 0.72F - 0.42F * h, 0);
				player.leftLeg.zRot -= 0.12F * in;
				player.rightLeg.zRot += 0.12F * in;
			}
			case CRAMP -> {
				for (int i = -1; i <= 1; i += 2) {
					var arm = i > 0 ? player.leftArm : player.rightArm;
					TempoView.bend(arm, TempoView.aim(new Vector3f(-0.55F * i, 0.78F, -0.42F), new Vector3f(0.7F * i, 0.2F, -0.6F), i), in);
				}
				head(player, in * 0.8F, 0.5F, 0.08F * Mth.sin(age * 0.5F));
				shake(player, time, 0.02F * force * in);
				player.leftLeg.xRot *= 1 - 0.5F * in;
				player.rightLeg.xRot *= 1 - 0.5F * in;
			}
			case SCRATCH -> {
				float rub = EventView.calm() ? 0 : Mth.sin(age * 1.7F);
				TempoView.bend(off, TempoView.aim(new Vector3f(-0.45F * side, 0.35F, -0.85F), new Vector3f(0.3F * side, -0.9F, -0.2F), side), in);
				TempoView.bend(main, TempoView.aim(new Vector3f((0.62F + 0.14F * rub) * side, 0.24F, -0.74F + 0.1F * rub), new Vector3f(-side, 0, -0.6F), -side), in);
				head(player, in, 0.5F, -0.12F * side);
			}
			case FEVER -> {
				float ill = hold(age, 25, 30, s.ticks), wipe = Math.max(hold(age - 50, 8, 8, 36), hold(age - 140, 8, 8, 36));
				// The back of the hand goes over the forehead.
				float over = Mth.sin(age * 0.35F) * 0.16F;
				TempoView.bend(off, TempoView.aim(new Vector3f((-0.5F + over) * side, -0.66F, -0.6F), new Vector3f(0.5F * side, -0.5F, -0.5F), side), wipe);
				head(player, ill * 0.35F, 0.35F - 0.3F * wipe, 0.1F * Mth.sin(time * 0.09F));
				shake(player, time * 0.6F, 0.03F * force * ill * (0.5F + 0.5F * Mth.sin(age * 0.05F)));
				player.body.zRot += 0.05F * Mth.sin(time * 0.07F) * ill;
			}
			case STIFF -> {
				// Like a tin soldier: knees and elbows do not want to.
				float stiff = hold(age, 8, 14, s.ticks);
				player.leftLeg.xRot *= 1 - 0.75F * stiff;
				player.rightLeg.xRot *= 1 - 0.75F * stiff;
				player.leftLeg.zRot -= 0.16F * stiff;
				player.rightLeg.zRot += 0.16F * stiff;
				TempoView.bend(off, TempoView.aim(new Vector3f(0.05F * side, 0.93F, -0.36F), new Vector3f(side, 0, 0.1F), side), stiff);
				TempoView.bend(main, TempoView.aim(new Vector3f(-0.3F * side, 0.95F, 0.15F), new Vector3f(-side, 0, 0.1F), -side), stiff * 0.7F);
				head(player, stiff * 0.7F, 0.3F, 0.06F * Mth.sin(age * 0.25F));
			}
			case YAWN -> {
				float open = hold(age, 14, 16, s.ticks);
				mouth(off, side, hold(age, 10, 12, s.ticks));
				head(player, open, -0.42F, 0.1F * side);
				// The other arm stretches.
				TempoView.bend(main, TempoView.aim(new Vector3f(-0.6F * side, -0.8F, 0.15F), new Vector3f(-0.8F * side, 0.6F, 0), -side), hold(age, 18, 14, s.ticks) * 0.85F);
			}
			case SPASM -> {
				int seed = (int) l.bare;
				for (int i = -1; i <= 1; i += 2) {
					var arm = i > 0 ? player.leftArm : player.rightArm;
					TempoView.bend(arm, TempoView.aim(new Vector3f(0.32F * i, 0.85F, 0.3F), new Vector3f(i, 0, 0), i), in * 0.9F);
					arm.xRot += jerk(age, seed, i + 5) * 0.4F * force * in;
					arm.zRot += jerk(age, seed, i + 9) * 0.25F * force * in;
				}
				head(player, in, -0.4F + 0.2F * jerk(age, seed, 1), 0.22F * jerk(age, seed, 2) * force);
				player.body.zRot += 0.07F * jerk(age, seed, 3) * in * force;
				player.leftLeg.xRot += 0.25F * jerk(age, seed, 12) * in;
				player.rightLeg.xRot += 0.25F * jerk(age, seed, 13) * in;
			}
			case WEAK -> {
				float down = hold(age, 14, 16, s.ticks);
				for (int i = -1; i <= 1; i += 2) {
					var arm = i > 0 ? player.leftArm : player.rightArm;
					TempoView.bend(arm, TempoView.aim(new Vector3f(0, 1, -0.16F - 0.06F * Mth.sin(time * 0.1F)), new Vector3f(i, 0, 0), i), down);
				}
				head(player, down, 0.62F, 0.1F * Mth.sin(time * 0.08F));
			}
		}
	}

	/** Bends the upper body forward while the hips stay where they are. */
	private static void hip(PlayerModel m, float a) {
		if (a == 0) return;
		float down = 12 - 12 * Mth.cos(a), ahead = -12 * Mth.sin(a), armDown = down + 2 * Mth.cos(a) - 2, armAhead = ahead + 2 * Mth.sin(a);
		m.body.xRot += a;
		m.body.y += down;
		m.body.z += ahead;
		m.head.y += down;
		m.head.z += ahead;
		m.leftArm.y += armDown;
		m.rightArm.y += armDown;
		m.leftArm.z += armAhead;
		m.rightArm.z += armAhead;
	}

	private static void head(PlayerModel m, float amount, float pitch, float roll) {
		m.head.xRot = Mth.lerp(Math.clamp(amount, 0, 1), m.head.xRot, pitch);
		m.head.yRot = Mth.lerp(Math.clamp(amount, 0, 1) * 0.7F, m.head.yRot, 0);
		m.head.zRot += roll * amount;
	}

	private static void mouth(net.minecraft.client.model.geom.ModelPart arm, float side, float amount) {
		TempoView.bend(arm, TempoView.aim(new Vector3f(-0.58F * side, -0.42F, -0.7F), new Vector3f(0.35F * side, 0.3F, -0.8F), side), Math.clamp(amount, 0, 1));
	}

	private static void shake(PlayerModel m, float time, float far) {
		m.head.zRot += tremble(time, 1) * far;
		m.head.yRot += tremble(time, 2) * far;
		m.body.zRot += tremble(time, 3) * far * 0.5F;
		m.body.yRot += tremble(time, 4) * far * 0.6F;
		m.leftLeg.zRot += tremble(time, 5) * far * 0.6F;
		m.rightLeg.zRot += tremble(time, 6) * far * 0.6F;
	}

	// ------------------------------------------------------------------ red spots

	private static Identifier pox(int level) {
		return Lockout.id("textures/entity/pox_" + Math.clamp(level, 1, 3) + ".png");
	}

	/** Over the skin and the clothes. */
	public static void skin(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light) {
		Look l = state.getData(LOOK);
		if (l == null || l.spots == 0 || state.isInvisible || !(model instanceof PlayerModel player) || !(state instanceof AvatarRenderState body)) return;
		out.submitModel(player, body, pose, RenderTypes.entityTranslucent(pox(l.spots)), light, OverlayTexture.NO_OVERLAY, 0);
	}

	/** What lies over the own arms in front of the eyes, or null. */
	public static Identifier spots() {
		Patient p = own();
		return p != null && p.disease == Disease.POX ? pox(p.level) : null;
	}

	// ------------------------------------------------------------------ the own arms

	/** In front of the own eyes. @return true if nothing else can be held at the moment */
	public static boolean arms(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body) {
		Fit f = ownFit();
		if (f == null || own() == null || body.isInvisible) return false;
		float age = f.age(), ticks = f.symptom.ticks, side = body.mainArm == HumanoidArm.LEFT ? 1 : -1;
		switch (f.symptom) {
			case COUGH -> {
				float c = coughs(age);
				fist(pose, out, body, side, new Vector3f(side * 1.4F, -5.6F + 1.3F * c, -10.5F + 1.2F * c), hold(age, 5, 7, ticks));
			}
			case SNEEZE -> fist(pose, out, body, side, new Vector3f(side * 1.2F, -5 + 1.6F * jolt(age, Disease.SNEEZES - 1, 13), -10), hold(age, 8, 8, ticks));
			case YAWN -> fist(pose, out, body, side, new Vector3f(side * 1.5F, -5.4F + 0.4F * Mth.sin(age * 0.2F), -10), hold(age, 11, 12, ticks));
			case FEVER -> {
				float wipe = Math.max(hold(age - 50, 8, 8, 36), hold(age - 140, 8, 8, 36)), over = Mth.sin(age * 0.35F) * 5;
				if (wipe > 0) limb(pose, out, body, side, new Vector3f(side * (17 + over * 0.4F), -1, -7), new Vector3f(side * 1 + over, 8.2F, -12), new Vector3f(0, 1, -0.3F), wipe);
			}
			case VOMIT -> {
				float in = hold(age, 10, 12, ticks), h = heaves(age);
				for (int i = -1; i <= 1; i += 2) limb(pose, out, body, i, new Vector3f(i * 13, -2 - h, -2), new Vector3f(i * 6.8F, -9.6F - h * 0.8F, -14.5F), new Vector3f(i, 0.4F, 0), in);
				return in > 0.02F;
			}
			case CRAMP -> {
				float in = hold(age, 6, 10, ticks), pull = Mth.sin(age * 0.6F) * 0.5F;
				for (int i = -1; i <= 1; i += 2) limb(pose, out, body, i, new Vector3f(i * 15, -7, -5), new Vector3f(i * 1.5F, -8.8F + pull + (i > 0 ? 1.2F : 0), -12.5F - (i > 0 ? 1.5F : 0)), new Vector3f(i * 0.3F, 0.5F, -1), in);
				return in > 0.02F;
			}
			case SCRATCH -> {
				float in = hold(age, 7, 8, ticks), rub = EventView.calm() ? 0 : Mth.sin(age * 1.7F);
				limb(pose, out, body, side, new Vector3f(side * 17, -12, -9), new Vector3f(-side * 2.5F, -3.4F + 0.15F * rub, -16.5F), new Vector3f(side * 0.2F, 1, 0.3F), in);
				limb(pose, out, body, -side, new Vector3f(-side * 13, -7, -5), new Vector3f(side * (4.4F + 2 * rub), -2.6F - 0.9F * rub, -14.8F), new Vector3f(-side, 0.6F, 0), in);
				return in > 0.02F;
			}
			default -> {
			}
		}
		return false;
	}

	private static void fist(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body, float side, Vector3f palm, float in) {
		limb(pose, out, body, side, new Vector3f(side * 14, -15, -6), palm, new Vector3f(side * 0.4F, 0.2F, -1), in);
	}

	/** Comes up from below the picture. */
	private static void limb(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body, float side, Vector3f shoulder, Vector3f palm, Vector3f outer, float in) {
		if (in <= 0.01F) return;
		float down = -17 * (1 - in);
		HardwareView.limb(pose, out, body.lightCoords, body, side < 0, shoulder.add(0, down, 0), palm.add(0, down, 0), outer, 0.95F);
	}

	/** Whatever is held trembles along. */
	public static void hand(PoseStack pose, boolean main) {
		Fit f = ownFit();
		Patient p = own();
		if (f == null || p == null) return;
		float age = f.age(), in = hold(age, 6, 8, f.symptom.ticks), now = EventView.now(), force = p.force();
		int i = main ? 1 : 2;
		switch (f.symptom) {
			case SHIVER, FEVER -> {
				float far = f.symptom == Symptom.SHIVER ? 0.022F : 0.009F * (1 + Mth.sin(age * 0.05F));
				pose.translate(tremble(now, i) * far * force * in, tremble(now, i + 4) * far * force * in, 0);
			}
			case SPASM -> pose.translate(jerk(age, f.seed, i) * 0.07F * force * in, jerk(age, f.seed, i + 4) * 0.09F * force * in, jerk(age, f.seed, i + 8) * 0.05F * in);
			case COUGH -> pose.translate(0, -0.06F * coughs(age), 0);
			case SNEEZE -> pose.translate(0, 0.04F * hold(age, 9, 3, Disease.SNEEZES) - 0.16F * jolt(age, Disease.SNEEZES - 1, 13), 0);
			case STIFF, WEAK, YAWN -> pose.translate(0, -0.12F * in, 0);
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ camera

	/** Turns the own head, and takes back what it did before. */
	private static void bend(LocalPlayer p, float to) {
		if (p != neck) {
			// A new life starts with a straight neck.
			neck = p;
			bent = 0;
		}
		if (p == null) return;
		if (to == bent) return;
		float before = p.getXRot(), after = Math.clamp(before + to - bent, -90, 90);
		p.setXRot(after);
		p.xRotO += after - before;
		// At the end of the neck the rest is lost, so nothing is left over afterwards.
		bent = to == 0 ? 0 : bent + after - before;
	}

	static void frame(float seconds) {
		Minecraft client = Minecraft.getInstance();
		Patient p = own();
		Fit f = p == null || client.player == null || !client.player.isAlive() ? null : ownFit();
		float age = f == null ? 0 : f.age(), calm = EventView.calm() ? 0.3F : 1, force = p == null ? 1 : p.force();
		float pitch = f == null ? 0 : switch (f.symptom) {
			case VOMIT -> 40 * hold(age, 12, 12, f.symptom.ticks) + 7 * heaves(age);
			case CRAMP -> 15 * hold(age, 7, 12, f.symptom.ticks);
			case COUGH -> 5.5F * coughs(age);
			case SNEEZE -> -11 * hold(age, 9, 3, Disease.SNEEZES) + 17 * jolt(age, Disease.SNEEZES - 1, 13);
			case YAWN -> -7 * hold(age, 14, 16, f.symptom.ticks);
			case WEAK -> 9 * hold(age, 14, 16, f.symptom.ticks);
			default -> 0;
		};
		// From outside the body bends, not the camera.
		bend(client.player, client.options.getCameraType().isFirstPerson() ? pitch * calm : 0);

		breathShown += (breath - breathShown) * (1 - (float) Math.exp(-seconds * 8));
		float wantGreen = 0, wantFever = 0, wantChill = 0, wantWeak = 0;
		if (p != null) {
			float in = f == null ? 0 : hold(age, 10, 14, f.symptom.ticks), now = EventView.now();
			if (p.disease == Disease.NORO) wantGreen = (0.34F + 0.1F * Mth.sin(now * 0.045F)) * force;
			if (p.disease == Disease.FLU) wantFever = 0.16F * force;
			if (p.disease == Disease.MONO) wantWeak = 0.16F * force;
			if (winded) wantWeak = Math.max(wantWeak, 0.55F);
			if (f != null) switch (f.symptom) {
				case VOMIT -> wantGreen = Math.max(wantGreen, in);
				case CRAMP -> wantGreen = Math.max(wantGreen, 0.4F * in);
				case FEVER -> wantFever = in * Math.min(1, 0.75F * force) * (0.85F + 0.15F * Mth.sin(age * 0.09F));
				case SHIVER -> wantChill = 0.8F * in * Math.min(1.2F, force);
				case YAWN -> wantWeak = Math.max(wantWeak, 0.85F * in);
				case WEAK -> wantWeak = Math.max(wantWeak, 0.75F * in);
				default -> {
				}
			}
		}
		float slow = 1 - (float) Math.exp(-seconds * 5);
		green += (wantGreen - green) * slow;
		fever += (wantFever - fever) * slow;
		chill += (wantChill - chill) * slow;
		weak += (wantWeak - weak) * slow;
	}

	/** Whether something is still fading out. */
	static boolean any() {
		return bent != 0 || green > 0.03F || fever > 0.03F || chill > 0.03F || weak > 0.03F;
	}

	static float roll() {
		Fit f = ownFit();
		Patient p = own();
		if (f == null || p == null || EventView.calm()) return 0;
		float age = f.age(), in = hold(age, 6, 8, f.symptom.ticks), force = p.force(), now = EventView.now();
		return switch (f.symptom) {
			case SHIVER -> tremble(now, 0) * 0.65F * force * in;
			case FEVER -> Mth.sin(age * 0.055F) * 3 * force * hold(age, 25, 30, f.symptom.ticks) + tremble(now, 0) * 0.2F * in;
			case SPASM -> jerk(age, f.seed, 1) * 3.2F * force * in;
			case VOMIT -> Mth.sin(age * 0.17F) * 3.5F * in;
			case CRAMP -> Mth.sin(age * 0.3F) * 1.6F * in;
			case COUGH -> coughs(age) * 1.3F * ((int) (age / 9) % 2 == 0 ? 1 : -1);
			case WEAK, YAWN -> Mth.sin(age * 0.08F) * 1.8F * in;
			case STIFF -> Mth.sin(age * 0.32F) * 0.9F * in;
			case SNEEZE, SCRATCH -> 0;
		};
	}

	static float zoom() {
		Fit f = ownFit();
		if (f == null || own() == null || EventView.calm()) return 1;
		float age = f.age();
		return switch (f.symptom) {
			case FEVER -> 1 + 0.035F * Mth.sin(age * 0.07F) * hold(age, 25, 30, f.symptom.ticks);
			case VOMIT -> 1 + 0.05F * heaves(age);
			case SNEEZE -> 1 + 0.06F * jolt(age, Disease.SNEEZES - 1, 13);
			default -> 1;
		};
	}

	/** Whoever bends down sees the world from lower down. */
	static Vec3 offset() {
		Fit f = ownFit();
		if (f == null || own() == null || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return Vec3.ZERO;
		float a = Math.max(0, lean(f.symptom, f.age()));
		return new Vec3(0, -0.75 * (1 - Mth.cos(a)) * (EventView.calm() ? 0.5 : 1) - (f.symptom == Symptom.CRAMP ? 0.12 * hold(f.age(), 6, 12, f.symptom.ticks) : 0), 0);
	}

	static void pictures(List<Identifier> list) {
		picture(list, "green", green);
		picture(list, "fever", fever);
		picture(list, "chill", chill);
		picture(list, "weak", weak);
	}

	private static void picture(List<Identifier> list, String name, float strength) {
		int step = Math.clamp(Math.round(strength * 12), 0, 12);
		if (step > 0) list.add(Lockout.id("sick_" + name + "_" + step));
	}

	// ------------------------------------------------------------------ every tick: sounds and particles

	static void tick(ClientLevel level) {
		if (!on()) {
			FITS.clear();
			return;
		}
		FITS.values().removeIf(f -> f.age() > f.symptom.ticks);
		for (AbstractClientPlayer p : level.players()) {
			Patient sick = patient(p.getUUID());
			if (sick == null || !p.isAlive() || p.isSpectator()) continue;
			Fit f = FITS.get(p.getUUID());
			if (f != null) {
				int age = (int) f.age();
				// What was missed because of a hiccup is made up for, but not forever.
				for (f.done = Math.max(f.done, age - 6); f.done < age; ) step(level, p, sick, f, ++f.done);
			}
			if (p == Minecraft.getInstance().player && winded && ClientMatch.running % 34 == 0) play(p, "breath", 0.55F, 1);
		}
	}

	private static void play(Player p, String sound, float loud, float pitch) {
		p.level().playLocalSound(p.getX(), p.getEyeY(), p.getZ(), SoundEvent.createVariableRangeEvent(Lockout.id("sick." + sound)), SoundSource.PLAYERS, loud, pitch, false);
	}

	/** Everybody has a voice of their own. */
	private static float voice(Patient sick) {
		return 0.92F + (sick.seed % 100) / 100F * 0.2F;
	}

	private static void step(ClientLevel level, AbstractClientPlayer p, Patient sick, Fit f, int age) {
		float voice = voice(sick);
		Vec3 look = aim(p, f), mouth = lips(p, f, look);
		switch (f.symptom) {
			case COUGH -> {
				for (int at : Disease.COUGHS) if (age == at) {
					play(p, "cough", 0.85F, voice * (0.97F + RANDOM.nextFloat() * 0.06F));
					breath(mouth, look, 7, 0.16, sick.disease == Disease.COVID ? 0xE8D8D0 : 0xE6EAEE);
					if (sick.disease == Disease.COVID) for (int i = 0; i < 4; i++) FeastView.drop(mouth.add(look.scale(first(p) ? 0.5 : 0)), spread(look, 0.22, 0.09), 0xE2403C, first(p) ? 0.018F : 0.035F, false);
				}
			}
			case SNEEZE -> {
				if (age == Math.max(0, Disease.SNEEZES - 6)) play(p, "sneeze", 0.9F, voice);
				if (age == Disease.SNEEZES) {
					breath(mouth, look, 16, 0.34, 0xDCEBF4);
					for (int i = 0; i < 14; i++) particle(ParticleTypes.SPIT, mouth, spread(look, 0.45, 0.12));
					for (int i = 0; i < 9; i++) FeastView.drop(mouth, spread(look, 0.42, 0.1), 0xCFE8C8, 0.03F, true);
				}
			}
			case SHIVER -> {
				if (age == 3) play(p, "teeth", 0.5F, voice);
				if (age % 14 == 4) breath(mouth, look, 3, 0.05, 0xE6F2FA);
				if (age % 3 == 0) particle(ParticleTypes.SNOWFLAKE, around(p, 0.5), new Vec3(RANDOM.nextGaussian() * 0.02, -0.02, RANDOM.nextGaussian() * 0.02));
			}
			case VOMIT -> {
				if (age == 0) play(p, "gurgle", 0.8F, voice);
				if (age == Disease.VOMITS - 2) play(p, "vomit", 0.95F, voice);
				if (age >= Disease.VOMITS && age <= Disease.VOMITED) spew(mouth, look, age);
				if (age > Disease.VOMITED && age < Disease.VOMITED + 12 && age % 3 == 0) FeastView.drop(mouth, spread(look, 0.02, 0.01), VOMIT[1], 0.05F, true);
				if (age % 5 == 0) Trip.puff(mouth.add(RANDOM.nextGaussian() * 0.2, 0.25, RANDOM.nextGaussian() * 0.2), new Vec3(0, 0.025, 0), GREEN, 0.14F, 22, 0.35F);
			}
			case CRAMP -> {
				if (age == 0) play(p, "gurgle", 0.9F, voice * 0.92F);
				if (age == 9) play(p, "groan", 0.75F, voice);
				if (age % 4 == 0) {
					Vec3 belly = p.position().add(0, p.getBbHeight() * 0.5, 0).add(Vec3.directionFromRotation(0, p.yBodyRot).scale(0.35));
					Trip.puff(belly.add(RANDOM.nextGaussian() * 0.18, RANDOM.nextGaussian() * 0.1, RANDOM.nextGaussian() * 0.18), new Vec3(RANDOM.nextGaussian() * 0.012, 0.03, RANDOM.nextGaussian() * 0.012), age % 8 == 0 ? GREEN : 0xC8B838, 0.13F, 20, 0.45F);
				}
			}
			case SCRATCH -> {
				if (age == 5) play(p, "scratch", 0.7F, voice);
				if (age > 6 && age < 40 && age % 5 == 0) {
					Vec3 arm = first(p) ? p.getEyePosition().add(look.scale(0.7)).add(0, -0.18, 0) : p.position().add(0, p.getBbHeight() * 0.62, 0).add(Vec3.directionFromRotation(0, p.yBodyRot).scale(0.45));
					FeastView.drop(arm, new Vec3(RANDOM.nextGaussian() * 0.03, 0.06, RANDOM.nextGaussian() * 0.03), age % 10 == 0 ? 0xF0A090 : 0xD8483C, 0.022F, false);
				}
			}
			case FEVER -> {
				if (age == 0) play(p, "mosquito", 0.6F, 1);
				if (age == 60 || age == 130) play(p, "breath", 0.6F, voice);
				if (age == 175) play(p, "teeth", 0.35F, voice);
				if (age % 6 == 0 && !first(p)) particle(ParticleTypes.FALLING_WATER, p.getEyePosition().add(RANDOM.nextGaussian() * 0.22, 0.15, RANDOM.nextGaussian() * 0.22), Vec3.ZERO);
				// The heat rises from the head.
				if (age % 5 == 0) Trip.puff(p.getEyePosition().add(RANDOM.nextGaussian() * 0.25, first(p) ? 0.7 : 0.35, RANDOM.nextGaussian() * 0.25), new Vec3(0, 0.03, 0), age % 10 == 0 ? 0xF0603A : 0xF4A080, 0.16F, 26, 0.3F);
			}
			case STIFF -> {
				if (age == 2 || age == 34) play(p, "crack", 0.8F, voice);
				if (age == 6) play(p, "groan", 0.5F, voice);
				if (age == 2 || age == 34) for (int i = 0; i < 6; i++) particle(ParticleTypes.CRIT, p.position().add(RANDOM.nextGaussian() * 0.2, 0.45 + RANDOM.nextDouble() * 0.2, RANDOM.nextGaussian() * 0.2), new Vec3(RANDOM.nextGaussian() * 0.12, 0.12, RANDOM.nextGaussian() * 0.12));
			}
			case YAWN -> {
				if (age == 5) play(p, "yawn", 0.75F, voice);
				if (age == 26 || age == 32) breath(mouth, look, 3, 0.05, 0xD8CCF0);
				if (age % 14 == 8) particle(ParticleTypes.ENCHANT, p.getEyePosition().add(RANDOM.nextGaussian() * 0.3, 0.6, RANDOM.nextGaussian() * 0.3), new Vec3(0, 0.3, 0));
			}
			case SPASM -> {
				if (age == 0) play(p, "groan", 0.6F, voice * 1.06F);
				if (age % 8 == 0) {
					play(p, "crack", 0.35F, 1.25F);
					for (int i = 0; i < 4; i++) particle(ParticleTypes.ELECTRIC_SPARK, around(p, 0.4), new Vec3(RANDOM.nextGaussian() * 0.3, RANDOM.nextGaussian() * 0.3, RANDOM.nextGaussian() * 0.3));
				}
			}
			case WEAK -> {
				if (age == 4) play(p, "breath", 0.7F, voice * 0.95F);
				if (age % 4 == 0) Trip.puff(around(p, 0.4), new Vec3(0, -0.02, 0), age % 8 == 0 ? 0xE8483E : 0x9098A8, 0.12F, 22, 0.35F);
			}
		}
	}

	private static boolean first(Player p) {
		return p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
	}

	/** Where the mouth points. */
	private static Vec3 aim(Player p, Fit f) {
		if (first(p)) return p.getLookAngle();
		float pitch = switch (f.symptom) {
			case VOMIT -> 42;
			case COUGH -> 18;
			case SNEEZE -> 24;
			case YAWN -> -20;
			default -> 8;
		};
		return Vec3.directionFromRotation(pitch, p.yBodyRot);
	}

	/** Where the mouth is, also of somebody who is bent down. */
	private static Vec3 lips(Player p, Fit f, Vec3 look) {
		if (first(p)) return p.getEyePosition().add(offset()).add(look.scale(0.28)).add(0, -0.16, 0);
		double pixel = 0.9375 / 16 * p.getBbHeight() / 1.8, a = Math.max(0, lean(f.symptom, f.age()));
		Vec3 ahead = Vec3.directionFromRotation(0, p.yBodyRot);
		return p.position().add(0, (12 + 12 * Math.cos(a) + (f.symptom == Symptom.VOMIT ? -1 : 2)) * pixel, 0).add(ahead.scale((12 * Math.sin(a) + 5) * pixel));
	}

	private static Vec3 around(Player p, double wide) {
		double angle = RANDOM.nextDouble() * Math.PI * 2, far = wide * (first(p) ? 1.6 : 1);
		return p.position().add(Math.cos(angle) * far, p.getBbHeight() * (0.25 + 0.7 * RANDOM.nextDouble()), Math.sin(angle) * far);
	}

	private static Vec3 spread(Vec3 way, double fast, double wide) {
		return way.scale(fast * (0.7 + RANDOM.nextDouble() * 0.5)).add(RANDOM.nextGaussian() * wide * 0.5, RANDOM.nextGaussian() * wide * 0.4, RANDOM.nextGaussian() * wide * 0.5);
	}

	private static void particle(ParticleOptions what, Vec3 at, Vec3 speed) {
		Minecraft.getInstance().level.addParticle(what, at.x, at.y, at.z, speed.x, speed.y, speed.z);
	}

	private static void breath(Vec3 mouth, Vec3 look, int many, double fast, int colour) {
		for (int i = 0; i < many; i++) Trip.puff(mouth, spread(look, fast * (0.4 + 0.9 * i / many), fast * 0.4), colour, 0.09F + RANDOM.nextFloat() * 0.08F, 14 + RANDOM.nextInt(12), 0.4F);
	}

	/** Two gushes, thick at first. */
	private static void spew(Vec3 mouth, Vec3 look, int age) {
		float h = heaves(age);
		int many = 2 + Math.round(9 * h);
		for (int i = 0; i < many; i++) {
			Vec3 way = spread(look, 0.12 + 0.16 * h, 0.075);
			FeastView.drop(mouth.add(way.scale(RANDOM.nextDouble() * 1.5)), way, VOMIT[RANDOM.nextInt(VOMIT.length)], 0.025F + RANDOM.nextFloat() * 0.045F, true);
		}
		// Bits of the last meal.
		if (age % 5 == 0) FeastView.drop(mouth, spread(look, 0.2, 0.06), age % 10 == 0 ? 0xE08A3C : 0xD8C070, 0.05F, false);
	}

	// ------------------------------------------------------------------ display

	private static Component name(Disease disease) {
		return Component.translatable("event.lockout.diseases." + disease.id);
	}

	private static void icon(Draw d, Disease disease, float x, float y, float size) {
		Identifier id = Lockout.id("textures/gui/sick/" + disease.id + ".png");
		d.at(x, y, size / 32, () -> d.g.blit(GuiPipeline.TEXTURED, id, 0, 0, 0, 0, 32, 32, 32, 32));
	}

	static void draw(Draw d) {
		EventView.Live l = EventView.get(ID);
		LocalPlayer me = Minecraft.getInstance().player;
		if (l == null || me == null || CameraRig.onStage()) return;
		Patient sick = own();
		float now = EventView.now(), begun = now - l.begin(), right = d.width() - 5, y = 5;
		// The game shows effects of potions up there, good ones in the first row and bad ones in the second.
		for (MobEffectInstance e : me.getActiveEffects()) if (e.showIcon()) y = Math.max(y, e.getEffect().value().isBeneficial() ? 29 : 55);
		if (sick != null) y += card(d, sick, l, now, begun, right, y) + 4;
		others(d, me, right, y);
	}

	private static float card(Draw d, Patient sick, EventView.Live l, float now, float begun, float right, float y) {
		Component name = name(sick.disease), text = Component.translatable("event.lockout.diseases." + sick.disease.id + ".does");
		Fit f = ownFit();
		boolean tired = sick.disease.breath > 0, open = begun < 200 || EventsHud.details();
		int colour = 0xFF000000 | sick.disease.colour;
		float w = Math.clamp(44 + d.font.width(name) * 0.95F, 104, 158), h = tired ? 46 : 38;
		float slide = EventView.calm() ? 0 : (1 - Style.easeOut(begun / 9)) * (w + 10), x = right - w + slide;
		float hot = Math.max(f == null ? 0 : hold(f.age(), 3, 8, f.symptom.ticks), 1 - (now - worse) / 24);
		d.rect(x, y, w, h, Style.PANEL);
		d.rect(x, y, w, h, Style.alpha(colour, 0.22F * hot));
		d.frame(x, y, w, h, Style.mix(Style.LINE, colour, 0.35F + 0.65F * hot));
		float beat = EventView.calm() || hot <= 0 ? 0 : hot * Math.max(0, Mth.sin(now * 0.75F)) * 0.09F;
		float size = 32 * (1 + beat);
		icon(d, sick.disease, x + 19 - size / 2, y + 19 - size / 2, size);
		d.fitted(name, x + 38, y + 5, 0.95F, w - 42, Style.WARM);
		int left = l.left();
		boolean soon = left <= 200;
		d.text(Component.literal(Style.time(left)), x + 38, y + 17, 1.15F, soon ? Style.GOOD : 0xFFFFFFFF);
		// How bad it is.
		for (int i = 0; i < 3; i++) {
			float px = right + slide - 8 - (2 - i) * 7;
			d.rect(px, y + 24 - i * 2, 5, 3 + i * 2, i < sick.level ? colour : 0xFF3C404A);
		}
		float whole = Math.max(1, l.end() - l.begin());
		d.bar(x + 38, y + 31, w - 43, 2, left / whole, colour);
		if (tired) {
			// Air that is left for running, like the battery of a phone.
			int full = winded ? (int) now / 5 % 2 == 0 ? Style.BAD : 0xFF7A2C28 : breathShown > 0.5F ? Style.GOOD : Style.GOLD;
			d.fitted(Component.translatable("event.lockout.diseases." + (winded ? "winded" : "air")), x + 5, y + 38, 0.65F, 34, winded ? Style.BAD : Style.MUTED);
			d.frame(x + 41, y + 37, w - 48, 6, 0xFF7A8090);
			d.rect(x + w - 7, y + 39, 2, 2, 0xFF7A8090);
			d.rect(x + 42, y + 38, (w - 50) * Math.clamp(breathShown, 0, 1), 4, full);
		}
		if (!open) return h;
		float in = EventsHud.details() ? 1 : Math.min(Math.clamp((begun - 6) / 6, 0, 1), Math.clamp((200 - begun) / 10, 0, 1));
		if (in <= 0.05F) return h;
		float th = d.font.split(text, (int) ((w - 10) / 0.75F)).size() * 7.5F + 6;
		d.rect(x, y + h, w, th, Style.alpha(0xF0101217, in * 0.94F));
		d.rect(x, y + h, 2, th, Style.alpha(colour, in));
		d.wrapped(text, x + 6, y + h + 4, 0.75F, w - 10, Style.alpha(Style.WARM, in), false);
		return h + th;
	}

	/** What everybody else has. */
	private static void others(Draw d, LocalPlayer me, float right, float y) {
		int shown = 0;
		var connection = Minecraft.getInstance().getConnection();
		if (patient(me.getUUID()) == null && PATIENTS.isEmpty()) return;
		for (Map.Entry<String, Patient> e : PATIENTS.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
			if (e.getKey().equals(me.getStringUUID())) continue;
			UUID who = UUID.fromString(e.getKey());
			if (connection == null || connection.getPlayerInfo(who) == null || ++shown > 6) continue;
			boolean open = EventsHud.details();
			Component name = name(e.getValue().disease);
			float w = open ? 34 + d.font.width(name) * 0.7F : 31, x = right - w;
			d.rect(x, y, w, 15, Style.PANEL);
			d.face(e.getKey(), x + 3, y + 3, 9);
			icon(d, e.getValue().disease, x + 14, y - 0.5F, 16);
			if (open) d.text(name, x + 31, y + 5, 0.7F, Style.WARM);
			Fit f = fit(who);
			if (f != null) d.frame(x, y, w, 15, Style.alpha(0xFF000000 | e.getValue().disease.colour, hold(f.age(), 3, 8, f.symptom.ticks)));
			y += 17;
		}
	}
}
