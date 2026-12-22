package dev.lockout.client.hud;

import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.events.EventsHud;
import dev.lockout.core.GameState;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Registers the own HUD and takes vanilla parts away while the show has the screen. */
public final class Huds {
	private Huds() {
	}

	public static void init() {
		HudElementRegistry.addLast(Lockout.id("auction"), guarded(AuctionHud::draw));
		HudElementRegistry.addLast(Lockout.id("game"), guarded(g -> {
			if (ClientMatch.isEvents()) EventsHud.draw(g);
			else GameHud.draw(g);
		}));
		HudElementRegistry.addLast(Lockout.id("announcements"), guarded(Announcements::draw));
		for (Identifier id : List.of(VanillaHudElements.HOTBAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR,
				VanillaHudElements.AIR_BAR, VanillaHudElements.INFO_BAR, VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.EXPERIENCE_LEVEL,
				VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.MOB_EFFECTS)) {
			HudElementRegistry.replaceElement(id, before -> (graphics) -> {
				if (!CameraRig.onStage()) before.extractRenderState(graphics);
			});
		}
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, before -> graphics -> {
			if (!CameraRig.onStage() || ClientMatch.state == GameState.LOBBY) before.extractRenderState(graphics);
		});
	}

	private static HudElement guarded(HudElement element) {
		return graphics -> {
			if (ClientMatch.present) element.extractRenderState(graphics);
		};
	}
}
