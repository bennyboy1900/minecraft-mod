package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import dev.lockout.game.Marks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The world as always, only that one thing about it is completely wrong. */
final class OddEvents {
	private OddEvents() {
	}

	static List<EventDef> mechanics() {
		Group g = new Group("mechanics");
		g.add("all_edible", "cake", "good", 3, 75, 1.2, "food", s -> true, AllEdible::new);
		return g.list;
	}

	static List<EventDef> rules() {
		Group g = new Group("rules");
		g.add("sound_swap", "jukebox", "mixed", 2, 45, 1.1, "sound", s -> true, SoundSwap::new);
		// The sounds themselves are replaced by GoofySounds on the clients.
		g.add("goofy_pack", "anvil", "mixed", 3, 90, 1.2, "sound", s -> true, Quiet::new);
		g.add("wide", "pufferfish", "mixed", 3, 50, 1.2, "body size scale", s -> true, Wide.Everybody::new);
		return g.list;
	}

	static List<EventDef> mobs() {
		Group g = new Group("mobs");
		g.add("baby_alarm", "turtle_egg", "mixed", 3, 55, 1.1, "mobs scale", s -> s.players().stream().anyMatch(p -> !Run.mobs(p.level(), p.position(), 32).isEmpty()), Babies::new);
		return g.list;
	}

	/** Which sound became which is up to the clients. They all count with the same number, so everybody hears the same nonsense. */
	private static final class SoundSwap extends Run {
		@Override
		protected void start() {
			data.putInt("seed", random.nextInt());
			match.markDirty();
		}
	}

	// ------------------------------------------------------------------ babies

	private static final class Babies extends Run {
		private final Set<Mob> grown = new HashSet<>();
		private final Set<Mob> seen = new HashSet<>();

		@Override
		protected void tick() {
			if (!every(10)) return;
			for (ServerPlayer p : players()) for (Mob mob : mobs(p.level(), p.position(), 48)) {
				if (!seen.add(mob) || mob instanceof EnderDragon || mob.getType() == Trader.DOCTOR || isChanged(mob)) continue;
				boolean before = mob.isBaby();
				if (!before) {
					mob.setBaby(true);
					// Some have a real childhood, the rest just shrinks.
					if (mob.isBaby()) grown.add(mob);
					else change(mob, Attributes.SCALE, 0.45);
				}
				change(mob, Attributes.MOVEMENT_SPEED, mob instanceof AgeableMob ? 1.6 : 1.35);
				particles(p.level(), ParticleTypes.POOF, mob.position().add(0, mob.getBbHeight() / 2, 0), 8, 0.25, 0.03);
				if (random.nextInt(3) == 0) sound(mob, SoundEvents.CHICKEN_EGG, 0.7F, 1.6F);
			}
		}

		@Override
		protected void stop() {
			for (Mob mob : grown) if (mob.isAlive()) {
				if (mob instanceof AgeableMob child) child.setAge(0);
				else mob.setBaby(false);
			}
		}
	}

	// ------------------------------------------------------------------ food

	/** Items become real food, with everything the game does for food. Blocks are bitten off the world with empty hands. */
	private static final class AllEdible extends Run {
		private record Bite(BlockPos pos, int bites, int at) {
		}

		private final Map<UUID, Bite> bites = new HashMap<>();

		private static void serve(ItemStack stack) {
			if (stack.isEmpty() || stack.has(Marks.EDIBLE) || stack.has(DataComponents.CONSUMABLE) || Marks.locked(stack) || Marks.borrowed(stack)) return;
			Menu.Dish dish = Menu.of(stack);
			stack.set(DataComponents.FOOD, new FoodProperties(dish.food(), dish.full(), true));
			stack.set(DataComponents.CONSUMABLE, Consumable.builder().consumeSeconds(1.2F).build());
			stack.set(DataComponents.LORE, stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).withLineAdded(text(dish)));
			stack.set(Marks.EDIBLE, true);
		}

		private static Component text(Menu.Dish dish) {
			MutableComponent line = Component.translatable("event.lockout.all_edible.food", dish.food());
			if (dish.effect() != null) line.append(", ").append(Component.translatable(dish.effect().value().getDescriptionId())).append(" " + dish.seconds() + " s");
			if (!dish.special().isEmpty()) line.append(". ").append(Component.translatable("event.lockout.all_edible." + dish.special()));
			return line.withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GOLD));
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (every(5)) {
				Inventory inv = p.getInventory();
				for (int i = 0; i < inv.getContainerSize(); i++) serve(inv.getItem(i));
				for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8))) {
					if (item.getItem().has(Marks.EDIBLE)) continue;
					ItemStack stack = item.getItem().copy();
					serve(stack);
					item.setItem(stack);
				}
			}
			Bite bite = bites.get(p.getUUID());
			if (bite != null && time - bite.at > 12) {
				p.level().destroyBlockProgress(-p.getId(), bite.pos, -1);
				bites.remove(p.getUUID());
			}
		}

		@Override
		protected boolean useBlock(ServerPlayer p, BlockPos pos) {
			ServerLevel level = p.level();
			BlockState state = level.getBlockState(pos);
			if (!p.getMainHandItem().isEmpty() || state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 && !state.is(Blocks.LAVA)) return false;
			ItemStack taste = new ItemStack(state.getBlock());
			if (taste.isEmpty()) return false;
			Bite before = bites.get(p.getUUID());
			int n = before != null && before.pos.equals(pos) ? before.bites + 1 : 1;
			if (before != null && !before.pos.equals(pos)) level.destroyBlockProgress(-p.getId(), before.pos, -1);
			Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(0.6)).add(0, -0.15, 0);
			level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(taste)), at.x, at.y, at.z, 9, 0.12, 0.08, 0.12, 0.06);
			sound(p, SoundEvents.GENERIC_EAT, 0.9F, 0.8F + random.nextFloat() * 0.4F);
			if (n < 5) {
				level.destroyBlockProgress(-p.getId(), pos, n * 2);
				bites.put(p.getUUID(), new Bite(pos, n, time));
				return true;
			}
			bites.remove(p.getUUID());
			level.destroyBlockProgress(-p.getId(), pos, -1);
			level.destroyBlock(pos, false, p);
			Menu.Dish dish = Menu.of(taste);
			p.getFoodData().eat(new FoodProperties(dish.food(), dish.full(), true));
			p.sendOverlayMessage(text(dish));
			sound(p, SoundEvents.PLAYER_BURP, 0.6F, 1);
			taste(p, dish);
			return true;
		}

		@Override
		protected void eat(ServerPlayer p, ItemStack food) {
			if (food.has(Marks.EDIBLE)) taste(p, Menu.of(food));
		}

		private void taste(ServerPlayer p, Menu.Dish dish) {
			if (dish.effect() != null) p.addEffect(new MobEffectInstance(dish.effect(), dish.seconds() * 20, dish.level()));
			switch (dish.special()) {
				case "boom" -> {
					deadly(p, 13);
					p.level().explode(null, p.getX(), p.getY() + 1, p.getZ(), 2, Level.ExplosionInteraction.NONE);
					push(p, new Vec3(0, 0.9, 0));
				}
				case "hot" -> {
					p.igniteForSeconds(2);
					particles(p.level(), ParticleTypes.FLAME, p.getEyePosition().add(p.getLookAngle()), 40, 0.25, 0.12);
					sound(p, SoundEvents.BLAZE_SHOOT, 1, 0.8F);
				}
				case "teeth" -> {
					hurtBy(p, p.damageSources().generic(), 3);
					sound(p, SoundEvents.SKELETON_HURT, 1, 1.5F);
				}
				case "prick" -> hurtBy(p, p.damageSources().cactus(), 3);
				case "far" -> {
					BlockPos to = spot(p, 5, 14);
					if (to == null) return;
					Vec3 at = center(to);
					p.teleportTo(at.x, at.y, at.z);
					sound(p, SoundEvents.CHORUS_FRUIT_TELEPORT, 1, 1);
					particles(p.level(), ParticleTypes.PORTAL, at.add(0, 1, 0), 40, 0.4, 0.4);
				}
				default -> {
				}
			}
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				Forever.clean(p);
				for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(16))) if (item.getItem().has(Marks.EDIBLE)) {
					ItemStack stack = item.getItem().copy();
					Forever.clean(stack);
					item.setItem(stack);
				}
				p.inventoryMenu.broadcastChanges();
			}
		}
	}
}
