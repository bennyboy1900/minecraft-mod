package dev.lockout.client.speech;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import dev.lockout.core.Spoken;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The speech recogniser Vosk (Apache 2.0). Runs entirely on this computer, no voice ever leaves it. */
final class Vosk {
	static final int RATE = 16000;
	private static final int GUESSES = 8;

	private interface Lib extends Library {
		void vosk_set_log_level(int level);

		Pointer vosk_model_new(byte[] path);

		void vosk_model_free(Pointer model);

		Pointer vosk_recognizer_new(Pointer model, float rate);

		Pointer vosk_recognizer_new_grm(Pointer model, float rate, byte[] words);

		void vosk_recognizer_set_words(Pointer recognizer, int on);

		void vosk_recognizer_set_max_alternatives(Pointer recognizer, int most);

		int vosk_recognizer_accept_waveform_s(Pointer recognizer, short[] samples, int length);

		Pointer vosk_recognizer_final_result(Pointer recognizer);

		void vosk_recognizer_reset(Pointer recognizer);

		void vosk_recognizer_free(Pointer recognizer);
	}

	private static Lib lib;

	private Vosk() {
	}

	/** The folder in the archive for this computer, null if there is nothing for it. */
	static String platform() {
		String os = System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT), arch = System.getProperty("os.arch");
		boolean usual = arch.equals("amd64") || arch.equals("x86_64");
		if (os.contains("win")) return usual ? "win32-x86-64" : null;
		if (os.contains("mac")) return "darwin";
		return os.contains("linux") && usual ? "linux-x86-64" : null;
	}

	static synchronized void load(Path folder) {
		if (lib != null) return;
		// Windows does not look for them next to the file that needs them.
		for (String first : List.of("libwinpthread-1.dll", "libgcc_s_seh-1.dll", "libstdc++-6.dll")) {
			if (Files.exists(folder.resolve(first))) NativeLibrary.getInstance(folder.resolve(first).toAbsolutePath().toString());
		}
		String name = platform().startsWith("win") ? "libvosk.dll" : platform().equals("darwin") ? "libvosk.dylib" : "libvosk.so";
		lib = Native.load(folder.resolve(name).toAbsolutePath().toString(), Lib.class);
		lib.vosk_set_log_level(-1);
	}

	private static byte[] text(String text, Charset charset) {
		byte[] bytes = text.getBytes(charset), out = new byte[bytes.length + 1];
		System.arraycopy(bytes, 0, out, 0, bytes.length);
		return out;
	}

	/** One language. Not to be used by two threads at once. */
	static final class Ear implements AutoCloseable {
		private final Pointer model, names, guesses, free;

		Ear(Path folder, List<String> vocabulary) {
			// The library opens files the way old C programs do, in the code page of the computer.
			model = lib.vosk_model_new(text(folder.toAbsolutePath().toString(), Charset.forName(System.getProperty("native.encoding", "UTF-8"))));
			if (model == null) throw new IllegalStateException("No speech model in " + folder);
			JsonArray words = new JsonArray();
			vocabulary.forEach(words::add);
			words.add("[unk]");
			byte[] grammar = text(words.toString(), StandardCharsets.UTF_8);
			names = lib.vosk_recognizer_new_grm(model, RATE, grammar);
			guesses = lib.vosk_recognizer_new_grm(model, RATE, grammar);
			free = lib.vosk_recognizer_new(model, RATE);
			if (names == null || guesses == null || free == null) throw new IllegalStateException("The recogniser does not start");
			lib.vosk_recognizer_set_max_alternatives(guesses, GUESSES);
			for (Pointer p : List.of(names, guesses, free)) lib.vosk_recognizer_set_words(p, 1);
		}

		Spoken.Heard listen(short[] samples) {
			List<Spoken.Guess> list = new ArrayList<>();
			float best = 0;
			for (JsonElement e : run(guesses, samples).getAsJsonArray("alternatives")) {
				JsonObject o = e.getAsJsonObject();
				float score = o.get("confidence").getAsFloat();
				if (list.isEmpty()) best = score;
				list.add(new Spoken.Guess(best - score, words(o)));
			}
			// The first one is what the other recogniser says too, and that one knows how sure it is.
			if (!list.isEmpty()) list.removeFirst();
			return new Spoken.Heard(words(run(names, samples)), list, words(run(free, samples)));
		}

		private static JsonObject run(Pointer recognizer, short[] samples) {
			lib.vosk_recognizer_reset(recognizer);
			lib.vosk_recognizer_accept_waveform_s(recognizer, samples, samples.length);
			return JsonParser.parseString(lib.vosk_recognizer_final_result(recognizer).getString(0, "UTF-8")).getAsJsonObject();
		}

		private static List<Spoken.Word> words(JsonObject from) {
			List<Spoken.Word> list = new ArrayList<>();
			if (from.has("result")) for (JsonElement e : from.getAsJsonArray("result")) {
				JsonObject o = e.getAsJsonObject();
				list.add(new Spoken.Word(o.get("word").getAsString(), o.has("conf") ? o.get("conf").getAsFloat() : 1, o.get("start").getAsFloat(), o.get("end").getAsFloat()));
			}
			return list;
		}

		@Override
		public void close() {
			for (Pointer p : List.of(names, guesses, free)) lib.vosk_recognizer_free(p);
			lib.vosk_model_free(model);
		}
	}
}
