package dev.kilabor.mc;

import dev.kilabor.life.Stuff;
import dev.kilabor.life.Thing;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What the bots call things and what they are in the game. */
final class Things {
	private static final Item[] ITEMS = new Item[Thing.COUNT];
	private static final Reference2ByteOpenHashMap<BlockState> CODES = new Reference2ByteOpenHashMap<>();
	private static final BlockState[] BLOCKS = new BlockState[Stuff.COUNT];

	static {
		for (Thing t : Thing.ALL) ITEMS[t.ordinal()] = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(t.icon));
		CODES.defaultReturnValue((byte) -1);
		BLOCKS[Stuff.AIR] = Blocks.AIR.defaultBlockState();
		BLOCKS[Stuff.GROUND] = Blocks.DIRT.defaultBlockState();
		BLOCKS[Stuff.WATER] = Blocks.WATER.defaultBlockState();
		BLOCKS[Stuff.LAVA] = Blocks.LAVA.defaultBlockState();
		BLOCKS[Stuff.PLANKS] = Blocks.OAK_PLANKS.defaultBlockState();
		BLOCKS[Stuff.GOAL] = Blocks.CONCRETE.pick(DyeColor.LIME).defaultBlockState();
		BLOCKS[Stuff.WALL] = Blocks.BEDROCK.defaultBlockState();
		BLOCKS[Stuff.LOG] = Blocks.OAK_LOG.defaultBlockState();
		BLOCKS[Stuff.LEAVES] = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		BLOCKS[Stuff.STONE] = Blocks.STONE.defaultBlockState();
		BLOCKS[Stuff.COAL] = Blocks.COAL_ORE.defaultBlockState();
		BLOCKS[Stuff.IRON] = Blocks.IRON_ORE.defaultBlockState();
		BLOCKS[Stuff.TABLE] = Blocks.CRAFTING_TABLE.defaultBlockState();
		BLOCKS[Stuff.FURNACE] = Blocks.FURNACE.defaultBlockState();
		BLOCKS[Stuff.CHEST] = Blocks.CHEST.defaultBlockState();
		BLOCKS[Stuff.DIAMOND] = Blocks.DIAMOND_ORE.defaultBlockState();
		BLOCKS[Stuff.PLANT] = Blocks.SHORT_GRASS.defaultBlockState();
	}

	private Things() {
	}

	static Item item(Thing t) {
		return ITEMS[t.ordinal()];
	}

	/** @return what the bots take it for, or null */
	static Thing thing(net.minecraft.world.item.ItemStack s) {
		if (s.isEmpty()) return null;
		if (s.is(net.minecraft.tags.ItemTags.LOGS)) return Thing.LOG;
		if (s.is(net.minecraft.tags.ItemTags.PLANKS)) return Thing.PLANKS;
		for (Thing t : Thing.ALL) if (s.is(ITEMS[t.ordinal()])) return t;
		return null;
	}

	static BlockState state(byte b) {
		return BLOCKS[b];
	}

	static byte code(BlockState s) {
		if (s.isAir()) return Stuff.AIR;
		byte b = CODES.getByte(s);
		if (b < 0) CODES.put(s, b = look(s));
		return b;
	}

	private static byte look(BlockState s) {
		float top = McGrid.top(s);
		if (top == 0) return s.getFluidState().isEmpty() ? Stuff.PLANT : s.getFluidState().is(FluidTags.LAVA) ? Stuff.LAVA : Stuff.WATER;
		if (s.is(BlockTags.LOGS)) return Stuff.LOG;
		if (s.is(BlockTags.LEAVES)) return Stuff.LEAVES;
		if (s.is(BlockTags.PLANKS)) return Stuff.PLANKS;
		if (s.is(Blocks.CRAFTING_TABLE)) return Stuff.TABLE;
		if (s.is(Blocks.FURNACE)) return Stuff.FURNACE;
		if (s.is(Blocks.CHEST) || s.is(Blocks.BARREL)) return Stuff.CHEST;
		if (s.is(Blocks.COAL_ORE) || s.is(Blocks.DEEPSLATE_COAL_ORE)) return Stuff.COAL;
		if (s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_IRON_ORE)) return Stuff.IRON;
		if (s.is(Blocks.DIAMOND_ORE) || s.is(Blocks.DEEPSLATE_DIAMOND_ORE)) return Stuff.DIAMOND;
		if (s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0) return Stuff.WALL;
		return s.is(BlockTags.MINEABLE_WITH_PICKAXE) ? Stuff.STONE : Stuff.GROUND;
	}

	/** Whether breaking it gives what the bots expect from something that looks like it. */
	static boolean gives(BlockState s, byte b) {
		return switch (b) {
			case Stuff.STONE -> s.is(Blocks.STONE) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.DEEPSLATE) || s.is(Blocks.COBBLED_DEEPSLATE);
			case Stuff.GROUND -> s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK);
			default -> true;
		};
	}
}
