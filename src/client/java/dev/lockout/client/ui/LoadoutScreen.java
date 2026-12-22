package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.core.RewardDef;
import dev.lockout.game.Loadout;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.Map;

/** Perks and handicaps of every team side by side. */
public class LoadoutScreen extends BaseScreen {
	public LoadoutScreen() {
		super(Component.translatable("key.lockout.loadout"));
	}

	@Override
	protected void draw() {
		var teams = ClientMatch.activeTeams();
		d.centered(Component.translatable("lockout.loadout.title"), width / 2F, 14, 1.5F, Style.GOLD);
		int perRow = Math.min(4, Math.max(1, teams.size()));
		int rows = Math.max(1, (teams.size() + 3) / 4);
		float cw = Math.min(170, (width - 16F) / perRow);
		float ch = Math.min(200, (height - 48F) / rows);
		for (int i = 0; i < teams.size(); i++) {
			var team = teams.get(i);
			int inRow = Math.min(perRow, teams.size() - i / perRow * perRow);
			float x = width / 2F - cw * inRow / 2 + (i % perRow) * cw;
			float y = 36 + (i / perRow) * ch;
			boolean own = team.id() == ClientMatch.team;
			d.card(x + 3, y, cw - 6, ch - 6, own ? 1 : 0, Style.WARM, 1);
			d.rect(x + 3, y, cw - 6, 2, team.color());
			d.fitted(team.displayName(), x + 10, y + 8, 1.1F, cw - 20, team.color());
			Loadout loadout = ClientMatch.loadout(team.id());
			float ly = y + 23;
			float line = Math.min(15, (ch - 34) / Math.max(1, loadout.rewards.size() + loadout.handicaps.size()));
			for (RewardDef reward : loadout.defs()) {
				d.item(reward.icon(), x + 16, ly + line / 2, line * 0.85F);
				widget(team.id() + reward.id(), x + 8, ly, cw - 16, line, null, Texts.reward(reward.id()).withColor(Texts.color(reward)), Component.translatable("reward.lockout." + reward.id() + ".desc"));
				d.fitted(Texts.reward(reward.id()), x + 27, ly + line / 2 - 3.5F, 0.85F, cw - 36, Style.GOOD);
				ly += line;
			}
			for (Map.Entry<String, Double> cost : loadout.handicaps.entrySet()) {
				d.item(Lockout.data().handicaps.get(cost.getKey()).icon(), x + 16, ly + line / 2, line * 0.85F);
				widget(team.id() + cost.getKey(), x + 8, ly, cw - 16, line, null, Texts.handicap(cost.getKey()).withColor(Style.BAD), Component.translatable("handicap.lockout." + cost.getKey() + ".desc"));
				d.fitted(Texts.handicap(cost.getKey()).append(" ").append(Texts.amount(cost.getKey(), cost.getValue())), x + 27, ly + line / 2 - 3.5F, 0.85F, cw - 36, 0xFFFF9A8F);
				ly += line;
			}
			if (loadout.rewards.isEmpty()) d.text(Component.translatable("lockout.recap.nothing"), x + 10, ly, 0.8F, Style.MUTED);
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keys.LOADOUT.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}
}
