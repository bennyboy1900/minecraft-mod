package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Atlantis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** The bottom of the sea without the water: light that falls down in shafts, bubbles, and a player who can swim up. */
public final class DeepView {
	private static final Identifier BUBBLE = Identifier.withDefaultNamespace("textures/particle/bubble.png");

	private static final class Bubble {
		Vec3 at, before;
		float size, phase;
		int age, life;
	}

	/** The deep hum that divers hear. */
	private static final class Hum extends AbstractTickableSoundInstance {
		Hum() {
			super(SoundEvents.AMBIENT_UNDERWATER_LOOP, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
			looping = true;
			relative = true;
			volume = 0.01F;
		}

		@Override
		public void tick() {
			float goal = strength();
			volume = Mth.lerp(0.08F, volume, goal);
			if (goal <= 0 && volume < 0.02F) {
				stop();
				hum = null;
			}
		}
	}

	private static final List<Bubble> BUBBLES = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static Hum hum;

	private DeepView() {
	}

	static void clear() {
		BUBBLES.clear();
		Atlantis.seen = false;
	}

	public static float strength() {
		return ClientMatch.present && ClientMatch.isEvents() && EventView.active("atlantis") ? EventView.strength("atlantis", 24, 20) : 0;
	}

	static void tick(ClientLevel level) {
		LocalPlayer player = Minecraft.getInstance().player;
		float t = strength();
		Atlantis.seen = t > 0;
		for (Iterator<Bubble> all = BUBBLES.iterator(); all.hasNext(); ) {
			Bubble b = all.next();
			b.before = b.at;
			b.at = b.at.add(Math.sin(b.age * 0.35 + b.phase) * 0.018, 0.045 + b.size * 0.25, Math.cos(b.age * 0.3 + b.phase) * 0.018);
			if (++b.age > b.life || level.getBlockState(net.minecraft.core.BlockPos.containing(b.at)).isSolidRender()) all.remove();
		}
		if (t <= 0) return;
		if (hum == null) Minecraft.getInstance().getSoundManager().play(hum = new Hum());
		// Up like in the sea. Down is what the sneak key does in water anyway.
		if (Atlantis.on(player) && player.input.keyPresses.jump() && player.level().getFluidState(player.blockPosition()).isEmpty()) player.setDeltaMovement(player.getDeltaMovement().add(0, 0.045, 0));
		Vec3 eye = player.getEyePosition();
		for (int i = 0; i < 2; i++) bubble(eye.add(RANDOM.nextGaussian() * 9, RANDOM.nextDouble() * 6 - 4, RANDOM.nextGaussian() * 9), 0.05F + RANDOM.nextFloat() * 0.1F);
		// Everybody breathes out now and then.
		for (var p : level.players()) {
			if (Atlantis.on(p) && (p.tickCount + p.getId() * 17) % 50 < 7) bubble(p.getEyePosition().add(p.getLookAngle().scale(0.45)).add(0, -0.15, 0), 0.04F + RANDOM.nextFloat() * 0.07F);
			if (p.isSwimming()) bubble(p.position().add(RANDOM.nextGaussian() * 0.2, 0.3, RANDOM.nextGaussian() * 0.2), 0.05F + RANDOM.nextFloat() * 0.06F);
		}
		if (RANDOM.nextInt(260) == 0) player.playSound(RANDOM.nextInt(4) == 0 ? SoundEvents.AMBIENT_UNDERWATER_LOOP_ADDITIONS_RARE : SoundEvents.AMBIENT_UNDERWATER_LOOP_ADDITIONS, 0.6F, 1);
	}

	private static void bubble(Vec3 at, float size) {
		if (BUBBLES.size() > 260) return;
		Bubble b = new Bubble();
		b.at = b.before = at;
		b.size = size;
		b.phase = RANDOM.nextFloat() * 6;
		b.life = 40 + RANDOM.nextInt(60);
		BUBBLES.add(b);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		float t = strength();
		for (Bubble b : BUBBLES) World3D.sprite(pose, out, camera, BUBBLE, b.before.lerp(b.at, partial), b.size * 2, 0, 0xFFFFFFFF, LightCoordsUtil.FULL_BRIGHT);
		if (t <= 0) return;
		float day = Math.max(0.25F, 1 - Minecraft.getInstance().level.getSkyDarken() / 11F);
		int cell = 7, cx = Mth.floor(camera.x / cell), cz = Mth.floor(camera.z / cell);
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			RandomSource r = RandomSource.create((cx + x) * 341873128712L + (cz + z) * 132897987541L);
			if (r.nextInt(3) != 0) continue;
			double px = (cx + x + r.nextDouble()) * cell, pz = (cz + z + r.nextDouble()) * cell, far = Math.hypot(px - camera.x, pz - camera.z);
			float shine = 0.5F + 0.5F * Mth.sin(now * (0.015F + r.nextFloat() * 0.02F) + r.nextFloat() * 6);
			float a = t * day * shine * 0.34F * (float) Math.clamp((far - 2) / 5, 0, 1) * (float) Math.clamp((32 - far) / 10, 0, 1);
			if (a < 0.01F) continue;
			// All of them come from the same place, far up and a little to the side.
			Vec3 foot = new Vec3(px, camera.y - 14, pz), top = foot.add(9, 44, 5);
			double wide = 0.5 + r.nextDouble() * 1.5;
			Vec3 side = foot.subtract(camera).multiply(1, 0, 1).cross(new Vec3(0, 1, 0)).normalize().scale(wide);
			int high = Style.alpha(0xFFBFF6FF, a), low = Style.alpha(0xFF4FC6E8, 0);
			World3D.glow(pose, out, camera, top.subtract(side.scale(0.5)), top.add(side.scale(0.5)), foot.add(side.scale(1.5)), foot.subtract(side.scale(1.5)), high, low);
			World3D.glow(pose, out, camera, top.subtract(side.scale(0.2)), top.add(side.scale(0.2)), foot.add(side.scale(0.6)), foot.subtract(side.scale(0.6)), high, low);
		}
	}
}
