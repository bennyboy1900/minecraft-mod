package dev.lockout.events;

import dev.lockout.game.Match;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** What the gene doctor has made of the players. Stays for the rest of the run, through every death. */
public final class Genes {
	/** Half a heart this often, for whoever grows back. */
	private static final int HEALS = 160;

	private final Match match;
	/** With the tick in which it came, so that everybody can watch it grow. */
	private final Map<UUID, Map<Gene, Integer>> all = new HashMap<>();

	Genes(Match match) {
		this.match = match;
	}

	private Map<Gene, Integer> of(ServerPlayer player) {
		return all.getOrDefault(player.getUUID(), Map.of());
	}

	boolean has(ServerPlayer player, Gene gene) {
		return of(player).containsKey(gene);
	}

	/** Three hearts always stay. */
	boolean fits(ServerPlayer player, Gene gene) {
		return !has(player, gene) && player.getMaxHealth() + gene.amount(Gene.Stat.HEARTS) >= 6;
	}

	void give(ServerPlayer player, Gene gene) {
		all.computeIfAbsent(player.getUUID(), k -> new LinkedHashMap<>()).putIfAbsent(gene, match.runningTicks());
		apply(player);
		// New hearts are not empty.
		player.heal((float) Math.max(0, gene.amount(Gene.Stat.HEARTS)));
		match.markDirty();
	}

	void apply(ServerPlayer player) {
		of(player).keySet().forEach(g -> change(player, g, true));
		if (player.isAlive() && player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
	}

	/** Back to how somebody was born. */
	boolean forget(ServerPlayer player) {
		remove(player);
		all.remove(player.getUUID());
		match.markDirty();
		return true;
	}

	void remove(ServerPlayer player) {
		for (Gene gene : Gene.values()) change(player, gene, false);
	}

	private static void change(ServerPlayer player, Gene gene, boolean on) {
		for (Gene.Change c : gene.changes) {
			if (c.stat().attribute != null) Match.modifier(player, c.stat().attribute, "gene_" + gene.id, on ? c.amount() : 0, on ? c.stat().operation : AttributeModifier.Operation.ADD_VALUE);
		}
	}

	private double sum(ServerPlayer player, Gene.Stat stat) {
		return of(player).keySet().stream().mapToDouble(g -> g.amount(stat)).sum();
	}

	void tick() {
		if (all.isEmpty()) return;
		int now = match.runningTicks();
		for (ServerPlayer player : match.playing()) {
			if (!player.isAlive()) continue;
			if (now % 40 == 0 && of(player).keySet().stream().anyMatch(g -> g.touches(Gene.Stat.NIGHT))) sees(player);
			if (now % HEALS == 0 && sum(player, Gene.Stat.HEAL) > 0 && player.getHealth() < player.getMaxHealth()) player.heal(1);
		}
	}

	/** Without particles and without a picture in the corner. A potion that lasts longer is left alone. */
	private static void sees(ServerPlayer player) {
		MobEffectInstance now = player.getEffect(MobEffects.NIGHT_VISION);
		if (now == null || now.getDuration() < 300) player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 320, 0, true, false, false));
	}

	float exhaustion(ServerPlayer player, float amount) {
		return amount * (float) (1 + sum(player, Gene.Stat.HUNGER));
	}

	int experience(ServerPlayer player, int amount) {
		double more = sum(player, Gene.Stat.WISDOM);
		return amount <= 0 || more == 0 ? amount : amount + (int) Math.floor(amount * more + player.getRandom().nextDouble());
	}

	/** The sting does not hit every time. */
	void hit(ServerPlayer player, LivingEntity victim) {
		if (victim != player && player.getRandom().nextDouble() < sum(player, Gene.Stat.VENOM)) victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), player);
	}

	/** Everybody sees what has become of everybody. */
	void write(CompoundTag events) {
		if (!all.isEmpty()) events.put("genes", save());
	}

	CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		all.forEach((id, genes) -> {
			CompoundTag mine = new CompoundTag();
			genes.forEach((gene, since) -> mine.putInt(gene.id, since));
			tag.put(id.toString(), mine);
		});
		return tag;
	}

	void load(CompoundTag tag) {
		for (String id : tag.keySet()) {
			CompoundTag mine = tag.getCompoundOrEmpty(id);
			Map<Gene, Integer> genes = new LinkedHashMap<>();
			for (Gene gene : Gene.values()) if (mine.contains(gene.id)) genes.put(gene, mine.getIntOr(gene.id, 0));
			if (!genes.isEmpty()) all.put(UUID.fromString(id), genes);
		}
	}
}
