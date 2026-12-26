package dev.lockout.client.mole;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventKeys;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.mole.MoleMode;
import dev.lockout.mole.Town;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything flat on the screen during the night shift: the work of everybody as a cart on its rails, the own list, and what the keys do. */
public final class MoleHud {
	private static float cart = -1, glow, warned;
	private static final Map<Integer, Float> TALKING = new HashMap<>();
	private static String done = "";
	private static float doneAt = -100, soulAt = -100, shieldAt = -100;
	private static String room = "";
	private static float roomAt = -100;
	private static int target = -1, corpse = -1;
	private static boolean hole, bell;

	private MoleHud() {
	}

	static void clear() {
		cart = -1;
		TALKING.clear();
		doneAt = soulAt = shieldAt = roomAt = -100;
		room = "";
		target = corpse = -1;
	}

	private static Component t(String key, Object... args) {
		return Component.translatable("lockout.mole." + key, args);
	}

	static void accept(String what, CompoundTag tag) {
		float now = MoleView.now();
		switch (what) {
			case "quest" -> {
				boolean all = tag.getBooleanOr("done", false);
				if (!all && !tag.getBooleanOr("step", false)) {
					UiSounds.play(Sounds.MOLE_PRESS, 1.6F, 0.25F);
					return;
				}
				UiSounds.play(all ? Sounds.MOLE_QUEST : Sounds.MOLE_STEP, 1, 0.9F);
				if (!all) return;
				done = tag.getStringOr("id", "");
				doneAt = now;
			}
			case "say" -> TALKING.put(tag.getIntOr("who", -1), now + 45);
			case "soul" -> {
				soulAt = now;
				UiSounds.play(Sounds.MOLE_SOUL, 1, 1);
			}
			case "shielded" -> {
				shieldAt = now;
				UiSounds.play(Sounds.MOLE_ALARM, 1.2F, 0.6F);
			}
			case "special" -> UiSounds.play(Sounds.MOLE_PRESS, 0.7F, 1);
			case "sabotage" -> {
				UiSounds.play(Sounds.MOLE_ALARM, 1, 0.9F);
				warned = now;
			}
			case "solved" -> UiSounds.play(Sounds.MOLE_FIXED, 1, 0.9F);
			default -> {
			}
		}
	}

	/** 1 while somebody has just said something, then fading. */
	static float talking(int index) {
		return Math.clamp((TALKING.getOrDefault(index, -100F) - MoleView.now()) / 12F, 0, 1);
	}

	// ------------------------------------------------------------------ what the crosshair could do

	private static double reach() {
		return switch (ClientMatch.settings.get("mo_reach")) {
			case "short" -> 2.4;
			case "long" -> 4.6;
			default -> 3.4;
		};
	}

	/** Whoever is close and rather in front than behind. */
	private static int nearest(boolean moles) {
		LocalPlayer me = Minecraft.getInstance().player;
		Vec3 look = me.getViewVector(1).multiply(1, 0, 1).normalize();
		int best = -1;
		double least = Double.MAX_VALUE;
		for (MoleView.Person p : MoleView.people()) {
			if (p.index() == MoleView.data().getIntOr("me", -1) || !p.alive() || p.hidden() || !moles && p.told() && p.mole()) continue;
			Entity e = Minecraft.getInstance().level.getEntity(p.entity());
			if (e == null || MoleView.hides(e)) continue;
			Vec3 way = e.position().subtract(me.position());
			double far = way.length();
			if (far > reach() || !me.hasLineOfSight(e)) continue;
			double angle = way.multiply(1, 0, 1).normalize().dot(look);
			if (angle < 0.2 && far > 1.2) continue;
			double cost = far - angle;
			if (cost < least) {
				least = cost;
				best = p.index();
			}
		}
		return best;
	}

	static void tick() {
		if (!MoleView.active()) return;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer me = client.player;
		float bar = MoleView.data().getFloatOr("bar", -1);
		if (cart < 0 || bar < 0) cart = bar;
		float before = cart;
		cart = Math.abs(bar - cart) < 0.0005F ? bar : cart + (bar - cart) * 0.045F;
		glow = Math.clamp(glow + (cart - before > 0.0004F ? 0.12F : -0.04F), 0, 1);
		String now = Town.room(me.position()).id();
		if (!now.equals(room)) {
			room = now;
			roomAt = MoleView.now();
		}
		target = corpse = -1;
		hole = bell = false;
		if (!MoleView.playing() || !MoleView.alive() || MoleScenes.busy()) return;
		CompoundTag data = MoleView.data();
		boolean mole = MoleView.mole(), below = data.contains("hole");
		if (!below && (mole || !job().isEmpty() && !data.getBooleanOr("spent", false))) target = nearest(!mole);
		Vec3 here = Town.local(me.position());
		double least = 4.8;
		for (CompoundTag b : Tags.compounds(data, "bodies")) {
			double far = Tags.vec(b, "at").distanceTo(here);
			if (far > least) continue;
			least = far;
			corpse = b.getIntOr("who", -1);
		}
		if (mole && ClientMatch.settings.on("mo_burrow")) for (int[][] net : Town.HOLES) for (int[] h : net) hole |= here.distanceTo(new Vec3(h[0], h[1], h[2])) < 2.3;
		bell = here.distanceTo(new Vec3(Town.BELL[0], 0, Town.BELL[2])) < 3.4 && data.getIntOr("bells", 0) > 0;
		// The last minute, a mole that is ready, or gas in the lungs: the heart beats louder.
		boolean pressed = data.contains("finale") || List.of("boiler", "gas").contains(MoleView.sabotage().getStringOr("id", ""));
		if (pressed && client.level.getGameTime() % 22 == 0) UiSounds.play(Sounds.MOLE_HEART, 1, 0.5F);
	}

	private static String job() {
		MoleView.Person me = MoleView.me();
		return me == null ? "" : me.job();
	}

	// ------------------------------------------------------------------ keys

	static void keys(Minecraft client) {
		CompoundTag data = MoleView.data();
		boolean can = MoleView.playing() && MoleView.alive() && !MoleScenes.busy(), mole = MoleView.mole(), below = data.contains("hole");
		while (Keys.BOARD.consumeClick()) if (!MoleView.cinema() && !MoleView.phase().equals("intro") && !MoleView.phase().equals("over")) Tablet.show(null);
		while (Keys.ABILITY_1.consumeClick()) {
			if (!can) continue;
			if (corpse >= 0 && (target < 0 || !mole)) ClientMatch.send("mo_report", 0);
			else if (mole && target >= 0) ClientMatch.send("mo_kill", target);
		}
		while (Keys.ABILITY_2.consumeClick()) if (can && mole && (hole || below)) ClientMatch.send("mo_burrow", 0);
		while (Keys.ABILITY_3.consumeClick()) if (can) ClientMatch.send("mo_special", target);
		if (can && below) {
			while (client.options.keyRight.consumeClick() || client.options.keyUp.consumeClick()) ClientMatch.send("mo_burrow", 1);
			while (client.options.keyLeft.consumeClick() || client.options.keyDown.consumeClick()) ClientMatch.send("mo_burrow", -1);
		}
		// A body lies only on this screen, so the click has to be taken here.
		if (can && corpse >= 0 && MoleScenes.aims(corpse)) while (client.options.keyUse.consumeClick()) ClientMatch.send("mo_report", 0);
	}

	private static float wait(String key, int whole) {
		return Math.clamp((MoleView.data().getIntOr(key, 0) - MoleView.now()) / Math.max(1, whole), 0, 1);
	}

	private static Component seconds(String key) {
		int left = (int) (MoleView.data().getIntOr(key, 0) - MoleView.now());
		return left <= 0 ? null : Component.literal((left + 19) / 20 + " s");
	}

	private static void controls(Draw d) {
		List<EventKeys.Tile> tiles = new ArrayList<>();
		List<EventKeys.Line> lines = new ArrayList<>();
		CompoundTag data = MoleView.data();
		var o = Minecraft.getInstance().options;
		boolean play = MoleView.playing(), alive = MoleView.alive(), mole = MoleView.mole(), below = data.contains("hole");
		lines.add(new EventKeys.Line(EventKeys.name(Keys.BOARD), t(MoleView.phase().equals("meeting") && alive ? "key.vote" : "key.tablet")));
		if (play && alive && below) {
			lines.add(new EventKeys.Line(EventKeys.name(o.keyLeft).copy().append(" ").append(EventKeys.name(o.keyRight)), t("key.hole")));
			lines.add(new EventKeys.Line(EventKeys.name(Keys.ABILITY_2), t("key.out")));
		} else if (play && alive) {
			MoleView.Person near = MoleView.masked() ? null : MoleView.person(target);
			if (mole) {
				tiles.add(new EventKeys.Tile("iron_pickaxe", EventKeys.name(Keys.ABILITY_1), t("key.kill"), wait("killAt", ClientMatch.settings.getInt("mo_kill") * 20), target >= 0, near != null && wait("killAt", 1) <= 0 ? near.title() : seconds("killAt")));
				String special = data.getStringOr("special", "disguise");
				boolean fits = !special.equals("bury") || corpse >= 0;
				if (ClientMatch.settings.on("mo_special")) tiles.add(new EventKeys.Tile(Tablet.SPECIALS.getOrDefault(special, "bundle"), EventKeys.name(Keys.ABILITY_3), t("special." + special), wait("specialAt", 800), fits, seconds("specialAt")));
				if (hole) lines.add(new EventKeys.Line(EventKeys.name(Keys.ABILITY_2), t("key.in")));
			} else if (!job().isEmpty()) {
				boolean spent = data.getBooleanOr("spent", false);
				tiles.add(new EventKeys.Tile(job().equals("guard") ? "crossbow" : "totem_of_undying", EventKeys.name(Keys.ABILITY_3), t("key." + job()), 0, !spent && target >= 0, spent ? t("key.spent") : near == null ? null : near.title()));
			}
			if (corpse >= 0) lines.add(new EventKeys.Line(EventKeys.name(mole && target >= 0 ? o.keyUse : Keys.ABILITY_1), t("key.report")));
			if (bell) lines.add(new EventKeys.Line(EventKeys.name(o.keyUse), t("key.bell")));
		} else if (MoleView.phase().equals("meeting") && alive) lines.add(new EventKeys.Line(EventKeys.name(o.keyChat), t("key.talk")));
		EventKeys.column(d, tiles, lines);
	}

	// ------------------------------------------------------------------ drawing

	public static void draw(GuiGraphicsExtractor g) {
		Draw d = new Draw(g);
		if (MoleView.gathering()) {
			SkyLobby.hud(d);
			return;
		}
		if (!MoleView.active() || MoleView.filmed()) return;
		String phase = MoleView.phase();
		if (!phase.equals("intro") && !phase.equals("over") && !MoleView.cinema()) {
			gas(d);
			if (!Tablet.up()) {
				float top = track(d);
				if (phase.equals("play")) list(d, top);
				clock(d);
			}
			if (phase.equals("play")) {
				place(d);
				pointers(d);
				finished(d);
				ghost(d);
				if (MoleView.data().contains("hole")) burrow(d);
				edges(d);
			}
			if (!Tablet.open()) controls(d);
		}
		MoleScenes.overlay(d);
	}

	/** A cart full of ore on its way to the smelter. @return where it ends */
	private static float track(Draw d) {
		float x = 10, y = 9, w = Math.min(130, d.width() * 0.22F);
		if (cart < 0) return 6;
		float now = MoleView.now();
		d.rect(x - 5, y - 5, w + 27, 21, Style.PANEL);
		d.rect(x - 5, y - 5, w + 27, 1, Style.mix(0xFF8A5A3A, Style.GOLD, glow));
		// Sleepers, then two rails, bright where the cart has already been.
		for (float i = 0; i < w; i += 6) d.rect(x + i, y + 7, 3, 5, 0xFF5A3D25);
		d.rect(x, y + 8, w, 1, 0xFF6F7480);
		d.rect(x, y + 10, w, 1, 0xFF565A64);
		float at = x + 6 + (w - 12) * Math.clamp(cart, 0, 1);
		d.rect(x, y + 8, at - x, 1, Style.GOLD);
		d.rect(x, y + 10, at - x, 1, 0xFFC98A22);
		d.item("blast_furnace", x + w + 10, y + 5, 14);
		float hop = MoleView.calm() ? 0 : glow * Math.abs(Mth.sin(now * 1.1F)) * 1.4F;
		// Heap of ore that grows with the work.
		int heap = Math.round(cart * 5);
		for (int i = 0; i < heap; i++) d.rect(at - 4 + i % 3 * 3 - i / 3, y - 2 - i / 3 * 2 - hop, 2, 2, i % 2 == 0 ? 0xFFE8A33A : 0xFFD9C3A0);
		d.item("minecart", at, y + 3 - hop, 15);
		if (glow > 0 && !MoleView.calm()) for (int i = 0; i < 4; i++) {
			float s = (now * 0.35F + i * 0.25F) % 1;
			d.rect(at - 6 - 9 * s, y + 9 - 5 * s * (1 - s) * 4, 1, 1, Style.alpha(Style.GOLD, glow * (1 - s)));
		}
		return y + 20;
	}

	private static void list(Draw d, float y) {
		List<CompoundTag> quests = MoleView.quests();
		boolean mole = MoleView.mole();
		MoleView.Person me = MoleView.me();
		float w = Math.min(172, d.width() * 0.33F);
		if (me == null) return;
		Component head = !me.alive() ? t("list.ghost") : mole ? t("list.mole") : me.job().isEmpty() ? t("list.crew") : t("job." + me.job());
		d.shadowed(head, 6, y, 0.8F, mole ? MoleView.PINK : !me.alive() ? 0xFFA8D8E8 : me.job().isEmpty() ? Style.GOLD : MoleView.CREW);
		y += 10;
		if (jammed()) {
			for (int i = 0; i < 3; i++) for (int k = 0; k < 12; k++) if (Mth.sin(MoleView.now() * 1.7F + i * 41 + k * 17) > -0.2F) d.rect(18 + k * 7, y + 2 + i * 9, 5, 2, 0x809B9EA8);
			d.shadowed(t("no_signal"), 6, y + 29, 0.75F, Style.BAD);
			return;
		}
		Vec3 here = Minecraft.getInstance().player.position();
		int left = 6;
		for (CompoundTag q : quests) {
			boolean ready = q.getBooleanOr("done", false);
			if (ready || left-- <= 0) continue;
			String item = q.getStringOr("item", "stone");
			boolean close = Tablet.places(q).stream().anyMatch(a -> Town.vec(a).distanceToSqr(here) < 100);
			Component text = Tablet.step(q);
			float size = d.fit(text, 0.75F, w - 14);
			d.item(item, 11, y + 4, 9);
			d.shadowed(text, 18, y + 1, size, mole ? Style.MUTED : close ? Style.GOLD : Style.WARM);
			int goal = q.getIntOr("goal", 1), progress = q.getIntOr("progress", 0);
			if (goal > 1 && !q.contains("ready")) {
				float bw = 40;
				d.rect(18, y + 8, bw, 1, 0x80101114);
				d.rect(18, y + 8, bw * progress / goal, 1, mole ? Style.MUTED : Style.GOLD);
			}
			y += goal > 1 ? 12 : 10.5F;
		}
		long ready = quests.stream().filter(q -> q.getBooleanOr("done", false)).count();
		if (ready > 0) d.shadowed(t("list.done", ready, quests.size()), 6, y + 1, 0.7F, Style.GOOD);
	}

	/** The radio is off, so nobody knows any more what they should do. */
	static boolean jammed() {
		return !MoleView.mole() && MoleView.alive() && MoleView.sabotage().getStringOr("id", "").equals("radio");
	}

	/** Time left, what is broken, and the last way out, in the middle at the top. */
	private static void clock(Draw d) {
		float x = d.width() / 2F, y = 6, now = MoleView.now();
		CompoundTag sab = MoleView.sabotage(), finale = MoleView.data().getCompoundOrEmpty("finale"), meeting = MoleView.meeting();
		if (!meeting.isEmpty()) {
			String phase = meeting.getStringOr("phase", "");
			if (!phase.equals("talk") && !phase.equals("vote") || Tablet.up()) return;
			int left = (int) (meeting.getIntOr("until", 0) - now);
			sign(d, x, y, t(phase.equals("talk") ? "meeting.talk" : "meeting.vote"), Style.time(left), left < 200 ? Style.BAD : Style.GOLD);
			return;
		}
		if (!finale.isEmpty()) {
			int lift = finale.getIntOr("lift", 0);
			boolean there = now >= lift, mole = MoleView.mole();
			sign(d, x, y, t(!there ? "finale.wait" : mole ? "finale.mole" : "finale.go"), Style.time((int) ((there ? finale.getIntOr("until", 0) : lift) - now)), there ? Style.GOOD : Style.BAD);
			return;
		}
		String broken = sab.getStringOr("id", "");
		if (!broken.isEmpty()) {
			int until = sab.getIntOr("until", -1);
			boolean critical = broken.equals("boiler") || broken.equals("gas");
			float pulse = 0.6F + 0.4F * Mth.sin(now * 0.35F);
			sign(d, x, y, t("sab." + broken + ".help"), critical || broken.equals("masks") ? Style.time((int) (until - now)) : null, critical ? Style.mix(0xFF8A2A22, Style.BAD, pulse) : Style.GOLD);
			return;
		}
		if (ClientMatch.timer > 0 && ClientMatch.timer < 20 * 120 && MoleView.playing()) sign(d, x, y, t("dawn"), Style.time(ClientMatch.timer), Style.GOLD);
	}

	private static void sign(Draw d, float x, float y, Component text, String time, int color) {
		float tw = d.font.width(text) * 0.85F, nw = time == null ? 0 : d.font.width(time) * 1.3F + 8, w = Math.min(d.width() - 2 * (Math.min(130, d.width() * 0.22F) + 40), tw + nw + 14);
		d.rect(x - w / 2, y, w, 16, Style.PANEL);
		d.rect(x - w / 2, y, w, 1, color);
		d.fitted(text, x - w / 2 + 6, y + 4.8F, 0.85F, w - nw - 12, Style.WARM);
		if (time != null) d.right(Component.literal(time), x + w / 2 - 5, y + 3.6F, 1.3F, color);
	}

	private static void place(Draw d) {
		float age = MoleView.now() - roomAt;
		if (age > 60 || age < 0 || Tablet.up() || room.isEmpty()) return;
		float a = Math.min(Math.min(1, age / 8), (60 - age) / 14);
		Component name = t("room." + room);
		float y = d.height() * 0.24F;
		d.centeredShadowed(name, d.width() / 2F, y, 1.3F, Style.alpha(Style.WARM, a));
		float w = d.font.width(name) * 0.65F * Style.easeOut(age / 14);
		d.rect(d.width() / 2F - w, y + 13, 2 * w, 1, Style.alpha(0xFFC98A5A, a));
	}

	/** Small arrows at the edge of the picture: broken things in red, the next piece of work in gold. */
	private static void pointers(Draw d) {
		if (Tablet.up()) return;
		CompoundTag sab = MoleView.sabotage();
		for (int[] at : Tablet.places(sab)) point(d, Town.vec(at).add(0, 1, 0), Tablet.SABOTAGE.getOrDefault(sab.getStringOr("id", ""), "barrier"), Style.BAD);
		if (MoleView.data().contains("finale") && !MoleView.mole()) point(d, Town.vec(Town.CAGE).add(0, 1.5, 0), "chain_command_block", Style.GOOD);
		if (!sab.getStringOr("id", "").isEmpty() || MoleView.mole() || !MoleView.alive()) return;
		Vec3 me = Minecraft.getInstance().player.position();
		CompoundTag best = null;
		int[] where = null;
		double least = Double.MAX_VALUE;
		for (CompoundTag q : MoleView.quests()) {
			if (q.getBooleanOr("done", false) || q.contains("ready")) continue;
			for (int[] at : Tablet.places(q)) {
				double far = Town.vec(at).distanceToSqr(me) * (at[1] < -6 == Town.local(me).y < -6 ? 1 : 4);
				if (far >= least) continue;
				least = far;
				best = q;
				where = at;
			}
		}
		if (best != null && least > 30) point(d, Town.vec(where).add(0, 1.2, 0), best.getStringOr("item", "stone"), Style.GOLD);
	}

	private static void point(Draw d, Vec3 at, String item, int color) {
		var camera = Minecraft.getInstance().gameRenderer.mainCamera();
		Vec3 way = at.subtract(camera.position());
		var eye = new org.joml.Vector3f((float) way.x, (float) way.y, (float) way.z).rotate(new org.joml.Quaternionf(camera.rotation()).conjugate());
		float tan = (float) Math.tan(Math.toRadians(camera.getFov() / 2)), aspect = d.width() / (float) d.height();
		float depth = -eye.z, sx = eye.x / (Math.max(0.05F, Math.abs(depth)) * tan * aspect), sy = -eye.y / (Math.max(0.05F, Math.abs(depth)) * tan);
		if (depth < 0) {
			sx = sx < 0 ? -2 : 2;
			sy = 0.2F;
		}
		float limit = 0.86F, px = Math.clamp(sx, -limit, limit), py = Math.clamp(sy, -0.62F, 0.5F);
		boolean edge = px != sx || py != sy;
		float x = d.width() / 2F * (1 + px), y = d.height() / 2F * (1 + py);
		int far = (int) way.length();
		d.at(x, y, 1, () -> {
			d.rect(-7, -7, 14, 14, 0xC0191B20);
			d.frame(-7, -7, 14, 14, color);
			d.item(item, 0, 0, 10);
		});
		if (edge && Math.abs(sx) > limit) for (int i = 0; i < 4; i++) d.rect(x + (sx > 0 ? 9 + i : -10 - i), y - 3 + i, 1, 7 - 2 * i, color);
		d.centeredShadowed(Component.literal(far + " m"), x, y + 9, 0.6F, Style.alpha(Style.WARM, 0.9F));
	}

	/** The end of a piece of work is worth a small ceremony. */
	private static void finished(Draw d) {
		float age = MoleView.now() - doneAt;
		if (age < 0 || age > 56) return;
		float in = MoleView.calm() ? 1 : Style.easeBack(age / 9), out = Style.easeInOut((age - 44) / 12);
		float x = d.width() / 2F, y = d.height() * 0.3F - 14 * out;
		Component name = t("quest." + done);
		float w = Math.max(110, d.font.width(name) + 46) * in;
		d.rect(x - w / 2, y, w, 26, Style.alpha(Style.PANEL, 1 - out));
		d.rect(x - w / 2, y, w, 1.5F, Style.alpha(Style.GOOD, 1 - out));
		if (in < 0.7F || out > 0.9F) return;
		// A cart fetches it.
		float roll = Style.easeInOut((age - 6) / 26);
		d.item("minecart", x - w / 2 + 14 + (w - 28) * roll, y + 13, 14);
		if (roll < 0.98F) d.rect(x - w / 2 + 8, y + 21, (w - 16) * roll, 1, Style.GOLD);
		d.centered(t("quest_done"), x, y + 5, 0.65F, Style.alpha(Style.GOOD, 1 - out));
		d.centered(name, x, y + 13, 0.95F, Style.alpha(Style.WARM, 1 - out));
	}

	private static void ghost(Draw d) {
		if (MoleView.me() == null || MoleView.alive()) return;
		float x = d.width() / 2F, age = MoleView.now() - soulAt;
		int souls = MoleView.data().getListOrEmpty("souls").size();
		Component text = t(souls > 0 ? "ghost.souls" : MoleView.mole() ? "ghost.mole" : "ghost.done");
		d.centeredShadowed(text, x, d.height() - 62, 0.8F, 0xFFA8D8E8);
		if (age >= 0 && age < 24) d.centeredShadowed(t("ghost.found"), x, d.height() / 2F - 24 - age * 0.6F, 1.1F, Style.alpha(0xFF9CF0FF, 1 - age / 24));
	}

	private static void burrow(Draw d) {
		int[] h = Tags.ints(MoleView.data(), "hole");
		if (h.length < 2) return;
		// Seen from out of the ground.
		float high = d.height() * 0.2F;
		for (int i = 0; i < 26; i++) {
			float w = d.width() / 26F, k = (i * 37 % 11) / 11F;
			d.rect(i * w, 0, w + 1, high * (0.55F + 0.45F * k), 0xF02A1C12);
			d.rect(i * w, d.height() - high * (0.5F + 0.5F * (1 - k)), w + 1, high, 0xF0231710);
		}
		int count = Town.HOLES[h[0]].length;
		float x = d.width() / 2F - (count - 1) * 34, y = d.height() * 0.72F;
		for (int i = 0; i < count; i++) {
			int[] at = Town.HOLES[h[0]][i];
			boolean on = i == h[1];
			float cx = x + i * 68;
			if (i > 0) d.rect(cx - 56, y - 1, 44, 2, 0xFF6B4A30);
			d.rect(cx - 9, y - 9, 18, 18, on ? 0xFF43223A : Style.PANEL);
			d.frame(cx - 9, y - 9, 18, 18, on ? MoleView.PINK : Style.LINE);
			d.item(at[1] < -6 ? "iron_pickaxe" : "oak_sapling", cx, y, 13);
			d.fittedCentered(t("room." + Town.room(Town.vec(at)).id()), cx, y + 12, 0.6F, 62, on ? MoleView.PINK : Style.WARM);
		}
	}

	private static void gas(Draw d) {
		if (!MoleView.sabotage().getStringOr("id", "").equals("gas") || Town.local(Minecraft.getInstance().player.position()).y > -6) return;
		float a = 0.16F + 0.06F * Mth.sin(MoleView.now() * 0.12F);
		d.rect(0, 0, d.width(), d.height(), Style.alpha(0xFF7DBE3C, a));
	}

	/** Red light at the edges while something critical is on, gold after a saved life. */
	private static void edges(Draw d) {
		String broken = MoleView.sabotage().getStringOr("id", "");
		boolean critical = broken.equals("boiler") || broken.equals("gas") || MoleView.data().contains("finale");
		float now = MoleView.now(), saved = 1 - (now - shieldAt) / 40;
		float a = critical ? 0.18F + 0.16F * Mth.sin(now * 0.29F) : 0;
		int color = Style.BAD;
		if (saved > 0 && saved <= 1) {
			a = saved * 0.6F;
			color = Style.GOLD;
			d.centeredShadowed(t("shielded"), d.width() / 2F, d.height() * 0.4F, 1.4F, Style.alpha(Style.GOLD, saved));
		}
		vignette(d, color, a);
	}

	static void vignette(Draw d, int color, float a) {
		if (a <= 0.01F) return;
		int h = Math.round(d.height() * 0.22F), w = d.width();
		d.g.fillGradient(0, 0, w, h, Style.alpha(color, a), Style.alpha(color, 0));
		d.g.fillGradient(0, d.height() - h, w, d.height(), Style.alpha(color, 0), Style.alpha(color, a));
	}

	static void head(Draw d, int index, float x, float y, int size) {
		PlayerFaceExtractor.extractRenderState(d.g, MoleView.skin(index), Math.round(x - size / 2F), Math.round(y - size / 2F), size);
	}

	/** Hearts and hunger mean nothing here, and the airship needs no hotbar. */
	public static boolean plain() {
		return MoleView.here() && ClientMatch.is("mole") && ClientMatch.state != GameState.LOBBY;
	}

	/** Nothing to aim at. */
	public static boolean crossless() {
		return MoleView.cinema() || Tablet.up();
	}

	public static boolean bare() {
		return plain() && (MoleView.cinema() || Tablet.up() || !MoleView.active() || MoleView.phase().equals("over") || MoleView.phase().equals("intro") || MoleView.phase().equals("meeting"));
	}
}
