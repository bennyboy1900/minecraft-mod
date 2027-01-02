package dev.lockout.events;

import dev.lockout.core.Wager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Everybody votes on a new rule, up to four times. What has won stays until the end. The more players, the fewer votes, so that the pile does not get too strong. */
final class RuleVote extends Parlour {
	/** @param group two rules of one group would cancel each other out */
	record Rule(String id, String icon, String group) {
	}

	/** Small things only. It is the pile that makes it strange. */
	static final List<Rule> RULES = List.of(
			new Rule("big_mobs", "zombie_head", "mob_size"), new Rule("small_mobs", "egg", "mob_size"),
			new Rule("fast_mobs", "sugar", "mob_speed"), new Rule("slow_mobs", "cobweb", "mob_speed"),
			new Rule("weak_mobs", "wooden_sword", "mob_damage"), new Rule("strong_mobs", "iron_axe", "mob_damage"),
			new Rule("no_fall", "feather", "fall"),
			new Rule("exploding_arrows", "tnt", "arrows"), new Rule("high_jump", "rabbit_foot", "jump"),
			new Rule("hungry_jump", "rotten_flesh", "hunger"), new Rule("no_hunger", "cooked_beef", "hunger"),
			new Rule("fast_players", "golden_boots", "speed"), new Rule("small_players", "brown_mushroom", "size"), new Rule("big_players", "red_mushroom", "size"),
			new Rule("less_gravity", "phantom_membrane", "gravity"), new Rule("quick_digging", "golden_pickaxe", "dig"),
			new Rule("more_ore", "raw_gold", "ore"), new Rule("double_xp", "experience_bottle", "xp"), new Rule("long_arms", "fishing_rod", "reach"),
			new Rule("hard_hits", "piston", "knock"), new Rule("burning_hits", "blaze_powder", "burn"), new Rule("healing_kills", "golden_apple", "heal"),
			new Rule("strong_hits", "diamond_sword", "strength"), new Rule("tough_tools", "anvil", "tools"), new Rule("big_steps", "oak_stairs", "step"),
			new Rule("night_vision", "ender_eye", "eyes"), new Rule("sneaky", "leather_boots", "sneak"), new Rule("gills", "pufferfish", "water"),
			new Rule("chicken_souls", "chicken_spawn_egg", "souls"), new Rule("twin_mobs", "slime_ball", "souls"),
			new Rule("rocket_hits", "firework_rocket", "knock"), new Rule("egg_jumps", "egg", "hunger"));

	private static final int SHORTEST = 600, THINK = 20, SHOW = 60;
	static final int OPTIONS = 3;

	private final Set<String> rules = new LinkedHashSet<>();
	/** Ticks from one vote to the next, spread evenly over the event. */
	private int every;
	private final Set<String> offered = new HashSet<>();
	private List<Rule> options = List.of();
	private final Map<UUID, Integer> votes = new HashMap<>();
	private int winner = -1;
	private final List<Runnable> booms = new ArrayList<>();
	private final Set<UUID> spent = new HashSet<>();
	/** The small ones that came out of a bigger one. */
	private final Set<UUID> twins = new HashSet<>();

	private boolean on(String rule) {
		return rules.contains(rule);
	}

	// ------------------------------------------------------------------ vote

	@Override
	protected void tick() {
		if (every == 0) every = Math.max(SHORTEST, length / Wager.rounds(players().size()));
		if (time % every == 0 && time < length) {
			ask();
			return;
		}
		if (!booms.isEmpty()) {
			List<Runnable> now = List.copyOf(booms);
			booms.clear();
			now.forEach(Runnable::run);
		}
		if (on("exploding_arrows")) arrows();
		if (every(20)) each(p -> {
			for (Mob mob : mobs(p.level(), p.position(), 56)) touch(mob);
		});
		if (every(40)) each(this::effects);
	}

	private void ask() {
		Set<String> taken = new HashSet<>();
		for (Rule r : RULES) if (on(r.id)) taken.add(r.group);
		List<Rule> free = new ArrayList<>(RULES.stream().filter(r -> !taken.contains(r.group)).toList());
		Collections.shuffle(free, new Random(random.nextLong()));
		// What has just been turned down does not come right back.
		free.sort((a, b) -> Boolean.compare(offered.contains(a.id), offered.contains(b.id)));
		List<Rule> list = new ArrayList<>();
		for (Rule r : free) if (list.size() < OPTIONS && list.stream().noneMatch(o -> o.group.equals(r.group))) list.add(r);
		options = list;
		list.forEach(r -> offered.add(r.id));
		votes.clear();
		winner = -1;
		open(THINK);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.equals("vote") || !asking() || !player.isAlive() || value < 0 || value >= options.size()) return;
		votes.put(player.getUUID(), value);
		done(player, true);
		match.markDirty();
	}

	@Override
	protected void leave(ServerPlayer player) {
		votes.remove(player.getUUID());
	}

	@Override
	protected int decide() {
		int[] count = new int[options.size()];
		votes.values().forEach(v -> count[v]++);
		winner = Wager.elect(count, new Random(random.nextLong()));
		each(p -> sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.5F, 1.3F));
		return SHOW;
	}

	@Override
	protected void closed() {
		rules.add(options.get(winner).id);
		each(this::join);
		each(p -> {
			for (Mob mob : mobs(p.level(), p.position(), 56)) touch(mob);
		});
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		ListTag list = new ListTag();
		for (Rule r : RULES) if (on(r.id)) list.add(entry(r));
		tag.put("rules", list);
		tag.putInt("every", every);
		CompoundTag menu = menu();
		if (menu == null) return;
		ListTag cards = new ListTag();
		for (int i = 0; i < options.size(); i++) {
			CompoundTag t = entry(options.get(i));
			ListTag voters = new ListTag();
			int index = i;
			votes.forEach((id, v) -> {
				if (v == index) voters.add(StringTag.valueOf(id.toString()));
			});
			t.put("voters", voters);
			cards.add(t);
		}
		menu.put("cards", cards);
		menu.putInt("choice", votes.getOrDefault(viewer.getUUID(), -1));
		menu.putInt("winner", winner);
		menu.putInt("round", rules.size() + 1);
		tag.put("menu", menu);
	}

	private static CompoundTag entry(Rule rule) {
		CompoundTag tag = new CompoundTag();
		tag.putString("rule", rule.id);
		tag.putString("icon", rule.icon);
		return tag;
	}

	// ------------------------------------------------------------------ rules

	@Override
	protected void join(ServerPlayer p) {
		if (on("high_jump")) {
			multiply(p, Attributes.JUMP_STRENGTH, 1.25);
			add(p, Attributes.SAFE_FALL_DISTANCE, 1);
		}
		if (on("fast_players")) multiply(p, Attributes.MOVEMENT_SPEED, 1.15);
		if (on("small_players")) multiply(p, Attributes.SCALE, 0.75);
		if (on("big_players")) multiply(p, Attributes.SCALE, 1.25);
		if (on("less_gravity")) multiply(p, Attributes.GRAVITY, 0.7);
		if (on("quick_digging")) multiply(p, Attributes.BLOCK_BREAK_SPEED, 1.5);
		if (on("long_arms")) {
			add(p, Attributes.BLOCK_INTERACTION_RANGE, 2);
			add(p, Attributes.ENTITY_INTERACTION_RANGE, 1);
		}
		if (on("hard_hits")) add(p, Attributes.ATTACK_KNOCKBACK, 1);
		if (on("strong_hits")) multiply(p, Attributes.ATTACK_DAMAGE, 1.25);
		if (on("big_steps")) add(p, Attributes.STEP_HEIGHT, 0.5);
		effects(p);
	}

	/** Runs out by itself soon after the event, and never shortens a potion somebody has really drunk. */
	private void effects(ServerPlayer p) {
		if (on("night_vision")) effect(p, MobEffects.NIGHT_VISION);
		if (on("gills")) effect(p, MobEffects.WATER_BREATHING);
	}

	private void effect(ServerPlayer p, net.minecraft.core.Holder<MobEffect> effect) {
		MobEffectInstance now = p.getEffect(effect);
		if (now == null || now.getDuration() < left()) p.addEffect(new MobEffectInstance(effect, left() + 20, 0, false, false));
	}

	private void touch(Mob mob) {
		if (mob instanceof EnderDragon) return;
		if (on("big_mobs")) change(mob, Attributes.SCALE, 1.5);
		if (on("small_mobs")) change(mob, Attributes.SCALE, 0.65);
		if (on("fast_mobs")) change(mob, Attributes.MOVEMENT_SPEED, 1.2);
		if (on("slow_mobs")) change(mob, Attributes.MOVEMENT_SPEED, 0.75);
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		if (on("no_fall") && source.is(DamageTypeTags.IS_FALL)) return 0;
		if (source.getDirectEntity() instanceof AbstractArrow arrow) burst(arrow);
		if (source.getEntity() instanceof Mob) return amount * (on("weak_mobs") ? 0.75F : on("strong_mobs") ? 1.25F : 1);
		return amount;
	}

	@Override
	protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		if (source.getDirectEntity() instanceof AbstractArrow arrow) burst(arrow);
		if (on("burning_hits") && victim != player && source.getDirectEntity() == player && !(victim instanceof ServerPlayer)) victim.igniteForSeconds(2);
		// After the hit, because the hit itself still adds its own, much smaller push.
		if (on("rocket_hits") && source.getDirectEntity() == player && victim instanceof Mob mob && !(mob instanceof EnderDragon)) booms.add(() -> rocket(mob));
		return amount;
	}

	private void rocket(Mob mob) {
		if (!(mob.level() instanceof ServerLevel level)) return;
		mob.setDeltaMovement(mob.getDeltaMovement().multiply(1, 0, 1).add(0, 1.25, 0));
		mob.needsSync = true;
		particles(level, ParticleTypes.FIREWORK, mob.position(), 15, 0.2, 0.1);
		sound(mob, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8F, 1.2F);
	}

	/** Two small ones out of a big one. They split no further and have nothing in their pockets. */
	private void split(Mob mob) {
		if (twins.remove(mob.getUUID()) || mob instanceof EnderDragon || mob.getMaxHealth() >= 150 || !(mob.level() instanceof ServerLevel level)) return;
		for (int side = -1; side <= 1; side += 2) {
			var twin = spawn(mob.getType(), level, mob.position(), e -> {
			});
			if (!(twin instanceof Mob small)) continue;
			twins.add(small.getUUID());
			// There is no such table, so nothing falls out.
			small.lootTable = java.util.Optional.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, dev.lockout.Lockout.id("nothing")));
			for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) small.setDropChance(slot, 0);
			multiplyBase(small, Attributes.SCALE, 0.5);
			multiplyBase(small, Attributes.MAX_HEALTH, 0.4);
			small.setHealth(small.getMaxHealth());
			small.setDeltaMovement(side * 0.25, 0.35, (random.nextDouble() - 0.5) * 0.4);
		}
		particles(level, ParticleTypes.ITEM_SLIME, mob.position().add(0, 0.5, 0), 20, 0.3, 0.1);
		sound(mob, SoundEvents.SLIME_SQUISH, 1, 1.3F);
	}

	private static void multiplyBase(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double factor) {
		var instance = mob.getAttribute(attribute);
		if (instance != null) instance.setBaseValue(instance.getBaseValue() * factor);
	}

	/** One egg in eight is already ready. */
	private void egg(ServerPlayer player) {
		ServerLevel level = player.level();
		if (random.nextInt(8) == 0) release(EntityTypes.CHICKEN, level, player.position(), c -> c.setBaby(true));
		else drop(level, player.position().add(0, 0.2, 0), new ItemStack(net.minecraft.world.item.Items.EGG));
		sound(player, SoundEvents.CHICKEN_EGG, 0.8F, 1);
	}

	/** The arrow is gone after a hit, so the bang waits until the hit is over. */
	private void burst(AbstractArrow arrow) {
		if (!on("exploding_arrows") || !spent.add(arrow.getUUID())) return;
		ServerLevel level = (ServerLevel) arrow.level();
		Vec3 at = arrow.position();
		booms.add(() -> bang(level, at));
	}

	/** Loud but harmless to walls. */
	private static void bang(ServerLevel level, Vec3 at) {
		level.explode(null, at.x, at.y, at.z, 1.1F, Level.ExplosionInteraction.NONE);
	}

	private void arrows() {
		Set<AbstractArrow> found = new HashSet<>();
		each(p -> found.addAll(p.level().getEntitiesOfClass(AbstractArrow.class, AABB.ofSize(p.position(), 128, 96, 128), a -> a.isInGround() && a.tickCount < 200)));
		for (AbstractArrow arrow : found) {
			// Tridents come back to their owner.
			if (!(arrow instanceof net.minecraft.world.entity.projectile.arrow.Arrow || arrow instanceof net.minecraft.world.entity.projectile.arrow.SpectralArrow) || !spent.add(arrow.getUUID())) continue;
			bang((ServerLevel) arrow.level(), arrow.position());
			arrow.discard();
		}
	}

	@Override
	protected void kill(ServerPlayer player, LivingEntity victim) {
		if (on("healing_kills")) {
			player.heal(2);
			particles(player.level(), ParticleTypes.HEART, player.position().add(0, 2, 0), 3, 0.3, 0);
		}
		if (on("twin_mobs") && victim instanceof Mob mob) split(mob);
		if (on("chicken_souls") && victim instanceof Mob && victim.getType() != EntityTypes.CHICKEN) {
			release(EntityTypes.CHICKEN, (ServerLevel) victim.level(), victim.position(), c -> {
			});
			particles((ServerLevel) victim.level(), ParticleTypes.CLOUD, victim.position().add(0, 0.5, 0), 10, 0.3, 0.02);
			sound(victim, SoundEvents.CHICKEN_EGG, 1, 1);
		}
	}

	@Override
	protected void stat(ServerPlayer player, Stat<?> stat, int amount) {
		if (on("hungry_jump") && stat == Stats.CUSTOM.get(Stats.JUMP)) player.causeFoodExhaustion(1);
		if (on("egg_jumps") && stat == Stats.CUSTOM.get(Stats.JUMP)) egg(player);
	}

	@Override
	protected float exhaustion(ServerPlayer player, float amount) {
		return on("no_hunger") ? 0 : amount;
	}

	@Override
	protected int experience(ServerPlayer player, int amount) {
		return on("double_xp") ? amount * 2 : amount;
	}

	@Override
	protected int durability(ServerPlayer player, int amount) {
		return on("tough_tools") ? 0 : amount;
	}

	@Override
	protected double visibility(ServerPlayer player) {
		return on("sneaky") && player.isShiftKeyDown() ? 0.1 : 1;
	}

	@Override
	protected List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, List<ItemStack> drops) {
		if (!on("more_ore") || drops.isEmpty() || state.hasBlockEntity() || !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore")) return drops;
		// The ore itself comes out with a silk touch, and that must not become two.
		if (drops.stream().anyMatch(d -> d.is(state.getBlock().asItem()))) return drops;
		List<ItemStack> more = new ArrayList<>(drops);
		more.add(drops.getFirst().copyWithCount(1));
		return more;
	}

	@Override
	protected void stop() {
		if (on("less_gravity") || on("high_jump") || on("no_fall")) for (ServerPlayer p : match.online()) softLanding(p, 100);
		if (on("big_players") || on("small_players")) each(BodyEvents::free);
	}
}
