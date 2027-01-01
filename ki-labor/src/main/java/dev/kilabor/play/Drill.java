package dev.kilabor.play;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * Only one part of the way, again and again, with what somebody usually has in his pockets by then. People who run
 * against the clock practise like that: nobody plays half an hour just to try out the last three minutes.
 */
public enum Drill {
	PORTAL("Portal", "Mit einem Eimer Lava suchen und das Portal gießen", Stage.PORTAL, Stage.NETHER, Leg.PORTAL, Leg.PORTAL, 10),
	NETHER("Nether", "Lohenruten und Enderperlen holen", Stage.NETHER, Stage.PEARLS, Leg.NETHER, Leg.NETHER, 30),
	STRONGHOLD("Stronghold", "Mit fertigen Enderaugen das Endportal finden", Stage.STRONGHOLD, Stage.END, Leg.SEARCH, Leg.SEARCH, 15),
	DRAGON("Drache", "Direkt ins Ende zum Endkampf", Stage.END, Stage.DRAGON, Leg.DRAGON, Leg.DRAGON, 12);

	public final String title, about;
	/** The first stage that counts and the one where he is done. */
	public final Stage from, to;
	final Leg first, last;
	public final int minutes;

	Drill(String title, String about, Stage from, Stage to, Leg first, Leg last, int minutes) {
		this.title = title;
		this.about = about;
		this.from = from;
		this.to = to;
		this.first = first;
		this.last = last;
		this.minutes = minutes;
	}

	net.minecraft.resources.ResourceKey<Level> world() {
		return this == DRAGON ? Level.END : Level.OVERWORLD;
	}

	/** Where he starts, if that is not the start of the world. */
	BlockPos home(BlockPos home) {
		return this == DRAGON ? new BlockPos(100, 49, 0) : home;
	}

	/** The platform the game would have built for him. */
	void prepare(ServerLevel level) {
		if (this != DRAGON) return;
		for (BlockPos p : BlockPos.betweenClosed(98, 48, -2, 102, 51, 2)) level.setBlockAndUpdate(p, (p.getY() == 48 ? Blocks.OBSIDIAN : Blocks.AIR).defaultBlockState());
	}

	boolean done(Run run) {
		return this == NETHER ? run.at[Stage.RODS.ordinal()] >= 0 && run.at[Stage.PEARLS.ordinal()] >= 0 : run.at[to.ordinal()] >= 0;
	}

	/** What he would have by now. No more than the better ones really have. */
	void equip(Runner r) {
		r.pack.items.clear();
		r.wears.clear();
		for (int i = 0; i < r.genes.of(Gene.MAIL); i++) r.wears.put(Agent.ARMOR.get(i), new ItemStack(Runner.MAIL[i]));
		r.wears.put(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		give(r, Items.IRON_SWORD, 1);
		give(r, Items.STONE_AXE, 1);
		give(r, Items.STONE_PICKAXE, 1);
		give(r, Items.IRON_PICKAXE, 1);
		give(r, Items.WATER_BUCKET, 1);
		if (this != PORTAL) give(r, Items.FLINT_AND_STEEL, 1);
		give(r, Items.COOKED_BEEF, r.genes.of(Gene.MEALS));
		give(r, Items.COBBLESTONE, Math.max(48, r.genes.of(Gene.STONES)));
		give(r, Items.CRAFTING_TABLE, 1);
		give(r, Items.OAK_LOG, 6);
		give(r, Items.OAK_BOAT, 1);
		give(r, Items.OAK_BOAT, 1);
		for (int i = 0; i < Integer.getInteger("kilabor.beds", Math.min(8, r.genes.of(Gene.BEDS))); i++) give(r, Items.BED.pick(net.minecraft.world.item.DyeColor.WHITE), 1);
		if (r.genes.yes(Gene.BOW)) {
			give(r, Items.BOW, 1);
			give(r, Items.ARROW, 32);
		}
		if (this == NETHER) give(r, Items.OBSIDIAN, 10);
		if (this == NETHER && Boolean.getBoolean("kilabor.rods")) give(r, Items.BLAZE_ROD, 9);
		if (this == STRONGHOLD) give(r, Items.ENDER_EYE, r.genes.of(Gene.PEARLS));
		if (this != NETHER && this != PORTAL) give(r, Items.ENDER_PEARL, 2);
	}

	private static void give(Runner r, Item item, int n) {
		r.pack.add(new ItemStack(item, n));
	}
}
