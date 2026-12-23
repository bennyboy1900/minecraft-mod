package dev.lockout.client.pillars;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.pillars.Skills;
import java.util.List;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Pick the ability for this round, out of three or out of all. */
public final class SkillScreen extends BaseScreen {
	public SkillScreen() {
		super(Component.translatable("lockout.pillars.pick"));
	}

	@Override
	protected void draw() {
		List<String> offer = PillarsHud.offer();
		int left = PillarsHud.skill().getIntOr("decide", 0) - ClientMatch.running;
		d.centered(title, width / 2F, 14, 1.6F, Style.GOLD);
		d.centered(ClientMatch.state.isPlaying() && left > 0 ? Component.translatable("lockout.pillars.pick_time", (left + 19) / 20) : Component.translatable("lockout.pillars.pick_soon"), width / 2F, 32, 0.85F, Style.MUTED);
		boolean few = offer.size() <= 3;
		int columns = few ? offer.size() : Math.max(3, Math.min(6, width / 76));
		int rows = Math.max(1, -Math.floorDiv(-offer.size(), Math.max(1, columns)));
		float cw = few ? Math.min(132, (width - 24F) / 3) : Math.min(84, (width - 20F) / columns);
		float ch = few ? 122 : Math.min(62, (height - 78F) / rows);
		float top = few ? height / 2F - ch / 2 : 46;
		for (int i = 0; i < offer.size(); i++) {
			float turn = Style.easeBack((age - i * (few ? 0.09F : 0.02F)) / 0.35F);
			if (turn <= 0) continue;
			int row = i / columns, inRow = Math.min(columns, offer.size() - row * columns);
			card(i, offer.get(i), width / 2F + (i % columns - inRow / 2F) * cw + 2, top + row * ch, cw - 4, ch - 4, turn, few);
		}
		button("back", Component.translatable("lockout.pillars.pick_later"), width / 2F - 50, height - 26F, 100, 18, Style.LINE, this::onClose);
	}

	private void card(int index, String id, float x, float y, float w, float h, float turn, boolean big) {
		Component desc = Component.translatable("lockout.skill." + id + ".desc");
		float over = big ? widget("pick" + index, x, y, w, h, b -> pick(index)) : widget("pick" + index, x, y, w, h, b -> pick(index), Component.translatable("lockout.skill." + id).withColor(Style.GOLD), desc);
		Skills.Skill skill = Skills.ALL.stream().filter(s -> s.id().equals(id)).findFirst().orElse(null);
		if (skill == null) return;
		Component rest = Component.translatable("lockout.pillars.cooldown", skill.cooldown());
		d.at(x + w / 2, y + h / 2 - 3 * over, 0.7F + 0.3F * turn, () -> {
			float l = -w / 2, t = -h / 2;
			d.card(l, t, w, h, over, Style.GOLD, 1);
			if (big) {
				d.g.fillGradient((int) l + 1, (int) t + 1, (int) (l + w) - 1, (int) (t + h * 0.5F), Style.alpha(Style.GOLD, 0.10F + 0.14F * over), Style.alpha(Style.GOLD, 0));
				PillarsHud.icon(d, id, 0, t + 27, 36 + 5 * over, -1);
				d.fittedCentered(Component.translatable("lockout.skill." + id), 0, t + 51, 1.15F, w - 10, Style.WARM);
				d.wrapped(desc, 0, t + 66, 0.8F, w - 14, 0xFFC9CBD1, true);
				d.fittedCentered(rest, 0, t + h - 12, 0.75F, w - 24, Style.MUTED);
				d.text(Component.literal(Integer.toString(index + 1)), l + 5, t + 5, 1, Style.mix(Style.MUTED, Style.GOLD, over));
			} else {
				PillarsHud.icon(d, id, 0, t + h * 0.38F, Math.min(26, h * 0.55F) + 3 * over, -1);
				d.fittedCentered(Component.translatable("lockout.skill." + id), 0, t + h - 19, 0.85F, w - 6, Style.WARM);
				d.fittedCentered(rest, 0, t + h - 9, 0.65F, w - 6, Style.MUTED);
			}
		});
	}

	private void pick(int index) {
		List<String> offer = PillarsHud.offer();
		if (index >= offer.size()) return;
		ClientMatch.send("pick", offer.get(index), 0);
		UiSounds.click();
		onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keys.BOARD.matches(event) || Keys.LOADOUT.matches(event) || Keys.SKILL.matches(event)) {
			onClose();
			return true;
		}
		int index = event.key() - InputConstants.KEY_1;
		if (index >= 0 && index < 3 && PillarsHud.offer().size() <= 3) {
			pick(index);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (PillarsHud.offer().isEmpty()) onClose();
	}
}
