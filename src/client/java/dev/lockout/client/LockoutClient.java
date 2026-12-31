package dev.lockout.client;

import dev.lockout.client.events.EventCamera;
import dev.lockout.client.events.EventView;
import dev.lockout.client.events.EventWorld;
import dev.lockout.client.events.EventsHud;
import dev.lockout.client.hud.Announcements;
import dev.lockout.client.hud.AuctionHud;
import dev.lockout.client.hud.ForceHud;
import dev.lockout.client.hud.GameHud;
import dev.lockout.client.hud.Huds;
import dev.lockout.client.hud.MarketHud;
import dev.lockout.client.hud.SwapHud;
import dev.lockout.client.market.MarketClient;
import dev.lockout.client.pillars.PillarsHud;
import dev.lockout.client.pillars.PillarsView;
import dev.lockout.client.pillars.PropRenderer;
import dev.lockout.client.quiz.QuizInput;
import dev.lockout.client.quiz.QuizView;
import dev.lockout.client.render.ArenaRenderer;
import dev.lockout.client.render.LobbyRenderer;
import dev.lockout.client.render.WorldEffects;
import dev.lockout.client.tutorial.TutorialClient;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.BoardScreen;
import dev.lockout.client.ui.ChoiceScreen;
import dev.lockout.client.ui.ForceScreen;
import dev.lockout.client.ui.HostScreen;
import dev.lockout.client.ui.LoadoutScreen;
import dev.lockout.client.ui.MarketScreen;
import dev.lockout.client.ui.ResultScreen;
import dev.lockout.client.ui.WatchScreen;
import dev.lockout.core.GameState;
import dev.lockout.core.RewardDef;
import dev.lockout.net.SyncPayload;
import dev.lockout.pillars.Prop;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.util.List;

public class LockoutClient implements ClientModInitializer {
	private static long lastFrame;
	private static boolean resultShown;

	@Override
	public void onInitializeClient() {
		Keys.init();
		QuickStart.init();
		LobbyHud.init();
		Huds.init();
		dev.lockout.client.ui.gamble.Exhibit.init();
		dev.lockout.client.show.Parade.init();
		dev.lockout.client.ui.gamble.MogPortrait.init();
		dev.lockout.client.events.HardwareView.init();
		dev.lockout.client.events.TempoView.init();
		dev.lockout.client.events.FeastView.init();
		dev.lockout.client.events.DroneView.init();
		dev.lockout.client.events.SickView.init();
		dev.lockout.client.events.GeneView.init();
		dev.lockout.client.events.BodyPowers.init();
		dev.lockout.client.events.NanoView.init();
		dev.lockout.client.ui.GeneStrand.init();
		dev.lockout.client.events.ExoView.init();
		dev.lockout.client.events.DuoView.init();
		dev.lockout.client.events.BangView.init();
		dev.lockout.client.events.CouncilView.init();
		dev.lockout.client.events.MixerView.init();
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, Prop.TYPE, PropRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.Dealer.TYPE, dev.lockout.client.render.DealerRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.Machine.TYPE, dev.lockout.client.render.MachineRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.Sahur.TYPE, dev.lockout.client.render.SahurRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.VapeKid.TYPE, dev.lockout.client.render.VapeKidRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.VapeSeller.TYPE, dev.lockout.client.render.VapeSellerRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.Trader.DOENERMANN, context -> new dev.lockout.client.render.TraderRenderer(context, "doenermann"));
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.Trader.DOCTOR, context -> new dev.lockout.client.render.TraderRenderer(context, "gene_doctor"));
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.GeneChair.TYPE, dev.lockout.client.render.GeneChairRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.Trader.BOELLER_DEALER, context -> new dev.lockout.client.render.TraderRenderer(context, "boeller_dealer"));
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.Corsa.TYPE, dev.lockout.client.render.CorsaRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.Cracker.TYPE, dev.lockout.client.render.CrackerRenderer::new);
		EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, dev.lockout.events.HomingArrow.TYPE, net.minecraft.client.renderer.entity.TippableArrowRenderer::new);
		ClientPlayNetworking.registerGlobalReceiver(dev.lockout.net.ScreenPayload.TYPE, (payload, context) -> dev.lockout.client.events.CrewView.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(dev.lockout.net.DubPayload.TYPE, (payload, context) -> dev.lockout.client.events.DubView.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(SyncPayload.TYPE, (payload, context) -> receive(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(LockoutClient::reset));
		ClientTickEvents.START_CLIENT_TICK.register(LockoutClient::startTick);
		ClientTickEvents.END_CLIENT_TICK.register(StageMusic::tick);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level == null || client.player == null || client.isPaused()) return;
			ClientMatch.tick();
			CameraRig.tick();
			TutorialClient.tick(client);
			WorldEffects.tick();
			ArenaRenderer.tick();
			EventWorld.tick();
			EventCamera.tick(client.player);
			EventsHud.tick();
			SwapHud.tick();
			ForceHud.tick();
			PillarsView.tick();
			QuizView.tick();
			dev.lockout.client.mole.MoleView.tick();
			dev.lockout.client.manhunt.ManhuntView.tick();
			dev.lockout.client.show.ShowView.tick();
			MarketClient.tick();
			if (ClientMatch.present) Movement.tick(client.player);
			screens(client);
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			long now = Util.getMillis();
			float seconds = Math.min(0.1F, (now - lastFrame) / 1000F);
			lastFrame = now;
			var camera = context.levelState().cameraRenderState.pos;
			if (LobbyRenderer.visible()) LobbyRenderer.render(context.poseStack(), context.submitNodeCollector(), camera, seconds);
			if (ArenaRenderer.visible()) ArenaRenderer.render(context.poseStack(), context.submitNodeCollector(), camera, seconds);
			PillarsView.render(context.poseStack(), context.submitNodeCollector(), camera);
			QuizView.render(context.poseStack(), context.submitNodeCollector(), context.levelState().cameraRenderState, seconds);
			dev.lockout.client.mole.MoleView.render(context.poseStack(), context.submitNodeCollector(), camera, seconds);
			dev.lockout.client.show.ShowView.render(context.poseStack(), context.submitNodeCollector(), camera);
			WorldEffects.render(context.poseStack(), context.submitNodeCollector(), camera);
			dev.lockout.client.render.World3D.lit(true);
			EventWorld.render(context.poseStack(), context.submitNodeCollector(), camera, seconds);
			dev.lockout.client.render.World3D.lit(false);
		});
	}

	private static void receive(SyncPayload payload) {
		switch (payload.topic()) {
			case "match" -> ClientMatch.accept(payload.data());
			case "effect" -> Effects.accept(payload.data());
			default -> {
			}
		}
	}

	private static void reset() {
		ClientMatch.clear();
		dev.lockout.client.events.DubView.clear();
		dev.lockout.client.review.ReviewClient.clear();
		resetVisuals();
	}

	/** Back to a plain client: nothing of a round may survive an abort or a disconnect. */
	public static void resetVisuals() {
		CameraRig.reset();
		TutorialClient.clear();
		WorldEffects.clear();
		ArenaRenderer.clear();
		Announcements.clear();
		GameHud.clear();
		SwapHud.clear();
		ForceHud.clear();
		PillarsView.clear();
		QuizView.clear();
		dev.lockout.client.mole.MoleView.clear();
		dev.lockout.client.manhunt.ManhuntView.clear();
		dev.lockout.client.show.ShowView.clear();
		MarketHud.clear();
		EventView.clear();
		EventWorld.clear();
		EventsHud.clear();
		EventCamera.reset();
		resultShown = false;
		if (Minecraft.getInstance().gui.screen() instanceof BaseScreen screen) screen.onClose();
	}

	/** Our clicks and keys are taken out of the queue before the game sees them. */
	private static void startTick(Minecraft client) {
		dev.lockout.client.review.ReviewClient.tick(client);
		if (client.player != null && ClientMatch.present && ClientMatch.isEvents()) {
			dev.lockout.client.events.Hands.before(client.player);
			dev.lockout.client.events.EventCamera.before(client.player);
		}
		if (client.player == null || client.gui.screen() != null || !ClientMatch.present) return;
		TutorialClient.keys(client);
		QuizInput.keys(client);
		dev.lockout.client.mole.MoleView.keys(client);
		dev.lockout.client.manhunt.ManhuntView.keys(client);
		dev.lockout.client.show.ShowView.keys(client);
		if (LobbyRenderer.aimed()) {
			while (client.options.keyUse.consumeClick()) LobbyRenderer.click(1);
			while (client.options.keyAttack.consumeClick()) LobbyRenderer.click(-1);
		} else if (dev.lockout.client.mole.SkyLobby.aimed()) {
			while (client.options.keyUse.consumeClick()) dev.lockout.client.mole.SkyLobby.click(1);
			while (client.options.keyAttack.consumeClick()) dev.lockout.client.mole.SkyLobby.click(-1);
		} else if (ArenaRenderer.visible()) {
			while (client.options.keyUse.consumeClick()) AuctionHud.click(1, client.options.keyShift.isDown());
			while (client.options.keyAttack.consumeClick()) AuctionHud.click(-1, false);
		}
		while (Keys.HOST_MENU.consumeClick()) client.gui.setScreen(new HostScreen());
		if (ClientMatch.is("swap") && ClientMatch.state.isPlaying()) {
			while (Keys.BOARD.consumeClick() || Keys.LOADOUT.consumeClick()) client.gui.setScreen(SwapHud.watching() ? new WatchScreen() : new ChoiceScreen());
		}
		if (ClientMatch.is("market") && ClientMatch.state.isPlaying() && ClientMatch.team >= 0) {
			while (Keys.BOARD.consumeClick() || Keys.LOADOUT.consumeClick()) client.gui.setScreen(new MarketScreen());
			while (Keys.ABILITY_2.consumeClick()) MarketHud.quickSell(client.options.keyShift.isDown());
		}
		if (ClientMatch.is("force") && ClientMatch.state.isPlaying()) {
			while (Keys.BOARD.consumeClick() || Keys.LOADOUT.consumeClick()) client.gui.setScreen(new ForceScreen());
			while (Keys.ABILITY_2.consumeClick()) if (ClientMatch.team >= 0) ClientMatch.send("force_skip", 0);
		}
		if (ClientMatch.isEvents() && ClientMatch.state.isPlaying()) {
			// A hero counts how long the key is down, a click alone means nothing.
			boolean hero = dev.lockout.client.events.HeroView.hero() != null;
			dev.lockout.client.events.ScooterView.keys(client);
			dev.lockout.client.events.CarView.keys(client);
			dev.lockout.client.events.RacerView.keys(client);
			dev.lockout.client.events.SniperView.keys(client);
			dev.lockout.client.events.NanoView.keys(client);
			while (Keys.SKILL.consumeClick()) {
				if (hero) dev.lockout.client.events.HeroMotion.tapped(false);
				else ClientMatch.send("event", "skill", 0);
			}
			if (hero || dev.lockout.client.events.Bending.element() >= 0) while (client.options.keySwapOffhand.consumeClick()) ClientMatch.send("event", "defend", 0);
		}
		if (ClientMatch.is("pillars")) {
			while (Keys.SKILL.consumeClick()) PillarsHud.press(false);
			while (Keys.BOARD.consumeClick() || Keys.LOADOUT.consumeClick()) PillarsHud.press(true);
		}
		// During the auction everybody bids without another look at the board.
		boolean auction = ClientMatch.state.isAuction() || ClientMatch.state == GameState.LOADOUT_RECAP;
		while (Keys.BOARD.consumeClick()) if (!auction && !ClientMatch.board.isEmpty()) client.gui.setScreen(new BoardScreen(null));
		while (Keys.LOADOUT.consumeClick()) if (!ClientMatch.loadouts.isEmpty()) client.gui.setScreen(new LoadoutScreen());
		abilities(client);
	}

	private static void abilities(Minecraft client) {
		List<RewardDef> active = ClientMatch.team < 0 ? List.of() : ClientMatch.loadout(ClientMatch.team).defs().stream().filter(r -> r.isAbility() && r.active()).toList();
		while (Keys.ABILITY_1.consumeClick()) if (!active.isEmpty()) ClientMatch.send("ability", active.getFirst().id(), -1);
		while (Keys.ABILITY_2.consumeClick()) if (active.size() > 1) ClientMatch.send("ability", active.get(1).id(), -1);
		while (Keys.ABILITY_3.consumeClick()) {
			if (active.size() > 2) {
				ClientMatch.send("ability", active.get(2).id(), -1);
				continue;
			}
			List<RewardDef> strategic = BoardScreen.strategic();
			if (strategic.isEmpty()) continue;
			if (strategic.size() == 1 && strategic.getFirst().direct()) ClientMatch.send("ability", strategic.getFirst().id(), -1);
			else client.gui.setScreen(new BoardScreen(strategic.size() == 1 ? strategic.getFirst().id() : null));
		}
	}

	/** The statistics open once by themselves, after the winners had their moment. */
	private static void screens(Minecraft client) {
		// Whoever is writing down what they think of an event is not interrupted by its windows. They open afterwards.
		if (client.gui.screen() instanceof dev.lockout.client.review.ReviewScreen) return;
		dev.lockout.client.ui.SplitScreen.tick(client);
		dev.lockout.client.ui.gamble.CouncilScreen.tick(client);
		dev.lockout.client.ui.gamble.BetScreen.tick(client);
		dev.lockout.client.ui.gamble.DubScreen.tick(client);
		dev.lockout.client.events.SayView.tick(client);
		dev.lockout.client.events.CouncilView.tick(client);
		dev.lockout.client.ui.PocketScreen.tick(client);
		dev.lockout.client.ui.gamble.GambleScreen.tick(client);
		dev.lockout.client.events.MogView.tick(client);
		if (ClientMatch.state == GameState.AUCTION_INTRO && ClientMatch.stateTicks == 10 && ClientMatch.host && ClientOptions.get().skipIntro) ClientMatch.send("skip", 0);
		if (ClientMatch.state != GameState.CEREMONY) {
			resultShown = false;
			return;
		}
		while (Keys.HOST_MENU.consumeClick() || Keys.BOARD.consumeClick()) client.gui.setScreen(new ResultScreen());
		if (!resultShown && ClientMatch.stateTicks > (ClientMatch.is("mole") ? 25 : 170) && client.gui.screen() == null && ClientMatch.raw.contains("result")) {
			resultShown = true;
			client.gui.setScreen(new ResultScreen());
		}
	}
}
