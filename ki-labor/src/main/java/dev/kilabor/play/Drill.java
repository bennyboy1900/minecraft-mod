package dev.kilabor.play;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** For tests only, -Dkilabor.stage=fort or tall: straight into one part of the way, with what they usually have by then. */
final class Drill {
	static final String PART = System.getProperty("kilabor.stage");

	/** One line of numbers for every bot, when somebody wants to try them out. */
	static void tactics(List<Run> runs) {
		String file = System.getProperty("kilabor.tactics");
		if (file == null) return;
		try {
			List<String> lines = java.nio.file.Files.readAllLines(java.nio.file.Path.of(file));
			for (int i = 0; i < runs.size(); i++) runs.get(i).genes = given(lines.get(i % lines.size()));
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static Genes given(String line) {
		Genes g = new Genes();
		g.rods = 6;
		g.pearls = 14;
		g.fight = Tactics.of(java.util.Arrays.stream(line.trim().split("[ ,]+")).mapToInt(Integer::parseInt).toArray());
		return g;
	}

	private Drill() {
	}

	static void start(MinecraftServer server, int lane, Runner a, BlockPos home) {
		ServerLevel w = Lane.level(server, lane, Level.NETHER);
		BlockPos o = new BlockPos(home.getX() / 8, 70, home.getZ() / 8);
		if (PART.equals("fort")) {
			BlockPos f = Runner.structure(w, o, BuiltinStructures.FORTRESS, 20);
			w.getChunk(f);
			for (var piece : Runner.pieces(w, BuiltinStructures.FORTRESS, f)) if (piece instanceof NetherFortressPieces.MonsterThrone) o = piece.getBoundingBox().getCenter();
		} else {
			var blue = w.findClosestBiome3d(b -> b.is(Biomes.WARPED_FOREST), o, 1600, 32, 64);
			if (blue != null) o = blue.getFirst();
		}
		Vec3 at = Vec3.atBottomCenterOf(o);
		for (int i = 0; i < 4000; i++) {
			int wide = 20 + i / 60;
			BlockPos q = o.offset(w.getRandom().nextInt(2 * wide) - wide, w.getRandom().nextInt(40) - 20, w.getRandom().nextInt(2 * wide) - wide);
			if (q.closerThan(o, 14)) continue;
			w.getChunk(q);
			if (!w.getBlockState(q).isAir() || !w.getBlockState(q.above()).isAir() || !w.getBlockState(q.below()).isSolidRender()) continue;
			at = Vec3.atBottomCenterOf(q);
			break;
		}
		a.level = w;
		a.arrive(at, 4);
		for (ItemStack s : List.of(new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.STONE_SWORD), new ItemStack(Items.STONE_AXE), new ItemStack(Items.SHIELD), new ItemStack(Items.BUCKET), new ItemStack(Items.FLINT_AND_STEEL), new ItemStack(Items.OAK_BOAT), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 40), new ItemStack(Items.COOKED_BEEF, 7))) a.pack.add(s);
		if ("iron".equals(System.getenv("KIT"))) for (ItemStack s : List.of(new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_BOOTS), new ItemStack(Items.IRON_SWORD))) a.pack.add(s);
		if (PART.equals("tall")) a.pack.add(new ItemStack(Items.BLAZE_ROD, 7));
		for (String s : List.of("tools", "iron", "portal", "in")) a.splits().put(s, 0);
	}
}
