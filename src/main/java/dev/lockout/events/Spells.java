package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.core.Spell;
import dev.lockout.core.SpokenSpells;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Whoever says "fire" spits fire. Which words do something has to be found out, and everything anybody has found goes into
 * the book of all.
 */
final class Spells extends Magic {
	static final String ID = "spells";
	/** Ticks between two spells of the same player, and after one that came to nothing. */
	private static final int GAP = 8, AGAIN = 16;

	private static final class Mage {
		final Map<Spell, Integer> ready = new EnumMap<>(Spell.class);
		final Deque<Spell> said = new ArrayDeque<>();
		String name = "";
		int next, count;
	}

	private final Map<UUID, Mage> mages = new LinkedHashMap<>();
	private final Set<Spell> found = EnumSet.noneOf(Spell.class);

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mechanics");
		g.add(ID, "enchanted_book", "good", 3, 180, 1.5, "blocks push body spawn", s -> s.players().stream().noneMatch(p -> p.level().dimension() == Lockout.STAGE), Spells::new);
		return g.list;
	}

	@Override
	protected void closed() {
		super.closed();
		each(p -> sound(p, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1, 1.2F));
	}

	@Override
	protected void said(ServerPlayer p, String what) {
		if (p.isSpectator()) return;
		Mage mage = mages.computeIfAbsent(p.getUUID(), id -> new Mage());
		for (Spell spell : SpokenSpells.unpack(what)) if (mage.said.size() < SpokenSpells.MOST && !mage.said.contains(spell)) mage.said.add(spell);
	}

	@Override
	protected void tick() {
		if (time == GRACE) showAll("spell_go", new CompoundTag());
		super.tick();
	}

	@Override
	protected void tick(ServerPlayer p) {
		super.tick(p);
		Mage mage = mages.get(p.getUUID());
		if (mage == null || mage.said.isEmpty() || time < mage.next) return;
		if (p.isSpectator() || p.level().dimension() == Lockout.STAGE) mage.said.clear();
		else use(p, mage, mage.said.poll());
	}

	@Override
	protected void join(ServerPlayer p) {
		super.join(p);
		Mage mage = mages.get(p.getUUID());
		if (mage != null) mage.said.clear();
	}

	private void use(ServerPlayer p, Mage mage, Spell said) {
		int wait = mage.ready.getOrDefault(said, 0) - time;
		if (wait > 0) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("spell", said.ordinal());
			tag.putInt("ticks", wait);
			show(p, "spell_wait", tag);
			mage.next = time + 4;
			return;
		}
		Spell spell = said == Spell.MAGIC ? surprise(p) : said;
		boolean done = spell != null && (said == Spell.MAGIC || cast(p, spell));
		if (!done) {
			mage.ready.put(said, time + AGAIN);
			mage.next = time + GAP;
			CompoundTag tag = new CompoundTag();
			tag.putInt("spell", said.ordinal());
			tag.putInt("ticks", AGAIN);
			show(p, "spell_fizzle", tag);
			particles(p.level(), ParticleTypes.SMOKE, p.getEyePosition().add(p.getLookAngle().scale(0.8)), 10, 0.1, 0.02);
			sound(p, SoundEvents.FIRE_EXTINGUISH, 0.5F, 1.6F);
			return;
		}
		mage.ready.put(said, time + said.rest);
		mage.next = time + GAP;
		mage.count++;
		mage.name = p.getGameProfile().name();
		gesture(p, spell);
		// A little of what it is made of comes out of the hand.
		var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(spell.icon));
		if (item != net.minecraft.world.item.Items.AIR) Prop.crumbs(p.level(), item, p.getEyePosition().add(p.getLookAngle().scale(1.3)).add(0, -0.4, 0), 8, 0.08);
		boolean first = found.add(said);
		CompoundTag tag = person(p);
		tag.remove("id");
		tag.putString("who", p.getUUID().toString());
		tag.putInt("spell", said.ordinal());
		if (spell != said) tag.putInt("into", spell.ordinal());
		tag.putInt("ticks", said.rest);
		tag.putBoolean("first", first);
		for (ServerPlayer o : match.online()) show(o, "spell_cast", tag.copy());
		if (!first) return;
		// Also for whoever comes later.
		data.putIntArray("found", found.stream().mapToInt(Spell::ordinal).toArray());
		match.markDirty();
	}

	/** Hocus-pocus: any of the others. If one has nothing to work on, it is the next one's turn. */
	private Spell surprise(ServerPlayer p) {
		for (int i = 0; i < 8; i++) {
			Spell spell = Spell.values()[random.nextInt(Spell.values().length)];
			if (spell != Spell.MAGIC && spell != Spell.DAY && spell != Spell.NIGHT && cast(p, spell)) return spell;
		}
		return null;
	}

	@Override
	protected void stop() {
		super.stop();
		if (found.isEmpty()) return;
		ListTag list = new ListTag();
		mages.entrySet().stream().filter(e -> e.getValue().count > 0).sorted((a, b) -> b.getValue().count - a.getValue().count).limit(3).forEach(e -> {
			CompoundTag t = new CompoundTag();
			t.putString("id", e.getKey().toString());
			t.putString("name", e.getValue().name);
			t.putInt("count", e.getValue().count);
			list.add(t);
		});
		CompoundTag tag = new CompoundTag();
		tag.put("best", list);
		tag.putInt("found", found.size());
		showAll("spell_end", tag);
	}
}
