package dev.lockout.core;

import dev.lockout.events.DubSounds;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipTest {
	/** A tone with silence before and after it. */
	private static short[] tone(int before, int length, int after, double loud) {
		short[] pcm = new short[before + length + after];
		for (int i = 0; i < length; i++) pcm[before + i] = (short) (Math.sin(i * 2 * Math.PI * 440 / Clip.RATE) * loud);
		return pcm;
	}

	@Test
	void survivesTheSqueezing() {
		short[] pcm = tone(0, Clip.RATE, 0, 20000), back = Clip.unpack(Clip.pack(pcm));
		assertEquals(pcm.length, back.length);
		double error = 0, power = 0;
		for (int i = 200; i < pcm.length; i++) {
			error += Math.pow(pcm[i] - back[i], 2);
			power += Math.pow(pcm[i], 2);
		}
		assertTrue(10 * Math.log10(power / error) > 25, "more than 25 dB above the noise");
	}

	@Test
	void theLongestFitsIntoOnePacket() {
		byte[] data = Clip.pack(new short[Clip.LONGEST + 5000]);
		assertEquals(Clip.MOST_BYTES, data.length);
		assertTrue(Clip.valid(data) && data.length < 32000);
		assertFalse(Clip.valid(new byte[Clip.MOST_BYTES + 1]));
		assertFalse(Clip.valid(new byte[0]));
	}

	@Test
	void rubbishDoesNotBreakAnything() {
		Random random = new Random(1);
		for (int i = 0; i < 200; i++) {
			byte[] data = new byte[random.nextInt(3000)];
			random.nextBytes(data);
			assertEquals(Clip.samples(data), Clip.unpack(data).length);
		}
	}

	@Test
	void cutsSilenceAndEvensOutLoudness() {
		short[] quiet = Clip.polish(tone(Clip.RATE, Clip.RATE / 2, Clip.RATE, 2000));
		assertTrue(Math.abs(quiet.length - Clip.RATE / 2) < Clip.RATE / 10, "half a second is left");
		int peak = 0;
		for (short s : quiet) peak = Math.max(peak, Math.abs(s));
		assertTrue(peak > 25000 && peak <= 29500);
		assertNull(Clip.polish(new short[Clip.RATE]));
		assertNull(Clip.polish(new short[3]));
	}

	@Test
	void convertsRates() {
		assertEquals(Clip.RATE, Clip.convert(new short[88200], 2, 44100).length);
		assertEquals(Clip.RATE, Clip.convert(new short[16000], 1, 16000).length);
	}

	@Test
	void everySoundBelongsToItself() {
		assertTrue(DubSounds.ALL.size() > 100);
		for (DubSounds.Sound s : DubSounds.ALL.values()) assertEquals(s.id(), DubSounds.of(s.sample()));
		assertEquals("", DubSounds.of("music.menu"));
	}

	@Test
	void knowsWhatIsAlike() {
		short[] original = tone(0, Clip.RATE / 2, 0, 20000), quiet = tone(Clip.RATE / 3, Clip.RATE / 2, Clip.RATE / 4, 3000), noise = new short[Clip.RATE];
		Random random = new Random(5);
		for (int i = 0; i < noise.length; i++) noise[i] = (short) (random.nextGaussian() * 5000);
		assertTrue(Likeness.of(original, original) > 0.99F);
		assertTrue(Likeness.of(original, quiet) > 0.8F, "neither loudness nor silence around it matter");
		assertTrue(Likeness.of(original, noise) < 0.3F);
		assertEquals(0, Likeness.of(original, new short[Clip.RATE]));
	}
}
