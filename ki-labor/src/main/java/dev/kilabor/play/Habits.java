package dev.kilabor.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * What makes a person out of somebody who can play: good and bad moments, a way of moving that changes in the middle
 * of a fight, an eye for what the other one is up to, and things nobody needs but everybody does.
 */
final class Habits {
	/** How somebody moves around the other one. */
	private enum Dance {STRAIGHT, CIRCLE, ZIGZAG, WAVE}

	/** How often each of them comes up, from beginner to somebody who does nothing else. */
	private static final double[][] TASTE = {{7, 3, 0, 0}, {3, 5, 1, 1}, {1, 3, 3, 3}, {0.6, 2, 4, 4}};
	/** Ticks until he has understood what he sees. */
	private static final int[] NOTICES = {16, 9, 5, 2};

	private final Human me;
	/** Without any of it, to see what it is worth. */
	boolean plain;
	/** 1 on a normal day, more when his hands are cold. */
	private double form = 1;
	private int formed, turn, flip, noticed, eager;
	private Dance dance = Dance.CIRCLE;
	private ItemEntity toy;
	private int thrown, airtime, played;

	Habits(Human me) {
		this.me = me;
	}

	private int grade() {
		return Math.clamp(me.skill + 1, 0, 3);
	}

	void tick() {
		if (me.time >= formed) {
			// Never the same for long, and with every grade less of a difference.
			formed = me.time + 90 + me.random.nextInt(260);
			double wide = new double[]{0.34, 0.24, 0.14, 0.07}[grade()];
			if (!plain) form = Math.clamp(0.4 * form + 0.6 * (1 + me.random.nextGaussian() * wide), 0.7, 1.7);
		}
		if (toy != null) juggle();
	}

	/** How sure his hand is right now. */
	float hand() {
		return (float) (1 / form);
	}

	double form() {
		return form;
	}

	/** Changes sides when and how he likes it, or when it has just hurt. @return how much he goes sideways */
	double strafe(boolean hurt) {
		if (plain) {
			if (me.random.nextInt(22) == 0) me.turnAround();
			return 0.75;
		}
		if (me.time >= turn) {
			turn = me.time + 25 + me.random.nextInt(70);
			double[] taste = TASTE[grade()];
			double at = me.random.nextDouble() * (taste[0] + taste[1] + taste[2] + taste[3]);
			for (Dance d : Dance.values()) if ((at -= taste[d.ordinal()]) <= 0) {
				dance = d;
				break;
			}
		}
		if (me.time >= flip || hurt && me.skill > 0 && me.random.nextInt(3) > 0) {
			me.turnAround();
			flip = me.time + switch (dance) {
				case STRAIGHT -> 60;
				case CIRCLE -> 26 + me.random.nextInt(40);
				case ZIGZAG -> 4 + me.random.nextInt(6);
				case WAVE -> 9 + me.random.nextInt(12);
			};
		}
		return switch (dance) {
			case STRAIGHT -> 0.15;
			case CIRCLE -> 0.75;
			case ZIGZAG -> 1;
			case WAVE -> 0.35 + 0.65 * Math.abs(Math.sin((flip - me.time) * 0.3));
		};
	}

	/** The other one has his hands full: eats, drinks, digs through a chest. There is no better moment. */
	boolean pounces(LivingEntity foe) {
		boolean busy = false;
		if (foe.isUsingItem()) {
			ItemStack in = foe.getUseItem();
			busy = in.has(DataComponents.CONSUMABLE) || in.is(Items.BOW) && foe.distanceTo(me.body) < 7;
		}
		if (foe instanceof Player p && p.containerMenu != p.inventoryMenu) busy = true;
		noticed = busy ? noticed + 1 : 0;
		if (noticed > NOTICES[grade()] * form) eager = 14;
		else if (eager > 0) eager--;
		return eager > 0 && me.skill >= 0;
	}

	boolean eager() {
		return eager > 0 && me.skill >= 0;
	}

	// ------------------------------------------------------------------ showing off

	/** Full speed, a bucket in his hand and nothing to do: throws it ahead of himself and runs into it. */
	void play(double far) {
		if (toy != null || me.time < played || me.skill < 2 || me.purse == null || !me.bucket || far < 12 || far > 70 || !me.body.onGround() || !me.body.isSprinting() || Lane.kind(me.level()) == net.minecraft.world.level.Level.NETHER) return;
		if (me.random.nextInt(50) > 0 || !roomy()) return;
		played = me.time + 300 + me.random.nextInt(700);
		airtime = 13 + me.random.nextInt(6);
		thrown = 0;
		Vec3 at = hand(0);
		toy = new ItemEntity(me.level(), at.x, at.y, at.z, new ItemStack(Items.WATER_BUCKET), 0, 0.2, 0);
		toy.setNeverPickUp();
		toy.noPhysics = true;
		me.level().addFreshEntity(toy);
		me.noise(me.body.blockPosition(), SoundEvents.SNOWBALL_THROW, 0.6F, 0.8F);
		me.swing();
	}

	/** Where it is: out in front of him and up, and back in his hand when he has caught up with it. */
	private Vec3 hand(double p) {
		Vec3 way = me.body.getDeltaMovement().multiply(1, 0, 1);
		way = way.lengthSqr() < 1e-3 ? me.body.getLookAngle().multiply(1, 0, 1).normalize() : way.normalize();
		return me.body.position().add(way.scale(0.6 + 3.1 * Math.sin(Math.PI * p))).add(0, 1.1 + 1.9 * Math.sin(Math.PI * p), 0);
	}

	private boolean roomy() {
		Vec3 way = me.body.getLookAngle().multiply(1, 0, 1).normalize();
		for (int i = 1; i < 6; i++) for (int y = 1; y < 4; y++) if (!me.empty(BlockPos.containing(me.body.position().add(way.scale(i)).add(0, y, 0)))) return false;
		return true;
	}

	private void juggle() {
		if (!toy.isAlive()) {
			toy = null;
			return;
		}
		if (++thrown >= airtime || !me.body.isAlive() || me.body.fallDistance > 2 || me.body.hurtTime > 8) {
			grab();
			return;
		}
		Vec3 next = hand((thrown + 1) / (double) airtime).add(me.body.getDeltaMovement());
		toy.setDeltaMovement(next.subtract(toy.position()).add(0, 0.04, 0));
		toy.needsSync = true;
		me.hold(ItemStack.EMPTY);
		if (thrown > 2) me.look(toy.position().lerp(me.body.getEyePosition().add(me.body.getDeltaMovement().normalize().scale(6)), 0.5));
	}

	/** It is back in his hand, or he was never good at this. */
	void grab() {
		if (toy == null) return;
		if (toy.isAlive()) {
			if (me.body.isAlive()) {
				me.body.take(toy, 1);
				me.noise(me.body.blockPosition(), SoundEvents.ITEM_PICKUP, 0.4F, 1.4F);
				me.hold(new ItemStack(Items.WATER_BUCKET));
			}
			toy.discard();
		}
		toy = null;
	}

	/** A look around now and then, further and longer the less there is to do. Nobody does that by the clock. */
	float glance(boolean chased) {
		if (me.time >= peeked) {
			peeked = me.time + (chased ? 70 + me.random.nextInt(90) : 260 + me.random.nextInt(500));
			peek = me.time + 10 + me.random.nextInt(10);
			peekAt = (me.random.nextBoolean() ? 1 : -1) * (18 + me.random.nextInt(24));
		}
		return me.time < peek ? peekAt : 0;
	}

	private int peeked, peek;
	private float peekAt;

	/** The first few blows of a beginner come long before his arm is ready. @return how far his arm has to be */
	double itch() {
		return grade() == 0 ? 0.45 + 0.4 * Math.clamp(form - 0.6, 0.0, 1.0) : 0.93;
	}
}
