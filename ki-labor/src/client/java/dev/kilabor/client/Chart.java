package dev.kilabor.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/** A line chart. The mouse shows the values at every place. */
final class Chart {
	/** @param xs ascending */
	record Line(String name, int color, float[] xs, float[] ys) {
	}

	private Chart() {
	}

	/** @param high top of the axis, or 0 to let the values decide */
	static void draw(Table t, List<Line> lines, float x, float y, float w, float h, float low, float high, DoubleFunction<String> value, DoubleFunction<String> place) {
		Pen d = t.d;
		List<Line> full = new ArrayList<>();
		for (Line l : lines) if (l.xs.length > 0) full.add(l);
		boolean legend = lines.size() > 1;
		if (legend) {
			float lx = x;
			for (Line l : lines) {
				float lw = d.width(l.name, 0.75F) + 14;
				if (lx + lw > x + w) break;
				d.rect(lx, y + 2.5F, 7, 2, l.color);
				d.text(l.name, lx + 9, y, 0.75F, Look.TEXT);
				lx += lw;
			}
			y += 11;
			h -= 11;
		}
		float min = Float.MAX_VALUE, max = -Float.MAX_VALUE, from = Float.MAX_VALUE, to = -Float.MAX_VALUE;
		for (Line l : full) {
			from = Math.min(from, l.xs[0]);
			to = Math.max(to, l.xs[l.xs.length - 1]);
			for (float v : l.ys) {
				min = Math.min(min, v);
				max = Math.max(max, v);
			}
		}
		if (full.isEmpty() || to <= from) {
			d.rect(x, y + h - 9, w, 0.5F, Look.GRID);
			d.centered("Noch keine Daten, starte das Training", x + w / 2, y + h / 2 - 8, 0.8F, Look.GREY);
			return;
		}
		if (high > low) {
			min = low;
			max = high;
		} else {
			double[] nice = nice(Math.min(min, low), max);
			min = (float) nice[0];
			max = (float) nice[1];
		}
		float axis = 0;
		for (int i = 0; i <= 4; i++) axis = Math.max(axis, d.width(value.apply(min + (max - min) * i / 4), 0.65F));
		float px = x + axis + 4, pw = w - axis - 8, py = y + 3, ph = h - 14;
		for (int i = 0; i <= 4; i += h < 60 ? 2 : 1) {
			float gy = py + ph - ph * i / 4;
			d.rect(px, gy, pw, 0.5F, i == 0 ? 0xFF3A5060 : Look.GRID);
			d.right(value.apply(min + (max - min) * i / 4), px - 3, gy - 2.5F, 0.65F, Look.GREY);
		}
		d.text(place.apply(from), px, py + ph + 4, 0.65F, Look.GREY);
		d.right(place.apply(to), px + pw, py + ph + 4, 0.65F, Look.GREY);
		float show = Look.out(t.age * 2);
		for (Line l : full) {
			int n = l.xs.length, step = Math.max(1, n / Math.max(1, (int) (pw * t.scale)));
			float ox = 0, oy = 0;
			for (int i = 0; i < n; i += step) {
				if (i + step >= n) i = n - 1;
				float cx = px + pw * (l.xs[i] - from) / (to - from), cy = py + ph - ph * Math.clamp((l.ys[i] - min) / (max - min), 0, 1);
				if (cx > px + pw * show + 0.01F) break;
				if (i > 0) d.line(ox, oy, cx, cy, 1.3F, l.color);
				else if (n == 1) d.dot(cx, cy, 2, l.color);
				ox = cx;
				oy = cy;
			}
			if (show >= 1) d.dot(ox, oy, 1.6F, l.color);
		}
		if (!t.inside(px - 2, py - 2, pw + 4, ph + 6)) return;
		float at = from + (to - from) * Math.clamp((t.mx() - px) / pw, 0, 1);
		float snap = at;
		float best = Float.MAX_VALUE;
		for (Line l : full) for (float v : l.xs) if (Math.abs(v - at) < best) {
			best = Math.abs(v - at);
			snap = v;
		}
		float sx = px + pw * (snap - from) / (to - from);
		d.rect(sx - 0.25F, py, 0.5F, ph, 0xFF6F8796);
		List<String> tip = new ArrayList<>();
		tip.add(place.apply(snap));
		for (Line l : full) {
			int k = 0;
			for (int i = 0; i < l.xs.length; i++) if (l.xs[i] <= snap) k = i;
			if (l.xs[k] > snap) continue;
			float cy = py + ph - ph * Math.clamp((l.ys[k] - min) / (max - min), 0, 1);
			d.dot(sx, cy, 3, Look.BOARD);
			d.dot(sx, cy, 2, l.color);
			tip.add((legend ? l.name + ": " : "") + value.apply(l.ys[k]));
		}
		t.tip(tip.toArray(new String[0]));
	}

	private static double[] nice(double min, double max) {
		if (max <= min) max = min + 1;
		double raw = (max - min) / 4, unit = Math.pow(10, Math.floor(Math.log10(raw))), f = raw / unit, step = (f <= 1 ? 1 : f <= 2 ? 2 : f <= 2.5 ? 2.5 : f <= 5 ? 5 : 10) * unit, low = Math.floor(min / step) * step;
		while (low + 4 * step < max) {
			step *= 2;
			low = Math.floor(min / step) * step;
		}
		return new double[]{low, low + 4 * step};
	}

	/** Averages neighbours, so that the direction is easier to see than the noise. */
	static float[] smooth(float[] v, int r) {
		float[] out = new float[v.length];
		for (int i = 0; i < v.length; i++) {
			float sum = 0;
			int n = 0;
			for (int k = Math.max(0, i - r); k <= Math.min(v.length - 1, i + r); k++, n++) sum += v[k];
			out[i] = sum / n;
		}
		return out;
	}
}
