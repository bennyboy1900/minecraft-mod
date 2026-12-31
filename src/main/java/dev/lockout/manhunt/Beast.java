package dev.lockout.manhunt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/** A creature that has joined an army. It fights the way it always does, but somebody tells it whom. */
final class Beast extends Troop {
	/** These would never hurt a fly, or cannot do it to somebody like this. In here they bite. */
	private static final Set<String> MEEK = Set.of("cow", "pig", "sheep", "chicken", "villager", "snow_golem", "giant", "slime", "magma_cube", "llama", "goat", "ghast");
	private static final Set<String> SHY = Set.of("zombie", "husk", "drowned", "zombified_piglin", "skeleton", "stray", "bogged", "wither_skeleton");

	final String kind;
	private Mob mob;
	private int bitten, lost;

	Beast(War war, int id, int team, int number, String kind) {
		super(war, id, team, number, Role.SOLDIER, 1);
		this.kind = kind;
	}

	@Override
	public Component name() {
		return Component.translatable("lockout.show.named", Names.of(id), Component.translatable("entity.minecraft." + kind));
	}

	@Override
	public String face() {
		return "mob:" + kind;
	}

	@Override
	public String role() {
		return "mob:" + kind;
	}

	@Override
	public String plan() {
		return "beast";
	}

	@Override
	public List<ItemStack> pockets() {
		return pack.items;
	}

	/** He cannot do much with it, but he can wear it or hold it. */
	@Override
	public void give(ItemStack stack) {
		if (mob == null) return;
		EquipmentSlot slot = mob.getEquipmentSlotForItem(stack);
		if (mob.getItemBySlot(slot).isEmpty() || slot != EquipmentSlot.MAINHAND) mob.setItemSlot(slot, stack);
		else pack.add(stack);
	}

	@Override
	void enter(Vec3 at, boolean named) {
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(kind));
		ServerLevel level = world();
		if (!(type.create(level, EntitySpawnReason.EVENT) instanceof Mob m)) throw new IllegalStateException("No creature: " + kind);
		mob = m;
		m.snapTo(at.x, at.y + 0.1, at.z, team == 0 ? -90 : 90, 0);
		m.setYHeadRot(m.getYRot());
		m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), EntitySpawnReason.EVENT, null);
		m.stopRiding();
		if (m.isBaby()) m.setBaby(false);
		if (m instanceof net.minecraft.world.entity.monster.hoglin.Hoglin h) h.setImmuneToZombification(true);
		if (m instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin p) p.setImmuneToZombification(true);
		m.setPersistenceRequired();
		m.setCanPickUpLoot(false);
		m.setCustomName(name());
		m.setCustomNameVisible(named);
		if (m.getAttribute(Attributes.FOLLOW_RANGE) != null) m.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(48);
		body = m;
		pos = at;
		// Between two panes of glass there is room for one block and nothing else.
		if (war.field().flat && m.getBbWidth() > 0.9F) m.getAttribute(Attributes.SCALE).setBaseValue(Math.max(0.0625, 0.88 / m.getBbWidth()));
		level.addFreshEntity(m);
		level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.6, at.z, 6, 0.4, 0.5, 0.4, 0.02);
		m.setNoAi(!war.open());
	}

	@Override
	void sort() {
	}

	@Override
	void dress() {
	}

	@Override
	void spill(int most) {
	}

	@Override
	void inherit(Troop from) {
	}

	@Override
	String weaponIcon() {
		return kind.equals("giant") ? "zombie_head" : kind + "_spawn_egg";
	}

	@Override
	void tick() {
		if (dead || waits()) return;
		if (body.isDeadOrDying() || body.isRemoved()) {
			// No children: they would belong to nobody.
			if (mob instanceof net.minecraft.world.entity.monster.cubemob.Slime s) s.setSize(1, false);
			die();
			return;
		}
		age++;
		pos = body.position();
		if (pos.y < war.field().low - 4) {
			body.hurtServer(world(), body.damageSources().fellOutOfWorld(), 100000);
			return;
		}
		boolean held = war.held(this), free = war.open() && !held;
		if (mob.isNoAi() == free) mob.setNoAi(!free);
		if (!free) {
			doing = held ? "held" : "wait";
			return;
		}
		if (SHY.contains(kind) && body.isOnFire() && !body.isInLava() && world().canSeeSky(body.blockPosition())) body.clearFire();
		if (!war.field().inside(pos) && !war.field().map.equals("world")) {
			Vec3 home = war.field().home(team);
			mob.teleportTo(home.x, home.y, home.z);
			return;
		}
		if ((age + id) % 10 == 0) choose();
		if (foe == null || !foe.alive()) {
			doing = "march";
			return;
		}
		double reach = body.distanceTo(foe.body) - body.getBbWidth() / 2 - foe.body.getBbWidth() / 2;
		doing = reach < 6 ? "fight" : "hunt";
		if (MEEK.contains(kind) || lost > 6) bite(reach);
	}

	private void choose() {
		Troop near = war.choose(this, war.nearest(this, 40));
		Troop before = foe;
		Vec3 post = near == null ? war.post(this) : null;
		if (post != null) {
			// Somebody has told it where to stand.
			foe = null;
			mob.setTarget(null);
			if (post.distanceTo(pos) > 5 && mob.getNavigation().isDone()) {
				Vec3 step = post.subtract(pos).multiply(1, 0, 1);
				if (step.length() > 18) step = step.normalize().scale(18);
				Vec3 to = war.field().ground((int) Math.floor(pos.x + step.x) - war.field().mid.getX(), (int) Math.floor(pos.z + step.z) - war.field().mid.getZ());
				mob.getNavigation().moveTo(to.x, to.y, to.z, 1.2);
				lost = pos.distanceTo(mark) < 1.2 ? lost + 1 : 0;
				mark = pos;
				if (lost > 2) dig(step);
			}
			return;
		}
		foe = near != null ? near : war.prey(this);
		if (foe == null) return;
		LivingEntity to = foe.body;
		double far = to.distanceTo(body);
		// Too far for its own nose: a bit in that direction first.
		if (far > 24 && !(mob instanceof WitherBoss)) {
			Vec3 d = to.position().subtract(pos).multiply(1, 0, 1).normalize().scale(16);
			Vec3 at = war.field().flat || !mob.getNavigation().canNavigateGround() ? pos.add(d) : war.field().ground((int) Math.floor(pos.x + d.x) - war.field().mid.getX(), (int) Math.floor(pos.z + d.z) - war.field().mid.getZ());
			if (mob.getNavigation().isDone()) mob.getNavigation().moveTo(at.x, at.y, at.z, 1.2);
		}
		if (kind.equals("ghast")) mob.getMoveControl().setWantedPosition(pos.x + Math.clamp(to.getX() - pos.x, -8, 8) * (far > 14 ? 1 : 0), to.getY() + 7, war.field().flat ? pos.z : pos.z + Math.clamp(to.getZ() - pos.z, -8, 8) * (far > 14 ? 1 : 0), 1);
		if (mob.getTarget() != to || foe != before) mob.setTarget(to);
		if (mob instanceof NeutralMob angry) angry.setTimeToRemainAngry(1200);
		if (mob instanceof WitherBoss w) for (int i = 0; i < 3; i++) w.setAlternativeTarget(i, to.getId());
		if (mob instanceof Warden w) {
			// Without this it digs itself in after five seconds.
			w.getBrain().setMemoryWithExpiry(MemoryModuleType.DIG_COOLDOWN, net.minecraft.util.Unit.INSTANCE, 1200);
			w.increaseAngerAt(to, 150, false);
			w.setAttackTarget(to);
		} else if (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, net.minecraft.world.entity.ai.memory.MemoryStatus.REGISTERED)) mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, to);
		// In front of a wall for a long time. Whoever cannot build has to go through it.
		lost = pos.distanceTo(mark) < 1.2 && far > 1.6 + (body.getBbWidth() + to.getBbWidth()) / 2 ? lost + 1 : 0;
		mark = pos;
		if (lost > 5 && lost % 3 == 0 && war.breaks() && !List.of("skeleton", "blaze", "ghast", "wither", "breeze").contains(kind)) dig(to.position().subtract(pos));
	}

	private Vec3 mark = Vec3.ZERO;

	/** Claws, teeth, patience. */
	private void dig(Vec3 to) {
		Vec3 d = to.multiply(1, 0, war.field().flat ? 0 : 1).normalize();
		var box = body.getBoundingBox().move(d.scale(0.8)).move(0, to.y < -2 ? -1 : to.y > 2 ? 1 : 0, 0).deflate(0.05);
		int most = 12;
		for (BlockPos p : BlockPos.betweenClosed(box)) {
			var s = world().getBlockState(p);
			float hard = s.getDestroySpeed(world(), p);
			if (s.isAir() || hard < 0 || hard > 20 || s.getCollisionShape(world(), p).isEmpty() || most-- <= 0) continue;
			world().destroyBlock(p.immutable(), false, body);
			war.taken(p.immutable());
		}
	}

	private void bite(double reach) {
		if (!kind.equals("slime") && !kind.equals("magma_cube") && age % 5 == 0 && !kind.equals("ghast")) mob.getNavigation().moveTo(foe.body, kind.equals("giant") ? 0.7 : 1.4);
		if (reach > 0.9 || age - bitten < 20 || Math.abs(foe.pos.y - pos.y) > body.getBbHeight() + 1) return;
		bitten = age;
		body.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		float amount = switch (kind) {
			case "giant" -> 25;
			case "slime", "magma_cube" -> 2 + 2 * mob.getBbWidth();
			case "chicken" -> 1;
			default -> 3;
		};
		foe.body.hurtServer(world(), body.damageSources().mobAttack(body), amount);
	}

	@Override
	void quit() {
		if (body != null) body.discard();
		body = null;
	}

	void bless(MobEffectInstance effect) {
		body.addEffect(effect);
	}
}
