package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Hero;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** What belongs to a hero besides the skin: the thing on the back of Iron Man, capes, ears, teeth. Drawn in the space of the body, so it always sits right. */
final class HeroProps {
	private static final int RED = 0xFFA81C20, DARK = 0xFF46484F, STEEL = 0xFF8C909A, GOLD = 0xFFDCA838, LIGHT = LightCoordsUtil.FULL_BRIGHT;

	private HeroProps() {
	}

	static void draw(HeroView.Figure f, HeroBody.Rig rig, PoseStack pose, SubmitNodeCollector out, int light, int overlay, float now, float grown) {
		if (grown < 1) change(f, rig, pose, out, light, now, grown);
		if (grown < 0.55F) return;
		float in = Style.easeBack(Math.min(1, (grown - 0.55F) / 0.4F));
		switch (f.hero) {
			case IRON -> iron(f, rig, pose, out, light, now, in);
			case BATMAN -> {
				out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> ears(p, b, rig, in, light));
				float wings = wings(f, now);
				if (wings < 0.98F) cape(f, rig, pose, out, light, overlay, now, in * (1 - wings), 9.4F, 14.5F, 21);
				if (wings > 0.02F) wings(f, rig, pose, out, light, now, wings * in);
			}
			case SUPERMAN -> cape(f, rig, pose, out, light, overlay, now, in, 9.2F, 12.5F, 19);
			case ANT -> out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
				for (int s = -1; s <= 1; s += 2) {
					// Two thin feelers and the little case on the back.
					Matrix4f at = new Matrix4f(rig.head).translate(s * 2.4F, -8, -1).rotateX(-0.5F + 0.06F * Mth.sin(now * 0.5F + s)).rotateZ(s * 0.32F);
					HeroBody.plate(p, b, at, -0.25F, -4.6F * in, -0.25F, 0.25F, 0, 0.25F, STEEL, light);
					HeroBody.plate(p, b, at, -0.5F, -5.3F * in, -0.5F, 0.5F, -4.4F * in, 0.5F, 0xFFE0473C, LIGHT);
				}
				HeroBody.plate(p, b, rig.chest, -2, 1.5F, 2, 2, 7.5F, 2 + 1.3F * in, DARK, light);
			});
			case VENOM -> venom(f, rig, pose, out, light, now, in);
			default -> {
			}
		}
		hands(f, rig, pose, out, light, now);
	}

	// ------------------------------------------------------------------ the change

	/** Each of them comes with something of its own. */
	private static void change(HeroView.Figure f, HeroBody.Rig rig, PoseStack pose, SubmitNodeCollector out, int light, float now, float t) {
		if (t <= 0 || f.gone >= 0) return;
		RandomSource r = RandomSource.create(f.id.hashCode());
		switch (f.hero) {
			case IRON -> out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
				// Plates fly in from everywhere and close with a click.
				Matrix4f[] parts = {rig.chest, rig.right.upper(), rig.left.upper(), rig.rightLeg.upper(), rig.leftLeg.upper(), rig.head, rig.chest, rig.right.lower(4), rig.left.lower(4), rig.rightLeg.lower(6), rig.leftLeg.lower(6)};
				for (int i = 0; i < 26; i++) {
					float begin = r.nextFloat() * 0.62F, k = Math.clamp((t - begin) / 0.26F, 0, 1);
					Vector3f far = new Vector3f(r.nextFloat() - 0.5F, r.nextFloat() - 0.6F, r.nextFloat() - 0.5F).normalize(34);
					float w = 2 + r.nextInt(3), h = 2 + r.nextInt(3), y = r.nextFloat() * 7, x = r.nextFloat() * 3 - 1.5F, side = r.nextBoolean() ? 1 : -1, spin = r.nextFloat() * 9;
					if (k <= 0 || k >= 1 && t > begin + 0.34F) continue;
					float away = (1 - k) * (1 - k);
					Matrix4f at = new Matrix4f().translation(far.x * away, far.y * away, far.z * away).mul(parts[i % parts.length]).translate(x, y, side * 2.6F).rotateY(spin * away).rotateX(spin * away * 0.7F);
					HeroBody.plate(p, b, at, -w / 2, -h / 2, -0.4F, w / 2, h / 2, 0.4F, i % 3 == 0 ? GOLD : RED, k >= 1 ? LIGHT : light);
				}
			});
			case HULK, SUPERMAN, BATMAN -> {
				// What one wore before does not survive it.
				if (t < 0.62F) return;
				float k = (t - 0.62F) / 0.38F;
				int cloth = f.is(Hero.HULK) ? 0xFF7A6A58 : f.is(Hero.BATMAN) ? 0xFF14161E : 0xFFB8C4D8;
				out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
					for (int i = 0; i < 26; i++) {
						Vector3f way = new Vector3f(r.nextFloat() - 0.5F, -r.nextFloat() * 0.6F, r.nextFloat() - 0.5F).normalize();
						float fast = 18 + r.nextFloat() * 26, y = r.nextFloat() * 20, spin = r.nextFloat() * 12, size = (1.5F + r.nextFloat() * 2) * (1 - k * 0.7F);
						Matrix4f at = new Matrix4f().translation(way.x * (4 + fast * k), y + way.y * fast * k + 26 * k * k, way.z * (3 + fast * k)).rotateXYZ(spin * k, spin * 0.7F * k, spin * 0.4F);
						HeroBody.plate(p, b, at, -size, -size * 0.7F, -0.12F, size, size * 0.7F, 0.12F, i % 3 == 0 ? Style.mix(cloth, 0xFF000000, 0.3F) : cloth, light);
					}
				});
			}
			case VENOM -> out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
				// Threads climb up from the ground and close around the body.
				for (int i = 0; i < 14; i++) {
					double a = r.nextDouble() * Math.PI * 2, from = r.nextDouble() * 0.5;
					float k = (float) Math.clamp((t - from) / 0.4, 0, 1), over = (float) Math.clamp((t - from - 0.4) / 0.2, 0, 1);
					if (k <= 0 || over >= 1) continue;
					Vector3f before = null;
					for (int n = 0; n <= 12; n++) {
						double s = n / 12.0 * k, turn = a + s * 3.2, wide = 13 * (1 - s) * (1 - s) + 5;
						Vector3f at = new Vector3f((float) (Math.cos(turn) * wide), (float) (24 - s * 26), (float) (Math.sin(turn) * wide));
						if (before != null) rod(p, b, before, at, 1.1F * (1 - over) * (1.2F - (float) s), 0xFF14141C, light);
						before = at;
					}
				}
			});
			default -> {
			}
		}
	}

	/** A square rod between two places. */
	static void rod(PoseStack.Pose p, VertexConsumer b, Vector3f from, Vector3f to, float half, int color, int light) {
		Vector3f way = new Vector3f(to).sub(from);
		float long_ = way.length();
		if (long_ < 0.01F || half <= 0.01F) return;
		way.div(long_);
		Vector3f side = Math.abs(way.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0).cross(way).normalize(), up = new Vector3f(way).cross(side).normalize();
		Vector3f[] a = new Vector3f[4], c = new Vector3f[4];
		for (int i = 0; i < 4; i++) {
			float s = i == 0 || i == 3 ? -half : half, u = i < 2 ? -half : half;
			Vector3f off = new Vector3f(side).mul(s).add(new Vector3f(up).mul(u));
			a[i] = new Vector3f(from).add(off);
			c[i] = new Vector3f(to).add(off);
		}
		for (int i = 0; i < 4; i++) HeroBody.quad(p, b, a[i], c[i], c[(i + 1) % 4], a[(i + 1) % 4], color, light);
	}

	// ------------------------------------------------------------------ Iron Man

	private static void iron(HeroView.Figure f, HeroBody.Rig rig, PoseStack pose, SubmitNodeCollector out, int light, float now, float in) {
		boolean flies = f.flies(), fast = f.mode.equals("fly_fast"), thrust = f.acts("iron_thrust", now) || f.act.startsWith("iron_roll") && now < f.actSince + f.actTicks;
		float open = flies || thrust ? Style.easeBack(Math.min(1, (now - (thrust && !flies ? f.actSince : f.modeSince)) / 5)) : 0;
		boolean loads = f.acts("iron_missiles", now), beams = f.acts("iron_charge", now) || f.acts("iron_beam", now);
		float hatch = loads ? Math.min(1, (now - f.actSince) / 3) * Math.min(1, (f.actSince + f.actTicks - now) / 4) : 0;
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			Matrix4f back = new Matrix4f(rig.chest).translate(0, 0, 2.1F * (0.4F + 0.6F * rig.build[0])).scale(1, 1, in);
			HeroBody.plate(p, b, back, -2.6F, 1, 0, 2.6F, 8.6F, 1.1F, DARK, light);
			HeroBody.plate(p, b, back, -1.1F, 1.6F, 1.1F, 1.1F, 7.6F, 1.7F, RED, light);
			for (int s = -1; s <= 1; s += 2) {
				HeroBody.plate(p, b, back, s * 2.3F - 1, 1.8F, 0.4F, s * 2.3F + 1, 7.8F, 1.9F, RED, light);
				HeroBody.plate(p, b, back, s * 2.3F - 0.75F, 7.8F, 0.55F, s * 2.3F + 0.75F, 9.4F, 1.75F, STEEL, light);
				// Two flaps on each side that open for the way out.
				Matrix4f flap = new Matrix4f(back).translate(s * 3.3F, 2.2F, 1).rotateZ(s * -1.15F * open).rotateY(s * 0.4F * open);
				HeroBody.plate(p, b, flap, -0.2F, 0, -0.9F, 0.2F, 5.4F, 0.9F, GOLD, light);
				// Shoulders with room for three small ones each.
				Matrix4f shoulder = new Matrix4f((s < 0 ? rig.right : rig.left).upper()).translate(s * rig.build[1], -2.3F, 0);
				HeroBody.plate(p, b, new Matrix4f(shoulder).translate(-1.7F * s, 0, 0).rotateZ(-1.5F * hatch * s), Math.min(0, 3.4F * s), -0.5F, -1.8F, Math.max(0, 3.4F * s), 0.1F, 1.8F, RED, light);
				if (hatch > 0.3F) for (int i = -1; i <= 1; i++) HeroBody.plate(p, b, shoulder, s * 0.2F - 0.35F, -1.1F * hatch, i * 1.1F - 0.35F, s * 0.2F + 0.35F, 0, i * 1.1F + 0.35F, STEEL, light);
				// Brakes on the calves.
				Matrix4f calf = new Matrix4f((s < 0 ? rig.rightLeg : rig.leftLeg).lower(6)).translate(0, 1.4F, 2.1F).rotateX(0.9F * open);
				HeroBody.plate(p, b, calf, -1.2F, 0, 0, 1.2F, 2.6F, 0.35F, GOLD, light);
			}
		});
		if (open > 0.1F) {
			float long_ = (fast || thrust ? 13 : 6) * (0.8F + 0.2F * Mth.sin(now * 5.3F) + 0.1F * Mth.sin(now * 8.1F));
			for (int s = -1; s <= 1; s += 2) {
				Matrix4f back = new Matrix4f(rig.chest).translate(s * 2.3F, 9.4F, 3.2F);
				flame(pose, out, back, 1.1F, long_, open);
				flame(pose, out, (s < 0 ? rig.rightLeg : rig.leftLeg).end(6, 6), 1.3F, long_ * 0.9F, open);
			}
		}
		float chest = beams ? 1.6F + 0.4F * Mth.sin(now * 2) : 0.75F + 0.08F * Mth.sin(now * 0.12F);
		Glows.dot(pose, out, HeroBody.point(rig.chest, 0, 3.2F, -2.5F), 0.11F * chest * in, beams ? 0xE0C8F6FF : 0x5090E8FF);
	}

	/** Blue inside, orange outside, and shorter the closer to the end. */
	private static void flame(PoseStack pose, SubmitNodeCollector out, Matrix4f at, float wide, float long_, float strong) {
		out.order(30).submitCustomGeometry(pose, dev.lockout.client.render.Glow.TYPE, (p, b) -> {
			for (int i = 0; i < 2; i++) {
				float w = wide * (i == 0 ? 1 : 0.55F), l = long_ * (i == 0 ? 1 : 0.6F);
				int from = Style.alpha(i == 0 ? 0xFFFF9A3C : 0xFFD8F4FF, 0.85F * strong), to = i == 0 ? 0x00FF4A10 : 0x0060B0FF;
				for (int k = 0; k < 4; k++) {
					double a = k * Math.PI / 4;
					float x = (float) Math.cos(a) * w, z = (float) Math.sin(a) * w;
					Vector3f[] c = {new Vector3f(-x, 0, -z), new Vector3f(x, 0, z), new Vector3f(x * 0.3F, l, z * 0.3F), new Vector3f(-x * 0.3F, l, -z * 0.3F)};
					for (Vector3f v : c) at.transformPosition(v).div(16);
					for (int n = 0; n < 8; n++) {
						int m = n < 4 ? n : 7 - n;
						b.addVertex(p, c[m].x, c[m].y, c[m].z).setColor(m < 2 ? from : to);
					}
				}
			}
		});
	}

	/** Lights and blades in the hands, for the body and for the own eyes. */
	static void hands(HeroView.Figure f, HeroBody.Rig rig, PoseStack pose, SubmitNodeCollector out, int light, float now) {
		float age = now - f.actSince;
		if (f.is(Hero.IRON)) {
			boolean fly = f.flies();
			for (int i = 0; i < 2; i++) {
				boolean left = i == 1;
				float shine = f.acts(left ? "iron_shot_l" : "iron_shot_r", now) ? Math.max(0, 1 - age / 7) : f.acts("iron_lift", now) && !left ? 1 : fly && f.mode.equals("fly") ? 0.45F : 0;
				if (shine > 0) Glows.dot(pose, out, HeroBody.point(rig.hand(left), 0, 0.8F, 0), 0.07F + 0.16F * shine, Style.alpha(0xFFBDF3FF, 0.35F + 0.6F * shine));
			}
		}
		if (f.is(Hero.BATMAN) && (f.act.startsWith("bat_slice") || f.act.startsWith("bat_tap") || f.acts("bat_bat", now)) && now < f.actSince + f.actTicks) out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> blade(p, b, new Matrix4f(rig.hand(false)).translate(0, 1, 0), 0.8F, light));
		if (f.is(Hero.VENOM)) out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			// Claws, longer while they are used.
			float long_ = f.act.startsWith("venom_") && now < f.actSince + f.actTicks ? 3.4F : 1.6F;
			for (int i = 0; i < 2; i++) for (int k = -1; k <= 1; k++) {
				Matrix4f at = new Matrix4f(rig.hand(i == 1)).translate(k * 1.5F, 0.4F, -1.2F).rotateX(-0.25F);
				spike(p, b, at, 0.45F, long_, 0xFFE8ECF4, light);
			}
		});
	}

	static void spike(PoseStack.Pose p, VertexConsumer b, Matrix4f at, float half, float long_, int color, int light) {
		Vector3f tip = at.transformPosition(new Vector3f(0, long_, 0));
		Vector3f[] c = {new Vector3f(-half, 0, -half), new Vector3f(half, 0, -half), new Vector3f(half, 0, half), new Vector3f(-half, 0, half)};
		for (Vector3f v : c) at.transformPosition(v);
		for (int i = 0; i < 4; i++) HeroBody.quad(p, b, c[i], c[(i + 1) % 4], tip, tip, color, light);
	}

	/** The thing with the two wings, flat, about ten pixels wide. */
	static void blade(PoseStack.Pose p, VertexConsumer b, Matrix4f at, float size, int light) {
		int[][] shape = {{0, 2, 1, 3}, {1, 3, 1, 3}, {2, 5, 0, 2}, {3, 6, -1, 1}, {4, 7, -2, 0}};
		for (int s = -1; s <= 1; s += 2) for (int i = 0; i < shape.length; i++) {
			float x0 = i * size, x1 = (i + 1) * size, y0 = shape[i][2] * size * 0.7F, y1 = (shape[i][2] + 1.7F) * size * 0.7F;
			HeroBody.plate(p, b, at, Math.min(s * x0, s * x1), y0, -0.18F, Math.max(s * x0, s * x1), y1, 0.18F, i == 4 ? 0xFF9AA4B8 : 0xFF1C1F2A, light);
		}
	}

	// ------------------------------------------------------------------ capes

	private static void ears(PoseStack.Pose p, VertexConsumer b, HeroBody.Rig rig, float in, int light) {
		for (int s = -1; s <= 1; s += 2) {
			HeroBody.plate(p, b, rig.head, Math.min(s * 2.4F, s * 4.3F), -8.5F - 2.3F * in, -2.6F, Math.max(s * 2.4F, s * 4.3F), -8.2F, -0.8F, 0xFF1A1C26, light);
			HeroBody.plate(p, b, rig.head, Math.min(s * 3.1F, s * 4.2F), -8.5F - 4 * in, -2.2F, Math.max(s * 3.1F, s * 4.2F), -8.5F - 2.2F * in, -1.1F, 0xFF1A1C26, light);
		}
	}

	/** Hangs from the shoulders. Every piece has its own angle, so it swings after the body. */
	private static void cape(HeroView.Figure f, HeroBody.Rig rig, PoseStack pose, SubmitNodeCollector out, int light, int overlay, float now, float in, float top, float low, float long_) {
		if (in <= 0.02F) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		int n = f.cape.length;
		// On a body that leans forward it still hangs down.
		float lean = Math.clamp(rig.pose[HeroPose.TO], -30, 80) * (f.flies() ? 0 : 0.9F);
		Vector3f[][] rows = new Vector3f[n + 1][5];
		Vector3f[][] inner = new Vector3f[n + 1][5];
		float y = 0, z = 0, side = Mth.lerp(partial, f.capeSideBefore, f.capeSide) * 0.05F;
		float back = 2 * (0.4F + 0.6F * rig.build[0]) + 0.6F;
		for (int i = 0; i <= n; i++) {
			float s = i / (float) n, half = Mth.lerp(s, top, low) / 2;
			for (int k = 0; k < 5; k++) {
				float u = k / 4F * 2 - 1, fold = (float) Math.cos(u * 7 + now * 0.05F) * 0.45F * s + (1 - u * u) * -0.5F * s;
				Vector3f at = new Vector3f(u * half + side * i, y, back + z + fold - Math.abs(u) * (i == 0 ? 0.7F : 0));
				inner[i][k] = rig.chest.transformPosition(new Vector3f(at).add(0, 0, -0.35F));
				rows[i][k] = rig.chest.transformPosition(at);
			}
			if (i == n) break;
			float a = (float) Math.toRadians(Math.clamp(Mth.lerp(partial, f.capeBefore[i], f.cape[i]) - lean, -4, 170)), step = long_ / n * in;
			y += Mth.cos(a) * step;
			z += Mth.sin(a) * step;
		}
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(Lockout.id("textures/entity/hero/" + f.hero.key() + "_cape.png")), (p, b) -> {
			for (int i = 0; i < n; i++) for (int k = 0; k < 4; k++) {
				float u0 = k / 8F, u1 = (k + 1) / 8F, v0 = i / (float) n, v1 = (i + 1) / (float) n;
				cloth(p, b, rows[i][k + 1], rows[i][k], rows[i + 1][k], rows[i + 1][k + 1], u1, u0, v0, v1, light, overlay);
				cloth(p, b, inner[i][k], inner[i][k + 1], inner[i + 1][k + 1], inner[i + 1][k], 0.5F + u0, 0.5F + u1, v0, v1, light, overlay);
			}
			for (int i = 0; i < n; i++) for (int k = 0; k <= 4; k += 4) cloth(p, b, rows[i][k], inner[i][k], inner[i + 1][k], rows[i + 1][k], 0.02F, 0.06F, i / (float) n, (i + 1) / (float) n, light, overlay);
			for (int k = 0; k < 4; k++) cloth(p, b, rows[n][k], rows[n][k + 1], inner[n][k + 1], inner[n][k], k / 8F, (k + 1) / 8F, 0.96F, 1, light, overlay);
		});
	}

	private static void cloth(PoseStack.Pose p, VertexConsumer b, Vector3f v0, Vector3f v1, Vector3f v2, Vector3f v3, float u0, float u1, float t0, float t1, int light, int overlay) {
		Vector3f n = new Vector3f(v3).sub(v1).cross(new Vector3f(v2).sub(v0));
		if (n.lengthSquared() < 1e-9F) n.set(0, 0, 1);
		else n.normalize();
		Vector3f[] c = {v0, v3, v2, v1};
		float[] u = {u0, u0, u1, u1}, t = {t0, t1, t1, t0};
		for (int i = 0; i < 4; i++) b.addVertex(p, c[i].x / 16, c[i].y / 16, c[i].z / 16).setColor(0xFFFFFFFF).setUv(u[i], t[i]).setOverlay(overlay).setLight(light).setNormal(p, n.x, n.y, n.z);
	}

	/** 1 while the cape is as stiff as a wing. */
	private static float wings(HeroView.Figure f, float now) {
		float glide = f.mode.equals("glide") ? Math.min(1, (now - f.modeSince) / 4) : Math.max(0, 1 - (now - f.modeSince) / 5) * (f.act.isEmpty() || !f.ground ? 1 : 0) * (f.modeSince > 0 && f.air > 0 ? 1 : 0);
		float show = f.acts("bat_night", now) ? Math.clamp((now - f.actSince - 9) / 3, 0, 1) * Math.clamp((f.actSince + f.actTicks - now) / 5, 0, 1) : 0;
		return Style.easeInOut(Math.max(glide, show));
	}

	/** Between hands, back and feet, with the bones of a bat and a jagged edge. */
	private static void wings(HeroView.Figure f, HeroBody.Rig rig, PoseStack pose, SubmitNodeCollector out, int light, float now, float open) {
		float wind = (float) f.way.length();
		float beat = f.acts("bat_boost", now) ? Mth.sin((now - f.actSince) * 0.6F) * 7 * (1 - (now - f.actSince) / f.actTicks) : 0;
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			for (int s = -1; s <= 1; s += 2) {
				Matrix4f hand = rig.hand(s > 0);
				Vector3f neck = rig.chest.transformPosition(new Vector3f(s * 0.6F, 0, 2.8F)), tip = hand.transformPosition(new Vector3f(0, 1.5F, 0.4F)), shoulder = rig.chest.transformPosition(new Vector3f(s * 5, 0.4F, 2.6F));
				Vector3f end = (s < 0 ? rig.rightLeg : rig.leftLeg).end(6, 5).transformPosition(new Vector3f(s * 1.5F, 0, 2.6F)), tail = rig.hips.transformPosition(new Vector3f(0, 7, 3));
				tip.lerp(shoulder, 1 - open).add(s * 5 * open, -1.5F * open, beat);
				end.add(s * 3 * open, 2, 0);
				int across = 8, down = 6;
				Vector3f[][] g = new Vector3f[down + 1][across + 1];
				for (int i = 0; i <= down; i++) for (int k = 0; k <= across; k++) {
					float u = k / (float) across, v = i / (float) down;
					Vector3f top = u < 0.4F ? new Vector3f(neck).lerp(shoulder, u / 0.4F) : new Vector3f(shoulder).lerp(tip, (u - 0.4F) / 0.6F), low = new Vector3f(tail).lerp(end, Math.min(1, u * 1.6F)).lerp(tip, Math.max(0, u - 0.55F) * 1.9F);
					// Three points hang lower than the cloth between them.
					float point = 0.8F + 0.2F * Math.abs(Mth.cos(u * (float) Math.PI * 3));
					Vector3f at = top.lerp(low, v * point);
					float belly = Mth.sin(v * (float) Math.PI) * Mth.sin(Math.min(1, u * 1.2F) * (float) Math.PI) * (2.5F + wind * 3) + Mth.sin(now * 0.9F + u * 5 + v * 4) * 0.35F * v * (1 + wind);
					g[i][k] = at.add(0, 0, belly);
				}
				for (int i = 0; i < down; i++) for (int k = 0; k < across; k++) {
					boolean bone = k == 3 || k == 5 || i == 0;
					int color = bone ? 0xFF2C3040 : (k + i) % 2 == 0 ? 0xFF171922 : 0xFF1B1E29;
					HeroBody.quad(p, b, g[i][k], g[i][k + 1], g[i + 1][k + 1], g[i + 1][k], color, light);
				}
			}
		});
	}

	// ------------------------------------------------------------------ Venom

	/** How far the mouth is open. */
	private static float mouth(HeroView.Figure f, float now) {
		float age = now - f.actSince;
		if (f.acts("venom_bite", now)) return age < 11 ? Style.easeInOut((age - 3) / 5) : age < 16 ? 0.12F : 0.3F * Mth.sin((age - 16) / 8 * (float) Math.PI);
		if (f.acts("venom_swallow", now)) {
			// Wide open until somebody is inside, then shut at once. Two bites, and it goes down.
			if (age < 14) return 1 - 0.75F * Style.easeInOut(age / 6);
			if (age < HeroView.BITE - 2) return 0.25F + 0.75F * Style.easeInOut((age - 14) / 10);
			if (age < HeroView.BITE + 1) return 1 - Style.easeInOut((age - HeroView.BITE + 2) / 3);
			return age < HeroView.BITE + 15 ? 0.28F * Math.abs(Mth.sin((age - HeroView.BITE - 1) / 14 * (float) Math.PI * 2)) : 0;
		}
		if (f.acts("venom_spit", now)) return Mth.sin(Math.clamp(age / 10, 0, 1) * (float) Math.PI);
		if (f.acts("venom_giant", now)) return Style.easeInOut(age / 8);
		if (f.acts("venom_tentacles", now) || f.acts("venom_2", now)) return 0.5F;
		return 0;
	}

	private static void venom(HeroView.Figure f, HeroBody.Rig rig, PoseStack pose, SubmitNodeCollector out, int light, float now, float in) {
		float open = mouth(f, now);
		boolean swallows = f.acts("venom_swallow", now);
		out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
			if (open > 0.03F) {
				float big = swallows ? 1.55F : 1.1F;
				Matrix4f jaw = new Matrix4f(rig.head).translate(0, -2.4F, 1).rotateX(open * 1.15F).scale(big), skull = new Matrix4f(rig.head).translate(0, -2.6F, 1).rotateX(-open * 0.25F).scale(big);
				HeroBody.plate(p, b, jaw, -3.9F, 0.6F, -6, 3.9F, 2.6F, 0, 0xFF12121A, light);
				HeroBody.plate(p, b, jaw, -3.2F, 0.3F, -5.4F, 3.2F, 0.7F, -0.2F, 0xFF7A1424, light);
				for (int i = 0; i < 6; i++) {
					float x = -3.2F + i * 1.28F;
					spike(p, b, new Matrix4f(jaw).translate(x, 0.7F, -5.5F).rotateX((float) Math.PI), 0.5F, 1.7F, 0xFFF4F0DC, light);
					spike(p, b, new Matrix4f(skull).translate(x, -0.6F, -5.4F), 0.5F, 2.1F, 0xFFF4F0DC, light);
				}
				// A tongue nobody wants to meet.
				Vector3f before = jaw.transformPosition(new Vector3f(0, 0.2F, -2));
				for (int i = 1; i <= 9; i++) {
					Vector3f at = jaw.transformPosition(new Vector3f(Mth.sin(now * 0.7F + i * 0.6F) * i * 0.28F, 0.2F + Mth.sin(now * 0.45F + i * 0.5F) * i * 0.24F, -2 - i * 1.7F * open));
					rod(p, b, before, at, 0.95F - i * 0.07F, 0xFFC03450, light);
					before = at;
				}
			}
			// Something always hangs from it, grows longer and pulls itself back.
			RandomSource r = RandomSource.create(f.id.hashCode());
			Matrix4f[] from = {rig.right.lower(4), rig.left.lower(4), rig.chest, rig.head, rig.chest, rig.right.upper(), rig.left.upper()};
			for (int i = 0; i < 12; i++) {
				float t = (now * (0.012F + r.nextFloat() * 0.012F) + r.nextFloat()) % 1, x = r.nextFloat() * 5 - 2.5F, y = 3 + r.nextFloat() * 5, z = r.nextBoolean() ? 2.1F : -2.1F;
				Vector3f at = from[i % from.length].transformPosition(new Vector3f(x * 0.7F, i % from.length == 3 ? -1 : y, z));
				float long_ = Mth.sin(t * (float) Math.PI) * 3.6F * in;
				if (long_ < 0.2F) continue;
				rod(p, b, at, new Vector3f(at).add(0, long_, 0), 0.32F, 0xFF15151E, light);
				rod(p, b, new Vector3f(at).add(0, long_, 0), new Vector3f(at).add(0, long_ + 0.7F, 0), 0.5F, 0xFF20222E, light);
			}
			// Feelers on the back.
			for (int i = 0; i < 4; i++) {
				Vector3f before = rig.chest.transformPosition(new Vector3f(i % 2 == 0 ? -2.5F : 2.5F, 2 + i / 2 * 4, 2.2F));
				float reach = 5 + 2.5F * Mth.sin(now * 0.06F + i * 1.7F);
				for (int k = 1; k <= 6; k++) {
					float s = k / 6F;
					Vector3f at = rig.chest.transformPosition(new Vector3f((i % 2 == 0 ? -1 : 1) * (2.5F + s * reach * 0.8F + Mth.sin(now * 0.13F + k * 0.8F + i) * s * 1.6F), 2 + i / 2 * 4 - s * s * 3 + Mth.cos(now * 0.11F + k * 0.7F + i * 2) * s * 1.6F, 2.2F + s * reach * 0.6F));
					rod(p, b, before, at, 0.75F * (1 - s * 0.8F) * in, 0xFF14141C, light);
					before = at;
				}
			}
		});
	}

	static Vec3 vec(Vector3f v) {
		return new Vec3(v.x, v.y, v.z);
	}
}
