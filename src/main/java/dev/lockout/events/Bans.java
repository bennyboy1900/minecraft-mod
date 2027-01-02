package dev.lockout.events;

import dev.lockout.core.Wager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Every thirty seconds everybody forbids one thing for all, themselves included. It is all over with the event. How bad it gets is up to them. */
public final class Bans extends Parlour {
	public record Ban(String id, String icon, int level) {
	}

	/** Level 1 is a nuisance, 2 hurts, 3 is really mean. Everybody may choose between one of each. */
	public static final List<Ban> BANS = List.of(
			new Ban("left", "arrow", 1), new Ban("right", "spectral_arrow", 1), new Ban("back", "crossbow", 1), new Ban("sneak", "leather_boots", 1), new Ban("drop", "dropper", 1),
			new Ban("pickup", "hopper", 1), new Ban("craft", "crafting_table", 1), new Ban("chest", "chest", 1), new Ban("door", "oak_door", 1), new Ban("look_up", "spyglass", 1),
			new Ban("jump", "rabbit_foot", 2), new Ban("sprint", "sugar", 2), new Ban("eat", "bread", 2), new Ban("place", "bricks", 2), new Ban("shoot", "bow", 2),
			new Ban("inventory", "bundle", 2), new Ban("look_down", "grass_block", 2), new Ban("slot", "stick", 2), new Ban("armor", "iron_chestplate", 2),
			new Ban("forward", "diamond_boots", 3), new Ban("break", "iron_pickaxe", 3), new Ban("hit", "iron_sword", 3), new Ban("heal", "golden_apple", 3),
			new Ban("stand", "magma_block", 3), new Ban("turn", "compass", 3), new Ban("use", "lever", 3), new Ban("sight", "ink_sac", 3));

	private static final int THINK = 25, SHOW = 80, EVERY = 600;
	private static final List<String> WAYS = List.of("forward", "back", "left", "right");

	/** How many times everybody may ban something, and how often they have. */
	private int turns;
	private int turn;
	/** One direction always stays allowed. */
	private String free = "";
	/** Only what has just been added. */
	private final java.util.Set<String> fresh = new java.util.HashSet<>();

	private final Map<UUID, List<Ban>> hands = new HashMap<>();
	private final Map<UUID, Ban> picks = new HashMap<>();
	/** Who has chosen what, in the order of the list above. */
	private final Map<String, List<String>> bans = new LinkedHashMap<>();

	/** By body, so that whoever comes back from the dead starts afresh. */
	private final Map<ServerPlayer, Float> health = new java.util.WeakHashMap<>();

	private boolean on(String ban) {
		return bans.containsKey(ban) && !halts();
	}

	/** Also asked on the screens of the players, so that a bow is not even drawn there. */
	public static boolean forbids(java.util.function.Predicate<String> banned, ItemStack stack) {
		if (stack.isEmpty()) return false;
		return banned.test("use") || banned.test("eat") && stack.has(DataComponents.CONSUMABLE)
				|| banned.test("shoot") && (stack.getItem() instanceof ProjectileWeaponItem || stack.getItem() instanceof ProjectileItem || stack.is(net.minecraft.world.item.Items.ENDER_PEARL));
	}

	// ------------------------------------------------------------------ menu

	@Override
	protected void start() {
		turns = Wager.bans(players().size());
		free = WAYS.get(random.nextInt(WAYS.size()));
		ask();
	}

	@Override
	protected void tick() {
		if (time > 0 && time % EVERY == 0 && turn < turns && left() > EVERY / 2) ask();
	}

	/** What is forbidden already, would change nothing any more or would leave nobody a way to live. */
	private boolean pointless(Ban ban) {
		return bans.containsKey(ban.id) || ban.id.equals(free) || switch (ban.id) {
			case "stand" -> WAYS.stream().anyMatch(bans::containsKey);
			case "forward", "back", "left", "right" -> bans.containsKey("stand");
			case "eat", "shoot" -> bans.containsKey("use");
			default -> false;
		};
	}

	/** New cards for everybody, without what is forbidden already. */
	private void ask() {
		List<ServerPlayer> all = players();
		// Both of them on the table could both be chosen.
		String kept = random.nextBoolean() ? "stand" : "";
		List<List<Ban>> piles = new ArrayList<>();
		for (int level = 1; level <= 3; level++) {
			int wanted = level;
			List<Ban> pile = BANS.stream().filter(b -> b.level == wanted && !pointless(b))
					.filter(b -> kept.isEmpty() ? !b.id.equals("stand") : !WAYS.contains(b.id)).toList();
			if (!pile.isEmpty()) piles.add(pile);
		}
		if (piles.isEmpty() || all.isEmpty()) return;
		turn++;
		picks.clear();
		hands.clear();
		fresh.clear();
		List<List<Ban>> dealt = Wager.deal(piles, all.size(), new Random(random.nextLong()));
		for (int i = 0; i < all.size(); i++) hands.put(all.get(i).getUUID(), dealt.get(i));
		spare = dealt.getFirst();
		open(THINK);
	}

	private List<Ban> spare = List.of();

	/** Somebody who got up again or came back in the meantime gets cards too. */
	private List<Ban> hand(ServerPlayer player) {
		return hands.computeIfAbsent(player.getUUID(), k -> spare);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.equals("vote") || !asking() || !player.isAlive() || value < 0 || value >= hand(player).size()) return;
		picks.put(player.getUUID(), hand(player).get(value));
		done(player, true);
		match.markDirty();
	}

	@Override
	protected int decide() {
		// Whoever could not decide gets something, otherwise waiting would be the best choice.
		each(p -> picks.computeIfAbsent(p.getUUID(), k -> choose(hand(p))));
		Map<String, List<String>> found = new HashMap<>();
		each(p -> found.computeIfAbsent(picks.get(p.getUUID()).id, k -> new ArrayList<>()).add(p.getGameProfile().name()));
		for (Ban b : BANS) if (found.containsKey(b.id)) {
			bans.put(b.id, found.get(b.id));
			fresh.add(b.id);
		}
		each(p -> sound(p, SoundEvents.ANVIL_LAND, 0.5F, 0.8F));
		return SHOW + 15 * fresh.size();
	}

	@Override
	protected void closed() {
		each(this::join);
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		ListTag list = new ListTag();
		for (Ban b : BANS) if (bans.containsKey(b.id)) {
			CompoundTag t = entry(b);
			ListTag by = new ListTag();
			bans.get(b.id).forEach(n -> by.add(StringTag.valueOf(n)));
			t.put("by", by);
			if (fresh.contains(b.id)) t.putBoolean("fresh", true);
			list.add(t);
		}
		tag.put("bans", list);
		tag.putInt("every", EVERY);
		tag.putBoolean("more", turn < turns);
		CompoundTag menu = menu();
		if (menu == null) return;
		ListTag cards = new ListTag();
		List<Ban> hand = viewer.isAlive() && match.isPlaying(viewer) ? hand(viewer) : List.of();
		hand.forEach(b -> cards.add(entry(b)));
		menu.put("cards", cards);
		menu.putInt("round", turn);
		menu.putInt("rounds", turns);
		menu.putInt("choice", picks.containsKey(viewer.getUUID()) ? hand.indexOf(picks.get(viewer.getUUID())) : -1);
		tag.put("menu", menu);
	}

	private static CompoundTag entry(Ban ban) {
		CompoundTag tag = new CompoundTag();
		tag.putString("rule", ban.id);
		tag.putString("icon", ban.icon);
		tag.putInt("level", ban.level);
		return tag;
	}

	// ------------------------------------------------------------------ what the server can forbid; walking and looking happens on the screens

	@Override
	protected void join(ServerPlayer p) {
		if (on("armor")) {
			multiply(p, Attributes.ARMOR, 0);
			multiply(p, Attributes.ARMOR_TOUGHNESS, 0);
		}
		// The key is dead on the screen already, but the game also hops up steps by itself. Swimming up still works.
		if (on("jump")) multiply(p, Attributes.JUMP_STRENGTH, 0);
		if (on("sight")) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, left() + 5, 0, false, false));
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (on("pickup")) for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4))) item.setPickUpDelay(8);
		if (on("craft") && p.containerMenu instanceof AbstractCraftingMenu menu && menu.getResultSlot().hasItem()) menu.getResultSlot().set(ItemStack.EMPTY);
		// Milk would be an easy way out.
		if (on("sight") && every(20) && !p.hasEffect(MobEffects.BLINDNESS)) join(p);
		if (on("heal")) {
			// Potions, kills, a peaceful world: whatever healed is taken back at once.
			float before = health.getOrDefault(p, p.getHealth());
			if (p.getHealth() > before) p.setHealth(before);
			health.put(p, p.getHealth());
		}
	}

	@Override
	protected float healing(ServerPlayer player, float amount) {
		return on("heal") ? 0 : amount;
	}

	@Override
	protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		return on("hit") && source.getDirectEntity() == player && victim != player ? 0 : amount;
	}

	@Override
	protected boolean allowBreak(ServerPlayer player) {
		return !on("break");
	}

	@Override
	protected boolean allowPlace(ServerPlayer player) {
		return !on("place");
	}

	@Override
	protected boolean holdsItems() {
		return on("drop");
	}

	@Override
	protected boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		// With bread in the hand a chest still opens.
		return block.isAir() ? !forbids(this::on, stack) : !on("use");
	}

	@Override
	protected boolean useBlock(ServerPlayer player, BlockPos pos) {
		BlockState state = player.level().getBlockState(pos);
		boolean stop = on("craft") && state.getBlock() instanceof CraftingTableBlock
				|| on("chest") && (player.level().getBlockEntity(pos) instanceof Container || state.getBlock() instanceof EnderChestBlock)
				|| on("door") && (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock)
				|| on("eat") && state.getBlock() instanceof CakeBlock;
		if (stop) show(player, "ban_tried", new CompoundTag());
		return stop;
	}

	@Override
	protected void stop() {
		if (bans.containsKey("sight")) for (ServerPlayer p : match.online()) p.removeEffect(MobEffects.BLINDNESS);
	}
}
