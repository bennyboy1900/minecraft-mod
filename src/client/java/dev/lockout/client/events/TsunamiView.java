package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.Billow;
import dev.lockout.client.render.Storm;
import dev.lockout.events.Breaker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The tsunami as everybody sees, hears and feels it. The clouds and the last of the water outlive the event by a few seconds. */
public final class TsunamiView {
	/** A block that has been torn off and floats. */
	private static final class Drift {
		final ItemStack look;
		final double deep = 0.1 + RANDOM.nextDouble() * 0.5, pace = 1.0 + RANDOM.nextDouble() * 0.25;
		final float yaw = RANDOM.nextFloat() * 10 - 5, pitch = RANDOM.nextFloat() * 16 - 8;
		Vec3 before, at, motion = new Vec3(0, 0.2, 0);
		float turnBefore, turn, size = 1, sizeBefore = 1;

		Drift(ItemStack look, Vec3 at) {
			this.look = look;
			this.at = before = at;
		}
	}

	private static final RandomSource RANDOM = RandomSource.create();
	private static final int MOST = 200;
	private static final List<Drift> DRIFT = new ArrayList<>();
	private static Breaker wave;
	private static String level = "";
	/** Ticks as on the server, going on after the end. */
	private static double time;
	private static float gloom, gloomBefore, grow, growBefore, sunk, sunkBefore, under, underBefore, wild;
	/** 1 in the moment of a lightning. */
	static float flash;
	private static boolean splashed;
	private static StormRoar roar;

	private TsunamiView() {
	}

	public static void clear() {
		DRIFT.clear();
		wave = null;
		gloom = gloomBefore = grow = growBefore = sunk = sunkBefore = under = underBefore = wild = flash = 0;
		splashed = false;
		roar = null;
	}

	private static boolean here() {
		Minecraft client = Minecraft.getInstance();
		return wave != null && client.level != null && client.level.dimension().identifier().toString().equals(level);
	}

	private static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	/** How dark the sky is, 0 to 1. */
	static float gloom() {
		return here() ? Style.easeInOut(Mth.lerp(partial(), gloomBefore, gloom)) : 0;
	}

	/** 1 when the eyes are under water. */
	public static float under() {
		return here() ? Mth.lerp(partial(), underBefore, under) : 0;
	}

	/** Whoever is under the wave no longer knows where up is. */
	static float roll() {
		if (!here() || EventView.calm()) return 0;
		double now = time + partial();
		return (float) (under() * wild * (16 * Math.sin(now * 0.16) + 9 * Math.sin(now * 0.29 + 1)));
	}

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("tsunami_rip")) return false;
		if (!here()) return true;
		for (var entry : tag.getListOrEmpty("blocks")) {
			CompoundTag t = (CompoundTag) entry;
			rip(Block.stateById(t.getIntOr("block", 0)), new BlockPos(t.getIntOr("x", 0), t.getIntOr("y", 0), t.getIntOr("z", 0)));
		}
		return true;
	}

	private static void rip(BlockState state, BlockPos pos) {
		ClientLevel world = Minecraft.getInstance().level;
		Vec3 at = Vec3.atCenterOf(pos);
		for (int i = 0; i < 5; i++) world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x + RANDOM.nextGaussian() * 0.4, at.y + 0.5, at.z + RANDOM.nextGaussian() * 0.4, 0, 0.3, 0);
		if (RANDOM.nextInt(3) == 0) state.getSounds(world).breakSound().ifPresent(s -> world.playLocalSound(at.x, at.y, at.z, s.value(), SoundSource.BLOCKS, 0.9F, 0.7F, false));
		if (state.getCollisionShape(world, pos).isEmpty() || state.getBlock().asItem() == Items.AIR) return;
		if (DRIFT.size() >= MOST) DRIFT.removeFirst();
		DRIFT.add(new Drift(new ItemStack(state.getBlock()), at));
	}

	private static StormRoar.Now roaring() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (wave == null || player == null) return null;
		double behind = wave.behind(player.position(), time);
		// From the front as long as it comes, then from the crest that runs away.
		float near = (float) Math.clamp(behind < 0 ? 1 + behind / 190 : 1 - (behind - 20) / 170, 0, 1), loud = near * near * grow;
		return new StormRoar.Now(player.position().add(wave.ahead().scale(behind)).add(0, 6, 0), loud * (under > 0.5F ? 0.6F : 1), (0.86F + 0.16F * near) * (under > 0.5F ? 0.6F : 1));
	}

	/** Far down in the earth no water comes in. */
	private static boolean dry(ClientLevel world, Vec3 at) {
		return at.y < world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z)) - 7;
	}

	private static boolean roofed(ClientLevel world, Vec3 at) {
		return world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z)) > at.y + 1.5;
	}

	static void tick(ClientLevel world) {
		EventView.Live live = EventView.get("tsunami");
		if (live != null) {
			CompoundTag tag = live.data().getCompoundOrEmpty("tsunami");
			Vec3 at = EventView.point(tag);
			if (at != null) {
				Breaker now = new Breaker(at, tag.getDoubleOr("angle", 0));
				if (!now.equals(wave)) {
					clear();
					wave = now;
					level = tag.getStringOr("level", "minecraft:overworld");
				}
			}
		}
		if (wave == null) return;
		boolean goes = live != null && live.left() > 0;
		time = live != null ? ClientMatch.running - live.begin() : time + 1;
		gloomBefore = gloom;
		growBefore = grow;
		sunkBefore = sunk;
		underBefore = under;
		gloom = Mth.approach(gloom, goes ? 1 : 0, 1 / 90F);
		grow = Mth.approach(grow, 1, 1 / 130F);
		if (!goes) sunk += 0.05F + sunk * 0.02F;
		if (!goes && gloom <= 0) {
			clear();
			return;
		}
		flash = Math.max(0, flash * 0.72F - 0.01F);
		if (!here()) return;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) return;
		if (goes && !live.started() && (time == -190 || time == -90)) world.playLocalSound(player.getX(), player.getY() + 12, player.getZ(), HardwareView.sound("gear.siren"), SoundSource.WEATHER, 1.6F, 1, false);
		if (gloom > 0.5F && goes && RANDOM.nextInt(170) == 0) {
			flash = 1;
			world.playLocalSound(player.getX() - wave.ahead().x * 40, player.getY() + 50, player.getZ() - wave.ahead().z * 40, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 5, 0.6F + RANDOM.nextFloat() * 0.25F, true);
		}
		if (roar == null || roar.isStopped() || !client.getSoundManager().isActive(roar) && ClientMatch.running % 40 == 0) client.getSoundManager().play(roar = new StormRoar("gear.tsunami", TsunamiView::roaring));
		DRIFT.removeIf(d -> !drift(world, d));
		Vec3 eye = client.gameRenderer.mainCamera().position();
		double behind = wave.behind(player.position(), time);
		boolean wet = wave.depth(eye, time) - sunk > 0 && !dry(world, eye);
		under = Mth.approach(under, wet ? 1 : 0, 0.34F);
		wild = (float) Math.clamp(1 - (behind - 14) / 22, 0, 1);
		if (behind > -45 && behind < 40 && !EventView.calm()) EventCamera.shake((float) (0.4 * (1 - Math.abs(behind) / 45)));
		drops(world, player, behind);
		if (goes && live.started() && ClientMatch.team >= 0 && player.isAlive() && !player.isSpectator() && !player.getAbilities().flying && !dry(world, player.position())) swim(client, world, player);
	}

	/** Only the client knows how fast its player is, so it does the sum here, without any delay. */
	private static void swim(Minecraft client, ClientLevel world, LocalPlayer player) {
		Entity vehicle = player.getVehicle();
		if (vehicle != null) {
			if (!(vehicle instanceof AbstractBoat boat) || boat.getControllingPassenger() != player) return;
			// A boat stays on the front: when it falls behind it gets faster.
			double pace = 1.25 + Math.clamp((wave.behind(boat.position(), time) - 9) * 0.04, -0.3, 0.35);
			Vec3 pull = wave.pull(boat.position(), boat.getDeltaMovement(), time, 0.2, pace, 1, 0.04);
			// And when it is under water it shoots up like a cork.
			if (wave.depth(boat.position(), time) > 1) pull = pull.add(0, 0.22, 0);
			boat.setDeltaMovement(boat.getDeltaMovement().add(pull));
			boat.fallDistance = 0;
			return;
		}
		double depth = wave.depth(player.position(), time);
		if (depth <= 0) return;
		if (!splashed) {
			splashed = true;
			world.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 1.5F, 0.6F, false);
		}
		boolean jump = client.options.keyJump.isDown(), dive = player.isShiftKeyDown();
		Vec3 motion = player.getDeltaMovement();
		// Eyes just over the water. Jumping swims up faster, sneaking dives.
		Vec3 pull = wave.pull(player.position(), motion, time, dive ? 3 : jump ? 0.7 : 1.25, 1.2, roofed(world, player.position()) ? 0.12 : 1, 0.08);
		if (jump && depth > 1.3) pull = pull.add(0, 0.03, 0);
		player.setDeltaMovement(motion.add(pull));
		player.fallDistance = 0;
	}

	/** Water that flies around the eyes, and bubbles under it. */
	private static void drops(ClientLevel world, LocalPlayer player, double behind) {
		if (under > 0.5F) {
			for (int i = 0; i < 4; i++) world.addParticle(new DustParticleOptions(0x9FC4C4, 0.5F), player.getX() + RANDOM.nextGaussian() * 2.5, player.getEyeY() + RANDOM.nextGaussian() * 2, player.getZ() + RANDOM.nextGaussian() * 2.5, 0, 0.08, 0);
			return;
		}
		if (behind < -26 || behind > 30) return;
		Vec3 ahead = wave.ahead().scale(0.5);
		for (int i = 0; i < 9; i++) world.addParticle(new DustParticleOptions(0xDCE6E8, 0.7F), player.getX() + RANDOM.nextGaussian() * 6, player.getEyeY() + 1 + RANDOM.nextDouble() * 4, player.getZ() + RANDOM.nextGaussian() * 6, ahead.x, 0.1, ahead.z);
	}

	/** @return false when it is gone */
	private static boolean drift(ClientLevel world, Drift d) {
		d.before = d.at;
		d.turnBefore = d.turn;
		d.sizeBefore = d.size;
		double depth = wave.depth(d.at, time) - sunk, behind = wave.behind(d.at, time);
		Vec3 pull = depth > 0 ? wave.pull(d.at, d.motion, time, d.deep, d.pace, 1, 0.05) : Vec3.ZERO;
		d.motion = d.motion.multiply(0.93, 0.98, 0.93).add(pull).add(0, -0.05, 0);
		// In the wave they tumble, in the flood they only rock.
		d.turn += behind < 30 ? 1 : 0.12F;
		Vec3 next = d.at.add(d.motion);
		BlockPos pos = BlockPos.containing(next);
		if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) {
			// Stuck on the ground or at a wall. Without water it falls to pieces there.
			d.motion = new Vec3(d.motion.x * 0.2, Math.max(0.06, d.motion.y), d.motion.z * 0.2);
			if (depth < 0.3) d.size -= 0.05F;
			next = depth > 0 ? d.at.add(0, 0.1, 0) : d.at;
		}
		d.at = next;
		return d.size > 0.05F && d.at.y > world.getMinY();
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (!here()) return;
		Minecraft client = Minecraft.getInstance();
		double now = time + partial;
		float day = Math.clamp(client.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, partial), 0.12F, 1);
		if (under < 0.99F) {
			// The clouds turn around a point far behind the place where the wave comes from, so here they only drift by.
			Vec3 middle = wave.origin().add(0, 6, 0).subtract(wave.ahead().scale(110));
			Storm.sky(pose, out, camera, new Storm.Look(middle, now, 0, gloom(), StormSky.flash(), day, 0));
		}
		float down = Mth.lerp(partial, sunkBefore, sunk);
		if (wave.behind(camera, now) < Breaker.TAIL + 120 && down < 12 && !dry(client.level, camera)) Billow.draw(pose, out, camera, new Billow.Look(wave, now, Style.easeInOut(Mth.lerp(partial, growBefore, grow)), down, StormSky.flash(), day));
		for (Drift d : DRIFT) {
			float turn = Mth.lerp(partial, d.turnBefore, d.turn);
			TornadoView.block(pose, out, camera, client.level, d.before.lerp(d.at, partial), d.look, Mth.lerp(partial, d.sizeBefore, d.size), turn * d.yaw, turn * d.pitch);
		}
	}
}
