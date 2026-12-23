package dev.lockout.client.ui;

import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

/** Personal options. They are stored on this computer and change nothing for other players. */
public class OptionsScreen extends BaseScreen {
	private final Screen parent;
	private int row;

	public OptionsScreen(Screen parent) {
		super(Component.translatable("lockout.options"));
		this.parent = parent;
	}

	@Override
	protected void draw() {
		ClientOptions o = ClientOptions.get();
		row = 0;
		float w = Math.min(300, width - 20);
		float y = Math.max(6, height / 2F - 122);
		d.rect(width / 2F - w / 2 - 8, y, w + 16, 238, Style.PANEL);
		d.rect(width / 2F - w / 2 - 8, y, w + 16, 2, Style.GOLD);
		d.centered(title, width / 2F, y + 9, 1.3F, Style.GOLD);
		choice("camera", o.camera, List.of("cinematic", "static", "first_person"), v -> o.camera = v, y, w);
		toggle("reduced_motion", o.reducedMotion, v -> o.reducedMotion = v, y, w);
		toggle("skip_intro", o.skipIntro, v -> o.skipIntro = v, y, w);
		toggle("camera_events", o.cameraEvents, v -> o.cameraEvents = v, y, w);
		choice("mini_board", o.miniBoard, List.of("off", "small", "large"), v -> o.miniBoard = v, y, w);
		choice("mini_board_place", o.miniBoardPlace, List.of("bottom_right", "bottom_left", "top_left"), v -> o.miniBoardPlace = v, y, w);
		volume("effect_volume", o.effectVolume, v -> o.effectVolume = v, y, w);
		volume("music_volume", o.musicVolume, v -> o.musicVolume = v, y, w);
		volume("voice_volume", o.voiceVolume, v -> o.voiceVolume = v, y, w);
		button("done", CommonComponents.GUI_DONE, width / 2F - 50, y + 214, 100, 18, Style.GOLD, this::onClose);
	}

	private void row(String id, Component value, Panel.Click click, float top, float w) {
		float x = width / 2F - w / 2;
		float y = top + 26 + row++ * 20.5F;
		float h = widget(id, x, y, w, 18.5F, direction -> {
			UiSounds.click();
			click.run(direction);
			ClientOptions.get().save();
		}, Component.translatable("lockout.options." + id + ".desc"));
		d.card(x, y, w, 18.5F, h, Style.GOLD, 1);
		d.fitted(Component.translatable("lockout.options." + id), x + 8, y + 5.5F, 1, w * 0.58F, Style.WARM);
		d.right(value, x + w - 8, y + 5.5F, d.fit(value, 1, w * 0.35F), Style.GOLD);
	}

	private void choice(String id, String current, List<String> options, Consumer<String> set, float top, float w) {
		row(id, Component.translatable("lockout.options." + id + "." + current), direction ->
				set.accept(options.get(Math.floorMod(options.indexOf(current) + direction, options.size()))), top, w);
	}

	private void toggle(String id, boolean current, Consumer<Boolean> set, float top, float w) {
		row(id, Component.translatable(current ? "lockout.option.on" : "lockout.option.off"), direction -> set.accept(!current), top, w);
	}

	private void volume(String id, int current, Consumer<Integer> set, float top, float w) {
		row(id, Component.literal(current + " %"), direction -> set.accept(Math.floorMod(current + direction * 10, 110)), top, w);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
