package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.events.EventsHud;
import dev.lockout.client.hud.ForceHud;
import dev.lockout.events.Catalog;
import dev.lockout.events.EventDef;
import dev.lockout.client.QuickStart;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.pillars.BanScreen;
import dev.lockout.client.ui.CodexScreen;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.TextInputScreen;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.core.MarketDef;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.core.RewardDef;
import dev.lockout.core.Settings;
import dev.lockout.game.ObjectiveText;
import dev.lockout.world.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything interactive in the lobby: settings wall, team podiums, team tools, board wall and the auction showcase. */
public final class LobbyRenderer {
	private static final double REACH = 24;
	private static final Panel WALL = new Panel(Stage.WALL, 0, 540, 180, 20);
	private static final Panel LOGO = new Panel(Stage.WALL.add(0, 5.75, 0.05), 0, 169, 27, 14);
	private static final Panel TOOLS = new Panel(Stage.TEAM_TOOLS, 270, 280, 130, 20);
	private static final Panel BOARD = new Panel(Stage.BOARD_WALL, 90, 220, 180, 20);
	private static final Panel PLAYERS = new Panel(Stage.PLAYERS, 180, 260, 150, 20);
	private static final Panel[] PODIUMS = new Panel[Stage.TEAMS];
	private static final List<Panel> ALL = new ArrayList<>();
	private static final Map<UUID, ItemStack> HEADS = new HashMap<>();
	private static final Map<String, String> SHOWN = new HashMap<>();
	private static final Map<String, Float> FLASH = new HashMap<>();
	private static float time;
	private static int playerPage;
	/** Podium labels step back while the crosshair works on the screen behind them. */
	private static float faded;
	/** Team whose glass block the crosshair rests on, or -1. */
	private static int aimed = -1;
	/** The crosshair rests on the showcase podium, which opens the reference book. */
	private static boolean book;
	private static final AABB SHOWCASE = new AABB(Stage.SHOWCASE.x - 2.4, Stage.LOBBY.getY() + 1, Stage.SHOWCASE.z - 2.4, Stage.SHOWCASE.x + 2.4, Stage.LOBBY.getY() + 2, Stage.SHOWCASE.z + 2.4);
	private static final AABB EXHIBIT = AABB.ofSize(Stage.SHOWCASE.add(0, 1, 0), 1.8, 2.6, 1.8);
	/** Category whose slider is being pulled. */
	private static String pulled;
	private static int pulledTo;
	private static final Map<String, String> MODE_ICONS = Map.of("auction", "gold_block", "classic", "iron_sword", "events", "nether_star", "swap", "ender_pearl", "market", "emerald", "force", "target", "pillars", "lockout:giant_mushroom", "quiz", "bell");
	private static final List<String> PILLAR_TABS = List.of("arena", "items", "kinds", "powers", "rules");
	private static final Map<String, String> PILLAR_TAB_ICONS = Map.of("arena", "filled_map", "items", "bundle", "kinds", "hopper", "powers", "blaze_powder", "rules", "totem_of_undying");
	/** One picture per arena; the last one stands for a surprise. */
	private static final Map<String, String> ARENA_ICONS = Map.ofEntries(Map.entry("classic", "grass_block"), Map.entry("inferno", "magma_block"), Map.entry("vault", "lockout:sealed_chest"), Map.entry("rising_lava", "lava_bucket"),
			Map.entry("frozen_peaks", "blue_ice"), Map.entry("sky_ruins", "mossy_stone_bricks"), Map.entry("deep_ocean", "heart_of_the_sea"), Map.entry("clockwork", "waxed_copper_grate"), Map.entry("abyss", "crying_obsidian"),
			Map.entry("collapse", "cracked_stone_bricks"), Map.entry("toybox", "red_glazed_terracotta"), Map.entry("greenhouse", "flowering_azalea"), Map.entry("random", "lockout:lucky_dice"));
	private static String pillarTab = "arena";
	private static final List<String> QUIZ_TABS = List.of("quiz", "quiz_mix", "quiz_formats", "quiz_show");
	private static final Map<String, String> QUIZ_TAB_ICONS = Map.of("quiz", "clock", "quiz_mix", "hopper", "quiz_formats", "bookshelf", "quiz_show", "player_head");
	private static String quizTab = "quiz";
	/** The way LOCKOUT was last played, so that its card leads back there. */
	private static String variant = "auction";

	static {
		for (int i = 0; i < PODIUMS.length; i++) {
			BlockPos pos = Stage.podium(i);
			PODIUMS[i] = new Panel(new Vec3(pos.getX() + 0.5, pos.getY() + 2.95, pos.getZ() + 0.5), 270, 60, 58, 20);
		}
		ALL.add(WALL);
		ALL.add(TOOLS);
		ALL.add(BOARD);
		ALL.add(PLAYERS);
	}

	private LobbyRenderer() {
	}

	public static boolean visible() {
		Minecraft client = Minecraft.getInstance();
		return ClientMatch.present && ClientMatch.state == GameState.LOBBY && client.level != null
				&& client.level.dimension() == Lockout.STAGE;
	}

	private static Panel hovered() {
		if (!visible()) return null;
		return ALL.stream().filter(Panel::wantsClick).findFirst().orElse(null);
	}

	/** True while the crosshair rests on something clickable. */
	public static boolean aimed() {
		return visible() && (aimed >= 0 || book || hovered() != null);
	}

	public static void click(int direction) {
		Panel panel = hovered();
		if (aimed >= 0) ClientMatch.send("team", aimed);
		else if (panel != null) panel.click(direction);
		else if (book) {
			if (CodexScreen.allowed()) {
				UiSounds.click();
				Minecraft.getInstance().gui.setScreen(new CodexScreen());
			} else UiSounds.play(dev.lockout.Sounds.DENY, 1, 0.6F);
		}
	}

	/** Only the glass block itself counts, so that everything behind the podiums stays within reach. */
	private static int aim() {
		var player = Minecraft.getInstance().player;
		if (player == null || Minecraft.getInstance().gui.screen() != null) return -1;
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1).scale(REACH));
		int best = -1;
		double near = Double.MAX_VALUE;
		for (int i = 0; i < Math.min(PODIUMS.length, ClientMatch.teams.size()); i++) {
			var hit = new AABB(Stage.podium(i)).clip(eye, end);
			if (hit.isEmpty() || hit.get().distanceToSqr(eye) >= near) continue;
			near = hit.get().distanceToSqr(eye);
			best = i;
		}
		return best;
	}

	private static boolean aimsAtBook() {
		var player = Minecraft.getInstance().player;
		if (player == null || Minecraft.getInstance().gui.screen() != null) return false;
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1).scale(14));
		return SHOWCASE.contains(eye) || SHOWCASE.clip(eye, end).isPresent() || EXHIBIT.clip(eye, eye.lerp(end, 0.5)).isPresent();
	}

	public static List<Component> tooltip() {
		if (!visible()) return null;
		if (book && hovered() == null) return List.of(Component.translatable("lockout.codex.title").withColor(Style.GOLD), Component.translatable(CodexScreen.allowed() ? "lockout.codex.open" : "lockout.codex.locked"));
		if (aimed >= 0 && aimed < ClientMatch.teams.size()) return List.of(ClientMatch.teams.get(aimed).displayName(), Component.translatable(aimed == ClientMatch.team ? "lockout.team.own" : "lockout.team.join"));
		return ALL.stream().map(Panel::tooltip).filter(t -> t != null).findFirst().orElse(null);
	}

	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		time += seconds;
		FLASH.replaceAll((k, v) -> Math.max(0, v - seconds * 2.5F));
		aimed = aim();
		book = aimsAtBook();
		faded = Math.clamp(faded + (TOOLS.aimed() && aimed < 0 ? seconds : -seconds) * 6, 0, 1);
		settingsWall(pose, out, camera, seconds);
		logo(pose, out, camera, seconds);
		for (int i = 0; i < PODIUMS.length; i++) podium(i, pose, out, camera, seconds);
		teamTools(pose, out, camera, seconds);
		players(pose, out, camera, seconds);
		name(pose, out, camera);
		BOARD.begin(pose, out, camera, seconds, REACH);
		if (ClientMatch.isEvents()) eventsPreview(BOARD);
		else if (ClientMatch.is("pillars")) pillarsPreview(BOARD);
		else if (ClientMatch.is("quiz")) quizPreview(BOARD);
		else if (ClientMatch.is("swap")) swapPreview(BOARD);
		else if (ClientMatch.is("market")) marketPreview(BOARD);
		else if (ClientMatch.is("force")) forcePreview(BOARD);
		else boardPreview(BOARD);
		BOARD.end();
		showcase(pose, out, camera);
	}

	// ------------------------------------------------------------------ settings wall

	private static void settingsWall(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Panel p = WALL;
		p.begin(pose, out, camera, seconds, REACH);
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		String mode = ClientMatch.settings.get("mode");
		if (ClientMatch.isLockout()) variant = mode;
		// Auction and classic share one card, which one it is gets chosen below.
		List<String> modes = Settings.def("mode").options().stream().filter(id -> !id.equals("classic")).toList();
		for (int i = 0; i < modes.size(); i++) modeCard(p, modes.get(i), 6 + i % 4 * 90.7F, 4 + i / 3 * 19.5F, MODE_ICONS.get(modes.get(i)), mode);
		presetsAndSeed(p, 372);
		if (mode.equals("pillars")) {
			pillars(p);
		} else if (mode.equals("quiz")) {
			quiz(p);
		} else if (mode.equals("events")) {
			group(p, "events", 6, 46, 262, 2, 8);
			group(p, "game", 274, 46, 126, 1, 8, "keep_inventory", "pvp", "world_border");
			group(p, "world", 406, 46, 128, 1, 8, "seed", "start_time", "weather", "rejoin_grace", "end", "tutorial");
		} else if (mode.equals("swap")) {
			group(p, "swap", 6, 46, 262, 2, 4);
			group(p, "game", 274, 46, 126, 1, 8, "keep_inventory", "pvp", "spawn_type", "world_border");
			group(p, "world", 406, 46, 128, 1, 8, "seed", "start_time", "weather", "nether", "end", "rejoin_grace", "tutorial");
		} else if (mode.equals("market")) {
			group(p, "market", 6, 46, 262, 2, 5);
			group(p, "game", 274, 46, 126, 1, 8, "keep_inventory", "pvp", "spawn_type", "world_border");
			group(p, "world", 406, 46, 128, 1, 8, "seed", "start_time", "weather", "nether", "end", "structures", "tutorial");
		} else if (mode.equals("force")) {
			group(p, "force", 6, 46, 262, 2, 8);
			group(p, "game", 274, 46, 126, 1, 8, "keep_inventory", "pvp", "spawn_type", "world_border");
			group(p, "world", 406, 46, 128, 1, 8, "seed", "start_time", "weather", "nether", "structures", "rejoin_grace", "tutorial");
		} else {
			boolean auction = mode.equals("auction");
			variants(p, 44.5F);
			group(p, "game", 6, 59, auction ? 108 : 124, 1, 8);
			if (auction) group(p, "auction", 118, 59, 198, 2, 7);
			group(p, "world", auction ? 320 : 136, 59, auction ? 96 : 124, 1, 8);
			objectives(p, auction ? 420 : 266, 59, auction ? 114 : 268);
		}
		footer(p);
		p.end();
	}

	/** Too many settings for one wall, so they come in tabs. What does nothing right now is not there. */
	private static void pillars(Panel p) {
		for (int i = 0; i <= PILLAR_TABS.size(); i++) {
			boolean list = i == PILLAR_TABS.size();
			String id = list ? "bans" : PILLAR_TABS.get(i);
			boolean on = id.equals(pillarTab);
			float x = 6 + i * 88.4F;
			float h = p.widget("tab_" + id, x, 46, 86, 13, d -> {
				UiSounds.click();
				if (list) Minecraft.getInstance().gui.setScreen(new BanScreen());
				else pillarTab = id;
			}, Component.translatable("lockout.group.pillars_" + id), Component.translatable("lockout.group.pillars_" + id + ".desc"));
			p.rect(x, 46, 86, 13, on ? 0xFF3B3219 : Style.mix(list ? 0xFF33272A : 0xFF2B2718, Style.CARD_HOVER, h), 1);
			p.rect(x, 58, 86, 1, on ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, h), 2);
			p.item(list ? "barrier" : PILLAR_TAB_ICONS.get(id), x + 9, 52, 9 + 2 * h, 3);
			Component name = Component.translatable("lockout.group.pillars_" + id);
			int banned = list ? ClientMatch.raw.getListOrEmpty("banned").size() : 0;
			p.fitted(banned > 0 ? Component.empty().append(name).append(" (" + banned + ")") : name, x + 17, 49.2F, 0.8F, 66, on ? Style.GOLD : Style.WARM, 3);
		}
		List<Settings.Def> defs = Settings.group("pillars_" + pillarTab).stream().filter(d -> ClientMatch.settings.relevant(d.id())).toList();
		float w = 174;
		for (int i = 0; i < defs.size(); i++) setting(p, defs.get(i), 6 + i % 3 * (w + 3), 65 + i / 3 * 16F, w, 14);
	}

	/** The whole evening in four tabs. */
	private static void quiz(Panel p) {
		for (int i = 0; i < QUIZ_TABS.size(); i++) {
			String id = QUIZ_TABS.get(i);
			boolean on = id.equals(quizTab);
			float x = 6 + i * 132.5F, w = 130;
			Component name = Component.translatable("lockout.group." + id);
			float h = p.widget("tab_" + id, x, 46, w, 13, d -> {
				UiSounds.click();
				quizTab = id;
			}, name, Component.translatable("lockout.group." + id + ".desc"));
			p.rect(x, 46, w, 13, on ? 0xFF3B3219 : Style.mix(0xFF2B2718, Style.CARD_HOVER, h), 1);
			p.rect(x, 58, w, 1, on ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, h), 2);
			p.item(QUIZ_TAB_ICONS.get(id), x + 9, 52, 9 + 2 * h, 3);
			p.fitted(name, x + 18, 49.2F, 0.8F, w - 24, on ? Style.GOLD : Style.WARM, 3);
		}
		List<Settings.Def> defs = new ArrayList<>(Settings.group(quizTab).stream().filter(d -> !d.id().equals("qz_preset")).toList());
		if (quizTab.equals("quiz")) defs.add(Settings.def("tutorial"));
		boolean many = defs.size() > 15;
		float w = 174, pitch = many ? 10.4F : 16;
		for (int i = 0; i < defs.size(); i++) setting(p, defs.get(i), 6 + i % 3 * (w + 3), 65 + i / 3 * pitch, w, pitch - (many ? 1 : 2));
	}

	/** What the evening will be made of. The bars can be pulled up and down by clicking. */
	private static void quizPreview(Panel p) {
		p.rect(0, 0, p.width, p.height, 0xFF0B1030, 0);
		p.frame(3, 3, p.width - 6, p.height - 6, 1, Style.GOLD, 1);
		p.centered(Component.translatable("lockout.quiz.preview"), 110, 9, 0.8F, Style.MUTED, 2);
		p.centered(Component.literal("Q U I Z"), 110, 19, 2.6F, Style.GOLD, 2);
		int rounds = ClientMatch.settings.getInt("qz_rounds");
		double pace = ClientMatch.settings.get("qz_pace").equals("short") ? 0.85 : ClientMatch.settings.get("qz_pace").equals("long") ? 1.15 : 1;
		int minutes = (int) Math.round((rounds * 1.55 + (ClientMatch.settings.on("qz_finale") ? 6 : 1) + 2) * pace);
		p.centered(Component.translatable("lockout.quiz.length", rounds, minutes), 110, 42, 0.8F, Style.WARM, 2);
		for (int i = 0; i < Settings.QUIZ_FAMILIES.size(); i++) {
			Settings.Def def = Settings.def("qz_" + Settings.QUIZ_FAMILIES.get(i));
			int level = def.options().indexOf(ClientMatch.settings.get(def.id()));
			float y = 55 + i * 11.6F;
			float h = p.widget("preview_" + def.id(), 10, y, 200, 10.6F, d -> clickSetting(def, d), Component.translatable("lockout.setting." + def.id()), Component.translatable("lockout.setting." + def.id() + ".desc"));
			p.rect(10, y, 200, 10.6F, Style.mix(0xFF141B45, 0xFF26306B, h), 1);
			p.item(def.icon(), 18, y + 5.3F, 8.5F + 2 * h, 3);
			p.fitted(Component.translatable("lockout.setting." + def.id()), 27, y + 2.2F, 0.8F, 90, level == 0 ? Style.MUTED : Style.WARM, 3);
			for (int k = 0; k < 3; k++) p.rect(150 + k * 18, y + 3.3F, 16, 4, k < level ? Style.GOLD : 0xFF2C3468, 2);
		}
	}

	/** The arenas to choose from. */
	private static void pillarsPreview(Panel p) {
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		p.centered(Component.translatable("lockout.setting.pl_map"), 110, 6, 1.4F, Style.GOLD, 2);
		List<String> maps = new ArrayList<>(Settings.PILLAR_MAPS);
		maps.add("random");
		String now = ClientMatch.settings.get("pl_map");
		for (int i = 0; i < maps.size(); i++) {
			String id = maps.get(i);
			boolean on = id.equals(now), last = i == maps.size() - 1;
			float x = 10 + i % 4 * 50.5F, y = 23 + i / 4 * 38;
			float w = last ? 200 : 48.5F, high = last ? 22 : 36;
			float h = p.widget("arena_" + id, x, y, w, high, d -> choose("pl_map", id), Component.translatable("lockout.option.pl_map." + id).withColor(Style.GOLD), Component.translatable("lockout.option.pl_map." + id + ".desc"));
			p.card(x, y, w, high, on ? 1 : h, Style.GOLD);
			p.item(ARENA_ICONS.get(id), last ? x + 14 : x + w / 2, last ? y + 11 : y + 15 + (on ? Mth.sin(time * 2.5F) : 0), 17 + 3 * h, 3);
			p.fittedCentered(Component.translatable("lockout.option.pl_map." + id), x + w / 2, last ? y + 7.5F : y + 27.5F, last ? 0.95F : 0.7F, w - 5, on ? Style.GOLD : Style.WARM, 3);
		}
	}

	private static void modeCard(Panel p, String id, float x, float y, String icon, String current) {
		boolean lockout = id.equals("auction");
		boolean active = lockout ? ClientMatch.isLockout() : current.equals(id);
		String name = "lockout.mode." + (lockout ? "lockout" : id);
		float h = p.widget("mode_" + id, x, y, 88, 18, d -> choose("mode", lockout ? variant : id), Component.translatable(name),
				Component.translatable(name + ".desc"));
		p.rect(x, y, 88, 18, active ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, h), 1);
		p.frame(x, y, 88, 18, active ? 1.4F : 0.8F, active ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, h), 2);
		p.item(icon, x + 10, y + 9, 13 + 3 * h, 3);
		p.fitted(Component.translatable(name), x + 20, y + 3, 1, 64, active ? Style.GOLD : Style.WARM, 3);
		p.fitted(Component.translatable(name + ".short"), x + 20, y + 11.5F, 0.6F, 64, Style.MUTED, 3);
	}

	/** LOCKOUT is played in two ways, with an auction first or straight to the board. */
	private static void variants(Panel p, float y) {
		p.fitted(Component.translatable("lockout.wall.variant"), 8, y + 3, 0.8F, 62, Style.MUTED, 2);
		String[] ids = {"auction", "classic"};
		for (int i = 0; i < ids.length; i++) {
			String id = ids[i];
			boolean active = variant.equals(id);
			float x = 74 + i * 232;
			Component name = Component.translatable("lockout.mode." + id);
			float h = p.widget("variant_" + id, x, y, 228, 12, d -> choose("mode", id), name, Component.translatable("lockout.mode." + id + ".desc"));
			p.rect(x, y, 228, 12, active ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, h), 1);
			p.frame(x, y, 228, 12, active ? 1.4F : 0.8F, active ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, h), 2);
			p.item(MODE_ICONS.get(id), x + 9, y + 6, 9 + 2 * h, 3);
			p.fitted(name, x + 18, y + 3, 0.85F, 60, active ? Style.GOLD : Style.WARM, 3);
			p.right(Component.translatable("lockout.mode." + id + ".short"), x + 223, y + 3.6F, 0.7F, Style.MUTED, 3);
		}
	}

	/** Steps to a certain option, because the server only knows forwards and backwards. */
	private static void choose(String setting, String option) {
		var options = Settings.def(setting).options();
		int steps = Math.floorMod(options.indexOf(option) - options.indexOf(ClientMatch.settings.get(setting)), options.size());
		UiSounds.click();
		for (int i = 0; i < steps; i++) ClientMatch.send("setting", setting, 1);
	}

	private static void presetsAndSeed(Panel p, float x) {
		if (ClientMatch.is("pillars")) {
			presets(p, x, "pl_preset");
			return;
		}
		if (ClientMatch.is("quiz")) {
			presets(p, x, "qz_preset");
			return;
		}
		if (!ClientMatch.isLockout()) {
			String mode = ClientMatch.settings.get("mode");
			setting(p, Settings.def("preset"), -999, 0, 0);
			p.wrapped(Component.translatable("lockout.wall." + mode + "_hint"), x, 5, 0.8F, 162, Style.WARM, 2);
			p.wrapped(Component.translatable("lockout.wall." + mode + "_hint2"), x, 24, 0.75F, 162, Style.MUTED, 2);
			return;
		}
		presets(p, x, "preset");
	}

	private static void presets(Panel p, float x, String id) {
		p.text(Component.translatable("lockout.setting." + id), x, 5, 0.75F, Style.MUTED, 2);
		var options = Settings.def(id).options();
		float pitch = options.size() > 6 ? 9.7F : 13.5F, high = pitch - 1.5F;
		for (int i = 0; i < options.size(); i++) {
			String option = options.get(i);
			boolean active = ClientMatch.settings.get(id).equals(option);
			float bx = x + (i % 3) * 55;
			float by = 13 + (i / 3) * pitch;
			float h = p.widget("preset_" + option, bx, by, 52, high, d -> choose(id, option),
					Component.translatable("lockout.option." + id + "." + option), Component.translatable("lockout.option." + id + "." + option + ".desc"));
			p.card(bx, by, 52, high, active ? 1 : h, active ? Style.GOLD : Style.WARM);
			p.fittedCentered(Component.translatable("lockout.option." + id + "." + option), bx + 26, by + high / 2 - 3, 0.75F, 48,
					active ? Style.GOLD : Style.WARM, 3);
		}
	}

	private static void group(Panel p, String group, float x, float y, float w, int columns, int rows, String... only) {
		p.rect(x, y, w, 10, 0xFF2B2718, 1);
		p.rect(x, y + 10, w, 0.8F, Style.GOLD, 2);
		p.centered(Component.translatable("lockout.group." + group), x + w / 2, y + 2, 0.8F, Style.GOLD, 2);
		List<Settings.Def> defs = Settings.group(group).stream().filter(d -> only.length == 0 || List.of(only).contains(d.id())).toList();
		float cw = (w - (columns - 1) * 4) / columns;
		int perColumn = Math.max(rows, (defs.size() + columns - 1) / columns);
		float pitch = Math.min(12.4F, (145.2F - y) / perColumn);
		for (int i = 0; i < defs.size(); i++) setting(p, defs.get(i), x + (i / perColumn) * (cw + 4), y + 13 + (i % perColumn) * pitch, cw, pitch - 1);
	}

	private static void setting(Panel p, Settings.Def def, float x, float y, float w) {
		setting(p, def, x, y, w, 11.4F);
	}

	private static void setting(Panel p, Settings.Def def, float x, float y, float w, float high) {
		if (w <= 0) return;
		String value = ClientMatch.settings.get(def.id());
		String before = SHOWN.put(def.id(), value);
		if (before != null && !before.equals(value)) FLASH.put(def.id(), 1F);
		float flash = FLASH.getOrDefault(def.id(), 0F);
		float h = p.widget(def.id(), x, y, w, high, d -> clickSetting(def, d), Component.translatable("lockout.setting." + def.id()),
				Component.translatable("lockout.setting." + def.id() + ".desc"),
				Component.translatable(ClientMatch.host ? "lockout.wall.click_hint" : "lockout.wall.host_hint").withColor(Style.MUTED));
		p.card(x, y, w, high, h, Style.GOLD);
		p.item(def.icon(), x + 7, y + high / 2, 8.5F + 2 * h, 3);
		Component text = optionText(def, value);
		boolean off = value.equals("off") && def.options().size() == 2;
		float valueSize = p.fit(text, 0.8F, w * 0.36F);
		p.right(text, x + w - 4 - 3 * h, y + high / 2 - 3.1F - flash * 1.5F, valueSize, Style.mix(off ? Style.MUTED : Style.WARM, Style.GOLD, flash), 3);
		if (h > 0.05F && ClientMatch.host) {
			p.text(Component.literal(">"), x + w - 6, y + high / 2 - 3.1F, 0.8F, Style.alpha(Style.GOLD, h), 3);
		}
		p.fitted(Component.translatable("lockout.setting." + def.id()), x + 14, y + high / 2 - 3.1F, 0.8F, w * 0.54F - 8, Style.mix(0xFFD2CFC6, Style.WARM, h), 3);
	}

	private static void clickSetting(Settings.Def def, int direction) {
		UiSounds.click();
		if (def.id().equals("seed") && ClientMatch.host) {
			Minecraft.getInstance().gui.setScreen(new TextInputScreen(Component.translatable("lockout.setting.seed"), ClientMatch.seed, 32,
					text -> ClientMatch.send("seed", text, 0)));
			return;
		}
		ClientMatch.send("setting", def.id(), direction);
	}

	private static Component optionText(Settings.Def def, String value) {
		if (def.options().equals(List.of("off", "on"))) return Component.translatable("lockout.option." + value);
		if (def.id().equals("seed") && value.equals("custom")) return Component.literal(ClientMatch.seed);
		if (def.id().equals("board_size")) return Component.literal(value + " × " + value);
		if (value.chars().allMatch(Character::isDigit)) {
			return switch (def.id()) {
				case "time_limit", "rejoin_grace", "swap_first", "swap_limit", "market_time", "force_time", "pl_time" -> Component.translatable("lockout.option.minutes", value);
				case "market_start" -> Component.translatable("lockout.option.coins", value);
				case "market_death", "pl_custom_rate", "pl_double", "pl_cooldown", "pl_knockback" -> Component.translatable("lockout.unit.percent", value);
				case "swap_interval", "market_events" -> Component.literal(Style.time(Integer.parseInt(value) * 20));
				case "pl_height", "pl_width", "pl_spacing", "pl_limit" -> Component.translatable("lockout.option.blocks", value);
				case "bid_time", "event_interval", "pl_interval", "pl_rotate" -> Component.translatable("lockout.option.seconds", value);
				default -> Component.literal(value);
			};
		}
		return Component.translatable("lockout.option." + def.id() + "." + value);
	}

	/** One slider per kind of task. Pulling one moves the others along, together they always make 100 percent. */
	private static void objectives(Panel p, float x, float y, float w) {
		float o = p.widget("shares", x, y, w, 10, d -> {
			UiSounds.click();
			ClientMatch.send("share_even", 0);
		}, Component.translatable("lockout.group.shares"), Component.translatable("lockout.wall.shares"),
				Component.translatable(ClientMatch.host ? "lockout.wall.shares_even" : "lockout.wall.host_hint").withColor(Style.MUTED));
		p.rect(x, y, w, 10, Style.mix(0xFF2B2718, 0xFF4A4020, o), 1);
		p.rect(x, y + 10, w, 0.8F, Style.GOLD, 2);
		p.fittedCentered(Component.translatable("lockout.group.shares"), x + w / 2, y + 2, 0.8F, w - 6, Style.GOLD, 2);
		pull(p, x, w);
		List<Settings.Def> defs = Settings.group("objectives");
		float pitch = (145.2F - y) / defs.size();
		for (int i = 0; i < defs.size(); i++) {
			Settings.Def def = defs.get(i);
			String category = def.id().substring(4);
			float by = y + 13 + i * pitch;
			float high = pitch - 1;
			boolean held = category.equals(pulled);
			int percent = held ? pulledTo : ClientMatch.settings.getInt(def.id());
			float h = p.widget(def.id(), x, by, w, high, d -> {
				if (ClientMatch.host) {
					pulled = category;
					pulledTo = ClientMatch.settings.getInt(def.id());
				} else ClientMatch.send("share", category, percent);
			}, Component.translatable("lockout.setting." + def.id()), Component.translatable("lockout.setting." + def.id() + ".desc"),
					Component.translatable(ClientMatch.host ? "lockout.wall.slide_hint" : "lockout.wall.host_hint").withColor(Style.MUTED));
			if (held) h = 1;
			float left = x + SLIDER_LEFT;
			float length = w - SLIDER_LEFT - SLIDER_RIGHT;
			p.card(x, by, w, high, h, Style.GOLD);
			p.item(def.icon(), x + 7, by + high / 2, 7.5F + 1.5F * h, 3);
			p.fitted(Component.translatable("lockout.setting." + def.id()), x + 14, by + high / 2 - 2.9F, 0.7F, SLIDER_LEFT - 17, percent > 0 ? Style.WARM : Style.MUTED, 3);
			p.rect(left, by + high / 2 - 1, length, 2, Style.LINE, 3);
			p.rect(left, by + high / 2 - 1, length * percent / 100F, 2, Style.mix(0xFFB08A28, Style.GOLD, h), 4);
			p.rect(left + length * percent / 100F - 1.2F, by + high / 2 - 3 - h * 0.6F, 2.4F, 6 + h * 1.2F, percent > 0 ? Style.WARM : Style.MUTED, 5);
			p.right(Component.translatable("lockout.unit.percent", percent), x + w - 3, by + high / 2 - 2.9F, 0.7F, percent > 0 ? held ? Style.GOLD : Style.WARM : Style.MUTED, 3);
		}
	}

	private static final float SLIDER_LEFT = 50;
	private static final float SLIDER_RIGHT = 20;

	/** Follows the crosshair for as long as the mouse button is held. */
	private static void pull(Panel p, float x, float w) {
		if (pulled == null) return;
		var options = Minecraft.getInstance().options;
		if (!options.keyUse.isDown() && !options.keyAttack.isDown() || !p.aimed() || !ClientMatch.host) {
			pulled = null;
			return;
		}
		int percent = Math.clamp(Math.round((p.mouseX() - x - SLIDER_LEFT) / (w - SLIDER_LEFT - SLIDER_RIGHT) * 20) * 5, 0, 100);
		if (percent == pulledTo) return;
		pulledTo = percent;
		UiSounds.play(Sounds.CHANGE, 0.8F + percent / 200F, 0.35F);
		ClientMatch.send("share", pulled, percent);
	}

	/** The word mark above the wall, one tile per letter. */
	private static void logo(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Panel p = LOGO;
		p.begin(pose, out, camera, seconds, 0);
		String word = Texts.wordMark();
		// Long names get smaller tiles, so that they stay above the settings.
		float s = Math.min(1, 260F / (24 * word.length()));
		float start = (p.width - 24 * s * word.length()) / 2 + s;
		float top = 27 * (1 - s) / 2;
		for (int i = 0; i < word.length(); i++) {
			if (word.charAt(i) == ' ') continue;
			boolean lit = Texts.lit(word, i);
			float glow = lit ? 0.85F + 0.15F * Mth.sin(time * 2 + i) : 1;
			float x = start + i * 24 * s;
			p.rect(x, top, 22 * s, 27 * s, lit ? Style.mix(0xFF9A7314, Style.GOLD, glow) : Style.CARD, 0);
			p.rect(x, top + 25 * s, 22 * s, 2 * s, lit ? 0xFF9A7314 : Style.LINE, 1);
			p.centered(Component.literal(word.substring(i, i + 1)), x + 12.2F * s, top + 4 * s, 2.4F * s, lit ? Style.INK : Style.WARM, 2);
		}
		p.end();
	}

	/** The logo of the whole mod hangs above the player wall, opposite the name of the selected mode. */
	private static void name(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		double high = 1.9;
		double wide = high * QuickStart.LOGO_WIDTH / QuickStart.LOGO_HEIGHT;
		Vec3 at = Stage.PLAYERS.add(0, 6 + 0.08 * Mth.sin(time * 1.5F), -0.1);
		World3D.picture(pose, out, camera, QuickStart.LOGO, at.add(wide, high, 0), at.add(-wide, high, 0), at.add(-wide, -high, 0), at.add(wide, -high, 0));
	}

	private static void footer(Panel p) {
		boolean ready = ClientMatch.allReady();
		float pulse = ready ? 0.5F + 0.5F * Mth.sin(time * 5) : 0;
		float h = p.widget("start", 200, 160, 140, 18, d -> {
			UiSounds.click();
			ClientMatch.send("start", 0);
		}, Component.translatable("lockout.wall.start"), Component.translatable(ClientMatch.host ? "lockout.wall.start.desc" : "lockout.wall.host_hint"));
		int base = ClientMatch.host ? Style.mix(0xFF2F6B2A, 0xFF4FAF45, Math.max(h, pulse)) : 0xFF33363D;
		p.rect(200, 160, 140, 18, base, 1);
		p.frame(200, 160, 140, 18, 1.2F, Style.mix(ClientMatch.host ? 0xFF6BD65F : Style.LINE, 0xFFFFFFFF, h), 2);
		p.centered(Component.translatable("lockout.wall.start"), 270, 164.5F, 1.2F, ClientMatch.host ? Style.WARM : Style.MUTED, 3);
		if (ClientMatch.team >= 0) {
			float r = p.widget("ready", 346, 160, 70, 18, d -> ClientMatch.send("ready", 0), Component.translatable("lockout.wall.ready.desc"));
			p.card(346, 160, 70, 18, ClientMatch.ready ? 1 : r, ClientMatch.ready ? Style.GOOD : Style.WARM);
			p.fittedCentered(Component.translatable(ClientMatch.ready ? "lockout.wall.is_ready" : "lockout.wall.ready"), 381, 165, 1, 64,
					ClientMatch.ready ? Style.GOOD : Style.WARM, 3);
		}
		long players = ClientMatch.teams.stream().mapToLong(t -> t.members().size()).sum();
		long readyCount = ClientMatch.teams.stream().flatMap(t -> t.members().stream()).filter(ClientMatch.Member::ready).count();
		p.text(Component.translatable("lockout.wall.players", players, readyCount), 8, 165, 0.9F, Style.MUTED, 2);
	}

	// ------------------------------------------------------------------ teams

	private static void podium(int index, PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		if (ClientMatch.teams.size() <= index) return;
		ClientMatch.TeamView team = ClientMatch.teams.get(index);
		Panel p = PODIUMS[index];
		boolean own = ClientMatch.team == index;
		p.begin(pose, out, camera, seconds, 0);
		float h = aimed == index ? 0.75F + 0.25F * Mth.sin(time * 6) : 0;
		float seen = 1 - faded * 0.8F;
		p.rect(0, 40, 60, 18, Style.alpha(Style.INK, 0.85F * seen), 0);
		p.rect(0, 40, 60, 1.6F, Style.alpha(team.color(), seen), 1);
		p.fittedCentered(team.displayName(), 30, 44, 0.9F, 54, Style.alpha(Style.mix(team.color(), 0xFFFFFFFF, h * 0.5F), seen), 2);
		p.centered(Component.translatable("lockout.team.count", team.members().size()), 30, 51, 0.55F, Style.alpha(Style.MUTED, seen), 2);
		int count = team.members().size();
		for (int i = 0; i < count; i++) {
			ClientMatch.Member member = team.members().get(i);
			float x = 30 + (i - (count - 1) / 2F) * Math.min(20, 56F / count);
			float bob = Mth.sin(time * 2 + i + index) * 1.2F;
			p.item(head(member), x, 22 + bob, 18 * (1 - faded * 0.5F), 2);
			if (member.ready() && faded < 0.5F) p.centered(Component.literal("✔"), x + 6, 28 + bob, 0.9F, Style.GOOD, 14);
		}
		if (count == 0 && h > 0) p.centered(Component.literal("+"), 30, 16, 2.4F, Style.alpha(team.color(), h), 2);
		if (own) p.frame(0, 40, 60, 18, 1, Style.alpha(Style.WARM, seen), 3);
		p.end();
		if (h > 0) {
			// The glass lights up, so it is clear what the click goes to.
			BlockPos pos = Stage.podium(index);
			for (double y : new double[] {0.02, 1.02}) World3D.ring(pose, out, camera, new Vec3(pos.getX() + 0.5, pos.getY() + y, pos.getZ() + 0.5), 0.72, 1.05, Style.alpha(0xFFFFFFFF, h), Style.alpha(team.color(), 0));
		}
	}

	public static ItemStack head(ClientMatch.Member member) {
		return HEADS.computeIfAbsent(member.id(), id -> {
			ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
			stack.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(member.name()));
			return stack;
		});
	}

	private static void teamTools(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Panel p = TOOLS;
		p.begin(pose, out, camera, seconds, REACH);
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		p.centered(Component.translatable("lockout.group.teams"), 140, 7, 1.5F, Style.GOLD, 2);
		setting(p, Settings.def("team_size"), 12, 28, 124);
		setting(p, Settings.def("test_bots"), 144, 28, 124);
		toolButton(p, "shuffle", 12, 46, "ender_pearl", () -> ClientMatch.send("shuffle", 0));
		toolButton(p, "spectate", 144, 46, "spyglass", () -> ClientMatch.send("team", -1));
		toolButton(p, "team_name", 12, 72, "name_tag", () -> Minecraft.getInstance().gui.setScreen(new TextInputScreen(
				Component.translatable("lockout.tool.team_name"), ClientMatch.team < 0 ? "" : ClientMatch.teams.get(ClientMatch.team).name(), 16,
				text -> ClientMatch.send("team_name", text, 0))));
		toolButton(p, "captain", 144, 72, "golden_helmet", () -> ClientMatch.send("captain", 0));
		p.fittedCentered(Component.translatable("lockout.tool.hint"), 140, 108, 0.8F, 260, Style.MUTED, 2);
		p.end();
	}

	/** Player management for the creator of the world and its operators. Everyone else may look. */
	private static void players(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Panel p = PLAYERS;
		int rows = 7;
		p.begin(pose, out, camera, seconds, REACH);
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		p.frame(0, 0, p.width, p.height, 1.2F, 0xFF9A7314, 1);
		p.centered(Component.translatable("lockout.players.title"), 130, 6, 1.5F, Style.GOLD, 2);
		p.fittedCentered(Component.translatable(ClientMatch.host ? "lockout.players.hint" : "lockout.players.locked"), 130, 20, 0.7F, 240, Style.MUTED, 2);
		var everyone = ClientMatch.everyone;
		int pages = Math.max(1, (everyone.size() + rows - 1) / rows);
		playerPage = Math.clamp(playerPage, 0, pages - 1);
		for (int i = 0; i < Math.min(rows, everyone.size() - playerPage * rows); i++) playerRow(p, everyone.get(playerPage * rows + i), 30 + i * 13.5F);
		if (pages > 1) {
			for (int step : new int[] {-1, 1}) {
				float x = step < 0 ? 214 : 242;
				float h = p.widget("players_page" + step, x, 5, 12, 12, d -> {
					UiSounds.click();
					playerPage = Math.floorMod(playerPage + step, pages);
				});
				p.card(x, 5, 12, 12, h, Style.GOLD);
				p.centered(Component.literal(step < 0 ? "<" : ">"), x + 6.3F, 7.5F, 0.9F, Style.WARM, 3);
			}
			p.centered(Component.translatable("lockout.players.page", playerPage + 1, pages), 234, 8.5F, 0.6F, Style.MUTED, 2);
		}
		codexSwitch(p, 128);
		p.end();
	}

	/** Keeps curious players from reading up on what is still to come. */
	private static void codexSwitch(Panel p, float y) {
		boolean open = ClientMatch.codexOpen;
		float h = p.widget("codex_switch", 6, y, 248, 15, d -> {
			UiSounds.click();
			ClientMatch.send("codex", open ? 0 : 1);
		}, Component.translatable("lockout.players.codex"), Component.translatable("lockout.players.codex.desc"),
				Component.translatable(ClientMatch.host ? "lockout.wall.click_hint" : "lockout.wall.host_hint").withColor(Style.MUTED));
		p.card(6, y, 248, 15, h, Style.GOLD);
		p.item("knowledge_book", 15, y + 7.5F, 10 + 2 * h, 3);
		p.fitted(Component.translatable("lockout.players.codex"), 24, y + 4.4F, 0.85F, 130, Style.WARM, 3);
		p.right(Component.translatable(open ? "lockout.players.codex.all" : "lockout.players.codex.host"), 249, y + 4.4F, 0.85F, open ? Style.GOLD : Style.MUTED, 3);
	}

	private static void playerRow(Panel p, ClientMatch.Person person, float y) {
		String id = person.member().id().toString();
		Component name = Component.literal(person.member().name());
		p.rect(6, y, 248, 12.5F, Style.CARD, 1);
		p.rect(6, y, 1.6F, 12.5F, person.team() < 0 ? Style.MUTED : ClientMatch.teamColor(person.team()), 2);
		p.item(head(person.member()), 15, y + 6.2F, 10, 2);
		p.fitted(name, 23, y + 3, 0.85F, 60, Style.WARM, 2);
		for (int t = -1; t < ClientMatch.teams.size(); t++) {
			int team = t;
			float x = 100 + t * 9.6F;
			boolean own = person.team() == t;
			Component label = t < 0 ? Component.translatable("lockout.players.spectator") : ClientMatch.teams.get(t).displayName();
			float h = p.widget("assign_" + id + t, x - 0.6F, y + 0.5F, 9.6F, 11.5F, d -> {
				UiSounds.click();
				ClientMatch.send("assign", id, team);
			}, label, own ? name : Component.translatable(t < 0 ? "lockout.players.spectate" : "lockout.players.move", name).withColor(Style.MUTED));
			float grow = own ? 1 : h * 0.6F;
			if (t < 0) {
				p.item("spyglass", x + 4.2F, y + 6.2F, 8 + 2 * grow, 3);
			} else {
				int color = ClientMatch.teams.get(t).color();
				p.rect(x + 1 - grow, y + 3 - grow, 6.4F + 2 * grow, 6.4F + 2 * grow, own ? color : Style.mix(Style.CARD, color, 0.45F + 0.55F * h), 2);
			}
			if (own) p.frame(x - 0.6F, y + 1.4F, 9.6F, 9.6F, 0.9F, Style.WARM, 4);
		}
		boolean rights = person.operator() || person.creator();
		String state = person.creator() ? "creator" : person.operator() ? "op.on" : "op.off";
		Component action = person.creator() ? Component.translatable("lockout.players.creator") : Component.translatable("lockout.players." + state, name);
		Component more = Component.translatable(person.creator() ? "lockout.players.creator.desc" : ClientMatch.appoints ? "lockout.players.op.desc" : "lockout.players.creator_only").withColor(Style.MUTED);
		float h = p.widget("op_" + id, 220, y + 1, 32, 10.5F, d -> {
			UiSounds.click();
			ClientMatch.send("operator", id, person.operator() ? 0 : 1);
		}, action, more);
		p.rect(220, y + 1, 32, 10.5F, rights ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, h), 2);
		p.frame(220, y + 1, 32, 10.5F, 0.8F, rights ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, h), 3);
		p.fittedCentered(Component.translatable(person.creator() ? "lockout.players.creator" : "lockout.players.op"), 236, y + 3.2F, 0.8F, 28, rights ? Style.GOLD : Style.MUTED, 4);
	}

	private static void toolButton(Panel p, String id, float x, float y, String icon, Runnable action) {
		float h = p.widget("tool_" + id, x, y, 124, 22, d -> {
			UiSounds.click();
			action.run();
		}, Component.translatable("lockout.tool." + id), Component.translatable("lockout.tool." + id + ".desc"));
		p.card(x, y, 124, 22, h, Style.GOLD);
		p.item(icon, x + 13, y + 11, 15 + 3 * h, 3);
		p.fitted(Component.translatable("lockout.tool." + id), x + 26, y + 7, 1, 92, Style.WARM, 3);
	}

	// ------------------------------------------------------------------ east wing

	private static void boardPreview(Panel p) {
		int size = ClientMatch.settings.getInt("board_size");
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		p.centered(Component.translatable("lockout.wall.board"), 110, 5, 1.1F, Style.GOLD, 2);
		float cell = 146F / size;
		Map<String, List<ObjectiveDef>> pool = new HashMap<>();
		Lockout.data().objectives.values().forEach(o -> pool.computeIfAbsent(o.category(), c -> new ArrayList<>()).add(o));
		// As many of each kind as the sliders ask for.
		List<String> kinds = new ArrayList<>();
		ClientMatch.settings.shares().forEach((c, share) -> kinds.addAll(java.util.Collections.nCopies(share, c)));
		// A changing sample of possible tasks. The real board is only drawn when the round starts.
		int page = (int) (time / 5);
		for (int i = 0; i < size * size; i++) {
			List<ObjectiveDef> tasks = pool.get(kinds.get((i * 100 / (size * size) + page * 37) % kinds.size()));
			var task = tasks.get(Math.floorMod((page * 7919 + i) * 104729, tasks.size()));
			float x = 110 - 73 + (i % size) * cell;
			float y = 18 + (i / size) * cell;
			float flip = Math.abs(Math.clamp((time % 5) * 3 - (i % size + i / size) * 0.12F, 0, 1) * 2 - 1);
			float h = p.widget("cell" + i, x, y, cell, cell, null, dev.lockout.game.ObjectiveText.title(task),
					Component.translatable("lockout.setting.cat_" + task.category()).withColor(Style.MUTED));
			p.card(x + 1, y + 1, cell - 2, cell - 2, h, Style.GOLD);
			p.item(task.icon(), x + cell / 2, y + cell / 2, cell * 0.62F * flip + 0.01F, 3);
		}
		p.fittedCentered(Component.translatable("lockout.option.preview." + ClientMatch.settings.get("preview")), 110, 168, 0.8F, 200, Style.MUTED, 2);
	}

	private static void eventsPreview(Panel p) {
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		p.centered(Component.translatable("lockout.mode.events"), 110, 6, 1.4F, Style.GOLD, 2);
		List<Settings.Def> defs = Settings.group("events").stream().filter(d -> d.id().startsWith("ev_")).toList();
		for (int i = 0; i < defs.size(); i++) {
			Settings.Def def = defs.get(i);
			boolean on = ClientMatch.settings.on(def.id());
			float x = 12 + (i % 3) * 67;
			float y = 28 + (i / 3) * 48;
			float h = p.widget("wall_" + def.id(), x, y, 62, 44, d -> clickSetting(def, d), Component.translatable("lockout.setting." + def.id()),
					Component.translatable("lockout.setting." + def.id() + ".desc"));
			p.card(x, y, 62, 44, h, Style.GOLD);
			p.item(def.icon(), x + 31, y + 17 + Mth.sin(time * 2 + i) * 1.2F, 20 + 4 * h, 3);
			p.fittedCentered(Component.translatable("lockout.setting." + def.id()), x + 31, y + 33, 0.7F, 58, on ? Style.WARM : Style.MUTED, 3);
			if (!on) p.rect(x + 1, y + 1, 60, 42, 0x99101114, 12);
		}
	}

	/** Everything that can turn up after a swap; the heads show what the mode is about. */
	private static void swapPreview(Panel p) {
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		p.centered(Component.translatable("lockout.mode.swap"), 110, 6, 1.4F, Style.GOLD, 2);
		float turn = Style.easeInOut(Math.clamp((time % 4 - 2.6F) / 0.7F, 0, 1)) + (int) (time / 4) % 2;
		List<ClientMatch.Member> members = ClientMatch.teams.stream().flatMap(t -> t.members().stream()).toList();
		for (int i = 0; i < 2; i++) {
			double angle = Math.PI * (i + turn);
			float x = 110 + (float) Math.cos(angle) * 34;
			float y = 40 + (float) Math.sin(angle) * 11;
			ItemStack stack = i < members.size() ? head(members.get(i)) : new ItemStack(Items.ZOMBIE_HEAD);
			p.item(stack, x, y, 20 + 3 * (float) Math.sin(angle), 6 + (int) (4 * Math.sin(angle)));
		}
		p.item("ender_pearl", 110, 40, 12 + 2 * Mth.sin(time * 3), 6);
		p.fittedCentered(Component.translatable("lockout.wall.swap_abilities"), 110, 62, 0.8F, 200, Style.MUTED, 2);
		List<RewardDef> pool = Lockout.data().rewards.values().stream().filter(r -> r.pool().equals("swap")).toList();
		for (int i = 0; i < pool.size(); i++) {
			RewardDef def = pool.get(i);
			float x = 16 + (i % 8) * 24;
			float y = 74 + (i / 8) * 26;
			float h = p.widget("ability_" + def.id(), x, y, 22, 24, null, Component.translatable("reward.lockout." + def.id()),
					Component.translatable("reward.lockout." + def.id() + ".desc"));
			p.card(x, y, 22, 24, h, Style.GOLD);
			p.item(def.icon(), x + 11, y + 12, 14 + 3 * h, 3);
		}
		String[] steps = {"trap", "swap", "pick"};
		for (int i = 0; i < 3; i++) p.fitted(Component.translatable("lockout.wall.swap_step." + steps[i]), 16, 134 + i * 13, 0.85F, 190, Style.WARM, 2);
	}

	/** Special items of the shop above a price that never stands still. */
	private static void marketPreview(Panel p) {
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		p.centered(Component.translatable("lockout.mode.market"), 110, 6, 1.4F, Style.GOLD, 2);
		p.rect(12, 22, 196, 36, 0xFF15171B, 1);
		String[] icons = {"diamond", "iron_ingot", "wheat", "ender_pearl"};
		int turn = (int) (time / 5) % icons.length;
		float before = Float.NaN;
		float line = 40;
		for (int i = 0; i < 82; i++) {
			float at = time * 0.35F + i * 0.06F + turn * 40;
			line = 40 - 11 * (Mth.sin(at) * 0.6F + Mth.sin(at * 2.7F) * 0.3F + Mth.sin(at * 6.1F) * 0.14F);
			float from = Float.isNaN(before) ? line : Math.min(before, line);
			p.rect(14 + i * 2, from, 2, Math.max(1.4F, Math.abs((Float.isNaN(before) ? line : before) - line) + 1), line < 40 ? Style.GOOD : Style.BAD, 2);
			before = line;
		}
		p.item(icons[turn], 192, 34 + Mth.sin(time * 2), 20, 3);
		p.centered(Component.literal((line < 40 ? "▲ +" : "▼ −") + Math.abs(Math.round((40 - line) * 5)) + " %"), 192, 48, 0.7F, line < 40 ? Style.GOOD : Style.BAD, 3);
		List<MarketDef.Offer> specials = specials();
		for (int i = 0; i < specials.size(); i++) {
			MarketDef.Offer offer = specials.get(i);
			float x = 12 + (i % 7) * 28;
			float y = 63 + (i / 7) * 34;
			float h = p.widget("offer_" + offer.id(), x, y, 26, 32, null, Component.translatable("shop.lockout." + offer.id()),
					Component.translatable("shop.lockout." + offer.id() + ".desc"));
			p.card(x, y, 26, 32, h, Style.GOLD);
			p.item(offer.icon(), x + 13, y + 12, 16 + 3 * h, 3);
			p.centered(Component.literal(Integer.toString(offer.price())), x + 13, y + 23, 0.7F, Style.GOLD, 3);
		}
		for (int i = 0; i < 3; i++) p.fitted(Component.translatable("lockout.wall.market_step." + (i + 1)), 12, 136 + i * 13, 0.85F, 196, Style.WARM, 2);
	}

	/** Quests that change every few seconds, the way they do in a round. */
	private static void forcePreview(Panel p) {
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		p.centered(Component.translatable("lockout.mode.force"), 110, 6, 1.4F, Style.GOLD, 2);
		float phase = time % 5;
		ObjectiveDef quest = sampleQuest(0);
		int color = ForceHud.color(quest.category());
		float in = Style.easeOut(phase * 3);
		p.rect(12, 22, 196, 46, 0xFF1B1D22, 1);
		p.rect(12, 22, 196 * in, 1.5F, color, 2);
		p.item(quest.icon(), 35, 44, 24 * Math.max(0.01F, Style.easeBack(Math.min(1, phase * 3))), 3);
		p.text(Component.translatable("lockout.force.kind." + quest.category()), 60, 28, 0.8F, color, 2);
		p.fitted(ObjectiveText.title(quest), 60, 39, 1.05F, 142, Style.WARM, 2);
		for (int i = 0; i < 5; i++) p.rect(60 + i * 10, 53, 8, 4, i < quest.difficulty() ? color : 0xFF3A3D45, 2);
		p.rect(12, 66, 196 * (1 - phase / 5), 2, color, 2);
		List<String> kinds = Settings.FORCE_KINDS;
		for (int i = 0; i < kinds.size(); i++) {
			String kind = kinds.get(i);
			boolean on = ClientMatch.settings.on("force_" + kind);
			float x = 12 + (i % 5) * 39.4F;
			float y = 74 + (i / 5) * 29;
			float h = p.widget("kind_" + kind, x, y, 38, 27, null, Component.translatable("lockout.setting.force_" + kind), Component.translatable("lockout.setting.force_" + kind + ".desc"));
			boolean now = kind.equals(quest.category());
			p.card(x, y, 38, 27, now ? 1 : h, ForceHud.color(kind));
			p.item(Settings.def("force_" + kind).icon(), x + 19, y + 10, 13 + (now ? 3 : 0) + 2 * h, 3);
			p.fittedCentered(Component.translatable("lockout.setting.force_" + kind), x + 19, y + 19, 0.6F, 36, on ? Style.WARM : Style.MUTED, 3);
			if (!on) p.rect(x + 1, y + 1, 36, 25, 0x99101114, 12);
		}
		for (int i = 0; i < 3; i++) p.fitted(Component.translatable("lockout.wall.force_step." + (i + 1)), 12, 136 + i * 13, 0.85F, 196, Style.WARM, 2);
	}

	/** Goes through the kinds that are switched on. */
	private static ObjectiveDef sampleQuest(int shift) {
		List<String> kinds = ClientMatch.settings.enabledForceKinds();
		int turn = (int) (time / 5) + shift;
		String kind = kinds.get(Math.floorMod(turn, kinds.size()));
		List<ObjectiveDef> all = Lockout.data().force.values().stream().filter(q -> q.category().equals(kind)).toList();
		return all.get(Math.floorMod(turn * 31, all.size()));
	}

	private static List<MarketDef.Offer> specials() {
		return Lockout.data().shop.values().stream().filter(o -> o.kind().equals("special")).toList();
	}

	private static void showcase(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		float lit = book ? 0.75F + 0.25F * Mth.sin(time * 6) : 0.25F + 0.1F * Mth.sin(time * 2);
		World3D.ring(pose, out, camera, new Vec3(Stage.SHOWCASE.x, Stage.LOBBY.getY() + 1.03, Stage.SHOWCASE.z), 2.6, 3.1, Style.alpha(Style.GOLD, lit), Style.alpha(Style.GOLD, 0));
		World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, -0.25, 0), Component.translatable(CodexScreen.allowed() ? "lockout.codex.sign" : "lockout.codex.sign.locked"), 0.02F, !CodexScreen.allowed() ? Style.MUTED : book ? Style.GOLD : Style.WARM);
		if (ClientMatch.is("classic")) {
			ObjectiveDef quest = List.copyOf(Lockout.data().objectives.values()).get((int) (time / 5) * 37 % Lockout.data().objectives.size());
			float size = 1.9F * Math.max(0.01F, Style.easeBack(Math.min(time % 5 * 2, (5 - time % 5) * 4)));
			World3D.item(pose, out, camera, Stage.SHOWCASE.add(0, 0.9 + Mth.sin(time * 1.6F) * 0.12, 0), Panel.stack(quest.icon()), size, time * 50);
			World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.5, 0), ObjectiveText.title(quest), 0.03F, Style.GOLD);
			World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.15, 0), Component.translatable("lockout.setting.cat_" + quest.category()), 0.02F, Style.MUTED);
			return;
		}
		if (ClientMatch.is("market")) {
			List<MarketDef.Offer> specials = specials();
			MarketDef.Offer offer = specials.get((int) (time / 6) % specials.size());
			float size = 1.9F * Math.max(0.01F, Style.easeBack(Math.min(time % 6 * 2, (6 - time % 6) * 4)));
			World3D.item(pose, out, camera, Stage.SHOWCASE.add(0, 0.9 + Mth.sin(time * 1.6F) * 0.12, 0), Panel.stack(offer.icon()), size, time * 50);
			World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.5, 0), Component.translatable("shop.lockout." + offer.id()), 0.035F, Style.GOLD);
			World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.15, 0), Component.translatable("shop.lockout." + offer.id() + ".desc"), 0.013F, Style.MUTED);
			return;
		}
		if (ClientMatch.is("force")) {
			ObjectiveDef quest = sampleQuest(3);
			float size = 1.9F * Math.max(0.01F, Style.easeBack(Math.min(time % 5 * 2, (5 - time % 5) * 4)));
			World3D.item(pose, out, camera, Stage.SHOWCASE.add(0, 0.9 + Mth.sin(time * 1.6F) * 0.12, 0), Panel.stack(quest.icon()), size, time * 50);
			World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.5, 0), ObjectiveText.title(quest), 0.03F, ForceHud.color(quest.category()));
			World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.15, 0), Component.translatable("lockout.force.kind." + quest.category()), 0.02F, Style.MUTED);
			return;
		}
		boolean events = ClientMatch.settings.get("mode").equals("events");
		boolean swap = ClientMatch.is("swap");
		List<RewardDef> rewards = Lockout.data().rewards.values().stream().filter(r -> r.pool().equals("swap") == swap).toList();
		int index = (int) (time / 6);
		float phase = time % 6;
		float pop = Style.easeBack(Math.min(phase * 2, (6 - phase) * 4));
		RewardDef reward = rewards.get(Math.floorMod(index * 17, rewards.size()));
		List<EventDef> all = List.copyOf(Catalog.ALL.values());
		EventDef event = all.get(Math.floorMod(index * 29, all.size()));
		ItemStack stack = Panel.stack(events ? event.icon() : reward.icon());
		World3D.item(pose, out, camera, Stage.SHOWCASE.add(0, 0.9 + Mth.sin(time * 1.6F) * 0.12, 0), stack, 1.9F * Math.max(0.01F, pop), time * 50);
		Component title = events ? EventsHud.name(event.id()) : Component.translatable("reward.lockout." + reward.id());
		int color = events ? EventsHud.color(event.category()) : 0xFF000000 | Integer.parseInt(reward.color().substring(1), 16);
		World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.5, 0), title, 0.035F, color);
		if (events) {
			World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.15, 0), Component.translatable("event.lockout." + event.id() + ".desc"), 0.013F, Style.MUTED);
		} else {
			World3D.label(pose, out, camera, Stage.SHOWCASE.add(0, 2.15, 0), Component.translatable("lockout.rarity." + reward.rarity()), 0.02F, Style.MUTED);
		}
	}
}
