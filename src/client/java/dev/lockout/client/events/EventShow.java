package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import dev.lockout.client.render.Puppets;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Big props of the events: watchman, wings, train, piano and everything else built from blocks and light. */
public final class EventShow {
	private static final int GOLD = 0xFFFFC83D;
	private static final RandomSource RANDOM = RandomSource.create();

	private record Beam(Vec3 to, float at) {
	}

	private record Bubble(int entity, List<FormattedCharSequence> lines, float width, float at) {
	}

	private record Distance(Vec3 at, int blocks, boolean record, float since) {
	}

	private record Wave(Vec3 at, double size, float since) {
	}

	private record Train(Vec3 middle, Vec3 dir, float rides, boolean gifts, float since) {
	}

	private static final Map<Integer, Float> FLAPS = new HashMap<>();
	private static final Map<Integer, Bubble> BUBBLES = new HashMap<>();
	private static final List<Beam> BEAMS = new ArrayList<>();
	private static final List<Distance> DISTANCES = new ArrayList<>();
	private static final List<Wave> WAVES = new ArrayList<>();
	private static final float[] KEYS = new float[5];
	private static final boolean[] GOOD = new boolean[5];
	private static Train train;
	private static float head;
	/** The pinata: where it hangs, seen from its place of rest, and where it is going. */
	private static Vec3 swing = Vec3.ZERO, lastSwing = Vec3.ZERO, speed = Vec3.ZERO;
	private static ModelPart llama;
	private static final Identifier PAPER = Lockout.id("textures/entity/pinata.png");
	private static float whacked = -100;

	private EventShow() {
	}

	static void clear() {
		FLAPS.clear();
		HENS.clear();
		WingView.clear();
		BUBBLES.clear();
		BEAMS.clear();
		DISTANCES.clear();
		WAVES.clear();
		train = null;
		target = null;
		CHARGES.clear();
		swing = lastSwing = speed = Vec3.ZERO;
		whacked = -100;
		java.util.Arrays.fill(KEYS, -100);
	}

	public static boolean canFlap() {
		if (!EventView.active("phoenix")) return false;
		int[] gauge = EventView.gauge("phoenix");
		return gauge == null || gauge[0] > 0;
	}

	public static void flap(int entity) {
		FLAPS.put(entity, EventView.now());
		WingView.flap(entity, EventView.now());
	}

	static boolean accept(String what, String id, CompoundTag tag, Vec3 at, float now) {
		int entity = tag.getIntOr("entity", -1);
		switch (what) {
			case "beam" -> BEAMS.add(new Beam(at, now));
			case "bubble" -> {
				Font font = Minecraft.getInstance().font;
				Component text = Component.translatable("event.lockout." + tag.getStringOr("key", "talking_mobs." + tag.getStringOr("line", "")), tag.contains("block") ? Component.translatable(tag.getStringOr("block", "")) : tag.getStringOr("name", ""), tag.getIntOr("depth", 0));
				List<FormattedCharSequence> lines = font.split(text, 130);
				float width = 0;
				for (FormattedCharSequence line : lines) width = Math.max(width, font.width(line));
				BUBBLES.put(entity, new Bubble(entity, lines, width, now));
				if (tag.contains("voice")) Speech.say(Minecraft.getInstance().level.getEntity(entity), "voice." + tag.getStringOr("voice", ""));
			}
			case "distance" -> DISTANCES.add(new Distance(at, tag.getIntOr("distance", 0), tag.getBooleanOr("record", false), now));
			case "wave" -> {
				WAVES.add(new Wave(at, tag.getDoubleOr("size", 6), now));
				EventCamera.shake(0.7F);
			}
			case "key" -> {
				int key = Math.clamp(tag.getIntOr("key", 0), 0, 4);
				KEYS[key] = now;
				GOOD[key] = tag.getBooleanOr("good", true);
			}
			case "whack" -> {
				speed = new Vec3(tag.getDoubleOr("vx", 0), 0, tag.getDoubleOr("vz", 0));
				swing = new Vec3(tag.getDoubleOr("sx", 0), 0, tag.getDoubleOr("sz", 0));
				whacked = now;
			}
			case "train" -> train = new Train(at, new Vec3(tag.getDoubleOr("dx", 0), 0, tag.getDoubleOr("dz", 1)), now + tag.getIntOr("ticks", 50), tag.getBooleanOr("gifts", false), now);
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick(ClientLevel level) {
		float now = EventView.now();
		BEAMS.removeIf(b -> now > b.at + 12);
		DISTANCES.removeIf(d -> now > d.since + 70);
		WAVES.removeIf(w -> now > w.since + 16);
		BUBBLES.values().removeIf(b -> now > b.at + 90 || level.getEntity(b.entity) == null);
		if (train != null && now > train.rides + 60) train = null;
		if (EventView.get("ghost_train") == null) train = null;
		if (EventView.get("pinata") == null) {
			swing = lastSwing = speed = Vec3.ZERO;
		} else {
			lastSwing = swing;
			speed = speed.subtract(swing.scale(0.035)).scale(0.95);
			swing = swing.add(speed);
		}
		if (EventView.active("phoenix")) for (AbstractClientPlayer p : level.players()) {
			// Others flap too: a sudden way up in the air is a beat of the wings.
			if (p != Minecraft.getInstance().player && !p.onGround() && p.getY() - p.yo > 0.35 && now - FLAPS.getOrDefault(p.getId(), -100F) > 8) flap(p.getId());
		}
	}

	/** @return true if the event has its own look here and needs no marker */
	static boolean render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, float seconds, float now, float partial) {
		CompoundTag data = live.data();
		switch (live.id()) {
			case "red_light" -> {
				if (data.contains("watch")) watchman(pose, out, camera, live, EventView.point(data.getCompoundOrEmpty("watch")), seconds, now);
			}
			case "phoenix" -> {
				WingView.own(pose, out, camera, Minecraft.getInstance().player, partial);
			}
			case "chicken_hat" -> {
				if (live.started()) Minecraft.getInstance().level.players().forEach(p -> hat(pose, out, camera, p, live, now, partial));
			}
			case "piano" -> piano(pose, out, camera, live, live.spot(), now);
			case "bomb" -> {
				if (data.contains("bomb")) bomb(pose, out, camera, live, EventView.point(data.getCompoundOrEmpty("bomb")), now);
			}
			case "red_button" -> data.getListOrEmpty("spots").forEach(b -> {
				CompoundTag tag = (CompoundTag) b;
				if (Minecraft.getInstance().level.dimension().identifier().toString().equals(tag.getStringOr("dim", ""))) button(pose, out, camera, live, EventView.point(tag), tag.getIntOr("rise", 0), now);
			});
			case "pinata" -> {
				if (data.contains("pinata") && data.getIntOr("hits", 0) < data.getIntOr("need", 1)) pinata(pose, out, camera, live, EventView.point(data.getCompoundOrEmpty("pinata")), now, partial);
			}
			case "orbital" -> orbital(pose, out, camera, live, now);
			case "ghost_train" -> {
				if (train != null) train(pose, out, camera, now);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void renderLoose(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		for (Bubble b : BUBBLES.values()) {
			Entity e = level.getEntity(b.entity);
			if (e != null) bubble(pose, out, camera, e.getPosition(partial).add(0, e.getBbHeight() + 0.55, 0), b, now);
		}
		for (Distance d : DISTANCES) {
			float t = (now - d.since) / 70;
			float size = 0.045F * Style.easeBack(Math.min(1, t * 7)) * Math.max(1, (float) d.at.distanceTo(camera) / 14);
			World3D.label(pose, out, camera, d.at.add(0, 0.6 + t * 1.6, 0), Component.translatable("event.lockout.home_run." + (d.record ? "record" : "meters"), d.blocks), size, d.record ? GOLD : 0xFFFFFFFF);
			World3D.ring(pose, out, camera, d.at.add(0, -1.6, 0), t * 5, t * 5 + 0.4, Style.alpha(GOLD, 0.7F * (1 - t)), 0);
		}
		for (Wave w : WAVES) {
			float t = (now - w.since) / 16;
			World3D.ring(pose, out, camera, w.at.add(0, 0.15, 0), w.size * t, w.size * t + 1, 0, Style.alpha(0xFFFF9AC0, 0.9F * (1 - t)));
			World3D.ring(pose, out, camera, w.at.add(0, 0.12, 0), 0, w.size * t, 0, Style.alpha(0xFFFFFFFF, 0.3F * (1 - t)));
		}
	}

	private static Vec3 flat(double yaw) {
		return new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
	}

	// ------------------------------------------------------------------ red light

	/** A scarecrow of the size of a house. On red the pumpkin turns around and its eyes burn. */
	private static void watchman(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float seconds, float now) {
		int phase = live.data().getIntOr("phase", 0);
		boolean red = phase == 2 && live.started();
		float rise = live.started() ? 1 : Style.easeOut(1 - (live.begin() - now) / 55);
		if (live.left() < 16) rise = Style.easeInOut(live.left() / 16F);
		Vec3 base = at.add(0, -11 * (1 - rise), 0);
		Vec3 way = camera.subtract(base);
		float facing = (float) Math.toDegrees(Math.atan2(way.x, way.z));
		float goal = red ? 0 : phase == 1 ? 130 : 180;
		head += (goal - head) * (1 - (float) Math.exp(-seconds * (red ? 16 : 7)));
		Vec3 ahead = flat(Math.toRadians(facing)), side = new Vec3(ahead.z, 0, -ahead.x);
		float breath = 0.06F * Mth.sin(now * 0.07F);
		World3D.shadow(pose, out, camera, at.add(0, 0.03, 0), 3.4, 0.6F * rise);
		// Legs, coat, belt, arms on a pole.
		for (int i = -1; i <= 1; i += 2) World3D.block(pose, out, camera, base.add(side.scale(i * 0.75)).add(0, 1.2, 0), "dark_oak_log", 0.8F, 2.4F, 0.8F, facing, 0);
		World3D.block(pose, out, camera, base.add(0, 3.6 + breath, 0), "brown_wool", 3.2F, 2.6F, 1.9F, facing, 0);
		World3D.block(pose, out, camera, base.add(0, 5.7 + breath, 0), "brown_wool", 2.7F, 1.8F, 1.6F, facing, 0);
		World3D.block(pose, out, camera, base.add(0, 4.7 + breath, 0), "black_wool", 3.3F, 0.35F, 2, facing, 0);
		World3D.block(pose, out, camera, base.add(ahead.scale(1)).add(0, 4.7 + breath, 0), "gold_block", 0.6F, 0.5F, 0.15F, facing, 0);
		World3D.block(pose, out, camera, base.add(0, 6.1 + breath, 0), "stripped_dark_oak_log", 7.4F, 0.5F, 0.5F, facing, 0);
		for (int i = -1; i <= 1; i += 2) {
			World3D.block(pose, out, camera, base.add(side.scale(i * 2.3)).add(0, 6.1 + breath, 0), "brown_wool", 2.2F, 1, 1.05F, facing, 0);
			World3D.block(pose, out, camera, base.add(side.scale(i * 3.7)).add(0, 6 + breath, 0), "hay_block", 0.8F, 0.75F, 0.75F, facing, 0);
			World3D.block(pose, out, camera, base.add(side.scale(i * 3.9)).add(0, 5.35 + breath, 0), "hay_block", 0.22F, 0.8F, 0.22F, facing, i * 12);
		}
		World3D.block(pose, out, camera, base.add(0, 6.85 + breath, 0), "hay_block", 1.7F, 0.45F, 1.5F, facing + 12, 0);
		float yaw = facing + head;
		Vec3 skull = base.add(0, 8.3 + breath, 0);
		// The face of a pumpkin model looks north.
		World3D.block(pose, out, camera, skull, red ? "jack_o_lantern" : "carved_pumpkin", 2.7F, 2.5F, 2.7F, yaw + 180, 0);
		World3D.block(pose, out, camera, skull.add(0, 1.35, 0), "black_wool", 3.6F, 0.25F, 3.6F, yaw, 0);
		World3D.block(pose, out, camera, skull.add(0, 2, 0), "black_wool", 2.1F, 1.3F, 2.1F, yaw, 0);
		World3D.block(pose, out, camera, skull.add(0, 1.65, 0), "red_wool", 2.2F, 0.35F, 2.2F, yaw, 0);
		Vec3 look = flat(Math.toRadians(yaw)), right = new Vec3(look.z, 0, -look.x);
		if (red) for (int i = -1; i <= 1; i += 2) World3D.flare(pose, out, camera, skull.add(look.scale(1.45)).add(right.scale(i * 0.62)).add(0, 0.4, 0), 0.9F + 0.15F * Mth.sin(now * 0.6F), 0xF0FF4A20, 0x00FF2010);
		for (Beam beam : BEAMS) {
			float t = (now - beam.at) / 12;
			for (int i = -1; i <= 1; i += 2) {
				Vec3 eye = skull.add(look.scale(1.4)).add(right.scale(i * 0.62)).add(0, 0.4, 0);
				ray(pose, out, camera, eye, beam.to, 0.16 * (1 - t), 0xFFFFE0C0, 1 - t);
				ray(pose, out, camera, eye, beam.to, 0.5 * (1 - t), 0xFFFF3018, 0.6F * (1 - t));
			}
		}
	}

	private static void ray(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, double width, int color, float alpha) {
		if (width <= 0 || alpha <= 0) return;
		Vec3 side = b.subtract(a).cross(camera.subtract(a)).normalize().scale(width);
		World3D.glow(pose, out, camera, a.add(side), a.subtract(side), b.subtract(side), b.add(side), Style.alpha(color, alpha), Style.alpha(color, alpha));
	}

	// ------------------------------------------------------------------ the hen on the head

	/** A living hen, only that she lives on this screen alone. */
	private static final class Hen {
		final Chicken body = Puppets.make(EntityTypes.CHICKEN);
		int tick = -1;
		float look, goal, nod;
	}

	private static final Map<Integer, Hen> HENS = new HashMap<>();

	/** A real chicken sits on the head. It looks around and flaps for its life when it goes down. */
	private static void hat(PoseStack pose, SubmitNodeCollector out, Vec3 camera, AbstractClientPlayer p, EventView.Live live, float now, float partial) {
		if (p.isSpectator() || p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
		float size = Math.min(Style.easeBack((now - live.begin()) / 8), Style.easeOut(live.left() / 8F));
		if (size <= 0.02F) return;
		Hen hen = HENS.computeIfAbsent(p.getId(), id -> new Hen());
		if (hen.body == null) return;
		Chicken c = hen.body;
		boolean falls = !p.onGround() && p.getY() < p.yo && !p.isInWater() && !p.isPassenger();
		if (hen.tick != p.tickCount) {
			hen.tick = p.tickCount;
			// Turns the head in jerks like all of them do.
			if (p.tickCount % 14 == 0) {
				hen.goal = (RANDOM.nextFloat() - 0.5F) * 110;
				hen.nod = (RANDOM.nextFloat() - 0.35F) * 40;
			}
			hen.look += (hen.goal - hen.look) * 0.55F;
			Puppets.place(c, p.position(), p.yHeadRot, falls ? -20 : hen.nod);
			c.yHeadRot = p.yHeadRot + (falls ? 0 : hen.look);
			c.tickCount++;
			c.oFlap = c.flap;
			c.oFlapSpeed = c.flapSpeed;
			c.flapSpeed = Math.clamp(c.flapSpeed + (falls ? 0.5F : -0.18F), 0F, 1F);
			c.flap += falls ? 2.1F : 0.9F;
			c.setInvisible(p.isInvisible());
		}
		// It sits where the top of the head is, also when the head is tilted or bent down.
		float pitch = p.getViewXRot(partial) * Mth.DEG_TO_RAD, yaw = Mth.rotLerp(partial, p.yHeadRotO, p.yHeadRot);
		double scale = p.getBbHeight() / 1.8 * (p.isCrouching() ? 1.2 : 1), up = 0.47 * scale;
		Vec3 ahead = Vec3.directionFromRotation(0, yaw), neck = p.getPosition(partial).add(0, p.getBbHeight() * (p.isCrouching() ? 0.8 : 0.78), 0);
		Vec3 at = neck.add(0, up * Mth.cos(pitch), 0).add(ahead.scale(up * Mth.sin(pitch) - 0.03));
		double hop = c.flapSpeed * (0.1 + 0.03 * Mth.sin(now * 2.4F));
		Puppets.draw(pose, out, camera, c, at.add(0, hop - 0.19 * size, 0), 0.85F * size, partial, 0);
	}

	// ------------------------------------------------------------------ piano, bomb, mines, button

	private static void piano(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now) {
		if (at == null) return;
		int[] tune = {2, 2, 3, 4, 4, 3, 2, 1, 0, 0, 1, 2, 2, 1, 1};
		int index = live.data().getIntOr("at", 0);
		float show = Math.min(Style.easeBack((now - live.begin() + 60) / 20), Style.easeOut(live.left() / 12F));
		if (show <= 0) return;
		World3D.shadow(pose, out, camera, at.add(0, 0.02, 0), 7 * show, 0.55F);
		for (int key = 0; key < 5; key++) {
			boolean next = live.started() && index < tune.length && tune[index] == key;
			float since = now - KEYS[key], press = Math.max(0, 1 - since / 9);
			double y = 0.16 - 0.09 * press;
			int flash = GOOD[key] ? 0xFF8CF0A0 : 0xFFFF6A5A;
			float beat = 0.5F + 0.5F * Mth.sin(now * 0.3F);
			int color = next ? Style.mix(0xFFFFD86A, 0xFFFFF2C4, beat) : 0xFFF2F0EA;
			if (!next) color = World3D.tone(at.add(0, 1, 0), color);
			if (press > 0) color = Style.mix(color, flash, press);
			int parts = 8;
			for (int i = 0; i < parts; i++) {
				double a = Math.toRadians(key * 72 - 32 + i * 64.0 / parts), b = Math.toRadians(key * 72 - 32 + (i + 1) * 64.0 / parts);
				double in = 2 * show, outer = 5.6 * show;
				Vec3 a1 = at.add(flat(a).scale(in)).add(0, y, 0), b1 = at.add(flat(b).scale(in)).add(0, y, 0), b2 = at.add(flat(b).scale(outer)).add(0, y, 0), a2 = at.add(flat(a).scale(outer)).add(0, y, 0);
				World3D.quad(pose, out, camera, a1, b1, b2, a2, Style.mix(color, 0xFF000000, 0.12F), color);
				Vec3 down = new Vec3(0, -0.2, 0);
				World3D.quad(pose, out, camera, a2, b2, b2.add(down), a2.add(down), World3D.tone(at.add(0, 1, 0), 0xFFB9B6AE), World3D.tone(at.add(0, 1, 0), 0xFF8F8C85));
				World3D.quad(pose, out, camera, a1, b1, b1.add(down), a1.add(down), World3D.tone(at.add(0, 1, 0), 0xFFB9B6AE), World3D.tone(at.add(0, 1, 0), 0xFF8F8C85));
			}
			Vec3 middle = at.add(flat(Math.toRadians(key * 72)).scale(3.9 * show));
			World3D.label(pose, out, camera, middle.add(0, next ? 1.25 + 0.12 * beat : 0.75, 0), Component.literal(List.of("C", "D", "E", "F", "G").get(key)), next ? 0.055F : 0.03F, next ? GOLD : 0xFFD8D4CA);
			if (next) World3D.ring(pose, out, camera, middle.add(0, y + 0.03, 0), 0.5 + 0.25 * beat, 0.75 + 0.25 * beat, 0xD0FF8A00, 0x20FF8A00);
			// The black keys between them.
			double gap = Math.toRadians(key * 72 + 36);
			World3D.block(pose, out, camera, at.add(flat(gap).scale(3.1 * show)).add(0, 0.18, 0), "black_concrete", 0.55F, 0.3F, 2.1F, (float) Math.toDegrees(gap), 0);
		}
		World3D.block(pose, out, camera, at.add(0, 0.05, 0), "gold_block", 0.8F, 0.1F, 0.8F, 45, 0);
	}

	private static void bomb(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now) {
		if (live.data().contains("correct") && !live.data().getBooleanOr("correct", false)) return;
		boolean safe = live.data().getBooleanOr("correct", false);
		float left = live.left();
		float pace = left > 300 ? 20 : left > 140 ? 10 : 5;
		float lit = safe ? 0 : Math.max(0, 1 - (left % pace) / 5F);
		World3D.shadow(pose, out, camera, at.add(0, 0.03, 0), 1.2, 0.55F);
		for (int i = 0; i < 4; i++) World3D.block(pose, out, camera, at.add((i % 2 - 0.5) * 0.52, 0.5, (i / 2 - 0.5) * 0.52), "tnt", 0.5F, 1, 0.5F, 0, 0);
		World3D.block(pose, out, camera, at.add(0, 0.5, 0), "black_concrete", 1.06F, 0.12F, 1.06F, 0, 0);
		World3D.block(pose, out, camera, at.add(0, 1.08, 0), "iron_block", 0.5F, 0.18F, 0.34F, 25, 0);
		World3D.block(pose, out, camera, at.add(0, 1.2, 0), safe ? "lime_concrete" : lit > 0.3F ? "redstone_block" : "gray_concrete", 0.16F, 0.12F, 0.16F, 25, 0);
		if (lit > 0) World3D.flare(pose, out, camera, at.add(0, 1.25, 0), 0.9F * lit, 0xE0FF3020, 0x00FF3020);
		if (!safe) World3D.label(pose, out, camera, at.add(0, 1.85, 0), Component.literal(String.format(java.util.Locale.ROOT, "%.1f", Math.max(0, left / 20))), 0.035F, 0xFFFF4A3A);
	}

	private static void button(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, int since, float now) {
		if (at == null) return;
		boolean pressed = live.data().getBooleanOr("pressed", false);
		float rise = Math.min(Style.easeBack((now - since) / 24), Style.easeOut(live.left() / 10F));
		if (rise <= 0) return;
		Vec3 base = at.add(0, -1.1 * (1 - rise), 0);
		World3D.shadow(pose, out, camera, at.add(0, 0.03, 0), 1.35, 0.55F * Math.min(1, rise));
		World3D.block(pose, out, camera, base.add(0, 0.1, 0), "polished_blackstone", 1.3F, 0.2F, 1.3F, 0, 0);
		World3D.block(pose, out, camera, base.add(0, 0.5, 0), "polished_blackstone", 0.9F, 0.7F, 0.9F, 0, 0);
		for (int i = 0; i < 8; i++) for (int k = 0; k < 4; k++) {
			// Yellow and black edge all around.
			double x = (i - 3.5) * 0.125;
			Vec3 off = k == 0 ? new Vec3(x, 0, 0.5) : k == 1 ? new Vec3(x, 0, -0.5) : k == 2 ? new Vec3(0.5, 0, x) : new Vec3(-0.5, 0, x);
			World3D.block(pose, out, camera, base.add(off).add(0, 0.9, 0), i % 2 == 0 ? "yellow_concrete" : "black_concrete", k < 2 ? 0.125F : 0.1F, 0.14F, k < 2 ? 0.1F : 0.125F, 0, 0);
		}
		World3D.block(pose, out, camera, base.add(0, 0.88, 0), "iron_block", 0.92F, 0.1F, 0.92F, 0, 0);
		float glow = 0.5F + 0.5F * Mth.sin(now * 0.12F);
		float down = pressed ? 0.12F : 0.02F * glow;
		for (int i = 0; i < 2; i++) {
			World3D.block(pose, out, camera, base.add(0, 1.02 - down, 0), "red_concrete", 0.58F, 0.22F, 0.58F, i * 45, 0);
			World3D.block(pose, out, camera, base.add(0, 1.14 - down, 0), "red_concrete", 0.42F, 0.12F, 0.42F, i * 45, 0);
		}
		if (pressed) return;
		World3D.flare(pose, out, camera, base.add(0, 1.2, 0), 1 + 0.35F * glow, 0x70FF4030, 0x00FF2020);
		World3D.label(pose, out, camera, base.add(0, 2.15, 0), Component.translatable("event.lockout.red_button.sign"), 0.028F, 0xFFFF5A4A);
		if (live.started() && live.data().contains("line")) {
			float age = (now - live.begin()) % 75;
			if (age < 52) World3D.label(pose, out, camera, base.add(0, 1.75, 0), Component.translatable("event.lockout.red_button.line" + live.data().getIntOr("line", 0)), 0.02F * Math.min(1, age / 4), 0xFFF4EFE3);
		}
	}

	// ------------------------------------------------------------------ bodies

	/** A real ball out of small flat pieces, each with its own shade of snow. */
	private static void snow(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float r, float yaw, float roll) {
		int rows = 12, columns = 20;
		double turn = Math.toRadians(roll), way = Math.toRadians(yaw);
		int around = World3D.around(at.add(0, r * 0.5, 0));
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		out.submitCustomGeometry(pose, World3D.solid(), (p, buffer) -> {
			for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
				Vec3 a = globe(i, k, rows, columns).xRot((float) -turn).yRot((float) way), b = globe(i, k + 1, rows, columns).xRot((float) -turn).yRot((float) way);
				Vec3 c = globe(i + 1, k + 1, rows, columns).xRot((float) -turn).yRot((float) way), d = globe(i + 1, k, rows, columns).xRot((float) -turn).yRot((float) way);
				Vec3 middle = a.add(b).add(c).add(d).normalize();
				float light = (float) Math.clamp(0.66 + 0.3 * middle.y + 0.1 * middle.x, 0, 1);
				int shade = Style.mix(0xFFFFFFFF, 0xFFDCE8F2, Math.floorMod(i * 7919 + k * 104729, 13) / 12F);
				int color = Style.mix(0xFF7F9DBD, shade, light);
				World3D.face(p, buffer, a.scale(r), b.scale(r), c.scale(r), d.scale(r), color, around);
			}
		});
		pose.popPose();
	}

	/** The poles lie on the axis it rolls around. */
	private static Vec3 globe(int row, int column, int rows, int columns) {
		double a = Math.PI * row / rows, b = Math.PI * 2 * column / columns;
		return new Vec3(Math.cos(a), Math.sin(a) * Math.cos(b), Math.sin(a) * Math.sin(b));
	}

	/** The llama of the game in rainbow paper. It hangs on a rope from the sky and leans the way it swings. */
	private static void pinata(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 spot, float now, float partial) {
		if (llama == null) {
			llama = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.LLAMA);
			llama.getChild("right_chest").visible = llama.getChild("left_chest").visible = false;
		}
		Vec3 s = lastSwing.lerp(swing, partial);
		float drop = Style.easeOut((now - live.begin() + 60) / 26);
		Vec3 at = spot.add(s.x, 2.1 + s.lengthSqr() * 0.12 + 9 * (1 - drop), s.z);
		Vec3 floor = World3D.ground(at, 8);
		if (floor != null) World3D.shadow(pose, out, camera, floor.add(0, 0.01, 0), 0.9, 0.45F);
		float hurt = Math.max(0, 1 - (now - whacked) / 8), yaw = live.data().getFloatOr("yaw", 0);
		EventWorld.line(pose, out, camera, spot.add(0, 15, 0), at.add(-s.x * 0.08, 0.5, -s.z * 0.08), 0.03, 0xFFB08A50);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		// The rope pulls the back towards its other end.
		double lean = Math.min(0.5, s.length() * 0.24);
		if (lean > 0.001) pose.rotate(new org.joml.Quaternionf().rotateAxis((float) lean, (float) -s.z, 0, (float) s.x));
		pose.rotate(Axis.YP.rotationDegrees(180 - yaw + 2.5F * Mth.sin(now * 0.07F)));
		float size = 0.82F * (1 + 0.06F * Mth.sin(hurt * Mth.PI));
		pose.scale(-size, -size, size);
		// Its own feet are at 24, the middle of the body at 7.
		pose.translate(0, -7 / 16F, 0);
		int light = World3D.around(at.add(0, 0.3, 0));
		out.submitModelPart(llama, pose, RenderTypes.entityCutout(PAPER), light, OverlayTexture.pack(0, hurt > 0.35F), null);
		pose.popPose();
	}

	/** White box with a tail, always turned to the reader. */
	private static void bubble(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Bubble b, float now) {
		float age = now - b.at;
		float in = Math.min(Style.easeBack(age / 5), Style.easeOut((90 - age) / 6));
		if (in <= 0.02F) return;
		// Right in front of the reader it would be above the screen: then it comes down and closer.
		Vec3 to = at.subtract(camera);
		double far = to.horizontalDistance(), most = far * Math.tan(Math.toRadians(11 - Math.clamp(Minecraft.getInstance().gameRenderer.mainCamera().xRot(), -40, 40)));
		boolean near = far < 4 && to.y > most;
		if (near) at = camera.add(to.x * 0.7, Math.max(most, to.y - 1.5) * 0.7, to.z * 0.7);
		float size = (near ? 0.01F : 0.019F) * in * Math.max(1, (float) at.distanceTo(camera) / 8);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		pose.scale(size, -size, size);
		float w = b.width / 2 + 6, h = b.lines.size() * 10 + 7;
		out.order(-2).submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, buffer) -> {
			panel(p, buffer, -w - 1, -h - 7, w + 1, -5, -0.4F, 0xFF23252B);
			panel(p, buffer, -w, -h - 6, w, -6, -0.2F, 0xFFF7F4EC);
			// The tail.
			corner(p, buffer, -5, -6.2F, -0.2F, 0xFFF7F4EC);
			corner(p, buffer, -1, 0, -0.2F, 0xFFF7F4EC);
			corner(p, buffer, -1, 0, -0.2F, 0xFFF7F4EC);
			corner(p, buffer, 5, -6.2F, -0.2F, 0xFFF7F4EC);
		});
		for (int i = 0; i < b.lines.size(); i++) out.order(-1).submitText(pose, -Minecraft.getInstance().font.width(b.lines.get(i)) / 2F, -h - 2 + i * 10, b.lines.get(i), false, Font.DisplayMode.POLYGON_OFFSET, LightCoordsUtil.FULL_BRIGHT, 0xFF23252B, 0, 0);
		pose.popPose();
	}

	private static void panel(PoseStack.Pose p, VertexConsumer buffer, float x1, float y1, float x2, float y2, float z, int color) {
		corner(p, buffer, x1, y1, z, color);
		corner(p, buffer, x1, y2, z, color);
		corner(p, buffer, x2, y2, z, color);
		corner(p, buffer, x2, y1, z, color);
	}

	private static void corner(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, int color) {
		buffer.addVertex(p, x, y, z).setColor(color);
	}


	// ------------------------------------------------------------------ ?

	/** Offsets of the charges in the sky, ring by ring, and the height of the ground below each. */
	private static final List<Vec3> CHARGES = new ArrayList<>();
	private static Vec3 target;

	private static void orbital(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, float now) {
		if (!live.data().contains("target")) return;
		Vec3 middle = EventView.point(live.data().getCompoundOrEmpty("target"));
		ClientLevel level = Minecraft.getInstance().level;
		if (!middle.equals(target)) {
			target = middle;
			CHARGES.clear();
			for (int ring = 0; ring < 25; ring++) {
				double r = ring * 2.5;
				int count = Math.max(1, (int) (r * 1.9));
				for (int i = 0; i < count; i++) {
					double a = i * Math.PI * 2 / count + ring * 0.7;
					double x = Math.sin(a) * r, z = Math.cos(a) * r;
					CHARGES.add(new Vec3(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(middle.x + x), (int) Math.floor(middle.z + z)) - middle.y, z));
				}
			}
		}
		float age = now - live.begin();
		boolean white = (int) (now / (age > -40 ? 3 : 6)) % 2 == 0;
		double high = 42;
		pose.pushPose();
		pose.translate(middle.x - camera.x, middle.y - camera.y, middle.z - camera.z);
		Vec3 eye = camera.subtract(middle);
		out.submitCustomGeometry(pose, World3D.solid(), (p, buffer) -> {
			for (Vec3 c : CHARGES) {
				double r = Math.hypot(c.x, c.z);
				float shown = Style.easeBack((age + 100 - (float) r * 1.35F) / 6);
				float fall = Math.max(0, (age - (float) r) / 30);
				if (shown <= 0 || fall >= 1) continue;
				double ground = Math.min(c.y, high - 4);
				double y = ground + (high - ground) * (1 - fall * fall) + 0.25 * Math.sin(now * 0.1 + r);
				cube(p, buffer, (float) c.x, (float) y, (float) c.z, 0.5F * shown, eye, white && fall > 0 || white && age > -40);
			}
		});
		pose.popPose();
		// Smoke and flashes where they arrive. Only a few of them, the eye fills in the rest.
		if (age > 30 && age < 95 && !Minecraft.getInstance().isPaused()) for (int i = 0; i < 5; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, r = age - 30 + RANDOM.nextDouble() * 2;
			double x = middle.x + Math.sin(a) * r, z = middle.z + Math.cos(a) * r;
			double y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
			level.addAlwaysVisibleParticle(i < 2 ? ParticleTypes.EXPLOSION : ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x, y + 0.5, z, 0, 0.09, 0);
		}
	}

	/** A block of TNT as a few plain faces. More than a thousand real models would be too much for one picture. */
	private static void cube(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float z, float h, Vec3 eye, boolean white) {
		int red = white ? 0xFFFFFFFF : 0xFFD0402C, band = white ? 0xFFFFFFFF : 0xFFEDE6DA;
		int bottom = Style.mix(red, 0xFF000000, white ? 0.1F : 0.42F);
		if (eye.y < y) face(p, buffer, x - h, y - h, z - h, x + h, y - h, z - h, x + h, y - h, z + h, x - h, y - h, z + h, bottom);
		else face(p, buffer, x - h, y + h, z - h, x + h, y + h, z - h, x + h, y + h, z + h, x - h, y + h, z + h, red);
		float sx = eye.x > x ? x + h : x - h, sz = eye.z > z ? z + h : z - h;
		for (int i = 0; i < 3; i++) {
			float a = y - h + h * 2 * i / 3, b = a + h * 2 / 3;
			int color = i == 1 ? band : red;
			face(p, buffer, sx, a, z - h, sx, a, z + h, sx, b, z + h, sx, b, z - h, Style.mix(color, 0xFF000000, 0.2F));
			face(p, buffer, x - h, a, sz, x + h, a, sz, x + h, b, sz, x - h, b, sz, Style.mix(color, 0xFF000000, 0.08F));
		}
	}

	private static void face(PoseStack.Pose p, VertexConsumer buffer, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int color) {
		World3D.face(p, buffer, new Vec3(ax, ay, az), new Vec3(bx, by, bz), new Vec3(cx, cy, cz), new Vec3(dx, dy, dz), color);
	}

	// ------------------------------------------------------------------ train

	private static void train(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		Train t = train;
		Vec3 dir = t.dir, side = new Vec3(dir.z, 0, -dir.x);
		float age = now - t.rides;
		int glow = t.gifts ? 0xFFFFD060 : 0xFF58F0D8;
		float rails = Math.min(Style.easeOut((now - t.since) / 16), Style.easeOut((58 - age) / 12));
		if (rails <= 0) return;
		double half = 55, seen = half * rails;
		Vec3 base = t.middle.add(0, 0.06, 0);
		float alarm = age < 0 && !t.gifts ? 0.35F + 0.35F * Mth.sin(now * 0.8F) : 0.3F;
		for (int s = -1; s <= 1; s += 2) {
			Vec3 off = side.scale(s * 0.85);
			Vec3 a = base.add(dir.scale(-seen)).add(off), b = base.add(dir.scale(seen)).add(off);
			World3D.glow(pose, out, camera, a.add(side.scale(0.09)), a.subtract(side.scale(0.09)), b.subtract(side.scale(0.09)), b.add(side.scale(0.09)), glow, glow);
			World3D.glow(pose, out, camera, a.add(side.scale(0.3)), a.subtract(side.scale(0.3)), b.subtract(side.scale(0.3)), b.add(side.scale(0.3)), Style.alpha(glow, 0.3F), Style.alpha(glow, 0.3F));
		}
		for (double k = -seen; k < seen; k += 1.6) {
			Vec3 c = base.add(dir.scale(k));
			World3D.glow(pose, out, camera, c.add(side.scale(1.25)).add(dir.scale(0.16)), c.add(side.scale(1.25)).subtract(dir.scale(0.16)), c.subtract(side.scale(1.25)).subtract(dir.scale(0.16)), c.subtract(side.scale(1.25)).add(dir.scale(0.16)), Style.alpha(glow, 0.45F), Style.alpha(glow, 0.45F));
		}
		// The strip nobody should stand on.
		Vec3 danger = side.scale(1.75), lift = new Vec3(0, 0.02, 0);
		int warn = Style.alpha(t.gifts ? 0xFFFFD060 : 0xFFFF3030, alarm * 0.6F);
		if (age < 44) World3D.glow(pose, out, camera, base.add(dir.scale(-seen)).add(danger).add(lift), base.add(dir.scale(-seen)).subtract(danger).add(lift), base.add(dir.scale(seen)).subtract(danger).add(lift), base.add(dir.scale(seen)).add(danger).add(lift), warn, warn);
		if (age < -4 || age > 50) return;
		double front = -half + 2 * half * age / 44;
		float yaw = (float) Math.toDegrees(Math.atan2(dir.x, dir.z));
		Vec3 nose = t.middle.add(dir.scale(front)).add(0, 0.12 + 0.05 * Math.sin(now * 1.7), 0);
		String coat = t.gifts ? "red_concrete" : "deepslate_tiles", trim = t.gifts ? "gold_block" : "oxidized_copper";
		// Locomotive: boiler, chimney, cabin, cowcatcher, headlight.
		block(pose, out, camera, nose, dir, -2.2, 1.5, coat, 1.7F, 1.7F, 3.6F, yaw);
		World3D.block(pose, out, camera, nose.add(dir.scale(-2.2)).add(0, 1.5, 0), coat, 1.32F, 1.32F, 3.7F, yaw, 0);
		for (int i = 0; i < 3; i++) block(pose, out, camera, nose, dir, -0.9 - i * 1.2, 1.5, trim, 1.8F, 1.8F, 0.16F, yaw);
		block(pose, out, camera, nose, dir, -0.35, 1.5, "black_concrete", 1.3F, 1.3F, 0.16F, yaw);
		block(pose, out, camera, nose, dir, -1.1, 2.8, "polished_blackstone", 0.5F, 1, 0.5F, yaw);
		block(pose, out, camera, nose, dir, -1.1, 3.35, trim, 0.75F, 0.2F, 0.75F, yaw);
		block(pose, out, camera, nose, dir, -4.8, 1.9, coat, 2.2F, 2.6F, 1.8F, yaw);
		block(pose, out, camera, nose, dir, -4.8, 3.3, "polished_blackstone", 2.6F, 0.2F, 2.3F, yaw);
		block(pose, out, camera, nose, dir, -4.8, 2.4, t.gifts ? "glowstone" : "sea_lantern", 2.24F, 0.8F, 0.9F, yaw);
		block(pose, out, camera, nose, dir, 0.05, 0.4, "polished_blackstone", 2, 0.5F, 0.6F, yaw);
		block(pose, out, camera, nose, dir, 0.35, 0.3, trim, 1.4F, 0.35F, 0.5F, yaw);
		Vec3 lamp = nose.add(dir.scale(-0.2)).add(0, 1.6, 0);
		World3D.flare(pose, out, camera, lamp, 1.6F, 0xF0FFFFF0, Style.alpha(glow, 0));
		Vec3 far = lamp.add(dir.scale(16)).add(0, -1, 0);
		if (lamp.distanceTo(camera) > 14) World3D.glow(pose, out, camera, lamp.add(side.scale(0.3)), lamp.subtract(side.scale(0.3)), far.subtract(side.scale(3.5)), far.add(side.scale(3.5)), 0x50FFFFE0, 0x00FFFFE0);
		for (int w = 0; w < 4; w++) wheels(pose, out, camera, nose.add(dir.scale(-1 - w * 1.3)), side, yaw, front, trim);
		for (int car = 0; car < 3; car++) {
			double c = -7.9 - car * 4;
			Vec3 sway = side.scale(0.06 * Math.sin(now * 0.9 + car));
			Vec3 body = nose.add(sway);
			if (t.gifts) {
				block(pose, out, camera, body, dir, c, 0.95, "spruce_planks", 2.1F, 0.7F, 3.3F, yaw);
				String[] paper = {"lime_concrete", "light_blue_concrete", "magenta_concrete", "yellow_concrete"};
				for (int i = 0; i < 4; i++) {
					Vec3 box = body.add(dir.scale(c + (i / 2 * 1.5 - 0.75))).add(side.scale((i % 2 - 0.5) * 0.95)).add(0, 1.75, 0);
					World3D.block(pose, out, camera, box, paper[(i + car) % 4], 0.85F, 0.85F, 0.95F, yaw + i * 7, 0);
					World3D.block(pose, out, camera, box, "red_concrete", 0.88F, 0.88F, 0.2F, yaw + i * 7, 0);
				}
			} else {
				block(pose, out, camera, body, dir, c, 1.8, coat, 2.1F, 2.2F, 3.4F, yaw);
				block(pose, out, camera, body, dir, c, 3, trim, 2.3F, 0.2F, 3.6F, yaw);
				for (int i = -1; i <= 1; i++) block(pose, out, camera, body, dir, c + i, 2.1, "sea_lantern", 2.14F, 0.75F, 0.55F, yaw);
				// Somebody sits at every window.
				for (int i = -1; i <= 1; i++) for (int s = -1; s <= 1; s += 2) World3D.block(pose, out, camera, body.add(dir.scale(c + i)).add(side.scale(s * 1.09)).add(0, 2, 0), "black_concrete", 0.05F, 0.42F, 0.26F, yaw, 0);
			}
			block(pose, out, camera, body, dir, c + 1.95, 0.8, "polished_blackstone", 0.3F, 0.2F, 0.7F, yaw);
			for (int w = -1; w <= 1; w += 2) wheels(pose, out, camera, body.add(dir.scale(c + w * 1.1)), side, yaw, front, trim);
		}
		// Mist and smoke stay behind for a moment.
		ClientLevel level = Minecraft.getInstance().level;
		if (!Minecraft.getInstance().isPaused()) {
			Vec3 chimney = nose.add(dir.scale(-1.1)).add(0, 3.6, 0);
			level.addAlwaysVisibleParticle(t.gifts ? ParticleTypes.FIREWORK : ParticleTypes.SOUL, true, chimney.x, chimney.y, chimney.z, 0, 0.12, 0);
			if (RANDOM.nextInt(2) == 0) level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, chimney.x, chimney.y, chimney.z, 0, 0.1, 0);
			Vec3 low = nose.add(dir.scale(-RANDOM.nextDouble() * 16)).add(side.scale(RANDOM.nextBoolean() ? 1.1 : -1.1));
			if (!t.gifts) level.addAlwaysVisibleParticle(ParticleTypes.SOUL_FIRE_FLAME, true, low.x, low.y + 0.3, low.z, 0, 0.03, 0);
		}
	}

	private static void block(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 nose, Vec3 dir, double along, double y, String id, float sx, float sy, float sz, float yaw) {
		World3D.block(pose, out, camera, nose.add(dir.scale(along)).add(0, y, 0), id, sx, sy, sz, yaw, 0);
	}

	private static void wheels(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 side, float yaw, double way, String trim) {
		float turn = (float) Math.toDegrees(way / 0.42);
		for (int s = -1; s <= 1; s += 2) {
			Vec3 hub = at.add(side.scale(s * 0.95)).add(0, 0.42, 0);
			for (int i = 0; i < 2; i++) World3D.block(pose, out, camera, hub, "polished_blackstone", 0.18F, 0.62F, 0.62F, yaw, turn + i * 45);
			World3D.block(pose, out, camera, hub.add(side.scale(s * 0.06)), trim, 0.14F, 0.5F, 0.12F, yaw, turn);
		}
	}
}
