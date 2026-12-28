package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** One idea, three events: everybody gets the same old toy, and it is far too strong. Each has one key and one trick to learn. */
public final class Toys {
	private Toys() {
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mechanics");
		g.add("yo_yo", "lockout:yo_yo", "good", 3, 75, 1.3, "sneak hands", s -> true, YoYo::new);
		g.add("pogo", "lockout:pogo", "good", 3, 75, 1.3, "gravity push ground sneak speed", s -> s.grounded(), Pogo::new);
		g.add("hula_hoop", "lockout:hula_hoop", "good", 3, 75, 1.3, "sneak input", s -> s.grounded(), Hoop::new);
		return g.list;
	}

	/** Toys do not eat chests, and nothing that is harder than an ore. */
	static boolean soft(ServerLevel level, BlockPos pos, BlockState state) {
		float hard = state.getDestroySpeed(level, pos);
		return !state.isAir() && hard >= 0 && hard <= 30 && !state.hasBlockEntity() && state.getFluidState().isEmpty();
	}

	/** The best tool in the pockets for this block. A toy alone is as good as a stone pickaxe. Empty if nothing of that is enough. */
	static ItemStack tool(ServerPlayer player, BlockState state) {
		ItemStack best = new ItemStack(Items.STONE_PICKAXE);
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack stack = inv.getItem(i);
			boolean fits = stack.isCorrectToolForDrops(state), had = best.isCorrectToolForDrops(state);
			if (fits && !had || fits && stack.getDestroySpeed(state) > best.getDestroySpeed(state)) best = stack;
		}
		return state.requiresCorrectToolForDrops() && !best.isCorrectToolForDrops(state) ? ItemStack.EMPTY : best;
	}

	/** Breaks a block as if it had been mined by hand. */
	static boolean mine(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(pos);
		if (!soft(level, pos, state) || !player.mayInteract(level, pos)) return false;
		ItemStack tool = tool(player, state);
		if (tool.isEmpty()) return false;
		Block.dropResources(state, level, pos, null, player, tool);
		return level.destroyBlock(pos, false, player, 512);
	}
}
