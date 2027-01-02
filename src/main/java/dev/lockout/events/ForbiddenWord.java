package dev.lockout.events;

import dev.lockout.core.Forbidden;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityTypes;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Everybody has a word they must not say. All the others read it above their head, only they themselves do not know it.
 * Whoever says it is struck by lightning and gets the next one.
 */
final class ForbiddenWord extends VoiceEvent {
	static final String ID = "forbidden_word";
	/** A new word only counts once the sentence that was going on is over. */
	private static final int FRESH = 60;
	/** Half hearts of the first lightning, and how much more every further one takes. */
	private static final double DAMAGE = 4, GROWTH = 0.15;

	private static final class Secret {
		final String name;
		final Set<Integer> had = new HashSet<>();
		int word, from, hits;

		Secret(String name) {
			this.name = name;
		}
	}

	private final Map<UUID, Secret> secrets = new LinkedHashMap<>();
	private String language = "de";

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("multiplayer");
		g.add(ID, "name_tag", "bad", 3, 180, 1.3, "mic card", Scene::group, ForbiddenWord::new);
		return g.list;
	}

	/** Who plays together talks in one language, even if somebody has set the game to another one. */
	private String language() {
		Map<String, Integer> votes = new HashMap<>();
		for (ServerPlayer p : players()) if (hears(p)) votes.merge(p.clientInformation().language().startsWith("de") ? "de" : "en", 1, Integer::sum);
		return votes.getOrDefault("en", 0) > votes.getOrDefault("de", 0) ? "en" : "de";
	}

	@Override
	protected void closed() {
		language = language();
		each(p -> {
			if (!hears(p)) return;
			Secret secret = new Secret(p.getGameProfile().name());
			secrets.put(p.getUUID(), secret);
			next(secret);
			sound(p, SoundEvents.ENCHANTMENT_TABLE_USE, 1, 0.7F);
		});
		// Nobody who could say anything wrong.
		if (secrets.isEmpty()) endNow();
		else showAll("forbidden_go", new CompoundTag());
	}

	private void next(Secret secret) {
		Set<Integer> taken = new HashSet<>();
		for (Secret s : secrets.values()) if (s != secret || !s.had.isEmpty()) taken.add(s.word);
		secret.word = Forbidden.pick(language, taken, secret.had, new Random(random.nextLong()));
		secret.had.add(secret.word);
		secret.from = time + FRESH;
		match.markDirty();
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		super.write(viewer, tag);
		if (secrets.isEmpty()) return;
		ListTag list = new ListTag();
		secrets.forEach((id, s) -> {
			CompoundTag t = row(id, s);
			// The own one stays a secret, and does not even get to the client.
			if (id.equals(viewer.getUUID())) t.remove("word");
			list.add(t);
		});
		tag.put("words", list);
	}

	private static CompoundTag row(UUID id, Secret s) {
		CompoundTag t = new CompoundTag();
		t.putString("who", id.toString());
		t.putString("name", s.name);
		t.putString("word", Forbidden.words().get(s.word).shown());
		t.putInt("hits", s.hits);
		return t;
	}

	@Override
	protected void said(ServerPlayer player, String what) {
		Secret secret = secrets.get(player.getUUID());
		if (secret == null || time < secret.from || !Forbidden.unpack(what).contains(secret.word)) return;
		secret.hits++;
		CompoundTag tag = row(player.getUUID(), secret);
		for (ServerPlayer p : match.online()) {
			show(p, "forbidden_hit", tag.copy());
			if (p != player) sound(p, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35F, 1.3F);
		}
		next(secret);
		release(EntityTypes.LIGHTNING_BOLT, player.level(), player.position(), b -> b.setVisualOnly(true));
		farParticles(player.level(), ParticleTypes.ELECTRIC_SPARK, player.position().add(0, 1, 0), 60, 0.5, 0.4);
		punish(player, DAMAGE, GROWTH);
	}

	@Override
	protected void stop() {
		if (secrets.isEmpty()) return;
		ListTag list = new ListTag();
		secrets.entrySet().stream().sorted((a, b) -> b.getValue().hits - a.getValue().hits).limit(8).forEach(e -> list.add(row(e.getKey(), e.getValue())));
		CompoundTag tag = new CompoundTag();
		tag.put("rows", list);
		showAll("forbidden_end", tag);
	}
}
