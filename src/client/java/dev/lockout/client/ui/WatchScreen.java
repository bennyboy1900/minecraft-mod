package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.hud.SwapHud;
import dev.lockout.core.RewardDef;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** For those who watch a Death Swap: what everybody can choose from, took and has. */
public class WatchScreen extends BaseScreen {
	private static final float ROW = 62;
	private static final float TOP = 36;
	private float scroll;
	private float shownScroll;

	public WatchScreen() {
		super(Component.translatable("lockout.swap.watch"));
	}

	private static List<RewardDef> abilities(CompoundTag player, String key) {
		return player.getListOrEmpty(key).stream().map(t -> Lockout.data().rewards.get(t.asString().orElse(""))).filter(r -> r != null).toList();
	}

	@Override
	protected void draw() {
		d.centered(title, width / 2F, 14, 1.6F, Style.GOLD);
		List<CompoundTag> players = SwapHud.swap().getListOrEmpty("watch").stream().map(t -> (CompoundTag) t).toList();
		float w = Math.min(460, width - 20F);
		float x = (width - w) / 2;
		float end = height - 32F;
		float view = end - TOP;
		float high = players.size() * ROW;
		scroll = Math.clamp(scroll, 0, Math.max(0, high - view));
		shownScroll += (scroll - shownScroll) * 0.35F;
		if (Math.abs(scroll - shownScroll) < 0.3F) shownScroll = scroll;
		float y = TOP + Math.max(0, (view - high) / 2) - shownScroll;
		boolean inside = d.g.mouseY() >= TOP && d.g.mouseY() < end;
		d.g.enableScissor((int) x, (int) TOP, (int) (x + w) + 6, (int) end);
		for (CompoundTag player : players) {
			if (y + ROW > TOP && y < end) row(player, x, y, w, ROW - 5, inside);
			y += ROW;
		}
		d.g.disableScissor();
		if (high > view) {
			d.rect(x + w + 2, TOP, 2, view, Style.INK);
			d.rect(x + w + 2, TOP + view * shownScroll / high, 2, view * view / high, Style.GOLD);
		}
		button("back", Component.translatable("gui.back"), width / 2F - 50, height - 25F, 100, 18, Style.LINE, this::onClose);
	}

	private void row(CompoundTag player, float x, float y, float w, float h, boolean inside) {
		String name = player.getStringOr("name", "?");
		String took = player.getStringOr("took", "");
		List<RewardDef> offer = abilities(player, "offer");
		List<RewardDef> has = abilities(player, "has");
		int lives = player.getIntOr("lives", 0);
		d.rect(x, y, w, h, Style.PANEL);
		d.rect(x, y, 3, h, ClientMatch.teamColor(player.getIntOr("team", -1)));

		int slots = Math.max(has.size(), SwapHud.swap().getIntOr("slots", 3));
		float side = Math.max(52, slots * 19 + 9);
		float left = w - side - 8;
		d.fitted(Component.literal(name), x + 9, y + 5, 1, left * 0.4F, Style.WARM);
		float after = x + 9 + Math.min(left * 0.4F, d.font.width(name)) + 10;
		if (lives > 0) {
			d.item("totem_of_undying", after, y + 9, 10);
			d.text(Component.literal(Integer.toString(lives)), after + 7, y + 5, 0.9F, lives == 1 ? Style.BAD : Style.WARM);
		}
		RewardDef taken = Lockout.data().rewards.get(took);
		if (!offer.isEmpty()) {
			Component state = taken == null ? Component.translatable("lockout.swap.watch_choosing") : Component.translatable("lockout.swap.watch_took", Texts.reward(took));
			float room = x + left - after - 20;
			d.right(state, x + left, y + 5, d.fit(state, 0.85F, room), taken == null ? Style.GOLD : Style.GOOD);
		} else {
			d.fittedCentered(Component.translatable("lockout.swap.watch_none"), x + 6 + left / 2, y + 31, 0.85F, left - 10, Style.MUTED);
		}

		float cw = (left - 6) / 3;
		for (int i = 0; i < offer.size(); i++) {
			RewardDef def = offer.get(i);
			boolean picked = def == taken;
			boolean passed = taken != null && !picked;
			float cx = x + 8 + i * cw;
			float over = inside ? tip(name + i, def, cx, y + 18, cw - 4, 33) : 0;
			d.card(cx, y + 18, cw - 4, 33, over, Texts.color(def), passed ? 0.45F : 1);
			if (picked) d.frame(cx, y + 18, cw - 4, 33, Style.GOOD);
			d.item(def.icon(), cx + 14, y + 34.5F, passed ? 14 : 18);
			d.fitted(Texts.reward(def.id()), cx + 26, y + 25, 0.85F, cw - 34, passed ? Style.MUTED : Style.WARM);
			d.fitted(Component.translatable("lockout.rarity." + def.rarity()), cx + 26, y + 37, 0.7F, cw - 34, Style.alpha(Texts.rarityColor(def.rarity()), passed ? 0.5F : 1));
		}

		float sx = x + w - side;
		d.rect(sx - 1, y + 5, 1, h - 10, Style.LINE);
		d.fitted(Component.translatable("lockout.swap.watch_has"), sx + 6, y + 6, 0.8F, side - 10, Style.MUTED);
		for (int i = 0; i < slots; i++) {
			float ix = sx + 6 + i * 19;
			RewardDef def = i < has.size() ? has.get(i) : null;
			float over = def != null && inside ? tip(name + "has" + i, def, ix, y + 26, 17, 17) : 0;
			d.rect(ix, y + 26, 17, 17, Style.INK);
			d.frame(ix, y + 26, 17, 17, def == null ? Style.LINE : Texts.color(def));
			if (def != null) d.item(def.icon(), ix + 8.5F, y + 34.5F, 13 + 2 * over);
		}
	}

	private float tip(String id, RewardDef def, float x, float y, float w, float h) {
		return widget(id, x, y, w, h, b -> { }, Texts.reward(def.id()).withColor(Texts.color(def)), Component.translatable("reward.lockout." + def.id() + ".desc"));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * ROW * 0.6F;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keys.BOARD.matches(event) || Keys.LOADOUT.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!ClientMatch.is("swap") || !ClientMatch.state.isPlaying() || !SwapHud.watching()) onClose();
	}
}
