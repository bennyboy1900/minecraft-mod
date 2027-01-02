package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import dev.lockout.game.Marks;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Armour, tools and hits: what players wear, carry and do with it. */
final class GearEvents {
	private static final List<String> TOOL_MATERIALS = List.of("wooden", "stone", "copper", "golden", "iron", "diamond", "netherite");
	private static final List<String> ARMOR_MATERIALS = List.of("leather", "copper", "golden", "chainmail", "iron", "diamond", "netherite");
	private static final Set<String> TOOLS = Set.of("sword", "pickaxe", "axe", "shovel", "hoe", "spear");
	private static final Set<String> ARMOR = Set.of("helmet", "chestplate", "leggings", "boots");
	private static final EquipmentSlot[] BODY = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private GearEvents() {
	}

	static List<EventDef> loot() {
		Group g = new Group("loot");
		g.add("armor_upgrade", "diamond_chestplate", "good", 2, 6, 1, "", s -> true, ArmorUpgrade::new);
		g.add("material_roulette", "smithing_table", "mixed", 3, 14, 1.2, "card", s -> s.players().stream().allMatch(p -> !Roulette.slots(p).isEmpty()), Roulette::new);
		return g.list;
	}

	static List<EventDef> mechanics() {
		Group g = new Group("mechanics");
		g.add("oven_pickaxe", "blast_furnace", "good", 2, 6, 1, "", s -> s.players().stream().anyMatch(p -> !marked(p, Marks.SMELTING)), () -> new Gift(Marks.SMELTING, "_pickaxe", Items.STONE_PICKAXE));
		g.add("auto_mlg", "water_bucket", "good", 3, 8, 1.1, "", s -> s.players().stream().anyMatch(p -> !marked(p, Marks.AUTO_MLG)), () -> new Gift(Marks.AUTO_MLG, "water_bucket", Items.WATER_BUCKET));
		g.add("lumberjack", "iron_axe", "good", 2, 6, 1, "", s -> s.players().stream().anyMatch(p -> !marked(p, Marks.FELLING)), () -> new Gift(Marks.FELLING, "_axe", Items.STONE_AXE));
		g.add("double_craft", "crafting_table", "good", 2, 60, 1.1, "crafting", s -> true, DoubleCraft::new);
		g.add("heavy_load", "anvil", "bad", 3, 45, 1.1, "speed", s -> s.players().stream().allMatch(p -> Weights.total(p) > 40), HeavyLoad::new);
		return g.list;
	}

	static List<EventDef> rules() {
		Group g = new Group("rules");
		g.add("combo", "nether_star", "good", 3, 50, 1.2, "health mobs card", s -> s.grounded(), Combo::new);
		return g.list;
	}

	private static boolean marked(ServerPlayer player, net.minecraft.core.component.DataComponentType<Boolean> mark) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).has(mark)) return true;
		return false;
	}

	private static boolean own(ItemStack stack) {
		return !stack.isEmpty() && !Marks.locked(stack) && !Marks.borrowed(stack);
	}

	/** Splits diamond_sword into its two halves, or returns null if this is no gear made of a material. */
	private static String[] parts(ItemStack stack) {
		String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		int cut = name.indexOf('_');
		if (cut < 0) return null;
		String material = name.substring(0, cut), kind = name.substring(cut + 1);
		return TOOLS.contains(kind) && TOOL_MATERIALS.contains(material) || ARMOR.contains(kind) && ARMOR_MATERIALS.contains(material) ? new String[]{material, kind} : null;
	}

	/** The same thing of another material. Enchantments, name and wear stay. */
	private static ItemStack made(ItemStack stack, String material, String kind) {
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(material + "_" + kind));
		if (item == Items.AIR) return stack;
		double worn = stack.getDamageValue() / (double) Math.max(1, stack.getMaxDamage());
		ItemStack result = stack.transmuteCopy(item);
		result.setDamageValue((int) (worn * result.getMaxDamage()));
		return result;
	}

	private static String id(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	// ------------------------------------------------------------------ armour

	/** Piece by piece from head to toe, each with the blow of a hammer. */
	private static final class ArmorUpgrade extends Run {
		private static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> PROTECTION = net.minecraft.world.item.enchantment.Enchantments.PROTECTION;

		private static String next(String material) {
			return switch (material) {
				case "leather" -> "copper";
				case "copper", "golden", "chainmail" -> "iron";
				case "iron" -> "diamond";
				default -> "netherite";
			};
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (time < 16 || (time - 16) % 12 != 0 || (time - 16) / 12 > 3) return;
			int i = (time - 16) / 12;
			ItemStack before = p.getItemBySlot(BODY[i]);
			if (!before.isEmpty() && !own(before)) return;
			String[] parts = before.isEmpty() ? null : parts(before);
			ItemStack after = before.isEmpty() ? new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("leather_" + List.of("helmet", "chestplate", "leggings", "boots").get(i))))
					: parts == null ? before
					: parts[0].equals("netherite") ? ToolEvents.raised(p, before, PROTECTION) : made(before, next(parts[0]), parts[1]);
			if (after == before) return;
			p.setItemSlot(BODY[i], after);
			Vec3 at = p.position().add(0, p.getBbHeight() * (0.95 - i * 0.28), 0);
			particles(p.level(), ParticleTypes.ELECTRIC_SPARK, at, 26, 0.32, 0.25);
			particles(p.level(), ParticleTypes.END_ROD, at, 7, 0.25, 0.05);
			sound(p, SoundEvents.SMITHING_TABLE_USE, 0.9F, 0.85F + i * 0.13F);
			sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 1 + i * 0.1F);
			CompoundTag tag = new CompoundTag();
			tag.putString("from", before.isEmpty() ? "" : id(before));
			tag.putString("to", id(after));
			tag.putInt("n", i);
			if (parts != null && parts[0].equals("netherite")) tag.putInt("level", net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(p.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(PROTECTION), after));
			show(p, "forged", tag);
			if (i == 3) sound(p, SoundEvents.PLAYER_LEVELUP, 0.7F, 1.2F);
		}
	}

	// ------------------------------------------------------------------ roulette

	/** Every piece has a wheel of its own, and one after the other comes to a stop. */
	private static final class Roulette extends Run {
		private static final int FIRST = 44;

		private record Wheel(int slot, String material, String kind, int stop) {
		}

		private final Map<UUID, List<Wheel>> wheels = new HashMap<>();

		@Override
		protected boolean holdsItems() {
			return true;
		}

		static List<Integer> slots(ServerPlayer p) {
			List<Integer> list = new ArrayList<>();
			Inventory inv = p.getInventory();
			// Worn and held things first, they are the ones people look at.
			for (int i = 36; i < inv.getContainerSize(); i++) if (own(inv.getItem(i)) && parts(inv.getItem(i)) != null) list.add(i);
			for (int i = 0; i < 36; i++) if (own(inv.getItem(i)) && parts(inv.getItem(i)) != null) list.add(i);
			return list.size() > 12 ? list.subList(0, 12) : list;
		}

		@Override
		protected void start() {
			int most = 0;
			for (ServerPlayer p : players()) {
				List<Wheel> list = new ArrayList<>();
				ListTag shown = new ListTag();
				for (int slot : slots(p)) {
					ItemStack stack = p.getInventory().getItem(slot);
					String[] parts = parts(stack);
					List<String> all = new ArrayList<>(TOOLS.contains(parts[1]) ? TOOL_MATERIALS : ARMOR_MATERIALS);
					all.remove(parts[0]);
					String material = choose(all);
					int stop = FIRST + list.size() * 11;
					list.add(new Wheel(slot, material, parts[1], stop));
					CompoundTag tag = new CompoundTag();
					tag.putString("from", parts[0]);
					tag.putString("to", material);
					tag.putString("kind", parts[1]);
					tag.putInt("stop", stop);
					shown.add(tag);
				}
				wheels.put(p.getUUID(), list);
				CompoundTag tag = new CompoundTag();
				tag.put("wheels", shown);
				show(p, "wheels", tag);
				if (!list.isEmpty()) most = Math.max(most, list.getLast().stop);
			}
			length = Math.max(60, most + 45);
			match.markDirty();
		}

		@Override
		protected void tick(ServerPlayer p) {
			for (Wheel w : wheels.getOrDefault(p.getUUID(), List.of())) {
				if (w.stop != time) continue;
				ItemStack stack = p.getInventory().getItem(w.slot);
				String[] parts = own(stack) ? parts(stack) : null;
				// Thrown away or worn out in the meantime.
				if (parts == null || !parts[1].equals(w.kind)) continue;
				List<String> order = TOOLS.contains(w.kind) ? List.of("golden", "wooden", "stone", "copper", "iron", "diamond", "netherite") : ARMOR_MATERIALS;
				boolean better = order.indexOf(w.material) > order.indexOf(parts[0]);
				p.getInventory().setItem(w.slot, made(stack, w.material, w.kind));
				p.inventoryMenu.broadcastChanges();
				sound(p, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.9F, 1.3F);
				if (w.material.equals("netherite") || w.material.equals("diamond")) {
					sound(p, SoundEvents.PLAYER_LEVELUP, 0.7F, w.material.equals("netherite") ? 0.9F : 1.3F);
					particles(p.level(), ParticleTypes.TOTEM_OF_UNDYING, p.position().add(0, 1.2, 0), 24, 0.4, 0.35);
				} else sound(p, better ? SoundEvents.NOTE_BLOCK_BELL : SoundEvents.NOTE_BLOCK_BASS, 1, better ? 1.4F : 0.7F);
			}
		}
	}

	// ------------------------------------------------------------------ for good

	/** Puts a power on a tool that never goes away. Whoever has no such tool gets one. */
	static final class Gift extends Run {
		private final net.minecraft.core.component.DataComponentType<Boolean> mark;
		private final String kind;
		private final Item spare;

		Gift(net.minecraft.core.component.DataComponentType<Boolean> mark, String kind, Item spare) {
			this.mark = mark;
			this.kind = kind;
			this.spare = spare;
		}

		@Override
		protected void tick(ServerPlayer p) {
			if (time < 24 && time % 4 == 0) {
				particles(p.level(), mark == Marks.SMELTING ? ParticleTypes.FLAME : mark == Marks.AUTO_MLG ? ParticleTypes.SPLASH : ParticleTypes.CHERRY_LEAVES, p.position().add(0, 1.1, 0), 12, 0.45, 0.04);
				sound(p, named(mark == Marks.SMELTING ? "entity.blaze.ambient" : mark == Marks.AUTO_MLG ? "item.bucket.fill" : "item.axe.strip"), 0.6F, 0.8F + time * 0.03F);
			}
			if (time != 24) return;
			Inventory inv = p.getInventory();
			boolean any = false;
			for (int i = 0; i < inv.getContainerSize(); i++) any |= bless(inv.getItem(i));
			if (!any) {
				ItemStack fresh = new ItemStack(spare);
				bless(fresh);
				Gifts.hand(p, fresh);
			}
			p.inventoryMenu.broadcastChanges();
			sound(p, SoundEvents.SMITHING_TABLE_USE, 1, 1);
			sound(p, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.4F);
			particles(p.level(), ParticleTypes.TOTEM_OF_UNDYING, p.position().add(0, 1.1, 0), 24, 0.4, 0.3);
			say(p, "done");
		}

		private boolean bless(ItemStack stack) {
			if (!own(stack) || !BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith(kind)) return false;
			if (!stack.has(mark)) mark(stack, mark, def.id());
			return true;
		}
	}

	/** @param event the one that gives such things away, its text says what they can do */
	static ItemStack mark(ItemStack stack, net.minecraft.core.component.DataComponentType<Boolean> mark, String event) {
		stack.set(mark, true);
		var lore = stack.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY);
		stack.set(DataComponents.LORE, lore.withLineAdded(Component.translatable("event.lockout." + event + ".lore")
				.withStyle(s -> s.withItalic(false).withColor(mark == Marks.SMELTING ? 0xFFA64D : mark == Marks.AUTO_MLG ? 0x7FD8FF : 0x8CF0A0))));
		return stack;
	}

	private static final class DoubleCraft extends Run {
		/** Things that can be turned back and forth. Doubling those would never end. */
		private static final Predicate<String> CIRCLE = n -> n.endsWith("_ingot") || n.endsWith("_nugget") || n.startsWith("raw_") || Set.of("diamond", "emerald", "redstone", "lapis_lazuli", "coal", "wheat",
				"slime_ball", "bone_meal", "dried_kelp", "honey_bottle", "resin_clump").contains(n)
				|| n.endsWith("_block") && !Set.of("jukebox", "note_block", "snow_block", "honeycomb_block", "magma_block", "amethyst_block").contains(n);

		@Override
		protected void stat(ServerPlayer p, Stat<?> stat, int amount) {
			if (stat.getType() != Stats.ITEM_CRAFTED || amount <= 0 || !(stat.getValue() instanceof Item item)) return;
			if (CIRCLE.test(BuiltInRegistries.ITEM.getKey(item).getPath())) return;
			for (int rest = amount; rest > 0; rest -= item.getDefaultMaxStackSize()) Gifts.hand(p, new ItemStack(item, Math.min(rest, item.getDefaultMaxStackSize())));
			sound(p, SoundEvents.PLAYER_LEVELUP, 0.5F, 1.7F);
			sound(p, SoundEvents.ITEM_PICKUP, 0.8F, 1.3F);
			particles(p.level(), ParticleTypes.HAPPY_VILLAGER, p.position().add(0, 1.4, 0), 14, 0.5, 0.1);
			CompoundTag tag = new CompoundTag();
			tag.putString("item", BuiltInRegistries.ITEM.getKey(item).toString());
			tag.putInt("n", amount);
			show(p, "doubled", tag);
		}
	}

	/** Every kilogram costs speed. What weighs how much is written next to the open inventory. */
	private static final class HeavyLoad extends Run {
		private final Map<UUID, Integer> before = new HashMap<>();
		private final CompoundTag packs = new CompoundTag();

		@Override
		protected void tick(ServerPlayer p) {
			if (!every(5)) return;
			int kg = Weights.total(p);
			double pace = Math.max(0.16, 1 / (1 + Math.max(0, kg - 15) / (260 / power)));
			// Everybody else only knows the pockets of this player from the size of the backpack.
			String who = p.getStringUUID();
			int worn = packs.getIntOr(who, 1), pack = Weights.pack(kg, worn);
			if (pack != worn || !packs.contains(who)) {
				packs.putInt(who, pack);
				data.put("packs", packs);
				match.markDirty();
				if (pack > worn) sound(p, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8F, 1.3F - pack * 0.07F);
			}
			multiply(p, Attributes.MOVEMENT_SPEED, pace);
			multiply(p, Attributes.JUMP_STRENGTH, kg > 900 ? 0.72 : 1);
			multiply(p, Attributes.GRAVITY, 1 + Math.min(0.8, kg / 1500.0));
			if (every(20) && p.getKnownMovement().horizontalDistanceSqr() > 0.0005 && p.onGround() && kg > 150) {
				sound(p, SoundEvents.IRON_GOLEM_STEP, Math.min(1, kg / 900F), 0.6F);
				particles(p.level(), dust(p.level().getBlockState(under(p))), p.position().add(0, 0.1, 0), 5, 0.2, 0.02);
			}
			Integer old = before.put(p.getUUID(), kg);
			if (old != null && old - kg >= 60) sound(p, SoundEvents.PLAYER_BREATH, 1, 1);
		}
	}

	// ------------------------------------------------------------------ combo

	private static final class Combo extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			if (!every(50) || left() < 120 || monsters(p.level(), p.position(), 16).size() >= 5) return;
			// Somebody has to take the blows.
			var pos = spot(p, 6, 12);
			if (pos != null) spawn(EntityTypes.ZOMBIE, p.level(), center(pos), m -> {
				m.setBaby(false);
				m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.STONE_BUTTON));
				m.setTarget(p);
			});
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			if (source.getDirectEntity() != p || amount <= 0 || victim instanceof ServerPlayer) return amount;
			int n = count(p, 1);
			float strength = p.getAttackStrengthScale(0.5F);
			CompoundTag tag = new CompoundTag();
			tag.putInt("n", n);
			show(p, "combo", tag);
			sound(victim, SoundEvents.NOTE_BLOCK_CHIME, 1, (float) Math.min(2, 0.5 * Math.pow(2, Math.min(n, 24) / 12.0)));
			particles(p.level(), n >= 10 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CRIT, victim.position().add(0, victim.getBbHeight() * 0.6, 0), 6 + Math.min(24, n * 2), 0.35, 0.35);
			if (n >= 10) {
				spawn(EntityTypes.LIGHTNING_BOLT, p.level(), victim.position(), b -> b.setVisualOnly(true));
				for (var other : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(victim.blockPosition()).inflate(3.5), e -> e != victim && e instanceof Enemy)) {
					other.hurtServer(p.level(), p.damageSources().magic(), 6);
				}
			}
			return (float) (amount * (1 + Math.min(n - 1, 20) * 0.2) + (n >= 10 ? 6 * Math.max(0.4, strength) : 0));
		}

		@Override
		protected void hurt(ServerPlayer p, DamageSource source, float amount) {
			int n = number(p);
			if (n == 0 || source.getEntity() == null || source.getEntity() == p) return;
			number(p, 0);
			CompoundTag tag = new CompoundTag();
			tag.putInt("n", 0);
			tag.putInt("lost", n);
			show(p, "combo", tag);
			sound(p, named("block.glass.break"), 1, 0.8F);
		}
	}
}
