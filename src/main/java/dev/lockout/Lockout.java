package dev.lockout;

import dev.lockout.core.GameData;
import dev.lockout.game.Match;
import dev.lockout.net.Net;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Lockout implements ModInitializer {
	public static final String MOD_ID = "lockout";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	/** Lobby and auction arena. The dimension only exists in worlds created with the LOCKOUT world type. */
	public static final ResourceKey<Level> STAGE = ResourceKey.create(Registries.DIMENSION, id("stage"));

	private static GameData data;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	public static GameData data() {
		return data;
	}

	@Override
	public void onInitialize() {
		data = GameData.load(FabricLoader.getInstance().getConfigDir().resolve(MOD_ID));
		Sounds.init();
		dev.lockout.game.Marks.init();
		dev.lockout.game.Gadgets.init();
		dev.lockout.market.Specials.init();
		dev.lockout.pillars.Toy.init();
		dev.lockout.pillars.Prop.init();
		dev.lockout.events.Stuff.init();
		dev.lockout.events.Dealer.init();
		dev.lockout.events.Machine.init();
		dev.lockout.world.RoomBlocks.init();
		dev.lockout.events.Sahur.init();
		dev.lockout.events.VapeKid.init();
		dev.lockout.events.VapeSeller.init();
		dev.lockout.events.Trader.init();
		dev.lockout.events.Boeller.init();
		dev.lockout.events.Cracker.init();
		dev.lockout.events.Corsa.init();
		dev.lockout.events.GeneChair.init();
		dev.lockout.events.SportsCars.init();
		dev.lockout.events.HomingArrow.init();
		dev.lockout.events.Hardware.init();
		Net.init();
		Match.init();
		LOGGER.info("LOCKOUT loaded {} tasks, {} rewards and {} handicaps", data.objectives.size(), data.rewards.size(),
				data.handicaps.size());
	}
}
