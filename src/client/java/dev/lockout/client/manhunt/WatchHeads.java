package dev.lockout.client.manhunt;

import dev.lockout.client.Style;
import dev.lockout.client.ui.BaseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Opens with the inventory key for whoever is out: everybody who is still in, one click away. */
public final class WatchHeads extends BaseScreen {
	public WatchHeads() {
		super(ManhuntView.t("watch"));
	}

	@Override
	protected void draw() {
		List<CompoundTag> stars = ManhuntView.list("stars");
		int columns = Math.clamp(stars.size(), 1, Math.clamp((width - 20) / 84, 1, 5));
		int rows = (stars.size() + columns - 1) / Math.max(1, columns);
		float cw = 84, ch = 58, x = width / 2F - columns * cw / 2, y = Math.max(34, height / 2F - rows * ch / 2);
		d.centered(title, width / 2F, y - 22, 1.5F, Style.GOLD);
		String now = ManhuntView.data().getStringOr("star", "");
		for (int i = 0; i < stars.size(); i++) {
			CompoundTag s = stars.get(i);
			String id = s.getStringOr("id", "");
			float cx = x + i % columns * cw, cy = y + i / columns * ch;
			int color = s.getBooleanOr("runs", false) ? ManhuntView.BLUE : ManhuntView.RED;
			float over = widget("star" + id, cx + 2, cy + 2, cw - 4, ch - 4, b -> {
				ManhuntView.jump(s);
				onClose();
			}, ManhuntView.name(s), ManhuntView.t(id.equals(now) ? "click_inside" : "click_jump"));
			d.card(cx + 2, cy + 2, cw - 4, ch - 4, over, color, 1);
			ManhuntView.face(d, s, cx + cw / 2 - 12, cy + 7, 24);
			d.fittedCentered(ManhuntView.name(s), cx + cw / 2, cy + 35, 0.85F, cw - 12, Style.WARM);
			Component where = s.contains("far") ? ManhuntView.t("far", s.getIntOr("far", 0)) : Component.translatable("lockout.dimension." + s.getStringOr("world", "overworld"));
			d.fittedCentered(where, cx + cw / 2, cy + 44, 0.7F, cw - 12, Style.MUTED);
			d.bar(cx + 8, cy + ch - 7, cw - 16, 1.5F, s.getFloatOr("hp", 1), color);
		}
		if (stars.isEmpty()) d.centered(ManhuntView.t("nobody"), width / 2F, height / 2F, 1, Style.MUTED);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Minecraft.getInstance().options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!ManhuntView.watching()) onClose();
	}
}
