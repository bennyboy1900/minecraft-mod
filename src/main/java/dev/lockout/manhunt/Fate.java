package dev.lockout.manhunt;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The hand from above: whatever people throw into a show of bots. */
final class Fate {
	/** Everything on the wheel of events. */
	static final List<String> EVENTS = List.of("meteors", "storm", "anvils", "tnt", "crates", "undead", "heal", "rage", "moon", "giants", "swap", "bounty", "truce", "sudden");
	private static final Identifier BIG = Lockout.id("show_giant"), LIGHT = Lockout.id("show_moon"), TOUGH = Lockout.id("show_tough");

	private final ShowMode show;
	/** Whom somebody holds between two fingers. */
	private final Map<UUID, Star> held = new HashMap<>();
	private final Map<UUID, Vec3> carried = new HashMap<>();
	/** Crates on their way down. */
	private final List<FallingBlockEntity> crates = new ArrayList<>();
	private final List<Mob> guests = new ArrayList<>();
	private int meteors, storm, anvils, tnt, moon, truce;
	Star wanted;
	private int age;

	Fate(ShowMode show) {
		this.show = show;
	}

	boolean holds(Star s) {
		return held.containsValue(s);
	}

	boolean truce() {
		return truce > 0;
	}

	/** The nearest of the mobs somebody has let loose. */
	Mob guest(ServerLevel level, Vec3 at, double far) {
		Mob best = null;
		for (Mob m : guests) {
			double d = m.position().distanceTo(at);
			if (d >= far || m.level() != level || !m.isAlive()) continue;
			far = d;
			best = m;
		}
		return best;
	}

	void let(ServerPlayer p) {
		held.remove(p.getUUID());
		carried.remove(p.getUUID());
	}

	void clear() {
		held.clear();
		for (FallingBlockEntity f : crates) f.discard();
		for (Mob m : guests) m.discard();
		crates.clear();
		guests.clear();
	}

	private int flatZ() {
		return show instanceof War w && w.field() != null && w.field().flat ? w.field().mid.getZ() : Integer.MIN_VALUE;
	}

	// ------------------------------------------------------------------ where somebody points

	private Star pointed(ServerPlayer p) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		double least = 170;
		if (flatZ() == Integer.MIN_VALUE) {
			var hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(170)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			least = hit.getLocation().distanceTo(eye) + 1;
		}
		Star best = null;
		for (Star s : show.stars()) {
			LivingEntity b = s.body();
			if (b == null || b.level() != p.level()) continue;
			double far = b.getEyePosition().distanceTo(eye);
			if (far > least + 1) continue;
			// Further away it gets harder to hit somebody, so the box grows.
			var at = b.getBoundingBox().inflate(0.15 + far * 0.012).clip(eye, eye.add(look.scale(170)));
			if (at.isEmpty() || at.get().distanceTo(eye) > least) continue;
			least = at.get().distanceTo(eye);
			best = s;
		}
		return best;
	}

	private Vec3 aim(ServerPlayer p) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		if (flatZ() != Integer.MIN_VALUE) {
			double z = flatZ() + 0.5, t = Math.abs(look.z) < 1e-3 ? 12 : (z - eye.z) / look.z;
			if (t < 0 || t > 300) t = 12;
			return new Vec3(eye.x + look.x * t, eye.y + look.y * t, z);
		}
		var hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(170)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? eye.add(look.scale(24)) : hit.getLocation().subtract(look.scale(0.4));
	}

	/** Somebody has pressed the button with one of the tools in his hand. */
	void use(ServerPlayer p, String tool, int value) {
		int colon = tool.indexOf(':');
		String what = colon < 0 ? tool : tool.substring(0, colon), rest = colon < 0 ? "" : tool.substring(colon + 1);
		ServerLevel level = p.level();
		Star star = pointed(p);
		if (star != null && !List.of("hand", "bless", "curse", "event", "bolt", "tnt", "anvil", "meteor", "drop").contains(what)) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("id", star.id());
			show.match().effect(p, "show_open", tag);
			return;
		}
		Vec3 at = star == null ? aim(p) : star.at();
		switch (what) {
			case "chest" -> {
				CompoundTag tag = new CompoundTag();
				tag.putInt("id", -1);
				show.match().effect(p, "show_open", tag);
			}
			case "drop" -> {
				Identifier id = Identifier.tryParse(rest);
				if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return;
				ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
				if (stack.isEmpty()) return;
				stack.setCount(Math.clamp(value, 1, stack.getMaxStackSize()));
				if (star != null) {
					// Straight into his pockets.
					star.give(stack);
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y + 1, at.z, 10, 0.3, 0.5, 0.3, 0);
					sound(level, at, SoundEvents.ITEM_PICKUP, 1, 1.2F);
					return;
				}
				ItemEntity item = new ItemEntity(level, at.x, at.y + 0.3, at.z, stack, 0, 0.1, 0);
				item.setPickUpDelay(10);
				item.setGlowingTag(true);
				level.addFreshEntity(item);
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y + 0.5, at.z, 10, 0.3, 0.3, 0.3, 0);
				sound(level, at, SoundEvents.ITEM_PICKUP, 1, 0.7F);
			}
			case "crate" -> {
				crate(level, at);
				show.news("chest", "lockout.show.news.crate");
			}
			case "bolt" -> bolt(level, at);
			case "tnt" -> tnt(level, at.add(0, 6, 0), 50);
			case "anvil" -> anvil(level, at.add(0, 14, 0));
			case "meteor" -> meteor(level, at);
			case "mob" -> mob(level, at, rest);
			case "hand" -> hand(p, star);
			case "bless", "curse" -> {
				if (star == null) return;
				if (what.equals("bless")) bless(star);
				else curse(star);
			}
			case "event" -> event(p, rest);
			default -> {
			}
		}
	}

	private void sound(ServerLevel level, Vec3 at, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	private void bless(Star s) {
		LivingEntity b = s.body();
		if (b == null) return;
		b.setHealth(b.getMaxHealth());
		b.clearFire();
		b.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 30, 0));
		b.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 60, 1));
		((ServerLevel) b.level()).sendParticles(ParticleTypes.HEART, b.getX(), b.getY() + 1.6, b.getZ(), 12, 0.4, 0.5, 0.4, 0);
		sound((ServerLevel) b.level(), b.position(), SoundEvents.PLAYER_LEVELUP, 1, 1.4F);
		show.news("golden_apple", "lockout.show.news.bless", show.colored(s));
	}

	private void curse(Star s) {
		LivingEntity b = s.body();
		if (b == null) return;
		b.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20 * 20, 1));
		b.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20 * 20, 0));
		b.addEffect(new MobEffectInstance(MobEffects.POISON, 20 * 12, 0));
		((ServerLevel) b.level()).sendParticles(ParticleTypes.WITCH, b.getX(), b.getY() + 1.2, b.getZ(), 24, 0.4, 0.6, 0.4, 0);
		sound((ServerLevel) b.level(), b.position(), SoundEvents.WITCH_CELEBRATE, 1, 0.8F);
		show.news("spider_eye", "lockout.show.news.curse", show.colored(s));
	}

	/** Takes somebody, and lets go of him with everything the mouse gives him on the way. */
	private void hand(ServerPlayer p, Star star) {
		Star has = held.remove(p.getUUID());
		if (has != null) {
			Vec3 before = carried.remove(p.getUUID());
			LivingEntity b = has.body();
			if (b == null) return;
			b.setNoGravity(false);
			Vec3 throwing = before == null ? Vec3.ZERO : b.position().subtract(before).scale(0.5);
			if (throwing.length() > 2.2) throwing = throwing.normalize().scale(2.2);
			b.setDeltaMovement(flatZ() == Integer.MIN_VALUE ? throwing : throwing.multiply(1, 1, 0));
			b.resetFallDistance();
			b.needsSync = true;
			sound(p.level(), b.position(), SoundEvents.BREEZE_JUMP, 1, 1);
			return;
		}
		if (star == null || holds(star)) return;
		held.put(p.getUUID(), star);
		sound(p.level(), star.at(), SoundEvents.ITEM_PICKUP, 1, 0.5F);
	}

	private void carry() {
		held.entrySet().removeIf(e -> {
			ServerPlayer p = show.match().server.getPlayerList().getPlayer(e.getKey());
			LivingEntity b = e.getValue().body();
			if (p == null || b == null || !b.isAlive() || b.level() != p.level()) {
				if (b != null) b.setNoGravity(false);
				carried.remove(e.getKey());
				return true;
			}
			Vec3 eye = p.getEyePosition(), to = flatZ() != Integer.MIN_VALUE ? aim(p).add(0, -1, 0) : eye.add(p.getLookAngle().scale(7)).add(0, -1, 0);
			carried.put(e.getKey(), b.position());
			b.setNoGravity(true);
			b.setDeltaMovement(to.subtract(b.position()).scale(0.45));
			b.resetFallDistance();
			b.needsSync = true;
			if (age % 4 == 0) p.level().sendParticles(ParticleTypes.END_ROD, b.getX(), b.getY() + 2.2, b.getZ(), 1, 0.1, 0.1, 0.1, 0);
			return false;
		});
	}

	// ------------------------------------------------------------------ things that fall

	private void bolt(ServerLevel level, Vec3 at) {
		var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
		if (bolt == null) return;
		bolt.snapTo(at.x, at.y, at.z);
		level.addFreshEntity(bolt);
	}

	private void tnt(ServerLevel level, Vec3 at, int fuse) {
		PrimedTnt tnt = new PrimedTnt(level, at.x, at.y, at.z, null);
		tnt.setDeltaMovement(0, 0, 0);
		tnt.setFuse(fuse);
		level.addFreshEntity(tnt);
		sound(level, at, SoundEvents.TNT_PRIMED, 1, 1);
	}

	private Vec3 free(ServerLevel level, Vec3 at) {
		for (int i = 0; i < 24; i++) if (level.getBlockState(BlockPos.containing(at.add(0, -i, 0))).isAir()) return at.add(0, -i, 0);
		return at;
	}

	private void anvil(ServerLevel level, Vec3 at) {
		BlockPos p = BlockPos.containing(free(level, at));
		FallingBlockEntity f = FallingBlockEntity.fall(level, p, Blocks.ANVIL.defaultBlockState());
		f.setHurtsEntities(2, 40);
		f.disableDrop();
	}

	private void meteor(ServerLevel level, Vec3 at) {
		boolean flat = flatZ() != Integer.MIN_VALUE;
		double x = flat ? show.random.nextDouble() * 24 - 12 : show.random.nextDouble() * 40 - 20;
		Vec3 from = new Vec3(at.x + x, Math.min(level.getMaxY() - 3, at.y + 42), flat ? at.z : at.z + show.random.nextDouble() * 40 - 20);
		Vec3 way = at.subtract(from).normalize();
		LargeFireball ball = new LargeFireball(EntityTypes.FIREBALL, level);
		ball.snapTo(from.x, from.y, from.z);
		ball.setDeltaMovement(way.scale(1.4));
		ball.accelerationPower = 0.12;
		level.addFreshEntity(ball);
		sound(level, at, SoundEvents.FIRECHARGE_USE, 2, 0.6F);
	}

	private void crate(ServerLevel level, Vec3 at) {
		Vec3 from = new Vec3(at.x, Math.min(level.getMaxY() - 3, at.y + 26), at.z);
		FallingBlockEntity f = FallingBlockEntity.fall(level, BlockPos.containing(free(level, from)), Blocks.BARREL.defaultBlockState());
		f.disableDrop();
		f.time = 1;
		crates.add(f);
		sound(level, at, SoundEvents.BELL_BLOCK, 1.5F, 0.8F);
	}

	private void crates() {
		crates.removeIf(f -> {
			ServerLevel level = (ServerLevel) f.level();
			if (f.isAlive()) {
				// Slowly, there is a parachute on it. At least it smokes like one.
				if (f.getDeltaMovement().y < -0.28) f.setDeltaMovement(f.getDeltaMovement().x, -0.28, f.getDeltaMovement().z);
				f.needsSync = true;
				level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, f.getX(), f.getY() + 1, f.getZ(), 0, 0, 0.1, 0, 0.6);
				return false;
			}
			BlockPos p = f.blockPosition();
			for (BlockPos q : BlockPos.betweenClosed(p.offset(0, -1, 0), p.offset(0, 1, 0))) if (level.getBlockEntity(q) instanceof Container c && level.getBlockState(q).is(Blocks.BARREL)) {
				Field.fill(c, show.random, show.random.nextInt(4) == 0 ? 2 : 1);
				show.bait(q.immutable());
				level.sendParticles(ParticleTypes.EXPLOSION, q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5, 2, 0.3, 0.2, 0.3, 0);
				break;
			}
			return true;
		});
	}

	private void mob(ServerLevel level, Vec3 at, String id) {
		Identifier key = Identifier.tryParse(id);
		if (key == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(key) || guests.size() > 150) return;
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(key);
		Entity e = type.create(level, EntitySpawnReason.EVENT);
		if (!(e instanceof Mob m)) {
			if (e != null) e.discard();
			return;
		}
		m.snapTo(at.x, at.y + 0.1, at.z, show.random.nextFloat() * 360, 0);
		m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), EntitySpawnReason.EVENT, null);
		m.setPersistenceRequired();
		level.addFreshEntity(m);
		level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.8, at.z, 16, 0.4, 0.6, 0.4, 0.02);
		guests.add(m);
	}

	// ------------------------------------------------------------------ the wheel

	private List<Star> alive() {
		return show.stars().stream().filter(s -> !s.out() && s.body() != null).map(s -> (Star) s).toList();
	}

	private Star any(List<Star> all) {
		return all.get(show.random.nextInt(all.size()));
	}

	/** Somewhere near somebody. */
	private Vec3 spot(int far) {
		List<Star> all = alive();
		if (all.isEmpty()) return null;
		Vec3 p = any(all).at();
		return p.add(show.random.nextInt(far * 2 + 1) - far, 0, flatZ() == Integer.MIN_VALUE ? show.random.nextInt(far * 2 + 1) - far : 0);
	}

	private ServerLevel where(Star s) {
		return s.world();
	}

	void event(ServerPlayer p, String id) {
		if (!EVENTS.contains(id) || alive().isEmpty()) return;
		int many = show.stars().size();
		switch (id) {
			case "meteors" -> meteors = 20 * 12;
			case "storm" -> storm = 20 * 10;
			case "anvils" -> anvils = 20 * 8;
			case "tnt" -> tnt = 20 * 8;
			case "crates" -> {
				for (int i = 0; i < Math.clamp(many / 12, 3, 14); i++) {
					Star s = any(alive());
					Vec3 at = spot(14);
					crate(where(s), top(where(s), at));
				}
			}
			case "undead" -> {
				List<String> kinds = List.of("zombie", "skeleton", "zombie", "husk", "creeper", "wither_skeleton");
				for (int i = 0; i < Math.clamp(many / 3, 8, 40); i++) {
					Star s = any(alive());
					Vec3 at = s.at().add(show.random.nextInt(13) - 6, 0, flatZ() == Integer.MIN_VALUE ? show.random.nextInt(13) - 6 : 0);
					mob(where(s), top(where(s), at), kinds.get(show.random.nextInt(kinds.size())));
				}
			}
			case "heal" -> each(b -> {
				b.setHealth(b.getMaxHealth());
				((ServerLevel) b.level()).sendParticles(ParticleTypes.HEART, b.getX(), b.getY() + 1.6, b.getZ(), 4, 0.3, 0.3, 0.3, 0);
			});
			case "rage" -> each(b -> {
				b.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 30, 1));
				b.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 30, 1));
			});
			case "moon" -> {
				moon = 20 * 30;
				each(b -> set(b, Attributes.GRAVITY, LIGHT, -0.72, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			}
			case "giants" -> {
				List<Star> all = new ArrayList<>(alive());
				java.util.Collections.shuffle(all, show.random);
				for (int team = 0; team < 2; team++) {
					int n = Math.max(1, many / 60);
					for (Star s : all) {
						if (s.team() != team || n-- <= 0) continue;
						LivingEntity b = s.body();
						set(b, Attributes.MAX_HEALTH, TOUGH, 2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
						// In an ant farm nobody can get any wider, only stronger.
						set(b, Attributes.SCALE, BIG, flatZ() == Integer.MIN_VALUE ? 1.2 : 0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
						b.setHealth(b.getMaxHealth());
						b.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 600, 1));
						show.news("iron_block", "lockout.show.news.giant", show.colored(s));
					}
				}
			}
			case "swap" -> {
				List<Star> red = alive().stream().filter(s -> s.team() == 0).toList(), blue = alive().stream().filter(s -> s.team() == 1).toList();
				for (int i = 0; i < Math.min(red.size(), blue.size()); i++) {
					LivingEntity a = red.get(i).body(), b = blue.get(i).body();
					if (a.level() != b.level()) continue;
					Vec3 at = a.position(), bt = b.position();
					a.teleportTo(bt.x, bt.y, bt.z);
					b.teleportTo(at.x, at.y, at.z);
				}
			}
			case "bounty" -> {
				Star best = null;
				for (Star s : alive()) if (best == null || s.kills() > best.kills()) best = s;
				if (wanted != null && wanted.body() != null) wanted.body().setGlowingTag(false);
				wanted = best;
				best.body().setGlowingTag(true);
				show.news("player_head", "lockout.show.news.bounty", show.colored(best));
			}
			case "truce" -> truce = 20 * 15;
			case "sudden" -> each(b -> b.setHealth(Math.min(b.getHealth(), 4)));
			default -> {
			}
		}
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		tag.putString("by", p == null ? "" : p.getGameProfile().name());
		show.match().effect("show_event", tag);
	}

	private void each(java.util.function.Consumer<LivingEntity> what) {
		for (Star s : alive()) what.accept(s.body());
	}

	private static void set(LivingEntity b, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, Identifier id, double value, AttributeModifier.Operation how) {
		var a = b.getAttribute(attribute);
		if (a == null) return;
		a.removeModifier(id);
		if (value != 0) a.addTransientModifier(new AttributeModifier(id, value, how));
	}

	/** The open ground above or below that. */
	private Vec3 top(ServerLevel level, Vec3 at) {
		if (at == null) return Vec3.ZERO;
		if (level.dimensionType().hasCeiling()) return at;
		return new Vec3(at.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z)), at.z);
	}

	/** Somebody with a price on his head has fallen. */
	void fallen(Star s, Star by) {
		if (s != wanted) return;
		wanted = null;
		if (by == null) return;
		by.give(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
		by.give(new ItemStack(Items.TOTEM_OF_UNDYING));
		show.news("enchanted_golden_apple", "lockout.show.news.bounty_paid", show.colored(by));
	}

	void tick() {
		if (show.paused()) return;
		age++;
		carry();
		crates();
		int crowd = Math.clamp(show.stars().size() / 40, 1, 5);
		if (meteors > 0 && meteors-- % Math.max(2, 14 / crowd) == 0) hit((level, at) -> meteor(level, at));
		if (storm > 0 && storm-- % Math.max(2, 12 / crowd) == 0) hit((level, at) -> bolt(level, top(level, at)));
		if (anvils > 0 && anvils-- % Math.max(1, 5 / crowd) == 0) hit((level, at) -> anvil(level, top(level, at).add(0, 16, 0)));
		if (tnt > 0 && tnt-- % Math.max(2, 10 / crowd) == 0) hit((level, at) -> tnt(level, top(level, at).add(0, 12, 0), 60));
		if (truce > 0) truce--;
		if (moon > 0 && --moon == 0) each(b -> set(b, Attributes.GRAVITY, LIGHT, 0, AttributeModifier.Operation.ADD_VALUE));
		if (age % 20 == 0 && !guests.isEmpty()) {
			guests.removeIf(m -> !m.isAlive() || m.isRemoved());
			List<Star> all = alive();
			for (Mob m : guests) {
				if (m.getTarget() != null && m.getTarget().isAlive()) continue;
				LivingEntity best = null;
				for (Star s : all) if (s.body().level() == m.level() && (best == null || s.body().distanceTo(m) < best.distanceTo(m))) best = s.body();
				if (best != null && best.distanceTo(m) < 40) m.setTarget(best);
			}
		}
	}

	private void hit(java.util.function.BiConsumer<ServerLevel, Vec3> what) {
		List<Star> all = alive();
		if (all.isEmpty()) return;
		Star s = any(all);
		Vec3 at = s.at().add(show.random.nextInt(9) - 4, 0, flatZ() == Integer.MIN_VALUE ? show.random.nextInt(9) - 4 : 0);
		what.accept(s.world(), at);
	}
}
