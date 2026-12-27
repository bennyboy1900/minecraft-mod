package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.events.NanoForms;
import dev.lockout.client.events.NanoView;
import dev.lockout.events.Nanobots;
import dev.lockout.events.Nanobots.Form;
import dev.lockout.events.Nanobots.Task;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * The wheel that commands the nanobots: orders around the outside, groups on the inner ring, and in the middle a handful of
 * bots that already become what the mouse points at.
 */
public final class NanoScreen extends BaseScreen {
	private static final List<Task> TASKS = List.of(Task.DEFEND, Task.MINE, Task.WOOD, Task.FOOD, Task.HUNT, Task.FIND, Task.RECALL);
	private static final List<String> PREY = List.of("monsters", "animals", "both");
	private static final int CYAN = 0xFF35E6FF;
	private static final int BOTS = 150;
	private static final float OUTER = 108, INNER = 66, RING = 60, HUB = 44;

	private final float[] over = new float[TASKS.size()];
	private final float[] ring = new float[Nanobots.GROUPS];
	private final float[] px = new float[BOTS], py = new float[BOTS], vx = new float[BOTS], vy = new float[BOTS];
	private boolean hunting;
	private int pointed = -1;
	private int group = -1;
	private boolean hub;
	private int sent = -1;
	private float sentAt = -10;

	public NanoScreen() {
		super(Component.translatable("event.lockout.nanobots.menu"));
		for (int i = 0; i < BOTS; i++) {
			float a = i * 2.4F;
			px[i] = Mth.cos(a) * 120;
			py[i] = Mth.sin(a) * 120;
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0x70080A0D, Style.easeOut(age * 6)));
	}

	private float size() {
		return Math.min(1, Math.min((height - 74) / (OUTER * 2), (width - 20) / (OUTER * 2)));
	}

	private float middle() {
		return height / 2F - 14;
	}

	@Override
	protected void draw() {
		if (!NanoView.ready()) {
			onClose();
			return;
		}
		int groups = NanoView.groups();
		if (NanoView.chosen >= groups) NanoView.chosen = -1;
		float s = size(), cx = width / 2F, cy = middle(), in = Style.easeOut(age * 5);
		point(s, cx, cy, groups);
		d.at(cx, cy, s * (0.86F + 0.14F * in), () -> wheel(groups, in));
		below(cx, cy + OUTER * s + 9, groups, in);
	}

	/** What the mouse is on. */
	private void point(float s, float cx, float cy, int groups) {
		float mx = (d.g.mouseX() - cx) / s, my = (d.g.mouseY() - cy) / s, r = Mth.sqrt(mx * mx + my * my);
		int before = pointed, was = group;
		float turn = (float) ((Math.toDegrees(Math.atan2(mx, -my)) + 720) % 360);
		int count = hunting ? PREY.size() : TASKS.size();
		// Whoever flicks the mouse far out still means the order in that direction.
		pointed = r > INNER - 2 && r < OUTER * 1.5F && d.g.mouseY() < cy + OUTER * s + 6 ? (int) ((turn + 180F / count) % 360 / (360F / count)) : -1;
		group = groups > 1 && r <= INNER - 2 && r > HUB ? (int) (turn / (360F / groups)) : -1;
		hub = r <= HUB;
		if (pointed != before && pointed >= 0 || group != was && group >= 0) UiSounds.play(Sounds.nano("hover"), 1, 0.6F);
	}

	private static void piece(Draw d, String name, float degrees, int color) {
		var m = d.g.pose();
		m.pushMatrix();
		m.rotate(degrees * Mth.DEG_TO_RAD);
		m.scale(0.25F, 0.25F);
		d.g.blit(GuiPipeline.TEXTURED, Lockout.id("textures/gui/nano/" + name + ".png"), -480, -480, 0F, 0F, 960, 960, 960, 960, color);
		m.popMatrix();
	}

	private void wheel(int groups, float in) {
		int count = hunting ? PREY.size() : TASKS.size();
		String shape = hunting ? "seg3" : "seg7";
		for (int i = 0; i < count; i++) {
			over[i] = Math.clamp(over[i] + (i == pointed ? 1 : -1) * frame * 9, 0, 1);
			float o = Style.easeOut(over[i]), angle = i * 360F / count, flash = i == sent ? Math.max(0, 1 - (age - sentAt) * 3) : 0;
			boolean busy = !hunting && busy(TASKS.get(i));
			var m = d.g.pose();
			m.pushMatrix();
			float push = 4 * o;
			m.translate(Mth.sin(angle * Mth.DEG_TO_RAD) * push, -Mth.cos(angle * Mth.DEG_TO_RAD) * push);
			piece(d, shape, angle, Style.alpha(Style.mix(Style.mix(0xFF14181D, 0xFF123A44, o), CYAN, flash * 0.6F), 0.93F * in));
			piece(d, shape + "_edge", angle, Style.alpha(Style.mix(busy ? 0xFF2B8C9C : 0xFF59616C, CYAN, Math.max(o, flash)), in));
			float r = (INNER + OUTER) / 2, x = Mth.sin(angle * Mth.DEG_TO_RAD) * r, y = -Mth.cos(angle * Mth.DEG_TO_RAD) * r;
			String icon = hunting ? "prey_" + PREY.get(i) : NanoView.icon(TASKS.get(i));
			NanoView.icon(d, icon, x, y - 4, 20 + 3 * o, Style.alpha(Style.mix(0xFFE8ECF0, 0xFFFFFFFF, o), in));
			Component text = hunting ? word("prey." + PREY.get(i)) : NanoView.name(TASKS.get(i));
			d.fittedCentered(text, x, y + 9, 0.72F, 40, Style.alpha(Style.mix(0xFFC4CAD2, 0xFFFFFFFF, o), in));
			m.popMatrix();
		}
		for (int i = 0; i < groups; i++) {
			boolean mine = NanoView.chosen < 0 || NanoView.chosen == i;
			ring[i] = Math.clamp(ring[i] + (i == group ? 1 : -1) * frame * 9, 0, 1);
			float angle = (i + 0.5F) * 360F / groups, o = Math.max(ring[i], mine ? 0.75F : 0);
			piece(d, "ring" + groups, groups == 1 ? 0 : angle, Style.alpha(Style.mix(0xFF1B2026, 0xFF1C7C8C, o), 0.95F * in));
			if (groups == 1) break;
			float r = (HUB + RING) / 2 + 1, x = Mth.sin(angle * Mth.DEG_TO_RAD) * r, y = -Mth.cos(angle * Mth.DEG_TO_RAD) * r;
			d.centered(Component.literal(String.valueOf(i + 1)), x - 5, y - 3.5F, 0.8F, mine ? 0xFFFFFFFF : 0xFF8B939D);
			Task task = NanoView.task(i);
			if (task != null) NanoView.icon(d, NanoView.icon(task), x + 4, y, 9, mine ? 0xFFFFFFFF : 0xFF8B939D);
		}
		piece(d, "hub", 0, Style.alpha(0xFF0D1014, 0.94F * in));
		bots();
		Component line = pointed >= 0 ? hunting ? word("prey." + PREY.get(pointed)) : NanoView.name(TASKS.get(pointed)) : hunting ? word("back") : groups > 1 ? group >= 0 ? word("group", group + 1) : NanoView.chosen < 0 ? word("all") : word("group", NanoView.chosen + 1) : word("choose");
		d.fittedCentered(line, 0, 27, 0.75F, 58, pointed >= 0 ? CYAN : 0xFFC9D0D8);
	}

	private boolean busy(Task task) {
		for (int i = 0; i < NanoView.groups(); i++) if ((NanoView.chosen < 0 || NanoView.chosen == i) && NanoView.task(i) == task) return true;
		return false;
	}

	private Form shown() {
		Task task = pointed < 0 ? null : hunting ? Task.HUNT : TASKS.get(pointed);
		return task == null ? Form.SPHERE : switch (task) {
			case MINE -> Form.PICK;
			case WOOD -> Form.AXE;
			case FOOD -> Form.SICKLE;
			case HUNT -> hunting && pointed == 1 ? Form.SPEAR : Form.SWORD;
			case FIND -> Form.CLAW;
			case DEFEND -> Form.SHIELD;
			default -> Form.SPHERE;
		};
	}

	/** A few of them practise in the hub. */
	private void bots() {
		Form form = shown();
		float[] f = NanoForms.of(form, BOTS);
		boolean tall = form != Form.SPHERE;
		float high = tall ? form == Form.SPEAR ? 2.4F : form == Form.SWORD ? 2.05F : form == Form.SHIELD ? 1.96F : form == Form.CLAW ? 1.25F : 1.95F : 0, zoom = tall ? 46 / high : 25;
		if (form == Form.SHIELD) zoom = 15;
		float turn = age * 1.1F, c = Mth.cos(turn), s = Mth.sin(turn), lean = form == Form.SHIELD || !tall ? 0 : 0.5F;
		for (int i = 0; i < BOTS; i++) {
			int k = i * NanoForms.STRIDE;
			float x = f[k] * c + f[k + 2] * s, z = f[k + 2] * c - f[k] * s, y = -(f[k + 1] - high / 2);
			float gx = (x * Mth.cos(lean) - y * Mth.sin(lean)) * zoom, gy = (x * Mth.sin(lean) + y * Mth.cos(lean)) * zoom - 6;
			float pull = Math.min(1, frame * 60);
			vx[i] = vx[i] * (1 - 0.28F * pull) + (gx - px[i]) * 0.09F * pull;
			vy[i] = vy[i] * (1 - 0.28F * pull) + (gy - py[i]) * 0.09F * pull;
			px[i] += vx[i] * pull;
			py[i] += vy[i] * pull;
			float near = 0.6F + 0.4F * Math.clamp(0.5F - z * 0.6F, 0, 1);
			boolean glow = f[k + 6] > 0;
			int color = glow ? Style.mix(0xFF0B4854, CYAN, near) : Style.mix(0xFF2B3037, 0xFF8D97A3, near * near);
			dot(px[i], py[i], glow ? 0.9F : 1.25F, color);
		}
	}

	private void dot(float x, float y, float r, int color) {
		var m = d.g.pose();
		m.pushMatrix();
		m.translate(x, y);
		m.rotate(x * 0.35F + y * 0.2F);
		m.scale(r * 0.25F, r * 0.25F);
		d.g.fill(-5, -2, 5, 2, color);
		m.popMatrix();
	}

	private static Component word(String key, Object... args) {
		return Component.translatable("event.lockout.nanobots." + key, args);
	}

	/** How many groups there are, and one line about what is pointed at. */
	private void below(float cx, float y, int groups, float in) {
		Component tip = pointed >= 0 ? word(hunting ? "tip.hunt" : "tip." + NanoView.icon(TASKS.get(pointed))) : word("tip.none");
		d.fittedCentered(tip, cx, y, 0.85F, width - 30, Style.alpha(0xFFDCE2E8, in));
		Component label = word("groups");
		float w = d.font.width(label) * 0.85F, bw = 20, all = w + 8 + Nanobots.GROUPS * (bw + 3), x = cx - all / 2, by = y + 13;
		d.text(label, x, by + 4.5F, 0.85F, Style.alpha(0xFFAAB2BC, in));
		for (int i = 1; i <= Nanobots.GROUPS; i++) {
			int n = i;
			float bx = x + w + 8 + (i - 1) * (bw + 3), o = widget("g" + i, bx, by, bw, 15, b -> {
				UiSounds.play(Sounds.nano("pick"), 0.9F + n * 0.1F, 0.8F);
				ClientMatch.send("event", "nano_groups", n);
				NanoView.chosen = n == 1 ? -1 : 0;
			});
			boolean on = i == groups;
			d.rect(bx, by, bw, 15, Style.alpha(on ? 0xFF1C7C8C : Style.mix(0xFF14181D, 0xFF24434B, o), 0.95F * in));
			d.frame(bx, by, bw, 15, Style.alpha(on || o > 0 ? CYAN : 0xFF59616C, in));
			d.centered(Component.literal(String.valueOf(i)), bx + bw / 2, by + 4, 0.95F, Style.alpha(on ? 0xFFFFFFFF : 0xFFC4CAD2, in));
		}
	}

	private void choose(int index) {
		sent = index;
		sentAt = age;
		Task task = hunting ? Task.HUNT : TASKS.get(index);
		if (task == Task.HUNT && !hunting) {
			UiSounds.play(Sounds.nano("menu"), 1.2F, 0.6F);
			hunting = true;
			java.util.Arrays.fill(over, 0);
			sent = -1;
			return;
		}
		UiSounds.play(Sounds.nano("pick"), 1, 0.9F);
		if (task == Task.FIND) {
			minecraft.gui.setScreen(new NanoFindScreen());
			return;
		}
		NanoView.order(task, hunting ? index : 0);
		hunting = false;
		next();
	}

	/** Whoever commands one group after the other keeps the wheel until the last one has its order. */
	static boolean advance() {
		if (NanoView.chosen < 0 || NanoView.chosen >= NanoView.groups() - 1) return false;
		NanoView.chosen++;
		return true;
	}

	private void next() {
		if (!advance()) onClose();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		if (event.isRightMouse()) {
			if (hunting) hunting = false;
			else onClose();
			return true;
		}
		if (pointed >= 0) choose(pointed);
		else if (group >= 0) pick(group);
		else if (hub && hunting) hunting = false;
		else if (hub) pick(-1);
		else return false;
		return true;
	}

	private void pick(int g) {
		NanoView.chosen = NanoView.chosen == g ? -1 : g;
		UiSounds.play(Sounds.nano("pick"), 1.2F, 0.7F);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keys.SWARM.matches(event)) {
			onClose();
			return true;
		}
		int digit = event.key() - com.mojang.blaze3d.platform.InputConstants.KEY_1;
		if (digit >= 0 && digit < NanoView.groups() && NanoView.groups() > 1) {
			pick(digit);
			return true;
		}
		return super.keyPressed(event);
	}
}
