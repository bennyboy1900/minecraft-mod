package dev.kilabor.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kilabor.mc.Bag;
import dev.kilabor.mc.Live;
import dev.kilabor.mc.Session;
import dev.kilabor.play.Genes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** What a bot carries, while he goes on carrying it. */
final class Pockets extends Table {
	private static final float PW = 260, PH = 172, CELL = 21;
	private static final String[] PARTS = {"Helm", "Brustpanzer", "Hose", "Schuhe"};
	/** Nobody can recognize more than that from so far away. */
	private static final double FAR = 96;
	private static volatile Bag bag;
	private static volatile int of = -1;
	private int at, wait;

	private Pockets(int at) {
		super("Inventar");
		this.at = at;
		load();
	}

	static void show(int at) {
		bag = null;
		of = -1;
		Sound.click();
		Minecraft.getInstance().gui.setScreen(new Pockets(at));
	}

	private void load() {
		int which = at;
		Order.here(p -> {
			bag = Live.bag(which);
			of = which;
		});
	}

	/** The bot at this place of the picture, both from 0 to 1. @return his place in the list, or -1 */
	static int under(Minecraft client, float x, float y) {
		var camera = client.gameRenderer.mainCamera();
		Vec3 eye = camera.position();
		List<Session.View> all = Live.views;
		float px = x * 2 - 1, py = 1 - y * 2;
		int best = -1;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < all.size(); i++) {
			Session.View v = all.get(i);
			Entity e = v.entity() < 0 || client.level == null ? null : client.level.getEntity(v.entity());
			if (e == null || e.isInvisible()) continue;
			double far = e.position().distanceTo(eye);
			if (far > FAR || Follow.inside(e)) continue;
			AABB b = e.getBoundingBox().inflate(0.15, 0.1, 0.15);
			double x0 = 9, x1 = -9, y0 = 9, y1 = -9;
			for (int c = 0; c < 8; c++) {
				Vec3 p = new Vec3((c & 1) == 0 ? b.minX : b.maxX, (c & 2) == 0 ? b.minY : b.maxY, (c & 4) == 0 ? b.minZ : b.maxZ);
				if (p.subtract(eye).dot(new Vec3(camera.forwardVector())) < 0.05) continue;
				Vec3 s = client.gameRenderer.projectPointToScreen(p);
				x0 = Math.min(x0, s.x);
				x1 = Math.max(x1, s.x);
				y0 = Math.min(y0, s.y);
				y1 = Math.max(y1, s.y);
			}
			// From far away he is only a few dots high.
			double slack = Follow.bot() < 0 ? 0.06 : 0.02;
			if (px < x0 - slack || px > x1 + slack || py < y0 - slack || py > y1 + slack) continue;
			boolean hidden = client.level.clip(new ClipContext(eye, e.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player)).getType() != HitResult.Type.MISS;
			if (hidden) far += 1000;
			if (far >= least) continue;
			least = far;
			best = i;
		}
		return best;
	}

	@Override
	public void tick() {
		super.tick();
		if (++wait % 3 == 0) load();
	}

	@Override
	void paint() {
		scale = Math.min(Math.min(width / (PW + 20), height / (PH + 20)), 2);
		left = (width - PW * scale) / 2;
		top = (height - PH * scale) / 2;
		d.at(left, top, scale, () -> {
			d.round(-3, -3, PW + 6, PH + 6, 4, 0xFF05090D);
			d.round(-2, -2, PW + 4, PH + 4, 4, Look.EDGE);
			d.round(0, 0, PW, PH, 3, Look.BACK);
			table();
		});
	}

	@Override
	void table() {
		if (!Order.host() || Live.views.isEmpty()) {
			onClose();
			return;
		}
		int n = Live.views.size();
		Bag b = of == at ? bag : null;
		button("x", "×", PW - 20, 6, 14, 14, this::onClose, "Esc");
		if (n > 1) {
			button("last", "‹", PW - 54, 6, 14, 14, () -> turn(-1), "Der Bot davor (Pfeiltaste links)");
			button("next", "›", PW - 38, 6, 14, 14, () -> turn(1), "Der nächste Bot (Pfeiltaste rechts)");
		}
		if (b == null) {
			d.centered(of == at ? "Der ist nicht mehr da" : "…", PW / 2, PH / 2, 1, Look.GREY);
			return;
		}
		float name = Math.min(110, d.width(b.name(), 1.2F));
		d.fitted(b.name(), 9, 8, 1.2F, 112, 0xFFFFFFFF);
		if (b.level() >= 0) d.text(Genes.HANDS[b.level()], 15 + name, 10.5F, 0.8F, RacePage.HAND[b.level()]);
		d.fitted(b.end() ? "ist gerade nicht in der Welt" : b.doing(), 9, 22, 0.8F, PW - 18, Look.GREY);

		float y = 36;
		gauge("heart", "Leben", b.health(), b.full(), 9, y, b.food() < 0 ? PW - 18 : 113, Look.RED);
		if (b.food() >= 0) gauge("food", "Hunger", b.food(), 20, 130, y, 113, Look.GOLD);

		y = 54;
		for (int i = 0; i < 4; i++) cell("worn" + i, b.worn().get(i), 9, y + i * CELL, false, PARTS[i]);
		cell("main", b.main(), 9 + CELL + 2, y, true, "In der Hand");
		cell("off", b.off(), 9 + CELL + 2, y + CELL, false, "Zweite Hand");
		float x = PW - 9 - 9 * CELL;
		if (b.items() == null) {
			board(x, y, 9 * CELL - 1, 4 * CELL - 1);
			d.wrapped("In Aufnahmen sieht man nur, was er in den Händen hält und anhat. Die Taschen gibt es nur live im Training.", x + 8, y + 24, 0.85F, 9 * CELL - 17, Look.GREY);
		} else {
			boolean held = false;
			for (int i = 0; i < Bag.SIZE; i++) {
				ItemStack s = i < b.items().size() ? b.items().get(i) : ItemStack.EMPTY;
				boolean now = !held && !s.isEmpty() && ItemStack.isSameItemSameComponents(s, b.main());
				held |= now;
				cell("item" + i, s, x + i % 9 * CELL, y + i / 9 * CELL, now, null);
			}
		}
		int full = b.items() == null ? 0 : b.items().size();
		if (b.items() != null) d.text(full == 0 ? "Seine Taschen sind leer" : full + " von " + Bag.SIZE + " Plätzen belegt", x, y + 4 * CELL + 6, 0.8F, Look.GREY);
		if (Live.staged() && Follow.bot() != at) button("watch", "Ihm zuschauen", PW - 79, PH - 20, 70, 14, () -> {
			Follow.director = false;
			Follow.start(at);
			Follow.deck = true;
			onClose();
		});
	}

	private void gauge(String id, String label, float value, float full, float x, float y, float w, int color) {
		String text = Look.one(Math.max(0, value) / 2) + " / " + Math.round(full / 2);
		d.text(label, x, y, 0.8F, Look.GREY);
		d.right(text, x + w, y, 0.8F, Look.TEXT);
		d.bar(x, y + 9, w, 4, glide(id, Math.max(0, value) / full), color);
	}

	private void cell(String id, ItemStack s, float x, float y, boolean now, String what) {
		float w = CELL - 1, o = spot(id, x, y, w, w, by -> {
		});
		d.round(x, y, w, w, 2, now ? Look.GREEN : Look.EDGE);
		d.round(x + 1, y + 1, w - 2, w - 2, 1, Look.mix(Look.HOLE, Look.HOVER, o));
		if (!s.isEmpty()) d.stack(s, x + w / 2, y + w / 2, 15);
		if (o <= 0 || !inside(x, y, w, w)) return;
		if (s.isEmpty()) {
			if (what != null) tip(what + ": nichts");
			return;
		}
		String title = s.getHoverName().getString() + (s.getCount() > 1 ? " × " + s.getCount() : "");
		String wear = s.isDamageableItem() ? "Haltbarkeit: " + (s.getMaxDamage() - s.getDamageValue()) + " von " + s.getMaxDamage() : null;
		if (what != null && wear != null) tip(title, what, wear);
		else if (what != null || wear != null) tip(title, what != null ? what : wear);
		else tip(title);
	}

	private void turn(int by) {
		int n = Live.views.size();
		if (n == 0) return;
		at = Math.floorMod(at + by, n);
		load();
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.key() == InputConstants.KEY_RIGHT) turn(1);
		else if (e.key() == InputConstants.KEY_LEFT) turn(-1);
		else if (minecraft.options.keyInventory.matches(e)) onClose();
		else return super.keyPressed(e);
		return true;
	}

	@Override
	public void onClose() {
		if (Follow.deck && Live.staged()) Deck.show();
		else minecraft.gui.setScreen(null);
	}
}
