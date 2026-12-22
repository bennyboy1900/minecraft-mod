package dev.lockout.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.hud.SwapHud;
import dev.lockout.core.RewardDef;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** One of three new abilities after a swap, and what is already owned. */
public class ChoiceScreen extends BaseScreen {
	/** Slot that gets lost for the new ability once all are taken. */
	private int drop;
	private List<String> shown = List.of();
	private float shownAt;

	public ChoiceScreen() {
		super(Component.translatable("lockout.swap.choose"));
	}

	private static List<RewardDef> owned() {
		return ClientMatch.loadout(ClientMatch.team).defs();
	}

	@Override
	protected void draw() {
		List<String> offer = SwapHud.offer();
		if (!offer.equals(shown)) {
			shown = offer;
			shownAt = age;
		}
		d.centered(Component.translatable(offer.isEmpty() ? "lockout.swap.abilities" : "lockout.swap.choose"), width / 2F, 14, 1.6F, Style.GOLD);
		if (offer.isEmpty()) d.centered(Component.translatable("lockout.swap.no_choice"), width / 2F, 34, 0.9F, Style.MUTED);
		float cw = Math.min(140, (width - 24F) / 3);
		float top = 36;
		float ch = Math.min(142, height - 128F);
		for (int i = 0; i < offer.size(); i++) {
			float turn = Style.easeBack((age - shownAt - i * 0.09F) / 0.4F);
			if (turn <= 0) continue;
			card(i, Lockout.data().rewards.get(offer.get(i)), width / 2F + (i - offer.size() / 2F) * cw + 3, top, cw - 6, ch, turn);
		}
		slots(height - 82F, !offer.isEmpty());
	}

	private void card(int index, RewardDef def, float x, float y, float w, float h, float turn) {
		float over = widget("pick" + index, x, y, w, h, b -> pick(index));
		int color = Texts.color(def);
		d.at(x + w / 2, y + h / 2 - 3 * over, 0.7F + 0.3F * turn, () -> {
			float l = -w / 2;
			float t = -h / 2;
			d.card(l, t, w, h, over, color, 1);
			d.rect(l, t, w, 2.5F, color);
			d.g.fillGradient((int) l + 1, (int) t + 3, (int) (l + w) - 1, (int) (t + h * 0.45F), Style.alpha(color, 0.12F + 0.14F * over), Style.alpha(color, 0));
			d.item(def.icon(), 0, t + 27, 30 + 5 * over);
			d.fittedCentered(Texts.reward(def.id()), 0, t + 50, 1.15F, w - 10, Style.WARM);
			d.centered(Component.translatable("lockout.rarity." + def.rarity()), 0, t + 63, 0.7F, Texts.rarityColor(def.rarity()));
			d.wrapped(Component.translatable("reward.lockout." + def.id() + ".desc"), 0, t + 75, 0.8F, w - 14, 0xFFC9CBD1, true);
			String kind = def.active() ? def.uses() > 0 ? "uses" : def.cooldown() > 1 ? "cooldown" : "active" : "passive";
			d.fittedCentered(Component.translatable("lockout.swap.kind." + kind, def.uses() > 0 ? def.uses() : def.cooldown()), 0, t + h - 13, 0.75F, w - 24, Style.MUTED);
			d.text(Component.literal(Integer.toString(index + 1)), l + 5, t + 6, 1, Style.mix(Style.MUTED, Style.GOLD, over));
		});
	}

	private void slots(float y, boolean choosing) {
		List<RewardDef> owned = owned();
		int slots = Math.max(owned.size(), SwapHud.swap().getIntOr("slots", 3));
		boolean full = owned.size() >= slots;
		drop = Math.clamp(drop, 0, Math.max(0, owned.size() - 1));
		d.centered(Component.translatable(choosing && full ? "lockout.swap.replace" : "lockout.swap.yours"), width / 2F, y, 0.9F, Style.WARM);
		float w = Math.min(120, (width - 20F) / slots);
		int active = 0;
		var keys = List.of(Keys.ABILITY_1, Keys.ABILITY_2, Keys.ABILITY_3);
		for (int i = 0; i < slots; i++) {
			float x = width / 2F + (i - slots / 2F) * w + 2;
			RewardDef def = i < owned.size() ? owned.get(i) : null;
			if (def == null) {
				d.rect(x, y + 13, w - 4, 30, 0x80191B20);
				d.frame(x, y + 13, w - 4, 30, Style.LINE);
				d.centered(Component.translatable("lockout.swap.free"), x + w / 2 - 2, y + 24, 0.8F, Style.MUTED);
				continue;
			}
			int slot = i;
			boolean goes = choosing && full && drop == i;
			float over = widget("slot" + i, x, y + 13, w - 4, 30, b -> {
				UiSounds.click();
				drop = slot;
			}, Texts.reward(def.id()).withColor(Texts.color(def)), Component.translatable("reward.lockout." + def.id() + ".desc"));
			d.card(x, y + 13, w - 4, 30, over, goes ? Style.BAD : Texts.color(def), 1);
			if (goes) d.frame(x, y + 13, w - 4, 30, Style.BAD);
			d.item(def.icon(), x + 14, y + 28, 18);
			d.fitted(Texts.reward(def.id()), x + 27, y + 19, 0.85F, w - 34, goes ? Style.BAD : Style.WARM);
			Component note = goes ? Component.translatable("lockout.swap.goes")
					: def.active() ? Component.translatable("lockout.hud.key", keys.get(Math.min(2, active)).getTranslatedKeyMessage()) : Component.translatable("lockout.swap.kind.passive");
			d.fitted(note, x + 27, y + 30, 0.7F, w - 34, Style.MUTED);
			if (def.active()) active++;
		}
		button("back", Component.translatable(choosing ? "lockout.swap.later" : "gui.back"), width / 2F - 50, y + 52, 100, 18, Style.LINE, this::onClose);
	}

	private void pick(int index) {
		List<String> offer = SwapHud.offer();
		if (index >= offer.size()) return;
		boolean full = owned().size() >= SwapHud.swap().getIntOr("slots", 3);
		ClientMatch.send("pick", offer.get(index), full ? drop : -1);
		UiSounds.click();
		if (SwapHud.swap().getIntOr("waiting", 1) <= 1) onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keys.BOARD.matches(event) || Keys.LOADOUT.matches(event)) {
			onClose();
			return true;
		}
		int index = event.key() - InputConstants.KEY_1;
		if (index >= 0 && index < 3) {
			pick(index);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!ClientMatch.is("swap") || !ClientMatch.state.isPlaying() || SwapHud.swap().getBooleanOr("out", false)) onClose();
	}
}
