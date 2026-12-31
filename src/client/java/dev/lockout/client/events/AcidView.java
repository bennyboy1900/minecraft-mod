package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Acid rain: what falls, what it does where it hits, and the picture of whoever stands in it. */
public final class AcidView {
	public static final Identifier RAIN = Lockout.id("textures/event/acid_rain.png");
	private static final int NEON = 0xFF5CFF1E, HOT = 0xFFE4FF7A, DEEP = 0xFF1E9A10;
	private static final int FAR = 15;

	private record Splash(Vec3 at, float since, int seed) {
	}

	private record Puddle(double x, double y, double z, int seed) {
	}

	private static final List<Splash> SPLASHES = new ArrayList<>();
	private static final List<Puddle> PUDDLES = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static float wet;
	private static int ticks;

	private AcidView() {
	}

	static void clear() {
		SPLASHES.clear();
		PUDDLES.clear();
		wet = 0;
	}

	public static float strength() {
		return EventView.active("acid_rain") ? EventView.strength("acid_rain", 40, 30) : 0;
	}

	/** Whether what falls from the sky is acid right now. */
	public static boolean raining() {
		return EventView.get("acid_rain") != null;
	}

	/** How much of it the own player gets, 0 below a roof or a tree. */
	static float wet() {
		return wet * strength();
	}

	static void tick(ClientLevel level) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || !raining()) {
			if (!SPLASHES.isEmpty() || !PUDDLES.isEmpty() || wet > 0) clear();
			return;
		}
		ticks++;
		// The same question the server asks before it hurts.
		boolean open = !p.isSpectator() && level.canSeeSky(p.blockPosition().above((int) Math.ceil(p.getBbHeight())));
		wet = Mth.approach(wet, open ? 1 : 0, open ? 0.12F : 0.09F);
		float now = EventView.now(), rain = level.getRainLevel(1);
		SPLASHES.removeIf(s -> now > s.since + 9 || now < s.since - 5);
		Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
		for (int i = 0; i < 11 * rain; i++) {
			double x = eye.x + (RANDOM.nextDouble() - RANDOM.nextDouble()) * FAR, z = eye.z + (RANDOM.nextDouble() - RANDOM.nextDouble()) * FAR;
			double y = top(level, x, z);
			if (Math.abs(y - eye.y) > 14) continue;
			SPLASHES.add(new Splash(new Vec3(x, y + 0.03, z), now + RANDOM.nextFloat(), RANDOM.nextInt(1000)));
			if (i % 5 == 0) level.addParticle(new DustParticleOptions(0x6CFF2A, 0.7F), x, y + 0.15, z, 0, 0.05, 0);
			if (i % 9 == 0) level.addParticle(ParticleTypes.WHITE_SMOKE, x, y + 0.1, z, 0, 0.03, 0);
		}
		if (open && !p.isInvisible() && ticks % 3 == 0) level.addParticle(ParticleTypes.WHITE_SMOKE, p.getRandomX(0.5), p.getY() + p.getBbHeight() * (0.6 + 0.45 * RANDOM.nextDouble()), p.getRandomZ(0.5), 0, 0.04, 0);
		if (ticks % 10 == 1) puddles(level, BlockPos.containing(eye));
	}

	/** The real top of what the rain meets here: the block, not the grass that grows on it. */
	private static double top(ClientLevel level, double x, double z) {
		int bx = Mth.floor(x), bz = Mth.floor(z);
		BlockPos pos = new BlockPos(bx, level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) - 1, bz);
		BlockState state = level.getBlockState(pos);
		var shape = state.getCollisionShape(level, pos);
		if (!shape.isEmpty()) return pos.getY() + shape.max(Direction.Axis.Y);
		return pos.getY() + Math.max(0.1, state.getFluidState().getHeight(level, pos));
	}

	private static void puddles(ClientLevel level, BlockPos middle) {
		PUDDLES.clear();
		for (int x = middle.getX() - FAR; x <= middle.getX() + FAR; x++) for (int z = middle.getZ() - FAR; z <= middle.getZ() + FAR; z++) {
			int seed = Mth.murmurHash3Mixer(x * 73856093 ^ z * 19349663);
			if (Math.floorMod(seed, 7) != 0) continue;
			BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
			if (Math.abs(pos.getY() - middle.getY()) > 12 || !level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP) || !level.getBlockState(pos.above()).isAir()) continue;
			PUDDLES.add(new Puddle(x, pos.getY() + 1.012, z, seed >>> 3 & 0xFFFF));
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		EventView.Live live = EventView.get("acid_rain");
		if (live == null || SPLASHES.isEmpty() && PUDDLES.isEmpty()) return;
		float show = strength(), grown = Math.clamp((now - live.begin()) / 160F, 0, 1);
		if (show > 0 && !PUDDLES.isEmpty()) World3D.tints(pose, out, camera, 28, to -> {
			for (Puddle p : PUDDLES) puddle(to, p, now, show, grown);
		});
		World3D.lights(pose, out, camera, to -> {
			for (Splash s : SPLASHES) splash(to, camera, s, now);
		});
	}

	/** Made of the pixels of its block. It grows with the rain, and it boils. */
	private static void puddle(World3D.Lights to, Puddle p, float now, float show, float grown) {
		double mx = 6 + p.seed % 5, mz = 6 + p.seed / 5 % 5, size = (3.2 + p.seed % 7 * 0.45) * (0.35 + 0.65 * grown);
		int bubble = Mth.floor(now / 7) * 31 + p.seed, bx = Mth.floor(mx) + bubble % 5 - 2, bz = Mth.floor(mz) + bubble / 5 % 5 - 2;
		double y = p.y + (p.seed & 7) * 0.0006;
		for (int x = 0; x < 16; x += 2) for (int z = 0; z < 16; z += 2) {
			double dx = x + 1 - mx, dz = z + 1 - mz, d = Math.sqrt(dx * dx + dz * dz) / (size * (1 + 0.22 * Math.sin(Math.atan2(dz, dx) * 3 + p.seed)));
			if (d > 1) continue;
			float wave = 0.5F + 0.5F * Mth.sin(now * 0.16F + x * 0.9F + z * 0.6F + p.seed);
			int c = Style.mix(DEEP, NEON, (float) (0.35 + 0.35 * wave + 0.4 * d));
			if (Math.abs(x - bx) < 2 && Math.abs(z - bz) < 2) c = HOT;
			c = Style.alpha(c, show * 0.8F);
			double a = p.x + x / 16.0, b = p.z + z / 16.0, w = 2 / 16.0;
			to.quad(new Vec3(a, y, b), new Vec3(a, y, b + w), new Vec3(a + w, y, b + w), new Vec3(a + w, y, b), c, c);
		}
	}

	/** A ring that runs outwards and drops that jump up. */
	private static void splash(World3D.Lights to, Vec3 camera, Splash s, float now) {
		float t = (now - s.since) / 9;
		if (t < 0 || t > 1) return;
		double far = 0.06 + 0.3 * Style.easeOut(t), in = far * 0.7;
		int edge = Style.alpha(NEON, 0.9F * (1 - t)), clear = Style.alpha(NEON, 0);
		int parts = 8;
		for (int i = 0; i < parts; i++) {
			double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
			to.quad(s.at.add(Math.sin(a) * in, 0, Math.cos(a) * in), s.at.add(Math.sin(b) * in, 0, Math.cos(b) * in), s.at.add(Math.sin(b) * far, 0, Math.cos(b) * far), s.at.add(Math.sin(a) * far, 0, Math.cos(a) * far), clear, edge);
		}
		for (int i = 0; i < 3; i++) {
			double a = s.seed + i * 2.1, v = 0.28 + (s.seed + i * 7) % 5 * 0.05, q = Math.max(0, t - 0.14);
			Vec3 one = s.at.add(Math.sin(a) * v * q, 1.7 * v * 3 * q * (1 - q), Math.cos(a) * v * q), two = s.at.add(Math.sin(a) * v * t, 1.7 * v * 3 * t * (1 - t), Math.cos(a) * v * t);
			World3D.ray(to, camera, one, two.add(0, 0.02, 0), 0.02, Style.alpha(NEON, 0.4F * (1 - t)), Style.alpha(HOT, 1 - t * t));
		}
	}
}
