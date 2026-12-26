package dev.lockout.client.mole;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.LobbyRenderer;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.mole.Town;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The deck of the airship before the shift: a wall with everything that can be set, and the big button. */
public final class SkyLobby {
	private static final double REACH = 26;
	private static final Vec3 WALL_AT = Town.vec(16.46, Town.SKY + 3.25, 0);
	private static final Panel WALL = new Panel(WALL_AT, 90, 540, 180, 38);
	private static final Panel START = new Panel(WALL_AT.add(-0.05, -2.75, 0), 90, 330, 26, 38);
	private static final Panel SIGN = new Panel(WALL_AT.add(-0.05, 2.85, 0), 90, 330, 26, 38);
	private static float time;

	private SkyLobby() {
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		if (!MoleView.gathering()) return;
		time += seconds;
		WALL.begin(pose, out, camera, seconds, REACH);
		LobbyRenderer.aboard(WALL, seconds);
		WALL.frame(-3, -3, 546, 186, 3, 0xFFB87A50, 1);
		WALL.end();
		sign(pose, out, camera, seconds);
		start(pose, out, camera, seconds);
		// The town below glows through the glass in the deck.
		float beat = 0.5F + 0.5F * Mth.sin(time * 1.4F);
		World3D.ring(pose, out, camera, Town.vec(0, Town.SKY + 0.03, 0), 0, 5.4, Style.alpha(0xFFFFB45A, 0.05F + 0.05F * beat), 0);
	}

	private static Component t(String key, Object... args) {
		return Component.translatable("lockout.mole.sky." + key, args);
	}

	private static void sign(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Panel p = SIGN;
		p.begin(pose, out, camera, seconds, 0);
		String word = Component.translatable("lockout.mode.mole").getString().toUpperCase(java.util.Locale.ROOT);
		float step = 24, start = (p.width - step * word.length()) / 2;
		for (int i = 0; i < word.length(); i++) {
			float bob = MoleView.calm() ? 0 : Mth.sin(time * 2 + i * 0.6F) * 0.9F, x = start + i * step;
			boolean lit = i == word.length() - 1 || i == 0;
			p.rect(x, bob, step - 2, 26, lit ? MoleView.PINK : 0xFF2A2430, 0);
			p.rect(x, bob + 24, step - 2, 2, lit ? 0xFFB23A6C : 0xFF453A4E, 1);
			p.centered(Component.literal(word.substring(i, i + 1)), x + step / 2, bob + 4, 2.4F, lit ? Style.INK : Style.WARM, 2);
		}
		p.end();
	}

	private static void start(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Panel p = START;
		p.begin(pose, out, camera, seconds, REACH);
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		int timer = ClientMatch.timer, humans = MoleView.data().getIntOr("humans", 0), bots = MoleView.data().getIntOr("bots", 0), moles = MoleView.data().getIntOr("moles", 1);
		boolean counting = timer > 0;
		float h = p.widget("mole_start", 104, 3, 122, 20, d -> {
			if (!ClientMatch.host) return;
			UiSounds.click();
			ClientMatch.send("mo_start", 0);
		}, t("start"), t(ClientMatch.host ? "start.desc" : "start.host"));
		int base = counting ? Style.mix(0xFF7A2A22, 0xFFB03A30, h) : ClientMatch.host ? Style.mix(0xFF2F6B2A, 0xFF4FAF45, Math.max(h, 0.4F + 0.3F * Mth.sin(time * 4))) : 0xFF33363D;
		p.rect(104, 3, 122, 20, base, 1);
		if (counting) p.rect(104, 21, 122 * (1 - timer / 100F), 2, Style.GOLD, 2);
		p.frame(104, 3, 122, 20, 1.2F, Style.mix(counting ? Style.BAD : ClientMatch.host ? Style.GOOD : Style.LINE, 0xFFFFFFFF, h), 2);
		p.fittedCentered(counting ? t("cancel", (timer + 19) / 20) : t(ClientMatch.host ? "start" : "waiting"), 165, 8.5F, 1.2F, 114, Style.WARM, 3);
		p.item("leather_helmet", 12, 13, 14, 2);
		p.fitted(t("crew", humans, bots), 22, 5, 0.85F, 78, Style.WARM, 2);
		p.fitted(t("crew.hint"), 22, 14.5F, 0.6F, 78, Style.MUTED, 2);
		p.item("netherite_shovel", 240, 13, 14, 2);
		p.fitted(t(moles == 1 ? "mole" : "moles", moles), 251, 5, 0.85F, 76, MoleView.PINK, 2);
		p.fitted(t("moles.hint"), 251, 14.5F, 0.6F, 76, Style.MUTED, 2);
		p.end();
	}

	/** The crosshair rests on something that can be clicked. */
	public static boolean aimed() {
		return MoleView.gathering() && (WALL.aimed() || START.aimed());
	}

	public static void click(int direction) {
		if (START.wantsClick()) START.click(direction);
		else if (WALL.wantsClick()) WALL.click(direction);
	}

	static void hud(Draw d) {
		int timer = ClientMatch.timer;
		if (timer > 0) {
			float part = 1 - timer % 20 / 20F, size = 3.4F + (MoleView.calm() ? 0 : 1.6F * (1 - Style.easeOut(part * 2)));
			d.centeredShadowed(Component.literal(String.valueOf((timer + 19) / 20)), d.width() / 2F, d.height() * 0.24F, size, Style.alpha(Style.GOLD, Math.min(1, 1.6F - part)));
			d.centeredShadowed(t("down"), d.width() / 2F, d.height() * 0.24F + 40, 1, Style.WARM);
		} else if (!aimed()) {
			d.centeredShadowed(t(ClientMatch.host ? "hint.host" : "hint"), d.width() / 2F, d.height() - 58, 0.85F, Style.WARM);
		}
		List<Component> tip = WALL.tooltip() != null ? WALL.tooltip() : START.tooltip();
		if (tip == null || timer > 0 && !START.aimed() || Minecraft.getInstance().gui.screen() != null) return;
		float y = d.height() / 2F + 10;
		for (Component line : tip) {
			float s = d.fit(line, line == tip.getFirst() ? 0.9F : 0.75F, d.width() * 0.6F), w = d.font.width(line) * s;
			d.rect(d.width() / 2F - w / 2 - 3, y - 1.5F, w + 6, 10, Style.PANEL);
			d.centered(line, d.width() / 2F, y, s, line == tip.getFirst() ? Style.GOLD : Style.WARM);
			y += 10;
		}
	}
}
