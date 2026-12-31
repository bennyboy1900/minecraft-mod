package dev.lockout.client.hud;

import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventsHud;
import dev.lockout.client.pillars.PillarsHud;
import dev.lockout.client.tutorial.TutorialHud;
import dev.lockout.client.ui.Draw;
import dev.lockout.core.GameState;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Registers the own HUD and takes vanilla parts away while the show has the screen. */
public final class Huds {
	private Huds() {
	}

	public static void init() {
		HudElementRegistry.addFirst(Lockout.id("split"), guarded(g -> dev.lockout.client.events.CrewView.screens(new Draw(g))));
		HudElementRegistry.addFirst(Lockout.id("scope"), guarded(g -> dev.lockout.client.events.SniperView.scope(new Draw(g))));
		HudElementRegistry.addFirst(Lockout.id("railgun"), guarded(g -> dev.lockout.client.events.RailgunView.scope(new Draw(g))));
		HudElementRegistry.addFirst(Lockout.id("blind"), guarded(g -> dev.lockout.client.events.PiggyView.blind(new Draw(g))));
		// Below hearts and hotbar, so nobody loses sight of them.
		HudElementRegistry.addFirst(Lockout.id("lids"), guarded(g -> dev.lockout.client.events.SickView.lids(new Draw(g))));
		// The game darkens the edges of the screen in the shade. The frame lies on top of that.
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Lockout.id("hero_frame"), guarded(g -> dev.lockout.client.events.HeroHud.frame(new Draw(g))));
		HudElementRegistry.addFirst(Lockout.id("nano_visor"), guarded(g -> dev.lockout.client.events.NanoArmor.visor(new Draw(g))));
		HudElementRegistry.addFirst(Lockout.id("sleep"), guarded(g -> dev.lockout.client.events.GeneView.lids(new Draw(g))));
		HudElementRegistry.addLast(Lockout.id("auction"), guarded(AuctionHud::draw));
		HudElementRegistry.addLast(Lockout.id("game"), guarded(g -> {
			if (ClientMatch.isEvents()) EventsHud.draw(g);
			else if (ClientMatch.is("swap")) SwapHud.draw(g);
			else if (ClientMatch.is("market")) MarketHud.draw(g);
			else if (ClientMatch.is("pillars")) PillarsHud.draw(g);
			else if (ClientMatch.is("force")) ForceHud.draw(g);
			else if (ClientMatch.is("quiz")) dev.lockout.client.quiz.QuizHud.draw(g);
			else if (ClientMatch.is("manhunt")) dev.lockout.client.manhunt.ManhuntView.draw(g);
			else if (dev.lockout.client.show.ShowView.on()) dev.lockout.client.show.ShowView.draw(g);
			else if (ClientMatch.is("mole")) dev.lockout.client.mole.MoleHud.draw(g);
			else GameHud.draw(g);
		}));
		HudElementRegistry.addLast(Lockout.id("tutorial"), guarded(TutorialHud::draw));
		HudElementRegistry.addLast(Lockout.id("announcements"), guarded(Announcements::draw));
		HudElementRegistry.addLast(Lockout.id("paused"), guarded(Huds::paused));
		for (Identifier id : List.of(VanillaHudElements.HOTBAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR,
				VanillaHudElements.AIR_BAR, VanillaHudElements.INFO_BAR, VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.EXPERIENCE_LEVEL,
				VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.MOB_EFFECTS,
				VanillaHudElements.SPECTATOR_MENU, VanillaHudElements.SPECTATOR_TOOLTIP)) {
			HudElementRegistry.replaceElement(id, before -> (graphics) -> {
				if (id.equals(VanillaHudElements.HOTBAR) && dev.lockout.client.manhunt.ManhuntView.watching() || dev.lockout.client.show.ShowView.watching()) return;
				if (dev.lockout.client.mole.MoleHud.plain() && (dev.lockout.client.mole.MoleHud.bare() || !id.equals(VanillaHudElements.HOTBAR) && !id.equals(VanillaHudElements.HELD_ITEM_TOOLTIP))) return;
				if (!CameraRig.onStage() && !dev.lockout.client.events.DroneView.flying() && !dev.lockout.client.events.DuoView.filming() && !dev.lockout.client.events.RailgunView.filming() && !(dev.lockout.client.events.BackroomsView.inside() && HANDS.contains(id))) before.extractRenderState(graphics);
			});
		}
		HudElementRegistry.replaceElement(VanillaHudElements.CHAT, before -> graphics -> {
			if (dev.lockout.client.events.DuoView.filming() || dev.lockout.client.events.RailgunView.filming()) return;
			// Makes room for the keys of the events.
			graphics.pose().pushMatrix();
			graphics.pose().translate(0, -dev.lockout.client.events.EventKeys.lift());
			before.extractRenderState(graphics);
			graphics.pose().popMatrix();
		});
		// The wither on the quiz stage is a guest, not a boss.
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, before -> graphics -> {
			if (dev.lockout.client.events.RailgunView.filming()) return;
			if (!ClientMatch.present || !ClientMatch.settings.get("mode").equals("quiz")) {
				// Below the clock of the bots.
				graphics.pose().pushMatrix();
				graphics.pose().translate(0, dev.lockout.client.show.ShowView.below());
				before.extractRenderState(graphics);
				graphics.pose().popMatrix();
			}
		});
		// While events run, the key shows what they do instead.
		HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST, before -> graphics -> {
			if (!ClientMatch.present || !EventsHud.details()) before.extractRenderState(graphics);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, before -> graphics -> {
			if (dev.lockout.client.mole.MoleHud.plain() && dev.lockout.client.mole.MoleHud.crossless()) return;
			if (dev.lockout.client.events.DroneView.flying() || dev.lockout.client.events.SniperView.scoped() || dev.lockout.client.events.RailgunView.scoped() || dev.lockout.client.events.RailgunView.filming() || dev.lockout.client.events.CrewView.split() || dev.lockout.client.events.DuoView.filming()) return;
			if (!CameraRig.onStage() || ClientMatch.state == GameState.LOBBY) before.extractRenderState(graphics);
		});
	}

	/** What is of no use without hands. */
	private static final java.util.Set<Identifier> HANDS = java.util.Set.of(VanillaHudElements.HOTBAR, VanillaHudElements.INFO_BAR, VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HELD_ITEM_TOOLTIP,
			VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOB_EFFECTS);

	/** After loading a world in the middle of a round everything stands still until the host continues. */
	private static void paused(GuiGraphicsExtractor g) {
		if (!ClientMatch.interrupted) return;
		Draw d = new Draw(g);
		float x = d.width() / 2F;
		float y = d.height() / 2F - 52;
		d.rect(x - 110, y, 220, 34, Style.PANEL);
		d.rect(x - 110, y, 220, 2, Style.GOLD);
		d.centered(Component.translatable("lockout.hud.paused"), x, y + 7, 1.2F, Style.GOLD);
		Component how = ClientMatch.host ? Component.translatable("lockout.hud.paused.host", Keys.HOST_MENU.getTranslatedKeyMessage())
				: Component.translatable("lockout.hud.paused.wait");
		d.fittedCentered(how, x, y + 21, 0.85F, 208, Style.WARM);
	}

	private static HudElement guarded(HudElement element) {
		return graphics -> {
			if (ClientMatch.present) element.extractRenderState(graphics);
		};
	}
}
