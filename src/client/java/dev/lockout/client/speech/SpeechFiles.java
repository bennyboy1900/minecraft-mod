package dev.lockout.client.speech;

import dev.lockout.Lockout;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The recogniser and its two languages are too big for the mod. They are fetched once, quietly, as soon as somebody plays
 * random events, and every file has to be exactly the one we know.
 */
final class SpeechFiles {
	/** @param keep what to unpack, the first folder of the path is left away */
	private record Part(String name, long size, String hash, String keep, List<String> places) {
	}

	private static final List<Part> PARTS = List.of(
			new Part("vosk-0.3.45", 25_861_916, "9e38e96e4448a41d889bb254b2f8424945554945c6e77e1cd97a3d8633fac2ba", null, List.of(
					"https://repo1.maven.org/maven2/com/alphacephei/vosk/0.3.45/vosk-0.3.45.jar",
					"https://maven-central.storage-download.googleapis.com/maven2/com/alphacephei/vosk/0.3.45/vosk-0.3.45.jar")),
			new Part("de-0.15", 46_499_967, "b7e53c90b1f0a38456f4cd62b366ecd58803cd97cd42b06438e2c131713d5e43", "vosk-model-small-de-0.15", List.of(
					"https://huggingface.co/csukuangfj/vosk-models/resolve/main/asr/de/vosk-model-small-de-0.15.zip",
					"https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip",
					"https://huggingface.co/localstack/vosk-models/resolve/main/vosk-model-small-de-0.15.zip")),
			new Part("en-0.15", 41_205_931, "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498", "vosk-model-small-en-us-0.15", List.of(
					"https://huggingface.co/localstack/vosk-models/resolve/main/vosk-model-small-en-us-0.15.zip",
					"https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip")));

	private static volatile long loaded;

	private SpeechFiles() {
	}

	static Path folder(int part) {
		return FabricLoader.getInstance().getGameDir().resolve("rambazamba").resolve("speech").resolve(PARTS.get(part).name);
	}

	static Path library() {
		return folder(0);
	}

	static Path model(String language) {
		return folder(language.equals("de") ? 1 : 2);
	}

	/** 0 to 1 */
	static float progress() {
		return Math.clamp(loaded / (float) PARTS.stream().mapToLong(Part::size).sum(), 0, 1);
	}

	/** Takes as long as it takes. */
	static void fetch() throws IOException, InterruptedException {
		loaded = 0;
		long before = 0;
		try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build()) {
			for (int i = 0; i < PARTS.size(); i++) {
				if (!Files.isDirectory(folder(i))) fetch(http, PARTS.get(i), folder(i), before);
				loaded = before += PARTS.get(i).size;
			}
		}
	}

	private static void fetch(HttpClient http, Part part, Path folder, long before) throws IOException, InterruptedException {
		Files.createDirectories(folder.getParent());
		Path file = folder.resolveSibling(part.name + ".part"), open = folder.resolveSibling(part.name + ".open");
		IOException last = null;
		for (String place : part.places) {
			loaded = before;
			try {
				download(http, place, part, file);
				delete(open);
				unpack(file, part.keep == null ? Vosk.platform() : part.keep, open);
				Files.move(open, folder, StandardCopyOption.ATOMIC_MOVE);
				Files.deleteIfExists(file);
				return;
			} catch (IOException e) {
				Lockout.LOGGER.warn("Could not get {} from {}: {}", part.name, URI.create(place).getHost(), e.toString());
				last = e;
			}
		}
		Files.deleteIfExists(file);
		throw last;
	}

	private static void download(HttpClient http, String place, Part part, Path file) throws IOException, InterruptedException {
		HttpResponse<InputStream> answer = http.send(HttpRequest.newBuilder(URI.create(place)).timeout(Duration.ofSeconds(30)).build(), HttpResponse.BodyHandlers.ofInputStream());
		MessageDigest hash;
		try {
			hash = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		try (InputStream in = new DigestInputStream(answer.body(), hash); OutputStream out = Files.newOutputStream(file)) {
			if (answer.statusCode() != 200) throw new IOException("Answer " + answer.statusCode());
			byte[] buffer = new byte[1 << 16];
			long size = 0;
			for (int n; (n = in.read(buffer)) > 0; ) {
				out.write(buffer, 0, n);
				loaded += n;
				if ((size += n) > part.size) throw new IOException("Too much");
			}
		}
		if (!HexFormat.of().formatHex(hash.digest()).equals(part.hash)) throw new IOException("Not the file it should be");
	}

	/** Only what lies in one folder of the archive, without that folder. */
	private static void unpack(Path archive, String inside, Path to) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
			for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
				if (entry.isDirectory() || !entry.getName().startsWith(inside + "/")) continue;
				Path file = to.resolve(entry.getName().substring(inside.length() + 1)).normalize();
				if (!file.startsWith(to)) throw new IOException("Strange path in the archive");
				Files.createDirectories(file.getParent());
				Files.copy(zip, file);
			}
		}
	}

	private static void delete(Path folder) throws IOException {
		if (!Files.exists(folder)) return;
		try (Stream<Path> all = Files.walk(folder)) {
			for (Path p : all.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(p);
		}
	}
}
