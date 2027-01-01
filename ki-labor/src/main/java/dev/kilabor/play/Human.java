package dev.kilabor.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Plays the game like a person: has a mouse that needs time to turn and shakes a little, eight directions on the
 * keyboard, sprint, sneak and jump, and nothing else. Everything he does, from bridging to catching a fall with a
 * bucket, is done with these, at the speed of a player and with the mistakes of one.
 */
public final class Human {
	private static final net.minecraft.core.Direction[] UPWARD = {net.minecraft.core.Direction.UP, net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.DOWN};

	/** How he changes the world: for good, or only for a while. */
	public interface Hands {
		void put(ServerLevel level, BlockPos pos, BlockState state);

		void take(ServerLevel level, BlockPos pos);
	}

	/** Lets something else than him decide how much a hit takes. */
	public interface Limit {
		float of(LivingEntity victim, float amount);
	}

	/** Real pockets. Without them he has what he has and never runs out of a bucket. */
	public interface Purse {
		/** @param amount used up, or found when it is negative */
		void use(net.minecraft.world.item.Item item, int amount);

		void wear(ItemStack tool, int amount);

		/** What lies there is his. */
		default void claim(AABB where) {
		}

		/** Whatever fits the description, or nothing. */
		default ItemStack first(java.util.function.Predicate<ItemStack> what) {
			return ItemStack.EMPTY;
		}
	}

	public final Avatar body;
	private final Hands hands;
	public Purse purse;
	/** Something to do that is not a fight. Runs instead of his own ideas, but reflexes and beasts come first. */
	public Runnable chore;
	/** What he wants to get his hands on: then being close is not enough, he has to see it. */
	private BlockPos touch;
	/** Somebody else has given him vines for the nether. */
	public boolean vines = true;
	/** Ticks he is willing to spend on a single block. */
	public int patience = 400;
	/** How far off his aim is, and how often he does not take a chance. */
	public double clumsy = 1;
	/** How often something goes wrong for him that is not about aiming: late with the water, a finger off the shift key. 0 is never. */
	public double slips;
	/** -1 for a beginner, 0 for somebody who plays now and then, 1 for somebody who is good at it, 2 for somebody who does nothing else. */
	public int skill;
	/** Away from the others of his crew, so that they come from all sides. */
	public Vec3 spread = Vec3.ZERO;
	/** Has a lighter with him. */
	public boolean flint;
	public ItemStack flintstone = ItemStack.EMPTY;
	private boolean crits;
	final Tricks tricks = new Tricks(this);
	final Habits habits = new Habits(this);
	/** The first blow after a while is one with the axe, if he has one. */
	private boolean opens;
	/** Lets go backwards after a blow instead of only letting go. */
	private boolean pulls;
	/** Somebody hides behind a shield: how long he has been trying to get him out of there. */
	private int baited, feint;
	private int blocked = -1;
	private int laid;
	/** The bucket he has just thrown into the air on his way down. */
	private net.minecraft.world.entity.item.ItemEntity toss;
	private int tossed, airtime;
	private boolean showed;
	private int stunned, pearled, burned;
	/** The place next to a tower from which he goes over to the one on top of it. */
	private BlockPos perch;
	private int perched;
	private int stumble, fell = -9, alarm = -1, alarmed = -9;
	private boolean late;
	private double nerve = 0.45;
	private BlockPos edge;
	private int peek;
	final RandomSource random;

	// ---- what he has on him
	public ItemStack weapon = ItemStack.EMPTY;
	public ItemStack bow = ItemStack.EMPTY;
	public ItemStack pickaxe = ItemStack.EMPTY;
	public ItemStack axe = ItemStack.EMPTY;
	public ItemStack shovel = ItemStack.EMPTY;
	public final List<ItemStack> food = new ArrayList<>();
	public BlockState material = Blocks.COBBLESTONE.defaultBlockState();
	public int blocks;
	public int arrows;
	public int pearls;
	public boolean bucket;
	public boolean lava;
	/** Boxes himself in to eat, that often. */
	public int boxes;

	// ---- who he is
	public boolean build = true;
	public boolean dig = true;
	/** Never lets go of what is in his hand. */
	boolean fixed;
	public boolean fights = true;
	/** 1 for the hands of a player. */
	public double digging = 1;
	public double strength = 1;
	public int drop = 3;
	public Limit limit = (victim, amount) -> amount;

	// ---- mouse and keys
	private float turning;
	private float tilting;
	private float shakeYaw;
	private float shakePitch;
	private float wishYaw;
	private float wishPitch;
	private boolean looking;
	/** In a hurry with the mouse. */
	boolean quick;
	Vec3 dir;
	boolean sprint;
	public boolean sneak;
	public boolean jump;
	/** Turns around first instead of walking backwards. */
	boolean ahead;
	/** Means to go over the edge. */
	boolean brave;

	// ---- on the way
	public LivingEntity target;
	/** Whom he is after while he runs an errand. */
	public LivingEntity rival;
	private Vec3 goal;
	private double near;
	List<Route.Step> path = List.of();
	private BlockPos origin = BlockPos.ZERO;
	private int step;
	private int planned = -100;
	private Vec3 plannedFor = Vec3.ZERO;
	private Vec3 mark = Vec3.ZERO;
	private int stuck;
	/** Ticks since he last got anywhere. */
	public int lost;
	private int dodge;
	private BlockPos breaking;
	private double progress;
	private int crack = -1;
	private int click;
	private int hopping;
	private boolean runUp;
	private int wanted;
	private BlockPos source;
	/** No block to be had around here until then. */
	private int barren;
	/** Ticks left of making fun of somebody he cannot get at, how he does it, and when he may again. */
	private int tease;
	private int manner;
	private int teased;
	/** Nothing works: walks around and tries from there. */
	private Vec3 roam;
	private int roaming;
	/** How often in a row there was no way. With every time he is willing to dig longer. */
	private int stubborn;
	private int covering;
	private boolean breached;
	private int stood;

	/** One block out of a wall is a window, a door takes two. The other half of the hole he has just made. */
	private BlockPos window() {
		if (hole == null || !hole.closerThan(body.blockPosition(), 3) || !empty(hole)) return null;
		for (int y = -1; y <= 1; y += 2) {
			BlockPos other = hole.above(y);
			int up = other.getY() - stood;
			if (up >= 0 && up < 2 && !empty(other)) return other;
		}
		return null;
	}

	private BlockPos hole;
	/** When an arrow hit him last, and until when he does not hide again. */
	private int shot = -1000;
	private int hidden;
	private int uncovered;
	private int escape;
	private boolean gasping;
	private Vec3 lungs = Vec3.ZERO;
	private int trapped;
	private List<BlockPos> upward = List.of();
	/** Places where he has hung on to, and until when he stays away from them. */
	private final java.util.Map<BlockPos, Integer> bad = new java.util.HashMap<>();
	private Vec3 camp = Vec3.ZERO;
	private int camped;
	int time;

	// ---- in a fight
	private final Deque<Vec3> seen = new ArrayDeque<>();
	private Vec3 slip = Vec3.ZERO;
	int lastHit = -100;
	private int tap;
	private int side = 1;
	private int retreat;
	private int barred;
	private int detour;
	private int think;
	int block;
	private int draw = -1;
	private int shots;
	private int eating = -1;
	private ItemStack meal = ItemStack.EMPTY;
	private int aimed;
	/** The top of his own tower, when there is nothing else to dig up. */
	private BlockPos pile;
	private final Deque<BlockPos> walls = new ArrayDeque<>();
	private int pause;
	private int inside;
	private Mob mad;
	private int angry;
	private float before;
	public int hungry = 20;
	private int full;
	private BlockPos scoop;
	private int scooping;
	private int soaked;
	private int party;
	private int packing;
	private Runnable packed;
	/** For the tests: what he is doing. */
	public String doing = "";

	public Human(Avatar body, Hands hands, RandomSource random) {
		this.body = body;
		this.hands = hands;
		this.random = random;
		before = body.getHealth();
		if (body instanceof Puppet p) p.stabs = (victim, amount) -> {
			ItemStack with = body.getMainHandItem();
			// Slower than this it is only a poke.
			boolean fast = amount >= 1 + Math.floor(4.6 * with.get(DataComponents.KINETIC_WEAPON).damageMultiplier());
			if (!fast || !harm(victim, with, amount)) return false;
			victim.stopRiding();
			victim.knockback(0.4, Mth.sin(body.getYRot() * Mth.DEG_TO_RAD), -Mth.cos(body.getYRot() * Mth.DEG_TO_RAD), body.damageSources().mobAttack(body), amount);
			noise(victim.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.8F);
			level().sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1, victim.getZ(), 24, 0.3, 0.4, 0.3, 0.5);
			lastHit = tricks.stabbed = time;
			return true;
		};
	}

	/** Sets how good he is all at once. 0 easy, 1 normal, 2 hard, 3 brutal. */
	public void level(int level, double clumsy) {
		skill = level - 1;
		this.clumsy = clumsy * new double[]{1.6, 1, 0.5, 0.2}[level];
		slips = clumsy * new double[]{1.9, 1, 0.4, 0.08}[level];
		strength = new double[]{0.65, 0.9, 1, 1}[level];
		digging = level == 0 ? 0.85 : 1;
		folly = purse == null ? 0 : new int[]{170, 900, 0, 0}[level];
	}

	/** For the tests: the next steps. */
	public String way() {
		return path.subList(Math.min(step, path.size()), Math.min(step + 4, path.size())).toString();
	}


	/** For the tests: what is on his mind. */
	/** Where he last wanted to go, for the test log. */
	private String told = "";

	public String goal() {
		return String.valueOf(plannedFor) + " bad " + bad.size() + " pick " + pickaxe + " below " + digTime(body.blockPosition().below(), level().getBlockState(body.blockPosition().below())) + " patience " + patience + " dig " + dig + " route " + told;
	}

	/** Not one step in that direction the last time he looked. */
	public boolean walled() {
		return walled;
	}

	private boolean walled;

	public String mood() {
		return "gasped " + gasped + " time " + time + " detour " + detour + " barred " + barred + " stubborn " + stubborn + " wanted " + wanted + " dodge " + dodge + (roam == null ? "" : " roams") + (foe() != null && sees(foe()) ? " sees" : "") + (body.horizontalCollision ? " bumps" : "") + (breaking == null ? "" : " breaks " + breaking.toShortString() + " " + level().getBlockState(breaking).getBlock().getDescriptionId() + " " + (int) (progress * 100) + "%");
	}

	public ServerLevel level() {
		return (ServerLevel) body.level();
	}

	/** Goes there, if he is after nobody. */
	public void go(Vec3 to, double near) {
		goal = to;
		this.near = near;
	}

	/** Stands there and only looks. */
	public void stare(Vec3 at) {
		time++;
		dir = null;
		quick = sprint = sneak = jump = false;
		look(at);
		mouse();
		keys();
	}

	/** Up and down, up and down. */
	public void celebrate() {
		party = 50;
	}

	/** Opens his pockets as soon as nobody is around and does something there. */
	public void pack(Runnable what) {
		packed = what;
	}

	public boolean packing() {
		return packed != null;
	}

	public boolean sees(LivingEntity other) {
		return other != null && other.level() == body.level() && body.hasLineOfSight(other);
	}

	// ------------------------------------------------------------------ one tick

	public void tick() {
		time++;
		dir = null;
		looking = quick = sprint = sneak = jump = ahead = brave = false;
		if (!body.isAlive()) return;
		if (click > 0) click--;
		if (soaked > 0) soaked--;
		if (body instanceof Puppet p && soaked == 0 && scoop == null) p.caught = false;
		stomach();
		if (body.onGround()) stood = body.blockPosition().getY();
		if (target != null) {
			seen.addLast(target.position());
			while (seen.size() > 5) seen.removeFirst();
		} else seen.clear();
		boolean hurt = body.getHealth() < before - 0.1F;
		before = body.getHealth();
		if (hurt) hurt();
		stings = hurt;
		stung = hurt;
		if (folly > 0 && silly == 0 && body.onGround() && random.nextInt(folly) == 0) {
			silly = 30 + random.nextInt(folly < 500 ? 110 : 35);
			antic = random.nextInt(5);
		}
		if (silly > 0) antics();
		else if (!reflex() && !busy(hurt)) act();
		fear();
		if (wary || purse != null && skill > 0 && doing.equals("travel") && !body.onGround()) abyss();
		if (purse != null && !sneak && !jump && body.onGround() && !body.isInLava() && !doing.equals("lava") && !doing.equals("peek") && (!brave || doing.equals("mine") || doing.equals("bridge")) && stumble == 0) {
			// Half over a deep hole already: whatever else he is up to, the shift key goes down.
			Vec3 now = body.position();
			if (!below(now) || !below(now.add(body.getDeltaMovement().multiply(1.3, 0, 1.3)))) {
				sneak = true;
				sprint = false;
			}
		}
		// Everybody sneaks over magma.
		if (purse != null && body.onGround() && level().getBlockState(body.getBlockPosBelowThatAffectsMyMovement()).is(Blocks.MAGMA_BLOCK)) {
			sneak = true;
			sprint = false;
		}
		habits.tick();
		mouse();
		keys();
		watch();
		if (PROF != null) {
			String k = (nether() ? "N " : "O ") + doing + " " + (step < path.size() ? path.get(step).move() : "-") + (slope != null && time - sloped < 2 ? " glide" : "") + (breaking != null ? " breaks" : "") + (sneak ? " sneaks" : "") + (dir == null ? " stands" : "");
			double[] v = PROF.computeIfAbsent(k, x -> new double[2]);
			v[0]++;
			v[1] += body.position().subtract(was).horizontalDistance() < 2 ? body.position().subtract(was).horizontalDistance() : 0;
			was = body.position();
		}
	}

	static final java.util.Map<String, double[]> PROF = Boolean.getBoolean("kilabor.prof") ? new java.util.TreeMap<>() : null;
	private Vec3 was = Vec3.ZERO;

	private boolean stung, stings;

	/** One in so many ticks he forgets what he was about to do, or 0 if that never happens any more. */
	int folly;
	/** Ticks that still lasts, and what it is this time. */
	private int silly, antic;

	/** What people do who hold a mouse for the first time. */
	private void antics() {
		silly--;
		doing = "silly";
		looking = true;
		if (silly == 0) path = List.of();
		switch (antic) {
			// Looks everywhere, and nowhere for long.
			case 0 -> {
				if (silly % 9 == 0) {
					wishYaw = body.getYHeadRot() + random.nextInt(260) - 130;
					wishPitch = random.nextInt(110) - 50;
				}
			}
			// Runs on, no matter what stands in front of him.
			case 1 -> {
				dir = ahead(wishYaw);
				wishPitch = 5;
				jump = body.horizontalCollision || random.nextInt(25) == 0;
			}
			// In circles.
			case 2 -> {
				wishYaw += 11;
				wishPitch = 10;
				dir = ahead(wishYaw);
			}
			// Hits the ground with whatever he holds.
			case 3 -> {
				wishPitch = 75;
				if (silly % 6 == 0) swing();
			}
			// Hops on the spot.
			default -> {
				if (silly % 24 == 0) wishYaw += random.nextInt(140) - 70;
				wishPitch = -10;
				jump = true;
			}
		}
		if (body.isInWater()) jump = true;
	}

	private static Vec3 ahead(float yaw) {
		return Vec3.directionFromRotation(0, yaw);
	}

	void turnAround() {
		side = -side;
	}

	private void hurt() {
		if (body.getLastHurtByMob() instanceof Mob m && m.isAlive() && m != target && m.distanceTo(body) < 12) {
			mad = m;
			angry = 100;
		}
		tease = 0;
		if (body.getLastDamageSource() != null && body.getLastDamageSource().is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) shot = time;
		if (target != null && body.getLastHurtByMob() == target && (doing.equals("pillar") || doing.equals("bridge") || target.getY() - body.getY() > 1.1)) {
			// Somebody stands up there and knocks him down. Next time from another side.
			BlockPos here = body.blockPosition();
			for (BlockPos p : BlockPos.betweenClosed(here.offset(0, -1, 0), here.offset(0, 3, 0))) bad.put(p.immutable(), time + 300);
			path = List.of();
		}
		if (random.nextInt(4) == 0) side = -side;
		if (skill < 1 && random.nextInt(skill < 0 ? 5 : 9) == 0) think = 3 + random.nextInt(skill < 0 ? 12 : 5);
		// Nobody goes on chewing while somebody hits him, at least not always.
		if (eating > 12 && target != null && target.distanceTo(body) < 4 && random.nextInt(3) == 0) {
			body.stopUsingItem();
			food.addFirst(meal);
			used(meal.getItem(), -1);
			eating = -1;
		}
	}

	/** Hunger and healing as a player has them, only simpler. */
	private void stomach() {
		if (time % 260 == 0 && body.isSprinting() && hungry > 0) hungry--;
		if (body.getHealth() >= body.getMaxHealth()) return;
		if (full > 0 && time % 12 == 0) {
			full--;
			body.heal(1);
		} else if (hungry >= 18 && time % 80 == 0) body.heal(1);
	}

	// ------------------------------------------------------------------ what comes before everything else

	private boolean nether() {
		return Lane.kind(level()) == Level.NETHER;
	}

	private boolean reflex() {
		if (dig && body.isInWall()) {
			// Gravel on his head, or something else that fell down.
			AABB head = AABB.ofSize(body.getEyePosition(), 0.5, 0.1, 0.5);
			for (BlockPos p : BlockPos.betweenClosed(head)) {
				BlockState in = level().getBlockState(p);
				if (!in.isSuffocating(level(), p) || in.getDestroySpeed(level(), p) < 0) continue;
				path = List.of();
				if (digTime(p, in) > 25) {
					// The game pushes a player out of a block that hard, towards where there is room.
					Vec3 out = null, now = body.position();
					for (BlockPos q : BlockPos.betweenClosed(body.blockPosition().offset(-1, -1, -1), body.blockPosition().offset(1, 1, 1))) {
						if (!empty(q) || !empty(q.above()) || level().getFluidState(q).is(FluidTags.LAVA)) continue;
						Vec3 to = Vec3.atBottomCenterOf(q);
						if (out == null || to.distanceToSqr(now) < out.distanceToSqr(now)) out = to;
					}
					if (out != null) {
						Vec3 way = out.subtract(now);
						body.setPos(now.add(way.scale(Math.min(1, 0.2 / Math.max(0.01, way.length())))));
						doing = "stuck";
						return true;
					}
				}
				mine(p.immutable(), in);
				doing = "stuck";
				return true;
			}
		}
		// The water he poured into the lava stays there until he is out.
		boolean hot = scoop != null && purse != null && time - splashed < 100 && !nether() && hot();
		if (scoop != null && scoop.distToCenterSqr(body.getEyePosition()) > 30) scoop = null;
		if (hot) escape = Math.max(escape, 6);
		if (scoop != null && !hot) {
			// Nobody leaves his water behind.
			doing = "scoop";
			look(Vec3.atBottomCenterOf(scoop).add(0, 0.2, 0));
			quick = true;
			sneak = false;
			if (--scooping > 0) return true;
			BlockState there = level().getBlockState(scoop);
			boolean vine = there.is(Blocks.TWISTING_VINES);
			if (there.is(Blocks.WATER) || vine) {
				level().setBlock(scoop, Blocks.AIR.defaultBlockState(), 3);
				noise(scoop, vine ? Agent.named("block.weeping_vines.break") : SoundEvents.BUCKET_FILL, 1, 1);
				swing();
				if (!vine) {
					hold(new ItemStack(Items.WATER_BUCKET));
					used(Items.BUCKET, 1);
					used(Items.WATER_BUCKET, -1);
				}
			}
			soaked = 10;
			scoop = null;
			return true;
		}
		if (falling()) return true;
		if (tricks.tidy()) return true;
		snatch();
		if (powder()) return true;
		if (body.isInLava()) escape = 16;
		if (escape > 0) {
			escape--;
			if (body.onGround() && !body.isInLava() && !hot) escape = 0;
			doing = "lava";
			think = 0;
			// Only a toe in it: one steps aside. Up to the knees in it one jumps.
			jump = body.horizontalCollision || level().getFluidState(body.blockPosition()).is(FluidTags.LAVA) || !body.onGround() || hot;
			quick = true;
			// The bucket in his hand is the fastest way out: the lava turns to stone and he stops burning.
			if (purse != null && skill > 0 && bucket && scoop == null && !nether() && time % (6 - skill) == 0) {
				BlockPos wet = body.blockPosition();
				if (level().getBlockState(wet).canBeReplaced()) {
					splash(wet);
					return true;
				}
			}
			// Whoever has blocks builds himself out of it.
			BlockPos under = body.blockPosition().below();
			if (blocks > 0 && level().getFluidState(under).is(FluidTags.LAVA) && time % (skill > 1 ? 2 : 3) == 0) {
				hold(new ItemStack(material.getBlock()));
				put(under);
			}
			Vec3 out = shore();
			if (out != null) {
				dir = out.subtract(body.position());
				look(out.add(0, 1, 0));
			}
			brave = true;
			path = List.of();
			return true;
		}
		if (body.isOnFire() && body.getRemainingFireTicks() > 25 && bucket && !nether() && body.onGround() && body.fireImmune() == false && level().getBlockState(body.blockPosition()).canBeReplaced() && time % 7 == 0) {
			doing = "fire";
			splash(body.blockPosition());
			return true;
		}
		if (breathe() || stoke()) return true;
		douse();
		return fumes() || bang();
	}

	/** Whatever is about to blow up: away from it. */
	private boolean bang() {
		Vec3 from = null;
		LivingEntity foe = target;
		net.minecraft.world.entity.monster.Creeper creeper = null;
		int fuse = 99;
		for (var e : level().getEntities(body, body.getBoundingBox().inflate(6.5, 4, 6.5))) {
			boolean soon = e instanceof net.minecraft.world.entity.item.PrimedTnt t && t.getFuse() < (skill > 1 ? 36 : skill > 0 ? 46 : 60) || e instanceof net.minecraft.world.entity.monster.Creeper c && c.getSwellDir() > 0 && c.distanceTo(body) < 5.5
					|| e instanceof net.minecraft.world.entity.vehicle.minecart.MinecartTNT m && m.isPrimed()
					|| e instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal && foe != null && foe.distanceTo(e) < 6 && Math.abs(e.getY() - body.getY()) < 3;
			if (soon && (from == null || e.position().distanceTo(body.position()) < from.distanceTo(body.position()))) {
				from = e.position();
				fuse = e instanceof net.minecraft.world.entity.item.PrimedTnt t ? t.getFuse() : 99;
				creeper = e instanceof net.minecraft.world.entity.monster.Creeper c ? c : null;
			}
		}
		// A bed outside of the overworld is a bomb, and so is an anchor inside of it.
		if (from == null && foe != null && foe.level() == body.level() && foe.distanceTo(body) < 6) {
			boolean over = Lane.kind(level()) == Level.OVERWORLD;
			for (BlockPos p : BlockPos.betweenClosed(foe.blockPosition().offset(-3, -2, -3), foe.blockPosition().offset(3, 2, 3))) {
				BlockState b = level().getBlockState(p);
				if (!(!over && b.is(net.minecraft.tags.BlockTags.BEDS)) && !(!nether() && b.is(Blocks.RESPAWN_ANCHOR))) continue;
				if (Vec3.atCenterOf(p).distanceTo(body.position()) < 6 && !tricks.mine(p)) from = Vec3.atCenterOf(p);
			}
		}
		if (from == null || tricks.bombing()) return false;
		if (creeper != null && holds(creeper)) return true;
		if (slips > 0) {
			// It takes a moment until it has sunk in.
			if (alarmed < time - 10) alarm = time + (skill > 1 ? 1 : skill > 0 ? 3 : 4) + (int) (random.nextInt(9) * slips);
			alarmed = time;
			if (time < alarm) return false;
		}
		doing = "bang";
		if (skill > 0 && fuse < 12 && body.getOffhandItem().is(Items.SHIELD) && !body.isInWater()) {
			// Too late to run. A shield stops this too, if one looks at it.
			if (!body.isUsingItem()) body.startUsingItem(InteractionHand.OFF_HAND);
			path = List.of();
			quick = true;
			look(from.add(0, 0.5, 0));
			return true;
		}
		away(from);
		return true;
	}

	/** Stops a creeper with the shield, like everybody who has one and does not panic. */
	private boolean holds(net.minecraft.world.entity.monster.Creeper creeper) {
		if (purse == null || !body.getOffhandItem().is(Items.SHIELD) || body.isInWater() || time < stunned) return false;
		if (creeper.getId() != blocked) {
			if (random.nextDouble() > new double[]{0.25, 0.7, 0.97, 1}[skill + 1]) return false;
			blocked = creeper.getId();
			stopMining();
		}
		doing = "shield";
		path = List.of();
		quick = true;
		look(creeper.getEyePosition().add(0, -0.4, 0));
		if (!body.isUsingItem()) body.startUsingItem(InteractionHand.OFF_HAND);
		block = 3;
		return true;
	}

	/** Runs, but not over an edge. */
	private void away(Vec3 from) {
		path = List.of();
		stopMining();
		Vec3 out = body.position().subtract(from).multiply(1, 0, 1), away = out.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : out.normalize();
		for (int turn : new int[]{0, 40, -40, 80, -80, 130, -130, 180}) {
			Vec3 way = away.yRot((float) Math.toRadians(turn));
			if (!safe(body.position().add(way.scale(2.5)))) continue;
			dir = way;
			break;
		}
		if (dir == null && skill > 0) {
			// On his own bridge: back the way he came.
			double most = 0.2;
			for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
				Vec3 way = side.getUnitVec3(), middle = Vec3.atBottomCenterOf(body.blockPosition());
				double good = way.dot(away) + 1.2;
				if (good <= most || !floor(body.blockPosition().relative(side).below()) || !floor(body.blockPosition().relative(side, 2).below())) continue;
				most = good;
				dir = middle.add(way.scale(1.5)).subtract(body.position());
			}
		}
		if (dir == null) dir = away;
		look(body.getEyePosition().add(dir.scale(5)));
		sprint = true;
		jump = body.horizontalCollision || body.isInWater();
	}

	/** Nobody stays in the breath of a dragon, or walks into it because somebody waits on the other side. */
	private boolean fumes() {
		if (body.isInWater() || !body.onGround()) return false;
		net.minecraft.world.entity.AreaEffectCloud worst = null;
		for (var c : level().getEntitiesOfClass(net.minecraft.world.entity.AreaEffectCloud.class, body.getBoundingBox().inflate(7, 1.5, 7))) {
			double in = c.getRadius() + 0.8 - c.position().subtract(body.position()).horizontalDistance();
			if (in > 0 && (worst == null || c.getRadius() > worst.getRadius())) worst = c;
		}
		if (worst == null) return false;
		doing = "fumes";
		away(worst.position());
		return true;
	}

	/** Fire around his feet goes out when somebody hits it. */
	private void douse() {
		if (!dig || skill == 0 || body.isInLava() || time % (skill > 1 ? 3 : 7) != 0) return;
		for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(body.getX() - 0.45, body.getY(), body.getZ() - 0.45), BlockPos.containing(body.getX() + 0.45, body.getY() + 1, body.getZ() + 0.45))) {
			if (!level().getBlockState(p).is(net.minecraft.tags.BlockTags.FIRE)) continue;
			swing();
			hands.take(level(), p.immutable());
			return;
		}
	}

	/** Digs himself out of powder snow before it freezes him. */
	private boolean powder() {
		BlockPos feet = body.blockPosition();
		if (!dig) return false;
		for (BlockPos p : List.of(feet.above(), feet)) {
			BlockState s = level().getBlockState(p);
			if (!s.is(Blocks.POWDER_SNOW)) continue;
			mine(p, s);
			return true;
		}
		return false;
	}

	/** Ticks spent on nothing but coming up for air, until somebody sets it back. */
	public int gasped;
	/** Rather goes round than through the water. */
	public boolean dry;

	/** Watches his air and goes up in time, by the shortest way through the water. Stays up until his lungs are full again. */
	private boolean breathe() {
		if (!body.isInWater()) {
			gasping = false;
			return false;
		}
		int air = body.getAirSupply();
		if (gasping && air >= body.getMaxAirSupply() - 40) gasping = false;
		if (body.isUnderWater() && !gasping && time % 5 == 0 && air < 200) {
			upward = surface();
			// Shut in, it takes a while to dig a way up.
			gasping = air < (upward.isEmpty() ? 200 : 50 + upward.size() * 9);
		}
		if (!gasping) return false;
		gasped++;
		doing = "air";
		think = 0;
		path = List.of();
		if (!body.isUnderWater()) {
			// Head out, treading water.
			jump = true;
			look(body.getEyePosition().add(body.getLookAngle().multiply(1, 0, 1)));
			return true;
		}
		if (time % 5 == 0) upward = surface();
		BlockPos head = BlockPos.containing(body.getEyePosition());
		if (upward.isEmpty()) {
			// Shut in: through the ceiling.
			jump = true;
			BlockPos lid = null;
			// Or whatever else it is that his head and his shoulders are stuck under.
			for (BlockPos p : BlockPos.betweenClosed(body.getBoundingBox().expandTowards(0, 0.4, 0))) if (p.getY() > head.getY() && Route.top(level(), p, level().getBlockState(p)) > 0 && level().getBlockState(p).getDestroySpeed(level(), p) >= 0) lid = p.immutable();
			if (dig && lid != null) mine(lid, level().getBlockState(lid));
			else dir = Vec3.atBottomCenterOf(head).subtract(body.position()).multiply(1, 0, 1);
			if (dir != null && dir.length() < 0.08) dir = null;
			doing = "air";
			return true;
		}
		BlockPos next = upward.get(Math.min(1, upward.size() - 1));
		if (body.position().distanceTo(lungs) > 0.35) {
			lungs = body.position();
			trapped = 0;
		} else trapped++;
		if (trapped > 24 && dig) {
			// His shoulders are wider than the gap. Whatever is in the way goes.
			List<BlockPos> way = new ArrayList<>(List.of(upward.getFirst(), upward.getFirst().below(), head.above(), next, next.below()));
			Vec3 on = Vec3.atCenterOf(next).subtract(body.position()).multiply(1, 0, 1);
			for (BlockPos p : BlockPos.betweenClosed(body.getBoundingBox().expandTowards(on.lengthSqr() < 0.01 ? new Vec3(0, 0.4, 0) : on.normalize().scale(0.3).add(0, 0.2, 0)))) way.add(p.immutable());
			for (BlockPos p : way) {
				BlockState s = level().getBlockState(p);
				if (Route.top(level(), p, s) == 0 || s.getDestroySpeed(level(), p) < 0) continue;
				mine(p, s);
				doing = "air";
				jump = true;
				return true;
			}
		}
		// First into the middle of the shaft, then up.
		dir = Vec3.atCenterOf(trapped > 8 && upward.getFirst().getY() > head.getY() ? head : next).subtract(body.position()).multiply(1, 0, 1);
		if (dir.length() < 0.08) dir = null;
		// Hanging on an edge with his feet he comes up a little, every other second.
		jump = next.getY() >= head.getY() || trapped > 8 && trapped % 40 < 24;
		look(Vec3.atCenterOf(upward.get(Math.min(3, upward.size() - 1))).add(0, 0.5, 0));
		return true;
	}

	/** The way from his head through the water to the next breath of air. */
	private List<BlockPos> surface() {
		BlockPos head = BlockPos.containing(body.getEyePosition());
		java.util.Map<BlockPos, BlockPos> from = new java.util.HashMap<>();
		Deque<BlockPos> open = new ArrayDeque<>();
		from.put(head, head);
		open.add(head);
		while (!open.isEmpty() && from.size() < 1200) {
			BlockPos p = open.poll();
			for (var d : UPWARD) {
				BlockPos q = p.relative(d);
				// Feet need room as well.
				if (from.containsKey(q) || !level().hasChunkAt(q) || !empty(q) || d != net.minecraft.core.Direction.UP && !empty(q.below())) continue;
				from.put(q, p);
				if (level().getFluidState(q).isEmpty()) {
					List<BlockPos> way = new ArrayList<>();
					for (BlockPos b = q; !b.equals(head); b = from.get(b)) way.addFirst(b);
					return way;
				}
				open.add(q);
			}
		}
		return List.of();
	}

	private int splashed = -999;

	/** Lava right beside him or under him. */
	private boolean hot() {
		if (body.isInLava()) return true;
		for (BlockPos p : BlockPos.betweenClosed(body.getBoundingBox().inflate(0.7, 0.3, 0.7))) if (level().getFluidState(p).is(FluidTags.LAVA)) return true;
		return false;
	}

	private Vec3 shore() {
		Vec3 best = null;
		double least = 1e9;
		BlockPos me = body.blockPosition();
		for (BlockPos p : BlockPos.betweenClosed(me.offset(-7, -1, -7), me.offset(7, 3, 7))) {
			double d = p.distSqr(me);
			if (d >= least || !floor(p.below()) || !empty(p) || !empty(p.above())) continue;
			least = d;
			best = Vec3.atBottomCenterOf(p);
		}
		return best;
	}

	public boolean empty(BlockPos pos) {
		BlockState s = level().getBlockState(pos);
		return Route.top(level(), pos, s) == 0 && !Route.nasty(s);
	}

	/** Where he comes down: the free block on top of the highest thing under his feet. Null for water or nothing at all. */
	private BlockPos landing() {
		AABB b = body.getBoundingBox();
		BlockPos best = null;
		for (int i = 0; i < 4; i++) {
			int x = Mth.floor(i % 2 == 0 ? b.minX : b.maxX), z = Mth.floor(i < 2 ? b.minZ : b.maxZ);
			for (int y = Mth.floor(b.minY + 0.01); y > b.minY - 60 && y > level().getMinY(); y--) {
				BlockPos p = new BlockPos(x, y, z);
				if (best != null && y < best.getY()) break;
				BlockState s = level().getBlockState(p);
				if (Route.carries(s)) return null;
				if (Route.top(level(), p, s) == 0) continue;
				if (best == null || p.above().getY() > best.getY()) best = p.above();
				break;
			}
		}
		return best;
	}

	private boolean grip;
	private int grips, slipped = -99;

	/** Slipped off an edge: a block against the wall next to him, right under his feet, before it goes really deep. */
	private boolean wall() {
		if (purse == null || skill < 1 || blocks < 1 || toss != null || body.fallDistance < 0.5) return false;
		if (slipped < time - 2) {
			grip = random.nextDouble() < new double[]{0, 0.4, 0.75, 0.93}[Math.min(3, skill)];
			grips = time + new int[]{0, 7, 4, 2}[Math.min(3, skill)];
		}
		slipped = time;
		if (!grip || time < grips || body.fallDistance > 9) return false;
		Vec3 v = body.getDeltaMovement();
		// Not when he comes down on something anyway.
		if (below(body.position().add(v.multiply(2, 0, 2)))) return false;
		AABB b = body.getBoundingBox();
		double low = b.minY + v.y * 0.5;
		for (int i = 0; i < 5; i++) {
			BlockPos p = i == 0 ? BlockPos.containing(body.getX(), low - 1, body.getZ()) : BlockPos.containing(i % 2 == 0 ? b.minX : b.maxX, low - 1, i < 3 ? b.minZ : b.maxZ);
			if (!level().getBlockState(p).canBeReplaced()) continue;
			boolean holds = false;
			for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) holds |= level().getBlockState(p.relative(d)).isFaceSturdy(level(), p.relative(d), d.getOpposite());
			if (!holds) continue;
			doing = "clutch block";
			quick = brave = true;
			look(Vec3.atCenterOf(p));
			hold(new ItemStack(material.getBlock()));
			place(p, material);
			used(material.getBlock().asItem(), 1);
			blocks--;
			dir = Vec3.atBottomCenterOf(p).subtract(body.position()).multiply(1, 0, 1);
			path = List.of();
			grip = false;
			return true;
		}
		return chain(v);
	}

	/** Knocked away too far for that. One block after the other out from the edge, until the last one is under his feet. */
	private boolean chain(Vec3 v) {
		if (skill < 2) return false;
		Vec3 at = body.position();
		Vec3 eye = body.getEyePosition();
		double fall = v.y;
		for (int k = 1; k <= 4; k++) {
			at = at.add(v.x, fall, v.z);
			fall = (fall - 0.08) * 0.98;
			BlockPos goal = BlockPos.containing(at.x, at.y - 0.9, at.z);
			if (!level().getBlockState(goal).canBeReplaced() || new AABB(goal).intersects(body.getBoundingBox())) continue;
			// From there back to something it can stick to, one step for every tick that is left.
			java.util.Set<BlockPos> seen = new java.util.HashSet<>(List.of(goal));
			List<BlockPos> ring = List.of(goal);
			for (int n = 1; n <= Math.min(k, blocks) && !ring.isEmpty(); n++) {
				List<BlockPos> next = new ArrayList<>();
				BlockPos best = null;
				for (BlockPos p : ring) {
					if (Vec3.atCenterOf(p).distanceTo(eye) > 4.8) continue;
					for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
						BlockPos q = p.relative(d);
						if (level().getBlockState(q).isFaceSturdy(level(), q, d.getOpposite())) best = p;
						else if (level().getBlockState(q).canBeReplaced() && !new AABB(q).intersects(body.getBoundingBox()) && seen.add(q)) next.add(q);
					}
				}
				if (best != null) {
					doing = "clutch block";
					quick = brave = true;
					look(Vec3.atCenterOf(best));
					hold(new ItemStack(material.getBlock()));
					place(best, material);
					used(material.getBlock().asItem(), 1);
					blocks--;
					dir = Vec3.atBottomCenterOf(goal).subtract(body.position()).multiply(1, 0, 1);
					path = List.of();
					if (n == 1) grip = false;
					return true;
				}
				ring = next;
			}
		}
		return false;
	}

	/** Water at the feet in the last moment, and up with it again. In the nether it is vines. */
	private boolean falling() {
		double down = body.getDeltaMovement().y;
		if (body.onGround() || body.isInWater() || body.onClimbable() || body.isPassenger() || down > -0.3 || !saves() && purse == null) return false;
		if (wall()) return true;
		BlockPos to = landing();
		if (to == null) return tricks.rescue();
		double high = body.getY() - to.getY();
		if (fell < time - 2) tricks.fresh();
		if (tricks.soft(to)) {
			fell = time;
			brave = true;
			Vec3 middle = Vec3.atBottomCenterOf(to);
			if (body.position().subtract(middle).horizontalDistance() > 0.15) dir = middle.subtract(body.position());
			return true;
		}
		if (!saves() && !tricks.ready(to, high)) return body.fallDistance + high > 5 && tricks.steer(to, high);
		if (body.fallDistance + high < (body.getHealth() > 13 ? 4.6 : 3.6)) return false;
		if (fell < time - 2) late = random.nextDouble() < slips * Math.min(0.26, 0.05 + (body.fallDistance + high) * 0.006);
		if (fell < time - 2) showed = false;
		fell = time;
		if (toss == null && tricks.dive(high)) return true;
		if (toss == null && tricks.clutch(to, high, down, saves(), late)) return true;
		doing = "mlg";
		if (show(high, down)) {
			quick = brave = true;
			Vec3 middle = Vec3.atBottomCenterOf(to);
			if (body.position().subtract(middle).horizontalDistance() > 0.2) dir = middle.subtract(body.position());
			return true;
		}
		hold(new ItemStack(nether() ? Items.TWISTING_VINES : Items.WATER_BUCKET));
		quick = true;
		brave = true;
		Vec3 middle = Vec3.atBottomCenterOf(to);
		look(high > 14 ? middle : new Vec3(body.getX(), to.getY() - 1, body.getZ()));
		if (body.position().subtract(middle).horizontalDistance() > 0.2 && high > 1) dir = middle.subtract(body.position());
		double next = (down - 0.08) * 0.98;
		if (late) {
			// He clicks, only a moment too late. That happens to the best.
			if (high + next <= 0.3) swing();
		} else if (high <= 2.9 && body.getXRot() > 55 || high + next <= 0.3) splash(to);
		return true;
	}

	/** Whoever has time on the way down throws the bucket up, catches it again and lands with it all the same. @return true while it is in the air */
	private boolean show(double high, double down) {
		if (toss != null) {
			if (!toss.isAlive()) toss = null;
			else if (++tossed >= airtime || high < 5) snatch();
			else {
				double now = tossed / (double) airtime, next = (tossed + 1) / (double) airtime, tall = airtime > 13 ? 2.6 : 1.7;
				Vec3 hand = body.position().add(body.getLookAngle().multiply(1, 0, 1).normalize().scale(0.55)).add(0, 1.1 + Math.sin(Math.PI * next) * tall, 0);
				// Where he will be one tick later. The game pulls it down a little by itself.
				toss.setDeltaMovement(hand.add(body.getDeltaMovement()).subtract(toss.position()).add(0, 0.04, 0));
				toss.needsSync = true;
				look(hand);
				hold(ItemStack.EMPTY);
				return true;
			}
			return false;
		}
		if (skill < 2 || showed || nether() || late || purse != null && !bucket) return false;
		// Counts how long he still has.
		int ticks = 0;
		for (double v = down, way = 0; ticks < 40; ticks++) {
			v = (v - 0.08) * 0.98;
			way -= v;
			if (way > high - 4.5) break;
		}
		if (ticks < 9) return false;
		showed = true;
		airtime = Math.min(18, ticks);
		tossed = 0;
		toss = new net.minecraft.world.entity.item.ItemEntity(level(), body.getX(), body.getY() + 1.2, body.getZ(), new ItemStack(Items.WATER_BUCKET), 0, down + 0.3, 0);
		toss.setNeverPickUp();
		toss.noPhysics = true;
		level().addFreshEntity(toss);
		noise(body.blockPosition(), SoundEvents.SNOWBALL_THROW, 0.6F, 0.8F);
		swing();
		hold(ItemStack.EMPTY);
		return true;
	}

	private void snatch() {
		if (toss == null) return;
		if (toss.isAlive()) {
			if (body.isAlive()) {
				body.take(toss, 1);
				noise(body.blockPosition(), SoundEvents.ITEM_PICKUP, 0.4F, 1.4F);
			}
			toss.discard();
		}
		toss = null;
	}

	/** Leaves the world. */
	public void quit() {
		stopMining();
		if (toss != null) toss.discard();
		toss = null;
		habits.grab();
		tricks.quit();
	}

	/** Has something with him that catches a fall in this world. */
	private boolean saves() {
		return bucket && (vines || !nether());
	}

	void used(net.minecraft.world.item.Item item, int amount) {
		if (purse != null) purse.use(item, amount);
	}

	private void splash(BlockPos pos) {
		if (!level().getBlockState(pos).canBeReplaced()) return;
		boolean vine = nether();
		hold(new ItemStack(vine ? Items.TWISTING_VINES : Items.WATER_BUCKET));
		level().setBlock(pos, vine ? Blocks.TWISTING_VINES.defaultBlockState() : Blocks.WATER.defaultBlockState(), 3);
		noise(pos, vine ? Agent.named("block.weeping_vines.place") : SoundEvents.BUCKET_EMPTY, 1, 1);
		swing();
		if (!vine) {
			hold(new ItemStack(Items.BUCKET));
			used(Items.WATER_BUCKET, 1);
			used(Items.BUCKET, -1);
		}
		if (body instanceof Puppet p) p.caught = true;
		scoop = pos.immutable();
		splashed = time;
		scooping = 7 + random.nextInt(6);
		soaked = 30;
	}

	// ------------------------------------------------------------------ what takes a while

	private boolean busy(boolean hurt) {
		double far = target == null ? 1e9 : target.distanceTo(body);
		if (party > 0) {
			doing = "party";
			party--;
			sneak = party / 4 % 2 == 0;
			look(body.getEyePosition().add(body.getLookAngle().multiply(1, 0, 1)).add(0, -0.7, 0));
			return true;
		}
		if (!walls.isEmpty()) {
			wall(hurt);
			return true;
		}
		if (eating >= 0) {
			eat(far);
			return true;
		}
		if (draw >= 0) {
			shoot(far);
			return true;
		}
		if (packed != null && body.onGround() && (packing > 0 || far > 14) && !hurt) {
			// Stands there with the inventory open. Looks nowhere, moves nothing.
			doing = "pack";
			if (packing++ < 16 + 6) return true;
			packing = 0;
			packed.run();
			packed = null;
			think = 5;
			return true;
		}
		packing = 0;
		if (think > 0 && body.onGround() && !safe(body.position().add(body.getDeltaMovement().multiply(1, 0, 1).scale(6)))) think = 0;
		if (think > 0) {
			doing = "think";
			think--;
			if (target != null && far < 8) look(eyes(target));
			return true;
		}
		return false;
	}

	/** Eats until nothing hurts any more. */
	public void feed() {
		if (food.isEmpty() || eating >= 0 || hungry >= 20 || full > 0 && hungry >= 18 && !burns() || body.getHealth() >= body.getMaxHealth() || !body.onGround()) return;
		bite();
	}

	/** On fire, and no water anywhere that would put it out. */
	private boolean burns() {
		return purse != null && body.isOnFire() && body.getRemainingFireTicks() > 40 && (nether() || !bucket);
	}

	/** Fifteen seconds of fire cost three quarters of his life. A full stomach heals as fast as it burns, so he eats at once. */
	private boolean stoke() {
		if (!burns() || skill < 1 || eating >= 0 || food.isEmpty() || hungry >= 20 || body.getHealth() > 18 || !body.onGround() || body.isInLava()) return false;
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(3.5, 2, 3.5), e -> e != body && e.isAlive() && e instanceof Mob m && m.getTarget() == body)) if (sees(e)) return false;
		stopMining();
		bite();
		return true;
	}

	/** Eats when he needs it, for somebody who has other things on his mind. @return true once he has begun */
	public boolean snack() {
		if (food.isEmpty() || eating >= 0 || !body.onGround() || body.isInWater()) return false;
		if (hungry >= 13 && (full > 0 || body.getHealth() > body.getMaxHealth() * 0.7)) return false;
		// Nobody has his lunch in front of somebody who is hitting him.
		if (purse != null && pressed()) return false;
		stopMining();
		bite();
		return true;
	}

	/** Stops chewing. What he has bitten into stays his. */
	void spit() {
		if (eating < 0) return;
		body.stopUsingItem();
		food.addFirst(meal);
		used(meal.getItem(), -1);
		eating = -1;
	}

	/** Somebody with a sword or a bow has him in sight. */
	private boolean pressed() {
		if (time != looked) {
			looked = time;
			pressed = !level().getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(14, 6, 14), m -> m.isAlive() && m.getTarget() == body && (m.distanceTo(body) < 7 || m instanceof net.minecraft.world.entity.monster.RangedAttackMob) && sees(m)).isEmpty();
		}
		return pressed;
	}

	private int looked = -1;
	private boolean pressed;

	/** Somebody has pointed a beast out to him before it bites. */
	public void beware(Mob mob) {
		if (mad != null) return;
		mad = mob;
		angry = 60;
	}

	/** Has his hands full with a beast. */
	public boolean defends() {
		return mad != null;
	}

	private void act() {
		LivingEntity foe = foe();
		if (inside > 0 && --inside == 0) path = List.of();
		if (chore != null && (mad == null || calm)) {
			chore.run();
			return;
		}
		if (foe == null) {
			if (goal != null && body.position().distanceTo(goal) > near) travel(goal, near, null);
			else idle();
			return;
		}
		double far = foe.distanceTo(body);
		boolean sees = sees(foe);
		if (fights) {
			boolean pounces = sees && purse != null && habits.pounces(foe);
			// Some days he runs early, some days he thinks he can still win this.
			if (slips > 0 && time % 500 == 0) nerve = skill > 0 ? 0.4 : 0.22 + random.nextDouble() * 0.33;
			// Whoever is just having lunch himself does not get the time to finish it.
			boolean weak = body.getHealth() < body.getMaxHealth() * (pounces ? 0.3 : nerve), peckish = hungry < 15 || body.getHealth() < body.getMaxHealth() * 0.75;
			if (!food.isEmpty() && inside == 0 && body.onGround()) {
				if ((weak || peckish && full == 0) && sees && far > (skill > 0 ? 3.5 : 6) && (time - shot < 140 || skill > 0 && aims(foe)) && time > hidden && blocks > 2) {
					// Nobody eats in front of a bow. Two blocks in between do.
					hidden = time + (skill > 0 ? 25 : 60);
					Vec3 to = foe.position().subtract(body.position());
					net.minecraft.core.Direction front = net.minecraft.core.Direction.getApproximateNearest(to.x, 0, to.z);
					for (int y = 0; y < 2; y++) if (level().getBlockState(body.blockPosition().relative(front).above(y)).canBeReplaced()) walls.add(body.blockPosition().relative(front).above(y));
					if (skill > 0) {
						// And one beside it, for the one who runs around it.
						BlockPos beside = body.blockPosition().relative(to.dot(front.getClockWise().getUnitVec3()) > 0 ? front.getClockWise() : front.getCounterClockWise());
						for (int y = 0; y < 2; y++) if (level().getBlockState(beside.above(y)).canBeReplaced()) walls.add(beside.above(y));
					}
					pause = skill > 0 ? 1 : 3;
					if (!walls.isEmpty()) return;
				}
				if (weak && boxes > 0 && blocks > 9 && far < 10) {
					boxIn(foe);
					return;
				}
				if (weak && (far > 5 || !sees) || peckish && full == 0 && (far > 22 || !sees && far > 9) || weak && random.nextInt(60) == 0) {
					bite();
					return;
				}
			}
			if (weak && !food.isEmpty() && retreat == 0 && random.nextInt(14) == 0) retreat = 24 + random.nextInt(20);
			if (!bow.isEmpty() && arrows > 0 && sees && far > 8 && far < 36 && time > shots && (Math.abs(foe.getY() - body.getY()) > 3 || pounces && far > 11 || random.nextInt(skill > 1 ? 8 : marksman ? 14 : skill > 0 ? 22 : 50) == 0) && body.onGround() && (skill < 1 || free(foe))) {
				draw = 0;
				shoot(far);
				return;
			}
			if (pearls > 0 && sees && far > 14 && far < (skill > 0 ? 52 : 40) && body.onGround() && (skill < 1 ? random.nextInt(70) == 0 : time > pearled && body.getHealth() > 9 && random.nextInt(skill > 1 ? 8 : 30) == 0)) {
				pearl(foe, far);
				return;
			}
			if (tricks.act(foe, far, sees)) return;
			// A window or a fence between the two: he sees him but has to find a way around.
			boolean below = foe.getY() - body.getY() > 1.1;
			if (detour > 0) detour = !below && sees && far < 3 ? 0 : detour - 1;
			else if (sees && far < 4.4 && body.horizontalCollision && retreat == 0 && (far > 3.1 || below && body.onGround())) {
				// Hopping at a wall that is too high counts for more.
				barred += below ? 8 : 1;
				if (barred > 14) {
					barred = 0;
					detour = 90;
				}
			} else if (time % 4 == 0 && barred > 0) barred--;
			// Almost there, and one block of nothing in between: that one gets bridged too.
			Vec3 on = foe.position().subtract(body.position()).multiply(1, 0, 1).normalize();
			if (detour == 0 && sees && far > 2.7 && far < 4.4 && body.onGround() && !safe(body.position().add(on.scale(0.9)))) {
				if (++gap > 24) {
					gap = 0;
					detour = 60;
				}
			} else if (gap > 0) gap--;
			boolean window = far > 2.6 && retreat == 0 && dig && window() != null;
			if (detour == 0 && !window && sees && far < 4.4 && Math.abs(foe.getY() - body.getY()) < 2.4 || retreat > 0 && far < 14) {
				fight(foe, far, sees);
				return;
			}
			retreat = 0;
		}
		travel(foe.position(), fights ? 1.6 : 1.2, foe);
	}

	private LivingEntity foe() {
		if (angry > 0) angry--;
		if (mad != null && (angry == 0 || !mad.isAlive() || mad.distanceTo(body) > 12 || mad.level() != body.level() || target != null && target.distanceTo(body) < 5)) mad = null;
		return mad != null && !calm ? mad : target != null && target.isAlive() && target.level() == body.level() ? target : null;
	}

	private void idle() {
		doing = "idle";
		path = List.of();
		if (time % 90 == 0 || wishYaw == 0) if (random.nextInt(3) != 0) {
			wishYaw = body.getYHeadRot() + random.nextInt(90) - 45;
			wishPitch = random.nextInt(18) - 4;
		}
		looking = true;
		rest();
	}

	// ------------------------------------------------------------------ eating

	private void bite() {
		food.sort((a, b) -> Integer.compare(worth(b), worth(a)));
		// The good apples are for bad times.
		int index = body.getHealth() > 9 ? food.size() - 1 : 0;
		// The best there is short of an apple when it has to be quick.
		if (burns() && body.getHealth() > 6) for (int i = food.size() - 1; i >= 0; i--) if (worth(food.get(i)) < 50) index = i;
		meal = food.get(index).copyWithCount(1);
		food.get(index).shrink(1);
		if (food.get(index).isEmpty()) food.remove(index);
		body.stopUsingItem();
		block = 0;
		used(meal.getItem(), 1);
		hold(meal);
		body.startUsingItem(InteractionHand.MAIN_HAND);
		eating = meal.getUseDuration(body) + 4;
	}

	private static int worth(ItemStack s) {
		return s.is(Items.ENCHANTED_GOLDEN_APPLE) ? 100 : s.is(Items.GOLDEN_APPLE) ? 50 : s.has(DataComponents.FOOD) ? s.get(DataComponents.FOOD).nutrition() : 0;
	}

	private void eat(double far) {
		doing = "eat";
		LivingEntity foe = foe();
		if (foe != null) {
			if (far < 24) look(eyes(foe));
			// Backs off while chewing.
			if (inside <= 0 && far < 10 && (skill < 1 || far < 5 || sees(foe))) dir = body.position().subtract(foe.position());
			else if (inside <= 0 && far > 20) dir = foe.position().subtract(body.position());
		}
		if (purse != null && stings && eating > 9 && body.getHealth() < 12 && !(burns() && (foe == null || far > 5))) {
			// He chokes on it. First of all he has to get out of there.
			spit();
			rest();
			return;
		}
		if (--eating > 0) return;
		eating = -1;
		var value = meal.get(DataComponents.FOOD);
		int points = value == null ? 4 : value.nutrition();
		hungry = Math.min(20, hungry + points);
		full = Math.min(8, 2 + points / 2);
		noise(body.blockPosition(), SoundEvents.PLAYER_BURP, 0.5F, 0.9F + random.nextFloat() * 0.1F);
		if (body.isUsingItem()) body.stopUsingItem();
		rest();
		inside = Math.min(inside, 20);
	}

	/** Two high all around and a lid: first the side the other one comes from. */
	private void boxIn(LivingEntity foe) {
		boxes--;
		BlockPos feet = body.blockPosition();
		Vec3 to = foe.position().subtract(body.position());
		List<net.minecraft.core.Direction> sides = new ArrayList<>(net.minecraft.core.Direction.Plane.HORIZONTAL.stream().toList());
		sides.sort((a, b) -> Double.compare(to.dot(b.getUnitVec3()), to.dot(a.getUnitVec3())));
		for (var s : sides) for (int y = 0; y < 2; y++) if (level().getBlockState(feet.relative(s).above(y)).canBeReplaced()) walls.add(feet.relative(s).above(y));
		if (level().getBlockState(feet.above(2)).canBeReplaced()) walls.add(feet.above(2));
		pause = 5;
	}

	private void wall(boolean hurt) {
		doing = "wall";
		BlockPos next = walls.getFirst();
		if (hurt && random.nextInt(skill > 1 ? 12 : 5) < (skill > 0 ? 1 : 2) || body.distanceToSqr(Vec3.atBottomCenterOf(next)) > 9 || blocks <= 0) {
			walls.clear();
			retreat = 12;
			return;
		}
		hold(new ItemStack(material.getBlock()));
		Vec3 middle = Vec3.atBottomCenterOf(body.blockPosition());
		if (body.position().subtract(middle).horizontalDistance() > 0.15) dir = middle.subtract(body.position());
		sneak = true;
		quick = true;
		look(Vec3.atCenterOf(next).add(0, -0.35, 0));
		if (--pause > 0) return;
		boolean blocked = !level().getEntitiesOfClass(LivingEntity.class, new AABB(next), LivingEntity::isAlive).isEmpty();
		if (blocked && pause > (skill > 0 ? -3 : -20)) return;
		walls.removeFirst();
		if (!blocked) put(next);
		pause = walls.isEmpty() ? 0 : walls.getFirst().getX() == next.getX() && walls.getFirst().getZ() == next.getZ() ? skill > 0 ? 2 : 3 + random.nextInt(3) : skill > 0 ? 3 : 5 + random.nextInt(5);
		if (!walls.isEmpty()) return;
		inside = 160;
		if (!food.isEmpty()) bite();
	}

	// ------------------------------------------------------------------ fighting

	private Vec3 eyes(LivingEntity foe) {
		return foe.getEyePosition();
	}

	/** Where he thinks the other one is. His eyes and hands are a few ticks behind, and he guesses the rest. */
	Vec3 aim(LivingEntity foe) {
		Vec3 at = foe.position();
		if (skill > 1) at = at.add(foe.getKnownMovement().multiply(1, 0, 1).scale(0.5));
		else if (foe == target && seen.size() == 5) {
			Vec3 then = seen.stream().skip(skill > 0 ? 3 : 2).findFirst().orElse(at), first = seen.getFirst();
			at = then.add(then.subtract(first).scale(0.8));
		}
		if (time % 7 == 0) slip = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.7, random.nextGaussian()).scale(clumsy).scale(0.09 + 0.35 * foe.getKnownMovement().horizontalDistance());
		double y = Math.clamp(body.getEyeY() - 0.15, foe.getY() + Math.min(0.4, foe.getBbHeight() * 0.4), foe.getY() + Math.max(foe.getBbHeight() - 0.25, foe.getBbHeight() * 0.5));
		return new Vec3(at.x, y, at.z).add(slip);
	}

	private double delay() {
		double[] speed = {4};
		weapon.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if (attribute.is(Attributes.ATTACK_SPEED)) speed[0] += modifier.amount();
		});
		return 20 / Math.max(0.3, speed[0]);
	}

	/** What the item adds to a punch. */
	public static double damage(ItemStack stack) {
		double[] sum = {0};
		stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if (attribute.is(Attributes.ATTACK_DAMAGE)) sum[0] += modifier.amount();
		});
		return sum[0];
	}

	/** There is nothing but fire below, so he keeps away from the edge while he fights. */
	public boolean wary;
	private Vec3 shore = Vec3.ZERO;
	private int shored;

	/** Away from every place close by where it goes down for good. */
	private Vec3 inland() {
		if (time - shored < 3) return shore;
		shored = time;
		Vec3 sum = Vec3.ZERO;
		for (int i = 0; i < 8; i++) {
			Vec3 d = new Vec3(Math.cos(i * Math.PI / 4), 0, Math.sin(i * Math.PI / 4));
			for (double far = 1; far < 2.6; far += 0.7) {
				BlockPos p = BlockPos.containing(body.position().add(d.scale(far)));
				boolean deep = !floor(p);
				for (int k = 1; k < 7 && deep; k++) deep = !floor(p.below(k));
				if (!deep) continue;
				sum = sum.subtract(d.scale(3 - far));
				break;
			}
		}
		return shore = sum.lengthSqr() < 0.01 ? Vec3.ZERO : sum.normalize();
	}

	private void fight(LivingEntity foe, double far, boolean sees) {
		doing = retreat > 0 ? "retreat" : "fight";
		path = List.of();
		stopMining();
		// An axe is the answer to a shield.
		boolean heavy = purse != null && skill >= 0 && opens && !axe.isEmpty() && damage(axe) > damage(weapon);
		ItemStack with = (foe.isBlocking() || heavy) && !axe.isEmpty() ? axe : weapon;
		hold(with);
		Vec3 way = foe.position().subtract(body.position()).multiply(1, 0, 1), to = way.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : way.normalize();
		Vec3 around = new Vec3(-to.z * side, 0, to.x * side);
		double charge = (time - lastHit) / delay();
		if (retreat > 0) {
			// Turns around and runs, with an eye on whoever is behind him.
			retreat--;
			dir = to.scale(-1).add(around.scale(0.35));
			if (retreat % 20 > 5) look(body.getEyePosition().add(dir.scale(6)));
			else look(eyes(foe));
			sprint = true;
			if (purse != null && lava && skill > 0 && far > 2.4 && far < 6 && sees && !(foe instanceof Mob) && body.onGround() && foe.getKnownMovement().horizontalDistance() > 0.12 && random.nextInt(skill > 1 ? 5 : 14) == 0) {
				// Whoever runs after him runs into something warm.
				BlockPos behind = BlockPos.containing(body.position().add(to.scale(1.7)));
				if (level().getBlockState(behind).canBeReplaced() && floor(behind.below())) {
					lava = false;
					used(Items.LAVA_BUCKET, 1);
					used(Items.BUCKET, -1);
					hold(new ItemStack(Items.LAVA_BUCKET));
					hands.put(level(), behind, Blocks.LAVA.defaultBlockState());
					noise(behind, SoundEvents.BUCKET_EMPTY_LAVA, 1, 1);
					swing();
				}
			}
			// Not over the edge, not even in a panic.
			boolean open = safe(body.position().add(dir.normalize().scale(4)));
			if (!open && time % 6 == 0) side = -side;
			jump = body.horizontalCollision || open && random.nextInt(18) == 0;
			if (retreat == 0 && !food.isEmpty() && body.getHealth() < 11) bite();
			return;
		}
		quick = true;
		look(aim(foe));
		if (foe instanceof Mob && parry()) {
			doing = "guard";
			dir = Vec3.ZERO;
			return;
		}
		if (purse != null && time - lastHit > 60 && time % 20 == 0) opener();
		shield(foe, far);
		if (skill > 0 && flint && block == 0 && time > burned && far < 4 && far > 1.8 && foe.onGround() && !foe.isOnFire() && !foe.isInWater() && charge < 0.6 && random.nextInt(skill > 1 ? 14 : 50) == 0 && level().getBlockState(foe.blockPosition()).isAir() && floor(foe.blockPosition().below())) {
			// Something warm for the feet.
			burned = time + 200;
			hold(new ItemStack(Items.FLINT_AND_STEEL));
			hands.put(level(), foe.blockPosition(), net.minecraft.world.level.block.BaseFireBlock.getState(level(), foe.blockPosition()));
			if (purse != null) purse.wear(flintstone, 1);
			noise(foe.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, 1, 1);
			swing();
			return;
		}
		if (lava && far < 4 && far > 2.2 && foe.onGround() && random.nextInt(skill > 1 ? 9 : skill > 0 ? 26 : 60) == 0 && level().getBlockState(foe.blockPosition()).canBeReplaced()) {
			lava = false;
			used(Items.LAVA_BUCKET, 1);
			used(Items.BUCKET, -1);
			hold(new ItemStack(Items.LAVA_BUCKET));
			hands.put(level(), foe.blockPosition(), Blocks.LAVA.defaultBlockState());
			noise(foe.blockPosition(), SoundEvents.BUCKET_EMPTY_LAVA, 1, 1);
			swing();
			retreat = 10;
			return;
		}
		double sideways = 0.75;
		if (purse != null) sideways = habits.strafe(stung);
		else if (random.nextInt(22) == 0) side = -side;
		if (skill < 1 && random.nextInt(skill < 0 ? 120 : 260) == 0) think = 4 + random.nextInt(skill < 0 ? 14 : 6);
		if (tap > 0) tap--;
		double flat = way.length();
		// In while the blow is ready, out while it is not.
		double forward = tap > 0 ? 0 : flat > 2.7 ? 1 : charge > 0.75 ? flat > 1.6 ? 1 : 0 : flat < 2.3 ? -1 : 0;
		// With nothing behind the other one a push is worth more than any blow.
		boolean brink = skill > 0 && !foe.isInWater() && !safe(foe.position().add(to.scale(1.8)));
		// Stays just out of reach until his own blow is ready.
		if (tap > 0 && pulls) forward = -1;
		if (skill > 0 && tap == 0) forward = brink || charge > (skill > 1 ? 0.62 : 0.7) || flat > 3.7 ? flat > 1.4 ? 1 : 0 : flat < 3.2 ? -1 : 0;
		// No dancing now. In, and on him until he has to let go of it.
		if (purse != null && habits.eager() && tap == 0) forward = flat > 1.6 ? 1 : 0;
		dir = to.scale(forward).add(around.scale(flat > 4 || brink ? 0.2 : sideways)).add(skill > 0 && !brink ? spread : Vec3.ZERO);
		if (bait(foe, to, around, flat)) return;
		sprint = forward > 0 && block == 0;
		double down = body.getDeltaMovement().y;
		if (skill > 0) {
			double left = delay() - (time - lastHit);
			if (body.onGround()) {
				if (body.horizontalCollision && foe.getY() > body.getY() - 0.5) jump = true;
				// Up now means coming down right when the arm is ready again.
				else if (crits && !brink && block == 0 && flat < 3.7 && left < 7 && left > -3) jump = true;
			}
		} else
		if (body.onGround()) {
			if (body.horizontalCollision && foe.getY() > body.getY() - 0.5) jump = true;
			else if (flat < 3.6 && charge > 0.5 && charge < 1.3 && random.nextInt(9) == 0) jump = true;
		}
		if (wary) {
			Vec3 back = inland();
			if (back != Vec3.ZERO) {
				dir = dir.scale(0.5).add(back.scale(1.6));
				if (body.onGround() && !body.horizontalCollision) jump = false;
				crits = false;
			}
		}
		boolean falls = !body.onGround() && down < 0 && !body.isInWater();
		// Waits for the way down, that hits harder.
		if (!body.onGround() && down > -0.05 && !body.isInWater() || block > 0) return;
		if (charge < (purse == null ? 0.93 : habits.itch()) || !sees) return;
		if (!points(foe, 3)) {
			// Swings at the air now and then.
			if (far < 4 && random.nextInt(14) == 0) {
				swing();
				lastHit = time - (int) (delay() * 0.5);
			}
			return;
		}
		if (random.nextDouble() < 0.33 * clumsy * habits.form()) return;
		hit(foe, falls, with);
		opens = false;
		// Knocking him back again and again keeps him from striking at all. The heavy blow is for whoever looks away or is nearly done.
		boolean easy = foe.getHealth() < 1.5 * (1 + damage(with)) * 0.7 || foe.getLookAngle().dot(body.getEyePosition().subtract(foe.getEyePosition()).normalize()) < 0.3;
		crits = skill > 1 ? easy || random.nextInt(8) == 0 : random.nextBoolean();
	}

	/** Whether his crosshair is on the other one. */
	boolean points(LivingEntity foe, double reach) {
		Vec3 eye = body.getEyePosition(), end = eye.add(body.getLookAngle().scale(reach));
		AABB box = foe.getBoundingBox().inflate(0.05);
		return box.contains(eye) || box.clip(eye, end).isPresent();
	}

	void hit(LivingEntity foe, boolean crit, ItemStack weapon) {
		boolean rush = body.isSprinting() && !crit;
		double early = purse == null || skill >= 0 ? 1 : ready();
		swing();
		lastHit = time + (skill > 1 ? 0 : random.nextInt(skill > 0 ? 2 : 4));
		DamageSource source = body.damageSources().mobAttack(body);
		float amount = (float) (1 + damage(weapon)) * (crit ? 1.5F : 1);
		if (early < 0.93) amount *= (float) (0.2 + early * early * 0.8);
		amount = EnchantmentHelper.modifyDamage(level(), weapon, foe, source, amount);
		// The game makes creatures stronger or weaker with the difficulty. He is meant to be a player.
		if (foe instanceof net.minecraft.world.entity.player.Player) amount *= level().getDifficulty() == Difficulty.HARD ? 1 / 1.5F : level().getDifficulty() == Difficulty.EASY ? 1.5F : 1;
		amount = limit.of(foe, (float) (amount * strength));
		if (foe.hurtServer(level(), source, amount)) {
			if (rush) foe.knockback(0.5, Mth.sin(body.getYRot() * Mth.DEG_TO_RAD), -Mth.cos(body.getYRot() * Mth.DEG_TO_RAD), source, amount);
			EnchantmentHelper.doPostAttackEffectsWithItemSource(level(), foe, source, weapon);
			if (purse != null) purse.wear(weapon, weapon.is(ItemTags.SWORDS) ? 1 : 2);
			noise(foe.blockPosition(), crit ? SoundEvents.PLAYER_ATTACK_CRIT : rush ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : SoundEvents.PLAYER_ATTACK_STRONG, 1, 1);
			if (crit) level().sendParticles(ParticleTypes.CRIT, foe.getX(), foe.getY() + 1.2, foe.getZ(), 14, 0.3, 0.4, 0.3, 0.3);
		} else noise(foe.blockPosition(), SoundEvents.PLAYER_ATTACK_NODAMAGE, 1, 1);
		// Lets go of W for a moment, so that the next blow throws again.
		tap = rush ? skill > 0 ? 2 : 2 + random.nextInt(4) : 0;
		if (purse == null || skill < 0) return;
		// Or pulls back right away, out of reach of the answer.
		pulls = random.nextInt(skill > 0 ? 2 : 4) == 0;
		if (pulls) tap = 3;
		// Sword and shield in turns: whoever hits back now hits wood.
		if (body.getOffhandItem().is(Items.SHIELD) && time >= stunned && foe.distanceTo(body) < 3.6 && random.nextInt(skill > 1 ? 2 : skill > 0 ? 3 : 6) == 0) {
			if (!body.isUsingItem()) body.startUsingItem(InteractionHand.OFF_HAND);
			block = Math.max(4, (int) delay() - 4);
		}
	}

	/** Somebody sits behind his shield and there is no axe for it. Pretends to strike, goes around him, and hits him when it comes down. */
	private boolean bait(LivingEntity foe, Vec3 to, Vec3 around, double flat) {
		if (purse == null || skill < 0 || !foe.isBlocking() || !axe.isEmpty()) {
			if (baited > 0) baited--;
			return false;
		}
		boolean open = foe.getLookAngle().multiply(1, 0, 1).normalize().dot(to) > 0.05;
		if (open || ++baited > 130) {
			if (baited > 170) baited = 0;
			return false;
		}
		doing = "bait";
		if (block > 0) {
			block = 0;
			body.stopUsingItem();
		}
		dir = around.add(to.scale(flat > 3 ? 0.6 : flat < 2.2 ? -0.5 : 0.1));
		sprint = flat > 3.4;
		if (time > feint) {
			// Nothing but air. The other one does not know that.
			feint = time + 14 + random.nextInt(22);
			swing();
			if (random.nextInt(3) == 0) side = -side;
		}
		return true;
	}

	/** A blow with something else than the arm: hurts as much as from a player, and it was him. */
	boolean harm(LivingEntity foe, ItemStack weapon, float amount) {
		DamageSource source = body.damageSources().mobAttack(body);
		amount = EnchantmentHelper.modifyDamage(level(), weapon, foe, source, amount);
		if (foe instanceof net.minecraft.world.entity.player.Player) amount *= level().getDifficulty() == Difficulty.HARD ? 1 / 1.5F : level().getDifficulty() == Difficulty.EASY ? 1.5F : 1;
		boolean hurt = foe.hurtServer(level(), source, limit.of(foe, (float) (amount * strength)));
		if (hurt && purse != null) purse.wear(weapon, 1);
		return hurt;
	}

	private void shield(LivingEntity foe, double far) {
		if (block > 0) {
			if (skill > 0 && !body.isUsingItem()) {
				// An axe. That arm is good for nothing for a while, as with every player.
				stunned = time + 100;
				block = 0;
				return;
			}
			if (--block == 0) body.stopUsingItem();
			return;
		}
		if (time < stunned) return;
		if (skill > 0 && body.getOffhandItem().is(Items.SHIELD)) {
			double left = delay() - (time - lastHit);
			boolean strikes = far < 4.2 && !foe.getMainHandItem().is(ItemTags.AXES) && (!(foe instanceof net.minecraft.world.entity.player.Player p) || p.getAttackStrengthScale(0) > 0.7) && foe.getLookAngle().dot(body.getEyePosition().subtract(foe.getEyePosition()).normalize()) > 0.8;
			// Up while the other one is about to strike and he himself cannot yet, down in time for his own blow.
			if (left > 6 && strikes && body.onGround() && random.nextInt(skill > 1 ? 3 : 6) == 0) {
				body.startUsingItem(InteractionHand.OFF_HAND);
				block = (int) left;
				return;
			}
		}
		if (!body.getOffhandItem().is(Items.SHIELD) || (time - lastHit) / delay() > 0.7) return;
		boolean shot = foe.isUsingItem() && foe.getUseItem().getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem;
		if (shot && random.nextInt(6) == 0 || far < 4 && random.nextInt(foe.isSwinging() ? 10 : 60) == 0) {
			body.startUsingItem(InteractionHand.OFF_HAND);
			block = 8 + random.nextInt(14);
		}
	}

	private void shoot(double far) {
		doing = "shoot";
		LivingEntity foe = target;
		if (foe == null || !foe.isAlive() || foe.level() != body.level() || far < 5 && draw < 14) {
			draw = -1;
			body.stopUsingItem();
			return;
		}
		if (draw == 0) {
			hold(bow);
			body.startUsingItem(InteractionHand.MAIN_HAND);
		}
		double flight = far / 2.7;
		Vec3 at = eyes(foe).add(foe.getKnownMovement().multiply(1, 0, 1).scale(flight * (skill > 0 ? 1 : 0.8))).add(0, -0.35 + flight * flight * 0.026, 0);
		look(at);
		if (far > 12) dir = foe.position().subtract(body.position());
		if (++draw < (skill > 0 ? 21 : 24)) return;
		if (!sees(foe) && draw < 60) return;
		draw = -1;
		body.stopUsingItem();
		arrows--;
		used(Items.ARROW, 1);
		if (purse != null) purse.wear(bow, 1);
		shots = time + (skill > 1 ? 6 : skill > 0 ? 20 : 40) + random.nextInt(skill > 1 ? 16 : skill > 0 ? 50 : 90);
		ItemStack ammo = new ItemStack(Items.ARROW);
		var arrow = ((ArrowItem) Items.ARROW).createArrow(level(), ammo, body, bow);
		arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
		Vec3 aim = body.getLookAngle();
		Projectile.spawnProjectileUsingShoot(arrow, level(), ammo, aim.x, aim.y, aim.z, 2.8F, skill > 1 ? 0.8F : skill > 0 ? 1.4F : skill < 0 ? 4 : 2.5F);
		noise(body.blockPosition(), SoundEvents.ARROW_SHOOT, 1, 1);
	}

	/** Nobody of his own people in the line of fire. */
	private boolean free(LivingEntity foe) {
		Vec3 from = body.getEyePosition(), to = foe.getEyePosition();
		for (Puppet p : level().getEntitiesOfClass(Puppet.class, new AABB(from, to).inflate(1), p -> p != body && p != foe && p.isAlive())) if (p.getBoundingBox().inflate(0.5).clip(from, to).isPresent()) return false;
		return true;
	}

	private void pearl(LivingEntity foe, double far) {
		pearl(foe.position());
	}

	/** One of his own is still in the air. */
	boolean pearlOut() {
		return time < pearled - 130;
	}

	/** The next blow is the heavy one. */
	void opener() {
		opens = true;
		crits = true;
	}

	/** How far his arm is, 1 is ready. */
	public double ready() {
		return (time - lastHit) / delay();
	}

	void pearl(Vec3 to) {
		pearled = time + 160;
		pearls--;
		used(Items.ENDER_PEARL, 1);
		hold(new ItemStack(Items.ENDER_PEARL));
		swing();
		Vec3 d = to.subtract(body.getEyePosition());
		// Speed 1.5 and gravity 0.03 give the arc.
		double flight = d.horizontalDistance() / 1.4;
		Vec3 aim = new Vec3(d.x / flight, d.y / flight + 0.015 * flight, d.z / flight);
		var pearl = new ThrownEnderpearl(level(), body, new ItemStack(Items.ENDER_PEARL));
		Projectile.spawnProjectileUsingShoot(pearl, level(), new ItemStack(Items.ENDER_PEARL), aim.x, aim.y, aim.z, 1.5F, 1);
		noise(body.blockPosition(), SoundEvents.ENDER_PEARL_THROW, 0.6F, 0.5F);
		look(body.getEyePosition().add(aim.scale(5)));
		think = 4;
	}

	// ------------------------------------------------------------------ getting somewhere

	/** On his way there, whatever is in between. */
	public void travel(Vec3 to, double near) {
		touch = null;
		travel(to, near, null);
	}

	private boolean reaches(Vec3 eye, BlockPos pos, double reach) {
		Vec3 at = Vec3.atCenterOf(pos);
		if (eye.distanceTo(at) > reach) return false;
		BlockPos first = first(eye, at);
		if (first == null || first.equals(pos)) return true;
		// The middle is hidden, a corner of it may not be.
		for (var d : net.minecraft.core.Direction.values()) if (pos.equals(first(eye, at.add(d.getStepX() * 0.42, d.getStepY() * 0.42, d.getStepZ() * 0.42)))) return true;
		return false;
	}

	private int groping, gap;

	/** The first thing between an eye and a place. Leaves do not count, they are gone with one more click. */
	private BlockPos first(Vec3 eye, Vec3 at) {
		var hit = level().clip(new net.minecraft.world.level.ClipContext(eye, at, net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, body));
		return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? null : hit.getBlockPos();
	}

	/** Walks up to a block until he could click on it. @return true once he can */
	public boolean approach(BlockPos pos) {
		if ((reaches(body.getEyePosition(), pos, 4.4) || groping > 70 && purse != null && body.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) < 3) && (body.onGround() || body.isInWater())) {
			path = List.of();
			look(Vec3.atCenterOf(pos));
			return true;
		}
		Vec3 eye = body.getEyePosition(), at = Vec3.atCenterOf(pos);
		groping = step >= path.size() && eye.distanceTo(at) <= 4.4 ? groping + 1 : 0;
		BlockPos front = groping > 30 && dig ? first(eye, at) : null;
		if (front != null && !front.equals(pos) && !level().getBlockState(front).hasBlockEntity() && !level().getBlockState(front).is(Blocks.OBSIDIAN) && digTime(front, level().getBlockState(front)) < 300) {
			// Right next to it and still something in between.
			mine(front, level().getBlockState(front));
			return false;
		}
		touch = pos;
		travel(Vec3.atBottomCenterOf(pos), 0, null);
		touch = null;
		return false;
	}

	/** Walks up to a block and mines it, and whatever is in front of it. @return true once it is gone */
	public boolean fetch(BlockPos pos) {
		BlockState s = level().getBlockState(pos);
		if (s.isAir() || !s.getFluidState().isEmpty() && Route.top(level(), pos, s) == 0) return true;
		Vec3 eye = body.getEyePosition(), at = Vec3.atCenterOf(pos);
		if (breaking != null && breaking.equals(pos) && eye.distanceTo(at) <= 4.6) {
			mine(pos, s);
			return false;
		}
		if (eye.distanceTo(at) <= 4.4 && (body.onGround() || body.isInWater())) {
			BlockPos in = first(eye, at);
			BlockState front = in == null ? s : level().getBlockState(in);
			if (in == null || in.equals(pos) || !front.hasBlockEntity() && digTime(in, front) < 40) {
				path = List.of();
				mine(in == null ? pos : in, front);
				return false;
			}
		}
		approach(pos);
		return false;
	}

	/** Straight on, with the eyes open and without any fear, for the last steps into a portal. */
	public void push(Vec3 to) {
		doing = "push";
		stopMining();
		path = List.of();
		dir = to.subtract(body.position());
		ahead = true;
		brave = true;
		sprint = dir.horizontalDistance() > 2;
		// Standing in it already he looks straight on, wherever that is.
		if (dir.horizontalDistance() > 0.8) look(to.add(0, 1, 0));
		jump = body.horizontalCollision && body.onGround() && dir.horizontalDistance() > 0.4 || body.isInWater();
	}

	/** Puts something down that is no building material. */
	public void place(BlockPos pos, BlockState state) {
		hands.put(level(), pos, state);
		step(pos);
		noise(pos, state.getSounds(level()).placeSound().map(net.minecraft.core.Holder::value).orElse(null), 1, 0.8F);
		swing();
	}

	/** In a boat of his own, for a fall or for a hunt. */
	public boolean sailing() {
		return tricks.sailing();
	}

	/** After somebody over the water. @param water where the boat goes in, as long as he is not in it yet. @return false when that is not possible */
	public boolean sail(LivingEntity foe, Vec3 to, BlockPos water) {
		stopMining();
		path = List.of();
		return tricks.sail(foe, to, water);
	}

	public void land() {
		tricks.land();
	}

	/** Just goes that way, without thinking about it. */
	public void dir(Vec3 way) {
		dir = way;
		quick = true;
	}

	/** Stands still and has a steady hand. */
	public void steady() {
		doing = "stand";
		stopMining();
		path = List.of();
		dir = null;
		quick = true;
	}

	/** Down on the shift key, nobody pushes him off anything. */
	public void crouch() {
		sneak = true;
	}

	public void hop() {
		jump = true;
	}

	/** Lets go of the string. */
	public void loose(Vec3 at) {
		if (arrows <= 0 || bow.isEmpty()) return;
		used(Items.ARROW, 1);
		ItemStack one = new ItemStack(Items.ARROW);
		AbstractArrow arrow = ((ArrowItem) Items.ARROW).createArrow(level(), one, body, bow);
		Vec3 to = at.subtract(body.getEyePosition()).normalize();
		Projectile.spawnProjectileUsingShoot(arrow, level(), one, to.x, to.y, to.z, 3, (float) (0.6 * clumsy));
		noise(body.blockPosition(), SoundEvents.ARROW_SHOOT, 1, 1);
	}

	/** What it would cost him if a bed went off there. */
	public double pain(Vec3 at) {
		return tricks.pain(at);
	}

	/** The same with one more stone in between. */
	public double pain(Vec3 at, BlockPos stone) {
		return tricks.pain(at, stone);
	}

	/** Crouches there without a sound and does not take his eyes off it. */
	public void lurk(Vec3 at) {
		doing = "lurk";
		stopMining();
		path = List.of();
		rest();
		sneak = true;
		look(at);
	}

	/** Has a long way in front of him and does not care about anything beside it. */
	public boolean journey;

	/** Knows exactly what he is doing with these beasts and does not run at them. */
	public boolean calm;

	/** Needs his beds and pearls for something better than this fight. */
	public boolean thrifty;

	/** Holds his shield up for a while. */
	public void guard(int ticks) {
		if (time < stunned || !body.getOffhandItem().is(Items.SHIELD)) return;
		if (!body.isUsingItem()) body.startUsingItem(InteractionHand.OFF_HAND);
		block = Math.max(block, ticks);
	}

	/** One tick less of it, for somebody who does not fight right now. */
	public void guards() {
		if (block > 0 && --block == 0) body.stopUsingItem();
	}

	/** When each of them last struck at him. Whoever has just struck needs a second before he can do it again. */
	private final java.util.Map<Integer, Integer> blows = new java.util.HashMap<>();

	/** Somebody whose next blow is due any moment, so that the shield has to be up now. It takes a quarter of a second until it holds. */
	Mob threat() {
		if (purse == null || skill < 1 || time < stunned || !body.getOffhandItem().is(Items.SHIELD)) return null;
		if (body instanceof Puppet p) p.struck = m -> blows.put(m.getId(), time);
		Mob first = null;
		int soon = 7;
		var near = level().getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(2.6, 1.5, 2.6), m -> m.isAlive() && m.getTarget() == body && hacks(m));
		blows.entrySet().removeIf(e -> time - e.getValue() > 20 && near.stream().noneMatch(m -> m.getId() == e.getKey()));
		for (Mob m : near) {
			int last = blows.computeIfAbsent(m.getId(), k -> time - 20), due = last + 20 - time;
			// He waits for it, but not for ever. And those who still learn it miss one now and then.
			if (due >= soon || time - last > 34 || skill == 1 && (last + m.getId()) % 3 == 0) continue;
			soon = due;
			first = m;
		}
		return first;
	}

	/** Fights with his hands or a sword, one blow a second. */
	private static boolean hacks(Mob m) {
		return (m instanceof net.minecraft.world.entity.monster.Enderman || m instanceof net.minecraft.world.entity.monster.zombie.Zombie || m instanceof net.minecraft.world.entity.monster.skeleton.WitherSkeleton || m instanceof net.minecraft.world.entity.monster.spider.Spider || m instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin && !m.isHolding(Items.CROSSBOW)) && !m.getMainHandItem().is(ItemTags.AXES);
	}

	/** Shield up until the blow has hit it. Right after that there is time for two of his own. */
	private boolean parry() {
		Mob m = threat();
		if (m == null || time - lastHit > delay() + 22) return false;
		look(m.getEyePosition());
		guard(3);
		return true;
	}

	/** Strikes as soon as his arm is ready and his crosshair on it. @return true when he has */
	public boolean strike(LivingEntity foe) {
		return strike(foe, true);
	}

	/** @param hops false on top of something narrow, where every step may be the last */
	public boolean strike(LivingEntity foe, boolean hops) {
		hold(weapon);
		quick = true;
		Vec3 eye = body.getEyePosition();
		AABB box = foe.getBoundingBox();
		if (parry()) return false;
		look(new Vec3(within(eye.x, box.minX, box.maxX, 0.1), within(eye.y, box.minY, box.maxY, 0.2), within(eye.z, box.minZ, box.maxZ, 0.1)));
		// No time to jump between two blows of somebody who stands right here.
		if (blows.containsKey(foe.getId()) && time - blows.get(foe.getId()) < 20) hops = false;
		double left = delay() - (time - lastHit), down = body.getDeltaMovement().y;
		boolean leaps = hops && skill > 0 && foe.getHealth() > 1 + damage(weapon) && !body.isInWater() && !body.isPassenger() && level().noCollision(body, body.getBoundingBox().expandTowards(0, 0.9, 0));
		// Up now means coming down right when the arm is ready again, and that hits harder.
		if (leaps && body.onGround() && left < 7 && points(foe, 3)) jump = true;
		if (ready() < 1 || !points(foe, 3) || !sees(foe) && body.getBoundingBox().distanceToSqr(foe.position()) > 9) return false;
		boolean falls = !body.onGround() && down < -0.05 && !body.isInWater();
		if (leaps && !falls && left > -9) return false;
		if (block > 0) {
			block = 0;
			body.stopUsingItem();
		}
		hit(foe, falls, weapon);
		return true;
	}

	/** As close to it as the sides allow, and the middle where there is no room for an edge, like on an arrow or a small slime. */
	private static double within(double x, double low, double high, double edge) {
		return high - low <= edge * 2 ? (low + high) / 2 : Math.clamp(x, low + edge, high - edge);
	}

	/** Would rather shoot than run. */
	public boolean marksman;

	/** Forgets where he was going, for example in another world. */
	public void forget() {
		path = List.of();
		stopMining();
		bad.clear();
		scoop = null;
		walls.clear();
		upward = List.of();
		source = null;
		wanted = 0;
		edge = null;
		roam = null;
		perch = null;
		tease = 0;
		stubborn = 0;
	}

	private void travel(Vec3 to, double near, LivingEntity foe) {
		doing = "travel";
		LivingEntity other = foe != null ? foe : rival != null && rival.isAlive() && rival.level() == body.level() ? rival : null;
		if (foe != null && cover(foe)) return;
		if (foe != null && touch == null && breach(foe)) return;
		if (block > 0 || body.isUsingItem()) {
			body.stopUsingItem();
			block = 0;
		}
		Vec3 pos = body.position();
		if (skill > 0 && foe != null && touch == null) {
			Vec3 beside = perch(foe);
			if (beside != null) {
				to = beside;
				near = 0.3;
				foe = null;
			}
		}
		if (dodge > 0) {
			// Tries something else, like everybody who hangs on a corner.
			dodge--;
			Vec3 d = to.subtract(pos).multiply(1, 0, 1).normalize();
			dir = new Vec3(-d.z * side, 0, d.x * side).add(d.scale(dodge % 14 < 7 ? 0.4 : -0.6));
			if (nether() && !safe(pos.add(dir.normalize().scale(1.6)))) dir = null;
			look(body.getEyePosition().add(d));
			jump = body.onGround() && dir != null && dodge % 9 == 0 && safe(pos.add(dir.multiply(1, 0, 1).normalize().scale(3)));
			return;
		}
		if (touch == null) {
			if (tease > 0) {
				if (other != null && tease(other)) return;
				tease = 0;
			}
			if (wanted > 0 && gather(other)) return;
			if (roam != null) {
				if (--roaming <= 0 || step >= path.size() && time - planned > 12 && planned > 0 && !straight(pos, roam) && !body.isInWater() && roaming < 100 || foe == null || roam.distanceTo(pos) < 1.6 || foe.distanceTo(body) < 3 && sees(foe)) {
					roam = null;
					path = List.of();
				} else {
					to = roam;
					foe = null;
				}
			}
		}
		if (touch == null && Math.abs(to.y - pos.y) < 0.6 && !body.isInWater() && straight(pos, to)) {
			path = List.of();
			stopMining();
			rest();
			run(to, foe);
			if (foe != null && aims(foe) && dir != null) {
				// Nobody runs in a straight line at a bow.
				if (time % 11 == 0) side = -side;
				Vec3 d = dir.multiply(1, 0, 1).normalize(), zig = d.add(new Vec3(-d.z * side, 0, d.x * side).scale(0.8));
				if (safe(pos.add(zig.normalize().scale(1.5)))) dir = zig;
			}
			return;
		}
		boolean over = step >= path.size();
		// Left over from something else he was digging at. He would wait for it for ever.
		if (over && breaking != null) stopMining();
		boolean free = body.onGround() || body.isInWater() || body.onClimbable();
		double far = pos.distanceTo(to), moved = plannedFor.distanceTo(to);
		if (free && breaking == null && (over ? time - planned > 7 : time - planned > 15 && moved > 1.4 + far * 0.12 || time - planned > 200)) plan(to, near, foe);
		if (step < path.size()) follow(foe);
		else {
			rest();
			// Without a way to go there is only lava to run into.
			if (nether() && !body.isInWater() && !safe(pos.add(to.subtract(pos).multiply(1, 0, 1).normalize().scale(1.6)))) return;
			run(to, foe);
			if (body.isInWater()) swim(to);
			else if (body.horizontalCollision && dir != null) {
				// Nobody jumps over a wall without knowing what is behind it.
				Vec3 on = dir.multiply(1, 0, 1).normalize();
				boolean open = safe(pos.add(on.scale(0.9))) && safe(pos.add(on.scale(1.7)));
				for (int i = 0; open && i < 8; i++) open = safe(pos.add(new Vec3(1.1, 0, 0).yRot(i * Mth.PI / 4)));
				jump |= open;
			}
		}
	}

	/** Whoever climbs up right under somebody gets one on the head. So he goes up a few steps away, one higher, and comes over from there. */
	private Vec3 perch(LivingEntity foe) {
		double up = foe.getY() - body.getY(), flat = foe.position().subtract(body.position()).horizontalDistance();
		if (perch != null) {
			boolean gone = Vec3.atBottomCenterOf(perch).subtract(foe.position()).horizontalDistance() > 7 || Math.abs(perch.getY() - 1 - foe.getY()) > 2.5 || time > perched || bad.getOrDefault(perch, 0) > time;
			boolean there = body.getY() > perch.getY() - 0.3;
			if (gone || there) {
				// From up there he goes straight over, and does not start all over again.
				if (there) perched = time + 160;
				perch = null;
				path = List.of();
			}
			return perch == null ? null : Vec3.atBottomCenterOf(perch);
		}
		if (time < perched || up < 4 || flat > 9 || !build || !foe.onGround() || blocks < up + 8 || !body.onGround() || nether() && foe.getY() > 118) return null;
		// Only for a tower or a roof. A hill one simply walks up.
		BlockPos top = foe.blockPosition();
		BlockPos best = null;
		double least = 1e9;
		for (int i = 0; i < 16; i++) {
			double angle = i * Math.PI / 8;
			BlockPos p = BlockPos.containing(foe.getX() + Math.sin(angle) * 4.3, body.getY(), foe.getZ() + Math.cos(angle) * 4.3);
			boolean open = true;
			for (int y = body.blockPosition().getY() + 2; y <= top.getY() + 3 && open; y++) open = level().getBlockState(p.atY(y)).isAir();
			BlockPos on = null;
			for (int y = 2; y >= -3 && on == null; y--) if (floor(p.above(y - 1)) && empty(p.above(y))) on = p.above(y);
			if (!open || on == null) continue;
			double d = Math.sqrt(on.distSqr(body.blockPosition())) + random.nextDouble();
			if (d >= least) continue;
			least = d;
			best = p.atY(top.getY() + 1);
		}
		if (best == null) {
			perched = time + 100;
			return null;
		}
		perch = best;
		perched = time + 200 + (int) (up * 20);
		path = List.of();
		return Vec3.atBottomCenterOf(perch);
	}

	private void plan(Vec3 to, double near, LivingEntity foe) {
		planned = time;
		plannedFor = to;
		BlockPos start = body.blockPosition();
		if (!body.isInWater() && !floor(start.below()) && !body.onClimbable()) {
			// Half over the edge: his feet belong to the block he stands on.
			AABB b = body.getBoundingBox();
			for (int i = 0; i < 4; i++) {
				BlockPos p = BlockPos.containing(i % 2 == 0 ? b.minX : b.maxX, body.getY() + 0.01, i < 2 ? b.minZ : b.maxZ);
				if (floor(p.below())) {
					start = p;
					break;
				}
			}
		} else if (body.getY() - start.getY() > 0.4 && floor(start)) start = start.above();
		BlockPos end = BlockPos.containing(to);
		var skill = new Route.Skill(dig, build && blocks > 0, wary && body.getHealth() > 16 ? Math.max(drop, 5) : drop, !wary && (saves() || tricks.sure()) && body.getHealth() > 6, patience * (1 + stubborn), this::digTime, p -> bad.getOrDefault(p, 0) > time, journey && touch == null ? 15 : this.skill > 1 && blocks > 24 ? 5 : this.skill > 0 && blocks > 24 ? 9 : 13, body.isUnderWater() ? (body.getMaxAirSupply() - body.getAirSupply()) / 13 : 0, dry);
		Vec3 eye = foe == null ? null : foe.getBoundingBox().getCenter();
		List<Route.Step> old = step < path.size() ? path.subList(step, path.size()) : List.of();
		Route route = Route.find(level(), start, end, skill, p -> {
			Vec3 at = Vec3.atBottomCenterOf(p);
			if (touch != null) return reaches(at.add(0, 1.62, 0), touch, 4.1);
			// Next to somebody with a wall in between is not there yet.
			// A hair less than that, or he stands there for ever and the one who sent him says it is not enough.
			if (at.distanceTo(to) <= (near > 1 ? near - 0.4 : near) && (eye == null || at.distanceTo(to) < 0.9 || level().clip(new net.minecraft.world.level.ClipContext(at.add(0, 1.62, 0), eye, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, body)).getType() == net.minecraft.world.phys.HitResult.Type.MISS)) return true;
			// Close enough to hit is close enough.
			return eye != null && fights && Math.abs(at.y - to.y) < 1.6 && at.subtract(to).horizontalDistance() < 2.2 && level().clip(new net.minecraft.world.level.ClipContext(at.add(0, 1.62, 0), eye, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, body)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
		}, old);
		path = route.steps;
		told = route.toString();
		walled = !route.arrived && path.isEmpty();
		int need = 0;
		int ahead = 0;
		// Somebody with a long way to go does not count the blocks for the hill at the horizon.
		for (Route.Step s : path) if ((!journey || ++ahead < 18) && (s.move() == Route.Move.BRIDGE || s.move() == Route.Move.PILLAR)) need++;
		double high = to.y - body.getY();
		if (!journey && !route.arrived && build && high > 3) need = (int) Math.max(need, Math.min(high, 120) + 4);
		if (route.arrived) stubborn = 0;
		if (touch == null && dig && build && need > blocks) want(need + (journey || purse != null && pickaxe.isEmpty() ? 1 : 8), foe != null ? foe : rival);
		else if (!route.arrived && foe != null && roam == null && foe.distanceTo(body) < 32 && path.size() < 3 && body.onGround()) {
			// Really no way. Lets him know, gets something to build with and tries from somewhere else.
			stubborn = Math.min(5, stubborn + 1);
			mock(foe);
			if (blocks < 24 && dig && build) want(32, foe);
			double angle = random.nextDouble() * Math.PI * 2, wide = 5 + random.nextInt(6);
			Vec3 there = new Vec3(foe.getX() + Math.sin(angle) * wide, body.getY(), foe.getZ() + Math.cos(angle) * wide);
			BlockPos feet = BlockPos.containing(there);
			for (int y = 3; y >= -3 && roam == null; y--) if (floor(feet.above(y - 1)) && empty(feet.above(y)) && empty(feet.above(y + 1)) && level().getFluidState(feet.above(y)).isEmpty() && !Route.nasty(level().getBlockState(feet.above(y)))) roam = Vec3.atBottomCenterOf(feet.above(y));
			roaming = 120;
		}
		origin = start.immutable();
		step = 0;
		runUp = false;
	}

	/** Wants to have that many blocks before he goes on. */
	private void want(int many, LivingEntity foe) {
		if (time < barren || purse != null && foe == null && pickaxe.isEmpty()) return;
		wanted = Math.min(many, 160);
		if (foe != null) mock(foe);
	}

	/** Makes fun of somebody, but not all the time. */
	private void mock(LivingEntity foe) {
		if (time < teased || skill > 1 && random.nextInt(3) > 0 || foe.level() != body.level() || foe.distanceTo(body) > 45 || !sees(foe)) return;
		tease = 34 + random.nextInt(40);
		teased = time + 240 + random.nextInt(320);
		manner = random.nextInt(4);
	}

	/** Stands there, looks him in the eye and ducks. Everybody knows what that means. */
	private boolean tease(LivingEntity foe) {
		if (--tease <= 0 || !sees(foe) || !body.onGround() && manner != 2 || foe.distanceTo(body) < 3 || body.isInWater()) return false;
		doing = "tease";
		stopMining();
		quick = true;
		look(eyes(foe));
		// A breath first, then in bursts, the way fingers do it.
		int t = tease % 26;
		if (t < 19) switch (manner) {
			case 1 -> {
				sneak = t / 5 % 2 == 0;
				if (t % 7 == 0) swing();
			}
			case 2 -> {
				jump = t > 13 && body.onGround();
				sneak = t < 11 && t / 2 % 2 == 0;
			}
			default -> sneak = t / (manner == 0 ? 2 : 3) % 2 == 0;
		}
		return true;
	}

	/** Somebody has walled himself in and there is no way around: then straight through, however long that takes. */
	private boolean breach(LivingEntity foe) {
		if (stubborn == 0 && !body.horizontalCollision && !breached && window() == null || !dig || foe.distanceTo(body) > 5 || !body.onGround() && !body.isInWater() && window() == null) {
			breached = false;
			return false;
		}
		BlockPos in = breaking, rest = window();
		Vec3 eye = body.getEyePosition();
		if (rest == null && sees(foe)) {
			breached = false;
			return false;
		}
		if (in == null || !doing.equals("breach") && !breached || Vec3.atCenterOf(in).distanceTo(eye) > 4.4 || level().getBlockState(in).isAir()) in = rest != null ? rest : first(eye, foe.getBoundingBox().getCenter());
		breached = false;
		if (in == null || Vec3.atCenterOf(in).distanceTo(eye) > 4.4) return false;
		BlockState s = level().getBlockState(in);
		if (s.hasBlockEntity() || digTime(in, s) > 2600) return false;
		path = List.of();
		mine(in, s);
		if (level().getBlockState(in).isAir()) hole = in.immutable();
		doing = "breach";
		breached = true;
		if (body.isInWater()) jump = body.getEyeY() < in.getY();
		return true;
	}

	private static boolean aims(LivingEntity foe) {
		return foe.isUsingItem() && (foe.getUseItem().getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem || foe.getUseItem().is(Items.TRIDENT));
	}

	/** Somebody draws a bow at him: shield up, and step by step closer behind it. Not for ever, or a bow would hold him in place. */
	private boolean cover(LivingEntity foe) {
		if (covering > 0) covering--;
		else if (time < uncovered || !body.getOffhandItem().is(Items.SHIELD) || !body.onGround() || body.isInWater() || !aims(foe) || foe.getTicksUsingItem() < (skill > 1 ? 13 : skill > 0 ? 7 : 9) || foe.distanceTo(body) < 5 || !sees(foe) || breaking != null) return false;
		else covering = 45 + random.nextInt(25);
		if (covering > 9 && !aims(foe)) covering = 9;
		// The arrow is still on its way.
		if (skill > 0 && !aims(foe) && covering < 9 && covering > 0 && aimed != 0) {
			covering = Math.max(covering, Math.min(9, (int) (foe.distanceTo(body) / 2.4) + 3 - (time - aimed)));
		}
		if (aims(foe)) aimed = time;
		if (covering <= 0 || !sees(foe)) {
			covering = 0;
			uncovered = time + 30 + random.nextInt(40);
			body.stopUsingItem();
			return false;
		}
		doing = "cover";
		if (!body.isUsingItem()) body.startUsingItem(InteractionHand.OFF_HAND);
		quick = true;
		look(eyes(foe));
		Vec3 to = foe.position().subtract(body.position());
		if (safe(body.position().add(to.multiply(1, 0, 1).normalize().scale(1.2)))) dir = to;
		return true;
	}

	private boolean takes(BlockPos pos) {
		BlockState s = level().getBlockState(pos);
		return Agent.natural(s) && !s.is(net.minecraft.tags.BlockTags.LEAVES) && s.isCollisionShapeFullBlock(level(), pos) || s.is(material.getBlock());
	}

	/** Digs up what lies around, like everybody who has run out of blocks. */
	private int heap, heaped, heaping;

	private boolean gather(LivingEntity foe) {
		boolean anew = time - heaping > 60;
		heaping = time;
		if (blocks > heap || anew) {
			heap = blocks;
			heaped = time;
		} else if (time - heaped > 240) {
			// His pockets are full, or there is nothing left here. What he has must do.
			wanted = 0;
			heaped = time;
			barren = time + 400;
			return false;
		}
		if (blocks >= wanted || !body.onGround()) {
			wanted = blocks >= wanted ? 0 : wanted;
			return false;
		}
		if (wary) {
			// Not out of the bridge he stands on.
			int solid = 0;
			for (BlockPos p : BlockPos.betweenClosed(body.blockPosition().offset(-1, -1, -1), body.blockPosition().offset(1, -1, 1))) if (floor(p)) solid++;
			if (solid < 6) {
				wanted = 0;
				barren = time + 60;
				return false;
			}
		}
		if (foe != null && time % 80 < 10 && foe.distanceTo(body) < 45 && sees(foe)) {
			// Looks up in between: still there?
			doing = "gather";
			quick = true;
			look(eyes(foe));
			sneak = time % 80 / 2 % 2 == 0;
			return true;
		}
		if (pile != null) {
			Vec3 top = Vec3.atBottomCenterOf(pile.above());
			if (time < barren && takes(pile) && body.position().distanceTo(top) > 0.4) {
				int many = wanted;
				wanted = 0;
				travel(top, 0.3, null);
				wanted = many;
				doing = "gather";
				return true;
			}
			pile = null;
			source = null;
		}
		if (source != null && takes(source) && Vec3.atCenterOf(source).distanceTo(body.getEyePosition()) > 4.4 && time < barren) {
			// On his way to a better place for this.
			fetch(source);
			if (lost > 60) {
				bad.put(source, time + 600);
				source = null;
			}
			doing = "gather";
			return true;
		}
		if (source == null || !takes(source) || Vec3.atCenterOf(source).distanceTo(body.getEyePosition()) > 4.4) {
			source = null;
			BlockPos feet = body.blockPosition();
			double least = 1e9;
			for (BlockPos p : BlockPos.betweenClosed(feet.offset(-3, -1, -3), feet.offset(3, 2, 3))) {
				BlockState s = level().getBlockState(p);
				if (!takes(p) || s.getDestroySpeed(level(), p) > 3 || !empty(p.above()) || !floor(p.below()) || new AABB(p).inflate(0.1, 0.6, 0.1).intersects(body.getBoundingBox())) continue;
				double d = Vec3.atCenterOf(p).distanceTo(body.getEyePosition()) + digTime(p, s) * 0.02 - Vec3.atCenterOf(p).subtract(body.getEyePosition()).normalize().dot(body.getLookAngle()) * 1.5;
				if (d >= least || Vec3.atCenterOf(p).distanceTo(body.getEyePosition()) > 4.4) continue;
				least = d;
				source = p.immutable();
			}
		}
		// On top of his own tower he takes that down again.
		BlockPos under = body.blockPosition().below();
		if (source == null && level().getBlockState(under).is(material.getBlock()) && floor(under.below())) source = under;
		if (source == null) {
			source = quarry();
			if (source == null) {
				wanted = 0;
				barren = time + 160;
				return false;
			}
			// The walk there counts, but not for ever.
			barren = time + 220 + (int) (Math.sqrt(source.distSqr(body.blockPosition())) * 14);
			doing = "gather";
			return true;
		}
		mine(source, level().getBlockState(source));
		quick = true;
		doing = "gather";
		return true;
	}

	/** The nearest place with something to dig up, a few steps away. */
	private BlockPos quarry() {
		BlockPos feet = body.blockPosition(), best = null;
		double least = 1e9;
		for (BlockPos p : BlockPos.betweenClosed(feet.offset(-12, -5, -12), feet.offset(12, 5, 12))) {
			if (!level().hasChunkAt(p) || !takes(p) || !empty(p.above()) || bad.getOrDefault(p, 0) > time) continue;
			BlockState s = level().getBlockState(p);
			double d = Math.sqrt(p.distSqr(feet)) + Math.abs(p.getY() - feet.getY()) * 1.5 + digTime(p, s) * 0.08;
			if (d >= least || !floor(p.below())) continue;
			least = d;
			best = p.immutable();
		}
		if (best != null || level().dimensionType().hasCeiling()) return best;
		// At the end of a bridge, or on a roof: back down to where there is earth.
		for (int x = -48; x <= 48; x += 3) for (int z = -48; z <= 48; z += 3) {
			int ax = feet.getX() + x, az = feet.getZ() + z;
			if (!level().hasChunk(ax >> 4, az >> 4)) continue;
			BlockPos p = new BlockPos(ax, level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ax, az) - 1, az);
			if (!takes(p) || !empty(p.above()) || !floor(p.below()) || bad.getOrDefault(p, 0) > time) continue;
			double d = Math.sqrt(x * x + z * z) + Math.abs(p.getY() - feet.getY()) * 0.6;
			if (d >= least) continue;
			least = d;
			best = p;
		}
		if (best != null || skill < 0) return best;
		// Nowhere to go: then the own tower, taken down from the top.
		for (BlockPos p : BlockPos.betweenClosed(feet.offset(-32, -2, -32), feet.offset(32, 1, 32))) {
			double d = Math.sqrt(p.distSqr(feet));
			if (d >= least || !level().getBlockState(p).is(material.getBlock()) || !empty(p.above()) || !floor(p.below())) continue;
			least = d;
			best = p.immutable();
			pile = best;
		}
		return best;
	}

	private BlockPos from() {
		return step == 0 ? origin : path.get(step - 1).pos();
	}

	private void follow(LivingEntity foe) {
		Vec3 pos = body.position();
		// Cuts corners as soon as he can see the next one.
		if (!body.isInWater() && body.onGround()) for (int i = furthest(); i > step; i--) {
			if (!straight(pos, Vec3.atBottomCenterOf(path.get(i).pos()))) continue;
			step = i;
			break;
		}
		// Lava flows. What was a way a moment ago may not be one any more.
		for (int i = step; i < Math.min(path.size(), step + 4); i++) {
			BlockPos p = path.get(i).pos();
			if (!level().getFluidState(p).is(FluidTags.LAVA) && !level().getBlockState(p).is(net.minecraft.tags.BlockTags.FIRE)) continue;
			bad.put(p, time + 200);
			path = List.of();
			planned = -99;
			if (body.onGround()) dir = null;
			return;
		}
		if (glide(foe)) return;
		Route.Step now = path.get(step);
		BlockPos next = now.pos(), from = from();
		Vec3 center = Vec3.atBottomCenterOf(next);
		double flat = pos.subtract(center).horizontalDistance(), up = next.getY() - pos.y;
		if (flat > 6 && !(now.move() == Route.Move.WALK && flat < 16 && (!body.onGround() && !body.isInWater() || straight(pos, center))) || Math.abs(up) > 4 && now.move() != Route.Move.DROP) {
			path = List.of();
			return;
		}
		boolean settled = now.move() != Route.Move.PILLAR && now.move() != Route.Move.BRIDGE && now.move() != Route.Move.LEAP && now.move() != Route.Move.DOWN || body.onGround() || skill > 1 && now.move() == Route.Move.BRIDGE;
		if (flat < 0.45 && Math.abs(up) < (body.isInWater() ? 0.9 : skill > 1 && now.move() == Route.Move.BRIDGE ? 1.4 : 0.6) && settled && (now.move() != Route.Move.BRIDGE || floor(next.below()))) {
			step++;
			stopMining();
			if (step < path.size()) follow(foe);
			else run(center, foe);
			return;
		}
		if (clear(now, from)) return;
		BlockPos lid = body.blockPosition().above();
		if (dig && now.move() != Route.Move.WALK && body.getBbHeight() < 1 && !body.isInWater() && !empty(lid) && level().getBlockState(lid).getDestroySpeed(level(), lid) >= 0) {
			// On his belly under something. Nobody jumps from there.
			mine(lid, level().getBlockState(lid));
			return;
		}
		stopMining();
		switch (now.move()) {
			case WALK -> {
				rest();
				run(center, foe);
				if (up > 0.6 && body.onGround()) jump = true;
				if (body.onGround() && body.isSprinting() && step + 1 < path.size() && path.get(step + 1).move() == Route.Move.UP) {
					// Jumps before he gets to the step and not against it.
					Vec3 stair = Vec3.atBottomCenterOf(path.get(step + 1).pos()).subtract(pos).multiply(1, 0, 1), v = body.getDeltaMovement().multiply(1, 0, 1);
					if (stair.length() < 2.05 && v.length() > 0.1 && stair.normalize().dot(v.normalize()) > 0.94 && empty(body.blockPosition().above(2))) jump = brave = true;
				}
			}
			case UP -> {
				rest();
				run(center, foe);
				brave = up > 0.3;
				if (body.onGround() && up > 0.3 && flat < (body.isSprinting() ? 1.6 : 1.25)) jump = true;
				if (wary && jump) {
					// Still sliding sideways, and there is nothing over there. First that has to stop, then he jumps.
					Vec3 way = center.subtract(pos).multiply(1, 0, 1).normalize(), v = body.getDeltaMovement().multiply(1, 0, 1), side = v.subtract(way.scale(v.dot(way)));
					if (side.length() > 0.05 && !floor(BlockPos.containing(pos.add(side.normalize().scale(1.1))).below())) {
						jump = brave = sprint = false;
						dir = way.scale(0.3).subtract(side.normalize());
					}
				}
				// Out of the water, up the bank.
				if (body.isInWater() && up > -0.2) {
					jump = true;
					look(center.add(0, 1.2, 0));
				}
			}
			case DROP -> {
				rest();
				brave = true;
				dir = center.subtract(pos);
				ahead = true;
				boolean deep = from.getY() - next.getY() > drop;
				if (!deep && step + 1 < path.size() && path.get(step + 1).move() == Route.Move.WALK && path.get(step + 1).pos().getY() == next.getY() && !body.isInWater()) {
					// One runs down a hill and does not stop at every step.
					run(Vec3.atBottomCenterOf(path.get(step + 1).pos()), foe);
					sprint = true;
					jump = false;
					return;
				}
				if (deep && body.onGround() && pos.y > next.getY() + drop && peeks(from, center)) return;
				sprint = !deep && flat > 0.6 && body.onGround();
				if (flat < 0.12) dir = null;
				look(deep || flat < 0.6 ? center : center.add(0, Math.min(1.6, body.getEyeY() - center.y), 0));
			}
			case BRIDGE -> bridge(from, next);
			case PILLAR -> pillar(from, next);
			case LEAP -> leap(from, next);
			case SWIM -> swim(center);
			case CLIMB -> {
				dir = center.subtract(pos).horizontalDistance() > 0.1 ? center.subtract(pos) : null;
				look(center.add(0, up > 0 ? 3 : -1, 0));
				jump = up > 0;
			}
			case DOWN -> {
				brave = true;
				if (flat > 0.15) dir = center.subtract(pos);
				look(center.add(0, -0.5, 0));
			}
		}
	}

	private int edged;

	/** A look over the edge first: nobody jumps into something he has not seen. @return true while he looks */
	private boolean peeks(BlockPos from, Vec3 down) {
		// Half over the edge he stands in the next block already. That is still the same edge.
		boolean same = edge != null && (from.equals(edge) || from.distManhattan(edge) < 3 && time - edged < 40);
		edged = time;
		if (!same) {
			edge = from.immutable();
			peek = skill > 1 ? 7 : skill > 0 ? 9 + random.nextInt(6) : 16 + random.nextInt(18);
		}
		if (peek <= 0) return false;
		peek--;
		doing = "peek";
		// Creeps up to the edge. Sneaking holds him there.
		brave = true;
		sprint = false;
		sneak = true;
		ahead = false;
		dir = down.subtract(body.position());
		look(peek > 6 ? down : down.add(dir.multiply(1, 0, 1).normalize().scale(3)));
		return true;
	}

	private static final boolean GLIDE = !Boolean.getBoolean("kilabor.slow");
	private Vec3 slope;
	private int sloped = -99;

	/**
	 * Hills are no staircase: whoever is in a hurry looks at a point far ahead and runs there in one line, jumping
	 * before every step up and running off every step down.
	 *
	 * @return true while he does
	 */
	private boolean glide(LivingEntity foe) {
		if (skill < 1 || purse == null || wary && !GLIDE || body.isInWater() || body.onClimbable()) return false;
		Vec3 pos = body.position();
		if (!body.onGround()) {
			if (slope == null || time - sloped > 14) return false;
			slide(foe);
			return true;
		}
		int last = step - 1;
		for (int i = step; i < Math.min(path.size(), step + 18); i++) {
			Route.Step s = path.get(i);
			BlockPos before = i == 0 ? origin : path.get(i - 1).pos();
			if (s.move() != Route.Move.WALK && s.move() != Route.Move.UP && (s.move() != Route.Move.DROP || before.getY() - s.pos().getY() > 2)) break;
			last = i;
		}
		slope = null;
		int tries = 0;
		// Far ones first, but the near ones get their turn as well: in a forest there is hardly ever a straight line of fifteen steps.
		for (int i = last; i > step && tries < 10; i -= i - step > 9 ? 3 : i - step > 5 ? 2 : 1, tries++) {
			Vec3 to = Vec3.atBottomCenterOf(path.get(i).pos());
			if (to.subtract(pos).horizontalDistance() < 2.5) break;
			if (!rolls(pos, to)) continue;
			slope = to;
			break;
		}
		if (slope == null) return false;
		sloped = time;
		// Where he is on the way by now, in case he has to go back to small steps.
		double least = 1e9;
		int at = step;
		for (int i = step; i <= last; i++) {
			double d = path.get(i).pos().distToCenterSqr(pos.x, pos.y + 0.5, pos.z);
			if (d >= least) continue;
			least = d;
			at = i;
		}
		step = at;
		stopMining();
		slide(foe);
		Vec3 way = slope.subtract(pos).multiply(1, 0, 1).normalize(), v = body.getDeltaMovement().multiply(1, 0, 1);
		if (v.length() < 0.06 || v.normalize().dot(way) > 0.8) for (double d = 0.5; d < (body.isSprinting() && v.length() > 0.12 ? 1.75 : 1.1); d += 0.3) {
			BlockPos p = BlockPos.containing(pos.x + way.x * d, pos.y + 0.2, pos.z + way.z * d);
			if (empty(p) || !empty(p.above()) || !empty(body.blockPosition().above(2))) continue;
			// Up there has to be room to come down as well, or he flies over a ridge.
			if (!safe(new Vec3(pos.x + way.x * (d + 1.4), pos.y + 1, pos.z + way.z * (d + 1.4)))) sprint = false;
			jump = true;
			break;
		}
		return true;
	}

	private void slide(LivingEntity foe) {
		rest();
		run(slope, foe);
		sprint = true;
		// Over the lava he stays careful even on good ground.
		brave = !wary;
	}

	/** Whether one can run there in a straight line, over single steps up and down. */
	private boolean rolls(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from).multiply(1, 0, 1);
		double far = way.length();
		if (far > 22) return false;
		Vec3 d = way.scale(1 / far), wide = new Vec3(-d.z, 0, d.x).scale(0.34);
		int y = Mth.floor(from.y + 0.2);
		for (double i = 0.3; i <= far; i += 0.45) {
			int high = -999;
			for (int s = -1; s <= 1; s += 2) {
				Vec3 at = from.add(d.scale(i)).add(wide.scale(s));
				BlockPos feet = BlockPos.containing(at.x, y, at.z);
				if (!level().hasChunkAt(feet)) return false;
				if (!empty(feet)) {
					if (!empty(new BlockPos(Mth.floor(from.x + d.x * (i - 0.5)), y + 2, Mth.floor(from.z + d.z * (i - 0.5))))) return false;
					feet = feet.above();
				} else for (int down = 0; !floor(feet.below()); down++) {
					if (down >= 2 || !empty(feet.below())) return false;
					feet = feet.below();
				}
				if (!empty(feet) || !empty(feet.above()) || !floor(feet.below()) || !level().getFluidState(feet).isEmpty()) return false;
				Vec3 beside = from.add(d.scale(i)).add(wide.scale(s * 2.6));
				if (Route.nasty(level().getBlockState(BlockPos.containing(beside.x, feet.getY(), beside.z)))) return false;
				// Over there a slip is the end of it: no edge beside him that goes down too far.
				if (wary && !below(new Vec3(from.x + d.x * i + wide.x * s * 3.2, feet.getY(), from.z + d.z * i + wide.z * s * 3.2))) return false;
				high = Math.max(high, feet.getY());
			}
			y = high;
		}
		return Math.abs(y - to.y) < 1.2;
	}

	/** How far one could look ahead on the way without leaving the ground. */
	private int furthest() {
		int i = step;
		// He has come down or up here already, whatever it took.
		boolean level = Math.abs(path.get(step).pos().getY() - body.getY()) < 0.3;
		while (i + 1 < path.size() && i < step + 14 && (path.get(i).move() == Route.Move.WALK || level && i == step && (path.get(i).move() == Route.Move.DROP || path.get(i).move() == Route.Move.UP)) && path.get(i + 1).move() == Route.Move.WALK && path.get(i + 1).pos().getY() == path.get(step).pos().getY()) i++;
		return i;
	}

	/** @return true while something is in the way */
	private boolean clear(Route.Step now, BlockPos from) {
		BlockPos next = now.pos();
		List<BlockPos> way = new ArrayList<>();
		switch (now.move()) {
			case UP -> {
				way.add(from.above(2));
				way.add(next.above());
				way.add(next);
			}
			case PILLAR, CLIMB -> {
				if (next.getY() > from.getY()) way.add(from.above(2));
			}
			case DOWN -> way.add(next);
			case LEAP -> {
			}
			default -> {
				for (int y = Math.max(next.getY(), from.getY()) + 1; y >= next.getY(); y--) way.add(new BlockPos(next.getX(), y, next.getZ()));
			}
		}
		for (BlockPos p : way) {
			BlockState s = level().getBlockState(p);
			if (Route.opens(s)) {
				open(p, s);
				continue;
			}
			if (s.is(Blocks.COBWEB) || Route.top(level(), p, s) > 0.6) {
				if (!dig || s.hasBlockEntity() || s.getDestroySpeed(level(), p) < 0) {
					path = List.of();
					return true;
				}
				mine(p, s);
				return true;
			}
		}
		return false;
	}

	private void open(BlockPos pos, BlockState s) {
		if (Vec3.atCenterOf(pos).distanceTo(body.getEyePosition()) > 3) return;
		if (s.getBlock() instanceof DoorBlock door && !s.getValue(DoorBlock.OPEN)) {
			door.setOpen(body, level(), s, pos, true);
			swing();
		} else if (s.getBlock() instanceof FenceGateBlock && !s.getValue(FenceGateBlock.OPEN)) {
			level().setBlock(pos, s.setValue(FenceGateBlock.OPEN, true), 10);
			noise(pos, SoundEvents.FENCE_GATE_OPEN, 1, 1);
			swing();
		}
	}

	/** Runs there, looks there, and hops now and then as people do when the way is long. */
	private void run(Vec3 to, LivingEntity foe) {
		Vec3 pos = body.position(), d = to.subtract(pos).multiply(1, 0, 1);
		double far = d.length();
		if (far < 0.05) return;
		dir = d;
		ahead = true;
		sprint = far > 1.2 || step + 1 < path.size();
		boolean watches = foe != null && foe.distanceTo(body) < 26 && sees(foe) && Math.abs(Mth.wrapDegrees(yaw(foe.position().subtract(pos)) - yaw(d))) < 40;
		if (watches) look(eyes(foe));
		else {
			Vec3 on = d.scale(1 / far);
			if (foe == null && !wary && far < 5) {
				// Eyes on where the way leads to and not on the next stone of it.
				Vec3 sum = on;
				for (int i = step + 1; i < Math.min(path.size(), step + 6); i++) {
					Route.Step s = path.get(i);
					if (s.move() != Route.Move.WALK && s.move() != Route.Move.UP && s.move() != Route.Move.DROP) break;
					Vec3 next = Vec3.atBottomCenterOf(s.pos()), leg = next.subtract(pos).multiply(1, 0, 1);
					if (leg.length() > 0.5) sum = sum.add(leg.normalize());
				}
				if (sum.length() > 0.3 && sum.normalize().dot(on) > 0.5) on = sum.normalize();
			}
			Vec3 point = pos.add(on.scale(Math.max(5, far)));
			look(new Vec3(point.x, body.getEyeY() - 0.8 + Math.sin(time * 0.031) * 0.7, point.z));
			// A glance to the side.
			if (far < 1.3 && step + 1 >= path.size()) wishYaw = body.getYHeadRot();
			if (far > 6) wishYaw += habits.glance(foe != null);
			if (foe != null || rival != null) habits.play((foe != null ? foe : rival).distanceTo(body));
		}
		if (foe != null && creeps(foe)) {
			sprint = false;
			sneak = true;
			hopping = 0;
		}
		if (skill > 1 || random.nextInt(skill > 0 ? 40 : 130) == 0 || purse != null && skill >= 0 && fights && (target != null || rival != null) && hungry > 9 && random.nextInt(skill > 0 ? 6 : 14) == 0) hopping = 30 + random.nextInt(70);
		if (hopping > 0) hopping--;
		if (hopping > 0 && far > (skill > 0 || purse != null && skill == 0 && step + 1 < path.size() ? 5 : 7) && body.onGround() && body.isSprinting() && room()) jump = true;
	}

	public boolean digging() {
		return breaking != null;
	}

	/** Somebody stands there with his back to him and suspects nothing. */
	private boolean creeps(LivingEntity foe) {
		double far = foe.distanceTo(body);
		if (far < 3.4 || far > 12 || skill < 1 && (body.getId() + time / 500) % 3 == 0 || foe.getKnownMovement().horizontalDistance() > 0.08 || foe.getLastHurtByMob() == body && foe.tickCount - foe.getLastHurtByMobTimestamp() < 200) return false;
		return foe.getLookAngle().multiply(1, 0, 1).normalize().dot(body.position().subtract(foe.position()).multiply(1, 0, 1).normalize()) < -0.1;
	}

	private boolean room() {
		Vec3 run = body.getDeltaMovement().multiply(1, 0, 1).normalize(), ahead = body.position().add(run.scale(2.5));
		// Nobody jumps towards a hole.
		for (double i = 1.5; i < 6; i += 1.5) if (!safe(body.position().add(run.scale(i)))) return false;
		return empty(body.blockPosition().above(2)) && empty(BlockPos.containing(ahead).above(2));
	}

	private void swim(Vec3 to) {
		rest();
		doing = "swim";
		Vec3 pos = body.position();
		dir = to.subtract(pos);
		int left = 0;
		while (step + left < path.size() && path.get(step + left).move() == Route.Move.SWIM) left++;
		// Not from one square to the next, but straight ahead as long as there is water.
		while (left > 1 && body.isInWater() && path.get(step + 1).pos().getY() == path.get(step).pos().getY() && pos.subtract(Vec3.atBottomCenterOf(path.get(step + 1).pos())).horizontalDistance() < 1.2) {
			step++;
			left--;
		}
		for (int i = Math.min(left - 1, 4); i >= 0; i--) {
			Vec3 there = Vec3.atBottomCenterOf(path.get(step + i).pos());
			if (i > 0 && (Math.abs(there.y - path.get(step).pos().getY()) > 0.1 || !wet(pos, there))) continue;
			to = there;
			break;
		}
		dir = to.subtract(pos);
		boolean deep = left > 3 && level().getFluidState(BlockPos.containing(to).below()).is(FluidTags.WATER) && body.getAirSupply() > 120;
		// Head under first, that is how the fast stroke begins.
		double y = deep ? to.y - (body.isSwimming() ? 0.6 : 1.3) : to.y + 0.3;
		sprint = true;
		if (dir.horizontalDistance() > 0.7) look(new Vec3(to.x, deep && !body.isSwimming() ? body.getEyeY() - 0.6 : body.getEyeY() + Math.clamp(y - pos.y, -2, 2), to.z).add(dir.multiply(1, 0, 1).normalize().scale(2)));
		boolean rise = y > pos.y || body.horizontalCollision;
		jump = rise;
		if (!rise && y < pos.y - 0.2) body.addDeltaMovement(new Vec3(0, -0.04, 0));
	}

	/** Nothing but water on the straight line there. */
	private boolean wet(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from).multiply(1, 0, 1), side = new Vec3(-way.z, 0, way.x).normalize().scale(0.35);
		for (double t = 0.5; t < way.length(); t += 0.5) {
			Vec3 p = from.add(way.normalize().scale(t));
			for (Vec3 q : List.of(p.add(side), p.subtract(side))) if (!level().getFluidState(BlockPos.containing(q.x, to.y + 0.1, q.z)).is(FluidTags.WATER)) return false;
		}
		return true;
	}

	/** Backwards, sneaking at the edge, eyes on the side of the last block. */
	private void bridge(BlockPos from, BlockPos next) {
		Vec3 axis = new Vec3(next.getX() - from.getX(), 0, next.getZ() - from.getZ()), across = new Vec3(-axis.z, 0, axis.x);
		Vec3 rel = body.position().subtract(Vec3.atBottomCenterOf(from));
		double along = rel.dot(axis), off = rel.dot(across);
		if (floor(next.below())) {
			// Already there. More to come in the same direction: he stays turned around.
			boolean more = step + 1 < path.size() && path.get(step + 1).move() == Route.Move.BRIDGE;
			if (!more) {
				run(Vec3.atBottomCenterOf(next), null);
				sprint = false;
				return;
			}
		} else if (blocks <= 0) {
			path = List.of();
			return;
		}
		doing = "bridge";
		brave = true;
		hold(new ItemStack(material.getBlock()));
		// Only the best look back over one shoulder and never touch the shift key. Everybody else has to learn the slow way first.
		boolean god = skill > 2;
		float back = yaw(axis.scale(-1)) + (god ? 45 : 0);
		wishYaw = back;
		wishPitch = along > 0.45 ? 80 : 76;
		looking = true;
		boolean turned = Math.abs(Mth.wrapDegrees(body.getYHeadRot() - back)) < 24;
		boolean bare = !floor(next.below());
		// Up again right after the click and down in time for the next edge.
		sneak = bare ? along > (skill > 1 ? 0.5 : skill > 0 ? 0.36 : 0.08) || !turned : along > 1.02;
		if (god) sneak = bare && (!turned && along > 0.1 || along > 0.66) || !bare && !turned;
		if (stumble == 0 && bare && turned && along > 0.4 && random.nextDouble() < slips * 0.0007 && !(thrifty && nether())) stumble = 7;
		if (stumble > 0) {
			// Off the shift key for a moment.
			stumble--;
			sneak = false;
			dir = axis;
			return;
		}
		if (turned || along < -0.2) dir = axis.add(across.scale(Math.clamp(-off * 2.4, -1, 1)));
		if (god && !(thrifty && nether()) && !bare && turned && body.onGround() && along < 0.4 && ++laid % 9 == 8 && body.getDeltaMovement().horizontalDistance() > 0.1) jump = true;
		if (bare && turned && along >= (god ? 0.5 : 0.56) && body.getXRot() > 64 && body.getXRot() < 89 && (click == 0 || god) && Math.abs(off) < 0.75) {
			put(next.below());
			click = god ? 0 : 3 + random.nextInt(skill > 0 ? 2 : 3);
			if (skill < 1 && random.nextInt(24) == 0) think = 4 + random.nextInt(8);
		}
	}

	/** Jumps and puts a block under his feet. */
	private void pillar(BlockPos from, BlockPos next) {
		doing = "pillar";
		if (blocks <= 0) {
			path = List.of();
			return;
		}
		BlockState low = level().getBlockState(from);
		if (dig && level().getBlockState(from.below()).is(Blocks.POINTED_DRIPSTONE)) {
			mine(from.below(), level().getBlockState(from.below()));
			return;
		}
		if (dig && !low.isAir() && !low.canBeReplaced() && Route.top(level(), from, low) < 0.95 && low.getDestroySpeed(level(), from) >= 0 && !low.hasBlockEntity()) {
			// Snow up to the knees: nothing goes in there until it is gone.
			mine(from, low);
			return;
		}
		hold(new ItemStack(material.getBlock()));
		Vec3 middle = Vec3.atBottomCenterOf(from);
		double off = body.position().subtract(middle).horizontalDistance();
		if (off > 0.12) dir = middle.subtract(body.position());
		sneak = off > 0.12 && body.onGround();
		brave = true;
		wishPitch = 87;
		wishYaw = body.getYHeadRot();
		looking = true;
		if (body.onGround() && body.getXRot() > 62 && off < 0.3) {
			jump = true;
			sneak = false;
		}
		if (!body.onGround() && body.getY() >= from.getY() + 1.001 && !floor(from) && level().getBlockState(from).canBeReplaced()) put(from);
	}

	private void leap(BlockPos from, BlockPos next) {
		rest();
		Vec3 pos = body.position(), whole = Vec3.atBottomCenterOf(next).subtract(Vec3.atBottomCenterOf(from)), axis = whole.normalize();
		double along = pos.subtract(Vec3.atBottomCenterOf(from)).dot(axis);
		boolean wide = whole.length() > 2.5;
		doing = "leap";
		brave = true;
		ahead = true;
		look(Vec3.atBottomCenterOf(next).add(0, 0.8, 0));
		if (body.onGround() && along < 0.9) {
			if (!runUp && wide && along > -0.75 && body.getDeltaMovement().dot(axis) < 0.12) {
				// A few steps back first.
				ahead = false;
				dir = axis.scale(-1);
				sneak = along < -0.4;
				return;
			}
			runUp = true;
			if (along > (wide ? 0.42 : 0.3)) jump = true;
		}
		sprint = true;
		dir = Vec3.atBottomCenterOf(next).subtract(pos);
		if (!body.onGround() && dir.horizontalDistance() < 0.3) dir = null;
	}

	// ------------------------------------------------------------------ blocks

	/** From soul sand or a path onto the full block next to it: that is a small step up and not a way through it. */
	private void step(BlockPos pos) {
		double in = pos.getY() + 1 - body.getY();
		if (in > 0 && in < 0.6 && new AABB(pos).intersects(body.getBoundingBox())) body.setPos(body.getX(), pos.getY() + 1, body.getZ());
	}

	void put(BlockPos pos) {
		if (!level().getBlockState(pos).canBeReplaced()) return;
		if (pos.getY() + 0.4 > body.getY() && new AABB(pos).intersects(body.getBoundingBox())) {
			// There he stands himself. One too low, so he thinks again.
			path = List.of();
			return;
		}
		blocks--;
		used(material.getBlock().asItem(), 1);
		hands.put(level(), pos, material);
		step(pos);
		noise(pos, material.getSounds(level()).placeSound().map(net.minecraft.core.Holder::value).orElse(null), 1, 0.8F);
		swing();
	}

	private ItemStack tool(BlockState s) {
		ItemStack best = weapon;
		float speed = s.is(Blocks.COBWEB) && weapon.is(ItemTags.SWORDS) ? 15 : 1;
		for (ItemStack t : List.of(pickaxe, axe, shovel)) {
			if (t.isEmpty()) continue;
			float now = t.getDestroySpeed(s);
			if (now <= speed) continue;
			speed = now;
			best = t;
		}
		return best;
	}

	public double digTime(BlockPos pos, BlockState s) {
		float hard = s.getDestroySpeed(level(), pos);
		if (hard < 0) return Route.NEVER;
		if (hard == 0) return 1;
		ItemStack t = tool(s);
		boolean right = !s.requiresCorrectToolForDrops() || t.isCorrectToolForDrops(s);
		return Math.ceil(hard * (right ? 30 : 100) / Math.max(1, t.getDestroySpeed(s)) / digging);
	}

	void mine(BlockPos pos, BlockState s) {
		doing = "mine";
		Vec3 at = Vec3.atCenterOf(pos);
		if (!pos.equals(breaking)) {
			stopMining();
			if (wary && body.onGround() && pos.getY() < body.getY() - 0.4 && new AABB(pos).inflate(0, 1, 0).intersects(body.getBoundingBox()) && !below(Vec3.atBottomCenterOf(pos.below()))) {
				// The stone he stands on, and nothing underneath but the lake.
				bad.put(pos.immutable(), time + 900);
				path = List.of();
				lost += 20;
				return;
			}
			if (hot(pos)) {
				scalded = time;
				bad.put(pos.immutable(), time + 900);
				path = List.of();
				lost += 20;
				return;
			}
			breaking = pos.immutable();
		}
		look(ease(at));
		if (at.distanceTo(body.getEyePosition()) > 4.4) {
			dir = at.subtract(body.position());
			return;
		}
		if (saws(pos)) return;
		hold(tool(s));
		// The crosshair has to be there first.
		Vec3 eye = body.getEyePosition();
		// Unless his head is inside of it.
		if (progress == 0 && at.distanceTo(eye) > 0.9 && at.subtract(eye).normalize().dot(body.getLookAngle()) < 0.94 && new AABB(pos).clip(eye, eye.add(body.getLookAngle().scale(5))).isEmpty()) return;
		if (time % 5 == 0) swing();
		if (time % 4 == 0) noise(pos, s.getSounds(level()).hitSound().map(net.minecraft.core.Holder::value).orElse(null), 0.35F, 0.5F);
		progress += 1 / digTime(pos, s);
		int stage = (int) (progress * 10);
		if (stage != crack) level().destroyBlockProgress(body.getId(), pos, crack = Math.min(9, stage));
		if (progress < 1) return;
		stopMining();
		if (purse == null) {
			if (takes(pos)) blocks = Math.min(256, blocks + 1);
		} else if (s.getDestroySpeed(level(), pos) > 0) purse.wear(tool(s), 1);
		hands.take(level(), pos);
		// Whoever is in a hurry has it in his pocket before it touches the ground.
		if (purse != null && (thrifty || doing.equals("gather")) && at.distanceTo(body.getEyePosition()) < 3.4) purse.claim(new AABB(pos).inflate(0.3));
	}

	/** Nobody saws off the branch he sits on, at least not over a hole. Steps aside first, if there is anywhere to step. */
	/** Behind this one there is lava, and it would come right at him. */
	private boolean hot(BlockPos pos) {
		if (!nether() || pos.distSqr(body.blockPosition()) > 9 || body.isInLava()) return false;
		for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) if (level().getFluidState(pos.relative(d)).is(FluidTags.LAVA)) return true;
		return false;
	}

	private int sawn, sawing, scalded = -9;

	/** Has just kept his fingers off a block because there is lava behind it. */
	public boolean scalded() {
		return time - scalded < 2;
	}

	private boolean saws(BlockPos pos) {
		if (!body.onGround() || pos.getY() != body.blockPosition().getY() - 1 || !new AABB(pos).inflate(0, 0.1, 0).intersects(body.getBoundingBox())) return false;
		BlockPos deep = pos.below();
		boolean hot = false;
		int most = nether() ? 60 : skill > 0 ? 9 : 4;
		for (int i = 0; i < most && !hot; i++, deep = deep.below()) {
			if (level().getFluidState(deep).is(net.minecraft.tags.FluidTags.LAVA)) hot = true;
			else if (floor(deep) && i < 4 || !level().getFluidState(deep).isEmpty()) return false;
			else if (floor(deep)) break;
		}
		Vec3 best = null;
		for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 0, 2))) {
			Vec3 at = Vec3.atBottomCenterOf(p.above());
			if (p.equals(pos) || !floor(p) || !empty(p.above()) || !empty(p.above(2)) || !straight(body.position(), at)) continue;
			if (best == null || at.distanceTo(body.position()) < best.distanceTo(body.position())) best = at;
		}
		// Back and forth for ages, and still the same stone.
		sawn = time - sawing < 12 ? sawn + 1 : 0;
		sawing = time;
		if (sawn > 70 && !hot) return false;
		if (best == null) {
			if (!hot && !nether()) return false;
			// There is nowhere to step to, and down there is nothing good.
			scalded = time;
			stopMining();
			bad.put(pos.immutable(), time + 900);
			path = List.of();
			lost += 20;
			return true;
		}
		dir = best.subtract(body.position());
		sneak = true;
		return true;
	}

	public void stopMining() {
		if (breaking != null) level().destroyBlockProgress(body.getId(), breaking, -1);
		breaking = null;
		progress = 0;
		crack = -1;
	}

	// ------------------------------------------------------------------ the ground

	public boolean floor(BlockPos pos) {
		double top = Route.top(level(), pos, level().getBlockState(pos));
		return top > 0.4 && top <= 1.01;
	}

	/** Nothing in the way, neither a wall nor a hole. */
	public boolean straight(Vec3 to) {
		return straight(body.position(), to);
	}

	private boolean straight(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from).multiply(1, 0, 1);
		double far = way.length();
		if (far > 30) return false;
		if (far < 0.01) return true;
		Vec3 d = way.scale(1 / far), wide = new Vec3(-d.z, 0, d.x).scale(0.34);
		int y = Mth.floor(from.y + 0.2);
		for (double i = 0.3; i <= far; i += 0.45) for (int s = -1; s <= 1; s += 2) {
			Vec3 at = from.add(d.scale(i)).add(wide.scale(s));
			BlockPos feet = BlockPos.containing(at.x, y, at.z);
			Vec3 beside = from.add(d.scale(i)).add(wide.scale(s * 2.6));
			if (level().hasChunkAt(feet) && Route.nasty(level().getBlockState(BlockPos.containing(beside.x, y, beside.z)))) return false;
			if (!level().hasChunkAt(feet) || !empty(feet) || !empty(feet.above()) || !floor(feet.below()) || !level().getFluidState(feet).isEmpty()) return false;
		}
		return true;
	}

	/** Slows down and sneaks before he runs over an edge or into lava by mistake. */
	private void fear() {
		if (dir != null && dir.horizontalDistance() > 0.05 && !doing.equals("lava") && !doing.equals("push") && !body.isInLava()) {
			// Something hot has flowed in front of his feet since he last looked.
			Vec3 on = dir.multiply(1, 0, 1).normalize();
			for (double i = 0.5; i < (body.isSprinting() ? 2.4 : 1.4); i += 0.5) {
				BlockPos p = BlockPos.containing(body.position().add(on.scale(i)).add(0, 0.1, 0));
				if (!level().getFluidState(p).is(FluidTags.LAVA) && !level().getFluidState(p.above()).is(FluidTags.LAVA)) {
					if (Route.top(level(), p, level().getBlockState(p)) > 0.6) break;
					continue;
				}
				bad.put(p, time + 200);
				bad.put(p.below(), time + 200);
				path = List.of();
				planned = Math.min(planned, time - 8);
				if (body.onGround()) dir = i < 1.2 ? on.scale(-1) : null;
				jump = sprint = brave = false;
				if (dir == null) return;
				break;
			}
		}
		if (brave || dir == null || !body.onGround() || jump && dir.horizontalDistance() > 1.5 && step < path.size()) return;
		Vec3 now = body.getDeltaMovement().multiply(1, 0, 1), d = dir.multiply(1, 0, 1);
		if (d.lengthSqr() < 1e-4) return;
		Vec3 at = body.position().add(now.scale(2.6)).add(d.normalize().scale(0.25));
		if (safe(at)) return;
		sneak = true;
		sprint = false;
		// Sneaking holds nobody back who jumps.
		if (purse != null && !doing.equals("pillar") && !doing.equals("leap")) jump = false;
		if (doing.equals("fight")) {
			side = -side;
			if (!safe(body.position().add(d.normalize().scale(0.6)))) dir = null;
		}
	}

	/** High above the lava nobody hops about, and whoever is in the air there gets his feet back over something. */
	private void abyss() {
		if (doing.equals("leap") || doing.equals("push") || doing.equals("peek") || body.isInLava() || body.isInWater() || body.isPassenger()) return;
		Vec3 pos = body.position(), v = body.getDeltaMovement().multiply(1, 0, 1);
		Route.Step now = step < path.size() ? path.get(step) : null;
		if (now != null && (now.move() == Route.Move.DROP || now.move() == Route.Move.LEAP)) return;
		if (body.onGround()) {
			if (!jump || doing.equals("pillar")) return;
			Vec3 on = dir == null || dir.horizontalDistance() < 0.05 ? Vec3.ZERO : dir.multiply(1, 0, 1).normalize();
			boolean stair = now != null && now.move() == Route.Move.UP && floor(now.pos().below());
			for (double i = 0.4; i < 2.9 && !stair; i += 0.6) if (!below(pos.add(on.scale(i)).add(v.scale(3)))) {
				jump = sprint = false;
				sneak = true;
				return;
			}
			return;
		}
		if (body.fallDistance > 1.5 || below(pos.add(v.scale(4)))) return;
		Vec3 best = null;
		for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(pos).offset(-2, -3, -2), BlockPos.containing(pos).offset(2, -1, 2))) {
			if (p.getY() + 1 > pos.y + 0.1 || !floor(p) || !empty(p.above()) || !empty(p.above(2))) continue;
			Vec3 to = Vec3.atBottomCenterOf(p.above());
			if (best == null || to.subtract(pos).horizontalDistance() - to.y * 0.3 < best.subtract(pos).horizontalDistance() - best.y * 0.3) best = to;
		}
		if (best == null) return;
		dir = best.subtract(pos);
		if (dir.horizontalDistance() < 0.15) dir = null;
		sprint = false;
	}

	boolean safe(Vec3 at) {
		Vec3 now = at.subtract(body.position()).multiply(1, 0, 1);
		Vec3 wide = now.lengthSqr() < 1e-4 ? Vec3.ZERO : new Vec3(-now.z, 0, now.x).normalize().scale(0.35);
		for (int s = -1; s <= 1; s += 2) {
			BlockPos p = BlockPos.containing(at.x + wide.x * s, at.y + 0.1, at.z + wide.z * s);
			if (Route.nasty(level().getBlockState(p))) return false;
		}
		return below(at);
	}

	private boolean below(Vec3 at) {
		BlockPos p = BlockPos.containing(at.x, at.y + 0.1, at.z);
		for (int i = 0; i < 5; i++, p = p.below()) {
			BlockState s = level().getBlockState(p);
			if (s.getFluidState().is(FluidTags.LAVA) || s.is(net.minecraft.tags.BlockTags.FIRE)) return false;
			if (!s.getFluidState().isEmpty() || Route.top(level(), p, s) > 0) return true;
		}
		return false;
	}

	// ------------------------------------------------------------------ mouse and keyboard

	static float yaw(Vec3 d) {
		return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
	}

	public void look(Vec3 at) {
		Vec3 d = at.subtract(body.getEyePosition());
		// For one small step to the side nobody turns around.
		if (d.horizontalDistance() > (!quick && doing.equals("travel") && Math.abs(Mth.wrapDegrees(yaw(d) - body.getYHeadRot())) > 20 ? 0.75 : 0.05)) wishYaw = yaw(d);
		else if (!looking) wishYaw = body.getYHeadRot();
		wishPitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
		looking = true;
	}

	/** Nobody aims at the exact middle of a block. Any spot on it will do, the one that is nearest to where he looks anyway. */
	private Vec3 ease(Vec3 mid) {
		Vec3 eye = body.getEyePosition(), at = eye.add(body.getLookAngle().scale(mid.distanceTo(eye))).subtract(mid);
		return mid.add(Math.clamp(at.x, -0.3, 0.3), Math.clamp(at.y, -0.3, 0.3), Math.clamp(at.z, -0.3, 0.3));
	}

	/** A hand on a mouse: starts slowly, is fast in the middle, overshoots a little and never rests completely. */
	private void mouse() {
		float yaw = body.getYHeadRot(), pitch = body.getXRot(), most = quick ? 48 : 30, gain = quick ? 0.5F : 0.36F, wrist = 0.65F, shake = 1;
		if (skill > 0) {
			most *= skill > 1 ? 1.8F : 1.3F;
			gain *= skill > 1 ? 1.45F : 1.2F;
			wrist = skill > 1 ? 0.85F : 0.75F;
			shake = skill > 1 ? 0.3F : 0.6F;
		} else if (skill < 0) most *= 0.7F;
		if (purse != null) {
			gain *= habits.hand();
			most *= habits.hand();
		}
		if (!quick && (calm || foe() == null)) {
			// On his way somewhere nobody tears the mouse around. He turns into a bend, and the keys do the rest.
			boolean works = doing.equals("mine") || doing.equals("gather");
			gain = works ? 0.5F : wary ? 0.42F : 0.28F;
			most = works ? 40 : 26;
			wrist = works ? 0.75F : 0.55F;
		}
		float left = looking ? Mth.wrapDegrees(wishYaw - yaw) : 0, down = looking ? wishPitch - pitch : 0;
		// A hair beside it is close enough.
		if (Math.abs(left) < 3) left *= Math.abs(left) / 3;
		if (Math.abs(down) < 3) down *= Math.abs(down) / 3;
		turning += (Math.clamp(left * gain, -most, most) - turning) * wrist;
		tilting += (Math.clamp(down * gain, -most, most) - tilting) * wrist;
		shakeYaw = shakeYaw * 0.8F + shake * (float) random.nextGaussian() * (0.12F + Math.abs(turning) * 0.03F);
		shakePitch = shakePitch * 0.8F + shake * (float) random.nextGaussian() * (0.08F + Math.abs(tilting) * 0.02F);
		yaw += turning + shakeYaw;
		body.setYRot(yaw);
		body.setYHeadRot(yaw);
		body.setXRot(Math.clamp(pitch + tilting + shakePitch, -90, 90));
	}

	/** Eight directions, nothing in between. */
	/** Everything one holds up slows down, except for a spear. */
	private boolean slows() {
		return body.isUsingItem() && !body.getUseItem().is(ItemTags.SPEARS);
	}

	private void keys() {
		float forward = 0, left = 0;
		if (dir != null && dir.horizontalDistance() > 1e-3) {
			float off = Mth.wrapDegrees(yaw(dir) - body.getYHeadRot()), size = Math.abs(off);
			if (!ahead || size < 75 || !body.onGround()) {
				if (size < 67.5F) forward = 1;
				else if (size > 112.5F) forward = -1;
				if (size > 22.5F && size < 157.5F) left = off > 0 ? -1 : 1;
			}
		}
		boolean run = sprint && forward > 0 && !sneak && !slows() && hungry > 6;
		if (run != body.isSprinting()) body.setSprinting(run);
		if (sneak != body.isShiftKeyDown()) body.setShiftKeyDown(sneak);
		float weight = 0.98F * (sneak || body.isVisuallyCrawling() ? 0.3F : 1) * (slows() ? 0.2F : 1);
		body.setSpeed((float) body.getAttributeValue(Attributes.MOVEMENT_SPEED));
		body.zza = forward * weight;
		body.xxa = left * weight;
		body.setJumping(jump);
		Legs.pose(body);
	}

	/** Notices that he gets nowhere. Hopping on the spot does not count, and neither does running in circles. */
	private void watch() {
		if (time % 10 != 0) return;
		if (breached) {
			camped = time;
			lost = 0;
			return;
		}
		boolean wants = switch (doing) {
			case "travel", "bridge", "pillar", "leap", "swim" -> true;
			default -> false;
		};
		Vec3 pos = body.position();
		boolean rises = doing.equals("pillar") || body.isInWater() || body.onClimbable();
		Vec3 way = pos.subtract(mark);
		boolean moves = way.horizontalDistance() > 0.3 || rises && Math.abs(way.y) > 0.3 || breaking != null || !wants;
		mark = pos;
		stuck = moves ? 0 : stuck + 10;
		lost = moves ? 0 : lost + 10;
		if (pos.distanceTo(camp) > 5) {
			camp = pos;
			camped = time;
		} else if (!wants && (breaking == null || doing.equals("gather"))) camped += 10;
		boolean circles = time - camped > 240;
		if (stuck < 40 && !circles) return;
		stuck = 0;
		camped = time - 120;
		// The next step was a bad idea. He takes another way for a while.
		bad.values().removeIf(until -> until < time);
		if (step < path.size() && bad.size() < 24) for (int i = step; i < Math.min(step + 2, path.size()); i++) bad.put(path.get(i).pos(), time + 400);
		side = -side;
		dodge = 12 + random.nextInt(14);
		path = List.of();
		stopMining();
	}

	// ------------------------------------------------------------------ hands

	public void hold(ItemStack s) {
		if (!fixed && !ItemStack.matches(body.getMainHandItem(), s)) body.setItemSlot(EquipmentSlot.MAINHAND, s.copy());
	}

	/** What is in the hand while nothing happens. Far away he looks at his compass from time to time, like every hunter. */
	public void rest() {
		boolean far = target != null && target.distanceTo(body) > 45 && !sees(target);
		if (far && fights && time % 300 < 34) {
			hold(new ItemStack(Items.COMPASS));
			if (looking && time % 300 > 6 && time % 300 < 26) wishPitch = 38;
		} else hold(weapon);
	}

	public void swing() {
		body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
	}

	public void noise(BlockPos pos, SoundEvent sound, float volume, float pitch) {
		if (sound != null) level().playSound(null, pos, sound, SoundSource.PLAYERS, volume, pitch);
	}

	private void noise(BlockPos pos, net.minecraft.core.Holder<SoundEvent> sound, float volume, float pitch) {
		noise(pos, sound.value(), volume, pitch);
	}
}
