package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.events.Hero;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Set;

/** The own arms and legs in front of the own eyes, as soon as a hero does more with them than hold something. */
public final class HeroArms {
	private static final Set<String> KICKS = Set.of("spider_2", "spider_3", "spider_5", "flash_kick_l", "flash_kick_r", "bat_kick", "ant_2");
	private static final float[] FLY = HeroPose.full("ra -168 -4 2 0; la 20 0 -20 0"), SWING = HeroPose.full("ra -148 -10 6 6; la 10 0 -30 30"),
			GRAB = HeroPose.full("ra -100 0 0 0; la -60 0 0 60"), REST = HeroPose.full("ra 0 0 14 10; la 0 0 -14 10; rl 0 0 0 0; ll 0 0 0 0");
	private static final Matrix4f[] HANDS = {new Matrix4f(), new Matrix4f()};
	/** Both hands on the rim of the cape, low enough to look over them. */
	private static final float[] HOLD = HeroPose.full("ra -46 34 0 14; la -46 -34 0 14");
	private static float drawn = -100, last;
	private static float[] shown = REST.clone();

	private HeroArms() {
	}

	/** Where the own hand is seen, in the world; or null while the game draws it. */
	static Vec3 hand(boolean left) {
		if (Math.abs(EventView.now() - drawn) > 1.5F) return null;
		Vector3f v = HANDS[left ? 1 : 0].transformPosition(new Vector3f(0, 1, 0));
		return new Vec3(v.x, v.y, v.z).add(Minecraft.getInstance().gameRenderer.mainCamera().position());
	}

	/** @return true if the hands of the game are not needed */
	public static boolean draw(PoseStack pose, SubmitNodeCollector out, int light) {
		HeroView.Figure f = HeroView.own();
		float now = EventView.now();
		if (f == null || !f.awake(now)) return false;
		if (f.slimy(now) || f.swarms(now)) return true;
		boolean acts = now < f.actSince + f.actTicks;
		HeroPose.Clip clip = acts ? HeroPose.clip(f.act) : null;
		float[] base = REST.clone();
		boolean own = true;
		switch (f.mode) {
			case "fly_fast" -> {
				if (f.is(Hero.SUPERMAN)) base = FLY.clone();
				else own = false;
			}
			case "swing" -> base = HeroMotion.left(f) ? HeroPose.mirror(SWING) : SWING.clone();
			case "glide" -> base = HOLD.clone();
			case "climb", "ceil" -> {
				base = GRAB.clone();
				float s = Mth.sin(f.phase);
				base[HeroPose.RA] = -104 - 26 * s;
				base[HeroPose.LA] = -104 + 26 * s;
				base[HeroPose.RE] = base[HeroPose.LE] = 14;
			}
			default -> own = false;
		}
		float dt = Math.clamp((now - last) / 20, 0, 0.2F);
		last = now;
		HeroPose.mix(shown, base, 1 - (float) Math.exp(-dt * 13));
		if (!own && clip == null) return false;
		float[] p = shown.clone();
		if (clip != null) {
			float age = f.age(now), strong = Math.min(1, (age + 0.5F) / 1.3F) * Math.clamp((f.actTicks - age) / 2.5F, 0, 1);
			clip.apply(age, Style.easeInOut(strong), p);
		}
		// The body itself is not in the picture, only what it does with the arms. They are held a little closer to the eyes.
		p[HeroPose.TO] *= 0.35F;
		p[HeroPose.TO + 1] *= 0.55F;
		if (now < f.stopSince + f.stopTicks) p[HeroPose.RA] += Mth.sin(now * 12) * 1.5F;
		HeroBody.Rig rig = HeroBody.rig(p, f.hero.ordinal(), 0, 0);
		boolean kick = KICKS.contains(f.act) && acts;
		pose.pushPose();
		pose.scale(-1, -1, 1);
		pose.translate(0, 3.4F / 16, -8.5F / 16);
		drawn = now;
		for (int i = 0; i < 2; i++) HANDS[i].set(pose.last().pose()).scale(1 / 16F).mul(rig.hand(i == 1));
		var paint = new HeroBody.Paint(RenderTypes.entityCutout(HeroView.texture(f.hero)), false, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, 0, f.is(Hero.VENOM) ? 0.16F : 0, now, true, HeroBody.ARMS);
		HeroBody.draw(pose, out, 0, rig, paint);
		HeroProps.hands(f, rig, pose, out, light, now);
		if (kick) {
			pose.translate(0, -8 / 16F, 0);
			HeroBody.draw(pose, out, 0, rig, new HeroBody.Paint(paint.type(), false, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, 0, 0, now, true, HeroBody.LEGS));
		}
		pose.popPose();
		return true;
	}
}
