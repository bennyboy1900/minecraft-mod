package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.events.EventsHud;
import dev.lockout.client.hud.ForceHud;
import dev.lockout.events.Catalog;
import dev.lockout.events.EventDef;
import dev.lockout.client.Style;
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
	private static final Panel[] PODIUMS = new Panel[Stage.TEAMS];
	private static final List<Panel> ALL = new ArrayList<>();
	private static final Map<UUID, ItemStack> HEADS = new HashMap<>();
	private static final Map<String, String> SHOWN = new HashMap<>();
	private static final Map<String, Float> FLASH = new HashMap<>();
	private static float time;
	private static final Map<String, String> MODE_ICONS = Map.of("auction", "gold_block", "classic", "iron_sword", "events", "nether_star", "swap", "ender_pearl", "market", "emerald", "force", "target");

	static {
		for (int i = 0; i < PODIUMS.length; i++) {
			BlockPos pos = Stage.podium(i);
			PODIUMS[i] = new Panel(new Vec3(pos.getX() + 0.5, pos.getY() + 2.1, pos.getZ() + 0.5), 270, 60, 58, 20);
			ALL.add(PODIUMS[i]);
		}
		ALL.add(WALL);
		ALL.add(TOOLS);
		ALL.add(BOARD);
	}

	private LobbyRenderer() {
	}

	public static boolean visible() {
		Minecraft client = Minecraft.getInstance();
		return ClientMatch.present && ClientMatch.state == GameState.LOBBY && client.level != null
				&& client.level.dimension() == Lockout.STAGE;
	}

	public static Panel hovered() {
		if (!visible()) return null;
		return ALL.stream().filter(Panel::wantsClick).findFirst().orElse(null);
	}

	public static List<Component> tooltip() {
		if (!visible()) return null;
		return ALL.stream().map(Panel::tooltip).filter(t -> t != null).findFirst().orElse(null);
	}

	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		time += seconds;
		FLASH.replaceAll((k, v) -> Math.max(0, v - seconds * 2.5F));
		settingsWall(pose, out, camera, seconds);
		logo(pose, out, camera, seconds);
		for (int i = 0; i < PODIUMS.length; i++) podium(i, pose, out, camera, seconds);
		teamTools(pose, out, camera, seconds);
		BOARD.begin(pose, out, camera, seconds, REACH);
		if (ClientMatch.isEvents()) eventsPreview(BOARD);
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
		List<String> modes = Settings.def("mode").options();
		for (int i = 0; i < modes.size(); i++) modeCard(p, modes.get(i), 6 + i % 3 * 121, 4 + i / 3 * 19.5F, MODE_ICONS.get(modes.get(i)), mode);
		presetsAndSeed(p, 372);
		if (mode.equals("events")) {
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
			group(p, "game", 6, 46, 118, 1, 8);
			if (auction) group(p, "auction", 130, 46, 212, 2, 7);
			group(p, "world", auction ? 348 : 130, 46, 100, 1, 8);
			objectives(p, auction ? 454 : 236, 46);
		}
		footer(p);
		p.end();
	}

	private static void modeCard(Panel p, String id, float x, float y, String icon, String current) {
		boolean active = current.equals(id);
		float h = p.widget("mode_" + id, x, y, 118, 18, d -> choose("mode", id), Component.translatable("lockout.mode." + id),
				Component.translatable("lockout.mode." + id + ".desc"));
		p.rect(x, y, 118, 18, active ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, h), 1);
		p.frame(x, y, 118, 18, active ? 1.4F : 0.8F, active ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, h), 2);
		p.item(icon, x + 11, y + 9, 13 + 3 * h, 3);
		p.fitted(Component.translatable("lockout.mode." + id), x + 22, y + 3, 1, 92, active ? Style.GOLD : Style.WARM, 3);
		p.fitted(Component.translatable("lockout.mode." + id + ".short"), x + 22, y + 11.5F, 0.6F, 92, Style.MUTED, 3);
	}

	/** Steps to a certain option, because the server only knows forwards and backwards. */
	private static void choose(String setting, String option) {
		var options = Settings.def(setting).options();
		int steps = Math.floorMod(options.indexOf(option) - options.indexOf(ClientMatch.settings.get(setting)), options.size());
		UiSounds.click();
		for (int i = 0; i < steps; i++) ClientMatch.send("setting", setting, 1);
	}

	private static void presetsAndSeed(Panel p, float x) {
		if (!ClientMatch.isLockout()) {
			String mode = ClientMatch.settings.get("mode");
			setting(p, Settings.def("preset"), -999, 0, 0);
			p.wrapped(Component.translatable("lockout.wall." + mode + "_hint"), x, 5, 0.8F, 162, Style.WARM, 2);
			p.wrapped(Component.translatable("lockout.wall." + mode + "_hint2"), x, 24, 0.75F, 162, Style.MUTED, 2);
			return;
		}
		p.text(Component.translatable("lockout.setting.preset"), x, 5, 0.75F, Style.MUTED, 2);
		var options = Settings.def("preset").options();
		for (int i = 0; i < options.size(); i++) {
			String option = options.get(i);
			boolean active = ClientMatch.settings.get("preset").equals(option);
			float bx = x + (i % 3) * 55;
			float by = 13 + (i / 3) * 13.5F;
			float h = p.widget("preset_" + option, bx, by, 52, 12, d -> choose("preset", option),
					Component.translatable("lockout.option.preset." + option), Component.translatable("lockout.option.preset." + option + ".desc"));
			p.card(bx, by, 52, 12, active ? 1 : h, active ? Style.GOLD : Style.WARM);
			p.fittedCentered(Component.translatable("lockout.option.preset." + option), bx + 26, by + 3, 0.75F, 48,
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
		float pitch = Math.min(12.4F, 99.2F / perColumn);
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
				case "time_limit", "rejoin_grace", "swap_first", "swap_limit", "market_time", "force_time" -> Component.translatable("lockout.option.minutes", value);
				case "market_start" -> Component.translatable("lockout.option.coins", value);
				case "market_death" -> Component.translatable("lockout.unit.percent", value);
				case "swap_interval", "market_events" -> Component.literal(Style.time(Integer.parseInt(value) * 20));
				case "bid_time", "event_interval" -> Component.translatable("lockout.option.seconds", value);
				default -> Component.literal(value);
			};
		}
		return Component.translatable("lockout.option." + def.id() + "." + value);
	}

	private static void objectives(Panel p, float x, float y) {
		p.rect(x, y, 80, 10, 0xFF2B2718, 1);
		p.rect(x, y + 10, 80, 0.8F, Style.GOLD, 2);
		p.centered(Component.translatable("lockout.group.objectives"), x + 40, y + 2, 0.8F, Style.GOLD, 2);
		List<Settings.Def> defs = Settings.group("objectives");
		for (int i = 0; i < defs.size(); i++) {
			Settings.Def def = defs.get(i);
			boolean on = ClientMatch.settings.on(def.id());
			float bx = x + (i % 3) * 27;
			float by = y + 13 + (i / 3) * 33;
			float h = p.widget(def.id(), bx, by, 26, 31, d -> clickSetting(def, d), Component.translatable("lockout.setting." + def.id()),
					Component.translatable("lockout.setting." + def.id() + ".desc"));
			p.card(bx, by, 26, 31, h, Style.GOLD);
			p.item(def.icon(), bx + 13, by + 11, 13 + 3 * h, 3);
			p.fittedCentered(Component.translatable("lockout.setting." + def.id()), bx + 13, by + 21, 0.6F, 24, on ? Style.WARM : Style.MUTED, 3);
			p.rect(bx + 3, by + 28, 20, 1.2F, on ? Style.GOOD : 0xFF55302D, 3);
			if (!on) p.rect(bx + 1, by + 1, 24, 26, 0x99101114, 12);
		}
	}

	/** The word mark above the wall, one tile per letter. */
	private static void logo(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Panel p = LOGO;
		p.begin(pose, out, camera, seconds, 0);
		String word = "LOCKOUT";
		for (int i = 0; i < word.length(); i++) {
			boolean lit = word.charAt(i) == 'O';
			float glow = lit ? 0.85F + 0.15F * Mth.sin(time * 2 + i) : 1;
			float x = 1 + i * 24;
			p.rect(x, 0, 22, 27, lit ? Style.mix(0xFF9A7314, Style.GOLD, glow) : Style.CARD, 0);
			p.rect(x, 25, 22, 2, lit ? 0xFF9A7314 : Style.LINE, 1);
			p.centered(Component.literal(word.substring(i, i + 1)), x + 12.2F, 4, 2.4F, lit ? Style.INK : Style.WARM, 2);
		}
		p.end();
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
		p.begin(pose, out, camera, seconds, 9);
		float h = p.widget("join", 0, 0, 60, 58, d -> ClientMatch.send("team", index), team.displayName(),
				Component.translatable(own ? "lockout.team.own" : "lockout.team.join"));
		p.rect(0, 40, 60, 18, Style.alpha(Style.INK, 0.85F), 0);
		p.rect(0, 40, 60, 1.6F, team.color(), 1);
		p.fittedCentered(team.displayName(), 30, 44, 0.9F, 54, Style.mix(team.color(), 0xFFFFFFFF, h * 0.5F), 2);
		p.centered(Component.translatable("lockout.team.count", team.members().size()), 30, 51, 0.55F, Style.MUTED, 2);
		int count = team.members().size();
		for (int i = 0; i < count; i++) {
			ClientMatch.Member member = team.members().get(i);
			float x = 30 + (i - (count - 1) / 2F) * Math.min(20, 56F / count);
			float bob = Mth.sin(time * 2 + i + index) * 1.2F;
			p.item(head(member), x, 22 + bob, 18, 2);
			if (member.ready()) p.centered(Component.literal("✔"), x + 6, 28 + bob, 0.9F, Style.GOOD, 14);
		}
		if (count == 0 && h > 0) p.centered(Component.literal("+"), 30, 16, 2.4F, Style.alpha(team.color(), h), 2);
		if (own) p.frame(0, 40, 60, 18, 1, Style.WARM, 3);
		p.end();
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
		var pool = Lockout.data().objectives.values().stream().filter(o -> ClientMatch.settings.on("cat_" + o.category())).toList();
		if (pool.isEmpty()) return;
		// A changing sample of possible tasks. The real board is only drawn when the round starts.
		int page = (int) (time / 5);
		for (int i = 0; i < size * size; i++) {
			var task = pool.get(Math.floorMod((page * 7919 + i) * 104729, pool.size()));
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
		if (ClientMatch.settings.get("mode").equals("classic")) return;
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
