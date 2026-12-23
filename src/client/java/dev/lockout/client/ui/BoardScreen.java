package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.hud.GameHud;
import dev.lockout.client.render.LobbyRenderer;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.core.RewardDef;
import dev.lockout.game.ObjectiveText;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** The big board: click a field to pin it, or to use a strategic reward on it. */
public class BoardScreen extends BaseScreen {
	/** Strategic reward that waits for a field. */
	private String armed;

	public BoardScreen(String armed) {
		super(Component.translatable("key.lockout.board"));
		this.armed = armed;
	}

	/** Strategic rewards of the own team that need a field. */
	public static List<RewardDef> strategic() {
		return ClientMatch.team < 0 ? List.of() : ClientMatch.loadout(ClientMatch.team).defs().stream().filter(r -> !r.isAbility() && r.active()).toList();
	}

	@Override
	protected void draw() {
		int size = ClientMatch.boardSize();
		if (size == 0 || !ClientMatch.present) {
			back(width - 10, 10);
			d.centered(Component.translatable("lockout.board.none"), width / 2F, height / 2F - 4, 1, Style.WARM);
			return;
		}
		boolean playing = ClientMatch.state.isPlaying();
		float side = Math.min(170, width * 0.32F);
		float total = Math.min(height - 50, width - side - 40);
		float cell = total / size;
		float x0 = (width - total - side - 14) / 2;
		float y0 = (height - total) / 2 + 8;
		float open = Style.easeOut(age * 5);
		header(x0, y0 - 22, total);
		int hover = -1;
		d.rect(x0 - 4, y0 - 4, total + 8, total + 8, Style.INK);
		for (int i = 0; i < size * size; i++) {
			int index = i;
			float x = x0 + (i % size) * cell;
			float y = y0 + (i / size) * cell;
			float before = hoverOf(i, x, y, cell, index, playing);
			if (d.g.mouseX() >= x && d.g.mouseX() < x + cell && d.g.mouseY() >= y && d.g.mouseY() < y + cell) hover = i;
			// Fields turn up in a diagonal wave.
			float flip = Math.clamp(open * 2.4F - (i % size + i / size) * 0.12F, 0, 1);
			float inset = (cell - 2) * (1 - flip) / 2;
			d.g.pose().pushMatrix();
			d.g.pose().translate(x + 1 + inset, y + 1);
			d.g.pose().scale(Math.max(0.01F, flip), 1);
			GameHud.cell(d, i, 0, 0, cell - 2, before);
			d.g.pose().popMatrix();
			if (armed != null && ClientMatch.board.get(i).open()) d.frame(x + 1, y + 1, cell - 2, cell - 2, Style.alpha(Style.GOLD, 0.35F + 0.65F * before));
		}
		if (ClientMatch.board.size() > size * size) {
			hover = hover < 0 ? size * size : hover;
			d.centered(Component.translatable("lockout.special.sudden_death_begins"), x0 + total / 2, y0 + total + 6, 0.9F, Style.BAD);
		}
		sidebar(hover, x0 + total + 14, y0 - 4, side, total + 8, playing);
		back(x0 + total + 14 + side, y0 - 26);
	}

	/** Arrow in the corner, for everybody who does not know that the board key closes the board as well. */
	private void back(float right, float y) {
		Component label = Component.translatable("gui.back");
		float w = font.width(label) * 0.9F + 30;
		button("back", Component.empty(), right - w, y, w, 18, Style.GOLD, this::onClose, Component.translatable("lockout.board.close", Keys.BOARD.getTranslatedKeyMessage()));
		// Drawn from strips, because the arrows of the font are tiny.
		for (int i = 0; i < 5; i++) d.rect(right - w + 8 + i, y + 8.5F - i, 1, 1 + 2 * i, Style.GOLD);
		d.rect(right - w + 13, y + 7.5F, 6, 3, Style.GOLD);
		d.text(label, right - w + 23, y + 5, 0.9F, Style.WARM);
	}

	private float hoverOf(int i, float x, float y, float cell, int index, boolean playing) {
		return widget("cell" + i, x, y, cell, cell, direction -> {
			if (!playing || ClientMatch.team < 0) return;
			ClientMatch.CellView view = ClientMatch.board.get(index);
			if (armed != null) {
				ClientMatch.send("ability", armed, index);
				armed = null;
				UiSounds.click();
			} else if (view.task() != null && view.open()) {
				GameHud.togglePin(index);
				UiSounds.click();
			}
		});
	}

	private void header(float x, float y, float w) {
		var teams = ClientMatch.teams.stream().filter(t -> ClientMatch.scores.containsKey(t.id())).toList();
		float cw = Math.min(110, w / Math.max(1, teams.size()));
		for (int i = 0; i < teams.size(); i++) {
			var team = teams.get(i);
			float left = x + i * cw;
			d.rect(left, y, cw - 3, 15, Style.CARD);
			d.rect(left, y + 14, cw - 3, 2, team.color());
			float head = left + 3;
			for (var member : team.members().subList(0, Math.min(3, team.members().size()))) {
				d.item(LobbyRenderer.head(member), head + 5, y + 7, 12);
				head += 9;
			}
			d.fitted(team.displayName(), head + 4, y + 3.5F, 0.8F, Math.max(8, cw - (head - left) - 24), Style.WARM);
			d.right(Component.literal(Integer.toString(ClientMatch.scores.get(team.id()))), left + cw - 8, y + 3, 1, Style.GOLD);
		}
	}

	private void sidebar(int hover, float x, float y, float w, float h, boolean playing) {
		d.rect(x, y, w, h, Style.PANEL);
		d.rect(x, y, w, 1.5F, Style.GOLD);
		float ty = y + 10;
		if (hover >= 0 && ClientMatch.board.get(hover).task() != null) {
			ClientMatch.CellView view = ClientMatch.board.get(hover);
			ty = task(view.task(), view.progress(), x, ty, w);
			if (view.joker() != null && view.open()) {
				d.fittedCentered(Component.translatable("lockout.board.or"), x + w / 2, ty, 0.9F, w - 16, Style.GOLD);
				ty = task(view.joker(), view.jokerProgress(), x, ty + 14, w);
			}
			if (!view.open()) {
				ty += d.wrapped(Component.translatable("lockout.board.claimed", ClientMatch.teamName(view.owner()), view.by()), x + 9, ty, 0.85F, w - 18, ClientMatch.teamColor(view.owner()), false) + 5;
			} else if (view.reserved() >= 0) {
				d.fitted(Component.translatable("lockout.board.reserved", ClientMatch.teamName(view.reserved()), Style.time(view.reservedUntil() - ClientMatch.running)), x + 9, ty, 0.85F, w - 18, ClientMatch.teamColor(view.reserved()));
			}
		} else if (hover >= 0) {
			d.wrapped(Component.translatable("lockout.board.covered"), x + 9, ty, 0.9F, w - 18, Style.WARM, false);
		} else {
			d.wrapped(Component.translatable(playing ? "lockout.board.hint" : "lockout.board.hint_preview"), x + 9, ty, 0.9F, w - 18, Style.MUTED, false);
		}
		float by = y + h - 6;
		if (playing) {
			List<RewardDef> usable = strategic();
			for (RewardDef def : usable) {
				by -= 19;
				CompoundTag state = ClientMatch.raw.getListOrEmpty("abilities").stream().map(t -> (CompoundTag) t).filter(t -> t.getStringOr("id", "").equals(def.id())).findFirst().orElse(new CompoundTag());
				int wait = state.getIntOr("ready", 0) - ClientMatch.running;
				int uses = state.getIntOr("uses", 0);
				boolean spent = def.uses() > 0 && uses <= 0;
				Component label = Component.empty().append(Texts.reward(def.id())).append(wait > 0 && !spent ? "  " + Style.time(wait) : def.uses() > 0 ? "  ×" + uses : "");
				button("use_" + def.id(), label, x + 6, by, w - 12, 17, spent || wait > 0 ? Style.LINE : def.id().equals(armed) ? Style.GOOD : Texts.color(def), () -> {
					if (spent || wait > 0) UiSounds.play(dev.lockout.Sounds.DENY, 1, 0.6F);
					else if (def.id().equals("insider")) ClientMatch.send("ability", "insider", -1);
					else armed = def.id().equals(armed) ? null : def.id();
				}, Texts.reward(def.id()), Component.translatable("reward.lockout." + def.id() + ".desc").withColor(Style.WARM));
			}
			if (armed != null) d.fittedCentered(Component.translatable("lockout.board.pick"), x + w / 2, by - 12, 0.9F, w - 12, Style.GOLD);
			if (!usable.isEmpty()) by -= 14;
		}
		by -= 19;
		button("options", Component.translatable("lockout.options"), x + 6, by - (armed == null ? 0 : 2), w - 12, 17, Style.WARM, () -> minecraft.gui.setScreen(new OptionsScreen(this)));
	}

	private float task(ObjectiveDef task, int progress, float x, float y, float w) {
		d.item(task.icon(), x + 18, y + 8, 22);
		float used = d.wrapped(ObjectiveText.title(task), x + 34, y, 1, w - 42, Style.WARM, false);
		y += Math.max(24, used + 6);
		d.text(Component.translatable("lockout.setting.cat_" + task.category()), x + 9, y, 0.8F, Style.GOLD);
		d.right(Component.literal("★".repeat(Math.clamp(task.difficulty(), 1, 5))), x + w - 9, y, 0.8F, 0xFFE0A93A);
		y += 13;
		if (task.goal() > 1) {
			d.bar(x + 9, y, w - 18, 5, progress / (float) task.goal(), Style.GOLD);
			d.right(Component.literal(Math.min(progress, task.goal()) + " / " + task.goal()), x + w - 9, y + 8, 0.85F, Style.WARM);
			y += 20;
		}
		var requires = new ArrayList<Component>();
		for (String need : task.requires()) requires.add(Component.translatable("lockout.setting." + need));
		if (!requires.isEmpty()) {
			var text = Component.translatable("lockout.board.requires");
			requires.forEach(r -> text.append(" ").append(r));
			d.fitted(text, x + 9, y, 0.8F, w - 18, Style.MUTED);
			y += 13;
		}
		return y;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keys.BOARD.matches(event) || minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}
}
