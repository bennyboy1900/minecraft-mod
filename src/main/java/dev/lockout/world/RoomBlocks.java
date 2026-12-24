package dev.lockout.world;

import dev.lockout.Lockout;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** What the Backrooms are made of. Nobody can break or carry it. */
public final class RoomBlocks {
	public static final BooleanProperty LIT = BlockStateProperties.LIT;

	/** A tube that hums, or does not any more. */
	public static final class Lamp extends Block {
		public Lamp(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(LIT, true));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, net.minecraft.world.level.block.state.BlockState> builder) {
			builder.add(LIT);
		}
	}

	public static final Block WALL = register("backrooms_wall", Block::new, props());
	/** With the skirting board, for the lowest row. */
	public static final Block WALL_BASE = register("backrooms_wall_base", Block::new, props());
	public static final Block CARPET = register("backrooms_carpet", Block::new, props());
	public static final Block CEILING = register("backrooms_ceiling", Block::new, props());
	public static final Block LAMP = register("backrooms_lamp", Lamp::new, props().lightLevel(s -> s.getValue(LIT) ? 15 : 0));

	private RoomBlocks() {
	}

	private static BlockBehaviour.Properties props() {
		return BlockBehaviour.Properties.of().strength(-1, 3600000).noLootTable();
	}

	private static Block register(String name, java.util.function.Function<BlockBehaviour.Properties, Block> make, BlockBehaviour.Properties props) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Lockout.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, make.apply(props.setId(key)));
	}

	public static void init() {
	}
}
