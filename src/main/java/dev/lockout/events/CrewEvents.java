package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** What only works with friends: shared bodies, shared keys, shared screens and stolen hearts. */
final class CrewEvents {
	private CrewEvents() {
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("multiplayer");
		g.add("two_in_one", "player_head", "bad", 6, 80, 1.2, "camera input push hotbar", s -> s.group() && s.sameLevel() && s.grounded(), TwoInOne::new);
		g.add("one_for_all", "command_block", "bad", 5, 45, 1.2, "input sneak swing", Scene::group, OneForAll::new);
		g.add("splitscreen", "glass_pane", "mixed", 5, 60, 1.2, "camera picture", Scene::group, Split::new);
		g.add("dont_look", "carved_pumpkin", "bad", 5, 50, 1.2, "input push", s -> s.group() && s.sameLevel(), DontLook::new);
		g.add("heart_theft", "heart_of_the_sea", "mixed", 4, 45, 1.2, "health swing", Scene::group, HeartTheft::new);
		g.add("who_is_who", "name_tag", "mixed", 4, 75, 1.2, "mobs", s -> s.group() && s.sameLevel(), WhoIsWho::new);
		return g.list;
	}

	/** The friend somebody looks at, if nothing stands between. */
	private static ServerPlayer seen(ServerPlayer p, List<ServerPlayer> all, double reach, double wide) {
		Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(reach));
		ServerPlayer best = null;
		double near = reach * reach;
		for (ServerPlayer o : all) {
			if (o == p || o.level() != p.level() || !o.isAlive() || o.isSpectator()) continue;
			AABB box = o.getBoundingBox().inflate(wide);
			double far = box.contains(eye) ? 0 : box.clip(eye, end).map(v -> v.distanceToSqr(eye)).orElse(Double.MAX_VALUE);
			if (far >= near || !p.hasLineOfSight(o)) continue;
			near = far;
			best = o;
		}
		return best;
	}

	// ------------------------------------------------------------------ two in one

	/** One has the legs, the other the eyes and the fist. After twenty seconds they change. */
	private static final class TwoInOne extends Run {
		private static final int TURN = 400;
		private final List<List<ServerPlayer>> groups = new ArrayList<>();
		private int round;

		@Override
		protected void start() {
			List<ServerPlayer> all = new ArrayList<>(players());
			Collections.shuffle(all, new Random(random.nextLong()));
			while (all.size() > 1) {
				int n = all.size() == 3 ? 3 : 2;
				groups.add(new ArrayList<>(all.subList(0, n)));
				all.subList(0, n).clear();
			}
			if (groups.isEmpty()) endNow();
			else together();
		}

		private ServerPlayer legs(List<ServerPlayer> g) {
			return g.get(round % g.size());
		}

		private ServerPlayer eyes(List<ServerPlayer> g) {
			return g.get((round + 1) % g.size());
		}

		private List<ServerPlayer> group(ServerPlayer p) {
			for (List<ServerPlayer> g : groups) if (g.contains(p)) return g;
			return null;
		}

		private void together() {
			for (List<ServerPlayer> g : groups) {
				ServerPlayer legs = legs(g);
				particles(legs.level(), ParticleTypes.POOF, legs.position().add(0, 1, 0), 30, 0.5, 0.08);
				sound(legs, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.1F);
				for (ServerPlayer p : g) {
					show(p, "released", new CompoundTag());
					if (p == legs) continue;
					p.stopRiding();
					particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 16, 0.3, 0.05);
					p.teleportTo((ServerLevel) legs.level(), legs.getX(), legs.getY(), legs.getZ(), Set.of(), legs.getYRot(), legs.getXRot(), true);
				}
			}
			match.markDirty();
		}

		@Override
		protected void tick() {
			boolean changed = false;
			for (List<ServerPlayer> g : groups) changed |= g.removeIf(p -> !p.isAlive() || p.hasDisconnected() || p.level() != g.getFirst().level());
			if (groups.removeIf(g -> {
				if (g.size() > 1) return false;
				g.forEach(this::free);
				return true;
			}) || changed) match.markDirty();
			if (groups.isEmpty()) {
				endNow();
				return;
			}
			if (time % TURN == 0 && left() > 60) {
				round++;
				together();
			}
			int rest = Math.min(left(), TURN - time % TURN) / 20;
			for (List<ServerPlayer> g : groups) {
				ServerPlayer legs = legs(g), eyes = eyes(g);
				for (ServerPlayer p : g) {
					if (p != legs) {
						p.resetFallDistance();
						// If the two are pulled apart by a portal or a wall they come together again.
						if (every(20) && p.distanceTo(legs) > 6) p.teleportTo(legs.getX(), legs.getY(), legs.getZ());
					}
					if (every(5)) p.sendOverlayMessage(Component.translatable("event.lockout.two_in_one." + (p == legs ? "legs" : p == eyes ? "eyes" : "rest"), p == legs ? eyes.getDisplayName() : legs.getDisplayName(), rest + 1).withColor(rest < 3 ? 0xFFB13D : 0xFFFFFF));
				}
				if (rest < 3 && every(20)) g.forEach(p -> sound(p, SoundEvents.UI_BUTTON_CLICK, 0.5F, 1.4F));
			}
		}

		private void free(ServerPlayer p) {
			show(p, "released", new CompoundTag());
			softLanding(p, 60);
			// Two people inside each other would only see the inside of a face.
			double angle = random.nextDouble() * Math.PI * 2;
			push(p, new Vec3(Math.cos(angle) * 0.45, 0.25, Math.sin(angle) * 0.45));
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			List<Integer> riders = new ArrayList<>();
			for (List<ServerPlayer> g : groups) for (ServerPlayer p : g) if (p != legs(g)) riders.add(p.getId());
			tag.putIntArray("riders", riders.stream().mapToInt(i -> i).toArray());
			List<ServerPlayer> g = group(viewer);
			if (g == null) return;
			tag.putInt("body", legs(g).getId());
			tag.putInt("role", viewer == legs(g) ? 0 : viewer == eyes(g) ? 1 : 2);
		}

		@Override
		protected void action(ServerPlayer player, String what, int value) {
			List<ServerPlayer> g = group(player);
			String[] parts = what.split(" ");
			if (g == null || eyes(g) != player || !what.startsWith("hands ") || parts.length != 3) return;
			try {
				CompoundTag tag = new CompoundTag();
				tag.putFloat("yaw", Math.clamp(Float.parseFloat(parts[1]), -1.0E6F, 1.0E6F));
				tag.putFloat("pitch", Math.clamp(Float.parseFloat(parts[2]), -90, 90));
				tag.putInt("keys", value & 0x180);
				show(legs(g), "drive", tag);
			} catch (NumberFormatException ignored) {
				// Not from our client.
			}
		}

		@Override
		protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
			List<ServerPlayer> g = group(p);
			return g != null && g.size() > 1 && legs(g) != p ? 0 : amount;
		}

		@Override
		protected double visibility(ServerPlayer p) {
			List<ServerPlayer> g = group(p);
			return g != null && legs(g) != p ? 0 : 1;
		}

		@Override
		protected void stop() {
			for (List<ServerPlayer> g : groups) g.forEach(p -> {
				free(p);
				particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 16, 0.4, 0.06);
			});
		}
	}

	// ------------------------------------------------------------------ one for all

	/** The clients tell which keys their own fingers hold. Everybody else gets them on top of their own. */
	private static final class OneForAll extends Run {
		private final Map<UUID, Integer> last = new HashMap<>();

		@Override
		protected void action(ServerPlayer p, String what, int value) {
			if (!what.equals("mime") || value < 0 || value > 7) return;
			int before = last.getOrDefault(p.getUUID(), 0);
			last.put(p.getUUID(), value);
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", p.getId());
			tag.putInt("keys", value);
			for (ServerPlayer o : players()) if (o != p) show(o, "mime", tag.copy());
			// Everybody hears whose fault it was.
			if ((value & ~before) != 0) for (ServerPlayer o : players()) if (o != p) o.sendOverlayMessage(Component.translatable("event.lockout.one_for_all." + ((value & ~before & 1) != 0 ? "jump" : (value & ~before & 2) != 0 ? "sneak" : "hit"), p.getDisplayName()));
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) show(p, "released", new CompoundTag());
		}
	}

	// ------------------------------------------------------------------ split screen

	/** Passes on the small pictures that everybody sends of the own screen. */
	static final class Split extends Run {
		/** Whoever sends more than this is no client of ours. */
		static final int MOST = 30000;
		private final Map<UUID, Integer> last = new HashMap<>();

		void picture(ServerPlayer from, byte[] image) {
			if (image.length > MOST || time - last.getOrDefault(from.getUUID(), -9) < 1) return;
			last.put(from.getUUID(), time);
			for (ServerPlayer p : players()) if (p != from) dev.lockout.net.ScreenPayload.send(p, from.getUUID(), image);
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			// Everybody has the same places on the screen, so that one can say: look at me, top left.
			List<ServerPlayer> all = new ArrayList<>(players());
			all.sort(java.util.Comparator.comparing(p -> p.getGameProfile().name()));
			net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
			for (ServerPlayer p : all) {
				CompoundTag one = new CompoundTag();
				one.putString("id", p.getUUID().toString());
				one.putString("name", p.getGameProfile().name());
				list.add(one);
			}
			tag.put("screens", list);
		}
	}

	// ------------------------------------------------------------------ statues

	/** Looks can freeze. Two who look at each other are both stuck, until the stone cracks. */
	private static final class DontLook extends Run {
		private static final int CRACKS = 120;
		private final Set<UUID> stone = new HashSet<>();
		private final Map<UUID, Integer> since = new HashMap<>(), safe = new HashMap<>();

		@Override
		protected void tick() {
			List<ServerPlayer> all = players().stream().filter(ServerPlayer::isAlive).toList();
			Map<UUID, ServerPlayer> watched = new HashMap<>();
			for (ServerPlayer p : all) {
				ServerPlayer o = seen(p, all, 64, 0.25);
				if (o != null && safe.getOrDefault(o.getUUID(), 0) < time && safe.getOrDefault(p.getUUID(), 0) < time) watched.put(o.getUUID(), p);
			}
			boolean changed = false;
			for (ServerPlayer p : all) {
				UUID id = p.getUUID();
				ServerPlayer by = watched.get(id);
				if (by != null && stone.add(id)) {
					changed = true;
					since.put(id, time);
					sound(p, named("block.stone.place"), 1.4F, 0.6F);
					sound(p, SoundEvents.ELDER_GUARDIAN_CURSE, 0.35F, 1.6F);
					particles(p.level(), dust(Blocks.STONE.defaultBlockState()), p.position().add(0, 1, 0), 40, 0.4, 0.05);
				} else if (by == null && stone.remove(id)) {
					changed = true;
					sound(p, named("block.stone.break"), 1.2F, 0.9F);
					particles(p.level(), dust(Blocks.STONE.defaultBlockState()), p.position().add(0, 1, 0), 30, 0.4, 0.1);
				}
				if (by == null) continue;
				p.sendOverlayMessage(Component.translatable("event.lockout.dont_look.by", by.getDisplayName()).withColor(0xC9CDD2));
				// Both are stone and nobody can look away: after a while it bursts and turns them around.
				if (stone.contains(by.getUUID()) && watched.get(by.getUUID()) == p) {
					int long_ = time - Math.max(since.getOrDefault(id, time), since.getOrDefault(by.getUUID(), time));
					if (long_ > CRACKS - 60 && every(15)) sound(p, named("block.stone.hit"), 1, 0.5F);
					if (long_ >= CRACKS) for (ServerPlayer both : List.of(p, by)) {
						safe.put(both.getUUID(), time + 60);
						both.teleportTo((ServerLevel) both.level(), both.getX(), both.getY(), both.getZ(), Set.of(), both.getYRot() + 180, 0, true);
						farParticles(both.level(), dust(Blocks.STONE.defaultBlockState()), both.position().add(0, 1, 0), 80, 0.5, 0.2);
						sound(both, SoundEvents.GENERIC_EXPLODE, 0.5F, 1.6F);
					}
				}
			}
			if (stone.removeIf(id -> all.stream().noneMatch(p -> p.getUUID().equals(id)))) changed = true;
			if (changed) match.markDirty();
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			tag.putIntArray("stone", players().stream().filter(p -> stone.contains(p.getUUID())).mapToInt(ServerPlayer::getId).toArray());
		}
	}

	// ------------------------------------------------------------------ hearts

	/** Every slap on a friend moves half a heart, and it stays where it is. */
	private static final class HeartTheft extends Run {
		/** As long as anybody is safe after an ordinary hit. Counted here, because without PvP the game does not do it. */
		private static final int SAFE = 10;

		@Override
		protected void punch(ServerPlayer p) {
			ServerPlayer o = seen(p, players(), 3.6, 0.1);
			if (o == null || number(o) > time) return;
			number(o, time + SAFE);
			if (!mode.forever().steal(p, o)) {
				sound(p, SoundEvents.VILLAGER_NO, 0.7F, 1.2F);
				say(p, "empty", o.getDisplayName());
				return;
			}
			push(o, o.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.32).add(0, 0.26, 0));
			o.level().broadcastDamageEvent(o, p.damageSources().playerAttack(p));
			sound(o, SoundEvents.PLAYER_HURT, 1, 1);
			sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 0.7F);
			sound(p, SoundEvents.WARDEN_HEARTBEAT, 1, 1.4F);
			CompoundTag tag = new CompoundTag();
			tag.putInt("from", o.getId());
			tag.putInt("entity", p.getId());
			showAll("heart", tag);
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : players()) {
				int n = mode.forever().stolen(p.getUUID());
				if (n != 0) say(p, n > 0 ? "up" : "down", Math.abs(n) / 2F);
			}
		}
	}

	// ------------------------------------------------------------------ who is who

	/** Everybody looks like one of them. Some of them are cows. */
	private static final class WhoIsWho extends Run {
		private static final List<EntityType<? extends LivingEntity>> ANIMALS = List.of(EntityTypes.COW, EntityTypes.PIG, EntityTypes.SHEEP, EntityTypes.CHICKEN, EntityTypes.GOAT, EntityTypes.LLAMA);

		private final class Fake {
			final Mannequin body;
			final Bot bot;
			final EntityType<? extends LivingEntity> animal = choose(ANIMALS);
			int until, crouch;

			Fake(Mannequin body) {
				this.body = body;
				bot = new Bot(WhoIsWho.this, body);
			}

			void tick() {
				body.setHealth(body.getMaxHealth());
				ServerPlayer near = players().stream().filter(p -> p.level() == body.level() && p.isAlive()).min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(body))).orElse(null);
				if (near == null) return;
				bot.speed = body.distanceTo(near) > 14 ? 0.13 : 0.1;
				if (time >= until) {
					until = time + 40 + random.nextInt(90);
					BlockPos to = random.nextInt(4) == 0 ? null : spot((ServerLevel) body.level(), near.blockPosition(), 2, 11);
					if (to == null) bot.stay();
					else bot.go(center(to), 0.8);
				}
				if (crouch > 0) {
					crouch--;
					body.setPose(crouch / 4 % 2 == 0 ? Pose.STANDING : Pose.CROUCHING);
				} else if (random.nextInt(150) == 0) crouch = 16 + random.nextInt(20);
				if (random.nextInt(90) == 0) bot.swing();
				if (random.nextInt(110) == 0 && body.onGround()) body.setDeltaMovement(body.getDeltaMovement().add(0, 0.42, 0));
				// Cannot keep it to itself forever.
				if (random.nextInt(420) == 0) noise(0.5F);
				if (bot.idle() && body.distanceTo(near) < 9) bot.look(near.getEyePosition());
				bot.tick();
			}

			void noise(float loud) {
				String name = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(animal).getPath();
				sound(body, named("entity." + name + ".ambient"), loud, 1);
			}

			void bust(ServerPlayer by) {
				noise(1.2F);
				ServerLevel level = (ServerLevel) body.level();
				particles(level, ParticleTypes.POOF, body.position().add(0, 1, 0), 40, 0.5, 0.08);
				sound(body, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.4F);
				LivingEntity real = release(animal, level, body.position(), e -> {
					e.setYRot(body.getYRot());
					e.setDeltaMovement(by.getLookAngle().multiply(0.5, 0, 0.5).add(0, 0.35, 0));
				});
				if (real != null) keep(real);
				body.discard();
				say(by, "animal", animal.getDescription());
			}
		}

		private final List<Fake> fakes = new ArrayList<>();
		private ServerPlayer face;

		@Override
		protected void start() {
			List<ServerPlayer> all = players();
			if (all.size() < 2) {
				endNow();
				return;
			}
			face = choose(all);
			int most = Math.min(12, all.size() + 3);
			for (int i = 0; i < most; i++) {
				ServerPlayer near = all.get(i % all.size());
				BlockPos spot = spot(near.level(), near.blockPosition(), 3, 12);
				if (spot == null) continue;
				Mannequin body = spawn(EntityTypes.MANNEQUIN, near.level(), center(spot), m -> {
					m.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(face.getGameProfile()));
					m.setCustomName(Component.literal(face.getGameProfile().name()));
					m.setCustomNameVisible(true);
					m.setHideDescription(true);
					for (EquipmentSlot slot : EquipmentSlot.values()) if (slot != EquipmentSlot.BODY && slot != EquipmentSlot.SADDLE) m.setItemSlot(slot, near.getItemBySlot(slot).copy());
				});
				if (body != null) fakes.add(new Fake(body));
			}
			data.putString("name", face.getGameProfile().name());
			data.putString("skin", face.getUUID().toString());
			match.markDirty();
			// So that nobody knows from before who stands where.
			List<Vec3> spots = new ArrayList<>(all.stream().map(ServerPlayer::position).toList());
			Collections.shuffle(spots, new Random(random.nextLong()));
			for (int i = 0; i < all.size(); i++) {
				ServerPlayer p = all.get(i);
				if (all.getFirst().distanceTo(p) < 48 && spots.get(i).distanceTo(p.position()) < 96) p.teleportTo(spots.get(i).x, spots.get(i).y, spots.get(i).z);
				particles(p.level(), ParticleTypes.LARGE_SMOKE, p.position().add(0, 1, 0), 60, 0.8, 0.02);
				sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 1, 1);
			}
		}

		@Override
		protected void tick() {
			fakes.removeIf(f -> f.body.isRemoved());
			List.copyOf(fakes).forEach(Fake::tick);
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			for (Fake f : List.copyOf(fakes)) if (f.body == victim) {
				f.bust(p);
				return 0.01F;
			}
			return amount;
		}
	}
}
