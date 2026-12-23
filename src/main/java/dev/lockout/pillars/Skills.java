package dev.lockout.pillars;

import dev.lockout.core.GameState;
import dev.lockout.game.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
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
			new Skill("bulwark", "deepslate_bricks", 16), new Skill("turtle", "turtle_helmet", 18), new Skill("stomp", "mace", 14), new Skill("burst", "wind_charge", 14), new Skill("fireball", "fire_charge", 16),
			new Skill("tornado", "breeze_rod", 22), new Skill("earthbender", "cobblestone", 16), new Skill("decoy", "armor_stand", 20), new Skill("ghost", "ghast_tear", 20), new Skill("time_freeze", "clock", 30),
			new Skill("double", "bundle", 40), new Skill("reroll", "emerald", 14), new Skill("spider", "cobweb", 18));
	private static final int DECIDE = 20 * 15;

	private final PillarsMode mode;
	private final Kit kit;
	private final Map<UUID, String> owned = new HashMap<>();
	private final Map<UUID, List<String>> offers = new HashMap<>();
	private final Map<UUID, Integer> ready = new HashMap<>();
	private final Map<UUID, Integer> full = new HashMap<>();
	private final Map<UUID, Integer> shelled = new HashMap<>();
	private final Map<UUID, Integer> climbing = new HashMap<>();
	private final Map<UUID, Integer> stomping = new HashMap<>();
	/** Where everybody last had something under their feet. */
	private final Map<UUID, Vec3> ground = new HashMap<>();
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
						offer = new ArrayList<>(offer.subList(0, Math.min(3, offer.size())));
					}
					offers.put(data.id, offer);
				}
				default -> owned.put(data.id, all.get(mode.random().nextInt(all.size())));
			}
		}
		if (mode.settings().get("pl_assign").equals("rotate")) nextRotation = mode.settings().getInt("pl_rotate") * 20;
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

	/** A prize: the ability can be used again at once. */
	void recharge(ServerPlayer p) {
		ready.remove(p.getUUID());
	}

	void apply(ServerPlayer p) {
	}

	void remove(ServerPlayer p) {
		shelled.remove(p.getUUID());
		climbing.remove(p.getUUID());
		stomping.remove(p.getUUID());
		Toys.modify(p, Attributes.KNOCKBACK_RESISTANCE, "turtle", 0, Operation.ADD_VALUE);
		Toys.modify(p, Attributes.MOVEMENT_SPEED, "turtle", 0, Operation.ADD_VALUE);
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
		if (!act(p, id)) {
			kit.tell(p, "no_target");
			mode.match().sound(p, SoundEvents.DISPENSER_FAIL, 0.6F, 1.1F);
			return;
		}
		int rest = skill(id).cooldown * mode.settings().getInt("pl_cooldown") / 5;
		ready.put(p.getUUID(), now() + rest);
		full.put(p.getUUID(), rest);
		mode.match().data(p).count("abilities", 1);
		mode.match().markDirty();
	}

	void tick(int now) {
		tickChoices();
		if (nextRotation > 0 && now >= nextRotation) {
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
			if (p.onGround() && kit.solid(p.blockPosition().below())) ground.put(id, p.position());
			if (shelled.getOrDefault(id, Integer.MAX_VALUE) <= now) remove(p);
			if (climbing.getOrDefault(id, 0) > now) climb(p, now);
			if (stomping.containsKey(id)) slam(p);
		}
	}

	float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		if (source.is(net.minecraft.tags.DamageTypeTags.IS_FALL) && stomping.containsKey(p.getUUID())) return 0;
		return shelled.containsKey(p.getUUID()) ? amount * 0.25F : amount;
	}

	// ------------------------------------------------------------------ what they do

	private boolean act(ServerPlayer p, String id) {
		return switch (id) {
			case "dash" -> dash(p);
			case "air_jump" -> jump(p);
			case "lifeline" -> line(p);
			case "turtle" -> turtle(p);
			case "fireball" -> fireball(p);
			case "tornado" -> tornado(p);
			case "double" -> mode.toys().twin(p, p.getMainHandItem());
			case "ghost" -> ghost(p);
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

	private boolean dash(ServerPlayer p) {
		Vec3 look = p.getLookAngle();
		kit.launch(p, new Vec3(look.x, 0, look.z).normalize().scale(0.95).add(0, 0.26, 0));
		p.fallDistance = 0;
		kit.particles(ParticleTypes.CLOUD, p.position().add(0, 0.4, 0), 16, 0.2, 0.05);
		kit.sound(p.position(), SoundEvents.BREEZE_JUMP, 0.9F, 1.3F);
		mode.toys().go(p, t -> {
			for (LivingEntity e : kit.foes(p, p.position().add(0, 0.9, 0), 1.5)) {
				kit.push(e, look.multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.32, 0), p, "dash");
				return true;
			}
			return t > 8;
		});
		return true;
	}

	/** Straight up from wherever somebody is, also in the middle of a fall. */
	private boolean jump(ServerPlayer p) {
		Vec3 look = p.getLookAngle();
		kit.launch(p, new Vec3(look.x * 0.28, 0.92, look.z * 0.28));
		p.fallDistance = 0;
		mode.toys().soft(p, 30);
		kit.particles(ParticleTypes.CLOUD, p.position(), 24, 0.35, 0.03);
		kit.particles(ParticleTypes.GUST, p.position(), 1, 0, 0);
		kit.sound(p.position(), SoundEvents.BREEZE_JUMP, 1, 1.5F);
		return true;
	}

	/** Pulls whoever falls back to where they last stood. Only there, and only in the air. */
	private boolean line(ServerPlayer p) {
		Vec3 home = ground.get(p.getUUID());
		if (p.onGround() || home == null) return false;
		Vec3 to = home.add(0, 1.3, 0);
		Prop peg = kit.prop(new ItemStack(net.minecraft.world.item.Items.TRIPWIRE_HOOK), home.add(0, 0.5, 0), 70, new Prop.Brain() {
		}).size(0.8F);
		kit.rope(peg, p, 0x8D5530, 70);
		kit.sound(p.position(), SoundEvents.LEAD_TIED, 1.4F, 1);
		mode.toys().soft(p, 100);
		mode.toys().go(p, t -> {
			Vec3 way = to.subtract(p.position());
			p.fallDistance = 0;
			boolean over = way.length() < 1.2 || t > 65 || !p.isAlive() || p.isSpectator();
			if (!over) {
				// First up, then over the edge.
				Vec3 pull = way.y > 1.5 ? new Vec3(way.x * 0.02, Math.min(1.1, 0.35 + way.y * 0.06), way.z * 0.02) : way.normalize().scale(0.5).add(0, 0.12, 0);
				if (t % 2 == 0) kit.launch(p, pull);
				return false;
			}
			peg.discard();
			kit.launch(p, new Vec3(0, 0.1, 0));
			kit.sound(p.position(), SoundEvents.LEAD_UNTIED, 1, 1.2F);
			return true;
		});
		return true;
	}

	/** Three planks straight ahead, no more. */
	private boolean builder(ServerPlayer p) {
		Direction way = p.getDirection();
		BlockPos start = p.onGround() ? BlockPos.containing(p.position().add(0, -0.4, 0)).relative(way) : p.blockPosition().below(2);
		for (int i = 0; p.onGround() && i < 5 && kit.solid(start); i++) start = start.relative(way);
		int count = 0;
		for (int i = 0; i < 3; i++) {
			BlockPos pos = start.relative(way, i);
			if (!kit.place(pos, Blocks.SPRUCE_PLANKS.defaultBlockState())) continue;
			count++;
			kit.particles(ParticleTypes.CRIT, Vec3.atCenterOf(pos), 5, 0.3, 0.05);
		}
		if (count == 0) return false;
		kit.sound(Vec3.atCenterOf(start), Kit.noise("block.wood.place"), 1.2F, 0.8F);
		kit.sound(Vec3.atCenterOf(start), SoundEvents.VILLAGER_WORK_TOOLSMITH, 0.8F, 1.2F);
		return true;
	}

	/** Into the shell: nothing moves its owner and hardly anything hurts, but legs do not work in there. */
	private boolean turtle(ServerPlayer p) {
		shelled.put(p.getUUID(), now() + 80);
		Toys.modify(p, Attributes.KNOCKBACK_RESISTANCE, "turtle", 1, Operation.ADD_VALUE);
		Toys.modify(p, Attributes.MOVEMENT_SPEED, "turtle", -0.95, Operation.ADD_MULTIPLIED_TOTAL);
		Prop shell = kit.prop(new ItemStack(net.minecraft.world.item.Items.TURTLE_HELMET), p.position().add(0, 1, 0), 80, new Prop.Brain() {
			@Override
			public void tick(Prop shell) {
				shell.setPos(p.position().add(0, p.getBbHeight() + 0.1, 0));
				if (!shelled.containsKey(p.getUUID())) shell.discard();
			}
		});
		shell.size(1.3F).motion(Prop.SPIN);
		kit.ring(p.position().add(0, 0.1, 0), 1.4, 0x47BF4A, 16);
		kit.sound(p.position(), SoundEvents.ARMOR_EQUIP_TURTLE, 1.4F, 0.8F);
		return true;
	}

	/** One of a ghast, only smaller. It can be hit back. */
	private boolean fireball(ServerPlayer p) {
		var ball = new net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball(kit.level, p, p.getLookAngle(), 1);
		Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(1.2));
		ball.setPos(at.x, at.y - 0.3, at.z);
		kit.level.addFreshEntity(ball);
		kit.sound(p.position(), SoundEvents.GHAST_SHOOT, 0.9F, 1.1F);
		return true;
	}

	/** Wanders forwards and lifts whoever is too slow. */
	private boolean tornado(ServerPlayer p) {
		Vec3 way = p.getLookAngle().multiply(1, 0, 1).normalize();
		Vec3 from = p.position().add(way.scale(2));
		kit.sound(from, SoundEvents.BREEZE_WHIRL, 1.6F, 0.8F);
		Map<UUID, Integer> caught = new HashMap<>();
		mode.toys().go(p, t -> {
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

	private boolean ghost(ServerPlayer p) {
		p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 90, 0, false, false));
		p.addEffect(new MobEffectInstance(MobEffects.SPEED, 90, 1, false, false));
		kit.particles(ParticleTypes.LARGE_SMOKE, p.position().add(0, 1, 0), 30, 0.3, 0.02);
		kit.sound(p.position(), SoundEvents.ALLAY_ITEM_TAKEN, 0.8F, 0.6F);
		mode.toys().go(p, t -> {
			// Careful eyes see the steps.
			if (t % 9 == 0 && p.onGround()) kit.particles(ParticleTypes.WHITE_ASH, p.position().add(0, 0.1, 0), 3, 0.1, 0);
			if (t < 90 && p.isAlive() && !hits(p)) return false;
			p.removeEffect(MobEffects.INVISIBILITY);
			kit.particles(ParticleTypes.POOF, p.position().add(0, 1, 0), 15, 0.3, 0.03);
			return true;
		});
		return true;
	}

	/** Whoever strikes is seen. */
	private static boolean hits(ServerPlayer p) {
		return p.getLastHurtMob() != null && p.tickCount - p.getLastHurtMobTimestamp() < 3;
	}

	private boolean freeze(ServerPlayer p) {
		Vec3 at = p.position().add(0, 1, 0);
		kit.dome(at, 6.5, 0x7DF9FF, 80);
		kit.sound(at, SoundEvents.BELL_RESONATE, 1.4F, 0.6F);
		Map<Entity, Vec3> shots = new HashMap<>();
		mode.toys().go(p, t -> {
			boolean over = t >= 80;
			for (Entity e : kit.level.getEntities(p, net.minecraft.world.phys.AABB.ofSize(at, 13, 13, 13), e -> e.position().distanceTo(at) < 6.5 && (e instanceof Projectile || e instanceof FallingBlockEntity || e instanceof Prop q && q.velocity != Vec3.ZERO))) {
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
			for (LivingEntity e : kit.foes(p, at, 6.5)) {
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
		p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false));
		kit.sound(p.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.2F);
		Vec3 way = Vec3.directionFromRotation(0, p.getYRot());
		mode.toys().go(p, t -> {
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

	private boolean bend(ServerPlayer p) {
		BlockPos under = p.blockPosition().relative(p.getDirection(), 2);
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos pos : BlockPos.withinManhattan(under, 3)) {
			if (found.size() >= 5) break;
			if (pos.getY() < p.getBlockY() && kit.soft(pos) && kit.solid(pos) && !pos.equals(p.blockPosition().below()) && kit.level.getBlockState(pos.above()).isAir()) found.add(pos.immutable());
		}
		if (found.isEmpty()) return false;
		Vec3 look = p.getLookAngle();
		kit.sound(p.position(), Kit.noise("block.rooted_dirt.break"), 1.4F, 0.5F);
		kit.shake(p.position(), 10, 0.4F);
		for (int i = 0; i < found.size(); i++) {
			FallingBlockEntity rock = kit.loosen(found.get(i), new Vec3(0, 0.52, 0));
			if (rock == null) continue;
			rock.setHurtsEntities(0, 0);
			int wait = 9 + i * 3;
			mode.toys().go(p, t -> {
				if (rock.isRemoved()) return true;
				if (t < wait) return false;
				if (t == wait) {
					Vec3 aim = p.getEyePosition().add(p.getLookAngle().scale(20)).subtract(rock.position()).normalize();
					rock.setDeltaMovement(aim.scale(1.35).add(0, 0.14, 0));
					rock.needsSync = true;
					kit.sound(rock.position(), SoundEvents.WIND_CHARGE_THROW, 0.9F, 0.7F);
				}
				kit.particles(new BlockParticleOption(ParticleTypes.BLOCK, rock.getBlockState()), rock.position(), 2, 0.2, 0);
				LivingEntity e = kit.foes(p, rock.position().add(0, 0.5, 0), 1.3).stream().findFirst().orElse(null);
				if (e == null) return t > 80;
				kit.hurt(e, 3, p, "earthbender");
				kit.push(e, look.multiply(1, 0, 1).normalize().scale(0.72).add(0, 0.26, 0), p, "earthbender");
				kit.crumbs(rock.getBlockState(), rock.position(), 20, 0.3);
				kit.sound(rock.position(), Kit.noise("block.stone.break"), 1.2F, 0.7F);
				rock.discard();
				return true;
			});
		}
		return true;
	}

	private boolean reroll(ServerPlayer p) {
		ItemStack old = p.getMainHandItem();
		if (old.isEmpty()) return false;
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
		return true;
	}

	private boolean stomp(ServerPlayer p) {
		if (p.onGround()) {
			kit.launch(p, new Vec3(0, 0.95, 0).add(p.getLookAngle().multiply(0.45, 0, 0.45)));
			mode.toys().later(p, 13, () -> stomping.put(p.getUUID(), now()));
		} else {
			stomping.put(p.getUUID(), now());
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
		}
		for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-2, -1, -2), p.blockPosition().offset(2, -1, 2))) {
			if (pos.distManhattan(p.blockPosition().below()) > 1 && mode.random().nextInt(3) == 0) kit.loosen(pos.immutable(), new Vec3(0, 0.22, 0));
		}
	}

	private boolean spider(ServerPlayer p) {
		climbing.put(p.getUUID(), now() + 160);
		kit.sound(p.position(), SoundEvents.SPIDER_AMBIENT, 0.9F, 1.5F);
		return true;
	}

	private void climb(ServerPlayer p, int now) {
		p.fallDistance = Math.min(p.fallDistance, 3);
		if (now % 2 != 0) return;
		Vec3 way = Vec3.directionFromRotation(0, p.getYRot());
		boolean wall = false;
		for (double h : new double[] {0.1, 1.1}) wall |= kit.solid(BlockPos.containing(p.position().add(way.scale(0.55)).add(0, h, 0)));
		if (!wall || p.onGround() && !p.getLastClientInput().forward()) return;
		double speed = p.isShiftKeyDown() ? 0 : p.getLastClientInput().forward() ? 0.27 : -0.12;
		kit.launch(p, new Vec3(way.x * 0.06, speed + 0.04, way.z * 0.06));
		if (now % 6 == 0) {
			kit.particles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBWEB.defaultBlockState()), p.position().add(way.scale(0.4)), 3, 0.1, 0);
			kit.sound(p.position(), SoundEvents.SPIDER_STEP, 0.5F, 1.4F);
		}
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
		if (count == 0) return false;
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
