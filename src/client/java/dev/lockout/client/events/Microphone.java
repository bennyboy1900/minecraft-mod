package dev.lockout.client.events;

import dev.lockout.Lockout;
import dev.lockout.core.Clip;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.lwjgl.openal.ALUtil;

import java.nio.ShortBuffer;
import java.util.Arrays;
import java.util.List;

/**
 * One recording. The microphone is only open from the moment the player presses record until they stop or the time is up,
 * and it works on a thread of its own, because opening it can take a while.
 */
public final class Microphone {
	public enum State {OPENING, RECORDING, DONE, FAILED}

	private static final int[] RATES = {Clip.RATE, 44100, 48000, 16000};

	private final short[] samples = new short[Clip.LONGEST];
	private volatile int length;
	private volatile State state = State.OPENING;
	private volatile boolean stopped;

	private Microphone() {
	}

	/** Names of all microphones, empty if there are none. */
	public static List<String> devices() {
		try {
			List<String> list = ALUtil.getStringList(0, ALC11.ALC_CAPTURE_DEVICE_SPECIFIER);
			return list == null ? List.of() : list;
		} catch (RuntimeException | LinkageError e) {
			Lockout.LOGGER.warn("Could not ask for microphones", e);
			return List.of();
		}
	}

	/** @param device empty for the one the system uses */
	public static Microphone record(String device) {
		Microphone mic = new Microphone();
		Thread thread = new Thread(() -> mic.run(device), "Lockout microphone");
		thread.setDaemon(true);
		thread.start();
		return mic;
	}

	public State state() {
		return state;
	}

	public void stop() {
		stopped = true;
	}

	public boolean over() {
		return state == State.DONE || state == State.FAILED;
	}

	public int length() {
		return length;
	}

	/** What has been recorded so far. The part up to {@link #length()} never changes any more. */
	public short[] samples() {
		return samples;
	}

	public short[] result() {
		return Arrays.copyOf(samples, length);
	}

	private void run(String wanted) {
		long device = 0;
		try {
			int rate = 0;
			// One that has been unplugged since is no reason to give up.
			for (String name : wanted.isEmpty() ? new String[]{null} : new String[]{wanted, null}) {
				for (int r : RATES) {
					device = ALC11.alcCaptureOpenDevice(name, r, AL10.AL_FORMAT_MONO16, r / 2);
					rate = r;
					if (device != 0) break;
				}
				if (device != 0) break;
			}
			if (device == 0) {
				state = State.FAILED;
				return;
			}
			ALC11.alcCaptureStart(device);
			if (ALC10.alcGetError(device) != ALC10.ALC_NO_ERROR) {
				state = State.FAILED;
				return;
			}
			capture(device, rate);
			ALC11.alcCaptureStop(device);
			state = length == 0 ? State.FAILED : State.DONE;
		} catch (InterruptedException e) {
			state = State.FAILED;
		} catch (RuntimeException | LinkageError e) {
			Lockout.LOGGER.warn("Recording failed", e);
			state = State.FAILED;
		} finally {
			if (device != 0) ALC11.alcCaptureCloseDevice(device);
		}
	}

	private void capture(long device, int rate) throws InterruptedException {
		short[] raw = new short[(int) ((long) samples.length * rate / Clip.RATE)];
		int count = 0;
		long quiet = System.nanoTime();
		while (count < raw.length) {
			int ready = Math.min(ALC10.alcGetInteger(device, ALC11.ALC_CAPTURE_SAMPLES), raw.length - count);
			if (ready > 0) {
				// The player only starts when the screen says so, and that is now.
				state = State.RECORDING;
				ShortBuffer part = BufferUtils.createShortBuffer(ready);
				ALC11.alcCaptureSamples(device, part, ready);
				part.get(raw, count, ready);
				count += ready;
				quiet = System.nanoTime();
				short[] done = rate == Clip.RATE ? raw : Clip.convert(Arrays.copyOf(raw, count), 1, rate);
				int now = Math.min(samples.length, rate == Clip.RATE ? count : done.length);
				System.arraycopy(done, length, samples, length, now - length);
				length = now;
			} else if (System.nanoTime() - quiet > 3_000_000_000L) return;
			if (stopped) return;
			Thread.sleep(10);
		}
	}
}
