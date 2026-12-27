package dev.lockout.events;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;

/** Everything the gene doctor can splice into somebody. Known to both sides, so the menu always shows what really happens. Helpful, but never for free. */
public enum Gene {
	MUSCLES("muscles", 0xE4574A, plus(Stat.DAMAGE, 0.2), plus(Stat.KNOCK, 0.4), minus(Stat.SPEED, 0.06), minus(Stat.HUNGER, 0.2)),
	CHEETAH("cheetah", 0xF2B33D, plus(Stat.SPEED, 0.14), plus(Stat.STEP, 0.5), minus(Stat.HEARTS, 2)),
	FROG("frog", 0x6CC644, plus(Stat.JUMP, 0.32), plus(Stat.SAFE_FALL, 4), minus(Stat.DAMAGE, 0.1)),
	TURTLE("turtle", 0x4E9A5B, plus(Stat.ARMOR, 4), plus(Stat.STEADY, 0.3), minus(Stat.SPEED, 0.08)),
	SHARK("shark", 0x4FA3D8, plus(Stat.SWIM, 0.6), plus(Stat.BREATH, 4), plus(Stat.WET_DIG, 0.6), minus(Stat.BURN, 0.5)),
	GORILLA("gorilla", 0xA06A45, plus(Stat.REACH, 1.25), plus(Stat.HIT_REACH, 0.6), minus(Stat.ATTACK_SPEED, 0.1)),
	MOLE("mole", 0xD08B78, plus(Stat.DIG, 0.3), plus(Stat.SNEAK, 0.5), minus(Stat.HIT_REACH, 0.4)),
	ELEPHANT("elephant", 0x9AA7BD, plus(Stat.HEARTS, 6), plus(Stat.STEADY, 0.2), minus(Stat.SPEED, 0.08), minus(Stat.HUNGER, 0.3)),
	MOUSE("mouse", 0xC9B8A8, plus(Stat.SMALL, 0.2), plus(Stat.SPEED, 0.08), plus(Stat.SNEAK, 0.6), minus(Stat.HEARTS, 4)),
	GIRAFFE("giraffe", 0xE8A84C, plus(Stat.STEP, 0.5), plus(Stat.REACH, 0.75), minus(Stat.ATTACK_SPEED, 0.08), minus(Stat.FALL, 0.2)),
	BIRD("bird", 0x8FD3F4, plus(Stat.FALL, 0.5), plus(Stat.GLIDE, 0.2), minus(Stat.HEARTS, 2)),
	YETI("yeti", 0xDDEBF5, plus(Stat.ARMOR, 2), plus(Stat.HEARTS, 2), minus(Stat.BURN, 1), minus(Stat.ATTACK_SPEED, 0.05)),
	SCORPION("scorpion", 0xA45BD6, plus(Stat.VENOM, 0.25), plus(Stat.ATTACK_SPEED, 0.12), minus(Stat.FALL, 0.25)),
	BRAIN("brain", 0xF58BB8, plus(Stat.WISDOM, 0.5), plus(Stat.DIG, 0.1), minus(Stat.DAMAGE, 0.12)),
	RHINO("rhino", 0x8A95A5, plus(Stat.KNOCK, 0.9), plus(Stat.DAMAGE, 0.08), minus(Stat.ATTACK_SPEED, 0.08)),
	OWL("owl", 0xF5D547, plus(Stat.NIGHT, 0), plus(Stat.FALL, 0.2), minus(Stat.DIG, 0.08)),
	AXOLOTL("axolotl", 0xFF9EC4, plus(Stat.HEAL, 1), plus(Stat.BREATH, 2), minus(Stat.HEARTS, 2)),
	// No animals from here on.
	HANDS("hands", 0xE0A080, plus(Stat.DIG, 0.2), plus(Stat.KNOCK, 0.5), minus(Stat.ATTACK_SPEED, 0.08)),
	HEAD("head", 0xF0B890, plus(Stat.STEADY, 0.25), plus(Stat.WISDOM, 0.3), minus(Stat.FALL, 0.25)),
	LEGS("legs", 0x6F9BE0, plus(Stat.SPEED, 0.1), plus(Stat.STEP, 0.5), minus(Stat.SNEAK, 0.25), minus(Stat.STEADY, 0.15)),
	ARMS("arms", 0xD88C6C, plus(Stat.ATTACK_SPEED, 0.15), plus(Stat.DIG, 0.15), minus(Stat.HUNGER, 0.25)),
	EYE("eye", 0xB070F0, plus(Stat.HIT_REACH, 0.5), plus(Stat.WISDOM, 0.25), minus(Stat.HEARTS, 2)),
	CRYSTAL("crystal", 0x6FE0F0, plus(Stat.ARMOR, 3), plus(Stat.DIG, 0.1), minus(Stat.SPEED, 0.05), minus(Stat.FALL, 0.15)),
	EMBER("ember", 0xFF7A2C, plus(Stat.BURN, 0.7), plus(Stat.DAMAGE, 0.1), minus(Stat.HUNGER, 0.2)),
	GLOW("glow", 0x4CF0C0, plus(Stat.NIGHT, 0), plus(Stat.SWIM, 0.35), minus(Stat.DAMAGE, 0.08)),
	PLANT("plant", 0x6CC85A, plus(Stat.HEAL, 1), plus(Stat.HUNGER, 0.2), minus(Stat.BURN, 0.6)),
	HORNS("horns", 0xC04848, plus(Stat.DAMAGE, 0.12), plus(Stat.BURN, 0.4), minus(Stat.HEARTS, 2)),
	DRAGON("dragon", 0xD8433C, plus(Stat.GLIDE, 0.2), plus(Stat.BURN, 0.5), minus(Stat.HUNGER, 0.25)),
	TENTACLES("tentacles", 0x8A6AE0, plus(Stat.REACH, 1), plus(Stat.SWIM, 0.4), minus(Stat.SPEED, 0.05)),
	METAL("metal", 0xB8C8D8, plus(Stat.DAMAGE, 0.15), plus(Stat.DIG, 0.12), minus(Stat.ATTACK_SPEED, 0.07)),
	SPIDER("spider", 0xB03448, plus(Stat.STEP, 0.5), plus(Stat.SNEAK, 0.5), plus(Stat.SAFE_FALL, 2), minus(Stat.HEARTS, 2)),
	ANTLERS("antlers", 0xC0946A, plus(Stat.KNOCK, 0.6), plus(Stat.SPEED, 0.07), minus(Stat.SNEAK, 0.25)),
	FOX("fox", 0xF58A38, plus(Stat.SPEED, 0.08), plus(Stat.JUMP, 0.12), minus(Stat.DAMAGE, 0.08)),
	BONES("bones", 0xE8E0CC, plus(Stat.ARMOR, 3), plus(Stat.STEADY, 0.15), minus(Stat.JUMP, 0.1)),
	STORM("storm", 0x6CD0FF, plus(Stat.ATTACK_SPEED, 0.12), plus(Stat.SPEED, 0.06), minus(Stat.HUNGER, 0.25));

	/** How a value is written down. */
	private enum Unit {
		PERCENT, PLAIN, HEARTS, NONE
	}

	/** One thing about a body. The last ones are not known to the game, {@link Genes} takes care of them. */
	public enum Stat {
		DAMAGE(Attributes.ATTACK_DAMAGE, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		KNOCK(Attributes.ATTACK_KNOCKBACK, ADD_VALUE, Unit.NONE),
		ATTACK_SPEED(Attributes.ATTACK_SPEED, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		SPEED(Attributes.MOVEMENT_SPEED, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		JUMP(Attributes.JUMP_STRENGTH, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		SAFE_FALL(Attributes.SAFE_FALL_DISTANCE, ADD_VALUE, Unit.PLAIN),
		ARMOR(Attributes.ARMOR, ADD_VALUE, Unit.PLAIN),
		STEADY(Attributes.KNOCKBACK_RESISTANCE, ADD_VALUE, Unit.PERCENT),
		HEARTS(Attributes.MAX_HEALTH, ADD_VALUE, Unit.HEARTS),
		SWIM(Attributes.WATER_MOVEMENT_EFFICIENCY, ADD_VALUE, Unit.NONE),
		BREATH(Attributes.OXYGEN_BONUS, ADD_VALUE, Unit.NONE),
		WET_DIG(Attributes.SUBMERGED_MINING_SPEED, ADD_VALUE, Unit.NONE),
		REACH(Attributes.BLOCK_INTERACTION_RANGE, ADD_VALUE, Unit.PLAIN),
		HIT_REACH(Attributes.ENTITY_INTERACTION_RANGE, ADD_VALUE, Unit.PLAIN),
		DIG(Attributes.BLOCK_BREAK_SPEED, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		SNEAK(Attributes.SNEAKING_SPEED, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		STEP(Attributes.STEP_HEIGHT, ADD_VALUE, Unit.NONE),
		/** Less of these is better. */
		BURN(Attributes.BURNING_TIME, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		FALL(Attributes.FALL_DAMAGE_MULTIPLIER, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		GLIDE(Attributes.GRAVITY, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		SMALL(Attributes.SCALE, ADD_MULTIPLIED_BASE, Unit.PERCENT),
		HUNGER(null, null, Unit.PERCENT),
		VENOM(null, null, Unit.PERCENT),
		WISDOM(null, null, Unit.PERCENT),
		NIGHT(null, null, Unit.NONE),
		HEAL(null, null, Unit.NONE);

		/** Null for what the game has no attribute for. */
		public final Holder<Attribute> attribute;
		final Operation operation;
		private final Unit unit;

		Stat(Holder<Attribute> attribute, Operation operation, Unit unit) {
			this.attribute = attribute;
			this.operation = operation;
			this.unit = unit;
		}

		boolean lessIsBetter() {
			return this == BURN || this == FALL || this == GLIDE || this == SMALL || this == HUNGER;
		}
	}

	/** @param size always positive, whether that is an advantage says {@code good} */
	public record Change(Stat stat, double size, boolean good) {
		/** What it is called in the menu. The same thing has a name for each direction. */
		public String key() {
			return "lockout.gene.stat." + stat.name().toLowerCase(Locale.ROOT) + (good ? ".up" : ".down") + (stat == Stat.HEARTS && size == 2 ? ".one" : "");
		}

		/** The number in front of the name, or nothing if the name says it all. */
		public String number() {
			return switch (stat.unit) {
				case PERCENT -> Math.round(size * 100) + "%";
				case PLAIN -> plain(size);
				case HEARTS -> plain(size / 2);
				case NONE -> "";
			};
		}

		private static String plain(double value) {
			return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
		}

		/** As the game counts it. */
		public double amount() {
			return good != stat.lessIsBetter() ? size : -size;
		}
	}

	public final String id;
	public final int color;
	public final List<Change> changes;

	Gene(String id, int color, Change... changes) {
		this.id = id;
		this.color = color;
		this.changes = Arrays.asList(changes);
	}

	private static Change plus(Stat stat, double size) {
		return new Change(stat, size, true);
	}

	private static Change minus(Stat stat, double size) {
		return new Change(stat, size, false);
	}

	/** All of what it does to one thing, 0 if it leaves it alone. */
	public double amount(Stat stat) {
		return changes.stream().filter(c -> c.stat == stat).mapToDouble(Change::amount).sum();
	}

	/** Whether it does anything to this at all. */
	boolean touches(Stat stat) {
		return changes.stream().anyMatch(c -> c.stat == stat);
	}

	public static Gene of(int number) {
		return number >= 0 && number < values().length ? values()[number] : null;
	}
}
