package dev.lockout.pillars;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntPredicate;

/** What the five items of the pillars do. Every one can be seen coming, and every one can be answered. */
public final class Toys {
	/** How far the hook flies. Less than the way from one pillar to the next. */
	private static final double ROPE = 16;
	private static final int FUSE = 40;
	private static final String[] COLORS = {"red", "yellow", "green", "blue"};
	/** Speed upwards with none, one, two, three and four balloons. */
	private static final double[] LIFT = {-0.4, -0.14, -0.04, 0.08, 0.17};

	/** Something that goes on for a while. It returns true when it is over. */
	private static final class Going {
		final IntPredicate step;
		int age;

		Going(IntPredicate step) {
			this.step = step;
		}
	}

	private final PillarsMode mode;
	private final Kit kit;
	private final List<Going> going = new ArrayList<>();
	private final List<Going> fresh = new ArrayList<>();
	private final Map<UUID, Integer> grown = new HashMap<>();
	private final Map<UUID, Prop> hooks = new HashMap<>();
	private final Map<UUID, List<Prop>> balloons = new HashMap<>();
	private final Map<UUID, Integer> soft = new HashMap<>();

	Toys(PillarsMode mode, Kit kit) {
		this.mode = mode;
		this.kit = kit;
	}

	private int now() {
		return mode.match().runningTicks();
	}

	void go(IntPredicate step) {
		fresh.add(new Going(step));
	}

	void later(int ticks, Runnable action) {
		go(t -> {
			if (t < ticks) return false;
			action.run();
			return true;
		});
	}

	/** A part of an item that has a model of its own but can never be held. */
	private static ItemStack part(String toy, String model) {
		ItemStack stack = new ItemStack(Kit.toy(toy));
		stack.set(DataComponents.ITEM_MODEL, Lockout.id(model));
		return stack;
	}

	// ------------------------------------------------------------------ using

	boolean use(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		Toy toy = Toy.of(stack);
		if (toy == null || busy(p) || !act(p, toy.id())) return false;
		mode.match().data(p).count("toys_used", 1);
		if (toy.cooldown() > 0) p.getCooldowns().addCooldown(stack, toy.cooldown());
		if (stack.isDamageableItem()) stack.hurtAndBreak(1, p, hand);
		else stack.shrink(1);
		return true;
	}

	private boolean act(ServerPlayer p, String id) {
		return switch (id) {
			case "grappling_hook" -> hook(p);
			case "giant_mushroom" -> grow(p);
			case "magic_beans" -> beans(p);
			case "cannon" -> cannon(p);
			case "balloons" -> balloons(p);
			default -> false;
		};
	}

	/** Whoever sits in a cannon cannot do anything else. */
	boolean busy(ServerPlayer p) {
		return p.getVehicle() instanceof Prop;
	}

	private boolean nothing(ServerPlayer p) {
		kit.tell(p, "no_target");
		kit.sound(p.position(), SoundEvents.DISPENSER_FAIL, 0.6F, 1.2F);
		return false;
	}

	/** Place on the ground somebody looks at, just above the surface. Without one it is the ground right in front of them. */
	private Vec3 spot(ServerPlayer p, double reach) {
		BlockHitResult hit = kit.wall(p, reach);
		if (hit.getType() != HitResult.Type.MISS) {
			Vec3 at = hit.getDirection() == Direction.UP ? hit.getLocation() : Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()));
			if (kit.solid(BlockPos.containing(at.add(0, -0.2, 0)))) return at;
		}
		if (!p.onGround()) return null;
		for (double far = 1.5; far >= 0; far -= 0.5) {
			Vec3 at = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(far));
			if (kit.solid(BlockPos.containing(at.add(0, -0.2, 0))) && kit.free(BlockPos.containing(at.add(0, 0.2, 0)))) return at;
		}
		return null;
	}

	static void modify(LivingEntity e, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, String name, double amount, Operation operation) {
		var instance = e.getAttribute(attribute);
		if (instance == null) return;
		var id = dev.lockout.Lockout.id("pillars_" + name);
		if (amount == 0) instance.removeModifier(id);
		else instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
	}

	/** The next landing does not hurt. */
	void soft(LivingEntity e, int ticks) {
		soft.put(e.getUUID(), now() + ticks);
	}

	// ------------------------------------------------------------------ grappling hook

	/** Holds on to blocks only, and never next to somebody else: it is for getting around, not for getting at people. */
	private boolean hook(ServerPlayer p) {
		BlockHitResult hit = kit.wall(p, ROPE);
		if (hooks.containsKey(p.getUUID())) return false;
		if (hit.getType() == HitResult.Type.MISS) {
			kit.tell(p, "too_far");
			kit.sound(p.position(), SoundEvents.DISPENSER_FAIL, 0.6F, 1.2F);
			return false;
		}
		if (!kit.foes(p, hit.getLocation(), 4).isEmpty()) {
			kit.tell(p, "hook_people");
			kit.sound(p.position(), SoundEvents.DISPENSER_FAIL, 0.6F, 1.2F);
			return false;
		}
		BlockPos hold = hit.getBlockPos();
		Vec3 end = hit.getLocation();
		Prop claw = kit.prop(part("grappling_hook", "grappling_claw"), p.getEyePosition().add(p.getLookAngle()), 140, new Prop.Brain() {
			/** One hit and the hook comes off. */
			@Override
			public void struck(Prop claw, ServerPlayer by) {
				if (by == p) return;
				mode.credit(p, by, "");
				claw.discard();
			}
		}).motion(Prop.FORWARD).width(0.7F).size(0.9F);
		claw.face(p.getLookAngle());
		hooks.put(p.getUUID(), claw);
		kit.rope(p, claw, 0xCFA863, 140);
		kit.sound(p.position(), SoundEvents.CROSSBOW_SHOOT, 1, 1.3F);
		kit.sound(p.position(), Kit.noise("block.chain.place"), 1, 1.4F);
		Vec3 back = end.subtract(p.getEyePosition()).normalize().scale(0.35);
		Vec3 flat = end.subtract(p.position()).multiply(1, 0, 1).lengthSqr() < 1 ? Vec3.ZERO : end.subtract(p.position()).multiply(1, 0, 1).normalize();
		int[] caught = {-1};
		// Sneaking lets go, but people on a pillar often sneak already when they throw: only a new press counts.
		boolean[] stood = {false};
		go(t -> {
			if (caught[0] >= 0 && !p.isShiftKeyDown()) stood[0] = true;
			boolean over = claw.isRemoved() || !p.isAlive() || p.isSpectator() || t > 110 || caught[0] >= 0 && (stood[0] && p.isShiftKeyDown() || !kit.solid(hold));
			if (!over && caught[0] < 0) {
				Vec3 way = end.subtract(back).subtract(claw.middle());
				if (way.length() > 2.2) {
					claw.setPos(claw.position().add(way.normalize().scale(2.2)));
					return false;
				}
				claw.setPos(claw.position().add(way));
				caught[0] = t;
				kit.crumbs(kit.level.getBlockState(hold), end, 14, 0.15);
				kit.sound(end, SoundEvents.TRIDENT_HIT_GROUND, 1, 1.4F);
				return false;
			}
			if (!over) {
				Vec3 way = end.subtract(p.position().add(0, 1, 0));
				p.fallDistance = 0;
				// Whoever swings past the hook is there as well.
				boolean past = flat != Vec3.ZERO && way.dot(flat) < 0.4 && way.y < 0.5;
				if (way.length() > 1.9 && !past && t - caught[0] < 70) {
					if (t % 2 == 0) kit.launch(p, p.getKnownMovement().scale(0.8).add(way.normalize().scale(0.24)).add(0, 0.09, 0));
					if (t % 4 == 0) kit.sound(p.position(), SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 0.5F, 1 + (t - caught[0]) * 0.02F);
					return false;
				}
				// A last swing in the direction of the throw, high enough to get over the edge.
				kit.launch(p, flat.scale(0.28).add(0, way.y > -0.6 ? 0.6 : 0.15, 0));
			}
			hooks.remove(p.getUUID());
			claw.discard();
			soft(p, 40);
			kit.sound(p.position(), Kit.noise("block.chain.break"), 0.8F, 1.2F);
			return true;
		});
		return true;
	}

	// ------------------------------------------------------------------ giant mushroom

	private boolean grow(ServerPlayer p) {
		if (grown.containsKey(p.getUUID())) return false;
		modify(p, Attributes.KNOCKBACK_RESISTANCE, "grow", 0.7, Operation.ADD_VALUE);
		modify(p, Attributes.ENTITY_INTERACTION_RANGE, "grow", 2.5, Operation.ADD_VALUE);
		modify(p, Attributes.STEP_HEIGHT, "grow", 1, Operation.ADD_VALUE);
		modify(p, Attributes.ATTACK_KNOCKBACK, "grow", 1, Operation.ADD_VALUE);
		grown.put(p.getUUID(), now() + 220);
		kit.sound(p.position(), SoundEvents.GENERIC_EAT, 1, 0.8F);
		kit.crumbs(Blocks.RED_MUSHROOM_BLOCK.defaultBlockState(), p.position().add(0, 1.4, 0), 12, 0.2);
		go(t -> {
			// Three jolts, each one with a pop.
			if (!grown.containsKey(p.getUUID())) return true;
			if (t % 5 != 0) return false;
			int step = t / 5 + 1;
			modify(p, Attributes.SCALE, "grow", 1.3 * step / 3, Operation.ADD_MULTIPLIED_TOTAL);
			kit.sound(p.position(), SoundEvents.PUFFER_FISH_BLOW_UP, 1.2F, 1.1F - step * 0.17F);
			kit.particles(ParticleTypes.POOF, p.position().add(0, step * 0.6, 0), 12, 0.3 + step * 0.15, 0.04);
			return step >= 3;
		});
		return true;
	}

	private static void ungrow(LivingEntity e) {
		for (var a : List.of(Attributes.SCALE, Attributes.KNOCKBACK_RESISTANCE, Attributes.ENTITY_INTERACTION_RANGE, Attributes.STEP_HEIGHT, Attributes.ATTACK_KNOCKBACK)) modify(e, a, "grow", 0, Operation.ADD_VALUE);
	}

	/** A giant is hard to move, but the ground suffers from every step. */
	private void giants(int now) {
		for (var entry : List.copyOf(grown.entrySet())) {
			LivingEntity e = alive(entry.getKey());
			if (e == null || entry.getValue() <= now) {
				grown.remove(entry.getKey());
				if (e != null) {
					ungrow(e);
					kit.sound(e.position(), SoundEvents.PUFFER_FISH_BLOW_OUT, 1, 0.8F);
				}
				continue;
			}
			if (now % 7 != 0 || !e.onGround() || e.getDeltaMovement().horizontalDistance() < 0.02 && now % 21 != 0) continue;
			kit.sound(e.position(), SoundEvents.RAVAGER_STEP, 0.9F, 0.8F);
			BlockPos under = BlockPos.containing(e.position().add(mode.random().nextGaussian() * 0.7, -0.4, mode.random().nextGaussian() * 0.7));
			if (mode.random().nextInt(3) == 0) kit.loosen(under, Vec3.ZERO);
		}
	}

	private LivingEntity alive(UUID id) {
		return kit.level.getEntity(id) instanceof LivingEntity e && e.isAlive() ? e : null;
	}

	// ------------------------------------------------------------------ magic beans

	/** On the ground they grow up, on a wall they grow out like a bridge. Without a target the bridge starts at the edge in front. */
	private boolean beans(ServerPlayer p) {
		BlockHitResult hit = kit.wall(p, 6);
		Direction way;
		BlockPos root;
		if (hit.getType() != HitResult.Type.MISS) {
			way = hit.getDirection() == Direction.DOWN ? Direction.UP : hit.getDirection();
			root = hit.getBlockPos().relative(way);
		} else {
			if (!p.onGround()) return nothing(p);
			way = p.getXRot() < -45 ? Direction.UP : p.getDirection();
			BlockPos edge = p.getOnPos();
			for (int i = 0; way != Direction.UP && i < 8 && !kit.free(edge); i++) edge = edge.relative(way);
			root = way == Direction.UP ? p.blockPosition().relative(p.getDirection(), 2) : edge;
			if (!kit.free(root)) return nothing(p);
		}
		boolean up = way == Direction.UP;
		int length = up ? 18 : 10;
		BlockState wood = Blocks.JUNGLE_WOOD.defaultBlockState();
		BlockState leaf = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		BlockState bloom = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		kit.sound(Vec3.atCenterOf(root), Kit.noise("block.rooted_dirt.place"), 1, 0.8F);
		go(t -> {
			if (t < 10) {
				if (t % 3 == 0) kit.particles(ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(root), 4, 0.3, 0);
				return false;
			}
			if (t % 2 != 0) return false;
			int k = (t - 10) / 2;
			// The stalk winds around its own axis.
			BlockPos at = up ? root.offset((int) Math.round(Math.sin(k * 0.55) * 0.9), k, (int) Math.round(Math.cos(k * 0.55) * 0.9 - 0.9)) : root.relative(way, k);
			if (!kit.free(at) && !kit.level.getBlockState(at).is(Blocks.VINE)) return true;
			kit.level.setBlockAndUpdate(at, wood);
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos side = at.relative(d);
				if ((up || d.getAxis() != way.getAxis()) && kit.free(side)) kit.level.setBlock(side, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(d.getOpposite()), true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
			if (k % 6 == 5) leaves(at, up ? 2 : 1, leaf, bloom);
			kit.particles(ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(at), 5, 0.5, 0);
			kit.sound(Vec3.atCenterOf(at), Kit.noise("block.azalea_leaves.place"), 0.8F, 0.7F + k * 0.04F);
			if (up) for (LivingEntity e : kit.living(Vec3.atCenterOf(at), 1.3)) kit.launch(e, new Vec3(0, 0.45, 0));
			if (k < length - 1) return false;
			leaves(at, up ? 3 : 2, leaf, bloom);
			return true;
		});
		return true;
	}

	private void leaves(BlockPos at, int r, BlockState leaf, BlockState bloom) {
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-r, 0, -r), at.offset(r, 0, r))) {
			if (pos.distSqr(at) <= r * r + 1 && pos.distManhattan(at) > 1) kit.place(pos.immutable(), kit.level.getRandom().nextInt(4) == 0 ? bloom : leaf);
		}
	}

	// ------------------------------------------------------------------ cannon

	/** Three shots for anybody who climbs in. Where it goes is up to whoever sits inside. */
	private boolean cannon(ServerPlayer p) {
		Vec3 at = spot(p, 6);
		if (at == null) return nothing(p);
		Prop barrel = kit.prop(part("cannon", "cannon_barrel"), at.add(0, 0.95, 0), Integer.MAX_VALUE, new Prop.Brain() {
		}).motion(Prop.FORWARD).size(1.7F);
		barrel.face(Vec3.directionFromRotation(-35, p.getYRot()));
		Vec3 home = barrel.position();
		Prop base = kit.prop(part("cannon", "cannon_base"), at.add(0, 0.3, 0), 20 * 90, new Prop.Brain() {
			int fuse, shots = 3, hits, fired = -100;

			@Override
			public void tick(Prop base) {
				if (!kit.solid(BlockPos.containing(base.position().add(0, -0.2, 0)))) {
					wreck(base);
					return;
				}
				// The recoil, and the way back into place.
				double kick = Math.max(0, 1 - (base.age - fired) / 8.0) * 0.45;
				barrel.setPos(home.subtract(Vec3.directionFromRotation(barrel.getXRot(), barrel.getYRot()).scale(kick)));
				if (!(base.getFirstPassenger() instanceof ServerPlayer rider)) {
					fuse = 0;
					base.bar(-1);
					return;
				}
				barrel.face(rider.getLookAngle());
				base.setYRot(rider.getYRot());
				base.bar(1 - fuse / (float) FUSE);
				kit.particles(ParticleTypes.SMALL_FLAME, barrel.middle().subtract(rider.getLookAngle().scale(0.9)).add(0, 0.5, 0), 2, 0.05, 0.02);
				if (fuse % 10 == 0) kit.sound(base.position(), SoundEvents.NOTE_BLOCK_HAT.value(), 1, 0.9F + fuse * 0.025F);
				if (++fuse >= FUSE) fire(base, rider);
			}

			private void fire(Prop base, ServerPlayer rider) {
				Vec3 way = rider.getLookAngle();
				Vec3 mouth = barrel.middle().add(way.scale(1.3));
				rider.stopRiding();
				rider.teleportTo(mouth.x, mouth.y, mouth.z);
				rider.fallDistance = 0;
				soft(rider, 120);
				Toys.this.later(1, () -> kit.launch(rider, way.scale(2.3).add(0, 0.15, 0)));
				go(t -> {
					kit.particles(ParticleTypes.CAMPFIRE_COSY_SMOKE, rider.position().add(0, 0.6, 0), 1, 0.1, 0.005);
					return t > 14 || !rider.isAlive() || rider.isSpectator();
				});
				for (LivingEntity e : kit.foes(rider, mouth.add(way), 2.6)) kit.push(e, way.scale(0.8).add(0, 0.35, 0), rider, "cannon");
				kit.particles(ParticleTypes.EXPLOSION, mouth, 2, 0.2, 0);
				kit.particles(ParticleTypes.LARGE_SMOKE, mouth, 30, 0.3, 0.09);
				kit.particles(ParticleTypes.FLAME, mouth, 16, 0.2, 0.1);
				kit.sound(mouth, SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 1.25F);
				kit.sound(mouth, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.4F, 0.7F);
				kit.shake(mouth, 12, 0.5F);
				fired = base.age;
				fuse = 0;
				base.bar(-1);
				if (--shots == 0) Toys.this.later(12, () -> wreck(base));
			}

			@Override
			public void used(Prop base, ServerPlayer by) {
				if (shots <= 0 || base.isVehicle() || by.isPassenger() || base.age - fired < 15) return;
				if (!by.startRiding(base)) return;
				kit.tell(by, "cannon", net.minecraft.network.chat.Component.keybind("key.sneak"));
				kit.sound(base.position(), SoundEvents.ARMOR_EQUIP_IRON.value(), 1, 0.7F);
				kit.sound(base.position(), SoundEvents.TNT_PRIMED, 1, 1);
			}

			/** Three hits from anybody and it falls apart, with or without somebody inside. */
			@Override
			public void struck(Prop base, ServerPlayer by) {
				if (base.hasPassenger(by)) return;
				kit.sound(base.position(), SoundEvents.ANVIL_LAND, 0.6F, 1.6F);
				kit.particles(ParticleTypes.CRIT, base.middle(), 10, 0.4, 0.2);
				if (++hits >= 3) wreck(base);
			}

			@Override
			public void over(Prop base) {
				wreck(base);
			}

			private void wreck(Prop base) {
				if (barrel.isRemoved()) return;
				base.ejectPassengers();
				kit.crumbs(Blocks.IRON_BLOCK.defaultBlockState(), barrel.middle(), 26, 0.4);
				kit.crumbs(Blocks.SPRUCE_PLANKS.defaultBlockState(), base.middle(), 26, 0.4);
				kit.sound(base.position(), SoundEvents.ITEM_BREAK.value(), 1, 0.7F);
				barrel.discard();
				base.discard();
			}
		});
		base.width(1.1F).size(1.7F).setYRot(p.getYRot());
		kit.sound(at, Kit.noise("block.anvil.place"), 0.7F, 0.8F);
		kit.sound(at, Kit.noise("block.wood.place"), 1.2F, 0.7F);
		return true;
	}

	// ------------------------------------------------------------------ balloons

	/** Four of them lift, two almost float, one is a bad idea. Anybody can pop them. */
	private boolean balloons(ServerPlayer p) {
		if (balloons.containsKey(p.getUUID())) return false;
		List<Prop> bunch = new ArrayList<>();
		for (int i = 0; i < COLORS.length; i++) {
			int turn = i;
			Prop balloon = kit.prop(part("balloons", "balloon_" + COLORS[i]), p.position().add(0, 2.6, 0), 20 * 20, new Prop.Brain() {
				@Override
				public void tick(Prop balloon) {
					if (balloon.velocity != Vec3.ZERO) return;
					double a = turn * Math.PI / 2 + Math.sin(balloon.age * 0.04) * 0.4;
					double out = Math.min(1, balloon.age / 10.0);
					double high = p.getBbHeight() + 0.7 + (turn % 2) * 0.45 + Math.sin(balloon.age * 0.11 + turn * 1.7) * 0.09;
					// They lag behind a little, the way balloons do.
					Vec3 to = p.position().add(Math.cos(a) * 0.62 * out, high, Math.sin(a) * 0.62 * out);
					balloon.setPos(balloon.age < 2 ? to : balloon.position().lerp(to, 0.6));
				}

				@Override
				public void struck(Prop balloon, ServerPlayer by) {
					if (by != p) mode.credit(p, by, "balloons");
					pop(p, balloon);
				}
			}).size(1.15F).width(0.8F).motion(Prop.HOVER);
			kit.rope(p, balloon, 0xF3F3EF, 20 * 20);
			bunch.add(balloon);
		}
		balloons.put(p.getUUID(), bunch);
		kit.sound(p.position(), SoundEvents.PUFFER_FISH_BLOW_UP, 1, 1.5F);
		kit.sound(p.position(), SoundEvents.LEAD_TIED, 1, 1.4F);
		p.fallDistance = 0;
		int[] last = {0};
		go(t -> {
			if (balloons.get(p.getUUID()) != bunch) return true;
			bunch.removeIf(Prop::isRemoved);
			boolean landed = t > 15 && bunch.size() < 3 && (p.onGround() || p.isInWater());
			if (bunch.isEmpty() || landed || !p.isAlive() || p.isSpectator() || p.isPassenger()) {
				balloons.remove(p.getUUID());
				release(bunch);
				return true;
			}
			// One gives up every two seconds, and sneaking pops one earlier.
			if (t - last[0] >= 40 || p.isShiftKeyDown() && t - last[0] >= 12) {
				last[0] = t;
				pop(p, bunch.removeLast());
			}
			p.fallDistance = 0;
			if (t % 2 != 0) return false;
			Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
			Vec3 v = p.getKnownMovement();
			double lift = p.getY() > mode.ceiling() - 3 ? -0.05 : LIFT[bunch.size()];
			kit.launch(p, new Vec3(v.x * 0.8 + look.x * 0.026, v.y + (lift - v.y) * 0.35, v.z * 0.8 + look.z * 0.026));
			return false;
		});
		return true;
	}

	private void pop(ServerPlayer p, Prop balloon) {
		if (balloon.isRemoved()) return;
		Vec3 at = balloon.middle();
		kit.particles(ParticleTypes.POOF, at, 8, 0.15, 0.05);
		kit.crumbs(Kit.block(COLORS[Math.floorMod(balloon.getId(), COLORS.length)] + "_wool"), at, 10, 0.2);
		kit.sound(at, SoundEvents.CHICKEN_EGG, 1.4F, 1.6F);
		kit.sound(at, SoundEvents.FIREWORK_ROCKET_BLAST, 0.7F, 1.9F);
		balloon.discard();
	}

	/** What is left of the bunch flies away. */
	private void release(List<Prop> bunch) {
		for (Prop balloon : bunch) {
			balloon.velocity = new Vec3(mode.random().nextGaussian() * 0.03, 0.16, mode.random().nextGaussian() * 0.03);
			balloon.life(balloon.age + 60);
		}
	}

	// ------------------------------------------------------------------ running

	void tick(int now) {
		going.addAll(fresh);
		fresh.clear();
		going.removeIf(g -> g.step.test(g.age++));
		giants(now);
	}

	float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		if (!source.is(DamageTypeTags.IS_FALL)) return amount;
		if (soft.getOrDefault(p.getUUID(), -1) > now()) {
			soft.remove(p.getUUID());
			return 0;
		}
		return grown.containsKey(p.getUUID()) ? amount * 0.4F : amount;
	}

	void forget(ServerPlayer p) {
		soft.remove(p.getUUID());
		if (busy(p)) p.stopRiding();
		Prop claw = hooks.remove(p.getUUID());
		if (claw != null) claw.discard();
		List<Prop> bunch = balloons.remove(p.getUUID());
		if (bunch != null) release(bunch);
		if (grown.remove(p.getUUID()) != null) ungrow(p);
	}

	void end() {
		going.clear();
		fresh.clear();
	}
}
