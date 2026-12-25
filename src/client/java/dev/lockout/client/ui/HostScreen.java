package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.core.GameState;
import net.minecraft.network.chat.Component;

/** Match menu: skip, resume, abort. Everybody can open it for the options, only the host can steer. */
public class HostScreen extends BaseScreen {
	private boolean sure;

	public HostScreen() {
		super(Component.translatable("key.lockout.host_menu"));
	}

	@Override
	protected void draw() {
		float w = 190;
		float x = width / 2F - w / 2;
		float y = height / 2F - 96;
		d.rect(x - 8, y, w + 16, 196, Style.PANEL);
		d.rect(x - 8, y, w + 16, 2, Style.GOLD);
		d.centered(title, width / 2F, y + 10, 1.3F, Style.GOLD);
		d.fittedCentered(Component.translatable("lockout.state." + ClientMatch.state.name().toLowerCase(java.util.Locale.ROOT)), width / 2F, y + 26, 0.9F, w, Style.MUTED);
		float by = y + 40;
		if (ClientMatch.host && ClientMatch.state != GameState.LOBBY) {
			if (ClientMatch.interrupted) {
				button("resume", Component.translatable("lockout.host.resume"), x, by, w, 20, Style.GOOD, () -> {
					ClientMatch.send("resume", 0);
					onClose();
				});
			} else {
				button("skip", Component.translatable("lockout.host.skip"), x, by, w, 20, Style.GOLD, () -> ClientMatch.send("skip", 0), Component.translatable("lockout.host.skip.desc"));
			}
			by += 24;
			if (ClientMatch.isEvents() && ClientMatch.state.isPlaying() && !ClientMatch.interrupted) {
				button("end_run", Component.translatable("lockout.host.end_run"), x, by, w, 20, Style.GOOD, () -> {
					ClientMatch.send("end_run", 0);
					onClose();
				}, Component.translatable("lockout.host.end_run.desc"));
				by += 24;
			}
			button("abort", Component.translatable(sure ? "lockout.host.abort_sure" : "lockout.host.abort"), x, by, w, 20, Style.BAD, () -> {
				if (sure) {
					ClientMatch.send("lobby", 0);
					onClose();
				}
				sure = true;
			});
			by += 24;
		}
		button("settings", Component.translatable("lockout.settings"), x, by, w, 20, Style.GOLD, () -> minecraft.gui.setScreen(new SettingsScreen()));
		by += 24;
		button("options", Component.translatable("lockout.options"), x, by, w, 20, Style.WARM, () -> minecraft.gui.setScreen(new OptionsScreen(this)));
		button("close", Component.translatable("gui.back"), x, by + 24, w, 20, Style.LINE, this::onClose);
	}
}
