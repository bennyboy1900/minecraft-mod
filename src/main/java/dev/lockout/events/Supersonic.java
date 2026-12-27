package dev.lockout.events;

import dev.lockout.core.Flight;
import dev.lockout.core.Pace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Two jumps and off into the sky: bare hands first, then jet wings, and at the end nothing is left but a flash of light in
 * a colour of one's own. The flight itself happens on the client, because players move themselves in Minecraft.
 */
final class Supersonic extends Impact {
	/** Somebody who has just crashed does not fly for so many ticks. */
	private static final int DAZED = 14;

	private static final class Flyer {
		int form;
		/** Blocks per tick, and the most of the last moments: a crash is only reported when it is already over. */
		double pace, peak;
		Vec3 last, way = Vec3.ZERO;
	}

	private final Map<UUID, Flyer> flyers = new HashMap<>();
	private final Map<UUID, Integer> crashed = new HashMap<>();
	private final Map<UUID, Integer> hits = new HashMap<>();
	private final CompoundTag colors = new CompoundTag();
	private final List<Integer> free = new ArrayList<>();

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("body");
		g.add("supersonic", "firework_rocket", "mixed", 3, 100, 1.4, "body push gravity speed camera picture sneak", s -> s.outside() && s.room(4), Supersonic::new);
		return g.list;
	}

	@Override
	protected void start() {
		data.put("colors", colors);
	}

	@Override
	protected void join(ServerPlayer p) {
		land(p);
		String id = p.getUUID().toString();
		if (colors.contains(id)) return;
		if (free.isEmpty()) {
			for (int c : Flight.COLORS) free.add(c);
			Collections.shuffle(free);
		}
		colors.putInt(id, 0xFF000000 | free.removeLast());
		match.markDirty();
		sound(p, SoundEvents.BREEZE_CHARGE, 0.8F, 1.4F);
	}

	@Override
	protected void leave(ServerPlayer p) {
		land(p);
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			land(p);
			// It can be a long way down.
			featherLanding(p, 900);
		}
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void tick() {
		aftermath();
		List<ServerPlayer> all = players();
		for (int i = 0; i < all.size(); i++) for (int k = i + 1; k < all.size(); k++) meet(all.get(i), all.get(k));
		for (ServerPlayer p : all) {
			Flyer f = flyers.get(p.getUUID());
			if (f != null) f.last = p.position();
		}
	}

	@Override
	protected void tick(ServerPlayer p) {
		featherLanding(p, 200);
		Flyer f = flyers.get(p.getUUID());
		if (f == null) {
			gauge(p, 0, 50);
			return;
		}
		if (p.isFallFlying()) p.stopFallFlying();
		p.resetFallDistance();
		ServerLevel level = p.level();
		f.way = p.getKnownMovement();
		f.pace = Math.min(Flight.FASTEST, f.way.length());
		f.peak = Math.max(f.pace, f.peak * 0.93);
		gauge(p, Pace.shown(f.pace) / 10, 50);
		// For everybody who has just come close enough to see it.
		if (every(20)) tell(p, f.form);
		if (f.pace > 1.2 && every(4)) for (double d = 0; d <= f.pace * 42; d += 48)
			level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(BlockPos.containing(p.position().add(f.way.scale(d / f.pace)))), 2);
		if (f.pace > 0.9) ram(p, level, f);
	}

	/** Whatever is in the way is swept aside. */
	private void ram(ServerPlayer p, ServerLevel level, Flyer f) {
		AABB swept = p.getBoundingBox().inflate(f.form == Flight.BOLT ? 2.2 : 0.9).expandTowards(f.way.scale(-1));
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, swept, e -> e.isAlive() && !(e instanceof ServerPlayer))) {
			if (time - hits.getOrDefault(e.getUUID(), -40) < 20) continue;
			hits.put(e.getUUID(), time);
			push(e, f.way.normalize().scale(Math.min(3, 0.6 + f.pace * 0.5)).add(0, 0.5, 0));
			e.hurtServer(level, p.damageSources().playerAttack(p), (float) (4 + f.pace * 5));
			sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
			particles(level, ParticleTypes.EXPLOSION, e.position().add(0, 0.8, 0), 1, 0, 0);
		}
	}

	// ------------------------------------------------------------------ what the client reports

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (what.equals("sky")) form(p, value);
		else if (what.equals("sky_boost")) {
			if (!flyers.containsKey(p.getUUID())) return;
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", p.getId());
			tag.putBoolean("on", value > 0);
			for (ServerPlayer o : match.online()) if (o != p) show(o, "sky_boost", tag.copy());
		}
		else if (what.equals("sky_roll")) {
			if (!flyers.containsKey(p.getUUID())) return;
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", p.getId());
			tag.putInt("side", value < 0 ? -1 : 1);
			for (ServerPlayer o : match.online()) if (o != p) show(o, "sky_roll", tag.copy());
		} else if (what.startsWith("sky_crash:")) crash(p, what.substring(10), value);
	}

	private void form(ServerPlayer p, int form) {
		if (form < Flight.OFF || form > Flight.BOLT || p.isPassenger() || p.isSpectator()) return;
		if (form == Flight.OFF) {
			land(p);
			return;
		}
		Integer since = crashed.get(p.getUUID());
		if (since != null && time - since < DAZED) return;
		Flyer f = flyers.computeIfAbsent(p.getUUID(), id -> new Flyer());
		int before = f.form;
		f.form = form;
		if (form == before) return;
		tell(p, form);
		Phase.rustle(p, true);
		if (form < before) return;
		ServerLevel level = p.level();
		Vec3 at = p.position().add(0, 0.9, 0);
		switch (form) {
			case Flight.FREE -> {
				sound(p, SoundEvents.BREEZE_JUMP, 1, 0.8F);
				sound(p, SoundEvents.TRIDENT_RIPTIDE_1, 0.7F, 1.2F);
				farParticles(level, ParticleTypes.GUST_EMITTER_SMALL, p.position(), 1, 0, 0);
				farParticles(level, ParticleTypes.CLOUD, p.position(), 30, 0.5, 0.12);
			}
			case Flight.JETS -> {
				sound(p, SoundEvents.PISTON_EXTEND, 1.5F, 1.5F);
				sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 2, 1.2F);
				sound(p, SoundEvents.FIRECHARGE_USE, 2, 0.7F);
				sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.4F, 1.4F);
			}
			default -> {
				sound(p, SoundEvents.WARDEN_SONIC_BOOM, 6, 0.8F);
				sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 6, 1.5F);
				sound(p, SoundEvents.TRIDENT_THUNDER, 5, 1.3F);
				sound(p, SoundEvents.TOTEM_USE, 1.2F, 1.6F);
				farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
				farParticles(level, ParticleTypes.END_ROD, at, 80, 0.6, 0.5);
			}
		}
	}

	private void land(ServerPlayer p) {
		if (flyers.remove(p.getUUID()) == null) return;
		Phase.rustle(p, false);
		p.resetFallDistance();
		tell(p, Flight.OFF);
	}

	private void tell(ServerPlayer p, int form) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("form", form);
		showAll("sky", tag);
	}

	// ------------------------------------------------------------------ crash

	private int color(ServerPlayer p) {
		return colors.getIntOr(p.getUUID().toString(), 0xFFFFB060);
	}

	/** @param words the way it was going, in three numbers */
	private void crash(ServerPlayer p, String words, int value) {
		Flyer f = flyers.get(p.getUUID());
		String[] parts = words.split(",");
		if (f == null || parts.length != 3) return;
		Vec3 ahead;
		try {
			ahead = new Vec3(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2])).normalize();
		} catch (NumberFormatException e) {
			return;
		}
		if (!Double.isFinite(ahead.lengthSqr()) || ahead.lengthSqr() < 0.5) return;
		// The client knows best how fast it was, but nobody was faster than the server has seen.
		double speed = Math.min(Flight.FASTEST, Math.clamp(value / 100.0, 0, f.peak + 0.7));
		if (speed < Flight.SOFT * 0.8) return;
		land(p);
		crashed.put(p.getUUID(), time);
		Vec3 at = p.position().add(ahead.scale(0.9)).add(0, 0.9, 0);
		CompoundTag tag = crash(at, flat(p, ahead), speed, p);
		tag.putInt("color", color(p));
		showAll("crash", tag);
		impact(p.level(), at, ahead, speed, List.of(p));
		thrown(p, flat(p, ahead).scale(-1), speed);
		say(p, "crash", Pace.shown(speed));
	}

	/** Along the ground. Whoever comes straight from above flies away backwards. */
	private static Vec3 flat(ServerPlayer p, Vec3 way) {
		Vec3 flat = way.multiply(1, 0, 1);
		return flat.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, p.getYRot()) : flat.normalize();
	}

	/** Two on the same line, somewhere up there. */
	private void meet(ServerPlayer a, ServerPlayer b) {
		Flyer fa = flyers.get(a.getUUID()), fb = flyers.get(b.getUUID());
		if (fa == null || fb == null || fa.last == null || fb.last == null || a.level() != b.level()) return;
		Vec3 a0 = fa.last, b0 = fb.last, a1 = a.position(), b1 = b.position();
		// Somebody who was teleported has not flown there.
		if (a0.distanceTo(a1) > 24 || b0.distanceTo(b1) > 24) return;
		double together = fa.pace + fb.pace;
		// Flying side by side and touching is no crash.
		if (together < 1.6 || fa.way.distanceTo(fb.way) < together * 0.35) return;
		Vec3 from = b0.subtract(a0), way = b1.subtract(b0).subtract(a1.subtract(a0));
		double t = Flight.meet(from.x, from.y, from.z, way.x, way.y, way.z, 1.6 + together * 0.1);
		if (t < 0) return;
		Vec3 at = a0.lerp(a1, t).lerp(b0.lerp(b1, t), 0.5).add(0, 0.9, 0), va = fa.way, vb = fb.way;
		for (ServerPlayer p : List.of(a, b)) {
			land(p);
			crashed.put(p.getUUID(), time);
		}
		CompoundTag tag = crash(at, flat(b, vb).scale(-1), together, a, b);
		tag.putBoolean("clash", true);
		tag.putInt("color", color(a));
		tag.putInt("color2", color(b));
		showAll("crash", tag);
		impact(a.level(), at, null, together, List.of(a, b));
		Vec3 awayA = flat(a, va.length() > 0.3 ? va.scale(-1) : vb), awayB = flat(b, vb.length() > 0.3 ? vb.scale(-1) : va);
		thrown(a, awayA, together);
		thrown(b, awayB, together);
		int kmh = (int) Math.round(together * Pace.KMH);
		say(a, "clash", b.getName(), kmh);
		say(b, "clash", a.getName(), kmh);
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.FLY_INTO_WALL) ? 0 : amount;
	}
}
