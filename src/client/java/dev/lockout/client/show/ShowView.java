package dev.lockout.client.show;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.hud.Announcements;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Table;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** What people see who watch bots play: how both sides are doing, what just happened, and nine tools to meddle with. */
public final class ShowView {
	static final int RED = 0xFFFF6A5C, BLUE = 0xFF6AB4FF;

	/** Something in the hotbar. Options are what a left click chooses from. */
	record Tool(String id, String icon, List<String> options) {
	}

	static final List<Tool> TOOLS = List.of(
			new Tool("chest", "chest", List.of()),
			new Tool("drop", "diamond_sword", List.of()),
			new Tool("crate", "barrel", List.of()),
			new Tool("wrath", "lightning_rod", List.of("bolt", "tnt", "anvil", "meteor")),
			new Tool("mob", "zombie_spawn_egg", List.of("zombie", "skeleton", "creeper", "spider", "slime", "witch", "blaze", "vindicator", "iron_golem", "ravager", "warden", "wither")),
			new Tool("hand", "lead", List.of()),
			new Tool("spell", "splash_potion", List.of("bless", "curse")),
			new Tool("event", "nether_star", List.of("meteors", "storm", "anvils", "tnt", "crates", "undead", "heal", "rage", "moon", "giants", "swap", "bounty", "truce", "sudden")),
			new Tool("time", "clock", List.of("0", "1", "2", "3", "4", "5", "6")));

	private static CompoundTag data = new CompoundTag(), end = new CompoundTag();
	static CompoundTag list = new CompoundTag(), star = new CompoundTag();
	static int slot;
	/** What is chosen for every tool that has something to choose from. */
	static final String[] chosen = {"", "diamond_sword", "", "bolt", "zombie", "", "bless", "", "3"};
	private static int used = 100, switched, lastFeed, ended, since, shown;
	private static final List<int[]> fresh = new ArrayList<>();

	private ShowView() {
	}

	public static void clear() {
		data = new CompoundTag();
		end = new CompoundTag();
		list = new CompoundTag();
		star = new CompoundTag();
		used = 100;
		switched = lastFeed = ended = shown = 0;
		fresh.clear();
		WarView.clear();
	}

	static Component t(String key, Object... args) {
		return Component.translatable("lockout.show." + key, args);
	}

	/** What somebody is doing. Hunters have words of their own for that. */
	static Component state(String id) {
		for (String key : List.of("lockout.show.state.", "lockout.manhunt.state.")) if (net.minecraft.locale.Language.getInstance().has(key + id)) return Component.translatable(key + id);
		return t("state.run");
	}

	// ------------------------------------------------------------------ news from the server

	public static boolean accept(String name, CompoundTag tag) {
		switch (name) {
			case "show" -> {
				data = tag;
				since = 0;
				for (CompoundTag f : list(tag, "feed")) {
					int n = f.getIntOr("n", 0);
					if (n <= lastFeed) continue;
					lastFeed = n;
					fresh.add(new int[]{n, 0});
				}
			}
			case "show_list" -> list = tag;
			case "show_star" -> star = tag;
			case "show_open" -> {
				int id = tag.getIntOr("id", -1);
				star = new CompoundTag();
				Minecraft.getInstance().gui.setScreen(new ShowScreen(id));
				UiSounds.play(SoundEvents.CHEST_OPEN, 1.2F, 0.4F);
			}
			case "show_go" -> {
				boolean race = ClientMatch.is("speedrun");
				Announcements.banner(t(race ? "race" : "fight"), t(race ? "race.below" : "fight.below"), Style.GOLD);
			}
			case "show_event" -> {
				String id = tag.getStringOr("id", ""), by = tag.getStringOr("by", "");
				Announcements.banner(t("event." + id), by.isEmpty() ? t("event." + id + ".desc") : t("event_by", t("event." + id + ".desc"), by), color(id));
				UiSounds.play(SoundEvents.BELL_RESONATE, 1.2F, 0.7F);
			}
			case "show_end" -> {
				if (end.isEmpty()) ended = 0;
				end = tag;
				if (Minecraft.getInstance().gui.screen() instanceof RingScreen r) r.onClose();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static int color(String event) {
		return switch (event) {
			case "meteors", "tnt", "rage" -> 0xFFFF7A3C;
			case "storm", "truce", "crates" -> 0xFF7AC8FF;
			case "heal", "bounty" -> 0xFFFFD84A;
			case "undead" -> 0xFF7ACB5C;
			case "moon", "swap" -> 0xFFC48CFF;
			case "sudden" -> 0xFFFF4A4A;
			default -> 0xFFD8D8E0;
		};
	}

	static List<CompoundTag> list(CompoundTag from, String name) {
		return from.getListOrEmpty(name).stream().map(x -> (CompoundTag) x).toList();
	}

	static Component read(CompoundTag from, String key) {
		var level = Minecraft.getInstance().level;
		if (level == null || !from.contains(key)) return Component.empty();
		return ComponentSerialization.CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), from.get(key)).result().orElse(Component.empty());
	}

	static int team(int team) {
		return team == 0 ? RED : BLUE;
	}

	/** What somebody is: a kind of bot, or a creature of the game. */
	static Component role(String id) {
		return id.startsWith("mob:") ? Component.translatable("entity.minecraft." + id.substring(4)) : t("role." + id);
	}

	static void face(Draw d, String skin, float x, float y, int size, int color) {
		if (skin.startsWith("mob:")) {
			// A creature has no head to cut out, but it has an egg.
			String kind = skin.substring(4);
			d.item(kind.equals("giant") ? "zombie_head" : kind + "_spawn_egg", Math.round(x) + size / 2F, Math.round(y) + size / 2F, size);
			return;
		}
		PlayerFaceExtractor.extractRenderState(d.g, Lockout.id("textures/entity/" + skin + ".png"), Math.round(x), Math.round(y), size, true, false, color);
	}

	static CompoundTag data() {
		return data;
	}

	static boolean race() {
		return data.getStringOr("kind", "").equals("race");
	}

	public static boolean on() {
		return ClientMatch.present && (ClientMatch.is("battle") || ClientMatch.is("warlord") || ClientMatch.is("speedrun"));
	}

	public static boolean watching() {
		var player = Minecraft.getInstance().player;
		return on() && ClientMatch.state.isPlaying() && player != null && player.isSpectator();
	}

	// ------------------------------------------------------------------ keys and mouse

	public static void keys(Minecraft client) {
		if (!watching()) return;
		if (WarView.commands()) {
			WarView.keys(client);
			return;
		}
		for (int i = 0; i < 9; i++) while (client.options.keyHotbarSlots[i].consumeClick()) pick(i);
		while (client.options.keyInventory.consumeClick()) {
			star = new CompoundTag();
			client.gui.setScreen(new ShowScreen(-1));
		}
		while (client.options.keyUse.consumeClick()) use(client);
		// Whoever has the chest in his hand looks through somebody's eyes with a left click, as spectators always do.
		if (slot != 0) while (client.options.keyAttack.consumeClick()) choose(client);
		else if (data.getIntOr("star", -1) >= 0 && !data.getBooleanOr("inside", false)) while (client.options.keyPickItem.consumeClick()) ClientMatch.send("show_go", "in", data.getIntOr("star", -1));
	}

	/** How much room the clock at the top takes. */
	public static float below() {
		return !on() || data.isEmpty() ? 0 : ClientMatch.is("speedrun") ? 26 : 44;
	}

	static void pick(int i) {
		if (i == slot) return;
		slot = i;
		switched = 0;
		UiSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.7F, 0.15F);
	}

	/** Whether the wheel has been used up. While sprinting it sets how fast people fly, as always. */
	public static boolean scroll(double way) {
		Minecraft client = Minecraft.getInstance();
		if (!watching() || client.gui.screen() != null || client.options.keySprint.isDown() || way == 0) return false;
		if (WarView.commands()) WarView.pick(Math.floorMod(WarView.slot - (int) Math.signum(way), 9));
		else pick(Math.floorMod(slot - (int) Math.signum(way), 9));
		return true;
	}

	private static void use(Minecraft client) {
		used = 0;
		Tool tool = TOOLS.get(slot);
		switch (tool.id) {
			case "event" -> choose(client);
			case "time" -> {
				ClientMatch.send("show_time", "", data.getIntOr("pace", 3) == 0 ? 3 : 0);
				UiSounds.play(SoundEvents.LEVER_CLICK, data.getIntOr("pace", 3) == 0 ? 1.2F : 0.8F, 0.6F);
			}
			case "drop" -> ClientMatch.send("show_tool", "drop:" + chosen[1], client.options.keySprint.isDown() ? 64 : 1);
			case "wrath", "spell" -> ClientMatch.send("show_tool", chosen[slot], 1);
			case "mob" -> ClientMatch.send("show_tool", "mob:" + chosen[4], 1);
			default -> ClientMatch.send("show_tool", tool.id, 1);
		}
	}

	private static void choose(Minecraft client) {
		Tool tool = TOOLS.get(slot);
		if (tool.id.equals("drop")) client.gui.setScreen(new ItemScreen());
		else if (!tool.options.isEmpty()) client.gui.setScreen(new RingScreen(slot));
	}

	public static void tick() {
		since++;
		used++;
		switched++;
		fresh.forEach(f -> f[1]++);
		fresh.removeIf(f -> f[1] > 160);
		if (!end.isEmpty()) ended++;
		shown = data.isEmpty() ? 0 : shown + 1;
		glide();
		WarView.tick();
		if (!end.isEmpty() && (!on() || ClientMatch.state == GameState.LOBBY)) clear();
	}

	/** Only what belongs into a video. */
	public static boolean bare;
	private static int hands;

	/** Flies after whomever somebody follows, until he takes over himself. */
	private static void glide() {
		Minecraft client = Minecraft.getInstance();
		if (!on() || client.player == null || client.level == null || client.getCameraEntity() != client.player || data.getIntOr("star", -1) < 0) return;
		var o = client.options;
		if (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown() || o.keyShift.isDown()) hands = 60;
		if (hands > 0) {
			hands--;
			return;
		}
		Entity to = client.level.getEntity(data.getCompoundOrEmpty("followed").getIntOr("body", -1));
		if (to == null) return;
		Vec3 gap = to.getEyePosition().subtract(client.player.getEyePosition());
		double flat = gap.horizontalDistance(), want = 7.5;
		Vec3 way = flat < 0.1 ? Vec3.ZERO : gap.multiply(1, 0, 1).normalize().scale(flat > want ? flat - want : 0);
		double up = gap.y + 3.2;
		Vec3 pull = way.add(0, Math.abs(up) > 1 ? up : 0, 0).scale(0.12);
		if (pull.length() < 0.03) return;
		client.player.setDeltaMovement(client.player.getDeltaMovement().scale(0.6).add(pull.scale(0.4)));
		// Looks after him as well, but only when he is about to run out of the picture.
		float yaw = (float) Math.toDegrees(Math.atan2(-gap.x, gap.z)), off = net.minecraft.util.Mth.wrapDegrees(yaw - client.player.getYRot());
		if (Math.abs(off) > 14) client.player.setYRot(client.player.getYRot() + (off - Math.signum(off) * 14) * 0.12F);
	}

	static String icon(int slot) {
		String now = chosen[slot];
		return switch (TOOLS.get(slot).id) {
			case "drop" -> now;
			case "wrath" -> switch (now) {
				case "tnt" -> "tnt";
				case "anvil" -> "anvil";
				case "meteor" -> "fire_charge";
				default -> "lightning_rod";
			};
			case "mob" -> now + "_spawn_egg";
			case "spell" -> now.equals("bless") ? "golden_apple" : "fermented_spider_eye";
			default -> TOOLS.get(slot).icon;
		};
	}

	static String eventIcon(String id) {
		return switch (id) {
			case "meteors" -> "fire_charge";
			case "storm" -> "lightning_rod";
			case "anvils" -> "anvil";
			case "tnt" -> "tnt";
			case "crates" -> "barrel";
			case "undead" -> "zombie_head";
			case "heal" -> "golden_apple";
			case "rage" -> "blaze_powder";
			case "moon" -> "end_stone";
			case "giants" -> "iron_block";
			case "swap" -> "ender_pearl";
			case "bounty" -> "gold_ingot";
			case "truce" -> "white_banner";
			default -> "skeleton_skull";
		};
	}

	/** What a tool with its option is called. */
	static Component label(int slot, String option) {
		String id = TOOLS.get(slot).id;
		return switch (id) {
			case "drop" -> dev.lockout.client.ui.Panel.stack(option).getHoverName();
			case "mob" -> Component.translatable("entity.minecraft." + option);
			case "wrath", "spell" -> t("tool." + option);
			case "event" -> t("event." + option);
			case "time" -> t("pace." + option);
			default -> t("tool." + id);
		};
	}

	// ------------------------------------------------------------------ on the screen

	public static void draw(GuiGraphicsExtractor g) {
		Draw d = new Draw(g);
		if (!ClientMatch.state.isPlaying()) return;
		if (data.isEmpty()) return;
		if (!end.isEmpty()) {
			Curtain.draw(d, end, ended);
			return;
		}
		if (race()) RaceHud.draw(d);
		else if (ClientMatch.is("warlord")) WarView.score(d);
		else score(d);
		feed(d);
		if (bare || !watching() || Minecraft.getInstance().gui.screen() != null) return;
		follows(d);
		if (WarView.commands()) WarView.draw(d);
		else if (!ClientMatch.is("warlord")) hotbar(d);
	}

	/** Two armies pulling at one rope. */
	private static void score(Draw d) {
		float w = Math.min(300, d.width() - 200), x = d.width() / 2F - w / 2, y = 5;
		CompoundTag red = data.getCompoundOrEmpty("red"), blue = data.getCompoundOrEmpty("blue");
		float mid = d.width() / 2F, side = w / 2 - 28;
		Table.plate(d, x - 4, y - 2, w + 8, 35, 0);
		for (int i = 0; i < 2; i++) {
			CompoundTag t = i == 0 ? red : blue;
			boolean left = i == 0;
			int color = team(i), all = t.getIntOr("all", 0), alive = t.getIntOr("alive", 0);
			float hp = t.getFloatOr("hp", 0), sx = left ? x : x + w - side;
			Component count = Component.literal(alive + " / " + all), percent = Component.literal(Math.round(hp * 100) + " %");
			if (left) {
				d.text(count, sx + 2, y + 2, 1.1F, color);
				d.right(percent, sx + side, y + 3, 0.85F, Table.TEXT);
			} else {
				d.right(count, sx + side - 2, y + 2, 1.1F, color);
				d.text(percent, sx, y + 3, 0.85F, Table.TEXT);
			}
			d.rect(sx, y + 13, side, 7, 0xFF05090D);
			float full = side * Math.clamp(hp, 0, 1);
			d.rect(left ? sx + side - full : sx, y + 13, full, 7, color);
			d.rect(left ? sx + side - full : sx, y + 13, full, 2.5F, 0x48FFFFFF);
			String plan = data.getStringOr("plan" + i, "");
			Component below = t("score", t("plan." + plan), t.getIntOr("kills", 0));
			if (left) d.fitted(below, sx + 2, y + 23, 0.7F, side - 4, Table.GREY);
			else {
				float size = d.fit(below, 0.7F, side - 4);
				d.right(below, sx + side - 2, y + 23, size, Table.GREY);
			}
		}
		int prep = data.getIntOr("prep", 0) - Math.min(20, since);
		boolean waits = data.getIntOr("prep", 0) > 0;
		d.item(waits ? "clock" : "iron_sword", mid, y + 8, 13);
		Component time = Component.literal(Style.time(waits ? prep : ClientMatch.timer >= 0 ? ClientMatch.timer : ClientMatch.running));
		d.centered(time, mid, y + 18, 0.95F, waits ? Table.GOLD : Table.TEXT);
		if (waits) {
			d.round(mid - 62, y + 35, 124, 12, 2, 0xF00C1720);
			d.fittedCentered(t("prep"), mid, y + 38, 0.75F, 118, Table.GOLD);
		}
		int pace = data.getIntOr("pace", 3);
		if (pace != 3) pace(d, mid, y + (waits ? 50 : 37), pace);
	}

	static void pace(Draw d, float mid, float y, int pace) {
		d.round(mid - 26, y, 52, 12, 2, 0xF00C1720);
		d.fittedCentered(t("pace." + pace), mid, y + 3, 0.75F, 48, pace == 0 ? Table.RED : Table.GREEN);
	}

	private static void feed(Draw d) {
		List<CompoundTag> all = list(data, "feed");
		// Below the score there is room for whole sentences.
		float y = 46;
		for (int i = all.size() - 1; i >= 0; i--) {
			CompoundTag f = all.get(i);
			int n = f.getIntOr("n", 0), age = 161;
			for (int[] x : fresh) if (x[0] == n) age = x[1];
			if (age > 160) continue;
			float in = Style.easeOut(age / 6F), alpha = Math.min(1, (160 - age) / 20F);
			Component text = read(f, "text");
			float size = 0.75F, w = Math.min(d.font.width(text) * size + 20, d.width() * 0.46F);
			float x = 5 - (1 - in) * 40;
			d.round(x, y, w, 13, 2, Style.alpha(0xE6172631, alpha));
			if (alpha > 0.5F) d.item(f.getStringOr("icon", "book"), x + 8, y + 6.5F, 10);
			d.fitted(text, x + 16, y + 3.5F, size, w - 19, Style.alpha(Table.TEXT, Math.max(0.05F, alpha)));
			y += 14.5F * in;
		}
	}

	/** Whom somebody follows at the moment, with everything worth knowing. */
	private static void follows(Draw d) {
		int id = data.getIntOr("star", -1);
		if (id < 0) return;
		CompoundTag s = data.getCompoundOrEmpty("followed");
		if (s.isEmpty()) return;
		float w = 138, x = 5, y = d.height() - 102;
		int color = team(s.getIntOr("team", 0));
		Table.plate(d, x, y, w, 48, color);
		face(d, s.getStringOr("face", ""), x + 6, y + 6, 20, -1);
		d.fitted(read(s, "name"), x + 31, y + 6, 0.85F, w - 36, Table.TEXT);
		d.fitted(state(s.getStringOr("state", "wait")), x + 31, y + 16, 0.75F, w - 36, color);
		d.bar(x + 6, y + 30, w - 42, 4, s.getFloatOr("hp", 0), color);
		d.right(Component.literal(Math.round(s.getFloatOr("hp", 0) * 100) + " %"), x + w - 5, y + 28.5F, 0.8F, Table.TEXT);
		boolean inside = data.getBooleanOr("inside", false);
		d.fitted(inside ? t("leave", Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage()) : t("kills", s.getIntOr("kills", 0)), x + 6, y + 37, 0.7F, w - 12, Table.GREY);
	}

	private static void hotbar(Draw d) {
		float size = 22, x = d.width() / 2F - 4.5F * size, y = d.height() - 25;
		boolean may = ClientMatch.host || ClientMatch.settings.on("sh_meddle");
		Table.plate(d, x - 3, y - 3, 9 * size + 6, 27, 0);
		for (int i = 0; i < 9; i++) {
			boolean on = i == slot;
			float left = x + i * size, up = on ? 3 : 0, pop = on ? Math.max(0, 1 - used / 6F) * 4 : 0;
			if (on) d.round(left - 0.5F, y - up - 1.5F, size + 1, 24, 3, Style.alpha(Table.GREEN, 0.3F));
			d.round(left + 1, y - up, size - 2, 21, 2, on ? Table.HOT : Table.HOLE);
			if (on) d.rect(left + 3, y - up + 19, size - 6, 2, Table.GREEN);
			d.item(icon(i), left + size / 2, y + 10.5F - up, 15 + (on ? 2 : 0) - pop);
			if (!may && i != 0) d.rect(left + 1, y - up, size - 2, 21, 0xA00B141B);
			d.shadowed(Component.literal(Integer.toString(i + 1)), left + 3, y + 1 - up, 0.6F, on ? Table.GOLD : Table.GREY);
		}
		Tool tool = TOOLS.get(slot);
		float mid = d.width() / 2F;
		Component name = chosen[slot].isEmpty() || tool.id.equals("time") ? t("tool." + tool.id) : t("tool_with", t("tool." + tool.id), label(slot, chosen[slot]));
		if (shown < 600 || switched < 100) d.centeredShadowed(name, mid, y - 26, 1, Table.GOLD);
		if (shown < 600 || switched < 100) d.centeredShadowed(may || slot == 0 ? t("tool." + tool.id + ".how") : Component.translatable("lockout.error.host_only"), mid, y - 14, 0.75F, Table.TEXT);
	}

	// ------------------------------------------------------------------ in the world

	/** Hearts over heads, as in any decent strategy game. */
	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		if (!on() || !ClientMatch.state.isPlaying()) return;
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) return;
		if (ClientMatch.is("warlord")) WarView.render(pose, out, camera);
		float part = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		List<Mannequin> near = new ArrayList<>();
		for (Entity e : client.level.entitiesForRendering()) if (e instanceof Mannequin m && m.isAlive() && m != client.getCameraEntity() && m.position().distanceToSqr(camera) < 48 * 48) near.add(m);
		if (near.size() > 80) {
			near.sort(Comparator.comparingDouble(m -> m.position().distanceToSqr(camera)));
			near = near.subList(0, 80);
		}
		var turn = client.gameRenderer.mainCamera().rotation();
		var r = turn.transform(new org.joml.Vector3f(1, 0, 0));
		var u = turn.transform(new org.joml.Vector3f(0, 1, 0));
		var b = turn.transform(new org.joml.Vector3f(0, 0, 1));
		Vec3 right = new Vec3(r.x, r.y, r.z), up = new Vec3(u.x, u.y, u.z), back = new Vec3(b.x, b.y, b.z).scale(0.01);
		for (Mannequin m : near) {
			double far = m.position().distanceTo(camera);
			float hp = Math.clamp(m.getHealth() / m.getMaxHealth(), 0, 1);
			Vec3 at = m.getPosition(part).add(0, m.getBbHeight() + (m.isCustomNameVisible() ? 0.62 : 0.32), 0);
			int color = m.getTeam() == null ? Style.GOOD : 0xFF000000 | m.getTeamColor();
			double wide = 0.42, high = 0.045;
			if (far > 20) high *= far / 20;
			bar(pose, out, camera, at, right, up, -wide - 0.02, wide + 0.02, high + 0.02, 0xE00B0C0F);
			bar(pose, out, camera, at.add(back), right, up, -wide, -wide + 2 * wide * hp, high, hp < 0.3F ? 0xFFFFD040 : color);
			if (far < 16) World3D.label(pose, out, camera, at.add(right.scale(0.62)).add(up.scale(0.06)), Component.literal(Math.round(hp * 100) + "%"), 0.012F, 0xFFFFFFFF);
		}
	}

	static void bar(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 right, Vec3 up, double from, double to, double high, int color) {
		Vec3 a = at.add(right.scale(from)).add(up.scale(high)), b = at.add(right.scale(to)).add(up.scale(high));
		Vec3 c = at.add(right.scale(to)).subtract(up.scale(high)), d = at.add(right.scale(from)).subtract(up.scale(high));
		World3D.quad(pose, out, camera, a, d, c, b, color, color);
	}
}
