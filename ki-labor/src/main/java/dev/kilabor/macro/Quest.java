package dev.kilabor.macro;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static dev.kilabor.macro.Milestone.*;

/** What a group is training for. It is chosen once, when the group is made, because everything it learns is about that. */
public enum Quest {
	SPEEDRUN("Speedrun", "ender_eye", "Vom ersten Holz bis zum Enderdrachen, immer schneller", "Weg zum Drachen", "Durchgespielt"),
	PVP("PvP", "mace", "Mace, Speer, TNT-Lore, Schwert, Axt, Schild und Bogen, bis der Bot im 1 gegen 1 alles kann", "Können mit jedem Kit", "PvP-Siege"),
	NETHERITE("Full Netherite", "netherite_chestplate", "So schnell wie möglich eine komplette Netheritrüstung", "Weg zu Full Netherite", "Full Netherite"),
	EFFECTS("How Did We Get Here?", "potion", "So schnell wie möglich alle 35 Effekte gleichzeitig", "Weg zu allen 35 Effekten", "Alle Effekte");

	public static final int COUNT = values().length;
	public final String title, icon, desc, way, win;
	/** The steps in their usual order. The last one is the goal. */
	public final List<Milestone> path;
	private final int[] place = new int[Milestone.COUNT];
	private final Set<Milestone> must;
	private final boolean[] deeds = new boolean[Deed.COUNT];

	Quest(String title, String icon, String desc, String way, String win) {
		this.title = title;
		this.icon = icon;
		this.desc = desc;
		this.way = way;
		this.win = win;
		List<Milestone> start = List.of(Milestone.WOOD, Milestone.TABLE, Milestone.WOOD_PICK, Milestone.STONE, Milestone.STONE_PICK, Milestone.FOOD, Milestone.COAL, Milestone.FURNACE, Milestone.IRON, Milestone.SHIELD, Milestone.IRON_PICK,
				Milestone.ARMOR, BUCKET, DIAMOND, DIAMOND_PICK);
		List<Milestone> rest = switch (ordinal()) {
			case 2 -> List.of(DIAMOND_ARMOR, OBSIDIAN, CAST, RUIN, NETHER, GOLD, BASTION, TEMPLATE, DEBRIS, Milestone.NETHERITE, UPGRADE, FULL_NETHERITE);
			case 3 -> List.of(OBSIDIAN, CAST, RUIN, NETHER, FORTRESS, ROD, STAND, BREWED, Milestone.WITHER, PEARL, EYES, STRONGHOLD, END, DRAGON, SHULKER, BASE, HERO, TEN, TWENTY, THIRTY, ALL_EFFECTS);
			default -> List.of(OBSIDIAN, CAST, RUIN, NETHER, FORTRESS, ROD, PEARL, EYES, STRONGHOLD, END, DRAGON);
		};
		path = java.util.stream.Stream.concat(start.stream(), rest.stream()).toList();
		java.util.Arrays.fill(place, -1);
		for (int i = 0; i < path.size(); i++) place[path.get(i).ordinal()] = i;
		must = switch (ordinal()) {
			case 2 -> EnumSet.of(DIAMOND, DIAMOND_PICK, DIAMOND_ARMOR);
			case 3 -> EnumSet.of(STAND, BREWED, Milestone.WITHER);
			default -> EnumSet.noneOf(Milestone.class);
		};
		int old = Deed.REPAIR.ordinal();
		for (Deed d : Deed.values()) {
			int i = d.ordinal();
			deeds[i] = i <= old || ordinal() == 2 && i <= Deed.UPGRADE.ordinal() || ordinal() == 3 && (i > Deed.UPGRADE.ordinal() || d == Deed.GOLD_ORE || d == Deed.FIND_BASTION || d == Deed.LOOT_BASTION);
		}
		if (ordinal() == 2) for (Deed d : List.of(Deed.FIND_FORTRESS, Deed.BLAZES, Deed.ENDERMEN, Deed.CRAFT_POWDER, Deed.CRAFT_EYE, Deed.FIND_STRONGHOLD, Deed.ENTER_END, Deed.CRYSTALS, Deed.HIT_DRAGON)) deeds[d.ordinal()] = false;
	}

	/** Whether this is of any use here. Everything else is not even offered. */
	public boolean has(Deed d) {
		return deeds[d.ordinal()];
	}

	/** How many steps come before it, -1 if it is not on the way. */
	public int place(Milestone m) {
		return place[m.ordinal()];
	}

	/** Without these it can not be done, no matter how far somebody has got already. */
	boolean must(Milestone m) {
		return must.contains(m);
	}

	/** Whether somebody has to make a way through the game to get there. */
	public boolean lives() {
		return this != PVP;
	}
}
