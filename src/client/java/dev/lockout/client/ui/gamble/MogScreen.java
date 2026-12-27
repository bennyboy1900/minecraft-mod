package dev.lockout.client.ui.gamble;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.MogStats;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static dev.lockout.client.ui.gamble.GambleScreen.*;
import static dev.lockout.events.MogBattle.*;

/**
 * The battle of the faces. The server has decided it long ago and only says when it began, everything else here is a
 * question of the time since then. That is why it looks the same for both of them.
 */
public final class MogScreen extends BaseScreen {
	private static final int SHADE = 0xFF05090D, LINE = 0xFF1C2F3D;
	private static final float SIDE = 8, WIDE = 206, OTHER = W - SIDE - WIDE, HIGH = 122, TABLE = TOP + HIGH + 4;
	/** Ticks from the beginning of a category until its scores stand. */
	private static final int LAND = 16;
	private static final Random RANDOM = new Random();

	private static final class Side {
		CompoundTag tag = new CompoundTag();
		int[] scores = new int[MogStats.COUNT];
		MogPortrait portrait;
		String name = "";
		final float x, rival;

		Side(float x, float rival) {
			this.x = x;
			this.rival = rival;
		}

		int total() {
			return MogStats.total(scores);
		}
	}

	private static final class Bit {
		float x, y, vx, vy, age, spin;
		final float life, size;
		final int color;

		Bit(float x, float y, float vx, float vy, float life, float size, int color) {
			this.x = x;
			this.y = y;
			this.vx = vx;
			this.vy = vy;
			this.life = life;
			this.size = size;
			this.color = color;
			spin = RANDOM.nextFloat() * 6;
		}
	}

	private final Side mine = new Side(SIDE, 1), theirs = new Side(OTHER, -1);
	private final List<Bit> bits = new ArrayList<>();
	private CompoundTag battle = new CompoundTag();
	private float scale = 1, left, top, t = -1, before = -1;
	private long shaken = -10000, flashed = -10000, landed = -10000;
	private Side dragged;
	private boolean picked;
	private int chosen = -1;

	public MogScreen() {
		super(word(""));
	}

	/** What the server says about the battle of this player, or null. */
	public static CompoundTag battle() {
		EventView.Live l = EventView.get("mog_battle");
		return l == null || !l.data().contains("battle") ? null : l.data().getCompoundOrEmpty("battle");
	}

	private static MutableComponent word(String key, Object... args) {
		return Component.translatable("event.lockout.mog_battle" + (key.isEmpty() ? "" : "." + key), args);
	}

	// ------------------------------------------------------------------ state

	@Override
	public void tick() {
		if (minecraft.player == null || !minecraft.player.isAlive() || battle() == null) onClose();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	private boolean alone() {
		return battle.getStringOr("kind", "").equals("self");
	}

	private boolean duel() {
		return battle.getStringOr("kind", "").equals("player");
	}

	private boolean won() {
		return battle.getBooleanOr("won", false);
	}

	private void read() {
		CompoundTag now = battle();
		if (now == null) return;
		if (now.getIntOr("begun", 0) > battle.getIntOr("begun", 0) + 400) before = -1;
		battle = now;
		read(mine, now.getCompoundOrEmpty("mine"));
		if (!alone()) read(theirs, now.getCompoundOrEmpty("theirs"));
	}

	private void read(Side side, CompoundTag tag) {
		side.tag = tag;
		int[] scores = tag.getIntArray("scores").orElse(side.scores);
		if (scores.length == MogStats.COUNT) side.scores = scores;
		side.name = tag.getStringOr("name", "");
		if ((side.portrait == null || side.portrait.entity.isRemoved()) && minecraft.level != null && minecraft.level.getEntity(tag.getIntOr("entity", -1)) instanceof LivingEntity e)
			side.portrait = new MogPortrait(e, tag.getStringOr("kind", "player"));
	}

	/** True exactly once, when the time runs over this tick. Not if it has jumped far beyond it. */
	private boolean passed(float tick) {
		return before < tick && t >= tick && t < tick + 30;
	}

	private static void play(SoundEvent sound, float pitch, float volume) {
		UiSounds.play(sound, pitch, volume);
	}

	/** They have seen the score as well. */
	private void land(Side s, int category, boolean ahead) {
		if (s.portrait == null) return;
		s.portrait.react(ahead, alone() ? 0 : s.rival);
		if (EventView.calm()) return;
		if (ahead) s.portrait.gleam(category, s.scores[category] >= 80 ? GOLD : GREEN);
		else s.portrait.sweat(4);
	}

	/** Everything that happens at a certain moment. */
	private void cues() {
		if (passed(0)) play(Sounds.MOG_START, 1, 1);
		if (passed(SCAN)) play(Sounds.MOG_SCAN, 1, 1);
		for (int i = 0; i < MogStats.COUNT; i++) {
			float at = FIRST + i * STEP;
			// The numbers rattle, and rattle slower.
			for (int k : new int[]{1, 3, 5, 7, 10, 13}) if (passed(at + k)) play(Sounds.MOG_ROLL, 0.9F + 0.03F * i + 0.01F * k, 0.7F);
			if (!passed(at + LAND)) continue;
			int best = alone() ? mine.scores[i] : Math.max(mine.scores[i], theirs.scores[i]);
			play(Sounds.MOG_SCORE, 0.8F + 0.045F * i + 0.002F * best, 0.9F);
			landed = Util.getMillis();
			land(mine, i, alone() ? mine.scores[i] >= 55 : mine.scores[i] >= theirs.scores[i]);
			if (!alone()) land(theirs, i, theirs.scores[i] >= mine.scores[i]);
			Side ahead = alone() || mine.scores[i] >= theirs.scores[i] ? mine : theirs;
			float y = row(i) + 5;
			burst(alone() ? OTHER + WIDE - 8 : ahead == mine ? SIDE + 12 : W - SIDE - 12, y, best >= 85 ? 26 : 9, best >= 85 ? 70 : 40, GOLD, 0xFFFFFFFF);
		}
		if (passed(TOTAL)) play(Sounds.MOG_TENSION, 1, 1);
		if (passed(VERDICT)) {
			boolean good = alone() ? mine.total() >= 50 : won();
			play(good ? Sounds.MOG_WIN : Sounds.MOG_LOSE, 1, 1);
			flashed = Util.getMillis();
			// Nobody misses the end because of an odd angle.
			for (Side side : List.of(mine, theirs)) if (side.portrait != null) side.portrait.straighten();
			Side best = alone() || won() ? mine : theirs;
			if (!alone() || good) burst(best.x + WIDE / 2, TOP + 50, 130, 150, GOLD, 0xFFFFFFFF, 0xFFFF9A2B, GREEN);
		}
		if (passed(VERDICT + 9) && !alone()) {
			play(Sounds.MOG_STAMP, 1, 1);
			shaken = Util.getMillis();
			Side worst = won() ? theirs : mine, winner = won() ? mine : theirs;
			if (worst.portrait != null) {
				worst.portrait.kick(-5, 420, 9);
				worst.portrait.ring(RED);
			}
			if (winner.portrait != null) winner.portrait.ring(GOLD);
			burst(worst.x + WIDE / 2, TOP + HIGH / 2, 60, 130, RED, 0xFF8A1F1F, 0xFF5A6A74);
		}
		if (battle.contains("picked") && !picked) {
			picked = true;
			if (battle.contains("loot")) {
				play(won() ? Sounds.GAMBLE_WIN : Sounds.GAMBLE_LOSE, 1, 1);
				burst(W / 2, TABLE + 48, 70, 110, won() ? GOLD : RED, 0xFFFFFFFF);
			}
		}
	}

	// ------------------------------------------------------------------ frame

	private float mx() {
		return (d.g.mouseX() - left) / scale;
	}

	private float my() {
		return (d.g.mouseY() - top) / scale;
	}

	@Override
	protected float widget(String id, float x, float y, float w, float h, Panel.Click action, Component... lines) {
		return super.widget(id, left + x * scale, top + y * scale, w * scale, h * scale, action, lines);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0xB0060A0E, Style.easeOut(age * 5)));
	}

	@Override
	protected void draw() {
		read();
		t = EventView.now() - battle.getIntOr("begun", 0);
		if (before < 0 && t > 25) before = t;
		cues();
		before = Math.max(before, t);
		scale = Math.min(Math.min(width / (W + 8), height / (H + 6)), 2);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		boolean calm = EventView.calm();
		float in = calm ? 1 : Style.easeBack(age / 0.3F), shake = (Util.getMillis() - shaken) / 450F;
		float dx = shake < 1 && !calm ? Mth.sin(shake * 34) * 6 * (1 - shake) : 0, dy = shake < 1 && !calm ? Mth.cos(shake * 41) * 4 * (1 - shake) : 0;
		// Every score gives the whole picture a little push.
		float push = (Util.getMillis() - landed) / 220F, punch = push < 1 && !calm ? 1 + 0.014F * (1 - push) * (1 - push) : 1;
		d.at(width / 2F + dx, height / 2F + dy, Math.max(0.05F, in) * punch, () -> d.at(-W * scale / 2, -H * scale / 2, scale, this::content));
	}

	private void content() {
		d.round(-3, -3, W + 6, H + 6, 4, SHADE);
		d.round(-2, -2, W + 4, H + 4, 4, EDGE);
		d.round(0, 0, W, H, 3, BACK);
		float wide = d.font.width(title) * 1.2F;
		d.round(LEFT - 3, 4, 34 + wide, 22, 2, BOARD);
		d.item("golden_helmet", LEFT + 10, 15, 16);
		d.text(title, LEFT + 23, 10.5F, 1.2F, TEXT);
		d.rect(LEFT, 25, 28 + wide, 2, GREEN);
		d.rect(0, 28, W, 1, EDGE);
		d.fitted(word("disclaimer"), LEFT + 46 + wide, 12, 0.75F, W - 66 - wide, 0xFF52697A);
		int cue = cue();
		if (alone()) {
			portrait(mine, TOP, H - TOP - 27, cue);
			list();
		} else {
			portrait(mine, TOP, HIGH, cue);
			portrait(theirs, TOP, HIGH, cue);
			d.g.nextStratum();
			versus();
			if (cue == MogPose.TENSION && !EventView.calm()) stare();
			if (duel() && t >= PICK) choice();
			else rows();
		}
		if (!duel() || t < PICK) bottom();
		d.g.nextStratum();
		flash();
		bits();
	}

	private int cue() {
		if (t < SCAN) return MogPose.MEET;
		if (t < FIRST) return MogPose.SCAN;
		if (t < TOTAL) return Math.min(MogStats.COUNT - 1, (int) ((t - FIRST) / STEP));
		return t < VERDICT ? MogPose.TENSION : MogPose.WIN;
	}

	private float since(int cue) {
		int from = cue == MogPose.MEET ? 0 : cue == MogPose.SCAN ? SCAN : cue < MogStats.COUNT ? FIRST + cue * STEP : cue == MogPose.TENSION ? TOTAL : VERDICT;
		return Math.max(0, t - from) / 20;
	}

	// ------------------------------------------------------------------ portraits

	private void portrait(Side s, float y, float h, int cue) {
		boolean over = t >= VERDICT, best = over && (alone() ? s.total() >= 50 : won() == (s == mine)), worst = over && !best && !alone();
		boolean calm = EventView.calm();
		float x = s.x, since = since(cue), beaten = worst ? Style.easeOut((t - VERDICT - 9) / 8) : 0;
		int accent = best ? GOLD : worst ? RED : GREEN;
		d.round(x, y, WIDE, h, 2, best ? 0xFF6B5320 : worst ? 0xFF4A1F24 : EDGE);
		d.rect(x + 1, y + 1, WIDE - 2, h - 2, HOLE);
		d.g.enableScissor((int) x + 1, (int) y + 1, (int) (x + WIDE) - 1, (int) (y + h) - 1);
		backdrop(s, x, y, h, best, calm);
		if (s.portrait != null) {
			int pose = cue == MogPose.WIN && !best ? MogPose.LOSE : cue;
			int variant = Math.floorMod(battle.getIntOr("begun", 0) * 31 + cue * 7 + (s == mine ? 0 : 1), 3);
			MogPose aim = MogPose.aim(s.portrait.style(), pose, since, age, alone() ? 0 : s.rival, variant, calm);
			boolean frozen = cue == 4 && since > 0.5F && since < LAND / 20F;
			if (s.portrait.step(aim, step(), age + (s == mine ? 0 : 0.8F), frozen)) {
				float fire = calm ? 0 : best ? 1 : cue == 6 ? s.scores[6] / 100F : cue == MogPose.TENSION ? 0.5F : 0;
				d.g.nextStratum();
				s.portrait.burn(d, step(), fire, best || s.scores[6] >= 80 ? GOLD : GREEN, y + h);
				d.g.nextStratum();
				s.portrait.draw(d, x + 1, y + 13, WIDE - 2, h - 14, step());
				d.g.nextStratum();
				if (!worst) marks(s, cue, since, best);
				if (!calm && !worst && t > SCAN) s.portrait.trails(d, step(), best ? GOLD : GREEN, 1);
				s.portrait.effects(d, step(), worst && since > 0.7F);
			}
		} else {
			d.centered(word("no_signal"), x + WIDE / 2, y + h / 2, 1, Util.getMillis() / 400 % 2 == 0 ? GREY : 0xFF44596A);
		}
		scan(x, y, h, cue, since);
		if (beaten > 0) d.rect(x + 1, y + 1, WIDE - 2, h - 2, Style.alpha(0xFF1A0507, 0.5F * beaten));
		// Name and mark.
		d.g.nextStratum();
		d.g.fillGradient((int) x + 1, (int) y + 1, (int) (x + WIDE) - 1, (int) y + 20, 0xF00B141B, 0x000B141B);
		boolean totals = t >= TOTAL;
		String mark = !totals ? "" : one(over ? s.total() : tumbling(s.total(), t - TOTAL, VERDICT - TOTAL, s == mine ? 3 : 11));
		float landed = Math.clamp((t - VERDICT) / 6, 0, 1), size = totals ? 1.7F + (over && !calm ? 0.8F * (1 - landed) : 0) : 0;
		d.fitted(Component.literal(s.name.toUpperCase(Locale.ROOT)), x + 9, y + 7, 1.15F, WIDE - 58, TEXT);
		if (totals) d.right(Component.literal(mark), x + WIDE - 8, y + 6 - (size - 1.7F) * 3, size, best ? GOLD : over ? GREY : GREEN);
		else if (t >= FIRST + LAND) d.right(Component.literal(one(sofar(s))), x + WIDE - 8, y + 7, 1.15F, 0xFF5E7888);
		if (over) d.fitted(rating(s.total()), x + 9, y + 18, 0.8F, WIDE - 60, Style.alpha(best ? GOLD : GREY, landed));
		if (best) ribbon(s, y + h - 24);
		if (beaten > 0) stamp(x + WIDE / 2, y + h * 0.76F, calm);
		corners(x + 4, y + 4, WIDE - 8, h - 8, accent, calm ? 0 : 1.2F * Mth.sin(age * 3));
		d.g.disableScissor();
	}

	private float step() {
		return frame;
	}

	private void backdrop(Side s, float x, float y, float h, boolean best, boolean calm) {
		float cx = x + WIDE / 2, cy = y + h * 0.52F;
		// The wall is far away, it moves less than the head does.
		float drift = s.portrait == null || calm ? 0 : Mth.positiveModulo(s.portrait.drift(), 14);
		for (float gx = x + (WIDE / 2) % 14 + drift - 14; gx < x + WIDE; gx += 14) MogPortrait.fill(d, gx, y, 1, h, 0xFF10202B);
		for (float gy = y + 8; gy < y + h; gy += 14) d.rect(x, gy, WIDE, 1, 0xFF10202B);
		int glow = best ? 0xFF7A5A14 : t >= VERDICT && !alone() ? 0xFF4B1216 : 0xFF15512C;
		boolean aura = cue() == 6;
		float strong = aura ? 0.75F + 0.25F * Mth.sin(age * 12) : best ? 0.7F : 0.38F;
		d.g.fillGradient((int) x, (int) (y + h * 0.35F), (int) (x + WIDE), (int) (y + h), Style.alpha(glow, 0), Style.alpha(glow, strong));
		if (calm || !best && !aura) return;
		// Rays, golden for the winner, green while the aura is measured.
		float share = best ? Style.easeOut((t - VERDICT) / 12) : s.scores[6] / 100F * Style.easeOut((t - FIRST - 6 * STEP) / 8);
		int color = best ? GOLD : GREEN, count = 14;
		for (int i = 0; i < count; i++) {
			d.g.pose().pushMatrix();
			d.g.pose().translate(cx, cy);
			d.g.pose().rotate(i * Mth.TWO_PI / count + age * (best ? 0.6F : 1.4F));
			d.g.fillGradient(-6, -190, 6, -10, Style.alpha(color, 0), Style.alpha(color, 0.3F * share));
			d.g.pose().popMatrix();
		}
	}

	private void marks(Side s, int cue, float since, boolean best) {
		if (t < SCAN || t > VERDICT + 10) return;
		float out = 1 - Math.clamp((t - VERDICT) / 10, 0, 1), shown = Style.easeInOut((t - SCAN) / (FIRST - SCAN - 8));
		int about = cue >= 0 && cue < MogStats.COUNT ? cue : -1;
		s.portrait.points(d, shown, about, Style.alpha(cue == MogPose.TENSION ? Style.mix(GREEN, 0xFFFFFFFF, 0.5F + 0.5F * Mth.sin(age * 20)) : GREEN, out), age);
		// The angle stays for as long as the eyes are the topic.
		if (cue == 0 || cue == 3) {
			float[] corner = s.portrait.corner();
			boolean right = corner[0] > s.x + WIDE / 2;
			float seen = corner[2] * Math.clamp(since * 6, 0, 1), dir = right ? 1 : -1, len = 20;
			double angle = tilt(s.scores[0]) * Style.easeOut(since / 0.6F);
			float ex = corner[0] + dir * len, ey = corner[1] - (float) Math.tan(Math.toRadians(angle)) * len;
			MogPortrait.line(d, corner[0], corner[1], ex, corner[1], 0.5F, Style.alpha(0xFFFFFFFF, 0.5F * seen));
			MogPortrait.line(d, corner[0], corner[1], ex, ey, 1, Style.alpha(GREEN, seen));
			Component text = Component.literal(String.format(Locale.ROOT, "%+.1f°", angle));
			float tx = Math.clamp(right ? ex + 2 : ex - 2 - d.font.width(text) * 0.8F, s.x + 4, s.x + WIDE - 6 - d.font.width(text) * 0.8F);
			d.shadowed(text, tx, Math.min(ey, corner[1]) - 4, 0.8F, Style.alpha(TEXT, Math.max(0.1F, seen)));
		}
		if (cue == 0 && since * 20 >= LAND - 2) {
			Component text = word(s.scores[0] < 45 ? "tilt.low" : s.scores[0] < 65 ? "tilt.neutral" : "tilt.positive");
			int color = s.scores[0] < 45 ? RED : s.scores[0] < 65 ? GOLD : GREEN;
			float pop = Style.easeBack((since * 20 - LAND + 2) / 6), w = d.font.width(text) * 0.9F + 12;
			d.at(s.x + WIDE / 2, s.portrait.cy + (alone() ? 88 : 48), pop, () -> {
				d.round(-w / 2, -7, w, 13, 2, Style.alpha(SHADE, 0.92F));
				d.rect(-w / 2 + 2, 4, w - 4, 1, color);
				d.centered(text, 0, -4, 0.9F, color);
			});
		}
	}

	/** Degrees, as serious as everything here. */
	private static double tilt(int score) {
		return (score - 45) * 0.32;
	}

	/** A bright line runs over the face. */
	private void scan(float x, float y, float h, int cue, float since) {
		if (t < SCAN || t >= TOTAL) return;
		boolean big = cue == MogPose.SCAN;
		float way = big ? since / ((FIRST - SCAN) / 20F) * 2 : since / (LAND / 20F);
		if (!big && way > 1) return;
		way = way > 1 ? 2 - way : way;
		if (way < 0) return;
		boolean flat = !big && (cue == 4 || cue == 1);
		int solid = Style.alpha(0xFFB8FFC4, 0.8F), soft = Style.alpha(GREEN, 0.28F);
		if (flat) {
			float at = x + 2 + (WIDE - 4) * way;
			d.rect(at - 7, y, 7, h, Style.alpha(GREEN, 0.1F));
			d.rect(at, y, 1, h, solid);
			return;
		}
		int at = (int) (y + 2 + (h - 4) * way);
		boolean down = !big || since / ((FIRST - SCAN) / 20F) * 2 < 1;
		if (down) d.g.fillGradient((int) x, at - 22, (int) (x + WIDE), at, Style.alpha(GREEN, 0), soft);
		else d.g.fillGradient((int) x, at, (int) (x + WIDE), at + 22, soft, Style.alpha(GREEN, 0));
		d.rect(x, at, WIDE, 1, solid);
	}

	private void corners(float x, float y, float w, float h, int color, float out) {
		x -= out;
		y -= out;
		w += 2 * out;
		h += 2 * out;
		float l = 11;
		for (int i = 0; i < 4; i++) {
			boolean right = i % 2 == 1, low = i > 1;
			d.rect(right ? x + w - l : x, low ? y + h - 1 : y, l, 1, color);
			d.rect(right ? x + w - 1 : x, low ? y + h - l : y, 1, l, color);
		}
	}

	private void ribbon(Side s, float y) {
		Component text = word(alone() ? "scanned" : "winner");
		float in = Style.easeBack((t - VERDICT - 4) / 9), w = d.font.width(text) * 1.2F + 26;
		if (t < VERDICT + 4) return;
		d.at(s.x + WIDE / 2, y + 8, in, () -> {
			d.rect(-w / 2 - 7, -5, 9, 13, 0xFF9A6A12);
			d.rect(w / 2 - 2, -5, 9, 13, 0xFF9A6A12);
			d.round(-w / 2, -8, w, 15, 2, GOLD);
			d.rect(-w / 2 + 2, 5, w - 4, 1, 0xFFC98A1C);
			d.centered(text, 0, -5, 1.2F, 0xFF2A1B02);
		});
	}

	/** Slams down onto the loser. */
	private void stamp(float x, float y, boolean calm) {
		float in = Math.clamp((t - VERDICT - 9) / 4, 0, 1), size = calm ? 1 : Mth.lerp(in * in, 3.4F, 1);
		Component text = word("mogged");
		float s = d.fit(text, 3.6F, 150), w = d.font.width(text) * s + 16, h = 9 * s + 8;
		int red = Style.alpha(0xFFFF3038, in);
		d.g.pose().pushMatrix();
		d.g.pose().translate(x, y);
		d.g.pose().rotate(-0.17F);
		d.g.pose().scale(size, size);
		d.rect(-w / 2, -h / 2, w, h, Style.alpha(0xFF14060A, 0.72F * in));
		for (int i = 0; i < 2; i++) d.frame(-w / 2 + i, -h / 2 + i, w - 2 * i, h - 2 * i, red);
		d.frame(-w / 2 + 3, -h / 2 + 3, w - 6, h - 6, Style.alpha(red, 0.6F));
		d.centered(text, 1, -4 * s + 1, s, Style.alpha(0xFF000000, 0.6F * in));
		d.centered(text, 0, -4 * s, s, red);
		d.g.pose().popMatrix();
	}

	/** Looks that could kill. */
	private void stare() {
		if (mine.portrait == null || theirs.portrait == null) return;
		float in = Style.easeOut((t - TOTAL) / 20);
		if (RANDOM.nextFloat() > 0.35F + 0.6F * in) return;
		float x = W / 2, y = TOP + HIGH / 2;
		float[] a = mine.portrait.eye(true), b = theirs.portrait.eye(false);
		MogPortrait.bolt(d, a[0], a[1], x - 12, y, 3 + 5 * in, GREEN);
		MogPortrait.bolt(d, b[0], b[1], x + 12, y, 3 + 5 * in, GREEN);
		if (RANDOM.nextFloat() < 0.4F) burst(x, y, 3, 80, 0xFFFFFFFF, GREEN);
	}

	private void versus() {
		float x = W / 2, y = TOP + HIGH / 2, beat = EventView.calm() ? 1 : 1 + 0.06F * Math.max(0, Mth.sin(age * 5));
		if (t < VERDICT) d.at(x, y, 1.05F * beat * Style.easeBack((age - 0.25F) / 0.35F), () -> {
			for (int i = 0; i < 3; i++) {
				float r = 17 - 1.6F * i;
				d.g.pose().pushMatrix();
				d.g.pose().rotate(Mth.PI / 4);
				d.g.pose().scale(r / 12, r / 12);
				d.g.fill(-8, -8, 8, 8, i == 0 ? SHADE : i == 1 ? GREEN : BOARD);
				d.g.pose().popMatrix();
			}
			d.centered(Component.literal("VS").withStyle(net.minecraft.ChatFormatting.BOLD), 0.7F, -5, 1.35F, TEXT);
		});
	}

	// ------------------------------------------------------------------ scores

	private static String one(int tenths) {
		return tenths / 10 + "." + tenths % 10;
	}

	/** Mean of what has been revealed. */
	private int sofar(Side s) {
		int sum = 0, count = 0;
		for (int i = 0; i < MogStats.COUNT; i++) if (t >= FIRST + i * STEP + LAND) {
			sum += s.scores[i];
			count++;
		}
		return count == 0 ? 0 : Math.round((float) sum / count);
	}

	/** Runs through all kinds of numbers and gets closer and closer to the real one. */
	private int tumbling(int goal, float since, float length, int salt) {
		float share = Math.clamp(since / length, 0, 1);
		if (share >= 1) return goal;
		int beat = (int) (since / (1 + 3 * share));
		float noise = Mth.sin(beat * 12.9898F + salt * 78.233F) * 43758.547F;
		noise = (noise - Mth.floor(noise)) * 2 - 1;
		return Math.clamp(Math.round(goal * Style.easeOut(share * 1.6F) + noise * 38 * (1 - share)), 0, MogStats.BEST);
	}

	private static Component rating(int total) {
		return word("rating." + (total < 50 ? 0 : total < 60 ? 1 : total < 70 ? 2 : total < 80 ? 3 : total < 90 ? 4 : 5));
	}

	private float row(int i) {
		return alone() ? TOP + 42 + i * 24 : TABLE + 1 + i * 11.9F;
	}

	/** Two columns of bars with the names in the middle. */
	private void rows() {
		d.round(SIDE, TABLE - 1, W - 2 * SIDE, 7 * 11.9F + 2, 2, 0xFF0F1D27);
		for (int i = 0; i < MogStats.COUNT; i++) {
			float y = row(i), at = t - FIRST - i * STEP;
			boolean open = at >= 0, done = at >= LAND, now = open && at < STEP;
			int a = mine.scores[i], b = theirs.scores[i];
			d.round(W / 2 - 53, y, 106, 11, 2, now ? 0xFF1C4A2C : BOARD);
			d.fittedCentered(word("cat." + MogStats.CATEGORIES.get(i)), W / 2, y + 2, 0.88F, 98, now ? GREEN : open ? TEXT : GREY);
			value(a, i, at, SIDE + 4, y, false, done && a > b, done);
			value(b, i, at, W - SIDE - 4, y, true, done && b > a, done);
		}
	}

	/** @param x outer edge, there stands the number */
	private void value(int score, int i, float at, float x, float y, boolean mirrored, boolean ahead, boolean done) {
		int shown = at < 0 ? 0 : tumbling(score, at, LAND, i * 5 + (mirrored ? 40 : 0));
		float pop = done && !EventView.calm() ? 1 + 0.45F * (1 - Style.easeOut((at - LAND) / 7)) : 1, size = 0.95F * pop;
		Component text = Component.literal(at < 0 ? "-" : one(shown));
		int color = at < 0 ? 0xFF3C5060 : ahead ? GOLD : done ? 0xFFB9C8D1 : GREEN;
		float ty = y + 5.5F - 3.6F * size;
		if (mirrored) d.right(text, x, ty, size, color);
		else d.text(text, x, ty, size, color);
		float bar = 122, bx = mirrored ? x - 22 - bar : x + 22;
		bar(bx, y + 3, bar, 5, at < 0 ? 0 : shown / 100F, ahead ? GOLD : done ? 0xFF6D8796 : GREEN, mirrored, done ? 1 - Style.easeOut((at - LAND) / 9) : 0);
	}

	private void bar(float x, float y, float w, float h, float share, int color, boolean mirrored, float shine) {
		MogPortrait.fill(d, x - 0.5F, y - 0.5F, w + 1, h + 1, LINE);
		MogPortrait.fill(d, x, y, w, h, HOLE);
		float full = w * Math.clamp(share, 0, 1), fx = mirrored ? x + w - full : x;
		if (full <= 0) return;
		MogPortrait.fill(d, fx, y, full, h, color);
		MogPortrait.fill(d, fx, y, full, h * 0.35F, Style.alpha(0xFFFFFFFF, 0.22F));
		if (shine > 0) MogPortrait.fill(d, fx, y, full, h, Style.alpha(0xFFFFFFFF, 0.8F * shine));
		// Notches make every tenth easy to read.
		for (int i = 1; i < 10; i++) MogPortrait.fill(d, x + w * i / 10 - 0.25F, y, 0.5F, h, Style.alpha(SHADE, 0.5F));
	}

	/** Only one face: the categories one below the other. */
	private void list() {
		d.round(OTHER, TOP, WIDE, H - TOP - 27, 2, 0xFF0F1D27);
		boolean over = t >= VERDICT;
		d.text(word("total"), OTHER + 9, TOP + 9, 0.9F, GREY);
		if (over) d.fitted(rating(mine.total()), OTHER + 9, TOP + 21, 1.2F, WIDE - 70, GOLD);
		else d.fitted(word(t < FIRST ? "wait" : t < TOTAL ? "measuring" : "verdict"), OTHER + 9, TOP + 21, 0.9F, WIDE - 70, 0xFF5E7888);
		int total = t < FIRST ? 0 : t < TOTAL ? sofar(mine) : tumbling(mine.total(), t - TOTAL, VERDICT - TOTAL, 3);
		float pop = over && !EventView.calm() ? 1 + 0.4F * (1 - Style.easeOut((t - VERDICT) / 8)) : 1;
		d.right(Component.literal(t < FIRST + LAND ? "-" : one(total)), OTHER + WIDE - 9, TOP + 10 - 6 * (pop - 1), 2.6F * pop, over ? GOLD : GREEN);
		d.rect(OTHER + 6, TOP + 36, WIDE - 12, 1, EDGE);
		for (int i = 0; i < MogStats.COUNT; i++) {
			float y = row(i), at = t - FIRST - i * STEP;
			boolean open = at >= 0, done = at >= LAND, now = open && at < STEP;
			int score = mine.scores[i], shown = open ? tumbling(score, at, LAND, i * 5) : 0;
			if (now) d.round(OTHER + 4, y - 2, WIDE - 8, 22, 2, 0xFF163626);
			d.fitted(word("cat." + MogStats.CATEGORIES.get(i)), OTHER + 9, y + 1, 0.95F, 90, now ? GREEN : open ? TEXT : GREY);
			if (i == 0 && done) d.right(word(score < 45 ? "tilt.low" : score < 65 ? "tilt.neutral" : "tilt.positive"), OTHER + WIDE - 34, y + 2, 0.75F, score < 45 ? RED : score < 65 ? GOLD : GREEN);
			float size = done && !EventView.calm() ? 1.05F + 0.4F * (1 - Style.easeOut((at - LAND) / 7)) : 1.05F;
			d.right(Component.literal(open ? one(shown) : "-"), OTHER + WIDE - 9, y + 4.5F - 4 * size, size, !open ? 0xFF3C5060 : done && score >= 80 ? GOLD : done ? TEXT : GREEN);
			bar(OTHER + 9, y + 12, WIDE - 18, 5, shown / 100F, done && score >= 80 ? GOLD : done ? 0xFF6D8796 : GREEN, false, done ? 1 - Style.easeOut((at - LAND) / 9) : 0);
		}
	}

	private void bottom() {
		float y = H - 22, h = 15, w = duel() ? W - 2 * SIDE : W - 2 * SIDE - 112;
		boolean over = t >= VERDICT;
		float share = Math.clamp(t / VERDICT, 0, 1);
		int cue = cue();
		Component text = over ? alone() ? word("done") : word(won() ? duel() ? "end.win_player" : "end.win_mob" : "end.lose", theirs.name)
				: cue == MogPose.MEET ? word("wait") : cue == MogPose.TENSION ? word("verdict") : cue == MogPose.SCAN ? word("face") : word("analyse", word("cat." + MogStats.CATEGORIES.get(cue)));
		d.round(SIDE, y, w, h, 2, BOARD);
		float bx = SIDE + 2, bw = w - 4;
		int color = !over ? 0xFF14702A : alone() || won() ? 0xFF7A5A14 : 0xFF6A1F25;
		d.rect(bx, y + 2, bw, h - 4, HOLE);
		d.g.enableScissor((int) bx, (int) y + 2, (int) (bx + bw * share), (int) (y + h) - 2);
		d.rect(bx, y + 2, bw, h - 4, color);
		// Stripes that wander.
		float move = EventView.calm() ? 0 : age * 14 % 12;
		for (float sx = bx - 14 + move; sx < bx + bw * share + 12; sx += 12) {
			d.g.pose().pushMatrix();
			d.g.pose().translate(sx, y + h / 2);
			d.g.pose().rotate(0.6F);
			d.g.fill(-2, -14, 3, 14, 0x20FFFFFF);
			d.g.pose().popMatrix();
		}
		d.g.disableScissor();
		d.g.nextStratum();
		String percent = Math.round(share * 100) + "%";
		d.fitted(text, SIDE + 8, y + 4, 0.95F, w - 48, TEXT);
		if (!over) d.right(Component.literal(percent), SIDE + w - 7, y + 4, 0.95F, 0xFFB8FFC4);
		if (duel()) return;
		float x = W - SIDE - 106;
		float o = widget("skip", x, y, 106, h, b -> skip());
		boolean ready = !over || t > VERDICT + 12;
		d.round(x, y, 106, h, 2, Style.mix(BOARD, 0xFF27506A, ready ? o : 0));
		d.rect(x + 2, y + h - 2, 102, 1, Style.alpha(GREEN, 0.35F + 0.65F * o));
		d.fittedCentered(word(over ? "go_on" : "skip", Component.translatable("key.keyboard.space")), x + 53, y + 3.5F, 0.85F, 98, ready ? TEXT : GREY);
	}

	private void skip() {
		UiSounds.click();
		ClientMatch.send("event", "mog_skip", 0);
	}

	// ------------------------------------------------------------------ the loot

	private void choice() {
		float y = TABLE - 1, h = H - y - 7;
		d.round(SIDE, y, W - 2 * SIDE, h, 2, 0xFF0F1D27);
		if (battle.contains("picked")) {
			ItemStack loot = stack(battle, "loot");
			float in = Style.easeBack((EventView.now() - battle.getIntOr("picked", 0)) / 8);
			d.centered(loot.isEmpty() ? word("empty", won() ? theirs.name : mine.name) : word(won() ? "yours" : "gone_item", theirs.name), W / 2, y + 10, 1.1F, won() ? GOLD : RED);
			if (loot.isEmpty()) return;
			d.at(W / 2, y + 50, Math.max(0.01F, 2.6F * in), () -> {
				d.g.item(loot, -8, -8);
				d.g.itemDecorations(font, loot, -8, -8);
			});
			d.fittedCentered(loot.getHoverName(), W / 2, y + 80, 1.1F, 300, TEXT);
			return;
		}
		float left = Math.max(0, battle.getIntOr("until", 0) - EventView.now());
		d.rect(SIDE + 4, y + h - 5, W - 2 * SIDE - 8, 2, HOLE);
		MogPortrait.fill(d, SIDE + 4, y + h - 5, (W - 2 * SIDE - 8) * Math.clamp(left / THINK, 0, 1), 2, left < 100 ? RED : GREEN);
		if (!won()) {
			d.fittedCentered(word("chooses", theirs.name), W / 2, y + 34, 1.3F, 380, TEXT);
			d.centered(Component.literal(".".repeat(1 + (int) (age * 3) % 3)), W / 2, y + 50, 1.6F, GREY);
			return;
		}
		ListTag list = battle.getListOrEmpty("loot_from");
		d.fittedCentered(word("choose", theirs.name), W / 2, y + 5, 1.05F, 380, GOLD);
		float cell = 24, gx = W / 2 - 7 * cell, gy = y + 18;
		for (int i = 0; i < 42; i++) {
			float x = gx + i % 14 * cell, cy = gy + i / 14 * cell;
			if (i >= list.size()) {
				d.rect(x + 0.5F, cy + 0.5F, cell - 1, cell - 1, HOLE);
				continue;
			}
			CompoundTag entry = (CompoundTag) list.get(i);
			int slot = entry.getIntOr("slot", -1);
			ItemStack stack = stack(entry, "item");
			float o = widget("slot_" + slot, x, cy, cell, cell, b -> {
				if (chosen >= 0) return;
				chosen = slot;
				play(Sounds.GAMBLE_INSERT, 1, 0.8F);
				ClientMatch.send("event", "mog_pick", slot);
			});
			d.rect(x + 0.5F, cy + 0.5F, cell - 1, cell - 1, Style.mix(HOLE, 0xFF6B5320, chosen == slot ? 1 : o));
			d.at(x + cell / 2, cy + cell / 2, 1 + 0.18F * o, () -> {
				d.g.item(stack, -8, -8);
				d.g.itemDecorations(font, stack, -8, -8);
			});
			if (o > 0.5F) d.g.setTooltipForNextFrame(font, stack, d.g.mouseX(), d.g.mouseY());
		}
	}

	private ItemStack stack(CompoundTag tag, String key) {
		return tag.read(key, ItemStack.CODEC, minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
	}

	// ------------------------------------------------------------------ show

	private void flash() {
		float f = (Util.getMillis() - flashed) / 350F;
		if (f < 1 && !EventView.calm()) d.rect(0, 29, W, H - 29, Style.alpha(0xFFFFF4D0, 0.55F * (1 - f) * (1 - f)));
	}

	private void burst(float x, float y, int count, float speed, int... colors) {
		if (EventView.calm()) count /= 4;
		for (int i = 0; i < count; i++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2;
			float v = speed * (0.25F + 0.75F * RANDOM.nextFloat());
			bits.add(new Bit(x, y, (float) Math.cos(angle) * v, (float) Math.sin(angle) * v - speed * 0.3F, 0.6F + RANDOM.nextFloat(), 1.2F + 2 * RANDOM.nextFloat(), colors[RANDOM.nextInt(colors.length)]));
		}
	}

	private void bits() {
		// It rains confetti on the winner.
		if (t > VERDICT + 6 && t < OVER && (!alone() || mine.total() >= 50) && !EventView.calm() && RANDOM.nextFloat() < step() * 40) {
			Side best = alone() || won() ? mine : theirs;
			int[] colors = {GOLD, GREEN, 0xFFFFFFFF, 0xFF4DB8FF, 0xFFFF6BD0};
			bits.add(new Bit(best.x + RANDOM.nextFloat() * WIDE, TOP + 2, RANDOM.nextFloat() * 20 - 10, 25, 1.8F, 2 + RANDOM.nextFloat(), colors[RANDOM.nextInt(colors.length)]));
		}
		bits.removeIf(b -> b.age >= b.life);
		for (Bit b : bits) {
			b.age += step();
			b.vy += 90 * step() * (b.life > 1.7F ? 0.2F : 1);
			b.x += b.vx * step();
			b.y += b.vy * step();
			float f = b.age / b.life;
			if (b.x < 1 || b.x > W - 1 || b.y < 1 || b.y > H - 2) continue;
			d.g.pose().pushMatrix();
			d.g.pose().translate(b.x, b.y);
			d.g.pose().rotate(b.spin + b.age * 5);
			d.g.pose().scale(b.size * (1 - 0.5F * f), b.size * (1 - 0.5F * f) * 0.7F);
			d.g.pose().translate(-0.5F, -0.5F);
			d.g.fill(0, 0, 1, 1, Style.alpha(b.color, 1 - f * f));
			d.g.pose().popMatrix();
		}
	}

	// ------------------------------------------------------------------ mouse and keys

	private Side side(double x, double y) {
		float tx = (float) (x - left) / scale, ty = (float) (y - top) / scale, high = alone() ? H - TOP - 27 : HIGH;
		if (ty < TOP || ty > TOP + high) return null;
		if (tx >= SIDE && tx < SIDE + WIDE) return mine;
		return !alone() && tx >= OTHER && tx < OTHER + WIDE ? theirs : null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		Side side = side(event.x(), event.y());
		if (side != null && side.portrait != null) {
			dragged = side;
			if (doubleClick) side.portrait.straighten();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragged == null || dragged.portrait == null) return super.mouseDragged(event, dx, dy);
		dragged.portrait.dragYaw += (float) dx * 1.1F / scale;
		dragged.portrait.dragPitch = Math.clamp(dragged.portrait.dragPitch + (float) dy * 0.9F / scale, -70, 70);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragged = null;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		Side side = side(x, y);
		if (side == null || side.portrait == null) return false;
		side.portrait.closer = Math.clamp(side.portrait.closer * (float) Math.pow(1.12, dy), 0.35F, 2.4F);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!duel() && (event.isEscape() || minecraft.options.keyJump.matches(event) || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_SPACE || Keys.SKILL.matches(event) && t > VERDICT + 12)) {
			skip();
			return true;
		}
		return super.keyPressed(event);
	}
}
