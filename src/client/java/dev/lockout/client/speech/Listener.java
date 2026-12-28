package dev.lockout.client.speech;

import dev.lockout.Lockout;
import dev.lockout.core.Spoken;
import net.minecraft.core.registries.BuiltInRegistries;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;

import java.nio.ShortBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Listens all the time while an event wants it to. Cuts the voice out of the noise, and whenever somebody has finished
 * saying something, the recognisers get to hear it.
 */
public final class Listener {
	/** @param text everything that was understood, only for the eyes of the speaker */
	public record Utterance(String text, List<List<Spoken.Phrase>> options) {
	}

	public enum Files {MISSING, LOADING, READY, FAILED}

	/** 20 milliseconds. */
	private static final int FRAME = Vosk.RATE / 50;
	/** In frames: before the voice, silence that ends it, longest and shortest one. */
	private static final int BEFORE = 15, PAUSE = 18, LONGEST = 300, SHORTEST = 6;
	private static final double QUIETEST = 90;
	private static final int[] RATES = {Vosk.RATE, 48000, 44100};

	private static final ExecutorService FETCHER = thread("Lockout speech files");
	private static volatile Files files = Files.MISSING;
	private static Spoken spoken;
	private static Listener current;

	private final String device;
	private final Queue<Utterance> heard = new ConcurrentLinkedQueue<>();
	private final ExecutorService ears = thread("Lockout speech"), second = thread("Lockout speech 2");
	private final Map<String, Vosk.Ear> languages = new HashMap<>();
	private volatile boolean stopped, broken, able, speaking, voice;
	private volatile float level;

	private Listener(String device) {
		this.device = device;
	}

	private static ExecutorService thread(String name) {
		return Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, name);
			t.setDaemon(true);
			t.setPriority(Thread.NORM_PRIORITY - 1);
			return t;
		});
	}

	public static Spoken spoken() {
		if (spoken == null) spoken = new Spoken(BuiltInRegistries.BLOCK.keySet().stream().filter(id -> id.getNamespace().equals("minecraft")).map(id -> id.getPath()).sorted().toList());
		return spoken;
	}

	// ------------------------------------------------------------------ what it needs

	/** Gets everything ready in the background. Can be called as often as one likes. */
	public static void prepare(boolean again) {
		if (files == Files.LOADING || files == Files.READY || files == Files.FAILED && !again) return;
		if (Vosk.platform() == null) {
			files = Files.FAILED;
			return;
		}
		files = Files.LOADING;
		FETCHER.execute(() -> {
			try {
				SpeechFiles.fetch();
				Vosk.load(SpeechFiles.library());
				files = Files.READY;
				Lockout.LOGGER.info("Speech recognition is ready");
			} catch (Exception | LinkageError e) {
				Lockout.LOGGER.warn("There will be no speech recognition", e);
				files = Files.FAILED;
			}
		});
	}

	public static Files files() {
		return files;
	}

	public static float progress() {
		return SpeechFiles.progress();
	}

	// ------------------------------------------------------------------ on and off

	public static Listener current() {
		return current;
	}

	/** @param device empty for the microphone the system uses */
	public static void start(String device) {
		if (current != null && current.device.equals(device)) return;
		stop();
		prepare(false);
		Listener listener = new Listener(device);
		current = listener;
		listener.ears.execute(listener::open);
		Thread thread = new Thread(listener::capture, "Lockout microphone");
		thread.setDaemon(true);
		thread.start();
	}

	public static void stop() {
		if (current == null) return;
		Listener old = current;
		current = null;
		old.stopped = true;
		old.ears.execute(() -> old.languages.values().forEach(Vosk.Ear::close));
		old.ears.shutdown();
		old.second.shutdown();
	}

	/** The microphone does not work. */
	public boolean broken() {
		return broken;
	}

	/** The recognisers are awake. */
	public boolean able() {
		return able;
	}

	/** Somebody is saying something right now. */
	public boolean speaking() {
		return speaking;
	}

	/** There has been a voice at least once. */
	public boolean voice() {
		return voice;
	}

	/** Loudness, 0 to 1. */
	public float level() {
		return level;
	}

	/** The next thing that was said, null if there is none. */
	public Utterance next() {
		return heard.poll();
	}

	/** Loading the models takes a second or two, and maybe they are still on their way. */
	private void open() {
		try {
			while (files == Files.LOADING && !stopped) Thread.sleep(100);
			if (stopped || files != Files.READY) return;
			for (String language : Spoken.LANGUAGES) languages.put(language, new Vosk.Ear(SpeechFiles.model(language), spoken().vocabulary(language)));
			able = true;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException | LinkageError e) {
			Lockout.LOGGER.warn("Speech recognition does not start", e);
		}
	}

	// ------------------------------------------------------------------ microphone

	/** A microphone that is pulled out may come back, and somebody else may let go of it. */
	private void capture() {
		try {
			while (!stopped) {
				record();
				broken = !stopped;
				level = 0;
				for (int i = 0; i < 20 && !stopped; i++) Thread.sleep(100);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException | LinkageError e) {
			Lockout.LOGGER.warn("The microphone does not work", e);
			broken = true;
		}
	}

	/** Until it is stopped or nothing comes any more. */
	private void record() throws InterruptedException {
		long line = 0;
		int rate = 0;
		// One that has been unplugged since is no reason to give up.
		for (String name : device.isEmpty() ? new String[]{null} : new String[]{device, null}) {
			for (int r : RATES) {
				line = ALC11.alcCaptureOpenDevice(name, r, AL10.AL_FORMAT_MONO16, r);
				rate = r;
				if (line != 0) break;
			}
			if (line != 0) break;
		}
		if (line == 0) return;
		try {
			ALC11.alcCaptureStart(line);
			if (ALC10.alcGetError(line) != ALC10.ALC_NO_ERROR) return;
			int size = rate / 50;
			ShortBuffer buffer = BufferUtils.createShortBuffer(size);
			short[] raw = new short[size];
			long last = System.nanoTime();
			while (!stopped && System.nanoTime() - last < 4_000_000_000L) {
				if (ALC10.alcGetInteger(line, ALC11.ALC_CAPTURE_SAMPLES) < size) {
					Thread.sleep(5);
					continue;
				}
				last = System.nanoTime();
				broken = false;
				ALC11.alcCaptureSamples(line, buffer.clear(), size);
				buffer.get(0, raw);
				frame(rate == Vosk.RATE ? raw.clone() : resample(raw));
			}
			ALC11.alcCaptureStop(line);
		} finally {
			ALC11.alcCaptureCloseDevice(line);
		}
	}

	private static short[] resample(short[] raw) {
		short[] out = new short[FRAME];
		for (int i = 0; i < FRAME; i++) {
			int from = i * raw.length / FRAME, to = Math.max(from + 1, (i + 1) * raw.length / FRAME), sum = 0;
			for (int k = from; k < to; k++) sum += raw[k];
			out[i] = (short) (sum / (to - from));
		}
		return out;
	}

	private final short[] kept = new short[(BEFORE + LONGEST + 2) * FRAME];
	private int length, loud, quiet, spoke;
	private double noise = 200;

	private void frame(short[] samples) {
		double mean = 0, sum = 0;
		for (short s : samples) mean += s;
		mean /= samples.length;
		for (short s : samples) sum += (s - mean) * (s - mean);
		double now = Math.sqrt(sum / samples.length);
		level = (float) Math.clamp((Math.log10(Math.max(1, now)) - 1.7) / 2.1, 0, 1);
		boolean on = now > Math.max(QUIETEST, noise * (speaking ? 1.8 : 3));
		// Falls quickly to what is silence here and rises slowly with a fan or music.
		noise += (now < noise ? 0.15 : speaking ? 0.0005 : 0.004) * (now - noise);
		if (!speaking && length >= BEFORE * FRAME) {
			System.arraycopy(kept, FRAME, kept, 0, length - FRAME);
			length -= FRAME;
		}
		System.arraycopy(samples, 0, kept, length, FRAME);
		length += FRAME;
		if (!speaking) {
			loud = on ? loud + 1 : 0;
			if (loud < 3) return;
			speaking = true;
			quiet = 0;
			spoke = loud;
			return;
		}
		if (on) spoke++;
		quiet = on ? 0 : quiet + 1;
		if (quiet < PAUSE && length + FRAME <= kept.length) return;
		speaking = false;
		loud = 0;
		if (spoke >= SHORTEST) {
			voice = true;
			// A little silence at the end, the recognisers like that.
			hear(Arrays.copyOf(kept, length + Vosk.RATE / 5));
		}
		length = 0;
	}

	// ------------------------------------------------------------------ understanding

	private void hear(short[] samples) {
		if (!able || ears.isShutdown()) return;
		int peak = 1;
		for (short s : samples) peak = Math.max(peak, Math.abs(s));
		float gain = Math.clamp(18000F / peak, 0.5F, 12);
		for (int i = 0; i < samples.length; i++) samples[i] = (short) Math.clamp(samples[i] * gain, Short.MIN_VALUE, Short.MAX_VALUE);
		try {
			ears.execute(() -> understand(samples));
		} catch (java.util.concurrent.RejectedExecutionException e) {
			// Just switched off.
		}
	}

	private void understand(short[] samples) {
		if (stopped) return;
		try {
			CompletableFuture<Spoken.Heard> english = CompletableFuture.supplyAsync(() -> languages.get("en").listen(samples), second);
			Spoken.Heard german = languages.get("de").listen(samples);
			Map<String, Spoken.Heard> both = Map.of("de", german, "en", english.get(20, TimeUnit.SECONDS));
			String text = Spoken.text(both);
			List<List<Spoken.Phrase>> options = spoken().understand(both);
			if (!text.isEmpty() || !options.isEmpty()) heard.add(new Utterance(text, options));
		} catch (Exception e) {
			if (!stopped) Lockout.LOGGER.warn("Could not listen to that", e);
		}
	}
}
