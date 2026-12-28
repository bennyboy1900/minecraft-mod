package dev.lockout.client.events;

import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.review.ReviewClient;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Boeller;
import dev.lockout.events.Corsa;
import dev.lockout.events.Hardware;
import dev.lockout.events.Scooter;
import dev.lockout.game.Marks;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which key does what in every event, always at the bottom left. Abilities have a picture and a waiting time, everything
 * else is a smaller line: the key in a golden frame and what it does. The chat moves up to make room.
 */
public final class EventKeys {
	record Power(String id, String icon, KeyMapping key, String name) {
		Power(String id, String icon, KeyMapping key) {
			this(id, icon, key, id);
		}
	}

	/** @param key what stands in the frame */
	record Hint(Component key, String name) {
		Hint(KeyMapping key, String name) {
			this(EventKeys.name(key), name);
		}
	}

	private record Wait(float from, int ticks) {
	}

	private static final Map<String, Wait> WAITS = new HashMap<>();
	/** Where the chat of the game ends, counted from below. */
	private static final int CHAT = 40;
	private static float lift;
	private static long drawn;
	private static int ridden = -1;

	private EventKeys() {
	}

	static void clear() {
		WAITS.clear();
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		if (!what.equals("cooldown")) return false;
		WAITS.put(tag.getStringOr("power", ""), new Wait(now, Math.max(1, tag.getIntOr("ticks", 20))));
		return true;
	}

	/** @return how much of the wait for this power is left, from 1 to 0; below 0 for a moment after it is over, down to -1 */
	static float waiting(String id, float now) {
		Wait wait = WAITS.get(id);
		if (wait == null) return -1;
		float age = now - wait.from;
		return age < wait.ticks ? Math.clamp(1 - age / wait.ticks, 0, 1) : Math.max(-1, (wait.ticks - age) / 7);
	}

	private static List<Power> powers() {
		List<Power> list = new ArrayList<>();
		var options = Minecraft.getInstance().options;
		if ("enderman".equals(Morphs.kind(Minecraft.getInstance().player))) {
			list.add(new Power("teleport", "ender_pearl", Keys.SKILL));
			list.add(new Power("lift", "grass_block", options.keyShift));
		}
		if (EventView.active("ice_slide")) list.add(new Power("slide", "packed_ice", options.keyShift));
		Bending.powers(list);
		return list;
	}

	// ------------------------------------------------------------------ keys without a picture

	/** From top to bottom. */
	private static List<Hint> hints() {
		List<Hint> list = new ArrayList<>();
		LocalPlayer p = Minecraft.getInstance().player;
		if (p.isSpectator()) return list;
		for (EventView.Live l : EventView.live()) if (EventView.active(l.id())) event(list, l, p);
		String kind = Morphs.kind(p);
		if (kind != null) body(list, kind);
		ScooterView.hints(list);
		CarView.hints(list);
		RacerView.hints(list);
		if (rides(p)) list.add(new Hint(Minecraft.getInstance().options.keyShift, "get_off"));
		SurfView.hints(list);
		return list;
	}

	private static boolean rides(LocalPlayer p) {
		return p.getVehicle() instanceof Scooter || p.getVehicle() instanceof Corsa || p.getVehicle() instanceof dev.lockout.events.Racer;
	}

	/** The game says in the middle of the screen how to get off. For the own vehicles that stands at the bottom left. */
	private static void quiet(LocalPlayer p) {
		int now = rides(p) ? p.getVehicle().getId() : -1;
		if (now != ridden && now != -1) Minecraft.getInstance().gui.hud.setOverlayMessage(Component.empty(), false);
		ridden = now;
	}

	private static void event(List<Hint> list, EventView.Live l, LocalPlayer p) {
		var o = Minecraft.getInstance().options;
		KeyMapping sneak = o.keyShift, jump = o.keyJump, hit = o.keyAttack, use = o.keyUse;
		CompoundTag data = l.data();
		ItemStack held = p.getMainHandItem();
		switch (l.id()) {
			case "tilted_world", "black_hole" -> list.add(new Hint(sneak, "hold_on"));
			case "tether" -> ChainView.hints(list);
			case "throw_homies" -> TossView.hints(list);
			case "balloon" -> {
				list.add(new Hint(jump, "up"));
				list.add(new Hint(sneak, "let_go"));
			}
			case "atlantis" -> {
				list.add(new Hint(jump, "up"));
				list.add(new Hint(sneak, "down"));
			}
			case "frog" -> list.add(new Hint(sneak, "leap"));
			case "rainbow_bridge" -> list.add(new Hint(sneak, "drop"));
			case "blink" -> list.add(new Hint(sneak, "blink"));
			case "dash" -> list.add(new Hint(sneak, "dash"));
			case "vacuum" -> list.add(new Hint(sneak, "suck"));
			case "big_dig" -> list.add(new Hint(sneak, "single"));
			case "minefield" -> list.add(new Hint(sneak, "defuse"));
			case "snowball" -> list.add(new Hint(sneak, "launch"));
			case "telekinesis" -> {
				list.add(new Hint(sneak, "lift"));
				list.add(new Hint(hit, "throw"));
			}
			case "ragdoll" -> {
				list.add(new Hint(sneak, RagdollView.limp() ? "stay_down" : "go_limp"));
				list.add(RagdollView.limp() ? new Hint(jump, "get_up") : new Hint(hit, "knock_over"));
			}
			case "bunny_hop" -> list.add(new Hint(jump, "hop"));
			case "arrow_rider" -> {
				if (RideView.riding()) list.add(new Hint(jump, "jump_off"));
				else if (held.has(Marks.RIDING)) list.add(new Hint(use, "shoot_off"));
			}
			case "mog_battle" -> {
				if (!data.getBooleanOr("late", false)) list.add(new Hint(both(sneak, name(use)), "mog"));
				if (data.contains("asked")) list.add(new Hint(Keys.SKILL, "mog_accept"));
				else if (!data.getBooleanOr("late", false)) list.add(new Hint(Keys.SKILL, "mog_self"));
			}
			case "gene_lab" -> {
				GeneView.Case c = GeneView.own();
				if (c != null && c.phase() == dev.lockout.events.GeneLab.WAITS) list.add(new Hint(use, "gene_sit"));
				else if (c != null && c.phase() < dev.lockout.events.GeneLab.WORKS) list.add(new Hint(sneak, "gene_up"));
			}
			case "supersonic" -> SkyView.hints(list);
			case "nanobots" -> NanoView.hints(list);
			case "drone" -> DroneView.hints(list);
			case "exoskeleton" -> ExoView.hints(list);
			case "phoenix" -> list.add(new Hint(jump, "wings"));
			case "multi_jump" -> list.add(new Hint(jump, "again"));
			case "chain_strike" -> list.add(new Hint(hit, "chain"));
			case "growing_tools" -> {
				if (BigTools.digs(p)) list.add(new Hint(sneak, "single"));
			}
			case "wall_run" -> list.add(new Hint(jump, "next_wall"));
			case "web_swing" -> list.add(new Hint(hit, "web"));
			case "cow_cannon" -> list.add(new Hint(hit, "cow"));
			case "tnt_throw" -> list.add(new Hint(hit, "tnt"));
			case "thunder_hands" -> list.add(new Hint(hit, "bolt"));
			case "high_five" -> list.add(new Hint(hit, "high_five"));
			case "feed_friends" -> list.add(new Hint(use, "feed"));
			case "slot_machine" -> list.add(new Hint(sneak, "spin"));
			case "devils_pact" -> list.add(new Hint(sneak, "sign"));
			case "double_or_nothing" -> list.add(new Hint(sneak, "bet"));
			case "gamble_upgrade", "gamble_cases", "gamble_crash", "gamble_tradeup" -> list.add(new Hint(sneak, "open"));
			case "quiz" -> {
				if (data.contains("order") && data.getIntOr("right", -1) < 0) list.add(new Hint(numbers(), "answer"));
			}
			case "shell_game" -> list.add(new Hint(numbers(), "shell"));
			case "bomb" -> {
				list.add(new Hint(numbers(), "wire"));
				list.add(new Hint(sneak, "cut"));
			}
			case "cannonball" -> {
				if (!data.getBooleanOr("fired", false)) list.add(new Hint(sneak, "fire"));
			}
			case "tax_inspector" -> {
				if (data.contains("item") && !data.getBooleanOr("paid", false)) list.add(new Hint(sneak, "pay"));
			}
			case "ad_break" -> {
				if (EventCarnival.skippable()) list.add(new Hint(sneak, "skip"));
			}
			case "piggyback" -> {
				if (p.isPassenger()) list.add(new Hint(hit, "point"));
			}
			case "backrooms" -> {
				if (data.getIntOr("shrooms", 0) > 0) list.add(new Hint(sneak, "shroom"));
			}
			case "boomerang" -> {
				if (held.has(Marks.BOOMERANG)) list.add(new Hint(use, "sword"));
			}
			case "bubblegum" -> {
				if (held.is(Marks.BUBBLEGUM)) list.add(new Hint(use, "gum"));
			}
			case "super_rod" -> {
				if (held.is(Items.FISHING_ROD)) list.add(new Hint(use, "rod"));
			}
			case "portal_gun" -> {
				if (!held.is(Marks.PORTAL_GUN)) return;
				list.add(new Hint(hit, "portal_blue"));
				list.add(new Hint(use, "portal_orange"));
			}
			case "gatling_bow" -> {
				if (held.has(Marks.GATLING)) list.add(new Hint(use, "full_auto"));
			}
			case "shotgun" -> {
				if (held.is(Marks.SHOTGUN)) list.add(new Hint(use, "shoot"));
			}
			case "sniper" -> SniperView.hints(list);
			case "prism" -> PrismView.hints(list);
			case "railgun" -> RailgunView.hints(list);
			case "shrink_ray" -> {
				if (!held.is(Marks.SHRINK_RAY)) return;
				list.add(new Hint(hit, "shrink"));
				list.add(new Hint(use, "grow"));
				list.add(new Hint(sneak, "self"));
			}
			case "tickspeed" -> {
				if (!TempoView.held(p)) return;
				list.add(new Hint(use, "faster"));
				list.add(new Hint(hit, "slower"));
				list.add(new Hint(sneak, "five"));
			}
			case "mixer" -> {
				if (!MixerView.held(p)) return;
				list.add(new Hint(Component.translatable("lockout.key.wheel"), "slider"));
				list.add(new Hint(use, "more"));
				list.add(new Hint(hit, "less"));
				list.add(new Hint(sneak, "five"));
				list.add(new Hint(both(sneak, Component.translatable("lockout.key.wheel")), "item"));
			}
			case "fire_drill" -> {
				if (held.is(Hardware.EXTINGUISHER)) list.add(new Hint(use, "foam"));
			}
			case "jackhammer" -> {
				if (held.is(Hardware.JACKHAMMER)) list.add(new Hint(use, "dig"));
			}
			case "silvester" -> {
				if (!(held.getItem() instanceof Boeller)) return;
				list.add(new Hint(use, "light"));
				list.add(new Hint(sneak, "lay"));
			}
			default -> {
			}
		}
	}

	/** What the body of a monster can do. The enderman has two real abilities. */
	private static void body(List<Hint> list, String kind) {
		var o = Minecraft.getInstance().options;
		switch (kind) {
			case "wither" -> {
				list.add(new Hint(o.keyAttack, "wither_skull"));
				list.add(new Hint(o.keyShift, "wither"));
			}
			case "creeper", "ghast", "warden", "puffer", "silverfish", "blaze", "mage", "illusionist", "headless", "sulfur", "witch" -> list.add(new Hint(o.keyShift, kind));
			default -> {
			}
		}
	}

	private static Component numbers() {
		var slots = Minecraft.getInstance().options.keyHotbarSlots;
		return Component.empty().append(name(slots[0])).append(" - ").append(name(slots[2]));
	}

	static Component both(KeyMapping first, Component second) {
		return Component.empty().append(name(first)).append(" + ").append(second);
	}

	/** Short enough for a small frame: Shift instead of the whole name of the key. */
	public static Component name(KeyMapping key) {
		String id = "lockout.key." + key.saveString();
		return Language.getInstance().has(id) ? Component.translatable(id) : key.getTranslatedKeyMessage();
	}

	// ------------------------------------------------------------------ drawing

	/** The key in its frame. @return how wide it is */
	static float cap(Draw d, Component key, float x, float y, int high, float size, boolean ready) {
		int w = Math.max(high, Math.round(d.font.width(key) * size) + 6);
		d.plate(x, y, w, high, 1);
		d.frame(x, y, w, high, ready ? Style.GOLD : Style.LINE);
		d.centered(key, x + (w + size) / 2, y + (high - 7 * size) / 2, size, ready ? Style.WARM : Style.MUTED);
		return w;
	}

	/**
	 * An ability of another mode, drawn like those of the events.
	 *
	 * @param left how much of the time until it is ready is left, 0 to 1
	 * @param note stands next to the key, for example the seconds, or null
	 */
	public record Tile(String icon, Component key, Component name, float left, boolean lit, Component note) {
	}

	public record Line(Component key, Component name) {
	}

	/** For modes with keys of their own: the same corner, the same look, and the chat makes room as well. */
	public static void column(Draw d, List<Tile> tiles, List<Line> lines) {
		if (Minecraft.getInstance().gui.screen() instanceof ChatScreen) return;
		float x = 5, y = d.height() - 5, room = d.width() / 2F - 91 - 4 - x;
		for (Tile t : tiles) {
			y -= 21;
			boolean ready = t.left <= 0 && t.lit;
			d.plate(x, y, 21, 21, 1);
			d.frame(x, y, 21, 21, ready ? Style.GOLD : Style.LINE);
			d.item(t.icon, x + 10.5F, y + 10.5F, 16);
			if (t.left > 0) d.rect(x + 1, y + 20 - 19 * t.left, 19, 19 * t.left, 0xB0101114);
			else if (!t.lit) d.rect(x + 1, y + 1, 19, 19, 0x90101114);
			d.shadowed(t.name, x + 25, y + 1, d.fit(t.name, 0.8F, room - 25), ready ? Style.WARM : Style.MUTED);
			float w = cap(d, t.key, x + 25, y + 11, 10, 0.65F, ready);
			if (t.note != null) d.shadowed(t.note, x + 29 + w, y + 13, d.fit(t.note, 0.7F, Math.max(20, room - 29 - w)), Style.MUTED);
			y -= 3;
		}
		for (Line line : lines) {
			y -= 11;
			float w = cap(d, line.key, x, y, 11, 0.7F, true), size = d.fit(line.name, 0.75F, Math.max(30, room - w - 4));
			d.shadowed(line.name, x + w + 4, y + (11 - 7 * size) / 2, size, Style.WARM);
			y -= 2;
		}
		lift = Math.max(0, d.height() - CHAT - y + 1);
		drawn = Util.getMillis();
	}

	/** How far the chat has to move up at the moment. */
	public static float lift() {
		return Util.getMillis() - drawn > 250 || Minecraft.getInstance().gui.screen() instanceof ChatScreen ? 0 : Math.round(lift);
	}

	/**
	 * @param top   where the list of the events ends
	 * @param taken where it ends while it is unfolded
	 */
	static void draw(Draw d, float top, float taken) {
		// Whoever writes needs the corner for the text.
		if (CameraRig.onStage() || Minecraft.getInstance().player == null || !ClientMatch.state.isPlaying() || Minecraft.getInstance().gui.screen() instanceof ChatScreen) return;
		float now = EventView.now(), x = 5, floor = d.height() - 5;
		// The corner of the video camera, and the fighters next to the hotbar.
		if (BackroomsView.inside()) {
			x = 22;
			floor -= 17;
		}
		if (EventView.active("percent")) floor -= 34;
		// Up to the hotbar, or to the off hand next to it.
		LocalPlayer p = Minecraft.getInstance().player;
		float room = d.width() / 2F - 91 - 4 - x - (p.getOffhandItem().isEmpty() || p.getMainArm() == HumanoidArm.LEFT ? 0 : 29);
		quiet(p);
		if (ReviewClient.on()) floor -= ReviewClient.hints(d, x, floor, room);
		float y = floor;
		for (Power power : powers()) {
			y -= 21;
			Component name = Component.translatable("lockout.events.power." + power.name);
			Wait wait = WAITS.get(power.id);
			float part = wait == null ? 0 : Math.clamp(1 - (now - wait.from) / wait.ticks, 0, 1);
			d.plate(x, y, 21, 21, 1);
			d.frame(x, y, 21, 21, part > 0 ? Style.LINE : Style.GOLD);
			d.item(power.icon, x + 10.5F, y + 10.5F, 16);
			if (part > 0) d.rect(x + 1, y + 20 - 19 * part, 19, 19 * part, 0xB0101114);
			d.shadowed(name, x + 25, y + 1, d.fit(name, 0.8F, room - 25), part > 0 ? Style.MUTED : Style.WARM);
			cap(d, name(power.key), x + 25, y + 11, 10, 0.65F, part <= 0);
			y -= 3;
		}
		for (Hint hint : hints().reversed()) {
			y -= 11;
			float w = cap(d, hint.key, x, y, 11, 0.7F, true);
			Component name = Component.translatable("lockout.events.hint." + hint.name);
			float size = d.fit(name, 0.75F, Math.max(30, room - w - 4));
			d.shadowed(name, x + w + 4, y + (11 - 7 * size) / 2, size, Style.WARM);
			y -= 2;
		}
		SurfView.draw(d);
		RacerView.draw(d);
		y -= ScooterView.display(d, x, y);
		y -= CarView.display(d, x, y);
		y = Math.min(y, HeroHud.panel(d, top, taken, Math.min(y - 2, d.height() - CHAT - 3)));
		float goal = Math.max(0, d.height() - CHAT - y + 1);
		long time = Util.getMillis();
		// Out of the way at once, back again softly.
		lift = EventView.calm() || time - drawn > 250 || goal > lift ? goal : Mth.lerp(1 - (float) Math.exp((drawn - time) / 90F), lift, goal);
		drawn = time;
	}
}
