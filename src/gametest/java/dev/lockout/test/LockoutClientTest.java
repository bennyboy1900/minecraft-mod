package dev.lockout.test;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.QuickStart;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

/** Plays real rounds in a real client. With -Dlockout.console=folder it runs scripts from there instead, on a server if -Dlockout.join names one. */
public final class LockoutClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		String console = System.getProperty("lockout.console");
		String join = System.getProperty("lockout.join");
		if (join != null) {
			context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(join), new ServerData("test", join, ServerData.Type.OTHER), false, null));
			context.waitFor(client -> ClientMatch.present && client.player != null, 1200);
			new Console(context, null, java.nio.file.Path.of(console)).run();
		} else if (console != null) {
			try (TestSingleplayerContext world = world(context)) {
				new Console(context, world, java.nio.file.Path.of(console)).run();
			}
		}
	}

	static TestSingleplayerContext world(ClientGameTestContext context) {
		TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(state -> {
			state.setSeed("lockout");
			state.setAllowCommands(true);
			state.setWorldType(state.getNormalPresetList().stream().filter(LockoutClientTest::isLockout).findFirst().orElseThrow());
		}).create();
		context.waitFor(client -> ClientMatch.present, 400);
		return world;
	}

	private static boolean isLockout(WorldCreationUiState.WorldTypeEntry entry) {
		return entry.preset() != null && entry.preset().is(QuickStart.PRESET);
	}
}
