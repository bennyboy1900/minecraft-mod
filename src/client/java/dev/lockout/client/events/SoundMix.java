package dev.lockout.client.events;

import dev.lockout.Lockout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Shuffles all sounds of the game once. A door that moos keeps mooing until the event is over. */
public final class SoundMix {
	/** Sounds that are heard all the time get something short and clear, that is where the joke is. */
	private static final List<String> LOUD = List.of("entity.cow.ambient", "entity.chicken.ambient", "entity.villager.no", "entity.villager.yes", "entity.pig.ambient", "entity.sheep.ambient",
			"entity.cat.ambient", "entity.goat.screaming.ambient", "entity.donkey.ambient", "block.anvil.land", "block.bell.use", "block.glass.break", "entity.player.burp", "entity.player.levelup",
			"entity.creeper.primed", "entity.ghast.scream", "block.note_block.bit", "block.note_block.cow_bell", "entity.witch.celebrate", "entity.wolf.ambient", "entity.parrot.ambient",
			"block.slime_block.fall", "entity.firework_rocket.launch", "entity.generic.explode", "ui.toast.challenge_complete", "entity.dolphin.play", "entity.frog.ambient", "entity.turtle.ambient_land");
	private static Map<Identifier, Identifier> table;
	private static int made;

	private SoundMix() {
	}

	public static WeighedSoundEvents swap(Identifier id, SoundSource source, WeighedSoundEvents before) {
		EventView.Live live = Minecraft.getInstance().isSameThread() ? EventView.get("sound_swap") : null;
		if (live == null || before == null || source == SoundSource.MUSIC || source == SoundSource.RECORDS || source == SoundSource.AMBIENT || source == SoundSource.VOICE || source == SoundSource.UI && !id.getPath().startsWith("ui.button")
				|| id.getNamespace().equals(Lockout.MOD_ID) || tooLong(id.getPath())) return before;
		int seed = live.data().getIntOr("seed", 1);
		if (table == null || made != seed) build(seed);
		Identifier other = table.get(id);
		WeighedSoundEvents found = other == null ? null : Minecraft.getInstance().getSoundManager().getSoundEvent(other);
		return found == null ? before : found;
	}

	private static boolean tooLong(String path) {
		return path.contains("loop") || path.startsWith("music") || path.startsWith("ambient") || path.startsWith("weather") || path.contains("elytra") || path.contains("inside") || path.contains("riding")
				|| path.startsWith("intentionally") || path.contains("rolling") || path.startsWith("event.") || path.contains("nearby");
	}

	private static void build(int seed) {
		Random random = new Random(seed);
		List<Identifier> from = new ArrayList<>(), often = new ArrayList<>();
		for (Identifier id : BuiltInRegistries.SOUND_EVENT.keySet()) {
			if (!id.getNamespace().equals("minecraft") || tooLong(id.getPath())) continue;
			from.add(id);
		}
		from.sort(null);
		for (Identifier id : from) {
			String p = id.getPath();
			if (p.endsWith(".step") || p.endsWith(".hit") || p.endsWith(".break") || p.endsWith(".place") || p.startsWith("entity.player.") || p.startsWith("entity.item") || p.startsWith("block.chest") || p.contains("door") || p.startsWith("entity.zombie")
					|| p.startsWith("entity.skeleton") || p.startsWith("ui.") || p.startsWith("item.armor")) often.add(id);
		}
		List<Identifier> to = new ArrayList<>(from);
		Collections.shuffle(to, random);
		table = new HashMap<>();
		for (int i = 0; i < from.size(); i++) table.put(from.get(i), to.get(i));
		for (Identifier id : often) if (random.nextInt(100) < 80) table.put(id, Identifier.withDefaultNamespace(LOUD.get(random.nextInt(LOUD.size()))));
		made = seed;
	}
}
