package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.Glow;
import dev.lockout.client.render.Prism;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.game.Marks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.lockout.events.Prism.*;

/** The prism laser: who shoots, where the light goes, and what is left of those who stood in it. */
public final class PrismView {
	private static final class Laser {
		int state;
		float since, heat;
		/** What it did before that, because light fades and does not just stop */
		int last;

		/** 0 cold, 1 about to go wild */
		float heat(float now) {
			float t = now - since;
			return switch (state) {
				case ON -> Math.min(1, heat + t / FULL);
				case WILD -> 1;
				case HOT -> Math.max(0, 1 - t / COOL);
				default -> Math.max(0, heat - 1.3F * t / FULL);
			};
		}

		boolean shines() {
			return state == ON || state == WILD;
		}
	}

	private record Spot(Vec3 at, float since) {
	}

	/** One piece of somebody who has fallen apart */
	private record Pixel(Vec3 at, Vec3 way, float since, float size, float life, int color) {
	}

	static final CyberGun GUN = new CyberGun("prism", Marks.PRISM, new Vector3f(-0.2F, -3.4F, -4.6F), new Vector3f(0.4F, -3.2F, 9.8F), new Vector3f(0, 2.6F, 24.5F)) {
		@Override
		void parts(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f gun, Hold h) {
			float now = EventView.now(), heat = h.heat(), shake = heat > 0.6F && !EventView.calm() ? (heat - 0.6F) * 0.28F : 0;
			if (shake > 0) gun = new Matrix4f(gun).translate(Mth.sin(now * 7.1F) * shake, Mth.sin(now * 9.3F + 1) * shake, 0);
			part(pose, out, light, gun, 0, false, -1);
			part(pose, out, light, gun, 1, true, Style.mix(0xFFA8A8B4, 0xFFFFFFFF, Math.min(1, heat * 2 + 0.25F + 0.25F * Mth.sin(now * 0.12F))));
			// The glass hangs in the air, turns, and turns like mad as soon as light goes through it.
			float spin = EventView.calm() ? now * 0.02F : now * 0.05F + turned, size = 1 + 0.08F * Mth.sin(now * 0.1F) + 0.22F * heat;
			part(pose, out, light, new Matrix4f(gun).translate(0, 2.6F, 24.5F).rotateZ(spin).scale(size, size, size), 2, true, Style.mix(0xFFD0D0E0, 0xFFFFFFFF, heat));
			for (int s = -1; s <= 1; s += 2) part(pose, out, light, new Matrix4f(gun).translate(s * 1.2F, 4.6F, -7).rotateZ(-s * (0.25F + 0.9F * heat)).scale(s, 1, 1), 3, false, -1);
			if (shining > 0) flare(pose, out, gun, shining * (0.85F + 0.15F * Mth.sin(now * 3)));
		}

		@Override
		float aim(Player p) {
			return 0;
		}

		@Override
		float heat(Player p) {
			Laser l = LASERS.get(p.getId());
			shining = l == null ? 0 : glows(l, EventView.now());
			return l == null ? 0 : l.heat(EventView.now());
		}
	};
	private static final Map<Integer, Laser> LASERS = new HashMap<>();
	private static final List<Spot> SPOTS = new ArrayList<>();
	private static final List<Pixel> PIXELS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static final int[] NEON = {0xFFFF2FB4, 0xFF22E6FF, 0xFF8A4BFF, 0xFFFFD0F2, 0xFFD4FBFF};
	/** How far the glass in the own hands has turned */
	private static float turned, wild;
	/** Whether the gun that is drawn right now shoots, for the light around its glass */
	private static float shining;
	private static boolean pressed;
	/** Ticks until the light is gone after the trigger is released, and blocks that its tip flies in a tick */
	private static final float FADE = 5, FAST = 13;

	private PrismView() {
	}

	static void clear() {
		LASERS.clear();
		SPOTS.clear();
		PIXELS.clear();
		pressed = false;
		wild = 0;
		Prism.close();
	}

	static boolean any() {
		return !LASERS.isEmpty() || !SPOTS.isEmpty() || !PIXELS.isEmpty() || GUN.holds(Minecraft.getInstance().player);
	}

	/** How bright the glass is, 0 to about 2 */
	private static float glows(Laser l, float now) {
		float t = now - l.since;
		return switch (l.state) {
			case ON -> (0.55F + 0.35F * l.heat(now)) * Math.min(1, t / 2) + 0.5F * (float) Math.exp(-t * 0.5);
			case WILD -> t < GATHER ? 0.9F + 0.9F * t / GATHER : 1.1F + 0.8F * (float) Math.exp((GATHER - t) * 0.3);
			default -> l.last == ON || l.last == WILD ? 0.9F * Math.max(0, 1 - t / 8) : 0;
		};
	}

	/** Light around the glass, drawn together with the gun. */
	private static void flare(PoseStack pose, SubmitNodeCollector out, Matrix4f gun, float strong) {
		Vector3f at = gun.transformPosition(new Vector3f(0, 2.6F, 24.5F)).div(16);
		out.order(30).submitCustomGeometry(pose, Glow.TYPE, (p, b) -> {
			for (int ring = 0; ring < 2; ring++) {
				float r = (ring == 0 ? 0.22F : 0.6F) * strong;
				int in = Style.alpha(ring == 0 ? 0xFFFFFFFF : 0xFFFF4AC0, ring == 0 ? 0.9F : 0.45F), edge = Style.alpha(ring == 0 ? 0xFFFF4AC0 : 0xFF22E6FF, 0);
				for (int i = 0; i < 20; i++) {
					double a = Math.PI * 2 * i / 20, c = Math.PI * 2 * (i + 1) / 20;
					b.addVertex(p, at.x, at.y, at.z).setColor(in);
					b.addVertex(p, at.x + (float) Math.cos(a) * r, at.y + (float) Math.sin(a) * r, at.z).setColor(edge);
					b.addVertex(p, at.x + (float) Math.cos(c) * r, at.y + (float) Math.sin(c) * r, at.z).setColor(edge);
					b.addVertex(p, at.x, at.y, at.z).setColor(in);
				}
			}
		});
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		if (what.equals("prism_state")) {
			Laser l = LASERS.computeIfAbsent(tag.getIntOr("entity", 0), id -> new Laser());
			int state = tag.getIntOr("state", 0);
			if (state == l.state && state != OFF) return true;
			l.last = l.state;
			l.state = state;
			l.since = now;
			l.heat = tag.getFloatOr("heat", 0);
			if (Minecraft.getInstance().level.getEntity(tag.getIntOr("entity", 0)) instanceof Player p) {
				String sound = state == ON ? "prism.on" : state == WILD ? "prism.wild" : state == HOT ? "prism.hot" : l.last == ON ? "prism.off" : null;
				if (sound != null) HardwareView.play(p, sound, state == WILD ? 2 : 1, 1);
			}
			return true;
		}
		if (!what.equals("prism_gone")) return false;
		Vec3 at = EventView.point(tag);
		float wide = tag.getFloatOr("wide", 0.6F), tall = tag.getFloatOr("tall", 1.8F);
		// As many cubes as fit in there, but not more than one can see.
		float size = Math.max(0.11F, (float) Math.cbrt(wide * wide * tall / 260));
		for (float y = size / 2; y < tall; y += size) for (float x = size / 2; x < wide; x += size) for (float z = size / 2; z < wide; z += size) {
			if (PIXELS.size() > 1500) break;
			boolean shell = Math.min(Math.min(x, wide - x), Math.min(z, wide - z)) < size;
			if (!shell && RANDOM.nextInt(4) > 0) continue;
			Vec3 from = at.add(x - wide / 2, y, z - wide / 2), out = new Vec3(x - wide / 2, 0, z - wide / 2);
			// It starts at the feet and climbs.
			PIXELS.add(new Pixel(from, out.scale(0.05 + RANDOM.nextDouble() * 0.12).add(RANDOM.nextGaussian() * 0.012, 0.03 + RANDOM.nextDouble() * 0.09, RANDOM.nextGaussian() * 0.012), now + y / tall * 7 + RANDOM.nextFloat() * 3, size, 14 + RANDOM.nextInt(22), NEON[RANDOM.nextInt(NEON.length)]));
		}
		Minecraft.getInstance().level.playLocalSound(at.x, at.y + 1, at.z, HardwareView.sound("prism.gone"), net.minecraft.sounds.SoundSource.PLAYERS, 1.2F, 0.9F + RANDOM.nextFloat() * 0.25F, false);
		return true;
	}

	static void tick(ClientLevel level) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer me = client.player;
		float now = EventView.now();
		boolean wants = me != null && EventView.active("prism") && GUN.holds(me) && me.isAlive() && !me.isSpectator() && client.gui.screen() == null && client.options.keyAttack.isDown() && !CameraRig.onStage();
		if (wants != pressed) {
			pressed = wants;
			if (EventView.active("prism")) ClientMatch.send("event", "prism", wants ? 1 : 0);
		}
		LASERS.entrySet().removeIf(e -> !(level.getEntity(e.getKey()) instanceof Player) || e.getValue().state == OFF && now - e.getValue().since > FULL || now < e.getValue().since - 5);
		SPOTS.removeIf(s -> now - s.since > 50 || now < s.since - 5);
		PIXELS.removeIf(p -> now - p.since > p.life || now < p.since - 40);
		LASERS.forEach((id, l) -> {
			Player p = (Player) level.getEntity(id);
			if (!l.shines()) return;
			int state = l.state;
			boolean gathers = l.state == WILD && now - l.since < GATHER;
			HardwareView.Loop hum = gathers ? null : HardwareView.loop(p, l.state == WILD ? "prism.rage" : "prism.loop", l.state == WILD ? 1.2F : 0.8F, () -> LASERS.get(id) == l && l.state == state);
			if (hum != null) hum.tone = l.state == WILD ? 1 : 0.8F + 0.6F * l.heat(now) * l.heat(now);
			if (!gathers) for (var part : way(level, p, p.getEyePosition(), p.getLookAngle(), l.state == WILD ? 0 : BOUNCES, REACH)) if (part.normal() != null) SPOTS.add(new Spot(part.to(), now));
			while (SPOTS.size() > Prism.MARKS) SPOTS.removeFirst();
			if (gathers) {
				if (p == me) EventCamera.shake(0.1F);
			} else if (p == me && l.state == WILD) {
				// It pushes. Whoever shoots at the ground flies.
				Vec3 look = me.getLookAngle();
				me.setDeltaMovement(me.getDeltaMovement().add(look.x * -0.035, look.y * -0.115, look.z * -0.035));
				EventCamera.shake(0.35F);
			} else if (l.state == WILD && me != null) EventCamera.shake((float) Math.clamp(0.4 - me.distanceTo(p) / 60, 0, 0.3));
		});
		if (LASERS.isEmpty() && SPOTS.isEmpty() && !GUN.holds(me)) Prism.close();
	}

	static void frame(float seconds) {
		Laser l = Minecraft.getInstance().player == null ? null : LASERS.get(Minecraft.getInstance().player.getId());
		float heat = l == null ? 0 : l.heat(EventView.now());
		turned = (turned + seconds * (l != null && l.shines() ? 9 + 26 * heat : 14 * heat)) % (Mth.TWO_PI * 100);
		wild = Mth.approach(wild, l != null && l.state == WILD ? 1 : 0, seconds * 5);
	}

	static float zoom() {
		return EventView.calm() ? 1 : 1 + 0.13F * Style.easeInOut(wild);
	}

	/** All the light at once. */
	public static void picture(Matrix4f projection, Matrix4f lens, Matrix4f view, Vec3 camera) {
		if (LASERS.isEmpty() && SPOTS.isEmpty() || !ClientMatch.present || !ClientMatch.isEvents() || RailgunView.filming()) return;
		Minecraft client = Minecraft.getInstance();
		float now = EventView.now(), partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true), dark = 0;
		List<Prism.Beam> beams = new ArrayList<>();
		for (var e : LASERS.entrySet()) {
			Laser l = e.getValue();
			float since = now - l.since;
			boolean fades = !l.shines() && since < FADE && (l.last == ON || l.last == WILD);
			if (!l.shines() && !fades || !(client.level.getEntity(e.getKey()) instanceof Player p) || p.distanceToSqr(camera) > 160 * 160) continue;
			boolean me = p == client.player, first = me && client.options.getCameraType().isFirstPerson() && CameraRig.shot() == null, wild = (fades ? l.last : l.state) == WILD;
			Vec3 eye = p.getEyePosition(partial), look = p.getViewVector(partial), tip;
			if (first) {
				// The hands are drawn with another lens than the world.
				Vector3f t = GUN.tip;
				float hand = (float) Math.tan(Math.toRadians(35)), x = t.x / -t.z / hand, y = t.y / -t.z / hand, far = 0.9F;
				Vector3f v = view.invert(new Matrix4f()).transformDirection(new Vector3f(x / lens.m11() * far, y / lens.m11() * far, -far));
				tip = camera.add(v.x, v.y, v.z);
			} else {
				Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize();
				tip = eye.add(look.scale(1.35)).add(side.scale(0.22)).add(0, -0.32, 0);
			}
			float fade = fades ? 1 - since / FADE : 1, heat = l.heat(now), size, hue = wild ? now * 0.02F % 1 : 0.02F, reach = 1000;
			fade *= fade;
			if (wild) {
				float t = since - GATHER;
				if (t < 0 && !fades) {
					// It gets as thin as a thread, then it breaks loose.
					size = Mth.lerp(Style.easeInOut(1 + t / GATHER), 0.08F, 0.012F);
					dark = Math.max(dark, 0.12F + 0.43F * (1 + t / GATHER));
					add(beams, way(client.level, p, eye, look, BOUNCES, REACH), tip, size, 0.02F, 0.14F, 1000);
					continue;
				}
				float in = fades ? 1 : 1 - (float) Math.exp(-t * 0.9);
				size = 0.30F * in * (1 + 0.9F * (fades ? 0 : (float) Math.exp(-t * 0.35))) * (1 + 0.06F * Mth.sin(now * 2.7F)) * fade;
				dark = Math.max(dark, 0.50F * fade * (float) Math.clamp(1.4 - p.distanceToSqr(camera) / 3600, 0, 1));
				if (!fades) reach = t * 24;
				for (int i = 0; i < SPLIT; i++) add(beams, way(client.level, p, eye, turned(look, i, client.level.getGameTime() + partial), 2, REACH / 2), tip, 0.045F * in * fade, i / (float) SPLIT, 0.1F, reach);
			} else {
				size = (0.032F + 0.04F * heat) * fade * (1 + (fades ? 0 : 0.8F * (float) Math.exp(-since * 0.5)));
				dark = Math.max(dark, 0.12F * heat * fade);
				if (!fades) reach = 2 + since * FAST;
			}
			add(beams, way(client.level, p, eye, look, wild ? 0 : BOUNCES, REACH), tip, size, hue, wild ? 0 : 0.14F, reach);
		}
		if (beams.isEmpty() && SPOTS.isEmpty()) return;
		beams.sort(java.util.Comparator.comparingDouble(b -> -b.size() * 1000 + Math.min(b.from().distanceToSqr(camera), b.to().distanceToSqr(camera))));
		Prism.draw(client.gameRenderer.mainRenderTarget(), projection, lens, view, camera, beams, SPOTS.stream().map(s -> new Prism.Mark(s.at, (now - s.since) / 20)).toList(), EventView.calm() ? dark * 0.5F : dark, now / 20 % 1000);
	}

	/** @param reach how many blocks of it one can see already */
	private static void add(List<Prism.Beam> to, List<dev.lockout.events.Prism.Part> way, Vec3 tip, float size, float hue, float step, float reach) {
		for (int i = 0; i < way.size() && reach > 0; i++) {
			var part = way.get(i);
			Vec3 from = i == 0 ? tip : part.from(), end = part.to();
			double len = end.distanceTo(from);
			boolean all = len <= reach;
			if (!all) end = from.lerp(end, reach / len);
			reach -= (float) len;
			to.add(new Prism.Beam(from, end, size * (1 - 0.07F * i), (hue + step * i) % 1, all && part.normal() != null));
		}
	}

	/** Those who have fallen apart: small cubes that fly up and get smaller. */
	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		if (PIXELS.isEmpty()) return;
		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			for (Pixel x : PIXELS) {
				float t = Math.max(0, now - x.since), old = t / x.life;
				if (old >= 1) continue;
				double h = x.size * 0.5 * (1 - old * old), slow = (1 - Math.exp(-t * 0.09)) / 0.09;
				Vec3 m = x.at.add(x.way.x * slow, x.way.y * t * (0.6 + old), x.way.z * slow);
				int color = Style.mix(t <= 0 ? 0xFFFFFFFF : x.color, 0xFFFFFFFF, Math.max(0, 1 - t / 4) * 0.8F);
				Vec3[] c = new Vec3[8];
				for (int i = 0; i < 8; i++) c[i] = m.add((i & 1) == 0 ? -h : h, (i & 2) == 0 ? -h : h, (i & 4) == 0 ? -h : h);
				World3D.outside(p, b, m, c[0], c[1], c[3], c[2], color);
				World3D.outside(p, b, m, c[4], c[5], c[7], c[6], color);
				World3D.outside(p, b, m, c[0], c[1], c[5], c[4], Style.mix(color, 0xFF000000, 0.3F));
				World3D.outside(p, b, m, c[2], c[3], c[7], c[6], Style.mix(color, 0xFFFFFFFF, 0.3F));
				World3D.outside(p, b, m, c[0], c[2], c[6], c[4], Style.mix(color, 0xFF000000, 0.15F));
				World3D.outside(p, b, m, c[1], c[3], c[7], c[5], Style.mix(color, 0xFF000000, 0.15F));
			}
		});
		pose.popPose();
	}

	static void hints(List<EventKeys.Hint> list) {
		if (GUN.holds(Minecraft.getInstance().player)) list.add(new EventKeys.Hint(Minecraft.getInstance().options.keyAttack, "prism"));
	}

	/** Next to the hotbar: how close it is to losing control. */
	static boolean draw(Draw d, EventView.Live live) {
		if (!live.id().equals("prism")) return false;
		LocalPlayer p = Minecraft.getInstance().player;
		if (CameraRig.onStage() || !GUN.holds(p) || RailgunView.filming()) return true;
		Laser l = LASERS.get(p.getId());
		float now = EventView.now(), heat = l == null ? 0 : l.heat(now), x = d.width() / 2F + 97, y = d.height() - 9;
		boolean mad = l != null && l.state == WILD, hot = l != null && l.state == HOT;
		for (int i = 0; i < 8; i++) {
			float full = Math.clamp(heat * 8 - i, 0, 1);
			d.rect(x + i * 5, y - 6, 4, 7, 0x90000000);
			int color = mad ? NEON[(int) (now * 0.7F + i) % 3] : hot ? 0xFF7A8090 : Style.mix(0xFF22E6FF, 0xFFFF2FB4, i / 7F);
			if (full > 0) d.rect(x + i * 5, y + 1 - 7 * full, 4, 7 * full, color);
		}
		if (mad) d.centeredShadowed(Component.translatable("event.lockout.prism.wild"), d.width() / 2F, d.height() * 0.24F, 1.6F, NEON[(int) (now * 0.5F) % 3]);
		return true;
	}
}
