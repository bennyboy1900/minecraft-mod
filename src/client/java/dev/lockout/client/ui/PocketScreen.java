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
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** The prize for the last one on a chair: a look into the pockets of everybody else, and one thing out of each. */
public final class PocketScreen extends BaseScreen {
	private String victim = "";
	private boolean taken;
	private int lastSecond;

	private PocketScreen() {
		super(Component.translatable("event.lockout.musical_chairs"));
	}

	private static CompoundTag pick() {
		EventView.Live l = EventView.get("musical_chairs");
		return l == null || !l.started() ? new CompoundTag() : l.data().getCompoundOrEmpty("pick");
	}

	public static void tick(Minecraft client) {
		if (pick().isEmpty() || client.player == null || !client.player.isAlive()) return;
		if (!(client.gui.screen() instanceof PocketScreen)) client.gui.setScreen(new PocketScreen());
	}

	@Override
	public void tick() {
		if (pick().isEmpty()) onClose();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return pick().isEmpty();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return !pick().isEmpty() || super.keyPressed(event);
	}

	@Override
	protected void draw() {
		CompoundTag t = pick();
		if (t.isEmpty()) return;
		String id = t.getStringOr("id", "");
		if (!id.equals(victim)) {
			// The next one empties their pockets.
			victim = id;
			taken = false;
			age = Math.min(age, 0.2F);
		}
		String name = t.getStringOr("name", "");
		float mid = width / 2F, s = Math.min(1.3F, Math.min(height / 230F, width / 260F)), in = Style.easeBack(age / 0.45F);
		int left = Math.max(0, EventView.get("musical_chairs").data().getIntOr("until", 0) - (int) EventView.now()), second = (left + 19) / 20;
		if (second != lastSecond && second <= 5) UiSounds.play(SoundEvents.NOTE_BLOCK_HAT.value(), 1 + (5 - second) * 0.12F, 0.8F);
		lastSecond = second;
		UUID who = UUID.fromString(id);
		PlayerInfo info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(who);
		int face = Math.round(38 * s * in);
		if (face > 2) PlayerFaceExtractor.extractRenderState(d.g, info == null ? DefaultPlayerSkin.get(who) : info.getSkin(), Math.round(mid - face / 2F), Math.round(18 * s), face);
		d.centeredShadowed(Component.translatable("event.lockout.musical_chairs.pick", name), mid, 64 * s, 1.5F * s, Style.GOLD);
		var list = t.getListOrEmpty("items");
		float cell = 38 * s, y0 = 88 * s;
		for (int i = 0; i < list.size(); i++) {
			ItemStack stack = ((CompoundTag) list.get(i)).read("item", ItemStack.CODEC, minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
			int row = i / 5, inRow = Math.min(5, list.size() - row * 5), index = i;
			float x = mid - inRow * cell / 2 + i % 5 * cell, y = y0 + row * cell, shown = Style.easeBack((age - 0.3F - i * 0.05F) / 0.25F);
			if (shown <= 0) continue;
			boolean free = !stack.isEmpty() && !taken;
			float o = free ? widget("pocket" + i, x, y, cell, cell, b -> {
				taken = true;
				UiSounds.play(SoundEvents.UI_LOOM_SELECT_PATTERN.value(), 1.2F, 0.7F);
				ClientMatch.send("event", "chair_pick", index);
			}) : 0;
			d.rect(x + 1.5F, y + 1.5F, cell - 3, cell - 3, Style.mix(0xFF1B1D23, 0xFF4A3F22, o));
			d.frame(x + 1.5F, y + 1.5F, cell - 3, cell - 3, Style.mix(Style.LINE, Style.GOLD, o));
			if (stack.isEmpty()) continue;
			d.at(x + cell / 2, y + cell / 2, shown * (cell - 10) / 16F * (1 + 0.15F * o), () -> {
				d.g.item(stack, -8, -8);
				d.g.itemDecorations(font, stack, -8, -8);
			});
			if (o > 0) d.g.setTooltipForNextFrame(font, stack, d.g.mouseX(), d.g.mouseY());
		}
		float y = y0 + 2 * cell + 12 * s;
		d.bar(mid - 95 * s, y, 190 * s, 3, left / 280F, left < 100 ? Style.BAD : Style.GOLD);
		d.centered(Component.translatable("event.lockout.musical_chairs.hurry"), mid, y + 8 * s, 0.9F * s, Style.MUTED);
		if (t.getIntOr("more", 0) > 0) d.centered(Component.translatable("event.lockout.musical_chairs.more", t.getIntOr("more", 0)), mid, y + 20 * s, 0.9F * s, Style.MUTED);
	}
}
