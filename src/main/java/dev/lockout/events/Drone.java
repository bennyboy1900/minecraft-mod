package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Goggles on, and the player is a drone. So the world loads around the drone all by itself, and a doll with the face and the
 * armour of the player stays behind as the body. Like every movement of a player the flight itself happens on the client.
 */
public final class Drone extends Run {
	/** Ticks between putting on the goggles and the first picture. */
	public static final int BOOT = 16;
	/** How much TNT one player gets, and how far the signal reaches. */
	public static final int BOMBS = 8, RANGE = 1200;
	/** What a pilot reports about the end of a flight. */
	public static final int CRASH = 0, DROWNED = 1;
	/** With this much health left the goggles come off by themselves. */
	private static final float ENOUGH = 10;
	private static final int PAUSE = 30;
	/** What is worth a message. Whatever lies underground only counts when the drone is down there as well. */
	private static final Set<String> SIGHTS = Set.of("village", "pillager_outpost", "desert_pyramid", "jungle_pyramid", "swamp_hut", "igloo", "mansion", "monument", "shipwreck", "ocean_ruin", "ruined_portal",
			"stronghold", "trial_chambers", "ancient_city", "fortress", "bastion_remnant", "end_city"), DEEP = Set.of("stronghold", "trial_chambers", "ancient_city");

	private static final class Pilot {
		/** When the goggles went on. Until {@link #body} is there, everybody still stands on their own feet. */
		final int since;
		ServerLevel level;
		Mannequin body;
		/** Last place of the body, in case it is gone. */
		Vec3 rest, last, way = Vec3.ZERO;
		float yaw, pitch;
		/** What somebody has put on the head of the body. */
		ItemStack hat = ItemStack.EMPTY;
		ServerPlayer carrier;
		String lost;
		final Map<String, Integer> notes = new HashMap<>();

		Pilot(int since) {
			this.since = since;
		}
	}

	private final Map<UUID, Pilot> pilots = new HashMap<>();
	private final Map<UUID, Integer> ready = new HashMap<>(), dropped = new HashMap<>(), loaded = new HashMap<>();
	private final List<PrimedTnt> bombs = new ArrayList<>();
	private final Set<String> found = new HashSet<>();
	/** The body has been hit, and its owner feels it. */
	private boolean feels;

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mechanics");
		g.add("drone", "ender_eye", "good", 3, 60, 1.5, "body camera picture push gravity speed sneak swing input ground", s -> true, Drone::new);
		return g.list;
	}

	// ------------------------------------------------------------------ goggles on, goggles off

	private Pilot flight(Entity p) {
		Pilot c = pilots.get(p.getUUID());
		return c != null && c.body != null ? c : null;
	}

	private void goggles(ServerPlayer p) {
		if (ready.getOrDefault(p.getUUID(), 0) > time || left() < 60 || p.isPassenger() || p.isSpectator() || p.isSleeping()) return;
		if (!p.onGround()) {
			say(p, "stand");
			return;
		}
		p.closeContainer();
		p.stopUsingItem();
		pilots.put(p.getUUID(), new Pilot(time));
		tell(p, true, "");
		sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 1.3F);
	}

	private void launch(ServerPlayer p, Pilot c) {
		ServerLevel level = p.level();
		c.level = level;
		c.rest = p.position();
		c.yaw = p.getYRot();
		c.pitch = p.getXRot();
		c.body = spawn(EntityTypes.MANNEQUIN, level, p.position(), m -> {
			m.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(p.getGameProfile()));
			m.setHideDescription(true);
			m.setCustomName(p.getDisplayName().copy());
			m.setCustomNameVisible(true);
			m.setMainArm(p.getMainArm());
			m.getEntityData().set(Avatar.DATA_PLAYER_MODE_CUSTOMISATION, p.getEntityData().get(Avatar.DATA_PLAYER_MODE_CUSTOMISATION));
			for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) m.setItemSlot(slot, p.getItemBySlot(slot).copy());
			var size = m.getAttribute(Attributes.SCALE);
			if (size != null) size.setBaseValue(p.getAttributeValue(Attributes.SCALE));
			m.setYRot(p.getYRot());
			m.setYHeadRot(p.getYRot());
			m.setYBodyRot(p.getYRot());
		});
		if (c.body == null) {
			pilots.remove(p.getUUID());
			tell(p, false, "");
			return;
		}
		// Whoever was after the player now stands in front of the doll.
		for (Mob m : mobs(level, c.rest, 48)) if (m.getTarget() == p) m.setTarget(c.body);
		Shape.become(p, "drone");
		Phase.rustle(p, true);
		p.clearFire();
		Vec3 start = start(p);
		p.teleportTo(start.x, start.y, start.z);
		p.resetFallDistance();
		c.last = start;
		tell(p, true, "");
		state(p, c);
		sound(level, start, SoundEvents.BREEZE_CHARGE, 0.5F, 2);
		particles(level, ParticleTypes.CLOUD, start, 8, 0.2, 0.03);
	}

	/** In front of the own face, or wherever else there is room. */
	private static Vec3 start(ServerPlayer p) {
		Vec3 feet = p.position(), ahead = Vec3.directionFromRotation(0, p.getYRot());
		var small = p.getDimensions(p.getPose());
		for (Vec3 way : List.of(ahead.scale(1.4).add(0, 1.7, 0), ahead.scale(0.9).add(0, 1.5, 0), new Vec3(0, 2.1, 0), new Vec3(0, 1.3, 0))) {
			Vec3 at = feet.add(way);
			if (p.level().noBlockCollision(p, small.makeBoundingBox(at)) && p.level().getFluidState(BlockPos.containing(at)).isEmpty()) return at;
		}
		return feet.add(0, 0.5, 0);
	}

	/** Back into the body, wherever others have carried it meanwhile. */
	private void home(ServerPlayer p, String why) {
		Pilot c = pilots.remove(p.getUUID());
		if (c == null) return;
		ready.put(p.getUUID(), time + PAUSE);
		tell(p, false, why);
		if (c.body == null) return;
		Vec3 wreck = p.position();
		ServerLevel there = p.level();
		if (why.equals("crash") || why.equals("hit")) {
			farParticles(there, ParticleTypes.EXPLOSION, wreck.add(0, 0.2, 0), 2, 0.2, 0);
			farParticles(there, ParticleTypes.LARGE_SMOKE, wreck.add(0, 0.2, 0), 14, 0.2, 0.05);
			farParticles(there, ParticleTypes.ELECTRIC_SPARK, wreck.add(0, 0.2, 0), 20, 0.2, 0.5);
			sound(there, wreck, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.6F);
			sound(there, wreck, SoundEvents.ITEM_BREAK.value(), 1, 0.7F);
		} else if (why.equals("water")) {
			farParticles(there, ParticleTypes.SPLASH, wreck.add(0, 0.4, 0), 40, 0.4, 0.3);
			sound(there, wreck, SoundEvents.FIRE_EXTINGUISH, 0.8F, 1.3F);
		} else particles(there, ParticleTypes.POOF, wreck.add(0, 0.2, 0), 8, 0.2, 0.02);
		Mannequin body = c.body;
		boolean here = !body.isRemoved();
		Vec3 at = here ? body.position() : c.rest;
		if (here && c.carrier != null) {
			// Off the shoulders and in front of whoever has carried it.
			Vec3 beside = c.carrier.position().add(Vec3.directionFromRotation(0, c.carrier.getYRot()).scale(1.1));
			if (c.level.noBlockCollision(body, body.getDimensions(body.getPose()).makeBoundingBox(beside))) at = beside;
		}
		Entity seat = here ? body.getVehicle() : null;
		if (here) body.stopRiding();
		Shape.become(p, null);
		Phase.rustle(p, false);
		p.teleportTo(c.level, at.x, at.y, at.z, Set.of(), here ? body.getYRot() : c.yaw, c.pitch, true);
		p.setPortalCooldown();
		p.resetFallDistance();
		softLanding(p, 80);
		if (here) for (Mob m : mobs(c.level, at, 48)) if (m.getTarget() == body) m.setTarget(p);
		if (here) body.discard();
		if (seat != null && !seat.isRemoved() && p.isAlive()) p.startRiding(seat, true, true);
		if (why.equals("danger")) {
			// A moment to get away, or to hit back.
			for (Mob m : monsters(c.level, at, 4)) push(m, m.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.9).add(0, 0.35, 0));
			say(p, "danger");
		}
		hat(p, c.hat);
		sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 0.9F);
	}

	/** Somebody has left something on the head. Finders keepers. */
	private static void hat(ServerPlayer p, ItemStack hat) {
		if (hat.isEmpty()) return;
		if (p.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) p.setItemSlot(EquipmentSlot.HEAD, hat);
		else give(p, hat);
	}

	private static void give(ServerPlayer p, ItemStack stack) {
		if (!p.getInventory().add(stack)) drop(p.level(), p.position().add(0, 0.5, 0), stack);
	}

	/** Who flies, which doll belongs to them and who carries it. Repeated for everybody who has just come close enough to see it. */
	private void tell(ServerPlayer p, boolean on, String why) {
		Pilot c = pilots.get(p.getUUID());
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putBoolean("on", on);
		tag.putString("why", why);
		tag.putBoolean("flies", c != null && c.body != null);
		tag.putInt("body", c == null || c.body == null ? -1 : c.body.getId());
		tag.putInt("carrier", c == null || c.carrier == null ? -1 : c.carrier.getId());
		showAll("drone", tag);
	}

	/** What the pilot reads at the bottom of the picture and the client can not know. */
	private void state(ServerPlayer p, Pilot c) {
		CompoundTag tag = at(c.rest);
		tag.putInt("bombs", BOMBS - dropped.getOrDefault(p.getUUID(), 0));
		show(p, "drone_state", tag);
	}

	/** A line in the picture of the pilot. The same one does not come back all the time. */
	private void note(ServerPlayer p, Pilot c, String key, Component what) {
		if (c.notes.getOrDefault(key, 0) > time) return;
		c.notes.put(key, time + 60);
		CompoundTag tag = new CompoundTag();
		tag.putString("key", key);
		tag.putString("name", what.getString());
		show(p, "drone_note", tag);
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void tick(ServerPlayer p) {
		boolean pressed = sneaked(p);
		Pilot c = pilots.get(p.getUUID());
		if (c == null) {
			if (pressed && !putDown(p)) goggles(p);
			return;
		}
		if (c.body == null) {
			if (time - c.since >= BOOT) launch(p, c);
			return;
		}
		if (left() <= 2) home(p, "over");
		else if (c.lost != null) home(p, c.lost);
		else if (p.level() != c.level || p.isSpectator() || p.isPassenger()) home(p, "signal");
		else if (p.isInWater() || p.isInLava()) home(p, "water");
		else if (p.getY() < c.level.getMinY() || flat(p.position(), c.rest) > RANGE) home(p, "signal");
		else if (p.getHealth() <= ENOUGH && time - c.since > BOOT + 40 && c.notes.getOrDefault("attacked", 0) > time - 40) home(p, "danger");
		else fly(p, c);
	}

	private static double flat(Vec3 a, Vec3 b) {
		return a.subtract(b).horizontalDistance();
	}

	private void fly(ServerPlayer p, Pilot c) {
		Vec3 went = p.position().subtract(c.last);
		c.way = went.length() > 2.5 ? went.normalize().scale(2.5) : went;
		c.last = p.position();
		p.resetFallDistance();
		p.setPortalCooldown();
		if (every(10)) {
			state(p, c);
			// The world has to be there before the drone is.
			if (c.way.length() > 0.4) for (int far = 32; far <= 128; far += 32) load(c.level, p.position().add(c.way.normalize().scale(far)));
		}
		if (every(20)) {
			tell(p, true, "");
			sights(p, c);
		}
		doll(p, c);
	}

	private static void load(ServerLevel level, Vec3 at) {
		level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(BlockPos.containing(at)), 2);
	}

	/** The body stands around, and everybody can do with it what they like. */
	private void doll(ServerPlayer p, Pilot c) {
		Mannequin body = c.body;
		if (body.isRemoved()) {
			c.lost = "signal";
			return;
		}
		if (every(15)) load(c.level, body.position());
		if (c.carrier != null) {
			ServerPlayer by = c.carrier;
			if (!by.isAlive() || by.hasDisconnected() || by.level() != c.level || by.isSpectator() || flight(by) != null) release(p, c, Vec3.ZERO);
			else {
				body.setNoGravity(true);
				body.snapTo(by.getX(), by.getY() + by.getBbHeight() + 0.05, by.getZ(), by.getYRot(), 0);
				body.setYHeadRot(by.getYRot());
				body.setYBodyRot(by.getYRot());
				body.setDeltaMovement(Vec3.ZERO);
				note(p, c, "carried", by.getDisplayName());
			}
		}
		if (body.getY() < c.level.getMinY() - 8) {
			body.snapTo(c.rest.x, c.rest.y, c.rest.z);
			c.lost = "signal";
			return;
		}
		if (body.onGround() || c.carrier != null || body.isPassenger()) c.rest = body.position();
		if (every(20)) for (Mob m : monsters(c.level, body.position(), 16)) if (m.getTarget() == null && !(m instanceof NeutralMob) && m.canAttack(body) && m.hasLineOfSight(body)) m.setTarget(body);
	}

	@Override
	protected void tick() {
		// The fuse only counts once there is something to blow up.
		bombs.removeIf(t -> {
			if (t.isRemoved()) return true;
			if (!t.onGround() && !t.isInWater() && !t.horizontalCollision) return false;
			t.setFuse(Math.min(t.getFuse(), 6));
			return true;
		});
	}

	// ------------------------------------------------------------------ what a drone is good for

	private void bomb(ServerPlayer p, Pilot c) {
		int used = dropped.getOrDefault(p.getUUID(), 0);
		if (used >= BOMBS || loaded.getOrDefault(p.getUUID(), 0) > time) return;
		dropped.put(p.getUUID(), used + 1);
		loaded.put(p.getUUID(), time + 8);
		Vec3 at = p.position().add(0, -1.05, 0);
		if (!c.level.noBlockCollision(p, AABB.ofSize(at.add(0, 0.49, 0), 0.9, 0.9, 0.9))) at = p.position();
		PrimedTnt t = new PrimedTnt(c.level, at.x, at.y, at.z, p);
		t.setFuse(120);
		t.setDeltaMovement(c.way.x, Math.min(0, c.way.y) - 0.1, c.way.z);
		c.level.addFreshEntity(t);
		bombs.add(t);
		sound(c.level, at, SoundEvents.TNT_PRIMED, 1, 1.2F);
		sound(c.level, at, SoundEvents.DISPENSER_LAUNCH, 0.8F, 0.8F);
		state(p, c);
	}

	/** Villages and everything else that somebody would like to know about, as soon as the drone is close. */
	private void sights(ServerPlayer p, Pilot c) {
		var registry = c.level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		ChunkPos here = ChunkPos.containing(p.blockPosition());
		Set<StructureStart> near = new HashSet<>();
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			if (!c.level.hasChunk(here.x() + x, here.z() + z)) continue;
			near.addAll(c.level.structureManager().startsForStructure(here.x() + x, here.z() + z, s -> registry.getKey(s) != null && SIGHTS.contains(kind(registry.getKey(s).getPath()))));
		}
		for (StructureStart start : near) {
			String kind = kind(registry.getKey(start.getStructure()).getPath());
			BoundingBox box = start.getBoundingBox();
			if (AABB.of(box).distanceToSqr(p.position()) > (DEEP.contains(kind) ? 20 * 20 : 64 * 64)) continue;
			if (!found.add(kind + start.getChunkPos() + c.level.dimension().identifier())) continue;
			BlockPos middle = box.getCenter();
			Component name = Component.translatable("event.lockout.drone.place." + kind);
			match.online().forEach(o -> o.sendSystemMessage(Component.translatable("event.lockout.drone.found", p.getDisplayName(), name, middle.getX(), middle.getZ())));
			CompoundTag tag = new CompoundTag();
			tag.putString("place", kind);
			show(p, "drone_note", tag);
			if (kind.equals("village") && !hasWon(p)) win(p, 2);
		}
	}

	/** Every kind of village is a village. */
	private static String kind(String path) {
		for (String many : List.of("village", "shipwreck", "ocean_ruin", "ruined_portal")) if (path.startsWith(many)) return many;
		return path;
	}

	/** Winning is no reason to stop. */
	@Override
	protected void endNow() {
	}

	// ------------------------------------------------------------------ the friends

	private ServerPlayer owner(Entity body) {
		if (!(body instanceof Mannequin)) return null;
		for (ServerPlayer p : match.online()) {
			Pilot c = flight(p);
			if (c != null && c.body == body) return p;
		}
		return null;
	}

	/** Right click on a doll: whatever is in the hand goes onto its head, and an empty hand picks it up. */
	private void touch(ServerPlayer by, Entity body) {
		ServerPlayer p = body == null ? null : owner(body);
		if (p == null || flight(by) != null || by.isSpectator() || by.distanceTo(body) > 7) return;
		Pilot c = flight(p);
		ItemStack held = by.getMainHandItem();
		if (held.isEmpty()) {
			if (c.carrier != null || pilots.values().stream().anyMatch(o -> o.carrier == by)) return;
			c.body.stopRiding();
			c.carrier = by;
			tell(p, true, "");
			sound(by, SoundEvents.ARMOR_EQUIP_LEATHER, 1, 0.8F);
			return;
		}
		if (Marks.fixed(held) || Marks.borrowed(held) || Marks.lent(held)) return;
		ItemStack one = held.copyWithCount(1), before = c.hat;
		if (!by.hasInfiniteMaterials()) held.shrink(1);
		c.hat = one;
		c.body.setItemSlot(EquipmentSlot.HEAD, one.copy());
		if (!before.isEmpty()) give(by, before);
		sound(c.body, SoundEvents.ARMOR_EQUIP_GENERIC, 1, 1);
		particles(c.level, ParticleTypes.HAPPY_VILLAGER, c.body.position().add(0, 2, 0), 6, 0.3, 0);
		c.notes.remove("hat");
		note(p, c, "hat", one.getHoverName());
	}

	/** Whoever carries a doll throws it off with the same key. @return false if there was none */
	private boolean putDown(ServerPlayer by) {
		for (ServerPlayer p : match.online()) {
			Pilot c = flight(p);
			if (c == null || c.carrier != by) continue;
			Vec3 look = by.getLookAngle();
			release(p, c, look.scale(0.75).add(0, 0.25, 0));
			sound(by, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 0.8F);
			ready.merge(by.getUUID(), time + 10, Math::max);
			return true;
		}
		return false;
	}

	private void release(ServerPlayer p, Pilot c, Vec3 way) {
		c.carrier = null;
		c.body.setNoGravity(false);
		c.body.setDeltaMovement(way);
		c.body.needsSync = true;
		tell(p, true, "");
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (what.equals("drone_touch")) {
			touch(p, p.level().getEntity(value));
			return;
		}
		Pilot c = flight(p);
		if (c == null) return;
		switch (what) {
			case "skill" -> home(p, "landed");
			case "drone_bomb" -> bomb(p, c);
			case "drone_lost" -> c.lost = value == DROWNED ? "water" : "crash";
			case "drone_tilt" -> {
				CompoundTag tag = new CompoundTag();
				tag.putInt("entity", p.getId());
				tag.putInt("tilt", value);
				for (ServerPlayer other : match.online()) if (other != p && other.level() == p.level() && other.distanceToSqr(p) < 128 * 128) show(other, "drone_tilt", tag);
			}
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ one soul, two bodies

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		Pilot c = flight(p);
		if (c == null || feels || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
		if (source.getEntity() != null || source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypes.LAVA) || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.LIGHTNING_BOLT) || source.is(DamageTypes.CACTUS)) c.lost = "hit";
		return 0;
	}

	/** What hits the doll hurts the player, but it never kills somebody who can not defend themselves. Friends only make it stumble. */
	@Override
	protected float harm(LivingEntity victim, DamageSource source, float amount) {
		ServerPlayer p = pilots.isEmpty() ? null : owner(victim);
		if (p == null) return amount;
		Pilot c = flight(p);
		if (source.getEntity() instanceof ServerPlayer by && by != p) {
			note(p, c, "poked", by.getDisplayName());
			return 0;
		}
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING)) return 0;
		note(p, c, "attacked", source.getEntity() == null ? Component.empty() : source.getEntity().getDisplayName());
		feels = true;
		try {
			p.hurtServer(p.level(), source, Math.min(amount, Math.max(0, p.getHealth() + p.getAbsorptionAmount() - 1)));
		} finally {
			feels = false;
		}
		return 0;
	}

	@Override
	protected double knockback(LivingEntity victim, DamageSource source, double power) {
		return victim instanceof ServerPlayer p && flight(p) != null ? 0 : power;
	}

	@Override
	protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
		return source.getDirectEntity() == p && pilots.containsKey(p.getUUID()) ? 0 : amount;
	}

	@Override
	protected void dying(ServerPlayer p, DamageSource source) {
		home(p, "over");
	}

	@Override
	protected void leave(ServerPlayer p) {
		home(p, "over");
		putDown(p);
	}

	@Override
	protected double visibility(ServerPlayer p) {
		return flight(p) != null ? 0 : 1;
	}

	@Override
	protected boolean allowUse(ServerPlayer p, ItemStack stack, BlockState block) {
		return !pilots.containsKey(p.getUUID());
	}

	@Override
	protected boolean allowBreak(ServerPlayer p) {
		return !pilots.containsKey(p.getUUID());
	}

	@Override
	protected boolean allowPlace(ServerPlayer p) {
		return !pilots.containsKey(p.getUUID());
	}

	@Override
	protected float exhaustion(ServerPlayer p, float amount) {
		return pilots.containsKey(p.getUUID()) ? 0 : amount;
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) home(p, "over");
		pilots.clear();
	}
}
