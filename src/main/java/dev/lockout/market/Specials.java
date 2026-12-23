package dev.lockout.market;

import dev.lockout.Lockout;
import dev.lockout.game.Hooks;
import dev.lockout.game.Match;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The items that only exist in the shop. What they do belongs to the running market. */
public final class Specials {
	private static final ToolMaterial STAR = new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 3200, 11, 4, 18, ItemTags.DIAMOND_TOOL_MATERIALS);

	public static final Item STAR_PICKAXE = register("star_pickaxe", new Item.Properties().pickaxe(STAR, 1, -2.8F), false);
	public static final Item STAR_SHOVEL = register("star_shovel", new Item.Properties().shovel(STAR, 1.5F, -3), false);
	public static final Item STAR_AXE = register("star_axe", new Item.Properties().axe(STAR, 5, -3), false);
	public static final Item STAR_HOE = register("star_hoe", new Item.Properties().hoe(STAR, -4, 0), false);
	public static final Item SELL_WAND = register("sell_wand", new Item.Properties().stacksTo(1), false);
	public static final Item DOWSING_ROD = register("dowsing_rod", new Item.Properties().stacksTo(1), true);
	public static final Item BLAST_CHARGE = register("blast_charge", new Item.Properties().stacksTo(16), true);
	public static final Item SMELT_CHARM = register("smelt_charm", new Item.Properties().stacksTo(1), false);
	public static final Item MAGNET_CHARM = register("magnet_charm", new Item.Properties().stacksTo(1), false);
	public static final Item GOLDEN_SCALE = register("golden_scale", new Item.Properties().stacksTo(1), false);
	public static final Item BOUNTY_COIN = register("bounty_coin", new Item.Properties().stacksTo(1), false);
	public static final Item ENDER_BAG = register("ender_bag", new Item.Properties().stacksTo(1), true);
	public static final Item HOME_SCROLL = register("home_scroll", new Item.Properties().stacksTo(16), true);

	private Specials() {
	}

	private static Item register(String name, Item.Properties properties, boolean usable) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(name));
		properties.setId(key).rarity(Rarity.EPIC).fireResistant();
		return Registry.register(BuiltInRegistries.ITEM, key, usable ? new Gadget(properties) : new Item(properties));
	}

	/** Something that does its work with a right-click. */
	private static final class Gadget extends Item {
		Gadget(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (this == BLAST_CHARGE) return InteractionResult.PASS;
			if (player instanceof ServerPlayer p) return used(p, m -> m.use(p, p.getItemInHand(hand)));
			return InteractionResult.SUCCESS;
		}

		@Override
		public InteractionResult useOn(UseOnContext context) {
			if (this != BLAST_CHARGE) return InteractionResult.PASS;
			if (context.getPlayer() instanceof ServerPlayer p) return used(p, m -> m.blast(p, context.getClickedPos(), context.getClickedFace(), context.getItemInHand()));
			return InteractionResult.SUCCESS;
		}
	}

	private static InteractionResult used(ServerPlayer player, java.util.function.Predicate<MarketMode> action) {
		return Hooks.ask(player, m -> m instanceof MarketMode market && action.test(market), false) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
	}

	public static void init() {
		// Before the block gets its turn, so that a chest is sold and not opened.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			ItemStack stack = player.getItemInHand(hand);
			BlockPos pos = hit.getBlockPos();
			boolean chest = stack.is(SELL_WAND) && !player.isShiftKeyDown() && HopperBlockEntity.getContainerAt(level, pos) != null;
			boolean field = stack.is(STAR_HOE) && ripe(level.getBlockState(pos));
			if (!chest && !field) return InteractionResult.PASS;
			if (player instanceof ServerPlayer p) {
				if (Match.of(p) == null) return InteractionResult.PASS;
				return used(p, m -> chest ? m.sellChest(p, pos) : m.harvest(p, pos, stack));
			}
			return InteractionResult.SUCCESS;
		});
	}

	static boolean ripe(BlockState state) {
		return state.getBlock() instanceof CropBlock crop ? crop.isMaxAge(state) : state.getBlock() instanceof NetherWartBlock && state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
	}

	/** True when this tool takes the blocks around along. */
	public static boolean wide(ItemStack stack, BlockState state) {
		return (stack.is(STAR_PICKAXE) || stack.is(STAR_SHOVEL)) && suits(stack, state);
	}

	private static boolean suits(ItemStack stack, BlockState state) {
		return stack.getDestroySpeed(state) > 1 && stack.isCorrectToolForDrops(state);
	}

	/** The side of a block that somebody looks at, also when the block is already gone. */
	public static Direction face(Player player, BlockPos pos) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		var hit = new AABB(pos).clip(eye, eye.add(look.scale(8)));
		if (hit.isEmpty()) return Direction.getApproximateNearest(look).getOpposite();
		Vec3 out = hit.get().subtract(Vec3.atCenterOf(pos));
		return Direction.getApproximateNearest(out);
	}

	/** The up to eight blocks that go together with this one. Also used for the outline the player sees. */
	public static List<BlockPos> around(Player player, BlockPos pos, BlockState state, ItemStack tool) {
		if (player.isShiftKeyDown() || !wide(tool, state)) return List.of();
		Level level = player.level();
		Direction.Axis axis = face(player, pos).getAxis();
		// Hard blocks such as obsidian are never taken along by an easy one.
		float limit = Math.max(6, state.getDestroySpeed(level, pos));
		List<BlockPos> list = new ArrayList<>();
		for (int a = -1; a <= 1; a++) {
			for (int b = -1; b <= 1; b++) {
				if (a == 0 && b == 0) continue;
				BlockPos at = axis == Direction.Axis.Y ? pos.offset(a, 0, b) : axis == Direction.Axis.X ? pos.offset(0, a, b) : pos.offset(a, b, 0);
				BlockState other = level.getBlockState(at);
				float hardness = other.getDestroySpeed(level, at);
				if (!other.isAir() && hardness >= 0 && hardness <= limit && !other.hasBlockEntity() && suits(tool, other)) list.add(at);
			}
		}
		return list;
	}
}
