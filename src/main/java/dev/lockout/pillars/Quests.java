package dev.lockout.pillars;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Tasks in the middle of the map. One at a time, everybody sees it, whoever does most of it gets the treasure. */
public final class Quests {
	public static final List<String> KINDS = List.of("hold", "switches", "deliver", "targets", "chest", "cells", "lamps", "crown");
	private static final int FIRST = 20 * 35, PAUSE = 20 * 40, LIMIT = 20 * 100;
	private static final int[] LAMPS = {0xFF5146, 0x4FA3FF, 0x6BE36B, 0xFFD23D};
	private static final List<String> WANTED = List.of("blocks", "food", "weapons", "projectiles", "redstone", "decoration", "tools");

	private final PillarsMode mode;
	private final Kit kit;
	private final List<Prop> props = new ArrayList<>();
	private final List<String> bag = new ArrayList<>();
	/** What everybody has done for the current task. */
	private final Map<UUID, Double> share = new HashMap<>();
	private String kind = "";
	private int since;
	private int next = Integer.MAX_VALUE;
	private double done;
	private double goal;
	private String wanted = "";
	/** Who carries something of the task. */
	private UUID carrier;
	private final Map<UUID, Integer> loaded = new HashMap<>();
	private final List<Integer> melody = new ArrayList<>();
	private final Map<UUID, Integer> played = new HashMap<>();
	private Set<BlockPos> guarded = Set.of();

	Quests(PillarsMode mode, Kit kit) {
		this.mode = mode;
		this.kit = kit;
	}

	void begin() {
		if (mode.settings().on("pl_quests") && mode.map().hub != null) next = FIRST;
	}

	/** Blocks of a map that no item may take away, like the vault. */
	void guard(Set<BlockPos> blocks) {
		guarded = blocks;
	}

	boolean guarded(BlockPos pos) {
		return guarded.contains(pos);
	}

	private Vec3 hub() {
		return Vec3.atBottomCenterOf(mode.map().hub);
	}

	private static ItemStack look(String id) {
		return new ItemStack(Kit.toy(id));
	}

	/** Places for the parts of a task, away from the centre where the map has some. */
	private List<Vec3> places(int count, double radius) {
		List<Vec3> list = new ArrayList<>();
		List<BlockPos> spots = new ArrayList<>(mode.map().spots);
		Collections.shuffle(spots, mode.random());
		for (BlockPos spot : spots) {
			if (list.size() == count) return list;
			if (kit.ground(spot.below(), 2) != null) list.add(Vec3.atBottomCenterOf(spot));
		}
		double turn = mode.random().nextDouble() * Math.PI * 2;
		for (int i = 0; list.size() < count; i++) list.add(hub().add(Math.sin(turn + Math.PI * 2 * i / count) * radius, 0, Math.cos(turn + Math.PI * 2 * i / count) * radius));
		return list;
	}

	// ------------------------------------------------------------------ flow

	/** Also the test command. */
	public void start(String id) {
		if (mode.map().hub == null) return;
		clear();
		kind = id;
		since = mode.match().runningTicks();
		done = 0;
		switch (id) {
			case "hold" -> {
				goal = 200;
				kit.mark(hub().add(0, 0.05, 0), 3, 0x8BE8FF, LIMIT);
			}
			case "switches" -> switches();
			case "deliver" -> altar();
			case "targets" -> targets();
			case "chest" -> chest();
			case "cells" -> cells();
			case "lamps" -> lamps();
			case "crown" -> crown();
			default -> {
				kind = "";
				return;
			}
		}
		mode.announce("quest." + kind, wanted.isEmpty() ? "" : "@lockout.setting.plk_" + wanted);
		mode.match().sound(SoundEvents.BELL_BLOCK, 1, 1.2F);
		mode.match().markDirty();
	}

	private Prop part(String look, Vec3 at, double height, Prop.Brain brain) {
		Prop prop = kit.prop(look(look), at.add(0, height, 0), LIMIT + 100, brain).width(1).motion(Prop.HOVER);
		props.add(prop);
		return prop;
	}

	void tick(int now) {
		if (kind.isEmpty()) {
			if (now < next) return;
			if (bag.isEmpty()) {
				bag.addAll(KINDS);
				Collections.shuffle(bag, mode.random());
			}
			start(bag.removeLast());
			return;
		}
		if (kind.equals("hold")) hold();
		if (kind.equals("cells")) carry();
		if (kind.equals("crown")) wear();
		if (done >= goal) {
			finish();
		} else if (now - since > LIMIT) {
			mode.announce("quest_over");
			next = now + PAUSE;
			clear();
		}
	}

	private void add(ServerPlayer by, double amount) {
		done = Math.min(goal, done + amount);
		share.merge(by.getUUID(), amount, Double::sum);
		if (now() % 10 == 0 || amount >= 1) mode.match().markDirty();
	}

	private int now() {
		return mode.match().runningTicks();
	}

	private void finish() {
		UUID best = share.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
		ServerPlayer winner = best == null ? null : mode.match().server.getPlayerList().getPlayer(best);
		next = now() + PAUSE;
		String was = kind;
		clear();
		if (winner == null) return;
		mode.match().data(winner).count("quests", 1);
		mode.log(mode.match().data(winner).team, "vault", "quest", mode.match().data(winner).name, "@lockout.pillars.quest." + was);
		mode.announce("quest_done", mode.match().data(winner).name);
		mode.match().sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6F, 1.2F);
		mode.skills().recharge(winner);
		if (mode.map().reward(winner)) return;
		reward(hub().add(0, 1.5, 0), winner, 4);
	}

	/** A fountain of things, the best of it straight into the hands of whoever earned it. */
	void reward(Vec3 at, ServerPlayer winner, int more) {
		kit.particles(ParticleTypes.FIREWORK, at, 50, 0.3, 0.2);
		kit.beam(at, winner.position().add(0, 1, 0), 0xFFD23D, 20);
		kit.sound(at, SoundEvents.VAULT_OPEN_SHUTTER, 1.4F, 1);
		if (mode.standing().contains(winner)) mode.give(winner, mode.pool().prize(mode.random()), true);
		mode.toys().go(winner, t -> {
			if (t % 6 != 0) return false;
			kit.sound(at, SoundEvents.VAULT_EJECT_ITEM, 1, 0.9F + t * 0.01F);
			kit.drop(mode.pool().loot(mode.random(), 1), at, new Vec3(mode.random().nextGaussian() * 0.13, 0.4, mode.random().nextGaussian() * 0.13));
			return t >= more * 6 - 6;
		});
	}

	private void clear() {
		props.forEach(Prop::discard);
		props.clear();
		share.clear();
		loaded.clear();
		played.clear();
		melody.clear();
		carrier = null;
		kind = "";
		wanted = "";
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "unmark");
		mode.match().effect("pillars", tag);
		mode.match().markDirty();
	}

	void dropped(ServerPlayer p) {
		loaded.remove(p.getUUID());
		if (p.getUUID().equals(carrier)) carrier = null;
	}

	void end() {
		if (!kind.isEmpty()) clear();
		next = Integer.MAX_VALUE;
	}

	// ------------------------------------------------------------------ tasks

	/** Ten seconds in the middle. With somebody else around the clock stands still. */
	private void hold() {
		List<ServerPlayer> here = mode.standing().stream().filter(p -> p.position().subtract(hub()).horizontalDistance() < 3.2 && Math.abs(p.getY() - hub().y) < 3.5).toList();
		long teams = here.stream().map(p -> mode.match().data(p).team).distinct().count();
		if (teams == 1) {
			here.forEach(p -> add(p, 1.0 / here.size()));
			if (now() % 20 == 0) {
				kit.ring(hub().add(0, 0.1, 0), 3, 0x8BE8FF, 12);
				kit.sound(hub(), SoundEvents.NOTE_BLOCK_CHIME, 1, 0.8F + (float) (done / goal));
			}
		} else if (teams == 0 && done > 0) {
			done = Math.max(0, done - 0.25);
			if (now() % 10 == 0) mode.match().markDirty();
		}
	}

	private void switches() {
		goal = 3;
		for (Vec3 at : places(3, 3.5)) {
			part("quest_switch", at, 0.3, new Prop.Brain() {
				boolean on;

				@Override
				public void used(Prop lever, ServerPlayer by) {
					struck(lever, by);
				}

				@Override
				public void struck(Prop lever, ServerPlayer by) {
					if (on) return;
					on = true;
					lever.tint(0x6BE36B).motion(Prop.STILL);
					kit.sound(lever.position(), SoundEvents.LEVER_CLICK, 1.4F, 0.8F);
					kit.beam(lever.middle(), hub().add(0, 1.5, 0), 0x6BE36B, 40);
					kit.particles(new DustParticleOptions(0x6BE36B, 1.4F), lever.middle(), 20, 0.3, 0);
					add(by, 1);
				}
			}).tint(0xFFC23D).motion(Prop.STILL).size(1.3F);
		}
	}

	/** The altar wants one thing of a kind. Everybody has different luck, so everybody has something to give up. */
	private void altar() {
		goal = 3;
		List<String> open = WANTED.stream().filter(k -> mode.settings().on("plk_" + k)).toList();
		wanted = open.isEmpty() ? "blocks" : open.get(mode.random().nextInt(open.size()));
		part("quest_altar", hub(), 0.3, new Prop.Brain() {
			@Override
			public void struck(Prop altar, ServerPlayer by) {
				used(altar, by);
			}

			@Override
			public void used(Prop altar, ServerPlayer by) {
				ItemStack held = by.getMainHandItem();
				String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
				boolean fits = !held.isEmpty() && ItemPool.all().stream().anyMatch(e -> e.id().equals(id) && (e.kind().equals(wanted) || e.kind().equals("enchanted") && held.isEnchanted()));
				if (!fits) {
					kit.sound(altar.position(), SoundEvents.VAULT_REJECT_REWARDED_PLAYER, 1, 1);
					kit.tell(by, "wrong_gift", net.minecraft.network.chat.Component.translatable("lockout.setting.plk_" + wanted));
					return;
				}
				ItemStack gone = held.split(1);
				kit.particles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(gone)), altar.middle().add(0, 0.8, 0), 20, 0.2, 0.1);
				kit.particles(ParticleTypes.SOUL_FIRE_FLAME, altar.middle().add(0, 0.7, 0), 15, 0.2, 0.05);
				kit.sound(altar.position(), SoundEvents.VAULT_INSERT_ITEM, 1.3F, 0.9F + (float) done * 0.15F);
				add(by, 1);
			}
		}).tint(0xB48CFF).motion(Prop.STILL).width(1.4F).size(1.8F);
	}

	private void targets() {
		goal = 6;
		for (int i = 0; i < 6; i++) target(i);
	}

	private void target(int index) {
		double turn = Math.PI * 2 * index / 6;
		double radius = 3 + index % 3 * 1.6;
		Vec3 middle = hub().add(0, 3.5 + index % 2 * 1.8, 0);
		part("quest_target", middle, 0, new Prop.Brain() {
			@Override
			public void tick(Prop target) {
				double a = turn + target.age * (index % 2 == 0 ? 0.022 : -0.03);
				target.setPos(middle.add(Math.sin(a) * radius, Math.sin(target.age * 0.07 + index) * 0.7, Math.cos(a) * radius));
				target.setYRot((float) Math.toDegrees(-a));
				// Thrown gadgets count as well.
				for (Projectile shot : kit.level.getEntitiesOfClass(Projectile.class, target.getBoundingBox().inflate(0.5))) {
					if (!(shot.getOwner() instanceof ServerPlayer by)) continue;
					struck(target, by);
					return;
				}
			}

			@Override
			public void struck(Prop target, ServerPlayer by) {
				if (target.isRemoved()) return;
				kit.particles(ParticleTypes.FIREWORK, target.middle(), 25, 0.2, 0.15);
				kit.sound(target.position(), Kit.noise("entity.arrow.hit_player"), 1.6F, 1.2F);
				kit.sound(by.position(), SoundEvents.ARROW_HIT_PLAYER, 0.6F, 1);
				target.discard();
				add(by, 1);
			}
		}).tint(0xFF7A3D).size(1.4F).motion(Prop.STILL);
	}

	/** Every blow opens it a little, but only somebody who hits in time with the pulse opens it fast. */
	private void chest() {
		goal = 12;
		part("sealed_chest", hub(), 0.3, new Prop.Brain() {
			final Map<UUID, Integer> last = new HashMap<>();

			@Override
			public void tick(Prop chest) {
				chest.bar((float) (1 - done / goal));
				if (chest.age % 20 == 0) kit.ring(chest.position().add(0, 0.1, 0), 1.6, 0xFFD23D, 10);
			}

			@Override
			public void used(Prop chest, ServerPlayer by) {
				struck(chest, by);
			}

			@Override
			public void struck(Prop chest, ServerPlayer by) {
				if (last.getOrDefault(by.getUUID(), -20) + 8 > chest.age) return;
				last.put(by.getUUID(), chest.age);
				int beat = chest.age % 20;
				boolean perfect = beat <= 5 || beat >= 18;
				kit.sound(chest.position(), perfect ? SoundEvents.RESPAWN_ANCHOR_CHARGE : SoundEvents.CHEST_LOCKED, 1, perfect ? 1.2F : 0.9F);
				kit.particles(perfect ? ParticleTypes.WAX_ON : ParticleTypes.SMOKE, chest.middle(), 12, 0.5, 0.2);
				add(by, perfect ? 2 : 1);
			}
		}).tint(0xFFD23D).motion(Prop.STILL).width(1.3F).size(1.7F);
	}

	private void cells() {
		goal = 3;
		for (Vec3 at : places(5, 5)) cell(at);
		part("quest_altar", hub(), 0.3, new Prop.Brain() {
		}).tint(0x5CF2FF).motion(Prop.STILL).size(1.6F);
	}

	private void cell(Vec3 at) {
		part("energy_cell", at, 0.5, new Prop.Brain() {
			@Override
			public void tick(Prop cell) {
				for (ServerPlayer p : mode.standing()) {
					if (loaded.containsKey(p.getUUID()) || p.position().distanceTo(cell.position()) > 1.5) continue;
					loaded.put(p.getUUID(), now());
					kit.sound(p.position(), SoundEvents.RESPAWN_ANCHOR_CHARGE, 1, 1.6F);
					kit.tell(p, "cell");
					cell.discard();
					// A new one grows somewhere else, so nobody can hoard them.
					mode.toys().later(null, 160, () -> {
						if (kind.equals("cells")) cell(places(1, 5).getFirst());
					});
					return;
				}
			}
		}).tint(0x5CF2FF).width(0.5F);
	}

	private void carry() {
		for (ServerPlayer p : mode.standing()) {
			if (!loaded.containsKey(p.getUUID())) continue;
			if (now() % 4 == 0) kit.particles(ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 2.2, 0), 3, 0.2, 0.05);
			if (now() % 20 == 0) p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
			if (p.position().distanceTo(hub()) > 2.4) continue;
			loaded.remove(p.getUUID());
			kit.beam(p.position().add(0, 1.5, 0), hub().add(0, 1.2, 0), 0x5CF2FF, 16);
			kit.sound(hub(), SoundEvents.BEACON_ACTIVATE, 1, 1 + (float) done * 0.2F);
			add(p, 1);
		}
	}

	/** Four lamps play a little tune. Whoever hits them in the same order has it, whoever errs gets a slap. */
	private void lamps() {
		goal = 4;
		for (int i = 0; i < 4; i++) melody.add(mode.random().nextInt(4));
		List<Prop> four = new ArrayList<>();
		float[] tones = {0.7F, 0.94F, 1.19F, 1.41F};
		for (int i = 0; i < 4; i++) {
			int color = i;
			Vec3 at = hub().add(Math.sin(Math.PI / 2 * i) * 2.6, 0, Math.cos(Math.PI / 2 * i) * 2.6);
			four.add(part("quest_lamp", at, 0.3, new Prop.Brain() {
				@Override
				public void tick(Prop lamp) {
					// The tune repeats until somebody has solved it.
					int t = (now() - since) % 130;
					int note = t / 14;
					boolean lit = note < 4 && t % 14 < 9 && melody.get(note) == color;
					lamp.size(lit ? 1.9F : 1.3F).motion(lit ? Prop.SPIN : Prop.STILL);
					if (lit && t % 14 == 0) {
						kit.sound(lamp.position(), SoundEvents.NOTE_BLOCK_BELL, 1.4F, tones[color]);
						kit.ring(lamp.position().add(0, 0.1, 0), 1.3, LAMPS[color], 8);
					}
				}

				@Override
				public void used(Prop lamp, ServerPlayer by) {
					struck(lamp, by);
				}

				@Override
				public void struck(Prop lamp, ServerPlayer by) {
					int step = played.getOrDefault(by.getUUID(), 0);
					kit.sound(lamp.position(), SoundEvents.NOTE_BLOCK_BELL, 1.4F, tones[color]);
					kit.particles(new DustParticleOptions(LAMPS[color], 1.5F), lamp.middle(), 12, 0.3, 0);
					if (melody.get(step) != color) {
						played.remove(by.getUUID());
						kit.sound(lamp.position(), SoundEvents.NOTE_BLOCK_DIDGERIDOO, 1.4F, 0.5F);
						kit.launch(by, by.position().subtract(lamp.position()).multiply(1, 0, 1).normalize().scale(0.5).add(0, 0.3, 0));
						return;
					}
					played.put(by.getUUID(), step + 1);
					done = Math.max(done, step + 1);
					share.put(by.getUUID(), step + 1.0);
					mode.match().markDirty();
				}
			}).tint(LAMPS[i]).motion(Prop.STILL).size(1.3F));
		}
	}

	/** Wear the crown for twenty seconds. It makes slow and bright, and every hit knocks it off. */
	private void crown() {
		goal = 400;
		crownAt(hub().add(0, 0.6, 0));
	}

	private void crownAt(Vec3 at) {
		part("sky_crown", at, 0.3, new Prop.Brain() {
			@Override
			public void tick(Prop crown) {
				ServerPlayer owner = carrier == null ? null : mode.match().server.getPlayerList().getPlayer(carrier);
				if (owner == null || !mode.standing().contains(owner)) {
					carrier = null;
					if (kit.ground(crown.blockPosition(), 6) == null) crown.setPos(crown.position().lerp(hub().add(0, 0.8, 0), 0.08));
					if (crown.age < 25) return;
					for (ServerPlayer p : mode.standing()) {
						if (p.position().add(0, 0.8, 0).distanceTo(crown.position()) > 1.5) continue;
						carrier = p.getUUID();
						kit.sound(p.position(), SoundEvents.ARMOR_EQUIP_GOLD, 1.4F, 1.2F);
						mode.announce("crowned", mode.match().data(p).name);
						return;
					}
					return;
				}
				crown.setPos(owner.position().add(0, owner.getBbHeight() + 0.12, 0));
				crown.setYRot(owner.getYRot());
				if (owner.hurtTime == 9) {
					carrier = null;
					crown.age = 0;
					kit.sound(owner.position(), Kit.noise("block.chain.break"), 1.4F, 1.4F);
				}
			}
		}).tint(0xFFD23D).size(1.1F);
	}

	private void wear() {
		ServerPlayer p = carrier == null ? null : mode.match().server.getPlayerList().getPlayer(carrier);
		if (p == null) return;
		add(p, 1);
		if (now() % 20 == 0) {
			p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
			kit.particles(ParticleTypes.WAX_ON, p.position().add(0, 2.2, 0), 6, 0.3, 0.1);
		}
	}

	// ------------------------------------------------------------------ snapshot

	void write(CompoundTag tag) {
		if (kind.isEmpty()) return;
		CompoundTag q = new CompoundTag();
		q.putString("id", kind);
		q.putString("wanted", wanted);
		q.putFloat("done", (float) (done / goal));
		q.putInt("steps", goal <= 12 ? (int) goal : 0);
		q.putInt("until", since + LIMIT);
		LivingEntity lead = share.entrySet().stream().max(Map.Entry.comparingByValue()).map(e -> (LivingEntity) mode.match().server.getPlayerList().getPlayer(e.getKey())).orElse(null);
		if (lead instanceof ServerPlayer p) q.putString("leader", mode.match().data(p).name);
		BlockPos hub = mode.map().hub;
		q.putLong("hub", hub.asLong());
		tag.put("quest", q);
	}
}
