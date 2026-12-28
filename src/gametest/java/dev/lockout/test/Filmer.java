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
	private Process video;
	private java.io.OutputStream pipe;
	private byte[] row;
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

	/** Everything into one file instead of a picture each, which is many times faster. */
	Filmer(Path folder, int rate) {
		this(folder);
		this.rate = rate;
	}

	private int rate;

	private void stream(com.mojang.blaze3d.platform.NativeImage image) throws IOException {
		int w = image.getWidth(), h = image.getHeight();
		if (video == null) {
			video = new ProcessBuilder("ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", w + "x" + h, "-r", "" + rate, "-i", "-",
					"-c:v", "libx264", "-preset", "ultrafast", "-crf", "12", "-pix_fmt", "yuv420p", folder.resolve("video.mp4").toString()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
			pipe = video.getOutputStream();
			row = new byte[w * h * 4];
		}
		java.nio.ByteBuffer.wrap(row).order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(image.getPixelsABGR());
		pipe.write(row);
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
				if (rate > 0) stream(image);
				else image.writeToFile(folder.resolve(String.format("%05d.png", number)));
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
		if (video != null) try {
			pipe.close();
			video.waitFor();
		} catch (IOException | InterruptedException e) {
			throw new IllegalStateException(e);
		}
		if (written != started) throw new IllegalStateException("Only " + written + " of " + started + " pictures were written");
	}
}
