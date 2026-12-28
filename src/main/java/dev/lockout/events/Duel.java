package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everybody fights against a copy of one of the others, with the things that one has in the pockets. Who is alone fights against himself. */
final class Duel extends Run {
	private final Map<UUID, Twin> twins = new HashMap<>();

	private final class Twin {
		final ServerPlayer owner;
		/** Whose looks and things he has. */
		final ServerPlayer face;
		final Puppet body;
		final Human human;
		final List<ItemStack> loot = new ArrayList<>();
		int cheer = -1;
		boolean over;

		Twin(ServerPlayer owner, ServerPlayer face, Puppet body) {
			this.owner = owner;
			this.face = face;
			this.body = body;
			human = new Human(body, hands(), random);
			human.strength = 0.8;
			human.boxes = 1;
			human.limit = (victim, amount) -> victim instanceof ServerPlayer p ? spare(p, amount) : amount;
			// Without blocks in his pockets he starts with a little dirt, or he would never get up to anybody.
			human.material = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
			human.blocks = 16;
			pack();
		}

		/** Goes through the pockets of the original and copies what is useful. */
		private void pack() {
			Inventory inv = face.getInventory();
			double best = 0;
			int most = 0;
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack s = inv.getItem(i);
				if (s.isEmpty() || Marks.borrowed(s)) continue;
				ItemStack copy = s.copy();
				loot.add(copy);
				if (i >= 36 && i < 40) continue;
				double damage = Human.damage(s);
				if (damage > best) {
					best = damage;
					human.weapon = copy;
				}
				if (s.is(Items.BOW)) human.bow = copy;
				if (s.is(Items.ARROW)) human.arrows += s.getCount();
				if (s.is(Items.ENDER_PEARL)) human.pearls += s.getCount();
				if (s.is(Items.LAVA_BUCKET)) human.lava = true;
				if (s.is(Items.WATER_BUCKET)) human.bucket = true;
				if (s.is(ItemTags.PICKAXES)) human.pickaxe = copy;
				if (s.is(ItemTags.AXES)) human.axe = copy;
				if (s.is(ItemTags.SHOVELS)) human.shovel = copy;
				if (s.is(Items.SHIELD)) body.setItemSlot(EquipmentSlot.OFFHAND, copy.copy());
				if (s.has(DataComponents.FOOD)) human.food.add(copy.copy());
				if (s.getItem() instanceof BlockItem b) {
					BlockState state = b.getBlock().defaultBlockState();
					if (!state.hasBlockEntity() && !(b.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) && state.isCollisionShapeFullBlock(owner.level(), BlockPos.ZERO) && s.getCount() > most) {
						most = s.getCount();
						human.material = state;
						human.blocks = Math.max(16, most);
					}
				}
			}
			for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) body.setItemSlot(slot, face.getItemBySlot(slot).copy());
			ItemStack off = face.getOffhandItem();
			if (off.has(DataComponents.DEATH_PROTECTION)) body.setItemSlot(EquipmentSlot.OFFHAND, off.copy());
			human.hold(human.weapon);
		}

		void tick() {
			if (over) return;
			ServerLevel level = (ServerLevel) body.level();
			if (!body.isAlive()) {
				lose();
				return;
			}
			if (cheer >= 0) {
				// Bad winners look down and sneak up and down.
				human.tick();
				if (cheer-- == 0) vanish();
				return;
			}
			if (!owner.isAlive() || owner.level() != level) {
				if (!owner.isAlive()) {
					failed(owner);
					cheer = 50;
					human.target = null;
					human.celebrate();
				} else vanish();
				return;
			}
			human.target = owner;
			human.tick();
		}

		private void lose() {
			over = true;
			ServerLevel level = (ServerLevel) body.level();
			Vec3 at = body.position().add(0, 0.6, 0);
			farParticles(level, ParticleTypes.SOUL, at, 26, 0.4, 0.06);
			farParticles(level, ParticleTypes.TOTEM_OF_UNDYING, at, 60, 0.4, 0.5);
			// Part of what he had on him.
			int things = Math.min(loot.size(), 3 + loot.size() / 8);
			for (int i = 0; i < things; i++) {
				ItemStack s = loot.remove(random.nextInt(loot.size()));
				if (Marks.locked(s)) continue;
				if (s.getCount() > 1) s.setCount(Math.max(1, s.getCount() / 2));
				drop(level, at, s);
			}
			sound(owner, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1);
			win(owner, 2);
			if (twins.values().stream().allMatch(t -> t.over)) endNow();
			match.markDirty();
		}

		void vanish() {
			over = true;
			if (body.level() instanceof ServerLevel level) particles(level, ParticleTypes.LARGE_SMOKE, body.position().add(0, 1, 0), 30, 0.3, 0.03);
			body.discard();
			if (twins.values().stream().allMatch(t -> t.over)) endNow();
			match.markDirty();
		}
	}

	@Override
	protected void start() {
		each(p -> {
			List<ServerPlayer> others = players().stream().filter(o -> o != p).toList();
			ServerPlayer face = others.isEmpty() ? p : choose(others);
			BlockPos spot = spot(p, 5, 8);
			Vec3 at = spot == null ? p.position() : center(spot);
			Puppet body = new Puppet(p.level());
			body.snapTo(at.x, at.y, at.z, 0, 0);
			body.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(face.getGameProfile()));
			body.setCustomName(face.getDisplayName());
			body.setCustomNameVisible(true);
			body.setHideDescription(true);
			adopt(body);
			if (!p.level().addFreshEntity(body)) return;
			twins.put(p.getUUID(), new Twin(p, face, body));
			particles(p.level(), ParticleTypes.REVERSE_PORTAL, at.add(0, 1, 0), 60, 0.4, 0.2);
			sound(body, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.3F, 0.7F);
			sound(body, SoundEvents.RAID_HORN, 6, 1.2F);
		});
		if (twins.isEmpty()) endNow();
		match.markDirty();
	}

	@Override
	protected void tick() {
		if (time < 30) {
			for (Twin t : twins.values()) {
				t.human.stare(t.owner.getEyePosition());
			}
			return;
		}
		List.copyOf(twins.values()).forEach(Twin::tick);
		if (every(5)) match.markDirty();
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		Twin t = twins.get(viewer.getUUID());
		if (t == null) return;
		tag.putInt("twin", t.body.getId());
		tag.putFloat("health", t.body.getHealth() + t.body.getAbsorptionAmount());
		if (t.face != t.owner) tag.putString("foe", t.face.getPlainTextName());
		tag.putBoolean("over", t.over);
	}
}
