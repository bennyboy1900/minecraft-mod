package dev.lockout.client.hud;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.core.HandicapDef;
import dev.lockout.core.RewardDef;
import dev.lockout.game.Loadout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Bid hotbar, choice after winning, and the personal summary at the end of the auctions. */
public final class AuctionHud {
	private static int lastSlot = -1;
	private static float glide;

	private AuctionHud() {
	}

	private static CompoundTag lot() {
		return ClientMatch.auction;
	}

	private static List<CompoundTag> handicaps() {
		return lot().getListOrEmpty("handicaps").stream().map(t -> (CompoundTag) t).toList();
	}

	public static int leader() {
		return lot().getIntOr("leader", -1);
	}

	public static boolean contains(String key, int team) {
		return Arrays.stream(lot().getIntArray(key).orElse(new int[0])).anyMatch(t -> t == team);
	}

	private static int slot() {
		var player = Minecraft.getInstance().player;
		return player == null ? 0 : player.getInventory().getSelectedSlot();
	}

	/** Lowest step that would take the lead. */
	private static int minimum() {
		return leader() < 0 || lot().getBooleanOr("sealed", false) ? 0 : lot().getIntOr("step", -1) + 1;
	}

	private static boolean mayAct() {
		return ClientMatch.team >= 0 && !contains("passed", ClientMatch.team) && !contains("hasSealed", ClientMatch.team);
	}

	public static boolean bidding() {
		return ClientMatch.state == GameState.AUCTION_BIDDING && ClientMatch.team >= 0;
	}

	public static boolean choosing() {
		return ClientMatch.state == GameState.AUCTION_RESULT && lot().getIntOr("soldTo", -1) == ClientMatch.team && ClientMatch.team >= 0
				&& lot().getIntOr("picked", -1) < 0;
	}

	/** Takes over the mouse buttons during auctions. The mouse wheel only ever changes the selection. */
	public static void click(int direction, boolean sneaking) {
		if (choosing()) {
			if (direction > 0) ClientMatch.send("choose", slot());
			return;
		}
		if (!bidding()) return;
		if (direction > 0 && sneaking) {
			ClientMatch.send("pass", 0);
			return;
		}
		int step = direction > 0 ? slot() : minimum();
		if (direction < 0 && step <= 8) Minecraft.getInstance().player.getInventory().setSelectedSlot(step);
		if (step > lot().getIntOr("maxStep", -1) || step < minimum()) {
			UiSounds.play(Sounds.DENY, 1, 0.6F);
			return;
		}
		ClientMatch.send("bid", step);
	}

	static void draw(GuiGraphicsExtractor g) {
		Draw d = new Draw(g);
		switch (ClientMatch.state) {
			case AUCTION_BIDDING -> bidding(d);
			case AUCTION_RESULT -> {
				if (choosing()) choice(d);
				else result(d);
			}
			case LOADOUT_RECAP -> recap(d);
			default -> {
			}
		}
		if (ClientMatch.host && List.of(GameState.AUCTION_INTRO, GameState.AUCTION_REVEAL, GameState.LOADOUT_RECAP, GameState.BOARD_PREVIEW).contains(ClientMatch.state)) {
			d.right(Component.translatable("lockout.hud.skip", Keys.HOST_MENU.getTranslatedKeyMessage()), d.width() - 6, d.height() - 11, 0.75F, Style.MUTED);
		}
	}

	private static double value(CompoundTag handicap, int step) {
		return handicap.getListOrEmpty("steps").getDoubleOr(step, 0);
	}

	/** Several currencies stand side by side in a wildcard auction, "−2 hearts or 30 % slower". */
	private static Component cost(int step) {
		MutableComponent text = Component.empty();
		List<CompoundTag> list = handicaps();
		if (list.isEmpty()) return Component.translatable("lockout.bid.step", step + 1);
		for (int i = 0; i < list.size(); i++) {
			if (i > 0) text.append(" ").append(Component.translatable("lockout.bid.or")).append(" ");
			text.append(Texts.amount(list.get(i).getStringOr("id", ""), value(list.get(i), step)));
		}
		return text;
	}

	private static Component rewardTitle() {
		MutableComponent title = Component.empty();
		var rewards = lot().getListOrEmpty("rewards");
		for (int i = 0; i < rewards.size(); i++) {
			String id = rewards.getCompoundOrEmpty(i).getStringOr("id", "");
			if (i > 0) title.append(" + ");
			title.append(id.isEmpty() ? Component.translatable("lockout.auction.mystery") : Texts.reward(id));
		}
		return lot().getStringOr("format", "").equals("choice") ? Component.translatable("lockout.auction.choice_title") : title;
	}

	private static void bidding(Draw d) {
		int selected = slot();
		if (selected != lastSlot) {
			if (lastSlot >= 0) UiSounds.play(Sounds.HOVER, 0.9F + selected * 0.05F, 0.5F);
			lastSlot = selected;
		}
		float cw = Math.min(40, (d.width() - 16) / 9F);
		float x0 = d.width() / 2F - cw * 4.5F;
		float y = d.height() - 52;
		boolean sealed = lot().getBooleanOr("sealed", false);
		int leader = leader();
		int step = lot().getIntOr("step", -1);
		int max = lot().getIntOr("maxStep", -1);
		int min = minimum();
		boolean act = mayAct();
		float w = Math.min(300, d.width() - 16);
		float x = d.width() / 2F - w / 2;

		// Summary above the steps.
		d.rect(x, y - 45, w, 40, Style.PANEL);
		d.rect(x, y - 45, w, 1.4F, Style.GOLD);
		d.fitted(rewardTitle(), x + 7, y - 40, 1.1F, w * 0.62F, Style.GOLD);
		int remaining = Math.max(0, ClientMatch.timer);
		boolean last = lot().getBooleanOr("final", false);
		float pulse = last ? 1 + 0.25F * (remaining % 20) / 20F : 1;
		d.right(Component.literal(Style.time(remaining)), x + w - 7, y - 41, 1.3F * pulse, last ? Style.BAD : Style.WARM);
		Component current = sealed ? Component.translatable("lockout.bid.sealed")
				: leader < 0 ? Component.translatable("lockout.bid.none")
				: Component.translatable("lockout.bid.current", ClientMatch.teamName(leader).withColor(ClientMatch.teamColor(leader)), cost(step));
		d.fitted(current, x + 7, y - 27, 0.9F, w - 14, Style.WARM);
		Component line;
		int color = Style.MUTED;
		if (contains("passed", ClientMatch.team)) line = Component.translatable(max < 0 ? "lockout.bid.cannot" : "lockout.bid.you_passed");
		else if (contains("hasSealed", ClientMatch.team)) line = Component.translatable("lockout.bid.you_sealed");
		else if (leader == ClientMatch.team && !sealed) {
			line = Component.translatable("lockout.bid.you_lead");
			color = Style.GOLD;
		} else if (selected > max) line = Component.translatable("lockout.bid.too_much");
		else if (selected < min) line = Component.translatable("lockout.bid.too_low");
		else {
			line = Component.translatable("lockout.bid.offer", cost(selected));
			if (!handicaps().isEmpty()) {
				CompoundTag h = handicaps().getFirst();
				line = Component.empty().append(line).append("  ").append(Texts.outcome(h.getStringOr("id", ""), h.getDoubleOr("already", 0) + value(h, selected)));
			}
			color = 0xFFFFB37A;
		}
		d.fitted(line, x + 7, y - 15, 0.9F, w - 14, color);

		// The nine steps.
		glide += (selected - glide) * 0.35F;
		for (int i = 0; i < 9; i++) {
			float cx = x0 + i * cw;
			boolean valid = act && i <= max && i >= min;
			boolean lead = i == step && leader >= 0 && !sealed;
			boolean chosen = i == selected;
			float up = chosen ? 4 : 0;
			int heat = Style.mix(0xFF35383F, i < 5 ? 0xFF7A4A22 : 0xFF8A2D26, Math.clamp((i - 2) / 5F, 0, 1));
			d.rect(cx + 1, y - up, cw - 2, 27, lead ? 0xFF4A3D14 : valid ? heat : 0xFF1C1E23);
			d.frame(cx + 1, y - up, cw - 2, 27, lead ? Style.GOLD : chosen ? Style.WARM : Style.LINE);
			var list = handicaps();
			for (int k = 0; k < Math.max(1, list.size()); k++) {
				boolean single = list.size() <= 1;
				String icon = list.isEmpty() ? "gold_nugget" : Lockout.data().handicaps.get(list.get(k).getStringOr("id", "")).icon();
				Component text = list.isEmpty() ? Component.literal(Integer.toString(i + 1)) : shortAmount(list.get(k), i);
				float ty = y - up + (single ? 0 : k * 12);
				if (single) d.item(icon, cx + cw / 2, ty + 9, 13);
				else d.item(icon, cx + 9, ty + 7.5F, 9);
				if (single) d.fittedCentered(text, cx + cw / 2, ty + 17, 0.85F, cw - 6, valid || lead ? Style.WARM : Style.MUTED);
				else d.fitted(text, cx + 15, ty + 4, 0.7F, cw - 17, valid || lead ? Style.WARM : Style.MUTED);
			}
			if (!valid && !lead) d.rect(cx + 2, y - up + 1, cw - 4, 25, 0x90101114);
		}
		d.rect(x0 + glide * cw + 1, y + 24, cw - 2, 2, Style.GOLD);
		var options = Minecraft.getInstance().options;
		Component hints = Component.translatable("lockout.bid.hints", options.keyUse.getTranslatedKeyMessage(), options.keyAttack.getTranslatedKeyMessage(),
				options.keyShift.getTranslatedKeyMessage(), Keys.BOARD.getTranslatedKeyMessage(), Keys.LOADOUT.getTranslatedKeyMessage());
		if (!ClientMatch.captain) hints = Component.translatable("lockout.bid.not_captain", options.keyUse.getTranslatedKeyMessage());
		d.fittedCentered(hints, d.width() / 2F, d.height() - 13, 0.75F, d.width() - 12, Style.WARM);
		lot().getString("suggestion").ifPresent(s -> d.centeredShadowed(Component.translatable("lockout.bid.suggestion", s), d.width() / 2F, d.height() - 110, 0.85F, 0xFF6FD3FF));
	}

	private static Component shortAmount(CompoundTag handicap, int step) {
		HandicapDef def = Lockout.data().handicaps.get(handicap.getStringOr("id", ""));
		return Component.translatable("lockout.unit_short." + def.unit(), Texts.number(value(handicap, step)));
	}

	private static void choice(Draw d) {
		boolean rewards = lot().getListOrEmpty("rewards").size() == 3;
		var list = rewards ? lot().getListOrEmpty("rewards") : lot().getListOrEmpty("handicaps");
		int count = list.size();
		int selected = Math.min(slot(), count - 1);
		float w = Math.min(130, (d.width() - 20F) / count);
		float x0 = d.width() / 2F - w * count / 2;
		float y = d.height() - 104;
		d.centeredShadowed(Component.translatable(rewards ? "lockout.choice.reward" : "lockout.choice.handicap"), d.width() / 2F, y - 16, 1.3F, Style.GOLD);
		int[] valid = lot().getIntArray("valid").orElse(new int[0]);
		for (int i = 0; i < count; i++) {
			int index = i;
			String id = list.getCompoundOrEmpty(i).getStringOr("id", "");
			boolean ok = Arrays.stream(valid).anyMatch(v -> v == index);
			float x = x0 + i * w;
			float up = i == selected ? 5 : 0;
			d.card(x + 3, y - up, w - 6, 80, i == selected ? 1 : 0, ok ? Style.GOLD : Style.BAD, 1);
			d.item(rewards ? Lockout.data().rewards.get(id).icon() : Lockout.data().handicaps.get(id).icon(), x + w / 2, y - up + 16, 22);
			d.fittedCentered(rewards ? Texts.reward(id) : Texts.handicap(id), x + w / 2, y - up + 31, 1, w - 14, i == selected ? Style.GOLD : Style.WARM);
			Component text = rewards ? Component.translatable("reward.lockout." + id + ".desc")
					: Texts.outcome(id, list.getCompoundOrEmpty(i).getDoubleOr("already", 0) + value(list.getCompoundOrEmpty(i), lot().getIntOr("soldStep", 0)));
			d.wrapped(text, x + w / 2, y - up + 43, 0.7F, w - 14, Style.WARM, true);
			if (!ok) {
				d.rect(x + 4, y - up + 1, w - 8, 78, 0xA0101114);
				d.fittedCentered(Component.translatable("lockout.refusal.not_allowed"), x + w / 2, y - up + 35, 0.8F, w - 14, Style.BAD);
			}
		}
		d.centeredShadowed(Component.translatable("lockout.choice.hint", Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage(), Style.time(ClientMatch.timer)),
				d.width() / 2F, d.height() - 16, 0.85F, Style.WARM);
	}

	private static void result(Draw d) {
		int soldTo = lot().getIntOr("soldTo", -1);
		float in = Style.easeBack(ClientMatch.stateTicks / 8F);
		float y = d.height() - 62;
		if (soldTo < 0) {
			d.centeredShadowed(Component.translatable("lockout.auction.unsold"), d.width() / 2F, y, 1.6F * in, Style.MUTED);
			return;
		}
		Component team = ClientMatch.teamName(soldTo);
		d.centeredShadowed(Component.translatable("lockout.auction.sold", team), d.width() / 2F, y, 1.7F * in, ClientMatch.teamColor(soldTo));
		int picked = lot().getIntOr("picked", -1);
		if (picked < 0) {
			d.centeredShadowed(Component.translatable("lockout.auction.deciding", team), d.width() / 2F, y + 20, 0.9F, Style.WARM);
			return;
		}
		var rewards = lot().getListOrEmpty("rewards");
		Component reward = lot().getStringOr("format", "").equals("choice") ? Texts.reward(rewards.getCompoundOrEmpty(picked).getStringOr("id", "")) : rewardTitle();
		var list = handicaps();
		int which = Math.clamp(lot().getIntOr("pickedHandicap", 0), 0, Math.max(0, list.size() - 1));
		Component price = list.isEmpty() ? Component.empty() : Component.translatable("lockout.auction.price",
				Texts.handicap(list.get(which).getStringOr("id", "")), Texts.amount(list.get(which).getStringOr("id", ""), value(list.get(which), lot().getIntOr("soldStep", 0))));
		d.centeredShadowed(reward, d.width() / 2F, y + 19, 1.1F, Style.GOLD);
		d.centeredShadowed(price, d.width() / 2F, y + 32, 0.9F, 0xFFFFB37A);
	}

	/** Plus and minus of the own team, line by line. */
	private static void recap(Draw d) {
		if (ClientMatch.team < 0) return;
		Loadout own = ClientMatch.loadout(ClientMatch.team);
		float age = ClientMatch.stateTicks;
		List<Component> lines = new ArrayList<>();
		List<String> icons = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		for (RewardDef reward : own.defs()) {
			lines.add(Component.literal("+ ").append(Texts.reward(reward.id())));
			icons.add(reward.icon());
			colors.add(Style.GOOD);
		}
		for (Map.Entry<String, Double> cost : own.handicaps.entrySet()) {
			lines.add(Component.literal("− ").append(Texts.handicap(cost.getKey())).append(": ").append(Texts.amount(cost.getKey(), cost.getValue())));
			icons.add(Lockout.data().handicaps.get(cost.getKey()).icon());
			colors.add(Style.BAD);
		}
		if (lines.isEmpty()) {
			lines.add(Component.translatable("lockout.recap.nothing"));
			icons.add("paper");
			colors.add(Style.WARM);
		}
		float w = 200;
		float h = 30 + lines.size() * 17;
		float x = 14 - 230 * (1 - Style.easeOut(age / 14F));
		float y = Math.max(8, d.height() / 2F - h / 2);
		d.rect(x, y, w, h, Style.PANEL);
		d.rect(x, y, w, 2, ClientMatch.teamColor(ClientMatch.team));
		d.text(Component.translatable("lockout.recap.title"), x + 9, y + 9, 1.3F, Style.GOLD);
		for (int i = 0; i < lines.size(); i++) {
			float t = Style.easeOut((age - 14 - i * 7) / 9F);
			if (t <= 0) continue;
			float ly = y + 26 + i * 17;
			d.item(icons.get(i), x + 17 - 10 * (1 - t), ly + 7, 14);
			d.fitted(lines.get(i), x + 29 - 10 * (1 - t), ly + 3, 1, w - 38, Style.alpha(colors.get(i), t));
		}
		if (Mth.sin(Util.getMillis() / 200F) > -0.3F) d.text(Component.translatable("lockout.recap.next"), x + 9, y + h + 5, 0.75F, Style.MUTED);
	}
}
