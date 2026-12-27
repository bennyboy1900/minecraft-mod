package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.Storm;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Twister;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The tornado as everybody sees, hears and feels it. The weather and the last blocks outlive the event by a few seconds. */
public final class TornadoView {
	/** A block that has been torn out. */
	private static final class Flyer {
		final BlockState state;
		final ItemStack look;
		/** Where in the funnel it flies, and how high it gets. */
		final double wide = 0.75 + RANDOM.nextDouble() * 0.85, high = 22 + RANDOM.nextDouble() * 38;
		final float yaw = RANDOM.nextFloat() * 24 - 12, pitch = RANDOM.nextFloat() * 24 - 12;
		Vec3 before, at, motion = new Vec3(0, 0.25, 0);
		int age;
		boolean free;

		Flyer(BlockState state, Vec3 at) {
			this.state = state;
			this.look = new ItemStack(state.getBlock());
			this.at = before = at;
		}
	}

	private static final class Roar extends AbstractTickableSoundInstance {
		Roar() {
			super(HardwareView.sound("gear.tornado"), SoundSource.WEATHER, SoundInstance.createUnseededRandom());
			looping = true;
			attenuation = Attenuation.NONE;
			volume = 0.01F;
			move();
		}

		private void move() {
			LocalPlayer player = Minecraft.getInstance().player;
			if (foot == null || player == null) return;
			// Without the usual limit of 16 blocks, but it still comes from the right side.
			Vec3 ear = player.getEyePosition(), to = foot.add(0, 12, 0).subtract(ear);
			Vec3 from = ear.add(to.scale(Math.min(1, 8 / Math.max(1, to.length()))));
			x = from.x;
			y = from.y;
			z = from.z;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			LocalPlayer player = Minecraft.getInstance().player;
			if (foot == null || player == null) {
				stop();
				return;
			}
			move();
			float near = (float) Math.clamp(1 - foot.subtract(player.position()).horizontalDistance() / 120, 0, 1);
			volume += (Math.max(0.01F, near * near * grow) - volume) * 0.15F;
			pitch = 0.9F + 0.15F * near;
		}
	}

	private static final RandomSource RANDOM = RandomSource.create();
	private static final int MOST = 170;
	private static final List<Flyer> FLYERS = new ArrayList<>();
	private static Vec3 foot, before, goal;
	private static String level = "";
	/** Ticks as on the server, going on after the end. */
	private static double time;
	private static float gloom, gloomBefore, grow, growBefore, flash;
	private static int free;
	private static int dust = 0xFF8A7A62;
	private static ItemStack crumb = ItemStack.EMPTY;
	private static Roar roar;

	private TornadoView() {
	}

	public static void clear() {
		FLYERS.clear();
		foot = before = goal = null;
		gloom = gloomBefore = grow = growBefore = flash = 0;
		free = 0;
		roar = null;
	}

	private static boolean here() {
		Minecraft client = Minecraft.getInstance();
		return foot != null && client.level != null && client.level.dimension().identifier().toString().equals(level);
	}

	/** How dark the sky is, 0 to 1. */
	public static float gloom() {
		return here() ? Style.easeInOut(Mth.lerp(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), gloomBefore, gloom)) : 0;
	}

	public static float flash() {
		return EventView.calm() ? flash * 0.25F : flash;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at) {
		switch (what) {
			case "tornado" -> move(tag);
			case "tornado_rip" -> {
				if (!here()) return true;
				for (var entry : tag.getListOrEmpty("blocks")) {
					CompoundTag t = (CompoundTag) entry;
					rip(Block.stateById(t.getIntOr("block", 0)), new BlockPos(t.getIntOr("x", 0), t.getIntOr("y", 0), t.getIntOr("z", 0)));
				}
			}
			case "tornado_out" -> free = 100;
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void move(CompoundTag tag) {
		Vec3 at = EventView.point(tag);
		if (at == null) return;
		level = tag.getStringOr("level", "minecraft:overworld");
		goal = at;
		if (foot == null || foot.distanceTo(at) > 20) foot = before = at;
	}

	private static void rip(BlockState state, BlockPos pos) {
		ClientLevel world = Minecraft.getInstance().level;
		Vec3 at = Vec3.atCenterOf(pos);
		for (int i = 0; i < 6; i++) world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x + RANDOM.nextGaussian() * 0.4, at.y + 0.5, at.z + RANDOM.nextGaussian() * 0.4, 0, 0.3, 0);
		if (RANDOM.nextInt(3) == 0) state.getSounds(world).breakSound().ifPresent(s -> world.playLocalSound(at.x, at.y, at.z, s.value(), SoundSource.BLOCKS, 0.8F, 0.7F, false));
		// Grass and flowers are only dust.
		if (state.getCollisionShape(world, pos).isEmpty() || state.getBlock().asItem() == net.minecraft.world.item.Items.AIR) return;
		if (FLYERS.size() >= MOST) FLYERS.removeFirst();
		FLYERS.add(new Flyer(state, at));
	}

	static void tick(ClientLevel world) {
		EventView.Live live = EventView.get("tornado");
		if (live != null && goal == null) move(live.data().getCompoundOrEmpty("tornado"));
		if (foot == null) return;
		boolean goes = live != null && live.left() > 0;
		time = live != null ? ClientMatch.running - live.begin() : time + 1;
		before = foot;
		foot = foot.lerp(goal, 0.3);
		gloomBefore = gloom;
		growBefore = grow;
		// First the sky gets dark, then it comes down. In the end it is the other way round.
		gloom = Mth.approach(gloom, goes || grow > 0.3F ? 1 : 0, goes ? 1 / 110F : 1 / 90F);
		grow = Mth.approach(grow, goes && time > -115 ? 1 : 0, goes ? 1 / 110F : 1 / 70F);
		if (!goes && gloom <= 0 && grow <= 0 && FLYERS.isEmpty()) {
			clear();
			return;
		}
		flash = Math.max(0, flash * 0.72F - 0.01F);
		if (!here()) return;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (gloom > 0.5F && RANDOM.nextInt(95) == 0) {
			flash = 1;
			world.playLocalSound(foot.x, foot.y + 60, foot.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 6, 0.6F + RANDOM.nextFloat() * 0.25F, true);
		}
		if (roar == null || roar.isStopped() || !client.getSoundManager().isActive(roar) && ClientMatch.running % 40 == 0) client.getSoundManager().play(roar = new Roar());
		ground(world);
		FLYERS.removeIf(f -> !fly(world, f));
		if (grow > 0.9F) dirt(world);
		if (player == null) return;
		double far = foot.subtract(player.position()).horizontalDistance();
		if (far < 34 && grow > 0.5F && !EventView.calm()) EventCamera.shake((float) (0.42 * (1 - far / 34)));
		if (free > 0) free--;
		// Only the client knows how fast its player is, so it does the sum here, without any delay.
		if (goes && live.started() && free == 0 && ClientMatch.team >= 0 && player.isAlive() && !player.isSpectator() && !player.getAbilities().flying && !player.isPassenger()) {
			Vec3 motion = player.getDeltaMovement(), pull = Twister.pull(foot, player.position(), motion, time, 0.72, player.isShiftKeyDown() && player.onGround() ? 0.3 : 1);
			if (pull != Vec3.ZERO) player.setDeltaMovement(motion.add(pull));
		}
	}

	/** What it stands on gives its dust the colour. */
	private static void ground(ClientLevel world) {
		if (ClientMatch.running % 5 != 0) return;
		int x = Mth.floor(foot.x), z = Mth.floor(foot.z);
		BlockPos pos = new BlockPos(x, world.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
		// Through leaves, fields and flowers down to what is dust.
		for (int i = 0; i < 12 && world.getFluidState(pos).isEmpty() && (world.getBlockState(pos).is(BlockTags.LEAVES) || !world.getBlockState(pos).isCollisionShapeFullBlock(world, pos)); i++) pos = pos.below();
		BlockState state = world.getBlockState(pos);
		if (state.isAir()) return;
		if (!state.getFluidState().isEmpty()) {
			// Over water it is spray.
			dust = Style.mix(dust, 0xFF8E979D, 0.2F);
			return;
		}
		// Under the grass there is earth.
		BlockState below = state.is(Blocks.GRASS_BLOCK) ? Blocks.DIRT.defaultBlockState() : state;
		dust = Style.mix(dust, 0xFF000000 | Style.mix(below.getMapColor(world, pos).col, 0xFF7A746C, 0.62F), 0.2F);
		if (!state.getCollisionShape(world, pos).isEmpty()) crumb = new ItemStack(below.getBlock());
	}

	private static void dirt(ClientLevel world) {
		for (int i = 0; i < 7; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, r = Twister.radius(0) + RANDOM.nextDouble() * 8;
			int x = Mth.floor(foot.x + Math.sin(a) * r), z = Mth.floor(foot.z + Math.cos(a) * r);
			BlockPos pos = new BlockPos(x, world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
			BlockState state = world.getBlockState(pos);
			if (state.isAir() || Math.abs(pos.getY() - foot.y) > 9) continue;
			world.addAlwaysVisibleParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, x + 0.5, pos.getY() + 1.2, z + 0.5, -Math.cos(a) * 5, 2, Math.sin(a) * 5);
		}
	}

	/** @return false when it is gone */
	private static boolean fly(ClientLevel world, Flyer f) {
		f.before = f.at;
		f.age++;
		double up = f.at.y - foot.y;
		if (!f.free && (up > f.high || grow < 0.5F || f.age > 400)) {
			f.free = true;
			Vec3 round = Twister.round(foot, f.at, time);
			f.motion = round.scale(0.9).add(new Vec3(-round.z, 0, round.x).scale(-0.5)).add(0, 0.3, 0);
		}
		if (f.free) f.motion = f.motion.multiply(0.985, 0.98, 0.985).add(0, -0.045, 0);
		else f.motion = f.motion.scale(0.96).add(Twister.pull(foot, f.at, f.motion, time, f.wide, 3)).add(RANDOM.nextGaussian() * 0.03, RANDOM.nextGaussian() * 0.03 - Twister.GRAVITY, RANDOM.nextGaussian() * 0.03);
		f.at = f.at.add(f.motion);
		if (!f.free) return true;
		if (f.at.y < world.getMinY() || f.age > 700) return false;
		BlockPos pos = BlockPos.containing(f.at);
		if (world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) return true;
		for (int i = 0; i < 24; i++) world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, f.state), f.before.x + RANDOM.nextGaussian() * 0.4, f.before.y + 0.4, f.before.z + RANDOM.nextGaussian() * 0.4, 0, 0.2, 0);
		f.state.getSounds(world).breakSound().ifPresent(s -> world.playLocalSound(f.at.x, f.at.y, f.at.z, s.value(), SoundSource.BLOCKS, 1.3F, 0.7F, false));
		return false;
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (!here()) return;
		Minecraft client = Minecraft.getInstance();
		Vec3 at = before.lerp(foot, partial);
		double now = time + partial;
		float down = Style.easeInOut(Mth.lerp(partial, growBefore, grow));
		var probe = client.gameRenderer.mainCamera().attributeProbe();
		float day = Math.clamp(probe.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, partial), 0.12F, 1);
		Storm.draw(pose, out, camera, new Storm.Look(at, now, down, gloom(), flash(), day, dust));
		for (Flyer f : FLYERS) {
			Vec3 p = f.before.lerp(f.at, partial);
			block(pose, out, camera, client.level, p, f.look, 1, (f.age + partial) * f.yaw, (f.age + partial) * f.pitch);
		}
		if (crumb.isEmpty() || down < 0.6F) return;
		// Clods and splinters between them. Too many and too small to be told one by one.
		for (int i = 0; i < 44; i++) {
			double up = (i * 7.3 + now * (0.22 + i % 5 * 0.05)) % 62, r = Twister.radius(up) * (0.95 + i % 7 * 0.1) + i % 3;
			double a = -now * (1.9 / (r + 4)) - i * 2.4;
			ItemStack what = i % 3 == 0 && !FLYERS.isEmpty() ? FLYERS.get(i % FLYERS.size()).look : crumb;
			float size = (0.14F + i % 4 * 0.08F) * (float) Math.min(1, Math.min(up / 2, (62 - up) / 6));
			block(pose, out, camera, client.level, Twister.spine(at, up, now).add(Math.sin(a) * r, 0, Math.cos(a) * r), what, size, (float) now * 13 + i * 40, (float) now * 9 + i * 70);
		}
	}

	private static void block(PoseStack pose, SubmitNodeCollector out, Vec3 camera, ClientLevel world, Vec3 at, ItemStack what, float size, float yaw, float pitch) {
		if (size < 0.02F) return;
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(yaw));
		pose.rotate(Axis.XP.rotationDegrees(pitch));
		World3D.part(pose, out, what, 0, 0, 0, size, size, size, LightCoordsUtil.FULL_SKY);
		pose.popPose();
	}
}
