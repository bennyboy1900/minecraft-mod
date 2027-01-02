package dev.lockout.client.manhunt;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.hud.Announcements;
import dev.lockout.client.hud.Room;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** Who runs and who hunts, the heart that beats when somebody comes close, and the heads to jump to for whoever is out. */
public final class ManhuntView {
	static final int RED = 0xFFFF5A3C, BLUE = 0xFF5CC8FF;
	private static final int SLOTS = 9;
	private static CompoundTag data = new CompoundTag();
	private static int beat;
	/** Ticks since the last beat of the heart. */
	private static int since = 100;

	private ManhuntView() {
	}

	public static void clear() {
		data = new CompoundTag();
		beat = 0;
		since = 100;
	}

	public static void accept(CompoundTag tag) {
		data = tag;
	}

	public static void role(CompoundTag tag) {
		boolean runs = tag.getBooleanOr("runs", false), bots = tag.getBooleanOr("bots", false);
		Announcements.banner(t(runs ? "you_run" : "you_hunt"), t(bots ? "goal_bots" : runs ? "goal_run" : "goal_hunt"), runs ? BLUE : RED);
	}

	public static void caught(CompoundTag tag) {
		int lives = tag.getIntOr("lives", 0);
		boolean last = tag.getBooleanOr("last", false);
		Announcements.banner(t(lives > 0 || !last ? "down" : "caught", tag.getStringOr("name", "?")), lives > 0 ? t("lives_left", lives) : last ? Component.empty() : t("is_out"), RED);
		UiSounds.play(Sounds.SWAP_TRAP, 0.9F, 0.9F);
	}

	static Component t(String key, Object... args) {
		return Component.translatable("lockout.manhunt." + key, args);
	}

	static CompoundTag data() {
		return data;
	}

	static List<CompoundTag> list(String name) {
		return data.getListOrEmpty(name).stream().map(x -> (CompoundTag) x).toList();
	}

	public static boolean watching() {
		var player = Minecraft.getInstance().player;
		return ClientMatch.present && ClientMatch.is("manhunt") && ClientMatch.state.isPlaying() && data.getStringOr("role", "").equals("watch") && player != null && player.isSpectator();
	}

	static Component name(CompoundTag tag) {
		if (!tag.contains("kind")) return Component.literal(tag.getStringOr("name", "?"));
		Component name = t("bot." + tag.getStringOr("kind", ""));
		return tag.getIntOr("number", 1) < 2 ? name : t("bot_n", name, tag.getIntOr("number", 1));
	}

	static void face(Draw d, CompoundTag tag, float x, float y, int size) {
		if (tag.contains("kind")) PlayerFaceExtractor.extractRenderState(d.g, Lockout.id("textures/entity/amt_" + tag.getStringOr("kind", "") + ".png"), Math.round(x), Math.round(y), size, true, false, -1);
		else tag.getIntArray(tag.contains("uuid") ? "uuid" : "id").ifPresent(id -> d.face(UUIDUtil.uuidFromIntArray(id).toString(), x, y, size));
	}

	// ------------------------------------------------------------------ keys

	/** The numbers belong to the heads as long as somebody watches. */
	public static void keys(Minecraft client) {
		if (!watching()) return;
		List<CompoundTag> stars = list("stars");
		for (int i = 0; i < client.options.keyHotbarSlots.length; i++) while (client.options.keyHotbarSlots[i].consumeClick()) if (i < stars.size()) jump(stars.get(i));
		while (client.options.keyInventory.consumeClick()) client.gui.setScreen(new WatchHeads());
	}

	static void jump(CompoundTag star) {
		String id = star.getStringOr("id", "");
		ClientMatch.send("watch", id, id.equals(data.getStringOr("star", "")) ? 1 : 0);
		UiSounds.play(SoundEvents.PLAYER_TELEPORT, 1.3F, 0.35F);
	}

	public static void tick() {
		if (since < 100) since++;
		if (!ClientMatch.is("manhunt") || !ClientMatch.state.isPlaying() || !data.contains("heart")) return;
		float near = data.getFloatOr("heart", 45);
		if (++beat < 8 + near * 0.55F) return;
		beat = since = 0;
		UiSounds.play(SoundEvents.WARDEN_HEARTBEAT, 1.1F, 0.35F + 0.6F * (1 - near / 45));
	}

	// ------------------------------------------------------------------ on the screen

	public static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying() || data.isEmpty()) return;
		Draw d = new Draw(g);
		heart(d);
		Room.middle(d, 124, () -> clock(d));
		Room.right(d, 116, () -> people(d));
		if (watching()) heads(d);
	}

	private static void heart(Draw d) {
		if (!data.contains("heart")) return;
		float near = 1 - data.getFloatOr("heart", 45) / 45, pulse = Math.max(0, 1 - since / 9F);
		if (ClientOptions.get().reducedMotion) pulse = 0.5F;
		int edge = Style.alpha(0xFFB01010, near * (0.12F + 0.45F * pulse)), none = Style.alpha(0xFFB01010, 0);
		int size = (int) (d.height() * 0.2F);
		d.g.fillGradient(0, 0, d.width(), size, edge, none);
		d.g.fillGradient(0, d.height() - size, d.width(), d.height(), none, edge);
	}

	private static void clock(Draw d) {
		String role = data.getStringOr("role", "run");
		int ahead = data.getIntOr("start", 0) - ClientMatch.running, wait = data.getIntOr("wait", 0) - ClientMatch.running;
		int color = role.equals("run") ? BLUE : role.equals("hunt") ? RED : Style.MUTED;
		float w = 124, x = d.width() / 2F - w / 2;
		d.plate(x, 4, w, 21, color, 1);
		d.item(role.equals("run") ? "leather_boots" : role.equals("hunt") ? "compass" : "ender_eye", x + 13, 14.5F, 14);
		boolean limited = ClientMatch.timer >= 0;
		d.fitted(t("role." + role), x + 24, 11, 0.85F, w - 68, Style.WARM);
		d.right(Component.literal(Style.time(limited ? ClientMatch.timer : ClientMatch.running)), x + w - 6, 10, 1.1F, limited && ClientMatch.timer < 1200 ? Style.BAD : Style.WARM);
		Component below = null;
		if (ahead > 0 && (!role.equals("hunt") || ClientMatch.running < 80)) below = t(data.getBooleanOr("bots", false) ? "ahead_bots" : "ahead", Style.time(ahead));
		if (wait > 0) below = t("wait", (wait + 19) / 20);
		if (below == null) return;
		d.rect(x, 26, w, 11, Style.PANEL);
		d.fittedCentered(below, d.width() / 2F, 28.5F, 0.8F, w - 6, Style.GOLD);
	}

	private static void people(Draw d) {
		float w = 116, x = d.width() - w - 5, y = 5;
		List<CompoundTag> players = list("players").stream().sorted((a, b) -> Boolean.compare(b.getBooleanOr("runs", false), a.getBooleanOr("runs", false))).toList();
		for (CompoundTag p : players) {
			boolean out = p.getBooleanOr("out", false), runs = p.getBooleanOr("runs", false);
			d.rect(x, y, w, 14, p.getBooleanOr("me", false) ? 0xF02B2E37 : Style.PANEL);
			d.rect(x, y, 2, 14, out ? Style.LINE : runs ? BLUE : RED);
			face(d, p, x + 5, y + 3, 8);
			d.fitted(name(p), x + 17, y + 3.5F, 0.85F, 52, out ? Style.MUTED : Style.WARM);
			String world = p.getStringOr("world", "");
			if (world.equals("the_nether")) d.item("netherrack", x + w - 32, y + 7, 9);
			if (world.equals("the_end")) d.item("end_stone", x + w - 32, y + 7, 9);
			if (out) d.item("skeleton_skull", x + w - 10, y + 7, 10);
			else if (runs && p.getIntOr("lives", 1) > 1) {
				d.item("totem_of_undying", x + w - 18, y + 7, 9);
				d.right(Component.literal(Integer.toString(p.getIntOr("lives", 1))), x + w - 5, y + 3.5F, 0.85F, Style.WARM);
			}
			if (p.contains("hp")) d.bar(x + 2, y + 13, w - 2, 1, p.getFloatOr("hp", 1), runs ? BLUE : RED);
			y += 15;
		}
		List<CompoundTag> agents = list("agents");
		if (agents.isEmpty()) return;
		y += 2;
		for (CompoundTag a : agents) {
			if (y > d.height() * 0.62F) break;
			String state = a.getStringOr("state", "");
			boolean gone = state.equals("away") || state.equals("start"), hot = state.equals("fight") || state.equals("hunt") || state.equals("portal");
			d.rect(x, y, w, 17, Style.PANEL);
			d.rect(x, y, 2, 17, gone ? Style.LINE : hot ? RED : 0xFFE0A030);
			face(d, a, x + 5, y + 4, 8);
			d.fitted(name(a), x + 17, y + 2.5F, 0.8F, w - 20, gone ? Style.MUTED : Style.WARM);
			d.fitted(t("state." + state), x + 17, y + 10, 0.65F, w - 20, hot ? RED : Style.MUTED);
			if (a.getFloatOr("hp", 0) > 0) d.bar(x + 2, y + 16, w - 2, 1, a.getFloatOr("hp", 0), RED);
			y += 18;
		}
	}

	/** In place of the hotbar: everybody to jump to, on the same keys. */
	private static void heads(Draw d) {
		List<CompoundTag> stars = list("stars");
		if (stars.isEmpty() || Minecraft.getInstance().gui.screen() != null) return;
		int n = Math.min(SLOTS, stars.size());
		float size = 26, x = d.width() / 2F - n * size / 2, y = d.height() - 30;
		String now = data.getStringOr("star", "");
		for (int i = 0; i < n; i++) {
			CompoundTag s = stars.get(i);
			boolean on = s.getStringOr("id", "").equals(now);
			float left = x + i * size, up = on ? 3 : 0;
			d.rect(left + 1, y - up, size - 2, 26, on ? 0xF02B2E37 : Style.PANEL);
			if (on) d.frame(left + 1, y - up, size - 2, 26, Style.GOLD);
			face(d, s, left + 5, y + 4 - up, 16);
			d.bar(left + 3, y + 22 - up, size - 6, 2, s.getFloatOr("hp", 1), s.getBooleanOr("runs", false) ? BLUE : RED);
			d.shadowed(Component.literal(Integer.toString(i + 1)), left + 4, y + 2 - up, 0.7F, Style.GOLD);
			if (!on) continue;
			Component text = s.contains("far") ? t("star", name(s), s.getIntOr("far", 0)) : name(s);
			d.centeredShadowed(text, Math.clamp(left + size / 2, 60F, d.width() - 60F), y - 15, 0.9F, Style.WARM);
		}
		Component more = Minecraft.getInstance().options.keyInventory.getTranslatedKeyMessage();
		d.centeredShadowed(data.getBooleanOr("inside", false) ? t("watch_leave", Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage()) : t("watch_keys", more), d.width() / 2F, y - 27, 0.75F, Style.MUTED);
	}
}
