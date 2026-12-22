package dev.lockout.game;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** One of the twelve team slots. Test bots are teams without players that only take part in auctions. */
public final class Team {
	public final int id;
	public final Set<UUID> members = new LinkedHashSet<>();
	public String name = "";
	public boolean bot;
	public UUID captain;

	public Team(int id) {
		this.id = id;
	}

	public boolean active() {
		return bot || !members.isEmpty();
	}

	public int color() {
		return TeamColors.rgb(id);
	}

	public MutableComponent displayName() {
		MutableComponent text = name.isEmpty() ? Component.translatable("lockout.team." + TeamColors.dye(id)) : Component.literal(name);
		return text.withColor(color());
	}
}
