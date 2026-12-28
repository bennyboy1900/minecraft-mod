package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.render.WorldLoad;
import dev.lockout.client.ui.Panel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Everything events put into the world that is neither a block nor a creature. */
public final class EventWorld {
	private record Meteor(Vec3 target, Vec3 from, float at, int ticks) {
	}

	private record Timed(Vec3 pos, float at, int ticks, double yaw, String block) {
	}

	private record Egg(Vec3 from, Vec3 to, double arc, float at, int flight, int rest) {
	}

	private static final int GOLD = 0xFFFFC83D;
	private static final int[] PARTY = {0xFF4D5E, 0xFFC83D, 0x5CE08A, 0x4DB8FF, 0xC77DFF, 0xFF8AD0};
	private static final List<Meteor> METEORS = new ArrayList<>();
	private static final List<Timed> FEET = new ArrayList<>();
	private static final List<Egg> EGGS = new ArrayList<>();
	private static final List<Timed> DEBRIS = new ArrayList<>();
	private static final List<Timed> PULSES = new ArrayList<>();
	private static final Map<Integer, Integer> CHUTES = new HashMap<>();
	private static final Set<Integer> SHADOWS = new HashSet<>();
	private static final Map<Integer, Float> POPPED = new HashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static Vec3 ufo;
	private static Vec3 ufoGoal;
	private static boolean ufoBeam;
	private static float strike = -100;

	private EventWorld() {
	}

	public static void clear() {
		METEORS.clear();
		FEET.clear();
		EGGS.clear();
		DEBRIS.clear();
		PULSES.clear();
		CHUTES.clear();
		SHADOWS.clear();
		POPPED.clear();
		ufo = null;
		ufoGoal = null;
		strike = -100;
		SnailView.clear();
		Hands.clear();
		Echo.clear();
		FruitNinjaGame.clear();
		EventCards.clear();
		EventShow.clear();
		EventCarnival.clear();
		EventDanger.clear();
		EventBends.clear();
		EventGear.clear();
		Trip.clear();
		ChairsView.clear();
		Figures.clear();
		Coaster.clear();
		BackroomsView.clear();
		Bodies.clear();
		Rush.clear();
		Morphs.clear();
		EventKeys.clear();
		Slides.clear();
		Wonders.clear();
		Bending.clear();
		Slabs.clear();
		VirusView.clear();
		DeepView.clear();
		DreamView.clear();
		TempoView.clear();
		MixerView.clear();
		CrewView.clear();
		HomingView.clear();
		BigTools.clear();
		StrikeView.clear();
		PercentView.clear();
		PiggyView.clear();
		TossView.clear();
		ChainView.clear();
		SurfView.clear();
		HopView.clear();
		RideView.clear();
		SkyView.clear();
		DroneView.clear();
		ExoView.clear();
		RagdollView.clear();
		TwistHud.clear();
		HeroView.clear();
		HardwareView.clear();
		FeastView.clear();
		BangView.clear();
		CouncilView.clear();
		DuoView.clear();
		MogView.clear();
		TornadoView.clear();
		TsunamiView.clear();
		SickView.clear();
		GeneView.clear();
		BodyPowers.clear();
		Ground3D.clear();
		NanoView.clear();
		StatView.clear();
		HabitView.clear();
	}

	public static boolean isShadow(int entity) {
		return SHADOWS.contains(entity);
	}

	/** One-off happenings from the server. */
	public static void accept(CompoundTag tag) {
		String id = tag.getStringOr("id", "");
		float now = EventView.now();
		Vec3 at = EventView.point(tag);
		int ticks = tag.getIntOr("ticks", 20);
		if (dev.lockout.client.ui.gamble.GambleScreen.accept(tag.getStringOr("what", ""), tag)) return;
		if (MogView.accept(tag.getStringOr("what", ""))) return;
		if (TornadoView.accept(tag.getStringOr("what", ""), tag, at) || TsunamiView.accept(tag.getStringOr("what", ""), tag)) return;
		if (CouncilView.accept(tag.getStringOr("what", ""))) return;
		if (HeroView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (HardwareView.accept(tag.getStringOr("what", ""), tag) || GunView.accept(tag.getStringOr("what", ""), tag, at, now) || SniperView.accept(tag.getStringOr("what", ""), tag, at, now) || RailgunView.accept(tag.getStringOr("what", ""), tag, now) || PrismView.accept(tag.getStringOr("what", ""), tag, now)) return;
		if (FeastView.accept(tag.getStringOr("what", ""), tag) || BangView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (TempoView.accept(tag.getStringOr("what", ""), tag) || MixerView.accept(tag.getStringOr("what", ""), tag)) return;
		if (PercentView.accept(tag.getStringOr("what", ""), tag, at, now) || PiggyView.accept(tag.getStringOr("what", ""), tag, now) || TwistHud.accept(tag.getStringOr("what", ""), tag, now)) return;
		if (TossView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (DuoView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (SurfView.accept(tag.getStringOr("what", ""), tag)) return;
		if (ExoView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (SkyView.accept(tag.getStringOr("what", ""), tag, now)) return;
		if (DroneView.accept(tag.getStringOr("what", ""), tag, now)) return;
		if (StatView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (HabitView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (SickView.accept(tag.getStringOr("what", ""), tag, now)) return;
		if (GeneView.accept(tag.getStringOr("what", ""), tag)) return;
		if (SayView.accept(tag.getStringOr("what", ""), tag)) return;
		if (NanoView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (RagdollView.accept(tag.getStringOr("what", ""), tag)) return;
		if (HopView.accept(tag.getStringOr("what", ""), tag, at, now) || RideView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (BigTools.accept(tag.getStringOr("what", ""), tag, at, now) || StrikeView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (HomingView.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		if (CrewView.accept(tag.getStringOr("what", ""), tag, now) || DreamView.accept(tag.getStringOr("what", ""), tag, at, now) || Slabs.accept(tag.getStringOr("what", ""), tag) || VirusView.accept(tag.getStringOr("what", ""), tag, now) || Bending.accept(tag.getStringOr("what", ""), tag, at, now) || Wonders.accept(tag.getStringOr("what", ""), tag, at, now) || Slides.accept(tag.getStringOr("what", ""), tag, now) || EventKeys.accept(tag.getStringOr("what", ""), tag, now) || Morphs.accept(tag.getStringOr("what", ""), tag) || Bodies.accept(tag.getStringOr("what", ""), tag) || Rush.accept(tag.getStringOr("what", ""), tag, at, now) || BackroomsView.accept(tag.getStringOr("what", ""), tag) || Figures.accept(tag.getStringOr("what", ""), tag) || ChairsView.accept(tag.getStringOr("what", ""), tag) || Trip.accept(tag.getStringOr("what", ""), tag) || EventGear.accept(tag.getStringOr("what", ""), tag, now) || EventCards.accept(tag.getStringOr("what", ""), tag) || EventShow.accept(tag.getStringOr("what", ""), id, tag, at, now)
				|| EventCarnival.accept(tag.getStringOr("what", ""), tag, at, now) || EventDanger.accept(tag.getStringOr("what", ""), tag, at, now)) return;
		switch (tag.getStringOr("what", "")) {
			case "push" -> {
				LocalPlayer player = Minecraft.getInstance().player;
				if (player != null) player.setDeltaMovement(player.getDeltaMovement().add(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 0), tag.getDoubleOr("z", 0)));
			}
			case "gauge" -> EventView.gauge(id, tag.getIntOr("value", 0), tag.getIntOr("max", 0));
			case "shake" -> EventCamera.shake(1);
			case "step", "strike" -> {
				EventCamera.shake(0.35F);
				strike = now;
			}
			case "rumble" -> EventCamera.shake(0.5F);
			case "hic" -> EventCamera.kick(RANDOM.nextBoolean() ? 9 : -9);
			case "zap" -> {
				EventCamera.kick(6);
				EventsHud.flash(0xFFFF4040, 260);
			}
			case "drive", "turn", "legs", "slot", "released" -> {
				if (tag.getStringOr("what", "").equals("released")) Hands.clear();
				else Hands.accept(tag.getStringOr("what", ""), tag);
			}
			case "snail" -> SnailView.moved(tag);
			case "hunter_at" -> EventProps.hunted(tag);
			case "bag_shake" -> {
				EventCamera.kick(RANDOM.nextBoolean() ? 5 : -5);
				EventCamera.shake(0.7F);
				EventsHud.shuffled();
			}
			case "bag_next" -> EventsHud.changed(tag.getIntOr("slot", 0));
			case "headshot" -> EventsHud.headshot(at);
			case "blink" -> EventsHud.flash(0xFFB98CFF, 260);
			case "success" -> EventsHud.success();
			case "failed" -> EventsHud.failed();
			case "spin" -> EventsHud.spin(tag);
			case "shuffle" -> EventsHud.shuffled();
			case "pulse" -> {
				EventCamera.shake(0.5F);
				for (AbstractClientPlayer p : Minecraft.getInstance().level.players()) PULSES.add(new Timed(p.position(), now, 26, 0, ""));
			}
			case "pop" -> {
				var player = Minecraft.getInstance().player;
				if (player != null) POPPED.put(player.getId(), now);
			}
			case "meteor" -> METEORS.add(new Meteor(at, at.add(RANDOM.nextInt(40) - 20, 60, RANDOM.nextInt(40) - 20), now, ticks));
			case "toll" -> EventsHud.toll(tag);
			case "geyser_vent" -> Ground3D.vent(at, now + ticks);
			case "foot" -> FEET.add(new Timed(at, now, ticks, tag.getDoubleOr("yaw", 0), ""));
			case "egg" -> EGGS.add(new Egg(EventView.point(tag.getCompoundOrEmpty("from")), at, tag.getDoubleOr("arc", 4), now, ticks, tag.getIntOr("rest", 20)));
			case "debris" -> DEBRIS.add(new Timed(at, now, 70, RANDOM.nextFloat() * 6, BuiltInRegistries.BLOCK.getKey(Block.stateById(tag.getIntOr("block", 1)).getBlock()).toString()));
			case "chute" -> CHUTES.put(tag.getIntOr("entity", -1), 0);
			case "shadow" -> SHADOWS.add(tag.getIntOr("entity", -1));
			case "ufo" -> {
				ufoGoal = at;
				if (ufo == null) ufo = at;
				ufoBeam = tag.getBooleanOr("beam", false);
			}
			case "confetti" -> confetti(at);
			default -> {
			}
		}
	}

	private static void confetti(Vec3 at) {
		for (int i = 0; i < 90; i++) {
			Minecraft.getInstance().level.addParticle(new DustParticleOptions(PARTY[i % PARTY.length], 1.4F), at.x + RANDOM.nextGaussian() * 0.8, at.y + RANDOM.nextGaussian() * 0.7 + 0.6, at.z + RANDOM.nextGaussian() * 0.8, RANDOM.nextGaussian() * 0.4, 0.5, RANDOM.nextGaussian() * 0.4);
			if (i % 6 == 0) Minecraft.getInstance().level.addParticle(ParticleTypes.FIREWORK, at.x, at.y, at.z, RANDOM.nextGaussian() * 0.25, 0.1 + RANDOM.nextDouble() * 0.25, RANDOM.nextGaussian() * 0.25);
		}
	}

	public static void tick() {
		EventBends.tick();
		dev.lockout.client.render.Plastic.tick(ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() && EventView.active("lego_world"));
		Bodies.tick();
		Morphs.tick();
		if (!ClientMatch.isEvents() || !ClientMatch.state.isPlaying()) {
			TornadoView.clear();
			TsunamiView.clear();
			if (ufo != null || !METEORS.isEmpty() || !CHUTES.isEmpty() || !SHADOWS.isEmpty()) clear();
			return;
		}
		float now = EventView.now();
		METEORS.removeIf(m -> now > m.at + m.ticks);
		EGGS.removeIf(e -> now > e.at + e.flight + e.rest);
		for (List<Timed> list : List.of(FEET, DEBRIS, PULSES)) list.removeIf(t -> now > t.at + t.ticks + (list == FEET ? 14 : 0));
		ClientLevel level = Minecraft.getInstance().level;
		CHUTES.entrySet().removeIf(c -> {
			Entity e = level.getEntity(c.getKey());
			c.setValue(c.getValue() + 1);
			return e == null ? c.getValue() > 60 : e.onGround();
		});
		if (EventView.get("ufo") == null) {
			ufo = null;
			ufoGoal = null;
		}
		if (EventView.get("shadow") == null) SHADOWS.clear();
		if (EventView.get("balloon") == null) POPPED.clear();
		for (Meteor m : METEORS) {
			Vec3 at = m.from.lerp(m.target, (now - m.at) / m.ticks);
			for (int i = 0; i < 4; i++) level.addAlwaysVisibleParticle(i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.CAMPFIRE_COSY_SMOKE, true, at.x + RANDOM.nextGaussian() * 0.5, at.y + RANDOM.nextGaussian() * 0.5, at.z + RANDOM.nextGaussian() * 0.5, 0, 0.02, 0);
		}
		weather(level, now);
		EventShow.tick(level);
		BodyPowers.tick(level);
		EventCarnival.tick(level);
		EventDanger.tick();
		EventGear.tick(level, now);
		Trip.tick(level);
		ChairsView.tick();
		Coaster.tick();
		BackroomsView.tick();
		Rush.tick(level, now);
		Slides.tick(level, now);
		Wonders.tick(level, now);
		Bending.tick(level, now);
		Slabs.tick(level);
		VirusView.tick(level, now);
		DeepView.tick(level);
		DreamView.tick(level, now);
		CrewView.tick(level, now);
		PercentView.tick(level, now);
		PiggyView.tick(level, now);
		TossView.tick(level, now);
		ChainView.tick(level);
		SurfView.tick(level);
		HopView.tick(level);
		RideView.tick(level);
		SkyView.tick(level, now);
		DroneView.tick(level);
		ExoView.tick(level);
		RagdollView.tick(level);
		TwistHud.tick();
		HeroView.tick(level, now);
		HardwareView.tick(level);
		FeastView.tick(level);
		BangView.tick(level, now);
		DuoView.tick(level);
		SickView.tick(level);
		GeneView.tick(level);
		NanoView.tick(level);
		StrikeView.tick(level, now);
		StatView.tick(level, now);
		HabitView.tick(level, now);
		TornadoView.tick(level);
		TsunamiView.tick(level);
	}

	/** Particles around the own eyes that only make sense on this screen. */
	private static void weather(ClientLevel level, float now) {
		Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
		if (EventView.active("wind_storm") || EventView.active("tilted_world")) {
			EventView.Live live = EventView.get(EventView.active("wind_storm") ? "wind_storm" : "tilted_world");
			Vec3 wind = new Vec3(live.data().getDoubleOr("wx", 0), 0, live.data().getDoubleOr("wz", 0));
			for (int i = 0; i < (live.id().equals("wind_storm") ? 9 : 2); i++) {
				Vec3 at = eye.subtract(wind.scale(8)).add(RANDOM.nextGaussian() * 9, RANDOM.nextGaussian() * 4, RANDOM.nextGaussian() * 9);
				level.addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.WHITE_ASH, at.x, at.y, at.z, wind.x * 1.1, 0.02, wind.z * 1.1);
			}
		}
		if (EventView.active("dense_fog") && RANDOM.nextInt(3) == 0) level.addParticle(ParticleTypes.WHITE_ASH, eye.x + RANDOM.nextGaussian() * 6, eye.y + RANDOM.nextGaussian() * 2, eye.z + RANDOM.nextGaussian() * 6, 0, 0, 0);
		if (EventView.active("gravity_flip")) for (int i = 0; i < 3; i++) level.addParticle(ParticleTypes.END_ROD, eye.x + RANDOM.nextGaussian() * 9, eye.y - 4 + RANDOM.nextDouble() * 6, eye.z + RANDOM.nextGaussian() * 9, 0, 0.18, 0);
		if (EventView.active("jupiter")) for (int i = 0; i < 3; i++) level.addParticle(ParticleTypes.ASH, eye.x + RANDOM.nextGaussian() * 7, eye.y + 4, eye.z + RANDOM.nextGaussian() * 7, 0, -0.6, 0);
		if (EventView.active("frozen_ground")) level.addParticle(ParticleTypes.SNOWFLAKE, eye.x + RANDOM.nextGaussian() * 6, eye.y + 3, eye.z + RANDOM.nextGaussian() * 6, 0, -0.05, 0);
	}

	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		EventProps.render(pose, out, camera, seconds, EventView.now());
		WorldLoad.render(pose, out, camera, EventView.now());
		EventGear.render(pose, out, camera, EventView.now());
		Figures.render(pose, out, camera, EventView.now());
		Trip.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		FeastView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		BangView.render(pose, out, camera, EventView.now());
		DuoView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		Rush.render(pose, out, camera, EventView.now());
		Slides.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		Wonders.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		Bending.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		Slabs.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		GunView.render(pose, out, camera, EventView.now());
		SniperView.render(pose, out, camera, EventView.now());
		PrismView.render(pose, out, camera, EventView.now());
		HomingView.render(pose, out, camera, EventView.now());
		BigTools.render(pose, out, camera, EventView.now());
		StrikeView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		StatView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		HabitView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		VirusView.render(pose, out, camera, EventView.now());
		DeepView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		PercentView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		PiggyView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		ChainView.render(pose, out, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		CrewView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		DreamView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		Morphs.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		BodyPowers.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		HeroEffects.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		HeroHud.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		FoamView.render(pose, out, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		SurfView.render(pose, out, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		HopView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		RideView.render(pose, out, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		ExoView.render(pose, out, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		SkyView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		DroneView.render(pose, out, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		ScooterView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		TornadoView.render(pose, out, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		TsunamiView.render(pose, out, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		NanoView.render(pose, out, camera, EventView.now(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		if (EventView.live().isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		ClientLevel level = client.level;
		float now = EventView.now();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		for (EventView.Live live : EventView.live()) {
			Vec3 spot = live.spot();
			switch (live.id()) {
				case "black_hole" -> hole(pose, out, camera, live, spot, now);
				case "laser_rope" -> laser(pose, out, camera, live, spot, now);
				case "airdrop" -> airdrop(pose, out, camera, live, spot, now);
				case "presents" -> live.data().getListOrEmpty("boxes").forEach(b -> present(pose, out, camera, EventView.point((CompoundTag) b), now));
				case "fire_drill" -> live.data().getListOrEmpty("fires").forEach(f -> beacon(pose, out, camera, EventView.point((CompoundTag) f), live, now));
				case "hot_potato", "crown" -> holder(pose, out, camera, live, level, now, partial);
				case "balloon" -> {
					if (live.started()) level.players().forEach(p -> balloon(pose, out, camera, p, now, partial));
				}
				case "master_smith" -> smith(pose, out, camera, client, now, partial);
				case "disco_floor" -> disco(pose, out, camera, client.player.getPosition(partial), now);
				default -> {
					if (EventShow.render(pose, out, camera, live, seconds, now, partial) || EventCarnival.render(pose, out, camera, live, now, partial)
							|| EventDanger.render(pose, out, camera, live, seconds, now) || ChairsView.render(pose, out, camera, live, now) || BackroomsView.render(pose, out, camera, live, now, partial)) continue;
					if (spot != null) beacon(pose, out, camera, spot, live, now);
				}
			}
		}
		EventShow.renderLoose(pose, out, camera, seconds, now, partial);
		for (Meteor m : METEORS) meteor(pose, out, camera, m, now);
		for (Timed foot : FEET) foot(pose, out, camera, foot, now);
		for (Egg egg : EGGS) egg(pose, out, camera, egg, now);
		for (Timed d : DEBRIS) debris(pose, out, camera, d, now);
		for (Timed p : PULSES) {
			float t = (now - p.at) / p.ticks;
			World3D.ring(pose, out, camera, p.pos.add(0, 0.2, 0), t * 17, t * 17 + 2.2, Style.alpha(0xFF8A6BFF, 0), Style.alpha(0xFF8A6BFF, 0.9F * (1 - t)));
		}
		Ground3D.render(pose, out, camera, now);
		CHUTES.keySet().forEach(id -> chute(pose, out, camera, level.getEntity(id), partial));
		if (ufo != null) ufo(pose, out, camera, now, seconds);
	}

	private static float fade(EventView.Live live, float now) {
		return Math.min(Style.easeOut((now - live.begin() + 20) / 20), Style.easeOut((live.end() - now) / 12));
	}

	/** Light column with rings, marks every place worth going to. */
	private static void beacon(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, EventView.Live live, float now) {
		float a = fade(live, now) * 0.55F;
		column(pose, out, camera, at, 0.32, 0.1, 70, GOLD, a);
		column(pose, out, camera, at, 0.75, 0.5, 26, GOLD, a * 0.35F);
		for (int i = 0; i < 3; i++) {
			float t = (now / 40 + i / 3F) % 1;
			World3D.ring(pose, out, camera, at.add(0, 0.08 + t * 2.4, 0), 1.1 - t * 0.5, 1.3 - t * 0.5, Style.alpha(GOLD, a * (1 - t)), 0);
		}
	}

	static void column(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, double bottom, double top, double height, int color, float alpha) {
		for (int i = 0; i < 4; i++) {
			double angle = i * Math.PI / 4;
			Vec3 side = new Vec3(Math.sin(angle), 0, Math.cos(angle));
			World3D.glow(pose, out, camera, at.add(side.scale(-bottom)), at.add(side.scale(bottom)), at.add(side.scale(top)).add(0, height, 0), at.add(side.scale(-top)).add(0, height, 0), Style.alpha(color, alpha), Style.alpha(color, 0));
		}
	}

	private static void meteor(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Meteor m, float now) {
		float t = (now - m.at) / m.ticks;
		Vec3 at = m.from.lerp(m.target, t);
		World3D.block(pose, out, camera, at, "magma_block", 1.5F, 1.4F, 1.6F, now * 14, now * 11);
		World3D.block(pose, out, camera, at.add(0.3, 0.4, 0), "blackstone", 1.1F, 1, 1.2F, now * 14 + 40, now * 11);
		Vec3 tail = m.from.subtract(m.target).normalize();
		Vec3 side = tail.cross(camera.subtract(at)).normalize();
		World3D.glow(pose, out, camera, at.add(side.scale(1.2)), at.subtract(side.scale(1.2)), at.add(tail.scale(13)).subtract(side.scale(0.2)), at.add(tail.scale(13)).add(side.scale(0.2)), 0xD0FF8A2A, 0x00FF3010);
		World3D.glow(pose, out, camera, at.add(side.scale(0.6)), at.subtract(side.scale(0.6)), at.add(tail.scale(8)).subtract(side.scale(0.1)), at.add(tail.scale(8)).add(side.scale(0.1)), 0xFFFFE9A0, 0x00FFB040);
		// The mark on the ground closes until the impact.
		double r = 4.5 * (1 - t) + 0.6;
		World3D.ring(pose, out, camera, m.target.add(0, 0.1, 0), r - 0.25, r, 0xE0FF4020, 0xE0FF4020);
		World3D.ring(pose, out, camera, m.target.add(0, 0.09, 0), 0, 4.5, 0x00FF4020, Style.alpha(0xFFFF4020, 0.25F + 0.2F * t));
	}

	/** A sole, a heel, five toes and a leg that vanishes in the clouds. */
	private static void foot(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Timed foot, float now) {
		float t = (now - foot.at) / foot.ticks;
		float yaw = (float) Math.toDegrees(foot.yaw);
		float pulse = 0.35F + 0.25F * Mth.sin(now * 0.6F);
		if (t < 1) {
			World3D.ring(pose, out, camera, foot.pos.add(0, 0.12, 0), 4.2, 4.6, Style.alpha(0xFFFF4020, pulse + 0.3F), 0);
			World3D.ring(pose, out, camera, foot.pos.add(0, 0.1, 0), 0, 4.4 * t, 0x20FF4020, Style.alpha(0xFFFF4020, 0.5F));
		}
		// Falls in the last third, rests for a moment, lifts off again.
		float up = t < 0.62F ? 46 : t < 1 ? 46 * (1 - Style.easeInOut((t - 0.62F) / 0.38F) * Style.easeInOut((t - 0.62F) / 0.38F)) : Math.max(0, now - foot.at - foot.ticks - 6) * 3;
		World3D.shadow(pose, out, camera, foot.pos.add(0, 0.05, 0), 5.5, 0.65F * Math.min(1, t) * Math.max(0, 1 - Math.max(0, now - foot.at - foot.ticks - 6) / 8));
		if (t < 0.6F) return;
		Vec3 at = foot.pos.add(0, up, 0);
		Vec3 ahead = new Vec3(Math.sin(foot.yaw), 0, Math.cos(foot.yaw));
		Vec3 side = new Vec3(ahead.z, 0, -ahead.x);
		World3D.block(pose, out, camera, at.add(0, 1.1, 0), "smooth_basalt", 5.4F, 2.2F, 8, yaw, 0);
		World3D.block(pose, out, camera, at.add(ahead.scale(-2)).add(0, 3.4, 0), "deepslate", 4.4F, 3.2F, 4.2F, yaw, 0);
		World3D.block(pose, out, camera, at.add(ahead.scale(-2.2)).add(0, 24, 0), "deepslate", 3.6F, 40, 3.6F, yaw, 0);
		for (int i = -2; i <= 2; i++) World3D.block(pose, out, camera, at.add(ahead.scale(4.5 - Math.abs(i) * 0.25)).add(side.scale(i * 1.05)).add(0, 0.7, 0), "smooth_basalt", 0.95F, 1.4F, 1.6F, yaw, 0);
		for (int i = 0; i < 4; i++) World3D.block(pose, out, camera, at.add(ahead.scale(-2.2)).add(0, 7 + i * 9, 0), "moss_block", 3.9F, 1.2F, 3.9F, yaw + i * 4, 0);
	}

	/** Comes down in a high arc, lies there for a moment and cracks open. */
	private static void egg(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Egg egg, float now) {
		float fly = (now - egg.at) / egg.flight;
		float rest = Math.clamp((now - egg.at - egg.flight) / egg.rest, 0, 1);
		if (rest >= 1) return;
		float t = Math.min(1, fly);
		Vec3 at = egg.from.lerp(egg.to, t).add(0, 4 * egg.arc * t * (1 - t) + 0.95, 0);
		World3D.shadow(pose, out, camera, egg.to.add(0, 0.04, 0), 1.3, 0.55F * t);
		World3D.ring(pose, out, camera, egg.to.add(0, 0.1, 0), 5.1, 5.5, Style.alpha(0xFFFF4020, 0.45F + 0.5F * rest), 0x30FF4020);
		World3D.ring(pose, out, camera, egg.to.add(0, 0.09, 0), 0, 5.3 * t, 0x00FF4020, Style.alpha(0xFFFF4020, 0.18F + 0.3F * rest));
		// Tumbles in the air, rocks on the ground.
		double tilt = t < 1 ? t * Math.PI * 4 : Math.sin(now * (0.7 + rest)) * 0.3 * (0.3 + rest);
		double swell = 1 + 0.14 * rest * (0.5 + 0.5 * Math.sin(now * 1.6));
		Vec3 way = egg.to.subtract(egg.from).multiply(1, 0, 1);
		Vec3 ahead = way.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : way.normalize();
		Vec3 side = new Vec3(ahead.z, 0, -ahead.x);
		Vec3 up = new Vec3(0, Math.cos(tilt), 0).add(ahead.scale(Math.sin(tilt)));
		Vec3 front = side.cross(up);
		int rows = 18, columns = 20;
		Vec3[][] grid = new Vec3[rows + 1][columns + 1];
		for (int i = 0; i <= rows; i++) for (int k = 0; k <= columns; k++) {
			double a = Math.PI * i / rows, b = 2 * Math.PI * k / columns;
			// Pointed at the top, round at the bottom.
			double y = Math.cos(a), r = Math.sin(a) * (1 - 0.2 * y) * 0.82 * swell;
			grid[i][k] = at.add(up.scale(y * 1.12 * swell)).add(side.scale(Math.cos(b) * r)).add(front.scale(Math.sin(b) * r));
		}
		for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
			Vec3 middle = grid[i][k].add(grid[i + 1][k + 1]).scale(0.5).subtract(at).normalize();
			float light = (float) Math.clamp(0.72 + 0.26 * middle.y + 0.12 * middle.x, 0.5, 1);
			int hash = (i * 73 ^ k * 151 ^ i * k * 31) & 15;
			int shell = hash == 3 || hash == 9 && i > 5 ? 0xFFB98A5C : hash < 7 ? 0xFFF7E8CC : 0xFFFBF0DA;
			// A zigzag line around the belly opens and glows.
			boolean crack = rest > 0.15F && i == 8 + (k % 4 < 2 ? k % 2 : 1 - k % 2) && k < columns * (0.2 + rest);
			int color = crack ? 0xFFFFA020 : Style.mix(Style.mix(0xFF4A3524, shell, light), 0xFFFF3A20, rest * 0.45F * (0.5F + 0.5F * Mth.sin(now * 1.6F)));
			World3D.quad(pose, out, camera, grid[i][k], grid[i][k + 1], grid[i + 1][k + 1], grid[i + 1][k], color, color);
		}
	}

	private static void debris(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Timed d, float now) {
		EventView.Live live = EventView.get("black_hole");
		if (live == null || live.spot() == null) return;
		float t = (now - d.at) / d.ticks;
		Vec3 way = d.pos.subtract(live.spot());
		double angle = t * t * 7 + d.yaw * 0.02;
		Vec3 turned = way.yRot((float) angle).scale(1 - t * t);
		float size = 1 - t * 0.8F;
		World3D.block(pose, out, camera, live.spot().add(turned), d.block, size, size, size, (float) (t * 500 + d.yaw * 60), t * 330);
	}

	private static void hole(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now) {
		if (at == null) return;
		float grow = live.started() ? Style.easeOut((now - live.begin()) / 200) * Style.easeOut(live.left() / 30F) : 0.12F + 0.05F * Mth.sin(now * 0.4F);
		double r = 3.4 * grow;
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		out.submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, buffer) -> {
			int rings = 14;
			for (int i = 0; i < rings; i++) for (int k = 0; k < 24; k++) {
				double a = Math.PI * i / rings, b = Math.PI * (i + 1) / rings, c = Math.PI * 2 * k / 24, d = Math.PI * 2 * (k + 1) / 24;
				double[][] corners = {{a, c}, {b, c}, {b, d}, {a, d}};
				for (double[] v : corners) buffer.addVertex(p, (float) (Math.sin(v[0]) * Math.sin(v[1]) * r), (float) (Math.cos(v[0]) * r), (float) (Math.sin(v[0]) * Math.cos(v[1]) * r)).setColor(0xFF030106);
			}
		});
		pose.popPose();
		// Light bends around it: one ring always faces the eye, the disk lies flat and spins.
		Vec3 look = camera.subtract(at).normalize();
		Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = right.cross(look);
		for (int i = 0; i < 40; i++) {
			double a = i * Math.PI / 20, b = (i + 1) * Math.PI / 20;
			Vec3 da = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
			Vec3 db = right.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
			World3D.glow(pose, out, camera, at.add(da.scale(r * 1.02)), at.add(db.scale(r * 1.02)), at.add(db.scale(r * 1.45)), at.add(da.scale(r * 1.45)), 0xE0FFD9A0, 0x00B060FF);
		}
		for (int band = 0; band < 3; band++) for (int i = 0; i < 36; i++) {
			double spin = now * (0.05 + 0.03 * (2 - band));
			double a = i * Math.PI / 18 + spin, b = (i + 1) * Math.PI / 18 + spin;
			double in = r * (1.35 + band * 0.55), outer = r * (1.95 + band * 0.6);
			float light = 0.35F + 0.4F * (float) Math.abs(Math.sin(i * 0.9 + band));
			int color = band == 0 ? 0xFFFFE0A8 : band == 1 ? 0xFFFF8A3C : 0xFFA040E0;
			Vec3 tilt = new Vec3(0, 0.22, 0);
			World3D.glow(pose, out, camera, at.add(disk(a, in, tilt)), at.add(disk(b, in, tilt)), at.add(disk(b, outer, tilt)), at.add(disk(a, outer, tilt)), Style.alpha(color, light), 0);
		}
	}

	private static Vec3 disk(double angle, double r, Vec3 tilt) {
		return new Vec3(Math.sin(angle) * r, Math.sin(angle) * r * tilt.y, Math.cos(angle) * r);
	}

	private static void laser(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now) {
		if (at == null) return;
		double r = live.data().getDoubleOr("radius", 9);
		float age = now - live.begin();
		World3D.ring(pose, out, camera, at.add(0, 0.07, 0), r - 0.2, r, 0xC0FF5030, 0xC0FF5030);
		World3D.shadow(pose, out, camera, at.add(0, 0.03, 0), 0.8, 0.5F);
		World3D.block(pose, out, camera, at.add(0, 0.5, 0), "polished_blackstone", 0.7F, 1, 0.7F, now * 3, 0);
		World3D.block(pose, out, camera, at.add(0, 1.05, 0), "redstone_block", 0.4F, 0.2F, 0.4F, now * 3, 0);
		if (age < 0) {
			World3D.ring(pose, out, camera, at.add(0, 0.09, 0), 0, r * (1 + age / 100), 0x10FF5030, 0x60FF5030);
			return;
		}
		double angle = angle(age);
		for (int i = 0; i < 2; i++) {
			Vec3 dir = new Vec3(Math.sin(angle + i * Math.PI), 0, Math.cos(angle + i * Math.PI));
			Vec3 a = at.add(dir.scale(0.4)).add(0, 0.42, 0), b = at.add(dir.scale(r)).add(0, 0.42, 0);
			for (int k = 0; k < 2; k++) {
				Vec3 w = k == 0 ? new Vec3(0, 0.07, 0) : new Vec3(dir.z, 0, -dir.x).scale(0.07);
				World3D.glow(pose, out, camera, a.add(w), a.subtract(w), b.subtract(w), b.add(w), 0xFFFFE0D0, 0xFFFFE0D0);
				World3D.glow(pose, out, camera, a.add(w.scale(3)), a.subtract(w.scale(3)), b.subtract(w.scale(3)), b.add(w.scale(3)), 0x90FF3020, 0x90FF3020);
			}
		}
	}

	/** The same turn the server calculates with. */
	private static double angle(float t) {
		return t < 340 ? t * 0.045 + t * t * 0.00009 : 340 * 0.045 + 340 * 340 * 0.00009 - (t - 340) * 0.1;
	}

	private static void airdrop(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now) {
		if (at == null) return;
		float left = live.data().getIntOr("land", 0) - now;
		if (left <= 0) {
			beacon(pose, out, camera, at, live, now);
			return;
		}
		double high = left * 0.27;
		// It swings below the parachute like a pendulum.
		float swing = 9 * Mth.sin(now * 0.07F) * (float) Math.min(1, high / 4), yaw = now * 0.8F;
		Vec3 top = at.add(Math.sin(now / 24) * 0.8, high + 4.2, Math.cos(now / 31) * 0.8);
		Vec3 crate = top.add(Math.sin(Math.toRadians(swing)) * 3.4, -3.5, 0);
		World3D.block(pose, out, camera, crate, "spruce_planks", 1.5F, 1.3F, 1.5F, yaw, swing * 0.7F);
		for (int i = -1; i <= 1; i += 2) World3D.block(pose, out, camera, crate.add(0, i * 0.58, 0), "stripped_dark_oak_log", 1.6F, 0.2F, 1.6F, yaw, swing * 0.7F);
		World3D.block(pose, out, camera, crate, "red_wool", 1.56F, 1.36F, 0.24F, yaw, swing * 0.7F);
		World3D.block(pose, out, camera, crate, "red_wool", 0.24F, 1.36F, 1.56F, yaw, swing * 0.7F);
		canopy(pose, out, camera, crate.add(0, 0.7, 0), 2.9, 3.6, 0xFFE8483C, 0xFFF4EFE3);
		World3D.shadow(pose, out, camera, at.add(0, 0.03, 0), 3.2, (float) (0.6 / (1 + high * 0.06)));
		World3D.ring(pose, out, camera, at.add(0, 0.1, 0), 1.5, 1.8, Style.alpha(GOLD, 0.7F), 0);
		column(pose, out, camera, at, 0.32, 0.1, 40, GOLD, 0.35F);
	}

	/** Every panel bulges a little and the whole thing breathes, like cloth full of air. */
	private static void canopy(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, double r, double height, int first, int second) {
		int parts = 12, rows = 6;
		float now = EventView.now();
		double breath = 1 + 0.03 * Math.sin(now * 0.18);
		for (int i = 0; i < parts; i++) {
			int color = World3D.tone(at, i % 2 == 0 ? first : second);
			for (int half = 0; half < 2; half++) {
				double a = (i + half * 0.5) * Math.PI * 2 / parts, b = a + Math.PI / parts;
				for (int k = 0; k < rows; k++) {
					Vec3 a0 = cloth(a, k / (double) rows, half == 0 ? 0 : 1, r * breath), b0 = cloth(b, k / (double) rows, half == 0 ? 1 : 0, r * breath);
					Vec3 a1 = cloth(a, (k + 1) / (double) rows, half == 0 ? 0 : 1, r * breath), b1 = cloth(b, (k + 1) / (double) rows, half == 0 ? 1 : 0, r * breath);
					float side = 0.86F + 0.14F * (float) Math.sin(a + 0.7);
					World3D.quad(pose, out, camera, at.add(a0).add(0, height, 0), at.add(b0).add(0, height, 0), at.add(b1).add(0, height, 0), at.add(a1).add(0, height, 0),
							Style.mix(0xFF000000, color, side * (0.72F + 0.28F * k / rows)), Style.mix(0xFF000000, color, side * (0.72F + 0.28F * (k + 1) / rows)));
				}
			}
			double a = i * Math.PI * 2 / parts;
			line(pose, out, camera, at, at.add(cloth(a, 0, 0, r * breath)).add(0, height, 0), 0.016, World3D.tone(at, 0xFFD8D2C4));
		}
	}

	/** @param up 0 at the seam, 1 at the top */
	private static Vec3 cloth(double angle, double up, int middle, double r) {
		double bend = up * Math.PI / 2, out = Math.cos(bend) * (1 + middle * 0.06), flutter = up == 0 ? 0.04 * Math.sin(angle * 5 + EventView.now() * 0.5) + middle * 0.12 : 0;
		return new Vec3(Math.sin(angle) * out * r, (Math.sin(bend) * 0.62 + flutter) * r, Math.cos(angle) * out * r);
	}

	static void line(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 a, Vec3 b, double width, int color) {
		Vec3 side = b.subtract(a).cross(camera.subtract(a)).normalize().scale(width);
		World3D.quad(pose, out, camera, a.add(side), a.subtract(side), b.subtract(side), b.add(side), color, color);
	}

	private static void chute(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Entity e, float partial) {
		if (e == null) return;
		canopy(pose, out, camera, e.getPosition(partial).add(0, e.getBbHeight() * 0.8, 0), 1.3 + e.getBbWidth() * 0.4, 1.9, 0xFF3C8CE8, 0xFFF4EFE3);
	}

	private static void present(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float now) {
		if (at == null) return;
		int look = Math.floorMod(Mth.floor(at.x) * 7 + Mth.floor(at.z) * 3, 4);
		String paper = List.of("red_concrete", "lime_concrete", "light_blue_concrete", "purple_concrete").get(look);
		String ribbon = List.of("white_concrete", "red_concrete", "yellow_concrete", "gold_block").get(look);
		World3D.shadow(pose, out, camera, at.add(0, 0.03, 0), 0.85, 0.5F);
		// Every few seconds one of them cannot wait.
		float jump = Math.max(0, Mth.sin(now * 0.21F + look * 2)) > 0.93F ? Math.abs(Mth.sin(now * 1.2F)) * 0.12F : 0;
		Vec3 p = at.add(0, jump, 0);
		float yaw = look * 23 + (jump > 0 ? Mth.sin(now * 2) * 5 : 0);
		World3D.block(pose, out, camera, p.add(0, 0.36, 0), paper, 0.78F, 0.72F, 0.78F, yaw, 0);
		World3D.block(pose, out, camera, p.add(0, 0.36, 0), ribbon, 0.8F, 0.73F, 0.16F, yaw, 0);
		World3D.block(pose, out, camera, p.add(0, 0.36, 0), ribbon, 0.16F, 0.73F, 0.8F, yaw, 0);
		World3D.block(pose, out, camera, p.add(0, 0.76, 0), paper, 0.86F, 0.14F, 0.86F, yaw, 0);
		World3D.block(pose, out, camera, p.add(0, 0.9, 0), ribbon, 0.34F, 0.14F, 0.12F, yaw + 35, 20);
		World3D.block(pose, out, camera, p.add(0, 0.9, 0), ribbon, 0.34F, 0.14F, 0.12F, yaw - 35, -20);
		World3D.ring(pose, out, camera, at.add(0, 0.05, 0), 0.5, 0.95, Style.alpha(GOLD, 0.35F + 0.2F * Mth.sin(now * 0.15F)), 0);
	}

	private static void holder(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, ClientLevel level, float now, float partial) {
		Entity e = level.getEntity(live.data().getIntOr("holderId", -1));
		if (e == null || !live.started()) return;
		boolean potato = live.id().equals("hot_potato");
		if (!potato && e instanceof net.minecraft.world.entity.player.Player) {
			// The crown itself sits on the head, see BodyPowers.
			Vec3 feet = e.getPosition(partial);
			World3D.ring(pose, out, camera, feet.add(0, 0.08, 0), 1.4, 1.9, Style.alpha(GOLD, 0.6F), 0);
			return;
		}
		Vec3 at = e.getPosition(partial).add(0, e.getBbHeight() + (potato ? 0.85 : 0.55) + Math.sin(now * 0.12) * 0.06, 0);
		int[] fuse = EventView.gauge("hot_potato");
		float heat = potato && fuse != null ? 1 - fuse[0] / 200F : 0;
		World3D.item(pose, out, camera, at, Panel.stack(potato ? "baked_potato" : "golden_helmet"), 0.8F + 0.25F * heat * (1 + Mth.sin(now * (0.4F + heat * 1.8F))), now * 5);
		World3D.ring(pose, out, camera, e.getPosition(partial).add(0, 0.08, 0), 1.4, 1.9, Style.alpha(potato ? 0xFFFF5020 : GOLD, 0.6F), 0);
	}

	private static void balloon(PoseStack pose, SubmitNodeCollector out, Vec3 camera, AbstractClientPlayer p, float now, float partial) {
		if (POPPED.containsKey(p.getId()) || p.isSpectator()) return;
		Vec3 feet = p.getPosition(partial);
		Vec3 hand = feet.add(Vec3.directionFromRotation(0, p.getViewYRot(partial) + 60).scale(0.45)).add(0, p.getBbHeight() * 0.62, 0);
		Vec3 at = feet.add(Math.sin(now * 0.05) * 0.25, 4.1 + Math.sin(now * 0.08) * 0.1, Math.cos(now * 0.06) * 0.25);
		int paint = World3D.tone(at, BALLOONS[Math.floorMod(p.getId(), BALLOONS.length)]);
		// Leans against its way, like a balloon on a string does.
		Vec3 lean = p.getDeltaMovement().multiply(-0.8, 0, -0.8);
		int rows = 12, columns = 16;
		for (int i = 0; i < rows; i++) for (int k = 0; k < columns; k++) {
			Vec3 a0 = rubber(i, k, rows, columns, now), a1 = rubber(i, k + 1, rows, columns, now), b0 = rubber(i + 1, k, rows, columns, now), b1 = rubber(i + 1, k + 1, rows, columns, now);
			Vec3 n = a0.add(b1).normalize();
			float light = (float) Math.clamp(0.7 + 0.3 * n.y + 0.1 * n.x, 0.45, 1);
			// The window that every balloon mirrors.
			boolean shine = i > 1 && i < 5 && k > 1 && k < 4;
			int c = shine ? Style.mix(paint, 0xFFFFFFFF, 0.65F) : Style.mix(0xFF000000, paint, light);
			World3D.quad(pose, out, camera, at.add(a0).add(lean.scale(1 + a0.y)), at.add(a1).add(lean.scale(1 + a1.y)), at.add(b1).add(lean.scale(1 + b1.y)), at.add(b0).add(lean.scale(1 + b0.y)), c, c);
		}
		for (int i = 0; i < 4; i++) {
			double a = i * Math.PI / 2, b = a + Math.PI / 2;
			World3D.quad(pose, out, camera, at.add(Math.sin(a) * 0.14, -1.12, Math.cos(a) * 0.14), at.add(Math.sin(b) * 0.14, -1.12, Math.cos(b) * 0.14), at.add(0, -0.92, 0), at.add(0, -0.92, 0), Style.mix(paint, 0xFF000000, 0.35F), Style.mix(paint, 0xFF000000, 0.2F));
		}
		line(pose, out, camera, hand, at.add(0, -0.95, 0), feet.distanceToSqr(camera) < 4 ? 0.003 : 0.015, 0xFFF4EFE3);
	}

	private static final int[] BALLOONS = {0xFFF0342E, 0xFFFFC21E, 0xFF38A8F5, 0xFF62D23A, 0xFFE64AC0};

	/** Round at the top, narrow at the knot. */
	private static Vec3 rubber(int i, int k, int rows, int columns, float now) {
		double a = Math.PI * i / rows, b = 2 * Math.PI * k / columns, y = Math.cos(a), wide = Math.sin(a) * (0.82 + 0.14 * y) * (1 + 0.015 * Math.sin(now * 0.3));
		return new Vec3(Math.sin(b) * wide, y > 0 ? y * 0.92 : y * 1.02, Math.cos(b) * wide);
	}

	private static void smith(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Minecraft client, float now, float partial) {
		Vec3 at = client.player.getPosition(partial).add(Vec3.directionFromRotation(0, client.player.getViewYRot(partial)).scale(2.6));
		float swing = Math.clamp((now - strike) / 24F, 0, 1);
		// The hammer rises slowly and comes down fast.
		float lift = swing < 0.75F ? Style.easeInOut(swing / 0.75F) : 1 - Style.easeInOut((swing - 0.75F) * 4);
		float yaw = client.player.getViewYRot(partial);
		World3D.shadow(pose, out, camera, at.add(0, 0.02, 0), 0.95, 0.55F);
		World3D.block(pose, out, camera, at.add(0, 0.5, 0), "anvil", 1, 1, 1, client.player.getViewYRot(partial), 0);
		// It turns around the end of its handle, which somebody invisible holds next to the anvil.
		Vec3 side = Vec3.directionFromRotation(0, yaw + 90);
		float turn = -52 + lift * 74 + (swing < 0.12F ? 9 * Mth.sin(swing * 60) * (1 - swing / 0.12F) : 0);
		pose.pushPose();
		Vec3 grip = at.add(side.scale(-0.95)).add(0, 1.02 + lift * 0.42, 0);
		pose.translate(grip.x - camera.x, grip.y - camera.y, grip.z - camera.z);
		pose.rotate(com.mojang.math.Axis.YP.rotationDegrees(-yaw));
		pose.rotate(com.mojang.math.Axis.ZP.rotationDegrees(turn));
		World3D.part(pose, out, new ItemStack(net.minecraft.world.item.Items.MACE), -0.62F, 0.62F, 0, 1.35F, 1.35F, 1.35F, World3D.around(grip));
		pose.popPose();
		if (swing < 0.3F) {
			float t = swing / 0.3F;
			World3D.flare(pose, out, camera, at.add(0, 1.12, 0), 0.9F * (1 - t), Style.alpha(0xFFFFF0B0, 0.9F * (1 - t)), 0x00FF8A20);
			World3D.lights(pose, out, camera, to -> {
				// Sparks fly off in arcs.
				for (int i = 0; i < 22; i++) {
					double a = i * 2.4 + strike, v = 1.4 + i % 5 * 0.5, up = 1.7 + i % 4 * 0.55, q = t * 0.75, p = Math.max(0, q - 0.07);
					Vec3 one = at.add(Math.sin(a) * v * p, 1.08 + up * p - 3.4 * p * p, Math.cos(a) * v * p), two = at.add(Math.sin(a) * v * q, 1.08 + up * q - 3.4 * q * q, Math.cos(a) * v * q);
					World3D.ray(to, camera, one, two, 0.025, Style.alpha(0xFFFF8A20, 0.3F * (1 - t)), Style.alpha(0xFFFFE8A0, 1 - t));
				}
			});
		}
		if (swing < 0.2F) World3D.ring(pose, out, camera, at.add(0, 1.05, 0), swing * 6, swing * 6 + 0.4, Style.alpha(0xFFFFB040, 1 - swing * 5), 0);
	}

	private static void disco(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 player, float now) {
		Vec3 ball = player.add(0, 7, 0);
		World3D.block(pose, out, camera, ball, "iron_block", 0.9F, 0.9F, 0.9F, now * 3, 0);
		World3D.block(pose, out, camera, ball, "diamond_block", 0.8F, 0.8F, 0.8F, now * 3 + 45, 45);
		for (int i = 0; i < 6; i++) {
			double a = now * 0.04 * (i % 2 == 0 ? 1 : -1) + i * Math.PI / 3;
			Vec3 foot = player.add(Math.sin(a) * 5, 0.1, Math.cos(a) * 5);
			Vec3 side = new Vec3(Math.cos(a), 0, -Math.sin(a));
			World3D.glow(pose, out, camera, ball.add(side.scale(0.1)), ball.subtract(side.scale(0.1)), foot.subtract(side.scale(0.9)), foot.add(side.scale(0.9)), 0xA0000000 | PARTY[i], 0x18000000 | PARTY[i]);
			World3D.ring(pose, out, camera, foot, 0, 1.1, 0x90000000 | PARTY[i], PARTY[i]);
		}
	}

	private static void ufo(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float seconds) {
		ufo = ufo.lerp(ufoGoal, 1 - Math.exp(-seconds * 6));
		Vec3 at = ufo.add(0, Math.sin(now * 0.06) * 0.4, 0);
		float spin = now * 2.4F;
		for (int i = 0; i < 4; i++) {
			World3D.block(pose, out, camera, at, "iron_block", 11, 0.8F, 4.6F, spin + i * 45, 0);
			World3D.block(pose, out, camera, at.add(0, 0.7, 0), "light_gray_concrete", 7.5F, 0.8F, 3.2F, spin + i * 45, 0);
			World3D.block(pose, out, camera, at.add(0, -0.6, 0), "gray_concrete", 7, 0.6F, 3, spin + i * 45, 0);
		}
		World3D.block(pose, out, camera, at.add(0, 1.7, 0), "lime_stained_glass", 3, 1.8F, 3, spin, 0);
		World3D.block(pose, out, camera, at.add(0, 1.7, 0), "lime_stained_glass", 2.9F, 1.7F, 2.9F, spin + 45, 0);
		for (int i = 0; i < 12; i++) {
			double a = Math.toRadians(-spin) + i * Math.PI / 6;
			boolean on = (i + (int) (now / 4)) % 3 == 0;
			World3D.block(pose, out, camera, at.add(Math.sin(a) * 5.3, 0, Math.cos(a) * 5.3), on ? "sea_lantern" : "red_concrete", 0.5F, 0.5F, 0.5F, spin, 0);
		}
		Vec3 floor = World3D.ground(at.add(0, -1, 0), 40);
		if (floor != null) World3D.shadow(pose, out, camera, floor.add(0, 0.02, 0), 7, 0.45F);
		if (!ufoBeam) return;
		for (int i = 0; i < 24; i++) {
			double a = i * Math.PI / 12, b = (i + 1) * Math.PI / 12;
			Vec3 da = new Vec3(Math.sin(a), 0, Math.cos(a)), db = new Vec3(Math.sin(b), 0, Math.cos(b));
			World3D.glow(pose, out, camera, at.add(da.scale(1.4)).add(0, -0.9, 0), at.add(db.scale(1.4)).add(0, -0.9, 0), at.add(db.scale(3.6)).add(0, -26, 0), at.add(da.scale(3.6)).add(0, -26, 0), 0x8060FF90, 0x2060FF90);
		}
		for (int i = 0; i < 5; i++) {
			float t = (now / 50 + i / 5F) % 1;
			World3D.ring(pose, out, camera, at.add(0, -26 + t * 25, 0), 3.3 - t * 2, 3.6 - t * 2, Style.alpha(0xFF90FFB0, 0.7F * (1 - t)), 0);
		}
	}
}
