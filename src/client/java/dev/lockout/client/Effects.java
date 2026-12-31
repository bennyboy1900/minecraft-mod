package dev.lockout.client;

import dev.lockout.client.hud.Announcements;
import dev.lockout.client.hud.ForceHud;
import dev.lockout.client.hud.GameHud;
import dev.lockout.client.hud.MarketHud;
import dev.lockout.client.hud.SwapHud;
import dev.lockout.client.market.MarketClient;
import dev.lockout.client.render.ArenaRenderer;
import dev.lockout.client.render.WorldEffects;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** One-off happenings sent by the server. State always comes with the snapshot, so losing one of these is harmless. */
final class Effects {
	private Effects() {
	}

	static void accept(CompoundTag tag) {
		switch (tag.getStringOr("effect", "")) {
			case "settings" -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(new dev.lockout.client.ui.SettingsScreen());
			case "sound" -> UiSounds.play(tag);
			case "fade_out" -> Announcements.fadeOut();
			case "tutorial" -> dev.lockout.client.tutorial.TutorialClient.accept(tag);
			case "go" -> Announcements.go();
			case "reset" -> LockoutClient.resetVisuals();
			case "event" -> dev.lockout.client.events.EventWorld.accept(tag);
			case "bid" -> ArenaRenderer.bid(tag.getIntOr("team", -1));
			case "passed" -> ArenaRenderer.passed(tag.getIntOr("team", -1));
			case "claim" -> Announcements.claim(tag);
			case "sudden_death" -> Announcements.suddenDeath();
			case "strategic" -> Announcements.strategic(tag);
			case "announce" -> Announcements.simple(net.minecraft.network.chat.Component.translatable(tag.getStringOr("key", ""), tag.getIntOr("number", 0)), Style.GOLD);
			case "compass" -> GameHud.compass(tag);
			case "ores" -> WorldEffects.ores(tag.getLongArray("ores").orElse(new long[0]), tag.getIntOr("ticks", 100));
			case "glow" -> WorldEffects.glow(tag.getIntArray("entities").orElse(new int[0]), tag.getIntOr("ticks", 60));
			case "hook" -> WorldEffects.hook(tag.getIntOr("player", -1), new Vec3(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 0), tag.getDoubleOr("z", 0)), tag.getIntOr("ticks", 0));
			case "swap" -> SwapHud.swapped(tag);
			case "swap_alarm" -> SwapHud.alarm();
			case "swap_death" -> SwapHud.death(tag);
			case "swap_spy" -> SwapHud.spy(tag);
			case "market_catalog" -> MarketClient.catalog(tag);
			case "market_trade" -> MarketHud.trade(tag);
			case "market_event" -> MarketHud.event(tag);
			case "market_tip" -> MarketHud.tip(tag);
			case "force_quest" -> ForceHud.opened(tag);
			case "force_done" -> ForceHud.done(tag);
			case "force_decider" -> ForceHud.decider();
			case "charge_throw" -> dev.lockout.client.render.Charges.thrown(tag);
			case "charge_blast" -> dev.lockout.client.render.Charges.blast(tag);
			case "power" -> dev.lockout.client.render.PowerView.accept(tag);
			case "pillars" -> dev.lockout.client.pillars.PillarsView.accept(tag);
			case "quiz" -> dev.lockout.client.quiz.QuizView.accept(tag);
			case "warlord", "warlord_map", "warlord_note" -> dev.lockout.client.show.WarView.accept(tag.getStringOr("effect", ""), tag);
			case "show", "show_list", "show_star", "show_open", "show_go", "show_event", "show_end" -> dev.lockout.client.show.ShowView.accept(tag.getStringOr("effect", ""), tag);
			case "manhunt" -> dev.lockout.client.manhunt.ManhuntView.accept(tag);
			case "manhunt_role" -> dev.lockout.client.manhunt.ManhuntView.role(tag);
			case "manhunt_caught" -> dev.lockout.client.manhunt.ManhuntView.caught(tag);
			case "mole" -> dev.lockout.client.mole.MoleView.accept(tag);
			case "invsee_pick" -> dev.lockout.client.ui.InvseeScreen.pick(tag);
			case "invsee" -> dev.lockout.client.ui.InvseeScreen.view(tag);
			case "invsee_end" -> dev.lockout.client.ui.InvseeScreen.end(tag.getBooleanOr("gone", false));
			case "review" -> dev.lockout.client.review.ReviewClient.accept(tag);
			case "event_queue" -> dev.lockout.client.ui.QueueScreen.accept(tag);
			case "trick" -> Announcements.trick(tag);
			case "scout" -> CameraRig.scout(tag.getIntOr("ticks", 0), tag.getDoubleOr("radius", 32));
			default -> {
			}
		}
	}
}
