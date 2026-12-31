package dev.kilabor.mc;

import dev.kilabor.sim.Arena;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Grid;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.Mob;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Somebody real: a player, a monster or a bot whose health belongs to the game. Blows go through the damage rules of
 * Minecraft, with its armor, shields and push.
 */
public final class Linked extends Fighter {
	public LivingEntity entity;
	/** Whether the networks move it. Otherwise it is only watched. */
	private final boolean own;
	private double px, py, pz;
	private boolean known;
	private float before;
	/** The damage since the last look came from the own side and is already counted. */
	private boolean told;
	private float charged = 1;
	/** How strong the last blow of a player was. */
	public float lastCharge = 1;
	/** The fight this belongs to and who gets the credit for damage. */
	public Arena arena;
	public Fighter foe;

	public Linked(LivingEntity entity, boolean own) {
		this.entity = entity;
		this.own = own;
		width = entity.getBbWidth();
		height = entity.getBbHeight();
		eye = entity.getEyeHeight();
		kind = entity instanceof Player || entity instanceof BotEntity ? 0 : kind(entity);
		pull();
		before = health;
	}

	private static int kind(LivingEntity e) {
		String id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
		return switch (id) {
			case "skeleton", "stray", "bogged", "pillager", "witch" -> Mob.SKELETON;
			case "spider", "cave_spider" -> Mob.SPIDER;
			case "creeper" -> Mob.CREEPER;
			case "enderman" -> Mob.ENDERMAN;
			case "blaze", "ghast" -> Mob.BLAZE;
			case "ravager", "hoglin", "warden", "iron_golem" -> Mob.RAVAGER;
			case "ender_dragon" -> Mob.DRAGON;
			default -> Mob.ZOMBIE;
		};
	}

	/** Takes over what the game knows. */
	public void pull() {
		health = entity.getHealth();
		maxHealth = entity.getMaxHealth();
		dead = entity.isDeadOrDying() || entity.isRemoved();
		invulnerable = entity.damageCooldownTime;
		if (health < before - 0.01F) {
			sinceHurt = 0;
			combo = 0;
			hitsTaken++;
			taken += before - health;
			if (arena != null && !told) {
				if (foe != null && own) {
					// A real player has hit the bot.
					foe.hits++;
					foe.combo++;
					foe.bestCombo = Math.max(foe.bestCombo, foe.combo);
					foe.dealt += before - health;
				}
				arena.hurt(this, foe, before - health);
			}
		}
		told = false;
		before = health;
		if (own) {
			// The push of a blow is in there.
			vx = entity.getDeltaMovement().x;
			vy = entity.getDeltaMovement().y;
			vz = entity.getDeltaMovement().z;
			return;
		}
		x = entity.getX();
		y = entity.getY();
		z = entity.getZ();
		if (known) {
			vx = x - px;
			vy = y - py;
			vz = z - pz;
		}
		known = true;
		px = x;
		py = y;
		pz = z;
		yaw = wrap(entity.getYHeadRot());
		pitch = entity.getXRot();
		ground = entity.onGround();
		sprint = entity.isSprinting();
		sneak = entity.isCrouching();
		jump = vy > 0.2;
		if (!(entity instanceof Player p)) return;
		double sin = Math.sin(yaw * DEG), cos = Math.cos(yaw * DEG), f = -sin * vx + cos * vz, s = cos * vx + sin * vz;
		forward = f > 0.04 ? 1 : f < -0.04 ? -1 : 0;
		strafe = s > 0.05 ? 1 : s < -0.05 ? -1 : 0;
		ItemStack held = p.getMainHandItem();
		slot = held.is(ItemTags.AXES) ? AXE : held.is(Items.BOW) ? BOW : SWORD;
		using = p.isUsingItem() ? using + 1 : 0;
		// Every click starts the strength of the next blow from zero.
		float charge = p.getAttackStrengthScale(0);
		if (charge < charged) {
			lastCharge = charged;
			swings++;
			sinceHit = 0;
		}
		charged = charge;
	}

	@Override
	public boolean shielding() {
		return own ? super.shielding() : entity.isBlocking();
	}

	@Override
	public float charge() {
		return entity instanceof Player p ? p.getAttackStrengthScale(0.5F) : super.charge();
	}

	@Override
	public void turn(float dy, float dp) {
		if (own) super.turn(dy, dp);
	}

	@Override
	public void hands(Arena a) {
		if (own) super.hands(a);
		else {
			sinceHit++;
			sinceHurt++;
		}
	}

	@Override
	public void physics(Grid g) {
		if (own) super.physics(g);
	}

	@Override
	public boolean hurt(Arena a, Fighter by, float damage, double fromX, double fromZ, boolean axe) {
		if (dead || !(entity.level() instanceof ServerLevel level)) return false;
		LivingEntity who = by instanceof Linked l ? l.entity : null;
		DamageSource source = who == null ? level.damageSources().generic() : level.damageSources().mobAttack(who);
		boolean block = entity.isBlocking();
		float had = entity.getHealth();
		boolean hit = entity.hurtServer(level, source, damage);
		float lost = had - entity.getHealth();
		if (hit && by != null && lost > 0) {
			by.dealt += lost;
			a.hurt(this, by, lost);
			told = true;
		}
		if (!hit && block) {
			shieldBlocks++;
			// The game only lets real weapons of players break a shield, so that is done here.
			if (axe && entity instanceof Player p) {
				p.getCooldowns().addCooldown(p.getUseItem().isEmpty() ? new ItemStack(Items.SHIELD) : p.getUseItem(), 100);
				p.stopUsingItem();
			}
		}
		dead = entity.isDeadOrDying();
		return hit;
	}

	@Override
	public void knock(double strength, double dx, double dz) {
		if (own) {
			super.knock(strength, dx, dz);
			return;
		}
		if (entity.level() instanceof ServerLevel level) entity.knockback(strength, dx, dz, level.damageSources().generic(), 1);
		entity.syncVelocity = true;
	}

	@Override
	public void lose(Arena a, Fighter by, float amount) {
		if (own && entity.level() instanceof ServerLevel level) entity.hurtServer(level, amount >= 1000 ? level.damageSources().fellOutOfWorld() : lava ? level.damageSources().lava() : level.damageSources().fall(), amount);
		dead = entity.isDeadOrDying();
		health = entity.getHealth();
	}

	/** What the bot has in its pockets as far as fighting is concerned. */
	public void arm(Kit k) {
		float h = health;
		boolean d = dead;
		kit = k;
		arrows = k.arrows();
		blocks = k.blocks();
		bucket = k.bucket();
		apples = k.apples();
		if (!has(slot)) slot = k.sword() > 0 ? SWORD : k.axe() > 0 ? AXE : SWORD;
		health = h;
		dead = d;
	}

	/** Called when somebody is put on the starting place of an exercise. */
	public interface Start {
		void at(double x, double y, double z, float yaw);
	}

	public Start start;

	@Override
	public void place(double x, double y, double z, float yaw) {
		super.place(x, y, z, yaw);
		known = false;
		if (start != null) start.at(x, y, z, yaw);
	}

	@Override
	public void equip(Kit k) {
		super.equip(k);
		entity.setHealth(entity.getMaxHealth());
		pull();
		before = health;
	}
}
