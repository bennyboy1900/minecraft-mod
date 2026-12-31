package dev.kilabor.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.nio.file.Path;

/** Runs scripts in a real client, from the folder that -Dkilabor.console names. */
public final class LabClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		String console = System.getProperty("kilabor.console");
		if (console != null) new Console(context, Path.of(console)).run();
	}
}
