package dev.lockout.mole;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Somebody on the night shift: a player or an apprentice the computer moves. */
final class Miner {
	/** Colours of the working clothes, one for each. */
	static final int[] COLORS = {0xE0342B, 0x2F6FE4, 0xF4C430, 0x37B34A, 0xF07C1E, 0x9B4BE0, 0x1FC4C4, 0xF06EB0, 0xF2F2EE, 0x8A5530, 0x9BE03A, 0x4A4F5C};

	final int index;
	/** Null for an apprentice. */
	final UUID id;
	final String name;
	final int color;
	final List<Quest> quests = new ArrayList<>();
	boolean mole;
	/** "", "guard" or "medic". */
	String job = "";
	boolean alive = true;
	/** The others have learned about the death. */
	boolean known;
	/** Moment of the disconnect, or -1. */
	int offline = -1;

	int killAt, specialAt, bells;
	/** What the mole can do besides, and how it kills. */
	String special = "disguise", style = "random";
	/** Used up what the guard and the medic can do only once. */
	boolean spent;
	boolean shield;
	/** Network and number of the hole they sit in, or -1. */
	int net = -1, hole;
	/** Grey like everybody else, see Sabotage. */
	boolean masked;
	Miner looks;
	int looksUntil, shadowUntil;
	/** Nobody sees them because a scene with their double is on. */
	int stageUntil;
	boolean crate;
	/** Souls they can still collect as a ghost, as numbers of places. */
	final List<Integer> souls = new ArrayList<>();
	int kills, soulsFound, rightVotes;
	String cause = "";
	/** There is a sign with their name next to the chapel. */
	boolean buried;
	/** Ticks they have stood in the cage. */
	int caged;

	Apprentice bot;
	ServerPlayer player;

	Miner(int index, UUID id, String name) {
		this.index = index;
		this.id = id;
		this.name = name;
		color = COLORS[index % COLORS.length];
	}

	boolean human() {
		return id != null;
	}

	/** What stands in the world for them, or null while they are away. */
	LivingEntity body() {
		return human() ? player != null && !player.hasDisconnected() ? player : null : bot == null ? null : bot.body;
	}

	boolean here() {
		return alive && body() != null;
	}

	Quest open() {
		for (Quest q : quests) if (!q.finished()) return q;
		return null;
	}

	/** Puts on the clothes, their own or those of whom they pretend to be. */
	void dress() {
		LivingEntity body = body();
		if (body == null) return;
		int rgb = masked ? 0x6E6E72 : looks == null ? color : looks.color;
		wear(body, EquipmentSlot.HEAD, Items.LEATHER_HELMET, rgb);
		wear(body, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, rgb);
		wear(body, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, rgb);
		wear(body, EquipmentSlot.FEET, Items.LEATHER_BOOTS, 0x3A3530);
	}

	static void wear(LivingEntity body, EquipmentSlot slot, Item item, int rgb) {
		ItemStack now = body.getItemBySlot(slot);
		if (now.is(item) && DyedItemColor.getOrDefault(now, 0) == rgb) return;
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
		stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		body.setItemSlot(slot, stack);
	}
}
