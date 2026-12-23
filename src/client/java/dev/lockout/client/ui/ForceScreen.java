package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.hud.ForceHud;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.core.Settings;
import dev.lockout.game.ObjectiveText;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** The current quest in full, all quests so far and who got points for which kind. */
public class ForceScreen extends BaseScreen {
	private static final int ROW = 18;
	private float scroll;

	public ForceScreen() {
		super(Component.translatable("lockout.mode.force"));
	}

	@Override
	protected void draw() {
		float w = Math.min(440, width - 16);
		float x = width / 2F - w / 2;
		float side = w * 0.44F;
		d.centered(Component.translatable("lockout.mode.force"), width / 2F, 9, 1.6F, Style.GOLD);
		float h = height - 62F;
		current(x, 28, side - 4, Math.min(118, h * 0.55F));
		points(x, 28 + Math.min(118, h * 0.55F) + 5, side - 4, h - Math.min(118, h * 0.55F) - 5);
		history(x + side, 28, w - side, h);
		button("back", Component.translatable("gui.back"), width / 2F - 50, height - 27, 100, 18, Style.LINE, this::onClose);
	}

	private void current(float x, float y, float w, float h) {
		ObjectiveDef quest = ForceHud.quest();
		CompoundTag data = ForceHud.data();
		d.rect(x, y, w, h, Style.PANEL);
		if (quest == null) {
			d.centered(Component.translatable("lockout.force.waiting"), x + w / 2, y + h / 2 - 4, 0.9F, Style.MUTED);
			return;
		}
		int color = ForceHud.color(quest.category());
		int left = Math.max(0, data.getIntOr("until", 0) - ClientMatch.running);
		d.rect(x, y, w, 2, color);
		d.fitted(ForceHud.kind(quest), x + 8, y + 7, 0.9F, w - 70, color);
		d.right(Component.translatable("lockout.force.number", data.getIntOr("number", 1)), x + w - 8, y + 7, 0.8F, Style.MUTED);
		d.item(quest.icon(), x + 24, y + 36, 30);
		d.wrapped(ObjectiveText.title(quest), x + 46, y + 20, 1, w - 52, Style.WARM, false);
		d.text(Component.literal(Style.time(left)), x + 46, y + 43, 1.2F, left <= 200 ? Style.BAD : Style.GOLD);
		ForceHud.stars(d, x + w - 50, y + 46, quest.difficulty(), color);
		Component hint = ForceHud.hint(quest);
		if (quest.goal() > 1 && !quest.category().equals("height")) {
			int progress = Math.min(quest.goal(), data.getIntOr("progress", 0));
			d.bar(x + 8, y + 62, w - 56, 4, progress / (float) quest.goal(), Style.GOLD);
			d.right(Component.literal(progress + "/" + quest.goal()), x + w - 8, y + 60, 0.85F, Style.WARM);
		}
		if (hint != null) d.wrapped(hint, x + 8, y + 71, 0.75F, w - 16, Style.MUTED, false);
		if (!data.getBooleanOr("skippable", false) || ClientMatch.team < 0 || h < 100) return;
		boolean voted = data.getBooleanOr("voted", false);
		button("skip", Component.translatable(voted ? "lockout.force.skip_back" : "lockout.force.skip_button", data.getIntOr("votes", 0), data.getIntOr("needed", 1)),
				x + 6, y + h - 22, w - 12, 17, voted ? Style.GOLD : Style.LINE, () -> ClientMatch.send("force_skip", 0));
	}

	/** One line per team, one column per kind. */
	private void points(float x, float y, float w, float h) {
		d.rect(x, y, w, h, Style.PANEL);
		d.text(Component.translatable("lockout.force.your_points"), x + 8, y + 5, 0.8F, Style.MUTED);
		List<CompoundTag> past = ForceHud.history();
		List<String> kinds = ClientMatch.settings.enabledForceKinds();
		float cw = (w - 28) / Settings.FORCE_KINDS.size();
		for (int i = 0; i < kinds.size(); i++) {
			float cx = x + 24 + cw * i;
			widget("kind" + i, cx, y + 14, cw, 14, null, Component.translatable("lockout.force.kind." + kinds.get(i)).withColor(ForceHud.color(kinds.get(i))));
			d.item(Settings.def("force_" + kinds.get(i)).icon(), cx + cw / 2, y + 21, 11);
		}
		float ry = y + 30;
		List<Integer> teams = ClientMatch.scores.keySet().stream().sorted((a, b) -> ClientMatch.scores.get(b) - ClientMatch.scores.get(a)).toList();
		for (int team : teams) {
			if (ry + 13 > y + h) return;
			d.rect(x + 4, ry, w - 8, 12, Style.CARD);
			d.rect(x + 4, ry, 2.5F, 12, ClientMatch.teamColor(team));
			d.centered(Component.literal(Integer.toString(ClientMatch.scores.get(team))), x + 15, ry + 2.5F, 0.9F, Style.GOLD);
			for (int i = 0; i < kinds.size(); i++) {
				String kind = kinds.get(i);
				long count = past.stream().filter(e -> e.getIntOr("team", -1) == team).map(e -> Lockout.data().force.get(e.getStringOr("id", ""))).filter(q -> q != null && q.category().equals(kind)).count();
				d.centered(Component.literal(count == 0 ? "·" : Long.toString(count)), x + 24 + cw * (i + 0.5F), ry + 2.5F, 0.85F, count == 0 ? Style.MUTED : Style.WARM);
			}
			ry += 13;
		}
	}

	private void history(float x, float y, float w, float h) {
		List<CompoundTag> past = ForceHud.history();
		d.rect(x, y, w, h, Style.PANEL);
		d.text(Component.translatable("lockout.force.history"), x + 8, y + 5, 0.8F, Style.MUTED);
		if (past.isEmpty()) {
			d.fittedCentered(Component.translatable("lockout.force.history_empty"), x + w / 2, y + h / 2 - 4, 0.9F, w - 12, Style.MUTED);
			return;
		}
		scroll = Math.clamp(scroll, 0, Math.max(0, past.size() * ROW + 4 - (h - 16)));
		d.g.enableScissor((int) x, (int) y + 16, (int) (x + w), (int) (y + h));
		for (int i = 0; i < past.size(); i++) {
			float ry = y + 16 + i * ROW - scroll;
			if (ry < y - ROW || ry > y + h) continue;
			CompoundTag entry = past.get(past.size() - 1 - i);
			ObjectiveDef quest = Lockout.data().force.get(entry.getStringOr("id", ""));
			if (quest == null) continue;
			int team = entry.getIntOr("team", -1);
			d.rect(x + 5, ry, w - 10, ROW - 1.5F, Style.CARD);
			d.rect(x + 5, ry, 2.5F, ROW - 1.5F, team < 0 ? Style.LINE : ClientMatch.teamColor(team));
			d.item(quest.icon(), x + 17, ry + 8, 13);
			d.fitted(ObjectiveText.title(quest), x + 27, ry + 2, 0.85F, w - 38, team < 0 ? Style.MUTED : Style.WARM);
			d.fitted(ForceHud.kind(quest), x + 27, ry + 10.5F, 0.6F, w * 0.4F, ForceHud.color(quest.category()));
			Component who = team >= 0 ? Component.literal(entry.getStringOr("name", "?") + "  " + Style.time(entry.getIntOr("ticks", 0)))
					: Component.translatable(entry.getBooleanOr("skipped", false) ? "lockout.force.skipped" : "lockout.force.nobody");
			float size = d.fit(who, 0.75F, w * 0.4F);
			d.right(who, x + w - 9, ry + 9.5F, size, team < 0 ? Style.MUTED : Style.GOLD);
		}
		d.g.disableScissor();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll -= (float) scrollY * ROW * 1.5F;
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
		if (!ClientMatch.is("force") || !ClientMatch.state.isPlaying()) onClose();
	}
}
