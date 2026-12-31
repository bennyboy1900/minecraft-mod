package dev.lockout.client.show;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.KitScreen;
import dev.lockout.client.ui.PickScreen;
import dev.lockout.client.ui.Table;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.core.Settings;
import dev.lockout.game.SettingText;
import dev.lockout.manhunt.Outfit;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Setting up a battle: on top the place with both armies in it exactly as they will meet, below only what belongs to the page that is open. */
public final class BattleScreen extends Table {
	private static final float STAGE = 92, TABS = TOP + STAGE + 5, BODY = TABS + 20, FOOT = H - 28, TILE = 21.5F;
	private static final int PICTURE_W = 1024, PICTURE_H = 226;
	private static final int LATER = 0xFFFFA94D;
	private static final List<String> LOOKS = List.of("meadow", "desert", "snow", "nether", "mushroom"), BIOMES = List.of("plains", "forest", "desert", "savanna", "jungle", "badlands", "taiga", "snowy", "mountain");
	private static final List<String> MIXED = List.of("soldier", "sniper", "ninja", "wrecker", "bouncer", "trapper", "blaster", "medic", "mole", "bather");
	private static final List<String> TROOP = List.of("size", "level", "kind", "tactic", "beast1", "count1", "beast2", "count2", "beast3", "count3", "lives", "life", "power", "speed", "scale");
	private static final List<String> GEAR = List.of("gear", "weapon", "armor", "off", "spells", "arrows", "gapple", "napple", "totem", "pearl", "wind", "tnt", "food", "blocks", "lava");
	private static final List<String> RULES = List.of("bt_distance", "bt_prep", "bt_limit", "bt_regen", "bt_respawn", "bt_loot", "bt_break", "bt_events", "bt_glow", "sh_meddle");
	private static final List<String> PLACE = List.of("bt_look", "bt_biome", "bt_extent", "bt_rich", "bt_time", "bt_weather", "bt_gravity");
	/** Which page was open last. */
	private static int page;
	private static boolean gear;

	private final Screen parent;
	private final Parade parade = new Parade();
	private Settings.Def pointed;
	private Component told, tale;
	private String picture = "", before = "";
	private float fade = 1;
	/** Remembers since when a value is new, so that its tile lights up. */
	private final Map<String, String> values = new java.util.HashMap<>();
	private final Map<String, Long> lit = new java.util.HashMap<>();

	public BattleScreen(Screen parent) {
		super(Component.translatable("lockout.mode.battle"), "iron_sword");
		this.parent = parent;
	}

	private static String get(String id) {
		return ClientMatch.planned.get(id);
	}

	private static boolean running() {
		return ClientMatch.state != GameState.LOBBY;
	}

	@Override
	protected void table() {
		pointed = null;
		told = tale = null;
		stage();
		tabs();
		switch (page) {
			case 0 -> fights();
			case 1, 2 -> team(page - 1);
			case 3 -> place();
			default -> tiles(RULES, BODY);
		}
		foot();
	}

	// ------------------------------------------------------------------ stage

	private void stage() {
		float w = W - 2 * LEFT;
		int over = !over(LEFT, TOP, w, STAGE) ? 0 : mx() < LEFT + w * 0.4F ? 1 : mx() > LEFT + w * 0.6F ? 2 : 3;
		d.round(LEFT - 1, TOP - 1, w + 2, STAGE + 2, 3, over == 0 ? EDGE : over == 3 ? GOLD : ShowView.team(over - 1));
		backdrop(w);
		if (over > 0) {
			int to = over;
			widget("stage" + over, over == 2 ? LEFT + w * 0.6F : over == 3 ? LEFT + w * 0.4F : LEFT, TOP, over == 3 ? w * 0.2F : w * 0.4F, STAGE, b -> open(to));
			if (over < 3) {
				d.g.pose().pushMatrix();
				float x = over == 1 ? LEFT : LEFT + w * 0.6F;
				for (int i = 0; i < 10; i++) d.rect(over == 1 ? x : x + i * w * 0.04F, TOP, w * 0.4F - i * w * 0.04F, STAGE, Style.alpha(ShowView.team(over - 1), 0.03F));
				d.g.pose().popMatrix();
			}
		}
		// Whoever stands further apart on the map does so on the picture as well.
		double apart = Math.clamp(ClientMatch.planned.getInt("bt_distance") / 200.0, 0, 1) * 26 - 4;
		for (int team = 0; team < 2; team++) parade.line(team, posts(team), w / 2 - 18 - (float) apart, STAGE);
		if (open()) parade.draw(d, LEFT, TOP, w, STAGE - 1, left, top, scale, frame, apart);
		d.g.nextStratum();
		weather(w);
		for (int team = 0; team < 2; team++) banner(team, w);
		float mid = LEFT + w / 2, beat = 1 + 0.05F * Math.max(0, Mth.sin(age * 3));
		d.at(mid, TOP + 17, beat, () -> {
			d.round(-14, -9, 28, 18, 3, 0xD005090D);
			d.centered(Component.literal("VS"), 0, -5, 1.3F, GOLD);
		});
		Component where = Component.empty().append(value("bt_map")).append(ClientMatch.planned.relevant("bt_look") ? Component.literal(", ").append(value("bt_look")) : ClientMatch.planned.relevant("bt_biome") ? Component.literal(", ").append(value("bt_biome")) : Component.empty());
		float ww = Math.min(110, d.font.width(where) * 0.8F + 10);
		d.round(mid - ww / 2, TOP + 29, ww, 11, 2, 0xB005090D);
		d.fittedCentered(where, mid, TOP + 31.5F, 0.8F, ww - 6, TEXT);
	}

	private static Component value(String id) {
		return SettingText.value(Settings.def(id), get(id), "");
	}

	private void open(int to) {
		UiSounds.click();
		page = to;
		scroll = shown = 0;
	}

	/** All pictures that fit to what is chosen. Random ones take turns. */
	private static List<String> pictures() {
		String map = get("bt_map"), look = get("bt_look"), biome = get("bt_biome");
		List<String> maps = map.equals("random") ? List.of("ant", "island", "canyon", "sky", "colosseum") : List.of(map), list = new ArrayList<>();
		for (int i = 0; i < 5; i++) for (String m : maps) {
			if (m.equals("world")) {
				if (i == 0) (biome.equals("random") ? BIOMES : List.of(biome)).forEach(b -> list.add("world_" + b));
			} else if (m.equals("colosseum")) {
				if (i == 0) list.add(m);
			} else {
				String l = look.equals("random") ? LOOKS.get((i + maps.indexOf(m)) % 5) : look;
				if (!list.contains(m + "_" + l)) list.add(m + "_" + l);
			}
		}
		return list;
	}

	private void backdrop(float w) {
		List<String> all = pictures();
		String now = all.get((int) (Util.getMillis() / 3500 % all.size()));
		if (picture.isEmpty()) picture = now;
		else if (!now.equals(picture)) {
			before = picture;
			picture = now;
			fade = 0;
		}
		fade = Math.min(1, fade + frame * 2.2F);
		if (fade < 1 && !before.isEmpty()) paint(before, w, 1);
		paint(picture, w, Style.easeInOut(fade));
		boolean night = ClientMatch.planned.relevant("bt_time") && get("bt_time").equals("night"), late = ClientMatch.planned.relevant("bt_time") && get("bt_time").equals("sunset");
		if (night) d.rect(LEFT, TOP, w, STAGE, 0x90030A24);
		if (late) d.fade(LEFT, TOP, w, STAGE, 0x50FF7A20, 0x30602040);
		// Dark at the bottom and at the top, so that everybody stands on something and words can be read.
		d.fade(LEFT, TOP + STAGE - 34, w, 34, 0x0006101A, 0xC006101A);
		d.fade(LEFT, TOP, w, 30, 0x8006101A, 0x0006101A);
	}

	private void paint(String name, float w, float alpha) {
		Identifier texture = Lockout.id("textures/gui/battle/" + name + ".png");
		// A little sideways all the time, like a camera that can't wait.
		float part = w / STAGE * PICTURE_H, room = PICTURE_W - part, u = room * (0.5F + 0.5F * Mth.sin(Util.getMillis() / 9000F));
		d.g.blit(GuiPipeline.TEXTURED, texture, (int) LEFT, (int) TOP, u, 0, (int) w, (int) STAGE, (int) part, PICTURE_H, PICTURE_W, PICTURE_H, Style.alpha(0xFFFFFFFF, alpha));
	}

	private void weather(float w) {
		if (!ClientMatch.planned.relevant("bt_weather") || get("bt_weather").equals("clear")) return;
		boolean snow = get("bt_biome").equals("snowy");
		float time = Util.getMillis() / 1000F;
		for (int i = 0; i < 70; i++) {
			float x = (i * 73.13F + (snow ? 6 * Mth.sin(time + i) : -time * 30)) % w, y = (i * 31.7F + time * (snow ? 18 : 190) * (1 + i % 5 * 0.12F)) % (STAGE - 8);
			if (x < 0) x += w;
			d.rect(LEFT + x, TOP + y, snow ? 1.2F : 0.6F, snow ? 1.2F : 7, snow ? 0xD0FFFFFF : 0x907AA8E0);
		}
		if (get("bt_weather").equals("thunder") && time % 5 < 0.12F) d.rect(LEFT, TOP, w, STAGE, 0x60FFFFFF);
	}

	/** Who stands there, in words. */
	private void banner(int team, float w) {
		String side = team == 0 ? "bt_r_" : "bt_b_";
		int bots = ClientMatch.planned.getInt(side + "size"), color = ShowView.team(team);
		List<Component> lines = new ArrayList<>();
		if (bots > 0) lines.add(Component.translatable("lockout.battle.bots", bots, value(side + "level")));
		int all = bots;
		for (int i = 1; i <= 3; i++) if (!get(side + "beast" + i).equals("none")) {
			all += ClientMatch.planned.getInt(side + "count" + i);
			lines.add(Component.translatable("lockout.battle.beasts", get(side + "count" + i), value(side + "beast" + i)));
		}
		float x = team == 0 ? LEFT + 6 : LEFT + w - 6, y = TOP + 5;
		Component name = Component.translatable("lockout.battle.army", ShowView.t("team." + team), all);
		if (team == 0) d.shadowed(name, x, y, 1.1F, color);
		else d.shadowed(name, x - d.font.width(name) * 1.1F, y, 1.1F, color);
		y += 11;
		for (Component line : lines) {
			if (team == 0) d.shadowed(line, x, y, 0.75F, TEXT);
			else d.shadowed(line, x - d.font.width(line) * 0.75F, y, 0.75F, TEXT);
			y += 8;
		}
	}

	private static int few(int n) {
		return n <= 4 ? n : n <= 10 ? 5 : n <= 50 ? 6 : n <= 150 ? 8 : 10;
	}

	private static List<Parade.Post> posts(int team) {
		String side = team == 0 ? "bt_r_" : "bt_b_", kind = get(side + "kind");
		float size = 25 * ClientMatch.planned.getInt(side + "scale") / 100F;
		if (size < 10) size = 10;
		List<Parade.Post> list = new ArrayList<>();
		for (int i = 1; i <= 3; i++) {
			String beast = get(side + "beast" + i);
			int n = ClientMatch.planned.getInt(side + "count" + i);
			if (!beast.equals("none")) for (int k = n <= 3 ? n : n <= 20 ? 3 : n <= 75 ? 4 : 6; k > 0; k--) list.add(new Parade.Post("mob:" + beast, List.of(), size));
		}
		Map<String, Integer> bag = KitScreen.bag(team == 0 ? 'r' : 'b').entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> (team == 0 ? "r:" : "b:") + e.getKey(), Map.Entry::getValue));
		for (int i = 0; i < few(ClientMatch.planned.getInt(side + "size")); i++) {
			String role = kind.equals("mixed") ? MIXED.get(i % MIXED.size()) : kind;
			List<ItemStack> worn = Outfit.worn(ClientMatch.planned, bag, team, role);
			list.add(new Parade.Post("tr_" + role + (team == 0 ? "_red" : "_blue"), worn, size));
		}
		return list;
	}

	// ------------------------------------------------------------------ pages

	private void tabs() {
		String[] names = {"fights", "red", "blue", "place", "rules"}, icons = {"book", "redstone", "lapis_lazuli", "filled_map", "comparator"};
		boolean team = page == 1 || page == 2;
		float w = team ? 54 : (W - 2 * LEFT - 12) / 5, x = LEFT;
		for (int i = 0; i < 5; i++) {
			int to = i;
			boolean on = page == i;
			int color = i == 1 || i == 2 ? ShowView.team(i - 1) : GREEN;
			float o = widget("tab" + i, x, TABS, w, 16, b -> open(to));
			d.round(x, TABS, w, 16, 2, on ? Style.mix(BOARD, color, 0.2F) : Style.mix(BOARD, HOT, o));
			if (on) d.rect(x + 2, TABS + 14, w - 4, 2, color);
			Component name = Component.translatable("lockout.battle.tab." + names[i]);
			float size = d.fit(name, 0.95F, w - 22), all = d.font.width(name) * size + 13;
			d.item(icons[i], x + w / 2 - all / 2 + 5, TABS + 7.5F, 10);
			d.text(name, x + w / 2 - all / 2 + 13, TABS + 4 + (0.95F - size) * 4, size, on ? 0xFFFFFFFF : Style.mix(GREY, TEXT, o));
			x += w + 3;
		}
		if (!team) return;
		int color = ShowView.team(page - 1);
		float left = x + 5, half = (W - LEFT - left - 3) / 2;
		pill("troop", Component.translatable("lockout.battle.troop"), left, TABS, half, 16, !gear, color, () -> gear = false);
		pill("gear", Component.translatable("lockout.battle.gear"), left + half + 3, TABS, half, 16, gear, color, () -> gear = true);
	}

	/** Ready-made fights as cards that say what will happen. */
	private void fights() {
		Settings.Def def = Settings.def("bt_preset");
		List<String> all = def.options().stream().filter(o -> !o.equals("custom")).toList();
		float w = (W - 2 * LEFT - 6) / 3, h = (FOOT - 4 - BODY - 6) / 3;
		for (int i = 0; i < all.size(); i++) {
			String option = all.get(i);
			boolean on = get("bt_preset").equals(option);
			float x = LEFT + i % 3 * (w + 3), y = BODY + i / 3 * (h + 3);
			Component name = SettingText.value(def, option, "");
			float o = widget("fight_" + option, x, y, w, h, b -> {
				UiSounds.click();
				ClientMatch.send("option", def.id(), def.options().indexOf(option));
			});
			d.round(x, y, w, h, 3, Style.mix(on ? Style.mix(BOARD, GREEN, 0.16F) : BOARD, HOT, o * (on ? 0.3F : 1)));
			if (on) d.rect(x + 3, y + h - 2, w - 6, 2, GREEN);
			d.item(icon(option), x + 14, y + h / 2, 15 + 3 * o);
			d.fitted(name, x + 27, y + 4.5F, 0.95F, w - 31, on ? GREEN : TEXT);
			d.wrapped(Component.translatable("lockout.option.bt_preset." + option + ".desc"), x + 27, y + 14, 0.62F, w - 31, GREY, false);
		}
	}

	private static String icon(String preset) {
		return switch (preset) {
			case "hundred" -> "iron_sword";
			case "wardens" -> "warden_spawn_egg";
			case "maces" -> "mace";
			case "apocalypse" -> "zombie_head";
			case "raid" -> "crossbow";
			case "goliath" -> "slime_ball";
			case "withers" -> "wither_skeleton_skull";
			case "farm" -> "egg";
			default -> "shield";
		};
	}

	private void team(int team) {
		String side = team == 0 ? "bt_r_" : "bt_b_";
		if (gear && ClientMatch.planned.getInt(side + "size") == 0) {
			d.centered(Component.translatable("lockout.battle.no_bots"), W / 2, BODY + 34, 1, GREY);
			return;
		}
		int n = tiles((gear ? GEAR : TROOP).stream().map(s -> side + s).toList(), BODY);
		if (!gear) return;
		float w = (W - 2 * LEFT - 9) / 4, x = LEFT + n % 4 * (w + 3), y = BODY + n / 4 * TILE;
		int things = KitScreen.bag(team == 0 ? 'r' : 'b').size();
		float o = widget("bag", x, y, w, TILE - 2, b -> {
			UiSounds.click();
			minecraft.gui.setScreen(new KitScreen(team == 0 ? 'r' : 'b', this));
		});
		if (o > 0) {
			told = Component.translatable("lockout.kit.open");
			tale = Component.translatable("lockout.kit.open.desc");
		}
		d.round(x, y, w, TILE - 2, 2, Style.mix(0xFF1C4A2C, GREEN, o * 0.3F));
		d.item("bundle", x + 11, y + TILE / 2 - 1, 13 + 2 * o);
		d.fitted(Component.translatable("lockout.kit.open").append(things > 0 ? " (" + things + ")" : ""), x + 22, y + 6, 0.95F, w - 26, 0xFFFFFFFF);
	}

	/** The maps as small pictures, and what else can be said about the place. */
	private void place() {
		Settings.Def def = Settings.def("bt_map");
		int n = def.options().size();
		float w = (W - 2 * LEFT - (n - 1) * 3) / n, h = 34;
		String look = get("bt_look").equals("random") ? "meadow" : get("bt_look"), biome = get("bt_biome").equals("random") ? "plains" : get("bt_biome");
		for (int i = 0; i < n; i++) {
			String option = def.options().get(i);
			boolean on = get("bt_map").equals(option);
			float x = LEFT + i * (w + 3);
			float o = widget("map_" + option, x, BODY, w, h, b -> {
				UiSounds.click();
				ClientMatch.send("option", def.id(), def.options().indexOf(option));
			});
			if (over(x, BODY, w, h)) pointed = def;
			d.round(x, BODY, w, h, 2, on ? GREEN : Style.mix(EDGE, 0xFF6F8CA3, o));
			if (option.equals("random")) {
				d.rect(x + 1, BODY + 1, w - 2, h - 2, HOLE);
				d.centered(Component.literal("?"), x + w / 2, BODY + 5, 1.6F + 0.2F * o, GOLD);
			} else {
				String name = option.equals("world") ? "world_" + biome : option.equals("colosseum") ? option : option + "_" + look;
				int part = (int) ((w - 2) / (h - 2) * PICTURE_H);
				d.at(x + 1, BODY + 1, 1, () -> d.g.blit(GuiPipeline.TEXTURED, Lockout.id("textures/gui/battle/" + name + ".png"), 0, 0, (PICTURE_W - part) / 2F, 0, Math.round(w - 2), (int) h - 2, part, PICTURE_H, PICTURE_W, PICTURE_H, on || o > 0.2F ? 0xFFFFFFFF : 0xFFB0B8C0));
			}
			d.fade(x + 1, BODY + h - 17, w - 2, 16, 0x0005090D, 0xF005090D);
			d.fittedCentered(SettingText.value(def, option, ""), x + w / 2, BODY + h - 10, 0.75F, w - 6, on ? GREEN : TEXT);
		}
		tiles(PLACE, BODY + h + 4);
	}

	/** @return how many there were */
	private int tiles(List<String> ids, float y) {
		List<Settings.Def> defs = ids.stream().filter(ClientMatch.planned::relevant).map(Settings::def).toList();
		float w = (W - 2 * LEFT - 9) / 4;
		for (int i = 0; i < defs.size(); i++) tile(defs.get(i), LEFT + i % 4 * (w + 3), y + i / 4 * TILE, w, TILE - 2);
		return defs.size();
	}

	private void tile(Settings.Def def, float x, float y, float w, float h) {
		String value = get(def.id()), old = values.put(def.id(), value);
		if (old != null && !old.equals(value)) lit.put(def.id(), Util.getMillis());
		float glow = Math.max(0, 1 - (Util.getMillis() - lit.getOrDefault(def.id(), 0L)) / 500F);
		boolean picks = PickScreen.picks(def), toggle = def.options().equals(List.of("off", "on")), usual = value.equals(def.fallback());
		boolean over = over(x, y, w, h);
		if (over) pointed = def;
		float o = widget("tile_" + def.id(), x, y, w, h, b -> {
			if (picks && ClientMatch.host) {
				UiSounds.click();
				minecraft.gui.setScreen(new PickScreen(def, this));
			} else step(def, b);
		});
		d.round(x, y, w, h, 2, Style.mix(Style.mix(BOARD, HOT, o), GREEN, glow * 0.35F));
		if (running()) d.rect(x, y + 3, 1.5F, h - 6, instant(def) ? GREEN : LATER);
		d.item(picks ? PickScreen.icon(def, value) : def.icon(), x + 11, y + h / 2, 12 + 2 * o + 3 * glow);
		d.fitted(SettingText.name(def), x + 22, y + 3, 0.65F, w - 26, GREY);
		if (toggle) {
			boolean on = value.equals("on");
			d.text(SettingText.value(def, value, ""), x + 22, y + 9.5F, 0.9F, on ? GREEN : GREY);
			d.round(x + w - 22, y + 9, 17, 7, 2, on ? 0xFF1C6A30 : HOLE);
			d.round(on ? x + w - 13 : x + w - 21, y + 10, 7, 5, 1, on ? 0xFFFFFFFF : GREY);
			return;
		}
		boolean arrows = over && ClientMatch.host && !picks;
		d.fitted(SettingText.value(def, value, ""), x + 22, y + 9.5F, 0.9F, w - (arrows ? 47 : 26), usual ? TEXT : GOLD);
		if (!arrows) return;
		for (int i = 0; i < 2; i++) {
			int by = i * 2 - 1;
			float ax = x + w - 24 + i * 12, a = widget("arrow" + by + def.id(), ax, y + 1, 11, h - 2, b -> step(def, by));
			d.round(ax, y + 4, 11, h - 8, 2, Style.mix(HOLE, 0xFF2A475C, a));
			d.centered(Component.literal(i == 0 ? "‹" : "›"), ax + 5.5F, y + h / 2 - 4, 1, Style.mix(GREY, 0xFFFFFFFF, a));
		}
	}

	private static boolean instant(Settings.Def def) {
		return ClientMatch.state.takesChanges() && Settings.live(def.id()) && ClientMatch.is("battle");
	}

	private static void step(Settings.Def def, int by) {
		UiSounds.click();
		ClientMatch.send("setting", def.id(), by);
	}

	// ------------------------------------------------------------------ foot

	private void foot() {
		float bw = 104, bx = W - LEFT - bw, w = W - 2 * LEFT - bw - 10;
		if (pointed != null) {
			told = SettingText.name(pointed);
			tale = SettingText.about(pointed);
		}
		if (told != null) {
			d.fitted(told, LEFT + 2, FOOT + 2, 0.95F, w, GOLD);
			d.fitted(tale, LEFT + 2, FOOT + 13, 0.8F, w, TEXT);
		} else {
			d.fitted(Component.translatable(ClientMatch.host ? "lockout.battle.hint" : "lockout.wall.host_hint"), LEFT + 2, FOOT + 7, 0.85F, w, GREY);
		}
		if (running()) {
			d.fittedCentered(Component.translatable(ClientMatch.is("battle") ? "lockout.settings.playing" : "lockout.settings.next"), bx + bw / 2, FOOT + 7, 0.9F, bw, GREEN);
			return;
		}
		if (!ClientMatch.host) return;
		big("start", Component.translatable("lockout.battle.start"), bx, FOOT, bw, 20, GREEN, () -> {
			ClientMatch.send("option", "mode", Settings.def("mode").options().indexOf("battle"));
			ClientMatch.send("start", "", 0);
			minecraft.gui.setScreen(null);
		});
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void tick() {
		if (!ClientMatch.present) minecraft.gui.setScreen(null);
	}
}
