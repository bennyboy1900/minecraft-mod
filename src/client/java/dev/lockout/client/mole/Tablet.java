package dev.lockout.client.mole;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.TempoView;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Settings;
import dev.lockout.mole.Town;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The foreman's slate: a heavy thing out of slate and copper that is really held in both hands. The map, the own work, the
 * controls of the moles and the ballot are pages on it, and the mouse points at them.
 */
public final class Tablet {
	private static final float W = 264, H = 166, SCALE = 236, LEFT = 30, RIGHT = W - 7;
	private static final Panel SCREEN = new Panel(Vec3.ZERO, 0, W, H, SCALE, 0.0012F);
	static final Map<String, String> SABOTAGE = Map.of("lights", "redstone_lamp", "boiler", "blast_furnace", "gas", "slime_ball", "radio", "note_block", "rocks", "cobbled_deepslate", "masks", "carved_pumpkin");
	static final Map<String, String> SPECIALS = Map.of("disguise", "leather_helmet", "bury", "iron_shovel", "smoke", "campfire", "shadow", "ender_eye");
	private static final List<String> SPECIAL_ORDER = List.of("disguise", "bury", "smoke", "shadow"), STYLES = List.of("random", "pickaxe", "ground", "dynamite", "cart");
	private static final Map<String, String> STYLE_ICONS = Map.of("random", "bundle", "pickaxe", "iron_pickaxe", "ground", "iron_shovel", "dynamite", "tnt", "cart", "tnt_minecart");

	private static String page = "map";
	/** Whether the map shows the mine, or null to follow the player. */
	private static Boolean deep;
	private static boolean open;
	/** 0 in the pocket, 1 in front of the eyes. */
	private static float raised, shown;
	private static long last, opened, turned;
	private static int choice = -2;
	private static int stamped = -100;
	private static boolean asked;

	private Tablet() {
	}

	static void clear() {
		open = false;
		raised = 0;
		choice = -2;
		asked = false;
		if (Minecraft.getInstance().gui.screen() instanceof TabletScreen s) s.onClose();
	}

	static boolean open() {
		return open;
	}

	/** It covers the picture at the moment. */
	static boolean up() {
		return raised > 0.02F;
	}

	static void show(String to) {
		if (to != null) turn(to);
		if (open) return;
		// During a meeting the ballot is what everybody wants.
		if (to == null && MoleView.phase().equals("meeting")) turn("vote");
		open = true;
		opened = Util.getMillis();
		if (raised < 0.02F) deep = null;
		UiSounds.play(Sounds.MOLE_TABLET, 1, 0.8F);
		Minecraft.getInstance().gui.setScreen(new TabletScreen());
	}

	/** Only the thing itself. The screen closes on its own. */
	static void hide() {
		if (!open) return;
		open = false;
		UiSounds.play(Sounds.MOLE_TABLET, 0.8F, 0.6F);
	}

	private static void turn(String to) {
		if (page.equals(to)) return;
		page = to;
		turned = Util.getMillis();
	}

	static void click() {
		if (!SCREEN.wantsClick()) return;
		SCREEN.click(1);
	}

	/** Pages that make sense at the moment. */
	private static List<String> pages() {
		List<String> list = new ArrayList<>();
		if (voting()) list.add("vote");
		list.add("map");
		list.add("tasks");
		if (MoleView.mole() && MoleView.alive()) list.add("mole");
		return list;
	}

	private static boolean voting() {
		String phase = MoleView.meeting().getStringOr("phase", "");
		return phase.equals("talk") || phase.equals("vote");
	}

	static void tick() {
		if (!MoleView.active() || MoleView.filmed()) return;
		String phase = MoleView.meeting().getStringOr("phase", "");
		if (phase.equals("vote") && !asked) {
			asked = true;
			choice = -2;
			// Whoever is writing at the moment finishes the sentence first.
			if (MoleView.alive() && Minecraft.getInstance().gui.screen() == null) show("vote");
			else turn("vote");
		}
		if (!phase.equals("vote")) asked = false;
		if (!pages().contains(page)) turn(pages().getFirst());
		boolean away = MoleView.cinema() || MoleView.phase().equals("intro") || MoleView.phase().equals("over");
		if (open && (away || !(Minecraft.getInstance().gui.screen() instanceof TabletScreen))) {
			hide();
			if (Minecraft.getInstance().gui.screen() instanceof TabletScreen s) s.onClose();
		}
	}

	// ------------------------------------------------------------------ in the hands

	/** @return true while the hands hold nothing else */
	public static boolean hold(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState body, TempoView.Arm hands) {
		long time = Util.getMillis();
		float seconds = Math.min(0.1F, (time - last) / 1000F);
		last = time;
		if (!MoleView.active() || MoleView.filmed()) {
			raised = 0;
			return false;
		}
		boolean calm = MoleView.calm();
		raised = Math.clamp(raised + seconds * (open ? 2.6F : -4), 0, 1);
		if (raised <= 0) return false;
		shown = open ? calm ? raised : Style.easeBack(raised) : Style.easeOut(raised);
		var window = Minecraft.getInstance().getWindow();
		float aspect = window.getWidth() / (float) Math.max(1, window.getHeight()), tan = (float) Math.tan(Math.toRadians(35));
		// As close as it fits, on narrow windows further away.
		float high = H / SCALE, wide = W / SCALE, far = Math.max(high * 1.36F / (2 * tan), wide * 1.24F / (2 * tan * aspect)), low = 1 - shown;
		double sway = calm ? 0 : Math.sin(time / 1100.0) * 0.004;
		var mouse = Minecraft.getInstance().mouseHandler;
		float mx = (float) (mouse.getScaledXPos(window) / Math.max(1, window.getGuiScaledWidth()) * 2 - 1), my = (float) (1 - mouse.getScaledYPos(window) / Math.max(1, window.getGuiScaledHeight()) * 2);
		if (!open) mx = my = 0;
		// The hands are turned with the camera, so the mouse has to be as well.
		var view = new org.joml.Matrix4f(pose.last().pose());
		pose.pushPose();
		pose.translate(0.05F * low, 0.015F + sway - low * 0.95F, -far - 0.12F * low);
		pose.rotate(Axis.XP.rotationDegrees(-3 - 62 * low + (calm ? 0 : my * 1.6F)));
		pose.rotate(Axis.YP.rotationDegrees(26 * low + (calm ? 0 : mx * 2.2F)));
		pose.rotate(Axis.ZP.rotationDegrees(-14 * low));
		shell(pose, out, light, wide, high, time);
		boolean slim = body.skin.model() == PlayerModelType.SLIM;
		if (!body.isInvisible) for (int side : new int[] {-1, 1}) {
			pose.pushPose();
			pose.translate(side * (wide / 2 + 0.05F), -high * 0.3F, 0.035F);
			pose.scale(0.62F, 0.62F, 0.62F);
			TempoView.arm(pose, new Vector3f(side * -0.42F, 0.86F, -0.3F), new Vector3f(side * 0.25F, 0.25F, 1), side, slim, 10, 0);
			hands.submit(pose, side < 0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
			pose.popPose();
		}
		pose.translate(0, 0, 0.022F);
		SCREEN.beginHeld(pose, out, seconds, view, open, mx * tan * aspect, my * tan);
		content(SCREEN, (time - opened) / 1000F);
		SCREEN.end();
		pose.popPose();
		return true;
	}

	/** In the trailer it floats over the roofs, as big as a barn door. */
	static void film(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		CompoundTag how = MoleView.data().getCompoundOrEmpty("slate");
		if (how.isEmpty()) {
			raised = 0;
			return;
		}
		open = true;
		float age = MoleView.since(how, "since");
		if (raised == 0) opened = Util.getMillis();
		raised = 1;
		turn(how.getStringOr("page", "map"));
		deep = how.getBooleanOr("deep", false);
		float in = Style.easeBack(age / 16F), big = how.getFloatOr("size", 3);
		Vec3 at = Town.vec(Tags.vec(how, "at").x, Tags.vec(how, "at").y, Tags.vec(how, "at").z).subtract(camera);
		pose.pushPose();
		pose.translate(at.x, at.y - (1 - in) * 2.4F + 0.05F * Mth.sin(age * 0.07F), at.z);
		pose.rotate(Axis.YP.rotationDegrees(-how.getFloatOr("yaw", 0) + (1 - in) * 150));
		pose.rotate(Axis.XP.rotationDegrees(-6 + 2 * Mth.sin(age * 0.05F)));
		pose.scale(big * in, big * in, big * in);
		shell(pose, out, 0xF000F0, W / SCALE, H / SCALE, Util.getMillis());
		pose.translate(0, 0, 0.022F);
		SCREEN.beginHeld(pose, out, seconds, pose.last().pose(), false, 0, 0);
		content(SCREEN, age / 20F);
		SCREEN.end();
		pose.popPose();
	}

	/** Slate, copper around it and a lamp that glows when something is wrong. */
	private static void shell(PoseStack pose, SubmitNodeCollector out, int light, float w, float h, long time) {
		var slate = Panel.stack("polished_deepslate");
		var copper = Panel.stack("waxed_cut_copper");
		float t = 0.045F, d = 0.05F;
		World3D.part(pose, out, slate, 0, 0, -0.012F, w + 0.02F, h + 0.02F, 0.05F, light);
		World3D.part(pose, out, copper, 0, h / 2 + t / 2, 0, w + 2 * t, t, d + 0.01F, light);
		World3D.part(pose, out, copper, 0, -h / 2 - t / 2, 0, w + 2 * t, t, d + 0.01F, light);
		World3D.part(pose, out, copper, -w / 2 - t / 2, 0, 0, t, h, d, light);
		World3D.part(pose, out, copper, w / 2 + t / 2, 0, 0, t, h, d, light);
		var iron = Panel.stack("iron_block");
		for (int x : new int[] {-1, 1}) for (int y : new int[] {-1, 1}) World3D.part(pose, out, iron, x * (w / 2 + t / 2), y * (h / 2 + t / 2), 0.004F, t * 1.25F, t * 1.25F, d + 0.018F, light);
		boolean alarm = !MoleView.sabotage().getStringOr("id", "").isEmpty() && time / 400 % 2 == 0;
		World3D.part(pose, out, Panel.stack(alarm ? "redstone_block" : "sea_lantern"), w / 2 - 0.09F, h / 2 + t + 0.012F, 0, 0.05F, 0.03F, 0.035F, 0xF000F0);
		World3D.part(pose, out, slate, -w / 2 + 0.1F, h / 2 + t + 0.05F, 0, 0.014F, 0.12F, 0.014F, light);
		World3D.part(pose, out, copper, -w / 2 + 0.1F, h / 2 + t + 0.11F, 0, 0.03F, 0.03F, 0.03F, light);
	}

	// ------------------------------------------------------------------ on the screen

	private static Component t(String key, Object... args) {
		return Component.translatable("lockout.mole." + key, args);
	}

	private static void content(Panel p, float age) {
		p.rect(0, 0, W, H, 0xFF101218, 0);
		// It needs a moment to wake up, like every old lamp.
		if (!MoleView.calm() && open && age < 0.5F) {
			float line = Style.easeOut((age - 0.2F) / 0.12F), tall = Style.easeInOut((age - 0.32F) / 0.18F);
			p.rect(W / 2 - W / 2 * line, H / 2 - Math.max(0.8F, H / 2 * tall), W * line, Math.max(1.6F, H * tall), Style.mix(0xFFFFE2A0, 0xFF1A1D26, tall), 1);
			return;
		}
		for (int y = 0; y < H; y += 4) p.rect(0, y, W, 1, 0x0AFFFFFF, 1);
		rail(p);
		float in = MoleView.calm() ? 1 : Style.easeOut((Util.getMillis() - turned) / 260F);
		p.pose().pushPose();
		p.pose().translate((1 - in) * 10, 0, 0);
		switch (page) {
			case "map" -> map(p);
			case "tasks" -> tasks(p);
			case "mole" -> mole(p);
			case "vote" -> vote(p);
			default -> {
			}
		}
		p.pose().popPose();
		if (in < 1) p.rect(LEFT - 4, 0, W - LEFT + 4, H, Style.alpha(0xFF101218, 1 - in), 14);
	}

	private static void rail(Panel p) {
		p.rect(0, 0, 25, H, 0xFF181B23, 2);
		p.rect(25, 0, 1, H, 0xFF2C303B, 2);
		int i = 0;
		for (String id : pages()) {
			boolean on = id.equals(page);
			float y = 6 + i++ * 27;
			float h = p.widget("tab_" + id, 2, y, 21, 24, d -> {
				UiSounds.click();
				turn(id);
			});
			int accent = id.equals("mole") ? MoleView.PINK : Style.GOLD;
			p.rect(2, y, 21, 24, on ? 0xFF2D2A22 : Style.mix(0xFF1F232D, Style.CARD_HOVER, h), 3);
			if (on) p.rect(0, y, 1.6F, 24, accent, 4);
			p.item(switch (id) {
				case "map" -> "filled_map";
				case "tasks" -> "writable_book";
				case "vote" -> "paper";
				default -> "netherite_shovel";
			}, 12.5F, y + 9.5F, 12 + 2 * h, 4);
			p.fittedCentered(t("tab." + id), 12.5F, y + 17.5F, 0.5F, 20, on ? accent : Style.MUTED, 5);
		}
		MoleView.Person me = MoleView.me();
		if (me == null) return;
		p.rect(5, H - 21, 15, 15, 0xFF000000 | me.color(), 3);
		face(p, me.index(), 6.5F, H - 19.5F, 12, 1, 4);
	}

	/** Head of somebody, from the front and with the hat. */
	static void face(Panel p, int index, float x, float y, float size, float light, int layer) {
		Identifier skin = MoleView.skin(index).body().texturePath();
		int color = Style.mix(0xFF000000, 0xFFFFFFFF, light);
		p.picture(skin, x, y, size, size, 0.125F, 0.125F, 0.25F, 0.25F, color, layer);
		p.picture(skin, x, y, size, size, 0.625F, 0.125F, 0.75F, 0.25F, color, layer + 1);
	}

	private static boolean below() {
		return Town.local(Minecraft.getInstance().player.position()).y < -6;
	}

	private static float pulse() {
		return MoleView.calm() ? 0.7F : 0.5F + 0.5F * Mth.sin(Util.getMillis() / 190F);
	}

	private static void level(Panel p, float x, float y, float w) {
		boolean now = deep == null ? below() : deep;
		for (int i = 0; i < 2; i++) {
			boolean mine = i == 1, on = mine == now;
			float bx = x + i * (w + 2) / 2, bw = (w - 2) / 2;
			float h = p.widget("level_" + i, bx, y, bw, 12, d -> {
				UiSounds.click();
				deep = mine;
			});
			p.rect(bx, y, bw, 12, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, h), 6);
			p.fittedCentered(t(mine ? "level.mine" : "level.town"), bx + bw / 2, y + 3, 0.7F, bw - 3, on ? Style.GOLD : Style.MUTED, 7);
		}
	}

	/** @param doors whether the rooms can be locked by a click */
	private static void plan(Panel p, TownMap.Frame f, boolean doors) {
		boolean mine = deep == null ? below() : deep, blackout = MoleView.sabotage().getStringOr("id", "").equals("lights");
		TownMap.draw(p, f, mine, blackout && !MoleView.mole() ? 0.35F : 0.85F, 3);
		p.frame(f.x() - 1, f.y() - 1, f.w() + 2, f.h() + 2, 1, 0xFF8A5A3A, 4);
		CompoundTag sab = MoleView.sabotage();
		List<String> shut = Tags.strings(sab, "doors");
		for (Town.Room room : Town.ROOMS) {
			if (room.deep() != mine || room.id().equals("tunnels") || room.id().equals("streets")) continue;
			float x = f.px((room.x0() + room.x1()) / 2.0), y = f.py((room.z0() + room.z1()) / 2.0);
			boolean closed = shut.contains(room.id());
			if (closed) p.frame(f.px(room.x0() - 0.5), f.py(room.z0() - 0.5), f.px(room.x1() + 0.5) - f.px(room.x0() - 0.5), f.py(room.z1() + 0.5) - f.py(room.z0() - 0.5), 1.2F, Style.BAD, 5);
			Component name = t("room." + room.id());
			float size = 0.5F, w = Panel.font().width(name) * size;
			float tx = Math.clamp(x, f.x() + w / 2 + 2, f.x() + f.w() - w / 2 - 2);
			if (!doors || room.doors().isEmpty()) {
				p.rect(tx - w / 2 - 1.5F, y - 3, w + 2, 6, 0xA0101218, 6);
				p.centered(name, tx, y - 2, size, doors ? Style.MUTED : Style.WARM, 7);
				continue;
			}
			boolean ready = sab.getIntOr("doorsReady", 0) <= MoleView.now() && !closed && usable();
			float h = p.widget("door_" + room.id(), tx - Math.max(w / 2 + 2, 9), y - 8, Math.max(w + 4, 18), 17, d -> {
				if (!ready) return;
				UiSounds.play(Sounds.MOLE_PRESS, 1, 0.8F);
				ClientMatch.send("mo_sab", "doors:" + room.id(), 0);
			});
			p.rect(tx - Math.max(w / 2 + 2, 9), y - 8, Math.max(w + 4, 18), 17, Style.mix(0xD0101218, 0xF04A2434, ready ? h : 0), 6);
			p.item("iron_door", tx, y - 2.5F, 9 + h, 7);
			p.centered(name, tx, y + 3.6F, size, closed ? Style.BAD : ready ? Style.WARM : Style.MUTED, 8);
		}
		if (!MoleHud.jammed()) for (CompoundTag q : MoleView.quests()) {
			if (q.getBooleanOr("done", false)) continue;
			for (int[] at : places(q)) {
				if (at[1] < -6 != mine) continue;
				float bob = MoleView.calm() ? 0 : Mth.sin(Util.getMillis() / 260F + at[0]) * 0.8F;
				pin(p, f.px(at[0]), f.py(at[2]) + bob, q.getStringOr("item", "stone"), MoleView.mole() ? 0xFF8D8F98 : Style.GOLD);
			}
		}
		if (doors) for (int[][] net : Town.HOLES) for (int[] hole : net) if (hole[1] < -6 == mine) {
			p.rect(f.px(hole[0]) - 1.6F, f.py(hole[2]) - 1.6F, 3.2F, 3.2F, 0xFF2B1A12, 8);
			p.frame(f.px(hole[0]) - 1.6F, f.py(hole[2]) - 1.6F, 3.2F, 3.2F, 0.7F, MoleView.PINK, 9);
		}
		for (int[] at : places(sab)) {
			if (at[1] < -6 != mine) continue;
			float s = 3 + 3 * pulse();
			p.frame(f.px(at[0]) - s, f.py(at[2]) - s, 2 * s, 2 * s, 1, Style.alpha(Style.BAD, 1.2F - 0.15F * s), 10);
			p.item(SABOTAGE.getOrDefault(sab.getStringOr("id", ""), "barrier"), f.px(at[0]), f.py(at[2]), 7, 11);
		}
		var player = Minecraft.getInstance().player;
		if (below() == mine) {
			Vec3 at = Town.local(player.getPosition(MoleView.partial()));
			MoleView.Person me = MoleView.me();
			p.pose().pushPose();
			p.pose().translate(f.px(at.x), f.py(at.z), 0);
			p.pose().rotate(Axis.ZP.rotationDegrees(player.getViewYRot(1) + 180));
			for (int i = 0; i < 4; i++) p.rect(-1 - i * 0.8F, -4 + i * 2, 2 + i * 1.6F, 2, i == 0 ? 0xFFFFFFFF : me == null ? Style.WARM : me.light(), 12);
			p.pose().popPose();
		}
	}

	private static void pin(Panel p, float x, float y, String item, int color) {
		p.rect(x - 4.5F, y - 12, 9, 9, color, 9);
		p.rect(x - 1.5F, y - 3, 3, 1.5F, color, 9);
		p.rect(x - 0.6F, y - 1.5F, 1.2F, 1.5F, color, 9);
		p.rect(x - 3.8F, y - 11.3F, 7.6F, 7.6F, 0xFF23252E, 10);
		p.item(item, x, y - 7.5F, 6.6F, 11);
	}

	static List<int[]> places(CompoundTag tag) {
		List<int[]> list = new ArrayList<>();
		for (var entry : tag.getListOrEmpty("at")) entry.asIntArray().filter(a -> a.length == 3).ifPresent(list::add);
		return list;
	}

	private static void map(Panel p) {
		TownMap.Frame f = new TownMap.Frame(LEFT + 1, 6, 183);
		plan(p, f, false);
		float x = LEFT + 188, w = RIGHT - x + 3;
		boolean mine = deep == null ? below() : deep;
		for (int i = 0; i < 2; i++) {
			boolean on = i == 1 == mine;
			int k = i;
			float y = 6 + i * 27, h = p.widget("level_" + i, x, y, w, 25, d -> {
				UiSounds.click();
				deep = k == 1;
			});
			p.rect(x, y, w, 25, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, h), 3);
			p.item(i == 0 ? "oak_sapling" : "iron_pickaxe", x + w / 2, y + 9, 12 + 2 * h, 4);
			p.fittedCentered(t(i == 0 ? "level.town" : "level.mine"), x + w / 2, y + 17.5F, 0.6F, w - 3, on ? Style.GOLD : Style.MUTED, 5);
		}
		float y = 66;
		p.fittedCentered(t("map.here"), x + w / 2, y, 0.55F, w, Style.MUTED, 3);
		p.wrappedFit(t("room." + Town.room(Minecraft.getInstance().player.position()).id()), x, y + 7, 0.7F, w, 16, Style.WARM, 3);
		float bar = MoleView.data().getFloatOr("bar", -1);
		if (bar < 0) return;
		p.fittedCentered(t("map.work"), x + w / 2, H - 24, 0.55F, w, Style.MUTED, 3);
		p.rect(x, H - 16, w, 5, 0xFF2A2D37, 3);
		p.rect(x, H - 16, w * bar, 5, Style.GOOD, 4);
		p.centered(Component.literal(Math.round(bar * 100) + " %"), x + w / 2, H - 9, 0.6F, Style.WARM, 4);
	}

	private static void tasks(Panel p) {
		MoleView.Person me = MoleView.me();
		boolean mole = MoleView.mole();
		p.text(t(mole ? "tasks.mole" : "tasks.title"), LEFT + 2, 7, 1.1F, mole ? MoleView.PINK : Style.GOLD, 3);
		if (me != null && !me.job().isEmpty()) p.right(t("job." + me.job()), RIGHT, 8, 0.8F, MoleView.CREW, 3);
		if (MoleHud.jammed()) {
			p.fittedCentered(t("no_signal"), (LEFT + RIGHT) / 2, H / 2, 1.1F, RIGHT - LEFT - 10, Style.BAD, 4);
			return;
		}
		List<CompoundTag> quests = MoleView.quests();
		int columns = quests.size() > 5 ? 2 : 1, rows = Math.max(1, (quests.size() + columns - 1) / columns);
		float top = 21, pitch = Math.min(28, (H - top - 5) / rows), cw = (RIGHT - LEFT - (columns - 1) * 4) / columns;
		for (int i = 0; i < quests.size(); i++) {
			CompoundTag q = quests.get(i);
			boolean done = q.getBooleanOr("done", false);
			String id = q.getStringOr("id", "");
			float x = LEFT + i % columns * (cw + 4), y = top + i / columns * pitch, h = pitch - 2.5F;
			p.rect(x, y, cw, h, done ? 0xFF1B2A20 : Style.CARD, 3);
			p.rect(x, y, 1.6F, h, done ? Style.GOOD : mole ? MoleView.PINK : Style.GOLD, 4);
			p.item(done ? "lime_dye" : q.getStringOr("item", "stone"), x + 13, y + h / 2, Math.min(15, h - 4), 5);
			p.fitted(t("quest." + id), x + 25, y + 3, 0.85F, cw - 60, done ? Style.GOOD : Style.WARM, 5);
			if (!done) {
				p.fitted(step(q), x + 25, y + 12.5F, 0.65F, cw - 32, Style.MUTED, 5);
				float value = (q.getIntOr("step", 0) + q.getIntOr("progress", 0) / (float) Math.max(1, q.getIntOr("goal", 1))) / Math.max(1, q.getIntOr("steps", 1));
				if (h > 22) {
					p.rect(x + 25, y + h - 4.5F, cw - 32, 2, 0xFF2F323C, 5);
					p.rect(x + 25, y + h - 4.5F, (cw - 32) * value, 2, Style.GOLD, 6);
				}
			}
			p.right(Component.literal(done ? "✔" : Math.min(q.getIntOr("step", 0) + 1, q.getIntOr("steps", 1)) + "/" + q.getIntOr("steps", 1)), x + cw - 5, y + 3, 0.75F, done ? Style.GOOD : Style.MUTED, 5);
		}
	}

	/** What to do now, with the count when there is something to count. */
	static Component step(CompoundTag q) {
		String id = q.getStringOr("id", "");
		int goal = q.getIntOr("goal", 1), progress = q.getIntOr("progress", 0);
		if (q.contains("ready")) return t("wait", Style.time((int) (q.getIntOr("ready", 0) - MoleView.now())));
		return t("quest." + id + "." + q.getIntOr("step", 0), goal > 1 ? progress + "/" + goal : "", room(q));
	}

	/** The nearest room where this step can be done. */
	private static Component room(CompoundTag q) {
		Vec3 me = Minecraft.getInstance().player.position();
		return places(q).stream().map(Town::vec).min(java.util.Comparator.comparingDouble(me::distanceToSqr)).map(v -> t("room." + Town.room(v).id())).orElse(Component.empty());
	}

	/** Moles can press something right now. */
	private static boolean usable() {
		return MoleView.playing() && !MoleView.data().contains("finale");
	}

	private static void mole(Panel p) {
		CompoundTag data = MoleView.data(), sab = MoleView.sabotage();
		float now = MoleView.now();
		int ready = sab.getIntOr("ready", 0);
		boolean broken = !sab.getStringOr("id", "").isEmpty(), can = ready <= now && !broken && usable();
		float wait = Math.clamp((ready - now) / Math.max(1, ClientMatch.settings.getInt("mo_sab_wait") * 20), 0, 1);
		p.text(t("sabotage"), LEFT + 1, 6, 0.9F, MoleView.PINK, 3);
		float x = LEFT, w = 86, y = 17;
		int i = 0;
		for (String id : Settings.MOLE_SABOTAGES) {
			if (id.equals("doors") || !ClientMatch.settings.on("mo_s_" + id)) continue;
			boolean on = id.equals(sab.getStringOr("id", "")), critical = id.equals("boiler") || id.equals("gas");
			float by = y + i++ * 18;
			float h = p.widget("sab_" + id, x, by, w, 16.5F, d -> {
				if (!can) {
					UiSounds.play(Sounds.DENY, 1, 0.7F);
					return;
				}
				UiSounds.play(Sounds.MOLE_PRESS, 0.8F, 1);
				ClientMatch.send("mo_sab", id, 0);
			}, t("sab." + id), t("sab." + id + ".desc"));
			p.rect(x, by, w, 16.5F, on ? 0xFF5B2333 : can ? Style.mix(critical ? 0xFF3A2029 : Style.CARD, 0xFF5B2B40, h) : 0xFF1D1F27, 3);
			if (!can && !on) p.rect(x, by, w * (1 - wait), 16.5F, 0x18FF5C9E, 4);
			p.rect(x, by, 1.6F, 16.5F, critical ? Style.BAD : MoleView.PINK, 5);
			p.item(SABOTAGE.get(id), x + 11, by + 8.2F, 11 + 2 * h, 6);
			p.fitted(t("sab." + id), x + 20, by + 3, 0.75F, w - 24, can || on ? Style.WARM : Style.MUTED, 6);
			p.fitted(t("sab." + id + ".short"), x + 20, by + 10, 0.5F, w - 24, Style.MUTED, 6);
		}
		if (!can && !broken && wait > 0) p.right(Component.literal(Style.time((int) (ready - now))), x + w, 7, 0.8F, Style.MUTED, 5);
		TownMap.Frame f = new TownMap.Frame(LEFT + 92, 6, 134);
		plan(p, f, true);
		level(p, f.x() + 2, f.y() + f.h() - 14, 62);
		float ry = f.y() + f.h() + 5;
		if (ClientMatch.settings.on("mo_special")) pick(p, "special", SPECIAL_ORDER, SPECIALS, data.getStringOr("special", ""), f.x(), ry, f.w(), "mo_pick");
		pick(p, "style", STYLES, STYLE_ICONS, data.getStringOr("style", ""), f.x(), ry + 21, f.w(), "mo_style");
	}

	/** One row with a choice in pictures, the name of the chosen one next to it. */
	private static void pick(Panel p, String kind, List<String> ids, Map<String, String> icons, String now, float x, float y, float w, String action) {
		float cell = 17;
		Component told = t(kind + "." + now);
		for (int i = 0; i < ids.size(); i++) {
			String id = ids.get(i);
			boolean on = id.equals(now);
			float bx = x + i * (cell + 1.5F);
			float h = p.widget(kind + "_" + id, bx, y, cell, cell, d -> {
				UiSounds.click();
				ClientMatch.send(action, id, 0);
			});
			if (h > 0.5F) told = t(kind + "." + id);
			p.rect(bx, y, cell, cell, on ? 0xFF43223A : Style.mix(Style.CARD, Style.CARD_HOVER, h), 3);
			p.frame(bx, y, cell, cell, 0.8F, on ? MoleView.PINK : Style.LINE, 4);
			p.item(icons.get(id), bx + cell / 2, y + cell / 2, 11 + 2 * h, 5);
		}
		float tx = x + ids.size() * (cell + 1.5F) + 3, tw = x + w - tx;
		p.fitted(t(kind), tx, y + 1.5F, 0.5F, tw, Style.MUTED, 5);
		p.wrappedFit(told, tx, y + 7, 0.6F, tw, 12, MoleView.PINK, 5);
	}

	// ------------------------------------------------------------------ the ballot

	private static void vote(Panel p) {
		CompoundTag m = MoleView.meeting();
		boolean open = m.getStringOr("phase", "").equals("vote"), mine = m.contains("mine"), can = open && !mine && MoleView.alive();
		int left = (int) Math.max(0, m.getIntOr("until", 0) - MoleView.now());
		p.text(t(open ? "vote.title" : "vote.talk"), LEFT + 1, 6, 1.1F, Style.GOLD, 3);
		p.right(Component.literal(Style.time(left)), RIGHT, 6, 1.1F, left < 200 ? Style.BAD : Style.WARM, 3);
		List<MoleView.Person> people = MoleView.people();
		int[] voted = Tags.ints(m, "voted");
		int count = people.size(), columns = count > 8 ? 3 : 2, rows = (count + columns - 1) / columns;
		float top = 20, bottom = H - 23, pitch = Math.min(29, (bottom - top) / rows), cw = (RIGHT - LEFT - (columns - 1) * 4) / columns;
		int me = MoleView.data().getIntOr("me", -1);
		for (MoleView.Person q : people) {
			int i = q.index();
			float x = LEFT + i % columns * (cw + 4), y = top + i / columns * pitch, h = pitch - 3;
			boolean chosen = can ? choice == i : mine && m.getIntOr("mine", -1) == i;
			float o = !q.alive() ? 0 : p.widget("vote_" + i, x, y, cw, h, d -> {
				if (!can) return;
				UiSounds.click();
				choice = choice == i ? -2 : i;
			});
			p.rect(x, y, cw, h, !q.alive() ? 0xFF16171D : chosen ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, can ? o : 0), 3);
			p.rect(x, y, 2, h, q.alive() ? 0xFF000000 | q.color() : 0xFF3A3C44, 4);
			if (chosen) p.frame(x, y, cw, h, 1, Style.GOLD, 5);
			float size = Math.min(17, h - 5);
			float talk = MoleHud.talking(i), hop = talk > 0 ? Math.abs(Mth.sin(MoleView.now() * 0.9F)) * 1.6F * talk : 0;
			face(p, i, x + 6, y + (h - size) / 2 - hop, size, q.alive() ? 1 : 0.3F, 5);
			boolean mate = q.mole() && q.told() && MoleView.mole();
			p.fitted(Component.literal(q.name()), x + size + 10, y + 3.5F, 0.85F, cw - size - 28, !q.alive() ? Style.MUTED : mate ? MoleView.PINK : i == me ? Style.GOLD : Style.WARM, 5);
			Component below = !q.alive() ? t("vote.dead") : m.getIntOr("caller", -1) == i ? t(m.getIntOr("victim", -1) < 0 ? "vote.rang" : "vote.found") : talk > 0 ? t("vote.speaks") : mate ? t("vote.mate") : Component.empty();
			p.fitted(below, x + size + 10, y + 13, 0.6F, cw - size - 28, Style.MUTED, 5);
			if (!q.alive()) for (int k = 0; k < 7; k++) p.rect(x + 6 + k * size / 7, y + (h - size) / 2 + k * size / 7, 2.4F, 2.4F, Style.BAD, 8);
			for (int v : voted) if (v == i) p.item("paper", x + cw - 11, y + h / 2, 11, 6);
		}
		float y = H - 19, half = (RIGHT - LEFT - 4) / 2;
		if (!open) {
			p.fittedCentered(t("vote.wait"), (LEFT + RIGHT) / 2, y + 4, 0.8F, RIGHT - LEFT, Style.MUTED, 4);
			return;
		}
		if (!can) {
			float age = MoleView.now() - stamped, press = MoleView.calm() ? 1 : Style.easeOut(age / 6F);
			if (MoleView.alive()) p.centered(t("vote.given"), (LEFT + RIGHT) / 2, y + 3 - (1 - press) * 6, 1.1F + (1 - press) * 1.4F, Style.alpha(Style.GOOD, 0.3F + 0.7F * press), 6);
			else p.fittedCentered(t("vote.ghost"), (LEFT + RIGHT) / 2, y + 4, 0.8F, RIGHT - LEFT, Style.MUTED, 4);
			return;
		}
		boolean any = choice >= 0;
		MoleView.Person target = MoleView.person(choice);
		float a = p.widget("vote_yes", LEFT, y, half, 15, d -> {
			if (!any) {
				UiSounds.play(Sounds.DENY, 1, 0.7F);
				return;
			}
			cast(choice);
		});
		p.rect(LEFT, y, half, 15, any ? Style.mix(0xFF2D5A33, 0xFF3E8047, a) : 0xFF1D1F27, 4);
		p.fittedCentered(any && target != null ? t("vote.for", target.title()) : t("vote.pick"), LEFT + half / 2, y + 4, 0.85F, half - 6, any ? 0xFFFFFFFF : Style.MUTED, 5);
		float b = p.widget("vote_no", LEFT + half + 4, y, half, 15, d -> cast(-1));
		p.rect(LEFT + half + 4, y, half, 15, Style.mix(Style.CARD, Style.CARD_HOVER, b), 4);
		p.fittedCentered(t("vote.skip"), LEFT + half * 1.5F + 4, y + 4, 0.85F, half - 6, Style.WARM, 5);
	}

	private static void cast(int index) {
		ClientMatch.send("mo_vote", index);
		stamped = (int) MoleView.now();
		UiSounds.play(Sounds.MOLE_STAMP, 1, 1);
		Minecraft.getInstance().player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 0.9F);
	}
}
