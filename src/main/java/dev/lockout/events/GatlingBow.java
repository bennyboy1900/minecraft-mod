package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A bow that shoots as long as the key is held, faster and faster. At the end it carries its owner through the air. */
public final class GatlingBow extends Run {
	/** Ticks from the first shot to full speed, and back again after letting go. */
	private static final int WARM = 120, COOL = 80;
	/** Creatures with more life than this are bosses, and a hit counts for them only as often as usual. */
	private static final float BOSS = 150;
	private static GatlingBow live;

	private final Set<UUID> given = new HashSet<>();
	private final Map<UUID, float[]> guns = new HashMap<>();

	// ---- the same sums on both sides

	/** Speed of the barrels one tick later, from 0 to 1. */
	public static float heat(float heat, boolean fires) {
		return Math.clamp(heat + (fires ? 1F / WARM : -1F / COOL), 0, 1);
	}

	/** Arrows per tick: two in a second at first, forty at the end. */
	public static float rate(float heat) {
		return 0.1F * (float) Math.pow(20, heat);
	}

	/** Recoil per tick. From the middle on it is stronger than gravity. */
	public static double thrust(float heat) {
		return 0.02 + 0.13 * heat;
	}

	public static boolean fires(LivingEntity who) {
		return who.isAlive() && who.isUsingItem() && who.getUseItem().has(Marks.GATLING);
	}

	// ---- arrows

	/** For everybody else it is an ordinary arrow. It does not stay for long, otherwise the ground would be full of them. */
	private static final class Shot extends Arrow {
		private static final int STAYS = 25, FLIES = 120;

		/** With forty of them every second, not all have to be heard. */
		private boolean silent;

		Shot(Level level, LivingEntity shooter, ItemStack bow) {
			super(level, shooter, new ItemStack(Items.ARROW), bow);
			pickup = Pickup.DISALLOWED;
			setBaseDamage(0.6);
		}

		@Override
		public void tick() {
			super.tick();
			if (!isRemoved() && (tickCount > FLIES || isInGround() && inGroundTime > STAYS)) discard();
		}

		@Override
		public void playSound(SoundEvent sound, float volume, float pitch) {
			if (!silent) super.playSound(sound, volume * 0.6F, pitch);
		}

		@Override
		protected void onHitEntity(EntityHitResult hit) {
			// After every hit the game lets nothing else through for half a second, so nine out of ten arrows would bounce off.
			if (hit.getEntity() instanceof LivingEntity body && (body instanceof Player || body.getMaxHealth() < BOSS)) body.damageCooldownTime = 0;
			super.onHitEntity(hit);
		}
	}

	private void shoot(ServerPlayer p, float heat) {
		ServerLevel level = p.level();
		Shot arrow = new Shot(level, p, p.getUseItem());
		arrow.setBaseDamage(0.6 + 0.4 * heat);
		arrow.silent = heat > 0.5F && random.nextInt(3) > 0;
		Vec3 look = p.getLookAngle();
		// Out of the barrels beside the eyes, not through the middle of the view.
		Vec3 side = p.getUpVector(1).scale(-0.2).add(look.cross(p.getUpVector(1)).scale(p.getMainHandItem() == p.getUseItem() ? 0.25 : -0.25));
		arrow.setPos(arrow.position().add(side));
		Projectile.spawnProjectileUsingShoot(arrow, level, new ItemStack(Items.ARROW), look.x, look.y, look.z, 3, 0.6F + 3.2F * heat);
	}

	// ---- the event

	@Override
	protected void start() {
		live = this;
	}

	@Override
	protected void join(ServerPlayer player) {
		if (!given.add(player.getUUID())) return;
		MagicBow.lend(player, Marks.GATLING, "gatling_bow", 0xFFA63D, "Full Auto", "Hold to shoot, faster and faster.", "Look down to fly.");
		Inventory inv = player.getInventory();
		// Nobody gets slower by shooting.
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).has(Marks.GATLING)) inv.getItem(i).set(DataComponents.USE_EFFECTS, new UseEffects(true, true, 1));
		sound(player, SoundEvents.PISTON_EXTEND, 0.8F, 1.5F);
		sound(player, SoundEvents.ARMOR_EQUIP_IRON, 1, 0.8F);
		particles(player.level(), ParticleTypes.CRIT, player.position().add(0, 1, 0), 30, 0.4, 0.2);
	}

	@Override
	protected void tick(ServerPlayer p) {
		float[] gun = guns.computeIfAbsent(p.getUUID(), k -> new float[]{0, 1});
		boolean fires = fires(p);
		if (fires) {
			gun[1] += rate(gun[0]);
			for (; gun[1] >= 1; gun[1]--) shoot(p, gun[0]);
			p.resetFallDistance();
		} else gun[1] = Math.min(1, gun[1] + 0.1F);
		gun[0] = heat(gun[0], fires);
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_FALL) ? 0 : amount;
	}

	@Override
	protected void stop() {
		if (live == this) live = null;
		for (ServerPlayer p : match.online()) {
			if (fires(p)) p.stopUsingItem();
			featherLanding(p, 400);
			if (!calm(p)) continue;
			sound(p, SoundEvents.ITEM_BREAK, 0.7F, 0.7F);
			say(p, "over");
		}
	}

	/** Called for a bow that is let go. True if there is nothing left to shoot. */
	public static boolean released(ItemStack bow, Entity shooter) {
		return bow.has(Marks.GATLING) && (!(shooter instanceof ServerPlayer p) || live != null && live.match.online().contains(p));
	}

	/** Takes the machine off everything a player carries. True if there was some. */
	static boolean calm(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) plain(inv.getItem(i));
		plain(player.containerMenu.getCarried());
		return MagicBow.calm(player, Marks.GATLING);
	}

	private static void plain(ItemStack bow) {
		if (bow.has(Marks.GATLING)) bow.set(DataComponents.USE_EFFECTS, bow.getItem().components().get(DataComponents.USE_EFFECTS));
	}

	static boolean over() {
		return live == null;
	}
}
