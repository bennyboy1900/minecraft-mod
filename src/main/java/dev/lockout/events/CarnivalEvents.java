package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.stats.*;
import net.minecraft.tags.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.minecraft.util.Mth;


import java.util.*;

/** What a fairground and a public office have to offer: a tornado, a volcano, a cannon, a jury and a tax inspector. */
final class CarnivalEvents {
	private CarnivalEvents() {
	}

	static List<EventDef> world() {
		Group g = new Group("world");
		g.add("tornado", "wind_charge", "mixed", 10, 60, 1, "push place gravity sky weather bend", s -> s.outside() && s.sameLevel() && s.grounded(), Tornado::new);
		g.add("volcano", "magma_block", "mixed", 6, 48, 1, "place blocks", s -> s.outside() && s.sameLevel() && s.grounded(), Volcano::new);
		return g.list;
	}

	static List<EventDef> body() {
		Group g = new Group("body");
		g.add("hamster_ball", "heart_of_the_sea", "good", 3, 45, 1, "body push ground gravity", s -> s.grounded() && s.room(3), HamsterBall::new);
		return g.list;
	}

	static List<EventDef> challenges() {
		Group g = new Group("challenge");
		g.add("cannonball", "firework_rocket", "mixed", 4, 24, 1, "push place gravity body sneak", s -> s.outside() && s.grounded(), Cannonball::new);
		g.add("whack_a_mole", "brown_wool", "mixed", 3, 36, 1, "place swing", s -> s.grounded() && s.room(2), WhackAMole::new);
		g.add("talent_show", "jukebox", "good", 4, 34, 1, "place card input", s -> s.grounded() && s.sameLevel() && s.room(2), TalentShow::new);
		return g.list;
	}

	static List<EventDef> rules() {
		Group g = new Group("rules");
		g.add("tax_inspector", "writable_book", "mixed", 3, 40, 1, "card sneak mobs", s -> s.grounded() && s.players().stream().allMatch(p -> TaxInspector.taxable(p) >= 0), TaxInspector::new);
		g.add("ad_break", "painting", "good", 0, 30, 1, "card sneak", s -> s.players().stream().allMatch(p -> Run.monsters(p.level(), p.position(), 12).isEmpty()), AdBreak::new);
		g.add("lag", "repeater", "mixed", 0, 40, 0.8, "input push", s -> s.grounded(), Lag::new);
		return g.list;
	}

	// ------------------------------------------------------------------ tornado

	/** Comes down from the clouds and wanders after the players. It takes along whatever is loose. Whoever rides it all the way up gets something for it. */
	private static final class Tornado extends Run {
		/** So long a hole stays at most. When the storm is over they close sooner. */
		private static final int BACK = 20 * 90;
		private final Map<UUID, Integer> thrown = new HashMap<>();
		private final List<BlockPos> holes = new ArrayList<>();
		private ServerLevel level;
		private Vec3 at;
		private double way;

		@Override
		protected void warn(int left) {
			if (at != null) return;
			ServerPlayer p = players().stream().filter(o -> o.level().canSeeSky(o.blockPosition().above())).findFirst().orElse(players().getFirst());
			level = p.level();
			// Where the player looks, so that nobody misses how it comes down.
			way = Math.toRadians(-p.getYRot()) + (random.nextDouble() - 0.5) * 0.9;
			Vec3 far = p.position().add(Math.sin(way) * 62, 0, Math.cos(way) * 62);
			at = new Vec3(far.x, floor(far.x, far.z, p.getY()), far.z);
			way += Math.PI;
			data.put("tornado", place());
			match.markDirty();
		}

		/** Land that is not there yet has no height. */
		private double floor(double x, double z, double known) {
			BlockPos pos = BlockPos.containing(x, known, z);
			return level.isLoaded(pos) ? surface(level, pos.getX(), pos.getZ()) : known;
		}

		private CompoundTag place() {
			CompoundTag tag = at(at);
			tag.putString("level", level.dimension().identifier().toString());
			return tag;
		}

		@Override
		protected void tick() {
			if (at == null) warn(0);
			List<ServerPlayer> near = players().stream().filter(p -> p.level() == level && !flying(p)).toList();
			if (!near.isEmpty()) {
				Vec3 to = near.stream().min(Comparator.comparingDouble(p -> p.position().distanceToSqr(at))).orElseThrow().position().subtract(at);
				double wanted = Math.atan2(to.x, to.z) + Math.sin(time * 0.021) * 0.9;
				way += Math.clamp(Math.atan2(Math.sin(wanted - way), Math.cos(wanted - way)), -0.05, 0.05);
			}
			double pace = 0.2 + 0.06 * power;
			double x = at.x + Math.sin(way) * pace, z = at.z + Math.cos(way) * pace;
			double ground = floor(x, z, at.y);
			at = new Vec3(x, at.y + Math.clamp(ground - at.y, -0.4, 0.4), z);
			if (every(3)) showAll("tornado", place());
			double wide = Twister.radius(Twister.EXIT) + Twister.REACH;
			for (Entity e : level.getEntities((Entity) null, new AABB(at.x - wide, at.y - 5, at.z - wide, at.x + wide, at.y + Twister.HEIGHT, at.z + wide))) {
				if (e instanceof ServerPlayer p) ride(p);
				else if (e instanceof LivingEntity || e instanceof ItemEntity) carry(e);
			}
			if (every(2)) rip();
		}

		/** Has just been thrown out and is on the way down. */
		private boolean flying(ServerPlayer p) {
			return time - thrown.getOrDefault(p.getUUID(), -1000) < 100;
		}

		/** The wind itself is done by the client of the player, see TornadoView. */
		private void ride(ServerPlayer p) {
			if (!match.isPlaying(p) || p.isSpectator() || p.getAbilities().flying || flying(p) || !Twister.inside(at, p.position(), time)) return;
			p.fallDistance = 0;
			if (p.isPassenger()) p.stopRiding();
			softLanding(p, 240);
			// Hit by something that flies around. Every hit also stops the player for a moment.
			if (every(60)) hurtBy(p, p.damageSources().flyIntoWall(), 1.5 * power);
			if (p.getY() - at.y < Twister.EXIT) return;
			thrown.put(p.getUUID(), time);
			show(p, "tornado_out", new CompoundTag());
			launch(p, out(p).add(0, 0.7, 0));
			sound(p, SoundEvents.WIND_CHARGE_BURST, 1.5F, 0.6F);
			// The show goes on for the others and for everybody who wants to fly again, so this is no win that ends it.
			if (count(p, 1) > 1) return;
			say(p, "eye");
			reward(p, 2);
		}

		private Vec3 out(Entity e) {
			Vec3 round = Twister.round(at, e.position(), time);
			return round.scale(1.2).add(new Vec3(-round.z, 0, round.x).scale(-0.8));
		}

		private void carry(Entity e) {
			double up = e.getY() - at.y;
			boolean inside = Twister.inside(at, e.position(), time);
			if (inside && up > Twister.EXIT) {
				e.setDeltaMovement(out(e).add(0, 0.4, 0));
				e.needsSync = true;
				// Cows and villagers sail down again.
				if (e instanceof LivingEntity living && !(e instanceof net.minecraft.world.entity.monster.Enemy)) living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, false, false));
				return;
			}
			Vec3 pull = Twister.pull(at, e.position(), e.getDeltaMovement(), time, 0.8 + (e.getId() & 7) * 0.05, 1);
			if (pull == Vec3.ZERO) return;
			if (inside) {
				e.fallDistance = 0;
				if (e.isPassenger()) e.stopRiding();
			}
			push(e, pull);
		}

		/** Blocks one by one out of the ground, from trees and from roofs. They all come back later. */
		private void rip() {
			ListTag gone = new ListTag();
			for (int i = 0; i < 9 && gone.size() < 2; i++) {
				double angle = random.nextDouble() * Math.PI * 2, far = Math.sqrt(random.nextDouble()) * (Twister.radius(8) + 3.5);
				int x = Mth.floor(at.x + Math.sin(angle) * far), z = Mth.floor(at.z + Math.cos(angle) * far);
				// From above, as the wind does it: leaves before trunks, roofs before floors.
				int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
				if (Math.abs(y - at.y) > 24) continue;
				BlockPos pos = new BlockPos(x, y, z);
				BlockState state = level.getBlockState(pos);
				// Never deeper than two blocks.
				if (!loose(state, pos) || match.temp.contains(level, pos.above()) && match.temp.contains(level, pos.above(2))) continue;
				place(level, pos, Blocks.AIR.defaultBlockState(), BACK);
				if (!level.getBlockState(pos).isAir()) continue;
				holes.add(pos);
				CompoundTag tag = new CompoundTag();
				tag.putInt("x", x);
				tag.putInt("y", y);
				tag.putInt("z", z);
				tag.putInt("block", Block.getId(state));
				gone.add(tag);
			}
			if (gone.isEmpty()) return;
			CompoundTag tag = new CompoundTag();
			tag.put("blocks", gone);
			showAll("tornado_rip", tag);
		}

		private boolean loose(BlockState state, BlockPos pos) {
			if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
			float hard = state.getDestroySpeed(level, pos);
			if (hard < 0 || hard > 3) return false;
			// Doors, beds and tall flowers have two halves.
			return state.is(BlockTags.LEAVES) || state.isCollisionShapeFullBlock(level, pos) || state.canBeReplaced() && !(state.getBlock() instanceof DoublePlantBlock) || state.is(BlockTags.SMALL_FLOWERS);
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_FALL) && at != null && player.position().distanceTo(at) < 140 ? amount * 0.1F : amount;
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 240));
			// Now everything grows back piece by piece.
			for (BlockPos pos : holes) match.temp.until(level, pos, 100 + random.nextInt(400));
		}
	}

	// ------------------------------------------------------------------ volcano

	/** Grows out of the ground, coughs and throws ores around. */
	private static final class Volcano extends Run {
		private static final int TALL = 9;
		private record Bomb(BlockPos to, int at) {
		}

		private final List<Bomb> bombs = new ArrayList<>();
		private ServerLevel level;
		private BlockPos foot;
		private int grown;

		@Override
		protected void warn(int left) {
			if (foot == null) {
				ServerPlayer p = players().getFirst();
				level = p.level();
				foot = spot(p, 17, 24);
				if (foot == null) foot = p.blockPosition().offset(18, 0, 0);
				foot = new BlockPos(foot.getX(), surface(level, foot.getX(), foot.getZ()), foot.getZ());
				data.put("volcano", at(center(foot)));
				match.markDirty();
			}
			if (left % 8 != 0) return;
			each(p -> show(p, "rumble", new CompoundTag()));
			farParticles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, center(foot), 12, 1.4, 0.03);
			level.playSound(null, foot, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.AMBIENT, 2, 0.5F);
		}

		@Override
		protected void tick() {
			if (foot == null) warn(1);
			if (grown <= TALL && every(9)) grow(grown++);
			if (grown <= TALL) return;
			Vec3 mouth = center(foot).add(0, TALL + 0.5, 0);
			if (every(3)) farParticles(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, mouth, 2, 0.5, 0.06);
			if (every(4)) farParticles(level, ParticleTypes.LAVA, mouth, 5, 0.6, 0.2);
			if (left() > 60 && every((int) Math.max(6, 13 / power))) erupt(mouth);
			bombs.removeIf(b -> {
				if (b.at > time) return false;
				land(b);
				return true;
			});
		}

		private void grow(int layer) {
			double r = (TALL - layer) * 0.72 + 1.3;
			for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
				double far = Math.hypot(x, z) + random.nextDouble() * 0.7;
				if (far > r) continue;
				BlockPos pos = foot.offset(x, layer, z);
				// The slope reaches down to the ground on uneven land.
				for (int down = 0; down < (layer == 0 ? 5 : 1); down++) {
					BlockPos at = pos.below(down);
					BlockState there = level.getBlockState(at);
					if (!there.isAir() && !there.canBeReplaced()) break;
					boolean hot = layer == TALL || random.nextInt(9) == 0;
					place(level, at, (hot ? Blocks.MAGMA_BLOCK : random.nextInt(3) == 0 ? Blocks.BASALT : Blocks.BLACKSTONE).defaultBlockState(), length - time + 60);
				}
			}
			for (ServerPlayer p : players()) if (p.level() == level && Math.hypot(p.getX() - foot.getX() - 0.5, p.getZ() - foot.getZ() - 0.5) < r + 0.8 && p.getY() < foot.getY() + layer + 1) {
				launch(p, p.position().subtract(center(foot)).multiply(1, 0, 1).normalize().scale(0.7).add(0, 0.7, 0));
				softLanding(p, 100);
			}
			farParticles(level, ParticleTypes.LARGE_SMOKE, center(foot).add(0, layer, 0), 24, r * 0.6, 0.04);
			level.playSound(null, foot, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.AMBIENT, 2, 0.6F + layer * 0.03F);
			each(p -> show(p, "rumble", new CompoundTag()));
		}

		private void erupt(Vec3 mouth) {
			double angle = random.nextDouble() * Math.PI * 2, far = 9 + random.nextDouble() * 15;
			BlockPos to = null;
			// Every third one comes close to somebody.
			if (random.nextInt(3) == 0) to = spot(choose(players()), 1, 5);
			if (to == null) {
				int x = (int) (mouth.x + Math.sin(angle) * far), z = (int) (mouth.z + Math.cos(angle) * far);
				to = new BlockPos(x, surface(level, x, z), z);
			}
			int ticks = 44;
			bombs.add(new Bomb(to, time + ticks));
			CompoundTag tag = at(center(to));
			tag.putDouble("fx", mouth.x);
			tag.putDouble("fy", mouth.y);
			tag.putDouble("fz", mouth.z);
			tag.putInt("ticks", ticks);
			showAll("lavabomb", tag);
			level.playSound(null, BlockPos.containing(mouth), SoundEvents.FIRECHARGE_USE, SoundSource.AMBIENT, 3, 0.5F);
		}

		private void land(Bomb b) {
			Vec3 at = center(b.to);
			farParticles(level, ParticleTypes.EXPLOSION, at.add(0, 0.5, 0), 3, 0.6, 0);
			farParticles(level, ParticleTypes.LAVA, at, 14, 0.6, 0.2);
			sound(level, at, SoundEvents.DRAGON_FIREBALL_EXPLODE, 1.2F, 1.2F);
			for (ServerPlayer p : players()) if (p.level() == level && p.position().distanceTo(at) < 2.6) {
				hurtBy(p, p.damageSources().lava(), 5 * power);
				launch(p, p.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.5).add(0, 0.4, 0));
			}
			ItemStack loot = switch (random.nextInt(14)) {
				case 0 -> new ItemStack(Items.DIAMOND);
				case 1, 2 -> new ItemStack(Items.OBSIDIAN);
				case 3, 4 -> new ItemStack(Items.GOLD_INGOT, 2);
				case 5, 6, 7, 8 -> new ItemStack(Items.IRON_INGOT, 1 + random.nextInt(2));
				case 9, 10 -> new ItemStack(Items.COAL, 3);
				case 11 -> new ItemStack(Items.COOKED_CHICKEN, 2);
				default -> ItemStack.EMPTY;
			};
			if (!loot.isEmpty()) drop(level, at.add(0, 0.6, 0), loot);
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 160));
		}
	}

	// ------------------------------------------------------------------ hamster ball

	/** Slides, bumps into things and never breaks a bone. */
	private static final class HamsterBall extends Run {
		private final Map<UUID, Double> peak = new HashMap<>();

		@Override
		protected void join(ServerPlayer p) {
			multiply(p, Attributes.FRICTION_MODIFIER, 0.16);
			multiply(p, Attributes.MOVEMENT_SPEED, 1.15);
			add(p, Attributes.STEP_HEIGHT, 0.6);
			add(p, Attributes.SAFE_FALL_DISTANCE, 1000);
			sound(p, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1, 0.5F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			double top = Math.max(peak.getOrDefault(p.getUUID(), p.getY()), p.getY());
			peak.put(p.getUUID(), top);
			if (p.onGround()) {
				double fall = top - p.getY();
				peak.put(p.getUUID(), p.getY());
				if (fall > 1.6 && !p.isShiftKeyDown()) {
					Vec3 go = p.getKnownMovement();
					launch(p, new Vec3(go.x, Math.min(1.6, Math.sqrt(fall) * 0.31), go.z));
					sound(p, named("block.slime_block.fall"), 1, 0.7F);
				}
			}
			Vec3 go = p.getKnownMovement().multiply(1, 0, 1);
			if (go.length() < 0.2) return;
			for (Mob mob : mobs(p.level(), p.position(), 1.9)) {
				if (mob.hurtTime > 0) continue;
				mob.hurtServer(p.level(), p.damageSources().playerAttack(p), (float) Math.min(8, 2 + go.length() * 9));
				push(mob, go.normalize().scale(0.7 + go.length()).add(0, 0.45, 0));
				sound(p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
				gauge(p, Math.min(10, count(p, 1)), 10);
				if (number(p) == 10) {
					say(p, "strike");
					reward(p, 2);
				}
			}
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_FALL) ? 0 : amount * 0.5F;
		}

		@Override
		protected void stop() {
			each(p -> {
				softLanding(p, 100);
				particles(p.level(), ParticleTypes.BUBBLE_POP, p.position().add(0, 1, 0), 60, 0.9, 0.1);
				sound(p, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1.5F, 0.7F);
			});
		}
	}

	// ------------------------------------------------------------------ cannon

	/** Aim by looking, sneak to fire. The flight itself belongs to the client, both sides know the same curve. */
	private static final class Cannonball extends Run {
		private static final int AIM = 180;
		private final Map<UUID, Vec3> targets = new HashMap<>();
		private final Map<UUID, Integer> fired = new HashMap<>();
		private final Set<UUID> landed = new HashSet<>();

		@Override
		protected void join(ServerPlayer p) {
			if (fired.containsKey(p.getUUID())) return;
			BlockPos to = spot(p, 14, 21);
			if (to == null) to = p.blockPosition().offset(12, 0, 12);
			targets.put(p.getUUID(), center(to));
			attribute(p, Attributes.MOVEMENT_SPEED, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			attribute(p, Attributes.JUMP_STRENGTH, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			sound(p, named("block.anvil.place"), 0.7F, 0.6F);
			match.markDirty();
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			Vec3 to = targets.get(viewer.getUUID());
			if (to != null) tag.put("target", at(to));
			tag.putBoolean("fired", fired.containsKey(viewer.getUUID()));
			tag.putInt("aim", AIM);
		}

		@Override
		protected void tick(ServerPlayer p) {
			Integer since = fired.get(p.getUUID());
			if (since == null) {
				if (targets.containsKey(p.getUUID()) && (sneaked(p) && time > 15 || time >= AIM)) fire(p);
				return;
			}
			if (landed.contains(p.getUUID())) return;
			int flown = time - since;
			if (flown % 2 == 0) particles(p.level(), ParticleTypes.CAMPFIRE_COSY_SMOKE, p.position(), 2, 0.1, 0.01);
			if (flown < 6 || !p.onGround() && !p.isInWater()) return;
			landed.add(p.getUUID());
			double off = p.position().subtract(targets.get(p.getUUID())).horizontalDistance();
			say(p, off < 2 ? "bull" : "off", String.format(Locale.ROOT, "%.1f", off));
			farParticles(p.level(), ParticleTypes.EXPLOSION, p.position(), 3, 0.7, 0);
			sound(p, SoundEvents.MACE_SMASH_GROUND, 1.2F, 0.9F);
			if (off < 9) {
				if (off < 4) showAll("confetti", at(p.position()));
				win(p, off < 2 ? 3 : off < 4 ? 2 : 1);
			} else failed(p);
			if (landed.size() >= players().size()) length = Math.min(length, time + 40);
		}

		private void fire(ServerPlayer p) {
			fired.put(p.getUUID(), time);
			forgetFrozen(p);
			softLanding(p, 200);
			launch(p, p.getLookAngle().scale(3.6));
			Vec3 mouth = p.getEyePosition().add(p.getLookAngle().scale(1.5));
			farParticles(p.level(), ParticleTypes.EXPLOSION_EMITTER, mouth, 1, 0, 0);
			farParticles(p.level(), ParticleTypes.CAMPFIRE_COSY_SMOKE, mouth, 30, 0.6, 0.08);
			p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2, 1.3F);
			match.markDirty();
		}

		private void forgetFrozen(ServerPlayer p) {
			attribute(p, Attributes.MOVEMENT_SPEED, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			attribute(p, Attributes.JUMP_STRENGTH, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_FALL) ? 0 : amount * 0.5F;
		}

		@Override
		protected void stop() {
			each(p -> softLanding(p, 200));
		}
	}

	// ------------------------------------------------------------------ whack a mole

	/** They come up, they look around, they go down again. One of them is not a mole. */
	private static final class WhackAMole extends Run {
		static final int UP = 38;
		private record Mole(int id, ServerLevel level, Vec3 at, int kind, int born) {
		}

		private final List<Mole> moles = new ArrayList<>();
		private int ids;

		@Override
		protected void tick() {
			moles.removeIf(m -> time > m.born + UP);
			if (left() < UP || !every(Math.max(7, 15 - time / 90))) return;
			each(p -> {
				BlockPos pos = spot(p, 2, 4.5);
				if (pos == null || moles.stream().anyMatch(m -> m.at.distanceTo(center(pos)) < 1.4)) return;
				int roll = random.nextInt(10);
				Mole mole = new Mole(++ids, p.level(), center(pos), roll == 0 ? 2 : roll < 3 ? 1 : 0, time);
				moles.add(mole);
				CompoundTag tag = at(mole.at);
				tag.putInt("mole", mole.id);
				tag.putInt("kind", mole.kind);
				tag.putInt("ticks", UP);
				showAll("mole", tag);
				particles(mole.level, dust(mole.level.getBlockState(pos.below())), mole.at, 12, 0.3, 0.1);
				sound(mole.level, mole.at, named(mole.kind == 1 ? "entity.creeper.hurt" : "entity.rabbit.ambient"), 1, 1.3F);
			});
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (!swung(p)) return;
			Mole best = null;
			double most = 0.86;
			for (Mole m : moles) {
				Vec3 to = m.at.add(0, 0.5, 0).subtract(p.getEyePosition());
				if (m.level != p.level() || to.length() > 5.5 || time < m.born + 3) continue;
				double aim = to.normalize().dot(p.getLookAngle());
				if (aim > most) {
					most = aim;
					best = m;
				}
			}
			if (best == null) return;
			moles.remove(best);
			CompoundTag tag = new CompoundTag();
			tag.putInt("mole", best.id);
			showAll("whacked", tag);
			if (best.kind == 1) {
				farParticles(best.level, ParticleTypes.EXPLOSION, best.at.add(0, 0.5, 0), 3, 0.4, 0);
				sound(best.level, best.at, SoundEvents.GENERIC_EXPLODE.value(), 1, 1.4F);
				say(p, "creeper");
				number(p, Math.max(0, number(p) - 2));
				punish(p, 2, 0.5);
			} else {
				count(p, best.kind == 2 ? 3 : 1);
				particles(best.level, ParticleTypes.CRIT, best.at.add(0, 0.7, 0), 16, 0.3, 0.3);
				sound(best.level, best.at, SoundEvents.PLAYER_ATTACK_STRONG, 1, 1.2F);
				sound(best.level, best.at, best.kind == 2 ? SoundEvents.PLAYER_LEVELUP : named("entity.rabbit.hurt"), 1, 1.2F);
				if (best.kind == 2) showAll("confetti", at(best.at));
			}
			gauge(p, Math.min(18, number(p)), 18);
		}

		@Override
		protected void stop() {
			each(p -> {
				say(p, "result", number(p));
				if (number(p) >= 5) reward(p, number(p) >= 18 ? 3 : number(p) >= 11 ? 2 : 1);
				else failed(p);
			});
		}
	}

	// ------------------------------------------------------------------ talent show

	/** Three judges who have seen everything. New tricks count, repeating the old ones bores them. */
	private static final class TalentShow extends Run {
		private static final int VERDICT = 90;

		private static final class Act {
			final Map<String, Integer> tricks = new HashMap<>();
			float yaw;
			double turned;
			boolean air;
			double points;
			int still;
			int crouches;
			int crouchedAt;
			int sprinted;
			String held = "";
		}

		private final Map<UUID, Act> acts = new HashMap<>();
		private final List<Mob> judges = new ArrayList<>();
		private boolean over;

		@Override
		protected void start() {
			ServerPlayer p = players().getFirst();
			Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot()), side = new Vec3(-ahead.z, 0, ahead.x);
			for (int i = -1; i <= 1; i++) {
				Vec3 want = p.position().add(ahead.scale(7)).add(side.scale(i * 1.8));
				BlockPos pos = ground(p.level(), (int) Math.floor(want.x), (int) Math.floor(want.z), p.getBlockY(), 5, 7);
				int who = i + 1;
				Mob judge = spawn(EntityTypes.VILLAGER, p.level(), pos == null ? want : new Vec3(want.x, pos.getY(), want.z), m -> {
					m.setNoAi(true);
					m.setPermanentlyInvulnerable(true);
					m.setCustomName(Component.translatable("event.lockout.talent_show.judge" + who));
					m.setCustomNameVisible(true);
				});
				if (judge == null) continue;
				judge.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, p.getEyePosition());
				judge.setYBodyRot(judge.getYRot());
				judges.add(judge);
			}
			data.putIntArray("judges", judges.stream().mapToInt(Entity::getId).toArray());
			match.markDirty();
			each(o -> sound(o, SoundEvents.NOTE_BLOCK_BELL.value(), 1, 1));
		}

		@Override
		protected void tick() {
			if (left() == VERDICT && !over) {
				over = true;
				match.markDirty();
				each(p -> {
					int[] marks = marks(p);
					int sum = marks[0] + marks[1] + marks[2];
					sound(p, named(sum >= 15 ? "ui.toast.challenge_complete" : "entity.villager.no"), 1, 1);
					say(p, sum >= 24 ? "star" : sum >= 15 ? "good" : sum >= 8 ? "ok" : "boo", sum);
					if (sum >= 8) {
						reward(p, sum >= 24 ? 3 : sum >= 15 ? 2 : 1);
						showAll("confetti", at(p.position()));
					} else {
						particles(p.level(), new ItemParticleOption(ParticleTypes.ITEM, Items.BEETROOT), p.getEyePosition(), 50, 0.3, 0.15);
						sound(p, named("block.honey_block.place"), 1, 0.7F);
					}
				});
			}
		}

		private int[] marks(ServerPlayer p) {
			double points = acts.containsKey(p.getUUID()) ? acts.get(p.getUUID()).points : 0;
			// They never agree with each other.
			return new int[] {(int) Math.clamp(points / 2.6, 1, 10), (int) Math.clamp(points / 3.4 - 1, 1, 10), (int) Math.clamp(points / 2.3 + 1, 1, 10)};
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			if (over) tag.putIntArray("marks", marks(viewer));
		}

		private void trick(ServerPlayer p, Act act, String name, double worth) {
			int before = act.tricks.merge(name, 1, Integer::sum) - 1;
			double points = worth / (1 + before * before);
			act.points += points;
			gauge(p, (int) Math.min(26, act.points), 26);
			if (points < 0.8) return;
			say(p, name);
			sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 0.8F + (float) act.points * 0.04F);
			for (Mob judge : judges) if (random.nextInt(2) == 0) particles(p.level(), before == 0 ? ParticleTypes.HEART : ParticleTypes.HAPPY_VILLAGER, judge.position().add(0, 2.4, 0), 2, 0.2, 0);
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (over) return;
			Act act = acts.computeIfAbsent(p.getUUID(), k -> new Act());
			double turn = net.minecraft.util.Mth.wrapDegrees(p.getYRot() - act.yaw);
			act.yaw = p.getYRot();
			act.turned = Math.abs(turn) < 1.5 ? act.turned * 0.9 : act.turned + turn;
			if (Math.abs(act.turned) > 350) {
				trick(p, act, p.onGround() ? "spin" : "air_spin", p.onGround() ? 4 : 6);
				act.turned = 0;
			}
			if (act.air && p.onGround()) trick(p, act, "jump", 2);
			act.air = !p.onGround();
			if (sneaked(p)) {
				act.crouches = time - act.crouchedAt < 14 ? act.crouches + 1 : 1;
				act.crouchedAt = time;
				if (act.crouches == 5) trick(p, act, "dance", 5);
			}
			if (swung(p)) trick(p, act, "wave", 2);
			if (p.getXRot() < -80) trick(p, act, "sky", act.tricks.containsKey("sky") ? 0 : 3);
			if (p.getXRot() > 80) trick(p, act, "bow", act.tricks.containsKey("bow") ? 0 : 3);
			act.sprinted = p.isSprinting() ? act.sprinted + 1 : 0;
			if (act.sprinted == 30) trick(p, act, "run", 3);
			act.still = p.getKnownMovement().lengthSqr() < 0.0001 && Math.abs(turn) < 0.1 ? act.still + 1 : 0;
			if (act.still == 50) trick(p, act, "pose", 4);
			String held = p.getMainHandItem().isEmpty() ? "" : p.getMainHandItem().getItem().toString();
			if (!held.equals(act.held) && !held.isEmpty() && time > 5) trick(p, act, "prop", 3);
			act.held = held;
		}

		@Override
		protected void eat(ServerPlayer player, ItemStack food) {
			if (!over && acts.containsKey(player.getUUID())) trick(player, acts.get(player.getUUID()), "eat", 5);
		}
	}

	// ------------------------------------------------------------------ tax inspector

	/** Wants a fifth of one stack. Whoever pays gets a refund that is worth more, as every honest taxpayer knows. */
	private static final class TaxInspector extends Run {
		private record Bill(ItemStack what, int count) {
		}

		private final Map<UUID, Bill> bills = new HashMap<>();
		private final Set<UUID> paid = new HashSet<>();
		private Mob inspector;

		/** Slot of the biggest ordinary stack, -1 when there is nothing to get. */
		static int taxable(ServerPlayer p) {
			int best = -1;
			for (int i = 0; i < 36; i++) {
				ItemStack stack = p.getInventory().getItem(i);
				if (stack.getMaxStackSize() == 1 || stack.getCount() < 5) continue;
				if (best < 0 || stack.getCount() > p.getInventory().getItem(best).getCount()) best = i;
			}
			return best;
		}

		@Override
		protected void start() {
			ServerPlayer p = players().getFirst();
			BlockPos pos = spot(p, 5, 8);
			inspector = spawn(EntityTypes.VILLAGER, p.level(), pos == null ? p.position() : center(pos), m -> {
				m.removeAllGoals(g -> true);
				m.setPermanentlyInvulnerable(true);
				m.setCustomName(Component.translatable("event.lockout.tax_inspector.name"));
				m.setCustomNameVisible(true);
				m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WRITABLE_BOOK));
			});
			for (ServerPlayer o : players()) bill(o);
			match.markDirty();
			each(o -> sound(o, SoundEvents.VILLAGER_YES, 1, 0.7F));
		}

		private void bill(ServerPlayer p) {
			int slot = taxable(p);
			if (slot < 0) return;
			ItemStack stack = p.getInventory().getItem(slot);
			bills.put(p.getUUID(), new Bill(stack.copyWithCount(1), Math.max(1, stack.getCount() / 5)));
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			Bill bill = bills.get(viewer.getUUID());
			if (bill == null) return;
			tag.putString("item", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(bill.what.getItem()).toString());
			tag.putInt("count", bill.count);
			tag.putBoolean("paid", paid.contains(viewer.getUUID()));
		}

		private boolean take(ServerPlayer p, Bill bill, int count) {
			int there = 0;
			for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).is(bill.what.getItem())) there += p.getInventory().getItem(i).getCount();
			if (there < count) return false;
			for (int i = 0; i < 36 && count > 0; i++) {
				ItemStack stack = p.getInventory().getItem(i);
				if (!stack.is(bill.what.getItem())) continue;
				int now = Math.min(count, stack.getCount());
				stack.shrink(now);
				count -= now;
			}
			return true;
		}

		@Override
		protected void tick() {
			if (inspector == null || !every(6)) return;
			ServerPlayer next = players().stream().filter(p -> p.level() == inspector.level() && bills.containsKey(p.getUUID()) && !paid.contains(p.getUUID())).min(Comparator.comparingDouble(p -> p.distanceToSqr(inspector))).orElse(null);
			if (next == null) return;
			inspector.getLookControl().setLookAt(next);
			if (inspector.distanceTo(next) > 2.6) inspector.getNavigation().moveTo(next, 1.0);
			else inspector.getNavigation().stop();
			// He knows a shortcut.
			if (inspector.distanceTo(next) > 22) {
				BlockPos pos = spot(next, 3, 6);
				if (pos != null) inspector.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
			}
			if (every(120)) sound(inspector, SoundEvents.VILLAGER_AMBIENT, 1, 0.7F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			Bill bill = bills.get(p.getUUID());
			if (bill == null || inspector == null || paid.contains(p.getUUID()) || !sneaked(p) || p.level() != inspector.level() || p.distanceTo(inspector) > 4.5) return;
			if (!take(p, bill, bill.count)) {
				say(p, "missing");
				sound(p, SoundEvents.VILLAGER_NO, 1, 0.7F);
				return;
			}
			paid.add(p.getUUID());
			match.markDirty();
			say(p, "paid");
			sound(p, SoundEvents.ANVIL_LAND, 0.4F, 1.6F);
			sound(p, SoundEvents.BOOK_PAGE_TURN, 1, 1);
			win(p, 2);
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : players()) {
				Bill bill = bills.get(p.getUUID());
				if (bill == null || paid.contains(p.getUUID())) continue;
				int fine = bill.count * 2;
				while (fine > 0 && !take(p, bill, fine)) fine--;
				say(p, "fine", fine);
				sound(p, SoundEvents.VILLAGER_NO, 1, 0.6F);
				failed(p);
			}
		}
	}

	// ------------------------------------------------------------------ advertising

	/** Three spots. Whoever watches one to the end gets a free sample. */
	private static final class AdBreak extends Run {
		private static final int SKIP = 100;
		private static final int LONG = 190;
		private static final List<String> SAMPLES = List.of("golden_carrot 3", "slime_ball 4", "cooked_beef 6", "torch 24", "ender_pearl 1", "bread 8", "iron_ingot 4", "honey_bottle 2");

		private static final class Watcher {
			final List<Integer> spots = new ArrayList<>();
			int since;
			int seen;
		}

		private final Map<UUID, Watcher> watchers = new HashMap<>();

		@Override
		protected void join(ServerPlayer p) {
			if (watchers.containsKey(p.getUUID())) return;
			Watcher w = new Watcher();
			List<Integer> all = new ArrayList<>(java.util.stream.IntStream.range(0, SAMPLES.size()).boxed().toList());
			while (w.spots.size() < 3) w.spots.add(all.remove(random.nextInt(all.size())));
			watchers.put(p.getUUID(), w);
			next(p, w);
		}

		private void next(ServerPlayer p, Watcher w) {
			w.since = time;
			CompoundTag tag = new CompoundTag();
			tag.putInt("spot", w.spots.isEmpty() ? -1 : w.spots.getFirst());
			tag.putInt("number", w.seen + 1);
			tag.putInt("skip", SKIP);
			tag.putInt("ticks", LONG);
			show(p, "ad", tag);
			if (w.spots.isEmpty()) {
				if (watchers.values().stream().allMatch(o -> o.spots.isEmpty())) endNow();
			} else sound(p, SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), 1, 1 + w.seen * 0.2F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			Watcher w = watchers.get(p.getUUID());
			if (w == null || w.spots.isEmpty()) return;
			int age = time - w.since;
			boolean skip = sneaked(p) && age >= SKIP;
			if (!skip && age < LONG) return;
			int spot = w.spots.removeFirst();
			w.seen++;
			if (!skip) {
				Gifts.hand(p, Gifts.parse(SAMPLES.get(spot)));
				say(p, "sample");
				sound(p, SoundEvents.ITEM_PICKUP, 1, 1);
			}
			next(p, w);
		}
	}

	// ------------------------------------------------------------------ lag

	/** Pretends to be a bad connection: a short freeze and a jump back to where you were. */
	private static final class Lag extends Run {
		private static final int STILL = 12;
		private final Map<UUID, ArrayDeque<Vec3>> past = new HashMap<>();
		private int hiccup = 70;

		@Override
		protected void tick(ServerPlayer p) {
			ArrayDeque<Vec3> way = past.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
			// Only solid ground is remembered, nobody is thrown back into lava or off a cliff.
			if (p.onGround() && standable(p.level(), p.blockPosition())) way.addLast(p.position());
			if (way.size() > 26) way.removeFirst();
			if (time != hiccup || way.isEmpty()) return;
			CompoundTag tag = new CompoundTag();
			tag.putInt("ticks", STILL + 14);
			show(p, "lag", tag);
		}

		@Override
		protected void tick() {
			if (time == hiccup + STILL + 1) {
				hiccup = time + 60 + random.nextInt(80);
				if (hiccup > length - 40) hiccup = Integer.MAX_VALUE - 100;
				return;
			}
			if (time == hiccup + STILL) each(p -> {
				ArrayDeque<Vec3> way = past.get(p.getUUID());
				if (way == null || way.isEmpty() || way.getFirst().distanceTo(p.position()) > 16 || p.isPassenger()) return;
				Vec3 back = way.getFirst();
				way.clear();
				p.teleportTo(back.x, back.y, back.z);
				p.fallDistance = 0;
			});
			if (time > 0 && time % 170 == 0) {
				int who = random.nextInt(4);
				match.online().forEach(p -> p.sendSystemMessage(Component.translatable(random.nextBoolean() ? "multiplayer.player.joined" : "multiplayer.player.left", Component.translatable("event.lockout.lag.name" + who)).withColor(0xFFFF55)));
			}
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return amount * 0.6F;
		}
	}
}
