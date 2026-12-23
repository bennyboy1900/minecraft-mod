package dev.lockout.test;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Takes pictures between two ticks without letting the game go on. The screenshots of the test framework cost two ticks each. */
final class Filmer implements AutoCloseable {
	private final Path folder;
	private final Field part;
	private final ExecutorService writer = Executors.newSingleThreadExecutor();
	private int started, written;

	Filmer(Path folder) {
		this.folder = folder;
		try {
			part = DeltaTracker.Timer.class.getDeclaredField("deltaTickResidual");
			part.setAccessible(true);
		} catch (NoSuchFieldException e) {
			throw new IllegalStateException(e);
		}
	}

	/** One picture, the given part of a tick after the last one. */
	void shoot(Minecraft client, float after) {
		DeltaTracker time = client.getDeltaTracker();
		int number = started++;
		try {
			float before = part.getFloat(time);
			// Everything that asks the game for the time gets the same answer.
			part.setFloat(time, after);
			client.gameRenderer.update(time);
			client.gameRenderer.extract(time, true);
			client.gameRenderer.render();
			RenderSystem.getDevice().createCommandEncoder().submit();
			part.setFloat(time, before);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
		Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> writer.execute(() -> {
			try (image) {
				image.writeToFile(folder.resolve(String.format("%05d.png", number)));
				written++;
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}));
	}

	@Override
	public void close() {
		writer.shutdown();
		try {
			writer.awaitTermination(15, TimeUnit.MINUTES);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		if (written != started) throw new IllegalStateException("Only " + written + " of " + started + " pictures were written");
	}
}
