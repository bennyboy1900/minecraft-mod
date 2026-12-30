package dev.lockout.manhunt;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** What somebody is good at in a battle. Everybody brings a small bag for his job, the rest they have to find. */
enum Role {
	/** Sword, shield, forward. */
	SOLDIER(1, 1, Items.BREAD, 4),
	/** Digs pits with dripstone at the bottom, hides TNT under pressure plates, hangs up webs, and waits. */
	TRAPPER(0.6, 1, Items.POINTED_DRIPSTONE, 24, Items.TNT, 8, Items.STONE_PRESSURE_PLATE, 8, Items.COBWEB, 8),
	/** Goes everywhere under the ground and comes out right below somebody. */
	MOLE(0.8, 1, Items.IRON_SHOVEL, 1, Items.STONE_PICKAXE, 1),
	/** Up on a tower, with a bow. */
	SNIPER(0.5, 1, Items.BOW, 1, Items.ARROW, 48),
	/** Flies up with a wind charge and comes down with a mace. */
	WRECKER(1, 2, Items.WIND_CHARGE, 6),
	/** Everything is a problem that can be solved with TNT. */
	BLASTER(0.8, 1, Items.TNT, 12, Items.FLINT_AND_STEEL, 1),
	/** Stands in front, with a shield, and does not move. */
	BOUNCER(1, 1, Items.SHIELD, 1, Items.IRON_CHESTPLATE, 1),
	/** Throws healing potions at his own people. */
	MEDIC(0.5, 1, Items.GOLDEN_APPLE, 2),
	/** Pearls behind them and picks the weakest. */
	NINJA(1.1, 1, Items.ENDER_PEARL, 4, Items.GOLDEN_APPLE, 1),
	/** Pool attendant with a bucket of lava. */
	BATHER(0.8, 1, Items.LAVA_BUCKET, 1, Items.WATER_BUCKET, 1, Items.BUCKET, 1);

	final String id = name().toLowerCase(java.util.Locale.ROOT);
	/** How near he likes to be to a fight. */
	final double nerve;
	/** How far he wants to get before he goes, 0 stone, 1 iron, 2 diamond. */
	final int wants;
	private final Object[] bag;

	Role(double nerve, int wants, Object... bag) {
		this.nerve = nerve;
		this.wants = wants;
		this.bag = bag;
	}

	List<ItemStack> bag() {
		List<ItemStack> list = new ArrayList<>();
		for (int i = 0; i < bag.length; i += 2) list.add(new ItemStack((Item) bag[i], (Integer) bag[i + 1]));
		return list;
	}

	static Role of(String id) {
		for (Role r : values()) if (r.id.equals(id)) return r;
		return SOLDIER;
	}

	/** Half of an army are plain soldiers, and everybody else is there at least once as soon as there is room. */
	static List<Role> army(int size, Random random) {
		List<Role> list = new ArrayList<>(), deck = new ArrayList<>();
		while (list.size() < size) {
			if (deck.isEmpty()) {
				for (Role r : values()) deck.add(r);
				if (size > 9) for (int i = 0; i < 5; i++) deck.add(SOLDIER);
				java.util.Collections.shuffle(deck, random);
			}
			list.add(deck.removeFirst());
		}
		return list;
	}
}
