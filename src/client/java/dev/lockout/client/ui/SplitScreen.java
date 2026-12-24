package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** The table at which it is decided: share, or take something. Left what is at stake, right what is tempting. */
public final class SplitScreen extends BaseScreen {
	private static final int TRUTH = 70;
	private static final int GREEN = 0xFF4FD07A;
	private static final int RED = 0xFFFF4A3C;
	private int picked = -1;
	private int lastSecond;
	private boolean truth;
	private boolean settled;

	private SplitScreen() {
		super(Component.translatable("event.lockout.split_or_steal"));
	}

	private static EventView.Live live() {
		EventView.Live l = EventView.get("split_or_steal");
		return l != null ? l : EventView.get("split_or_steal_extreme");
	}

	private static CompoundTag duel() {
		EventView.Live l = live();
		return l == null || !l.started() ? new CompoundTag() : l.data().getCompoundOrEmpty("duel");
	}

	/** Opens itself and cannot be sent away until everything is said. */
	public static void tick(Minecraft client) {
		if (duel().isEmpty() || client.player == null || !client.player.isAlive()) return;
		if (!(client.gui.screen() instanceof SplitScreen)) client.gui.setScreen(new SplitScreen());
	}

	@Override
	public void tick() {
		if (duel().isEmpty()) onClose();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return duel().isEmpty();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return !duel().isEmpty() || super.keyPressed(event);
	}

	private ItemStack stack(CompoundTag tag, String key) {
		return tag.read(key, ItemStack.CODEC, minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
	}

	@Override
	protected void draw() {
		CompoundTag t = duel();
		if (t.isEmpty()) return;
		boolean all = live().data().getBooleanOr("all", false);
		float now = EventView.now();
		boolean open = now >= t.getIntOr("open", 0), chosen = t.contains("choice"), reveal = t.contains("revealed");
		String other = t.getStringOr("name", "");
		float in = Style.easeBack(age / 0.45F), mid = width / 2F;
		float s = Math.min(1, Math.min(height / 250F, width / 400F));

		// Gold for the ones who share, red for the thieves: the light tells what the table is about.
		d.rect(0, 0, width, height, Style.alpha(GREEN, 0.05F + 0.02F * Mth.sin(now * 0.08F)));
		d.rect(mid, 0, mid, height, Style.alpha(RED, 0.07F + 0.02F * Mth.sin(now * 0.08F + 2)));
		d.centeredShadowed(Component.translatable(all ? "event.lockout.split_or_steal_extreme" : "event.lockout.split_or_steal"), mid, 9, 2 * s, all ? RED : Style.GOLD);

		if (reveal) {
			reveal(t, all, now, other, s);
			return;
		}
		int left = Math.max(0, t.getIntOr("until", 0) - (int) now);
		int second = (left + 19) / 20;
		if (open && second != lastSecond && second <= 5 && !chosen) UiSounds.play(SoundEvents.NOTE_BLOCK_HAT.value(), 1 + (5 - second) * 0.12F, 0.8F);
		lastSecond = second;
		float top = 34 * s + 4;
		side(t, "mine", minecraft.player.getUUID(), Component.translatable("event.lockout.split_or_steal.mine", other), mid - 100 * s - 8, top, s * in, false, all, open);
		side(t, "theirs", id(t), Component.translatable("event.lockout.split_or_steal.theirs", other), mid + 100 * s + 8, top, s * in, !chosen && open, all, open);
		d.centeredShadowed(Component.literal("VS"), mid, top + 60 * s, 1.5F * s, 0xFFFFFFFF);

		float y = height - 62 * s;
		if (!open) {
			d.centeredShadowed(Component.translatable("event.lockout.split_or_steal.rules" + (all ? "_all" : "")), mid, y, s, Style.WARM);
			return;
		}
		d.bar(mid - 110 * s, y - 9, 220 * s, 3, left / 400F, left < 100 ? RED : Style.GOLD);
		if (chosen) {
			d.centeredShadowed(Component.translatable(t.getBooleanOr("ready", false) ? "event.lockout.split_or_steal.both" : "event.lockout.split_or_steal.waiting", other), mid, y + 8, 1.2F * s, Style.GOLD);
			return;
		}
		float bw = 104 * s, bh = 26 * s;
		big("share", Component.translatable("event.lockout.split_or_steal.share"), mid - bw - 6, y, bw, bh, GREEN, () -> ClientMatch.send("event", "steal", -1));
		boolean ready = all || picked >= 0;
		big("steal", Component.translatable(all ? "event.lockout.split_or_steal.steal_all" : ready ? "event.lockout.split_or_steal.steal" : "event.lockout.split_or_steal.pick"), mid + 6, y, bw, bh, ready ? RED : 0xFF5A4A48, () -> {
			if (ready) ClientMatch.send("event", "steal", all ? 0 : picked);
		});
		if (t.getBooleanOr("ready", false)) d.centeredShadowed(Component.translatable("event.lockout.split_or_steal.ready", other), mid, y + bh + 6, 0.9F * s, Style.MUTED);
	}

	private void big(String id, Component label, float x, float y, float w, float h, int colour, Runnable action) {
		float o = widget(id, x, y, w, h, b -> {
			UiSounds.click();
			action.run();
		});
		d.rect(x - o, y - o, w + 2 * o, h + 2 * o, Style.mix(0xFF101217, colour, 0.35F + 0.4F * o));
		d.frame(x - o, y - o, w + 2 * o, h + 2 * o, colour);
		d.fittedCentered(label, x + w / 2, y + h / 2 - 5, 1.25F, w - 10, 0xFFFFFFFF);
	}

	private static UUID id(CompoundTag t) {
		return UUID.fromString(t.getStringOr("id", "00000000-0000-0000-0000-000000000000"));
	}

	private void face(UUID id, float x, float y, int size) {
		PlayerInfo info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(id);
		PlayerFaceExtractor.extractRenderState(d.g, info == null ? DefaultPlayerSkin.get(id) : info.getSkin(), Math.round(x - size / 2F), Math.round(y), size);
	}

	/** The pockets of one of the two. Only those of the other can be clicked. */
	private void side(CompoundTag t, String key, UUID who, Component title, float cx, float top, float s, boolean clickable, boolean all, boolean open) {
		if (s <= 0.05F) return;
		var list = t.getListOrEmpty(key);
		int columns = all ? 9 : 5, rows = Math.max(1, (list.size() + columns - 1) / columns);
		float cell = (all ? 20 : 30) * s, w = columns * cell;
		face(who, cx, top, Math.round(30 * s));
		d.fittedCentered(title, cx, top + 34 * s, s, 190 * s, Style.WARM);
		float x0 = cx - w / 2, y0 = top + 48 * s;
		for (int i = 0; i < list.size(); i++) {
			CompoundTag entry = (CompoundTag) list.get(i);
			ItemStack stack = stack(entry, "item");
			float x = x0 + i % columns * cell, y = y0 + i / columns * cell;
			// They are turned over one after the other.
			float shown = Style.easeBack((age - 0.35F - i * (all ? 0.02F : 0.06F)) / 0.25F);
			if (shown <= 0) continue;
			int index = i;
			boolean take = clickable && !all && !stack.isEmpty();
			float o = take ? widget("slot" + i, x, y, cell, cell, b -> {
				picked = index;
				UiSounds.play(SoundEvents.UI_LOOM_SELECT_PATTERN.value(), 1.2F, 0.7F);
			}) : 0;
			boolean mine = key.equals("theirs") && (picked == i || t.getIntOr("choice", -1) == i) && !all;
			d.rect(x + 1, y + 1, cell - 2, cell - 2, mine ? Style.mix(0xFF3A1512, RED, 0.25F + 0.15F * Mth.sin(EventView.now() * 0.3F)) : Style.mix(0xFF1B1D23, 0xFF3A3E48, o));
			d.frame(x + 1, y + 1, cell - 2, cell - 2, mine ? RED : Style.mix(Style.LINE, Style.GOLD, o));
			if (stack.isEmpty()) continue;
			d.at(x + cell / 2, y + cell / 2, shown * (cell - 6) / 16F * (1 + 0.12F * o), () -> {
				d.g.item(stack, -8, -8);
				d.g.itemDecorations(font, stack, -8, -8);
			});
			if (d.g.mouseX() >= x && d.g.mouseX() < x + cell && d.g.mouseY() >= y && d.g.mouseY() < y + cell) d.g.setTooltipForNextFrame(font, stack, d.g.mouseX(), d.g.mouseY());
		}
		if (list.isEmpty()) d.centered(Component.translatable("event.lockout.split_or_steal.empty"), cx, y0 + 8, 0.9F * s, Style.MUTED);
	}

	// ------------------------------------------------------------------ the truth

	private void reveal(CompoundTag t, boolean all, float now, String other, float s) {
		float at = now - t.getIntOr("revealed", 0), mid = width / 2F, y = height * 0.36F;
		boolean mine = t.getIntOr("choice", -1) >= 0, theirs = t.getIntOr("their", -1) >= 0;
		// Drum roll, then both cards turn at the same time.
		boolean open = at >= TRUTH - 22;
		if (!open) {
			int beat = (int) (at / Math.max(2, 7 - at / 9));
			if (beat != lastSecond) UiSounds.play(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.8F + at / 80, 0.6F);
			lastSecond = beat;
		} else if (!truth) {
			truth = true;
			UiSounds.play(mine || theirs ? SoundEvents.BELL_BLOCK : SoundEvents.PLAYER_LEVELUP, mine && theirs ? 0.5F : 1, 1);
		}
		float turn = Math.clamp((at - TRUTH + 27) / 10, 0, 1), flat = Math.max(0.03F, Math.abs(Mth.cos(turn * (float) Math.PI)));
		boolean front = turn >= 0.5F;
		float tremble = open || EventView.calm() ? 0 : Mth.sin(now * 3.1F) * at / 40F;
		card(mid - 88 * s + tremble, y, s, flat, front, mine, minecraft.player.getUUID(), Component.translatable("event.lockout.split_or_steal.you"), now);
		card(mid + 88 * s - tremble, y, s, flat, front, theirs, id(t), Component.literal(other), now);
		if (!open || at < TRUTH - 10) return;
		float in = Style.easeBack((at - TRUTH + 10) / 10);
		String key = mine ? theirs ? "end.gone" : "end.win" : theirs ? "end.robbed" : "end.fair";
		int colour = mine && !theirs || !mine && !theirs ? GREEN : RED;
		if (in > 0.03F) d.at(mid, height * 0.72F, in, () -> d.centeredShadowed(Component.translatable("event.lockout.split_or_steal." + key, other), 0, -6, 1.5F * s, colour));
		ItemStack got = stack(t, "got"), lost = stack(t, "lost");
		if (at < TRUTH) return;
		if (!settled) {
			settled = true;
			if (mine && theirs) UiSounds.play(SoundEvents.ITEM_BREAK.value(), 0.8F, 1);
		}
		float fly = Style.easeInOut((at - TRUTH) / 26);
		float iy = height * 0.56F;
		if (mine && theirs) {
			// Both things burn up in the middle.
			fall(all ? new ItemStack(net.minecraft.world.item.Items.CHEST) : got, mid + 88 * s, iy, mid, fly, s);
			fall(all ? new ItemStack(net.minecraft.world.item.Items.CHEST) : lost, mid - 88 * s, iy, mid, fly, s);
		} else if (mine || theirs) {
			ItemStack loot = all ? new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX) : mine ? got : lost;
			float from = mine ? mid + 88 * s : mid - 88 * s, to = mine ? mid - 88 * s : mid + 88 * s;
			float x = Mth.lerp(fly, from, to), h = iy - 26 * Mth.sin(fly * (float) Math.PI);
			d.at(x, h, 2 * s, () -> {
				d.g.item(loot, -8, -8);
				d.g.itemDecorations(font, loot, -8, -8);
			});
		}
	}

	private void fall(ItemStack stack, float from, float y, float to, float t, float s) {
		float x = Mth.lerp(t, from, to), size = 2 * s * (1 - Math.max(0, (t - 0.7F) / 0.3F));
		if (stack.isEmpty() || size <= 0.02F) return;
		d.at(x, y + t * t * 14, size, () -> d.g.item(stack, -8, -8));
	}

	private void card(float x, float y, float s, float flat, boolean front, boolean thief, UUID who, Component name, float now) {
		int colour = front ? thief ? RED : GREEN : Style.GOLD;
		float w = 62 * s * flat, h = 84 * s;
		d.rect(x - w - 3, y - h / 2 - 3, 2 * w + 6, h + 6, Style.alpha(colour, 0.25F + 0.1F * Mth.sin(now * 0.3F)));
		d.rect(x - w, y - h / 2, 2 * w, h, Style.mix(0xFF101217, colour, front ? 0.3F : 0.12F));
		d.frame(x - w, y - h / 2, 2 * w, h, colour);
		if (flat < 0.35F) return;
		face(who, x, y - h / 2 + 8 * s, Math.round(26 * s));
		d.fittedCentered(name, x, y - h / 2 + 38 * s, 0.95F * s, 1.8F * w, Style.WARM);
		Component word = front ? Component.translatable(thief ? "event.lockout.split_or_steal.card.steal" : "event.lockout.split_or_steal.card.share") : Component.literal("?");
		d.fittedCentered(word, x, y + h / 2 - 28 * s, 1.9F * s, 1.8F * w, colour);
	}
}
