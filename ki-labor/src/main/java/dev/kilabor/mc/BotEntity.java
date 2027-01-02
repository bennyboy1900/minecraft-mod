package dev.kilabor.mc;

import com.mojang.authlib.GameProfile;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Kit;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The visible body of a bot. It has no will and no legs of its own, both come from {@link Fighter} and the networks. */
public final class BotEntity extends Mannequin {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** Which bot of its group it is. */
	public int index;
	/** The rules of the simulation decide what hurts it, not the game. */
	public boolean virtual;
	/** Told about blows of real players in a virtual fight. */
	public java.util.function.BiConsumer<DamageSource, Float> struck;
	private int swings;
	/** Looks down at what the hands are making. */
	public boolean busy;
	/** Where it seems to look. The head follows the fighter a little softer, otherwise it would tremble. */
	private float yaw, pitch;
	private boolean wasUsing;

	public BotEntity(ServerLevel level, String name, int color, int index) {
		super(EntityTypes.MANNEQUIN, level);
		this.index = index;
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.1);
		setHealth(20);
		// Everybody gets one of the skins the game brings along.
		setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes((name + index).getBytes(StandardCharsets.UTF_8)), "Bot")));
		setHideDescription(true);
		setCustomName(Component.literal(name).withColor(color));
		setCustomNameVisible(true);
		setSilent(false);
	}

	private boolean crowned;

	/** Whoever is in first place can be recognized from afar. */
	void crown(boolean first, String name, int color) {
		if (first == crowned) return;
		crowned = first;
		setCustomName(Component.literal(first ? "★ Platz 1: " + name : name).withColor(first ? 0xFFFFC83D : color));
	}

	/** Whoever is out of the fight can not be seen at all, armor and name included. */
	void vanish() {
		if (isInvisible()) return;
		setInvisible(true);
		setCustomNameVisible(false);
		for (EquipmentSlot s : SLOTS) put(s, Items.AIR);
		put(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		put(EquipmentSlot.OFFHAND, Items.AIR);
	}

	void appear() {
		setInvisible(false);
		setCustomNameVisible(true);
	}

	public void show(Vec3 pos, float yaw) {
		snapTo(pos.x, pos.y, pos.z, yaw, 0);
		this.yaw = yaw;
		pitch = 0;
		setYHeadRot(yaw);
		setYBodyRot(yaw);
	}

	/** Puts the body where the fighter is and gives it what the fighter holds. */
	public void follow(Fighter f, double ox, double oy, double oz) {
		setPos(f.x + ox, f.y + oy, f.z + oz);
		yaw = dev.kilabor.sim.Body.wrap(yaw + dev.kilabor.sim.Body.wrap(f.yaw - yaw) * 0.5F);
		pitch += ((busy ? 45 : f.pitch) - pitch) * 0.4F;
		setYRot(yaw);
		setXRot(pitch);
		setYHeadRot(yaw);
		setOnGround(f.ground);
		setDeltaMovement(f.vx, f.vy, f.vz);
		setSprinting(f.sprint);
		setShiftKeyDown(f.sneak);
		setPose(f.sneak ? Pose.CROUCHING : Pose.STANDING);
		fallDistance = 0;
		if (f.swings != swings) {
			swings = f.swings;
			swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
		}
		boolean using = f.using > 0;
		if (using && !wasUsing) startUsingItem(f.slot == Fighter.SWORD || f.slot == Fighter.AXE || f.slot == Fighter.MACE ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
		else if (!using && wasUsing) stopUsingItem();
		wasUsing = using;
	}

	/** The same for somebody who learns to play from nothing. */
	public void follow(dev.kilabor.life.Life f, double ox, double oy, double oz) {
		setPos(f.x + ox, f.y + oy, f.z + oz);
		yaw = dev.kilabor.sim.Body.wrap(yaw + dev.kilabor.sim.Body.wrap(f.yaw - yaw) * 0.6F);
		pitch += (f.pitch - pitch) * 0.6F;
		setYRot(yaw);
		setXRot(pitch);
		setYHeadRot(yaw);
		setOnGround(f.ground);
		setDeltaMovement(f.vx, f.vy, f.vz);
		setSprinting(f.sprint);
		setShiftKeyDown(f.sneak);
		setPose(f.sneak ? Pose.CROUCHING : Pose.STANDING);
		fallDistance = 0;
		if (f.swings != swings) {
			swings = f.swings;
			swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
		}
		put(EquipmentSlot.MAINHAND, f.hand == null ? Items.AIR : Things.item(f.hand));
	}

	public void wear(Kit k) {
		for (int i = 0; i < 4; i++) put(SLOTS[i], Gear.armor(home(), k, i));
		put(EquipmentSlot.OFFHAND, k.shield() ? Items.SHIELD : k.arms().totems() > 0 ? Items.TOTEM_OF_UNDYING : Items.AIR);
	}

	public void hold(Fighter f) {
		int what = f.slot * 4 + (f.slot == Fighter.BLOCK && f.blocks > 0 || f.slot == Fighter.BUCKET && f.bucket ? 1 : 0);
		if (what != held || f.kit != with) {
			put(EquipmentSlot.MAINHAND, switch (f.slot) {
				case Fighter.SWORD -> Gear.sword(home(), f.kit);
				case Fighter.AXE -> Gear.axe(home(), f.kit);
				case Fighter.BOW -> Gear.bow(home(), f.kit);
				case Fighter.BLOCK -> new ItemStack(f.blocks > 0 ? Items.COBBLESTONE : Items.AIR);
				case Fighter.BUCKET -> new ItemStack(f.bucket ? Items.WATER_BUCKET : Items.BUCKET);
				case Fighter.SPEAR -> Gear.spear(home());
				case Fighter.MACE -> Gear.mace(home(), f.kit);
				case Fighter.WIND -> new ItemStack(Items.WIND_CHARGE);
				case Fighter.CART -> new ItemStack(Items.TNT_MINECART);
				default -> new ItemStack(Items.GOLDEN_APPLE);
			});
			held = what;
			with = f.kit;
		}
		// The next one only comes into the hand after a moment, that is the chance to strike twice.
		if (!f.kit.shield() && f.kit.arms().totems() > 0) put(EquipmentSlot.OFFHAND, f.totems > 0 && f.totemWait == 0 ? Items.TOTEM_OF_UNDYING : Items.AIR);
	}

	private ServerLevel home() {
		return (ServerLevel) level();
	}

	/** What is in the hand, so that the stack is not made again in every tick. */
	private int held = -1;
	private Kit with;

	public void put(EquipmentSlot slot, Item item) {
		if (!getItemBySlot(slot).is(item) || item == Items.AIR && !getItemBySlot(slot).isEmpty()) setItemSlot(slot, new ItemStack(item));
	}

	public void put(EquipmentSlot slot, ItemStack item) {
		if (!ItemStack.isSameItemSameComponents(getItemBySlot(slot), item)) setItemSlot(slot, item);
	}

	@Override
	public void setItemSlot(EquipmentSlot slot, ItemStack item) {
		if (slot == EquipmentSlot.MAINHAND) held = -1;
		super.setItemSlot(slot, item);
	}

	/** The fighter does with its things what they do, here it only has to look like it. */
	@Override
	protected void updateUsingItem(ItemStack item) {
	}

	/** Told about gusts of wind, which are the only thing that also softens the fall. */
	Runnable blown;

	@Override
	public void onExplosionHit(net.minecraft.world.entity.@org.jspecify.annotations.Nullable Entity by) {
		super.onExplosionHit(by);
		if (blown != null && by instanceof net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge) blown.run();
	}

	@Override
	public void travel(Vec3 input) {
		// The fighter has already moved.
	}

	@Override
	protected void pushEntities() {
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean passenger) {
		return false;
	}

	@Override
	public boolean causeFallDamage(double distance, float factor, DamageSource source) {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!virtual) return super.hurtServer(level, source, amount);
		if (struck != null && source.getEntity() != null) struck.accept(source, amount);
		return true;
	}

	/** Turns red without losing anything. */
	void flash(DamageSource source) {
		if (level() instanceof ServerLevel s) {
			s.broadcastDamageEvent(this, source);
			playSound(SoundEvents.PLAYER_HURT, 0.6F, 1);
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PLAYER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PLAYER_DEATH;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
