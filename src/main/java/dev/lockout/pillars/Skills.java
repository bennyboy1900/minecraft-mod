package dev.lockout.pillars;

import dev.lockout.core.GameState;
import dev.lockout.game.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import com.mojang.datafixers.util.Pair;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** One ability per player on one key: who gets which, how long it rests, and what it does. */
public final class Skills {
	/**
	 * @param icon     ordinary item that stands for it
	 * @param cooldown in seconds, before the multiplier of the settings
	 */
	public record Skill(String id, String icon, int cooldown) {
	}

	public static final List<Skill> ALL = List.of(new Skill("dash", "rabbit_foot", 8), new Skill("air_jump", "feather", 8), new Skill("lifeline", "lead", 25), new Skill("builder", "scaffolding", 20),
			new Skill("bulwark", "deepslate_bricks", 16), new Skill("stomp", "mace", 14), new Skill("burst", "wind_charge", 14), new Skill("fireball", "fire_charge", 16),
			new Skill("tornado", "breeze_rod", 22), new Skill("earthbender", "cobblestone", 21), new Skill("decoy", "armor_stand", 20), new Skill("time_freeze", "clock", 30),
			new Skill("double", "bundle", 40), new Skill("reroll", "emerald", 14), new Skill("spider", "cobweb", 18));
	private static final int DECIDE = 20 * 15;
	private static final int CLIMB = 160;
	/** How long the owner of a decoy cannot be seen. */
	private static final int HIDDEN = 80;
	/** Radius in which time stands still. */
	private static final double FROZEN = 9;

	private final PillarsMode mode;
	private final Kit kit;
	private final Map<UUID, String> owned = new HashMap<>();
	private final Map<UUID, List<String>> offers = new HashMap<>();
	/** What everybody could choose from in the round before. This time it is something else. */
	private static final Map<UUID, List<String>> BEFORE = new java.util.concurrent.ConcurrentHashMap<>();
	private final Map<UUID, Integer> ready = new HashMap<>();
	private final Map<UUID, Integer> full = new HashMap<>();
	/** Until when an ability works that takes a while, and how long that is in total. */
	private final Map<UUID, int[]> lasting = new HashMap<>();
	private final Map<UUID, Integer> climbing = new HashMap<>();
	private final Map<UUID, Integer> stomping = new HashMap<>();
	/** Blocks everybody stood on, the latest first. */
	private final Map<UUID, Deque<BlockPos>> ground = new HashMap<>();
	private final List<Entity> dolls = new ArrayList<>();
	private int waited;
	private int nextRotation = -1;

	Skills(PillarsMode mode, Kit kit) {
		this.mode = mode;
		this.kit = kit;
	}

	private static Skill skill(String id) {
		return ALL.stream().filter(s -> s.id.equals(id)).findFirst().orElse(null);
	}

	private List<String> allowed() {
		List<String> list = new ArrayList<>(ALL.stream().map(Skill::id).filter(id -> !mode.settings().banned().contains("skill:" + id)).toList());
		if (list.isEmpty()) list.add("dash");
		return list;
	}

	private boolean on() {
		return mode.settings().on("pl_abilities");
	}

	// ------------------------------------------------------------------ who has what

	void begin() {
		if (!on()) return;
		List<String> all = allowed();
		String shared = all.get(mode.random().nextInt(all.size()));
		for (PlayerData data : mode.match().players()) {
			if (data.team == PlayerData.SPECTATOR) continue;
			switch (mode.settings().get("pl_assign")) {
				case "same" -> owned.put(data.id, shared);
				case "choice", "free" -> {
					List<String> offer = new ArrayList<>(all);
					if (mode.settings().get("pl_assign").equals("choice")) {
						Collections.shuffle(offer, mode.random());
						List<String> before = BEFORE.getOrDefault(data.id, List.of());
						offer.sort(java.util.Comparator.comparing(before::contains));
						offer = new ArrayList<>(offer.subList(0, Math.min(3, offer.size())));
						BEFORE.put(data.id, List.copyOf(offer));
					}
					offers.put(data.id, offer);
				}
				default -> owned.put(data.id, all.get(mode.random().nextInt(all.size())));
			}
		}
		if (mode.settings().get("pl_assign").equals("rotate")) nextRotation = mode.settings().getInt("pl_rotate") * 20;
	}

	/** Abilities were switched on in the middle of a round, or change at another pace. */
	void changed() {
		if (!on()) return;
		if (owned.isEmpty() && offers.isEmpty()) {
			waited = 0;
			begin();
			if (nextRotation > 0) nextRotation += now();
		}
		if (nextRotation > 0) nextRotation = Math.min(nextRotation, now() + mode.settings().getInt("pl_rotate") * 20);
	}

	/** Nobody starts without one just because they could not decide. */
	void tickChoices() {
		if (offers.isEmpty() || ++waited < DECIDE + (offers.values().stream().anyMatch(o -> o.size() > 3) ? DECIDE : 0)) return;
		offers.forEach((id, list) -> owned.put(id, list.get(mode.random().nextInt(list.size()))));
		offers.clear();
		mode.match().markDirty();
	}

	boolean pick(ServerPlayer p, String id) {
		List<String> offer = offers.get(p.getUUID());
		if (offer == null || !offer.contains(id)) return false;
		offers.remove(p.getUUID());
		owned.put(p.getUUID(), id);
		mode.match().sound(p, SoundEvents.ENCHANTMENT_TABLE_USE, 0.8F, 1.3F);
		mode.match().markDirty();
		return true;
	}

	/** Test command. */
	public void set(ServerPlayer p, String id) {
		if (skill(id) == null) return;
		offers.remove(p.getUUID());
		owned.put(p.getUUID(), id);
		ready.remove(p.getUUID());
		mode.match().markDirty();
	}

	void remove(ServerPlayer p) {
		climbing.remove(p.getUUID());
		stomping.remove(p.getUUID());
		lasting.remove(p.getUUID());
		ground.remove(p.getUUID());
	}

	private int now() {
		return mode.match().runningTicks();
	}

	void use(ServerPlayer p) {
		String id = owned.get(p.getUUID());
		if (id == null || !on() || mode.toys().busy(p)) return;
		if (ready.getOrDefault(p.getUUID(), 0) > now()) {
			mode.match().sound(p, SoundEvents.DISPENSER_FAIL, 0.4F, 1.4F);
			return;
		}
		if (!act(p, id)) return;
		int rest = skill(id).cooldown * mode.settings().getInt("pl_cooldown") / 5;
		ready.put(p.getUUID(), now() + rest);
		full.put(p.getUUID(), rest);
		mode.match().data(p).count("abilities", 1);
		mode.match().markDirty();
	}

	/** Says why nothing happened. That costs no cooldown. */
	private boolean refuse(ServerPlayer p, String why) {
		kit.tell(p, why);
		mode.match().sound(p, SoundEvents.DISPENSER_FAIL, 0.6F, 1.1F);
		return false;
	}

	/** Shown next to the hotbar while it works. */
	private void lasts(ServerPlayer p, int ticks) {
		lasting.put(p.getUUID(), new int[] {now() + ticks, ticks});
	}

	void tick(int now) {
		tickChoices();
		if (on() && nextRotation > 0 && now >= nextRotation) {
			nextRotation = now + mode.settings().getInt("pl_rotate") * 20;
			List<String> all = allowed();
			owned.replaceAll((id, old) -> {
				List<String> others = all.stream().filter(s -> !s.equals(old)).toList();
				return others.isEmpty() ? old : others.get(mode.random().nextInt(others.size()));
			});
			ready.clear();
			mode.announce("rotated");
			mode.match().sound(SoundEvents.ENCHANTMENT_TABLE_USE, 0.9F, 0.8F);
			mode.match().markDirty();
		}
		for (ServerPlayer p : mode.standing()) {
			UUID id = p.getUUID();
			if (p.onGround()) remember(ground.computeIfAbsent(id, k -> new ArrayDeque<>()), p.getOnPos());
			if (climbing.getOrDefault(id, 0) > now) climb(p, now);
			if (stomping.containsKey(id)) slam(p);
		}
	}

	private void remember(Deque<BlockPos> steps, BlockPos under) {
		if (under.equals(steps.peekFirst()) || !kit.solid(under)) return;
		steps.remove(under);
		steps.addFirst(under.immutable());
		if (steps.size() > 40) steps.removeLast();
	}

	float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return source.is(net.minecraft.tags.DamageTypeTags.IS_FALL) && stomping.containsKey(p.getUUID()) ? 0 : amount;
	}

	// ------------------------------------------------------------------ what they do

	private boolean act(ServerPlayer p, String id) {
		return switch (id) {
			case "dash" -> dash(p);
			case "air_jump" -> jump(p);
			case "lifeline" -> line(p);
			case "fireball" -> fireball(p);
			case "tornado" -> tornado(p);
			case "double" -> twin(p);
			case "builder" -> builder(p);
			case "time_freeze" -> freeze(p);
			case "decoy" -> decoy(p);
			case "earthbender" -> bend(p);
			case "reroll" -> reroll(p);
			case "burst" -> burst(p);
			case "stomp" -> stomp(p);
			case "spider" -> spider(p);
			case "bulwark" -> bulwark(p);
			default -> false;
		};
	}

	/** Straight ahead, however far up or down somebody looks. */
	private static Vec3 ahead(ServerPlayer p) {
		return Vec3.directionFromRotation(0, p.getYRot());
	}

	private boolean dash(ServerPlayer p) {
		Vec3 way = ahead(p);
		kit.launch(p, way.scale(0.95).add(0, 0.26, 0));
		p.fallDistance = 0;
		kit.particles(ParticleTypes.CLOUD, p.position().add(0, 0.4, 0), 16, 0.2, 0.05);
		kit.sound(p.position(), SoundEvents.BREEZE_JUMP, 0.9F, 1.3F);
		mode.toys().go(t -> {
			if (t % 2 == 0) kit.particles(ParticleTypes.CLOUD, p.position().add(0, 0.5, 0), 3, 0.15, 0.01);
			for (LivingEntity e : kit.foes(p, p.position().add(0, 0.9, 0), 1.5)) {
				kit.push(e, way.scale(0.8).add(0, 0.32, 0), p, "dash");
				kit.launch(p, way.scale(0.1).add(0, 0.12, 0));
				kit.particles(ParticleTypes.CRIT, e.position().add(0, 1, 0), 14, 0.3, 0.2);
				kit.sound(e.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.8F);
				return true;
			}
			return t > 9;
		});
		return true;
	}

	/** Straight up from wherever somebody is, also in the middle of a fall. The run-up counts. */
	private boolean jump(ServerPlayer p) {
		Vec3 run = p.getKnownMovement().multiply(1, 0, 1).add(ahead(p).scale(0.14));
		if (run.length() > 0.45) run = run.normalize().scale(0.45);
		kit.launch(p, run.add(0, 1.05, 0));
		p.fallDistance = 0;
		mode.toys().soft(p, 30);
		kit.particles(ParticleTypes.CLOUD, p.position(), 24, 0.35, 0.03);
		kit.particles(ParticleTypes.GUST, p.position(), 1, 0, 0);
		kit.sound(p.position(), SoundEvents.BREEZE_JUMP, 1, 1.5F);
		return true;
	}

	/** Pulls whoever falls back to the last block they stood on that is still there. */
	private boolean line(ServerPlayer p) {
		if (p.onGround()) return refuse(p, "only_falling");
		BlockPos under = ground.getOrDefault(p.getUUID(), new ArrayDeque<>()).stream()
				.filter(b -> kit.solid(b) && !kit.solid(b.above()) && !kit.solid(b.above(2))).findFirst().orElse(null);
		if (under == null) return refuse(p, "no_ground");
		Vec3 home = Vec3.atBottomCenterOf(under.above()), to = home.add(0, 1.2, 0);
		Prop peg = kit.prop(new ItemStack(net.minecraft.world.item.Items.TRIPWIRE_HOOK), home.add(0, 0.5, 0), 110, new Prop.Brain() {
		}).size(0.8F);
		kit.rope(peg, p, 0x8D5530, 110);
		kit.sound(p.position(), SoundEvents.LEAD_TIED, 1.4F, 1);
		kit.sound(home, SoundEvents.CROSSBOW_SHOOT, 1, 0.8F);
		mode.toys().go(t -> {
			Vec3 way = to.subtract(p.position());
			p.fallDistance = 0;
			boolean there = way.length() < 1.3;
			if (there || t > 100 || !p.isAlive() || p.isSpectator() || peg.isRemoved()) {
				peg.discard();
				mode.toys().soft(p, 40);
				if (there) kit.launch(p, new Vec3(way.x * 0.1, 0.05, way.z * 0.1));
				kit.sound(p.position(), SoundEvents.LEAD_UNTIED, 1, 1.2F);
				return true;
			}
			if (t % 2 != 0) return false;
			// First up, then over the edge. Whatever hangs over it is passed on the outside.
			Vec3 flat = way.multiply(1, 0, 1);
			boolean roof = way.y > 0.8 && (kit.solid(p.blockPosition().above(2)) || kit.solid(p.blockPosition().above(3)));
			Vec3 side = roof ? flat.lengthSqr() < 0.01 ? new Vec3(0.3, 0, 0) : flat.normalize().scale(-0.3) : way.y > 0.8 ? Vec3.ZERO : flat.normalize().scale(Math.min(0.5, 0.12 + flat.length() * 0.2));
			kit.launch(p, side.add(0, way.y > 0.8 ? Math.min(1.2, 0.35 + way.y * 0.07) : way.y * 0.3 + 0.08, 0));
			if (t % 4 == 0) kit.sound(p.position(), SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 0.5F, 1 + t * 0.015F);
			return false;
		});
		return true;
	}

	/** Three planks straight ahead, no more. Whoever falls gets them below their feet at once. */
	private boolean builder(ServerPlayer p) {
		Direction way = p.getDirection();
		boolean stands = p.onGround();
		BlockPos start = stands ? p.getOnPos().atY(BlockPos.containing(p.position().add(0, -0.4, 0)).getY()).relative(way) : p.blockPosition().below(2);
		for (int i = 0; stands && i < 6 && kit.solid(start); i++) start = start.relative(way);
		List<BlockPos> planks = new ArrayList<>();
		for (int i = 0; i < 3; i++) if (kit.free(start.relative(way, i))) planks.add(start.relative(way, i));
		// Next to a wall the rest goes to the sides, so that there is always room to land.
		for (Direction side : new Direction[] {way.getClockWise(), way.getCounterClockWise()}) {
			if (!stands && planks.size() < 3 && kit.free(start.relative(side))) planks.add(start.relative(side));
		}
		if (planks.isEmpty()) return refuse(p, "no_room");
		kit.sound(p.position(), SoundEvents.VILLAGER_WORK_TOOLSMITH, 0.8F, 1.2F);
		for (int i = 0; i < planks.size(); i++) {
			BlockPos pos = planks.get(i);
			float pitch = 0.8F + i * 0.12F;
			Runnable nail = () -> {
				if (!kit.place(pos, Blocks.SPRUCE_PLANKS.defaultBlockState())) return;
				kit.particles(ParticleTypes.CRIT, Vec3.atCenterOf(pos), 6, 0.3, 0.05);
				kit.sound(Vec3.atCenterOf(pos), Kit.noise("block.wood.place"), 1.2F, pitch);
			};
			if (stands && i > 0) mode.toys().later(i * 3, nail);
			else nail.run();
		}
		return true;
	}

	private boolean twin(ServerPlayer p) {
		ItemStack of = p.getMainHandItem();
		if (of.isEmpty()) return refuse(p, "empty_hand");
		// Things of this mode cannot be copied.
		if (Toy.of(of) != null) return refuse(p, "nothing_to_copy");
		kit.particles(ParticleTypes.ENCHANT, p.position().add(0, 1.6, 0), 40, 0.4, 0.6);
		kit.sound(p.position(), SoundEvents.UI_LOOM_TAKE_RESULT, 1.3F, 1.2F);
		mode.give(p, of.copyWithCount(Math.min(16, of.getCount())), false);
		return true;
	}

	/** One of a ghast, only smaller. It can be hit back. */
	private boolean fireball(ServerPlayer p) {
		var ball = new net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball(kit.level, p, p.getLookAngle(), 1);
		// A ball that starts inside somebody would fly right through them.
		Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(kit.foes(p, p.getEyePosition(), 3).isEmpty() ? 1 : 0));
		ball.setPos(at.x, at.y - 0.3, at.z);
		kit.level.addFreshEntity(ball);
		kit.sound(p.position(), SoundEvents.GHAST_SHOOT, 0.9F, 1.1F);
		return true;
	}

	/** Wanders forwards and lifts whoever is too slow. */
	private boolean tornado(ServerPlayer p) {
		Vec3 way = ahead(p);
		Vec3 from = p.position().add(way.scale(2));
		kit.sound(from, SoundEvents.BREEZE_WHIRL, 1.6F, 0.8F);
		Map<UUID, Integer> caught = new HashMap<>();
		mode.toys().go(t -> {
			Vec3 at = from.add(way.scale(t * 0.28)).add(way.yRot((float) Math.PI / 2).scale(Math.sin(t * 0.12) * 1.5));
			for (int i = 0; i < 9; i++) {
				double h = i * 0.5, a = t * 0.7 + i * 0.9, r = 0.35 + h * 0.32;
				kit.particles(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.WHITE_SMOKE, at.add(Math.cos(a) * r, h, Math.sin(a) * r), 1, 0.04, 0);
			}
			if (t % 20 == 0) kit.sound(at, SoundEvents.BREEZE_IDLE_AIR, 1.2F, 0.8F);
			for (LivingEntity e : kit.foes(p, at.add(0, 1, 0), 1.9)) {
				if (caught.merge(e.getUUID(), 1, Integer::sum) != 1) continue;
				kit.push(e, way.scale(0.5).add(0, 0.8, 0), p, "tornado");
				kit.sound(e.position(), SoundEvents.WIND_CHARGE_BURST, 1, 0.9F);
			}
			return t > 80;
		});
		return true;
	}

	private boolean freeze(ServerPlayer p) {
		Vec3 at = p.position().add(0, 1, 0);
		kit.dome(at, FROZEN, 0x7DF9FF, 80);
		lasts(p, 80);
		kit.sound(at, SoundEvents.BELL_RESONATE, 1.4F, 0.6F);
		Map<Entity, Vec3> shots = new HashMap<>();
		mode.toys().go(t -> {
			boolean over = t >= 80;
			for (Entity e : kit.level.getEntities(p, net.minecraft.world.phys.AABB.ofSize(at, FROZEN * 2, FROZEN * 2, FROZEN * 2), e -> e.position().distanceTo(at) < FROZEN && (e instanceof Projectile || e instanceof FallingBlockEntity || e instanceof Prop q && q.velocity != Vec3.ZERO))) {
				if (shots.containsKey(e) || e instanceof Projectile q && q.getOwner() == p) continue;
				shots.put(e, e instanceof Prop prop ? prop.velocity : e.getDeltaMovement());
				e.setNoGravity(true);
			}
			shots.forEach((e, v) -> {
				if (e.isRemoved()) return;
				if (e instanceof Prop prop) {
					prop.velocity = over ? v : v.scale(0.01);
				} else {
					e.setDeltaMovement(over ? v : v.scale(0.01));
					e.needsSync = true;
				}
				if (over) e.setNoGravity(false);
			});
			if (over) {
				kit.sound(at, SoundEvents.BELL_RESONATE, 1, 1.6F);
				return true;
			}
			for (LivingEntity e : kit.foes(p, at, FROZEN)) {
				e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 8, 5, false, false));
				e.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 8, 3, false, false));
				if (!e.onGround() && t % 2 == 0) kit.launch(e, new Vec3(0, 0.02, 0));
				mode.credit(e, p, "time_freeze");
			}
			return false;
		});
		return true;
	}

	private boolean decoy(ServerPlayer p) {
		Mannequin doll = Mannequin.create(EntityTypes.MANNEQUIN, kit.level);
		if (doll == null) return false;
		doll.snapTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
		doll.setHideDescription(true);
		doll.setComponent(net.minecraft.core.component.DataComponents.PROFILE, ResolvableProfile.createResolved(p.getGameProfile()));
		for (EquipmentSlot slot : EquipmentSlot.VALUES) doll.setItemSlot(slot, p.getItemBySlot(slot).copy());
		doll.setCustomName(p.getDisplayName());
		doll.addTag("lockout_decoy");
		kit.level.addFreshEntity(doll);
		dolls.add(doll);
		p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, HIDDEN, 0, false, false));
		lasts(p, HIDDEN);
		kit.sound(p.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.2F);
		Vec3 way = ahead(p);
		mode.toys().go(t -> {
			if (t % 5 == 0 && t < HIDDEN || t == HIDDEN) armor(p, t < HIDDEN);
			// It walks as long as there is ground and then looks around innocently.
			if (doll.isAlive() && kit.solid(BlockPos.containing(doll.position().add(way.scale(0.8)).add(0, -0.5, 0)))) doll.move(net.minecraft.world.entity.MoverType.SELF, way.scale(0.13));
			else if (t % 25 == 0) doll.setYRot(doll.getYRot() + 70);
			if (doll.isAlive() && t < 140) return false;
			Vec3 at = doll.position().add(0, 1, 0);
			doll.discard();
			kit.particles(ParticleTypes.LARGE_SMOKE, at, 40, 0.5, 0.05);
			kit.sound(at, SoundEvents.FIREWORK_ROCKET_BLAST, 1.2F, 0.8F);
			for (LivingEntity e : kit.foes(p, at, 3)) kit.push(e, e.position().subtract(at).multiply(1, 0, 1).normalize().scale(1.05).add(0, 0.42, 0), p, "decoy");
			return true;
		});
		return true;
	}

	/** Others do not see armor and items in the hand either, as long as this goes on. */
	private void armor(ServerPlayer p, boolean hidden) {
		List<Pair<EquipmentSlot, ItemStack>> all = new ArrayList<>();
		for (EquipmentSlot slot : EquipmentSlot.VALUES) all.add(Pair.of(slot, hidden ? ItemStack.EMPTY : p.getItemBySlot(slot).copy()));
		for (ServerPlayer other : mode.match().online()) if (other != p && other.level() == p.level()) other.connection.send(new ClientboundSetEquipmentPacket(p.getId(), all));
	}

	/**
	 * Breaks a rock in the air when an enemy of its owner punches at it. A rock is too fast to be clicked on,
	 * so it counts when it gets in front of a fist that is still swinging.
	 */
	private boolean smashed(ServerPlayer owner, Prop rock, BlockState stone) {
		Vec3 middle = rock.middle();
		AABB box = AABB.ofSize(middle, 1.9, 1.9, 1.9);
		for (LivingEntity e : kit.foes(owner, middle, 6)) {
			if (!(e instanceof ServerPlayer) || !e.isSwinging() || !e.hasLineOfSight(rock)) continue;
			Vec3 eye = e.getEyePosition();
			if (!box.contains(eye) && box.clip(eye, eye.add(e.getLookAngle().scale(4))).isEmpty()) continue;
			kit.crumbs(stone, middle, 45, 0.45);
			kit.particles(ParticleTypes.CRIT, middle, 12, 0.3, 0.3);
			kit.sound(middle, Kit.noise("block.stone.break"), 1.5F, 1.1F);
			kit.sound(middle, SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.9F);
			rock.discard();
			return true;
		}
		return false;
	}

	/** Three rocks rise next to their owner and fly where they look, one after the other. The ground stays whole. */
	private boolean bend(ServerPlayer p) {
		BlockState under = kit.level.getBlockState(p.getOnPos());
		BlockState stone = p.onGround() && under.isSolidRender() && !new ItemStack(under.getBlock()).isEmpty() ? under : Blocks.COBBLESTONE.defaultBlockState();
		kit.sound(p.position(), Kit.noise("block.rooted_dirt.break"), 1.4F, 0.5F);
		kit.crumbs(stone, p.position().add(0, 0.1, 0), 30, 0.8);
		kit.shake(p.position(), 6, 0.3F);
		for (int i = 0; i < 3; i++) {
			int wait = 12 + i * 7;
			double side = (i - 1) * 1.15;
			Vec3[] way = {null};
			kit.prop(new ItemStack(stone.getBlock()), p.position().add(0, -0.6, 0), 70, new Prop.Brain() {
				@Override
				public void tick(Prop rock) {
					if (way[0] == null) {
						Vec3 right = ahead(p).yRot((float) -Math.PI / 2);
						Vec3 to = p.position().add(right.scale(side)).add(ahead(p).scale(0.5)).add(0, 1.1 + (side == 0 ? 0.9 : 0), 0);
						rock.setPos(rock.position().lerp(to, 0.35));
						if (!p.isAlive() || p.isSpectator()) rock.discard();
						if (rock.isRemoved() || smashed(p, rock, stone) || rock.age < wait) return;
						Vec3 aim = p.getEyePosition().add(p.getLookAngle().scale(24));
						way[0] = aim.subtract(rock.middle()).normalize();
						kit.sound(rock.position(), SoundEvents.WIND_CHARGE_THROW, 0.9F, 0.7F);
					}
					// Two short steps instead of a long one, so that it goes through nothing.
					for (int step = 0; step < 2; step++) {
						rock.setPos(rock.position().add(way[0].scale(0.65)));
						if (smashed(p, rock, stone)) return;
						// The rock hits what it touches, also a head or a shoulder right in front of its owner.
						LivingEntity e = kit.foes(p, rock.middle(), 3).stream().filter(f -> f.getBoundingBox().inflate(0.9).contains(rock.middle())).findFirst().orElse(null);
						if (e != null) {
							kit.hurt(e, 2, p, "earthbender");
							// Softer than the other pushes, and so is what the damage itself adds.
							e.setDeltaMovement(e.getDeltaMovement().scale(0.7));
							kit.push(e, way[0].multiply(1, 0, 1).normalize().scale(0.62).add(0, 0.26, 0).scale(0.7), p, "earthbender");
						}
						if (e == null && !kit.solid(BlockPos.containing(rock.middle()))) continue;
						kit.crumbs(stone, rock.middle(), 24, 0.3);
						kit.sound(rock.position(), Kit.noise("block.stone.break"), 1.3F, 0.7F);
						rock.discard();
						return;
					}
				}
			}).size(1.5F).motion(Prop.SPIN);
		}
		return true;
	}

	private boolean reroll(ServerPlayer p) {
		ItemStack old = p.getMainHandItem();
		if (old.isEmpty()) return refuse(p, "empty_hand");
		p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		kit.sound(p.position(), SoundEvents.UI_STONECUTTER_SELECT_RECIPE, 1.2F, 1.3F);
		kit.particles(ParticleTypes.ENCHANT, p.position().add(0, 1.6, 0), 30, 0.4, 0.6);
		mode.give(p, mode.draw(p), false);
		return true;
	}

	private boolean burst(ServerPlayer p) {
		Vec3 at = p.position().add(0, 0.8, 0);
		kit.ring(p.position().add(0, 0.2, 0), 5.5, 0xFFF3C4, 9);
		kit.particles(ParticleTypes.GUST, at, 5, 0.8, 0);
		kit.sound(at, SoundEvents.WIND_CHARGE_BURST, 1.3F, 0.9F);
		for (LivingEntity e : kit.foes(p, at, 5.5)) {
			Vec3 way = e.position().subtract(p.position()).multiply(1, 0, 1);
			kit.push(e, way.normalize().scale(1.15 - way.length() * 0.1).add(0, 0.42, 0), p, "burst");
		}
		// Arrows and whatever else comes flying turn around.
		for (Projectile shot : kit.level.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(5.5), e -> e.getOwner() != p)) {
			shot.setDeltaMovement(shot.position().subtract(at).normalize().scale(Math.max(0.8, shot.getDeltaMovement().length())));
			shot.setOwner(p);
			shot.needsSync = true;
		}
		return true;
	}

	/** Needs ground to land on. Over the abyss it would only be a faster way down. */
	private boolean stomp(ServerPlayer p) {
		if (!p.onGround()) {
			if (kit.ground(p.blockPosition(), 24) == null) return refuse(p, "no_ground");
			stomping.put(p.getUUID(), now());
		} else {
			// Only a run-up carries somebody away from where they stand.
			Vec3 run = p.getKnownMovement().multiply(1, 0, 1);
			kit.launch(p, (run.length() > 0.3 ? run.normalize().scale(0.3) : run).add(0, 0.95, 0));
			mode.toys().go(t -> {
				if (t < 12) return false;
				if (kit.ground(p.blockPosition(), 24) != null) stomping.put(p.getUUID(), now());
				return true;
			});
		}
		kit.sound(p.position(), SoundEvents.GOAT_LONG_JUMP, 1.2F, 0.7F);
		return true;
	}

	private void slam(ServerPlayer p) {
		int since = now() - stomping.get(p.getUUID());
		if (since > 60) {
			stomping.remove(p.getUUID());
			return;
		}
		if (!p.onGround() || since < 2) {
			if (since % 2 == 0) kit.launch(p, new Vec3(p.getDeltaMovement().x * 0.6, -1.25, p.getDeltaMovement().z * 0.6));
			return;
		}
		stomping.remove(p.getUUID());
		mode.toys().soft(p, 10);
		p.fallDistance = 0;
		Vec3 at = p.position();
		kit.ring(at.add(0, 0.15, 0), 5, 0xD98B4A, 9);
		kit.shake(at, 14, 0.7F);
		kit.sound(at, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.2F, 0.9F);
		kit.crumbs(kit.level.getBlockState(p.blockPosition().below()), at.add(0, 0.2, 0), 50, 1.4);
		for (LivingEntity e : kit.foes(p, at.add(0, 0.5, 0), 5)) {
			kit.hurt(e, 3, p, "stomp");
			kit.push(e, e.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.55).add(0, 0.62, 0), p, "stomp");
			// The ground breaks where others stand, not under the one who stomps.
			BlockPos under = e.getOnPos();
			for (BlockPos pos : BlockPos.betweenClosed(under.offset(-1, 0, -1), under.offset(1, 0, 1))) {
				if (p.position().distanceTo(Vec3.atCenterOf(pos)) > 1.8 && mode.random().nextInt(3) == 0) kit.loosen(pos.immutable(), new Vec3(0, 0.22, 0));
			}
		}
	}

	/** The climbing itself happens on the client, where players move. */
	private boolean spider(ServerPlayer p) {
		climbing.put(p.getUUID(), now() + CLIMB);
		lasts(p, CLIMB);
		kit.sound(p.position(), SoundEvents.SPIDER_AMBIENT, 0.9F, 1.5F);
		return true;
	}

	private void climb(ServerPlayer p, int now) {
		if (p.onGround() || kit.level.noBlockCollision(p, p.getBoundingBox().inflate(0.12, -0.1, 0.12))) return;
		p.fallDistance = 0;
		if (now % 6 != 0 || Math.abs(p.getKnownMovement().y) < 0.02) return;
		kit.particles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBWEB.defaultBlockState()), p.position().add(0, 0.3, 0), 3, 0.3, 0);
		kit.sound(p.position(), SoundEvents.SPIDER_STEP, 0.5F, 1.4F);
	}

	private boolean bulwark(ServerPlayer p) {
		Direction way = p.getDirection(), side = way.getClockWise();
		BlockPos base = p.blockPosition().relative(way, 2);
		int count = 0;
		for (int x = -2; x <= 2; x++) {
			int h = 3 - Math.abs(x) / 2;
			for (int y = -1; y < h; y++) {
				BlockPos pos = base.relative(side, x).above(y);
				BlockState state = (y == h - 1 ? Blocks.DEEPSLATE_TILES : (x + y & 1) == 0 ? Blocks.DEEPSLATE_BRICKS : Blocks.CRACKED_DEEPSLATE_BRICKS).defaultBlockState();
				for (LivingEntity e : kit.foes(p, Vec3.atCenterOf(pos), 1)) kit.push(e, Vec3.atLowerCornerOf(way.getUnitVec3i()).scale(0.7).add(0, 0.35, 0), p, "bulwark");
				if (kit.lend(pos, state, 220 + mode.random().nextInt(30))) count++;
			}
		}
		if (count == 0) return refuse(p, "no_room");
		kit.sound(Vec3.atCenterOf(base), Kit.noise("block.deepslate_bricks.place"), 1.4F, 0.5F);
		kit.crumbs(Blocks.DEEPSLATE_BRICKS.defaultBlockState(), Vec3.atCenterOf(base), 40, 1.2);
		return true;
	}

	// ------------------------------------------------------------------ snapshot

	void write(CompoundTag tag, PlayerData data) {
		if (!on()) return;
		CompoundTag s = new CompoundTag();
		s.putString("id", owned.getOrDefault(data.id, ""));
		s.putInt("ready", ready.getOrDefault(data.id, 0));
		s.putInt("rest", full.getOrDefault(data.id, 1));
		int[] last = lasting.get(data.id);
		if (last != null && last[0] > now()) {
			s.putInt("until", last[0]);
			s.putInt("lasts", last[1]);
		}
		if (nextRotation > 0) s.putInt("rotation", nextRotation);
		List<String> offer = offers.get(data.id);
		if (offer != null && mode.match().state() != GameState.WORLD_PREPARATION) {
			ListTag list = new ListTag();
			offer.forEach(id -> list.add(StringTag.valueOf(id)));
			s.put("offer", list);
			s.putInt("decide", mode.match().runningTicks() + DECIDE * (offers.values().stream().anyMatch(o -> o.size() > 3) ? 2 : 1) - waited);
		}
		tag.put("skill", s);
	}

	/** The item whose picture stands for an ability. */
	public static String icon(String id) {
		Skill skill = skill(id);
		return skill == null ? "barrier" : skill.icon;
	}
}
