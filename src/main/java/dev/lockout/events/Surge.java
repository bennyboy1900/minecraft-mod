package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One enchantment on level 255 for everybody. The stack remembers the level it had before. */
final class Surge extends Run {
	static final int LEVEL = 255;
	private static final List<String> GOOD = List.of("efficiency", "fortune", "sharpness", "knockback", "fire_aspect", "looting", "feather_falling", "frost_walker", "protection", "thorns", "swift_sneak",
			"power", "punch", "quick_charge", "density");
	private Holder<Enchantment> chosen;
	private final Map<UUID, Holder<Enchantment>> own = new HashMap<>();
	private final Set<UUID> charged = new HashSet<>();

	private record Shot(LivingEntity who, Vec3 motion) {
	}

	private final List<Shot> shots = new ArrayList<>();

	private Holder<Enchantment> enchantment(String id) {
		return match.server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(id)));
	}

	private static boolean usable(ItemStack stack) {
		return !stack.isEmpty() && !Marks.locked(stack) && !Marks.borrowed(stack) && stack.getCount() == 1 && stack.has(DataComponents.ENCHANTABLE);
	}

	/** Slots in the order in which a thing is noticed: hand, body, hotbar, bag. */
	private static List<Integer> slots(ServerPlayer p) {
		List<Integer> list = new ArrayList<>(List.of(p.getInventory().getSelectedSlot(), 36, 37, 38, 39, 40));
		for (int i = 0; i < 36; i++) if (!list.contains(i)) list.add(i);
		return list;
	}

	private static boolean fits(ServerPlayer p, Holder<Enchantment> e) {
		return slots(p).stream().map(p.getInventory()::getItem).anyMatch(s -> usable(s) && e.value().isSupportedItem(s));
	}

	@Override
	protected void start() {
		List<Holder<Enchantment>> best = new ArrayList<>();
		long most = 0;
		for (String id : GOOD) {
			Holder<Enchantment> e = enchantment(id);
			long n = players().stream().filter(p -> fits(p, e)).count();
			if (n > most) best.clear();
			most = Math.max(most, n);
			if (n == most) best.add(e);
		}
		chosen = choose(best);
	}

	@Override
	protected void join(ServerPlayer p) {
		if (chosen == null) return;
		Holder<Enchantment> e = own.computeIfAbsent(p.getUUID(), k -> {
			if (fits(p, chosen)) return chosen;
			// Nothing for it in the pockets. Something else that is good will do.
			List<Holder<Enchantment>> others = GOOD.stream().map(this::enchantment).filter(o -> fits(p, o)).toList();
			return others.isEmpty() ? enchantment("knockback") : choose(others);
		});
		Inventory inv = p.getInventory();
		List<Integer> slots = slots(p).stream().filter(i -> usable(inv.getItem(i)) && e.value().isSupportedItem(inv.getItem(i))).toList();
		if (slots.stream().anyMatch(i -> inv.getItem(i).has(Marks.SURGED))) return;
		List<Integer> had = slots.stream().filter(i -> level(inv.getItem(i), e) > 0).toList();
		// Whoever has it already gets it on every piece, the others on the one that is closest at hand.
		List<Integer> picked = !had.isEmpty() ? had : slots.isEmpty() ? List.of() : List.of(slots.getFirst());
		for (int i : picked) raise(inv.getItem(i), e);
		if (picked.isEmpty() && lend(p).isEmpty()) return;
		charged.add(p.getUUID());
		p.inventoryMenu.broadcastChanges();
		sound(p, SoundEvents.ENCHANTMENT_TABLE_USE, 1, 0.7F);
		particles(p.level(), ParticleTypes.ENCHANT, p.position().add(0, 1.4, 0), 80, 0.6, 0.8);
	}

	/** Nothing in the pockets that could be enchanted: a stick is enough to send a cow to the moon. */
	private ItemStack lend(ServerPlayer p) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).has(Marks.SURGED)) return ItemStack.EMPTY;
		int slot = inv.getFreeSlot();
		if (slot < 0) return ItemStack.EMPTY;
		ItemStack stick = new ItemStack(Items.STICK);
		stick.set(Marks.BORROWED, true);
		raise(stick, enchantment("knockback"));
		own.put(p.getUUID(), enchantment("knockback"));
		inv.setItem(slot, stick);
		return stick.copy();
	}

	private static int level(ItemStack stack, Holder<Enchantment> e) {
		return EnchantmentHelper.getItemEnchantmentLevel(e, stack);
	}

	private static void raise(ItemStack stack, Holder<Enchantment> e) {
		stack.set(Marks.SURGED, e.unwrapKey().orElseThrow().identifier() + "=" + level(stack, e));
		EnchantmentHelper.updateEnchantments(stack, list -> list.set(e, LEVEL));
	}

	/** Back to the level from before. Also finds what lay in a chest or on the ground when the event ended. */
	static void calm(ServerPlayer p) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) calm(p, inv.getItem(i));
		calm(p, p.containerMenu.getCarried());
	}

	private static void calm(ServerPlayer p, ItemStack stack) {
		String mark = stack.get(Marks.SURGED);
		if (mark == null) return;
		stack.remove(Marks.SURGED);
		int cut = mark.lastIndexOf('=');
		var e = p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(mark.substring(0, cut))));
		if (e.isEmpty() || level(stack, e.get()) < LEVEL) return;
		EnchantmentHelper.updateEnchantments(stack, list -> list.set(e.get(), Integer.parseInt(mark.substring(cut + 1))));
	}

	// ------------------------------------------------------------------ what 255 means

	private boolean full(ServerPlayer p, String id, EquipmentSlot... slots) {
		Holder<Enchantment> e = own.get(p.getUUID());
		if (e == null || !e.is(Identifier.withDefaultNamespace(id))) return false;
		for (EquipmentSlot slot : slots) if (level(p.getItemBySlot(slot), e) >= LEVEL) return true;
		return false;
	}

	/** The game stops counting at 80 percent. This does not. */
	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
		if (source.is(DamageTypeTags.IS_FALL) && full(p, "feather_falling", EquipmentSlot.FEET)) {
			particles(p.level(), ParticleTypes.CLOUD, p.position(), 20, 0.4, 0.05);
			return 0;
		}
		return full(p, "protection", EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET) ? 0 : amount;
	}

	/** The game only ever knocks somebody sideways. With 255 it goes up. */
	@Override
	protected double knockback(LivingEntity victim, DamageSource source, double strength) {
		if (strength < 20 || !(source.getEntity() instanceof ServerPlayer p) || victim instanceof EnderDragon) return strength;
		Vec3 way = victim.position().subtract(p.position()).multiply(1, 0, 1);
		way = way.lengthSqr() < 1e-4 ? p.getLookAngle().multiply(1, 0, 1) : way;
		boolean friend = victim instanceof ServerPlayer;
		shots.add(new Shot(victim, way.normalize().scale(friend ? 0.8 : 1.6).add(0, friend ? 1.6 : 4.6, 0)));
		return 0;
	}

	@Override
	protected void tick() {
		for (Shot shot : shots) {
			if (shot.who.isRemoved()) continue;
			if (shot.who instanceof ServerPlayer friend) {
				launch(friend, shot.motion);
				featherLanding(friend, 300);
			} else {
				shot.who.setDeltaMovement(shot.motion);
				shot.who.needsSync = true;
			}
			sound(shot.who, SoundEvents.FIREWORK_ROCKET_LAUNCH, 2, 0.7F);
			farParticles((net.minecraft.server.level.ServerLevel) shot.who.level(), ParticleTypes.EXPLOSION, shot.who.position().add(0, 0.5, 0), 3, 0.3, 0);
		}
		shots.clear();
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (full(p, "swift_sneak", EquipmentSlot.LEGS)) multiply(p, Attributes.MOVEMENT_SPEED, p.isCrouching() ? 4 : 1);
		if (every(8) && charged.contains(p.getUUID())) particles(p.level(), ParticleTypes.ENCHANT, p.position().add(0, 1.2, 0), 3, 0.4, 0.3);
	}

	@Override
	protected void leave(ServerPlayer player) {
		giveBack(player);
	}

	private static void giveBack(ServerPlayer p) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (Marks.borrowed(inv.getItem(i)) && inv.getItem(i).has(Marks.SURGED)) inv.setItem(i, ItemStack.EMPTY);
		calm(p);
		p.inventoryMenu.broadcastChanges();
	}

	@Override
	protected void stop() {
		match.online().forEach(Surge::giveBack);
		each(p -> sound(p, SoundEvents.GRINDSTONE_USE, 0.8F, 1.1F));
	}
}
