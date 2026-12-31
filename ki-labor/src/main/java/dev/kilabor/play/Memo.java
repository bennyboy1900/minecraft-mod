package dev.kilabor.play;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** What earlier runs have found in the world everybody runs in. */
public final class Memo {
	public BlockPos pool, fortress, warped, stronghold;

	Memo copy() {
		Memo m = new Memo();
		m.add(this);
		return m;
	}

	/** Newer knowledge comes from better runs. */
	void add(Memo m) {
		if (m.pool != null) pool = m.pool;
		if (m.fortress != null) fortress = m.fortress;
		if (m.warped != null) warped = m.warped;
		if (m.stronghold != null) stronghold = m.stronghold;
	}

	public List<String> words() {
		List<String> w = new ArrayList<>();
		if (pool != null) w.add("Lava fürs Portal");
		if (fortress != null) w.add("Netherfestung");
		if (warped != null) w.add("Enderman-Wald");
		if (stronghold != null) w.add("Stronghold");
		return w;
	}
}
