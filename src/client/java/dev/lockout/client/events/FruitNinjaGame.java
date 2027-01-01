package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Swing the mouse through everything that flies, except for the TNT. */
final class FruitNinjaGame {
	private static final List<String> FOOD = List.of("apple", "melon_slice", "sweet_berries", "golden_apple", "carrot", "pumpkin", "beetroot", "glow_berries", "chorus_fruit", "cake", "bread", "potato");
	private static final int[] JUICE = {0xFFE23B3B, 0xFFFF5964, 0xFFC4203A, 0xFFFFD23C, 0xFFFF9A2E, 0xFFFF8A1E, 0xFFA8284A, 0xFFFFB040, 0xFFB47AE0, 0xFFF4EFE3, 0xFFD9A860, 0xFFE8D28A};
	private static final float GRAVITY = 330;

	private static final class Flying {
		String item;
		int juice;
		float x, y, vx, vy, turn, spin, size;
		boolean bomb;
	}

	/** Halves, drops and numbers. */
	private static final class Rest {
		String item;
		String text;
		int color;
		int half;
		float x, y, vx, vy, size, age, life;
	}

	private record Point(float x, float y, long at) {
	}

	private static final List<Flying> FLYING = new ArrayList<>();
	private static final List<Rest> RESTS = new ArrayList<>();
	private static final ArrayDeque<Point> BLADE = new ArrayDeque<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static float x, y;
	private static float lastX, lastY;
	private static float wait;
	private static long last;
	private static long lastCut;
	private static int combo;
	private static int score;
	private static int cutNow;
	private static float boom;
	private static int begin = -1;

	private FruitNinjaGame() {
	}

	static void clear() {
		FLYING.clear();
		RESTS.clear();
		BLADE.clear();
		begin = -1;
	}

	static void move(double dx, double dy) {
		float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
		x += (float) dx * 1.6F / scale * 2;
		y += (float) dy * 1.6F / scale * 2;
	}

	static void draw(Draw d, EventView.Live live) {
		long now = Util.getMillis();
		if (begin != live.begin()) {
			clear();
			begin = live.begin();
			x = lastX = d.width() / 2F;
			y = lastY = d.height() / 2F;
			score = combo = 0;
			wait = 0.6F;
			boom = 0;
			last = now;
		}
		float seconds = Math.min(0.1F, (now - last) / 1000F);
		last = now;
		x = Math.clamp(x, 0, d.width());
		y = Math.clamp(y, 0, d.height());
		step(d, live, seconds, now);

		d.rect(0, 0, d.width(), d.height(), 0x70100C14);
		for (Rest r : RESTS) if (r.item == null && r.text == null) {
			float s = r.size * (1 - r.age / r.life);
			d.rect(r.x - s / 2, r.y - s / 2, s, s, Style.alpha(r.color, 1 - r.age / r.life));
		}
		for (Flying f : FLYING) {
			d.g.pose().pushMatrix();
			d.g.pose().translate(f.x, f.y);
			d.g.pose().rotate(f.turn);
			d.item(f.bomb ? "tnt" : f.item, 0, 0, f.size);
			d.g.pose().popMatrix();
			if (f.bomb && now / 90 % 2 == 0) d.rect(f.x - 1.5F, f.y - f.size * 0.62F, 3, 3, 0xFFFFE27A);
		}
		for (Rest r : RESTS) if (r.item != null) {
			float s = r.size / 2;
			int left = Math.round(r.half < 0 ? r.x - s : r.x), right = Math.round(r.half < 0 ? r.x : r.x + s);
			d.g.enableScissor(left, Math.round(r.y - s), right, Math.round(r.y + s));
			d.item(r.item, r.x, r.y, r.size);
			d.g.disableScissor();
		}
		blade(d, now);
		for (Rest r : RESTS) if (r.text != null) d.centeredShadowed(Component.literal(r.text), r.x, r.y, 1.3F, Style.alpha(r.color, Math.max(0.05F, 1 - r.age / r.life)));

		// Hearts top right: what is left for the rest of the run.
		var player = Minecraft.getInstance().player;
		int hearts = Math.round(player.getMaxHealth() / 2);
		for (int i = 0; i < hearts; i++) {
			float hx = d.width() - 12 - i % 10 * 11, hy = 34 + i / 10 * 11;
			d.centeredShadowed(Component.literal("❤"), hx, hy - 4 + (boom > 0 ? RANDOM.nextFloat() * 3 : 0), 1.2F, 0xFFFF3B4E);
		}
		d.centeredShadowed(Component.literal(Integer.toString(score)), d.width() / 2F, 24, 2.6F, Style.GOLD);
		d.centeredShadowed(Component.translatable("event.lockout.fruit_ninja.cut"), d.width() / 2F, 48, 0.8F, Style.WARM);
		if (boom > 0) {
			d.rect(0, 0, d.width(), d.height(), Style.alpha(0xFFFFF0D0, boom * (EventView.calm() ? 0.25F : 0.85F)));
			d.centeredShadowed(Component.translatable("event.lockout.fruit_ninja.boom"), d.width() / 2F, d.height() * 0.4F, 2, 0xFFFF4D5E);
		}
	}

	private static void step(Draw d, EventView.Live live, float seconds, long now) {
		boom = Math.max(0, boom - seconds * 1.6F);
		wait -= seconds;
		if (wait <= 0 && live.left() > 50) {
			float done = 1 - live.left() / (live.def().seconds() * 20F);
			int count = 1 + RANDOM.nextInt(2 + (int) (done * 3));
			for (int i = 0; i < count; i++) toss(d, RANDOM.nextFloat() < 0.16F + 0.12F * done);
			wait = 1.15F - 0.45F * done + RANDOM.nextFloat() * 0.35F;
			UiSounds.play(SoundEvents.WITCH_THROW, 0.8F + RANDOM.nextFloat() * 0.4F, 0.5F);
		}
		for (Iterator<Flying> it = FLYING.iterator(); it.hasNext(); ) {
			Flying f = it.next();
			f.x += f.vx * seconds;
			f.y += f.vy * seconds;
			f.vy += GRAVITY * seconds;
			f.turn += f.spin * seconds;
			if (f.vy > 0 && f.y > d.height() + 30) it.remove();
		}
		for (Iterator<Rest> it = RESTS.iterator(); it.hasNext(); ) {
			Rest r = it.next();
			r.age += seconds;
			r.x += r.vx * seconds;
			r.y += r.vy * seconds;
			if (r.text == null) r.vy += GRAVITY * seconds;
			if (r.age > r.life) it.remove();
		}
		float way = Mth.sqrt((x - lastX) * (x - lastX) + (y - lastY) * (y - lastY));
		if (way > 0.3F) BLADE.add(new Point(x, y, now));
		while (!BLADE.isEmpty() && now - BLADE.peek().at > 170) BLADE.poll();
		// A resting blade cuts nothing.
		if (way > 1.2F || way / Math.max(0.001F, seconds) > 160) {
			Flying bomb = null;
			for (Iterator<Flying> it = FLYING.iterator(); bomb == null && it.hasNext(); ) {
				Flying f = it.next();
				if (distance(f.x, f.y) > f.size * 0.55F) continue;
				it.remove();
				if (f.bomb) bomb = f;
				else cut(f, now);
			}
			// It sweeps everything off the screen, so nobody may be walking through the list any more.
			if (bomb != null) explode(bomb);
		}
		lastX = x;
		lastY = y;
		if (cutNow > 0) ClientMatch.send("event", "slice", cutNow);
		cutNow = 0;
	}

	private static void toss(Draw d, boolean bomb) {
		Flying f = new Flying();
		f.bomb = bomb;
		int what = RANDOM.nextInt(FOOD.size());
		f.item = FOOD.get(what);
		f.juice = JUICE[what];
		f.size = bomb ? 30 : 32;
		f.x = d.width() * (0.15F + RANDOM.nextFloat() * 0.7F);
		f.y = d.height() + 20;
		float height = d.height() * (0.55F + RANDOM.nextFloat() * 0.33F);
		f.vy = -Mth.sqrt(2 * GRAVITY * height);
		f.vx = (d.width() / 2F - f.x) * (0.1F + RANDOM.nextFloat() * 0.35F);
		f.spin = (RANDOM.nextFloat() - 0.5F) * 6;
		FLYING.add(f);
	}

	/** From a flying thing to the way the blade took since the last picture. */
	private static float distance(float px, float py) {
		float dx = x - lastX, dy = y - lastY;
		float t = Math.clamp(((px - lastX) * dx + (py - lastY) * dy) / Math.max(0.0001F, dx * dx + dy * dy), 0, 1);
		return Mth.sqrt(Mth.square(px - lastX - dx * t) + Mth.square(py - lastY - dy * t));
	}

	private static void cut(Flying f, long now) {
		combo = now - lastCut < 380 ? combo + 1 : 1;
		lastCut = now;
		int points = combo >= 3 ? 2 : 1;
		score += points;
		cutNow += points;
		for (int half = -1; half <= 1; half += 2) {
			Rest r = rest(f, 1.2F);
			r.item = f.item;
			r.half = half;
			r.size = f.size;
			r.vx = f.vx + half * 60;
			r.vy = Math.min(f.vy, 0) * 0.4F - 40;
		}
		for (int i = 0; i < 16; i++) {
			Rest r = rest(f, 0.4F + RANDOM.nextFloat() * 0.5F);
			r.color = Style.mix(f.juice, 0xFFFFFFFF, RANDOM.nextFloat() * 0.3F);
			r.size = 3 + RANDOM.nextFloat() * 5;
			r.vx = (float) RANDOM.nextGaussian() * 90 + (x - lastX) * 4;
			r.vy = (float) RANDOM.nextGaussian() * 90 - 30;
		}
		if (combo >= 3) {
			Rest r = rest(f, 0.9F);
			r.text = combo + "x";
			r.color = 0xFFFFC83D;
			r.vy = -40;
		}
		UiSounds.play(SoundEvents.PLAYER_ATTACK_SWEEP, 1.1F + Math.min(0.8F, combo * 0.12F), 0.6F);
		UiSounds.play(SoundEvents.SLIME_SQUISH_SMALL, 1.3F, 0.7F);
	}

	private static Rest rest(Flying f, float life) {
		Rest r = new Rest();
		r.x = f.x;
		r.y = f.y;
		r.life = life;
		RESTS.add(r);
		return r;
	}

	private static void explode(Flying f) {
		boom = 1;
		combo = 0;
		EventCamera.shake(1);
		FLYING.clear();
		wait = 1.6F;
		for (int i = 0; i < 40; i++) {
			Rest r = rest(f, 0.5F + RANDOM.nextFloat() * 0.6F);
			r.color = i % 3 == 0 ? 0xFF4A4A4A : i % 3 == 1 ? 0xFFFF8A2A : 0xFFFFE27A;
			r.size = 4 + RANDOM.nextFloat() * 9;
			r.vx = (float) RANDOM.nextGaussian() * 190;
			r.vy = (float) RANDOM.nextGaussian() * 190;
		}
		UiSounds.play(SoundEvents.GENERIC_EXPLODE.value(), 1.1F, 1);
		ClientMatch.send("event", "bomb", 0);
	}

	private static void blade(Draw d, long now) {
		Point before = null;
		for (Point p : BLADE) {
			if (before != null) {
				float dx = p.x - before.x, dy = p.y - before.y;
				float length = Mth.sqrt(dx * dx + dy * dy);
				float w = 5 * (1 - (now - p.at) / 170F) + 0.6F;
				d.g.pose().pushMatrix();
				d.g.pose().translate(before.x, before.y);
				d.g.pose().rotate((float) Mth.atan2(dy, dx));
				d.g.pose().scale(1 / 8F, 1 / 8F);
				d.g.fill(0, Math.round(-w * 8), Math.round((length + 1) * 8), Math.round(w * 8), 0x5060C8FF);
				d.g.fill(0, Math.round(-w * 4), Math.round((length + 1) * 8), Math.round(w * 4), 0xFFF4FBFF);
				d.g.pose().popMatrix();
			}
			before = p;
		}
		d.rect(x - 1.5F, y - 1.5F, 3, 3, 0xFFFFFFFF);
	}
}
