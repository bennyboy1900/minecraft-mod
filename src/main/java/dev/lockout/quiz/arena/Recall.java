package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Look, remember, repeat. A wall full of fields that can be clicked. */
final class Recall extends Game {
	enum Kind {
		/** A sequence that grows by one each time. */
		COLORS, MOBS, ITEMS, SOUNDS,
		/** Fields that lit up all at once. */
		SPOTS,
		/** Items seen for five seconds, to be found among others. */
		SHELF,
		/** Two walls that differ. */
		ERRORS,
		/** What was swapped. */
		SWAPS,
		/** A sequence that gets faster and only counts as long as it is followed. */
		LIGHTS
	}

	private static final String[] COLORS = {"red_concrete", "yellow_concrete", "lime_concrete", "light_blue_concrete", "purple_concrete", "white_concrete"};
	private static final String[] MOBS = {"creeper_spawn_egg", "zombie_spawn_egg", "cow_spawn_egg", "sheep_spawn_egg", "enderman_spawn_egg", "chicken_spawn_egg"};
	private static final String[] ITEMS = {"diamond", "apple", "iron_sword", "bucket", "feather", "cake"};
	private static final String[] SOUND_ICONS = {"bell", "cow_spawn_egg", "tnt", "oak_door", "cat_spawn_egg", "anvil"};
	private static final String[] SOUNDS = {"block.bell.use", "entity.cow.ambient", "entity.generic.explode", "block.wooden_door.open", "entity.cat.ambient", "block.anvil.land"};
	private static final String[] SHELF = {"compass", "clock", "saddle", "spyglass", "bone", "book", "egg", "shears", "lantern", "carrot", "bread", "lead", "slime_ball", "blaze_rod", "emerald", "brick", "paper", "honeycomb", "flint", "bowl", "leather", "string", "sugar", "torch", "bucket", "apple", "feather", "stick", "coal", "redstone"};

	private final Kind kind;
	private final List<Integer> sequence = new ArrayList<>();
	private final Set<Integer> wanted = new HashSet<>();
	private final List<Entity> pictures = new ArrayList<>();
	private final List<String> shelf = new ArrayList<>();
	private int at, showing = 20, step = -1;
	private boolean input;
	private int deadline;

	Recall(Kind kind) {
		this.kind = kind;
	}

	private boolean sequence() {
		return kind == Kind.COLORS || kind == Kind.MOBS || kind == Kind.ITEMS || kind == Kind.SOUNDS || kind == Kind.LIGHTS;
	}

	private int columns() {
		return sequence() ? 6 : kind == Kind.SPOTS ? 5 : 6;
	}

	private int rows() {
		return sequence() ? 1 : kind == Kind.SPOTS ? 5 : kind == Kind.SHELF ? 4 : 3;
	}

	private BlockPos field(int i) {
		int step = kind == Kind.SPOTS ? 1 : 2;
		int x = (i % columns()) * step - (columns() - 1) * step / 2, y = i / columns() + (sequence() ? 1 : 0);
		return new BlockPos(x, y * (kind == Kind.SPOTS || sequence() ? 1 : 1), -6);
	}

	@Override
	public Stagecraft set() {
		return Sets.of(kind == Kind.SOUNDS || kind == Kind.MOBS ? "ballroom" : "future", "recall" + kind, s -> s.step(() -> {
			s.box(-8, -1, -9, 8, 7, -7, "polished_blackstone");
			s.box(-8, 7, -6, 8, 7, -6, "gold_block");
			for (int i = 0; i < columns() * rows(); i++) {
				BlockPos p = field(i);
				s.set(p.getX(), p.getY(), p.getZ(), kind == Kind.COLORS || kind == Kind.LIGHTS ? COLORS[i] : "black_concrete");
			}
		}));
	}

	@Override
	public int length() {
		return 20 * 100;
	}

	@Override
	protected Vec3 spawn(int index, int count) {
		return new Vec3(0, 0, -2);
	}

	@Override
	protected Vec3 look() {
		return new Vec3(0, 0, -20);
	}

	private Entity picture(int i, String item) {
		BlockPos p = field(i);
		Entity e = show(item, p.getX(), p.getY() + 0.5, p.getZ() + 0.6, 0.75);
		pictures.add(e);
		return e;
	}

	@Override
	protected void begin() {
		if (kind == Kind.MOBS || kind == Kind.ITEMS || kind == Kind.SOUNDS) for (int i = 0; i < 6; i++) picture(i, (kind == Kind.MOBS ? MOBS : kind == Kind.ITEMS ? ITEMS : SOUND_ICONS)[i]);
		if (kind == Kind.SHELF) {
			for (String s : SHELF) shelf.add(s);
			Collections.shuffle(shelf, random);
		}
		if (kind == Kind.SWAPS || kind == Kind.ERRORS) {
			for (String s : SHELF) shelf.add(s);
			Collections.shuffle(shelf, random);
		}
	}

	private void clearPictures() {
		pictures.forEach(Entity::discard);
		pictures.clear();
	}

	private void light(int i, boolean on) {
		BlockPos p = field(i);
		String off = kind == Kind.COLORS || kind == Kind.LIGHTS ? COLORS[i] : "black_concrete";
		site.set(p.getX(), p.getY(), p.getZ(), on ? kind == Kind.SPOTS ? "verdant_froglight" : "sea_lantern" : off);
		if (!on) return;
		if (kind == Kind.SOUNDS) noise(p.getX(), 1, -3, SOUNDS[i], 1.5, 1);
		else noise(p.getX(), 1, -3, "block.note_block.pling", 1, Math.pow(2, (i % 6 * 2 - 6) / 12.0));
	}

	@Override
	protected void run() {
		Candidate c = players.getFirst();
		if (glow >= 0 && age - lastClick > 5) {
			light(glow, false);
			glow = -1;
		}
		if (input) {
			if (age > deadline) failed = true;
			note(c, "Du bist dran");
			return;
		}
		note(c, "Gut aufpassen");
		if (sequence()) playSequence();
		else if (step < 0) {
			if (age < showing) return;
			prepare();
			step = 0;
			showing = age + (kind == Kind.SPOTS ? 40 + target * 4 : kind == Kind.SHELF ? 100 : 120);
		} else if (age >= showing) hide();
	}

	private void playSequence() {
		int gap = kind == Kind.SOUNDS ? 24 : kind == Kind.LIGHTS ? Math.max(6, 16 - sequence.size()) : 14;
		if (step < 0) {
			if (age < showing) return;
			sequence.add(random.nextInt(6));
			// Whoever has promised eight does not have to sit through one, two and three first.
			while (sequence.size() < Math.max(1, target / 2)) sequence.add(random.nextInt(6));
			step = 0;
			showing = age;
		}
		int t = age - showing, i = t / gap;
		if (i >= sequence.size()) {
			input = true;
			at = 0;
			deadline = age + 100 + sequence.size() * 30;
			return;
		}
		if (t % gap == 0) light(sequence.get(i), true);
		else if (t % gap == gap * 2 / 3) light(sequence.get(i), false);
	}

	private void prepare() {
		int fields = columns() * rows();
		List<Integer> all = new ArrayList<>();
		for (int i = 0; i < fields; i++) all.add(i);
		Collections.shuffle(all, random);
		if (kind == Kind.SPOTS) {
			wanted.addAll(all.subList(0, target));
			wanted.forEach(i -> light(i, true));
		} else if (kind == Kind.SHELF) {
			for (int i = 0; i < target; i++) picture(all.get(i), shelf.get(i));
		} else {
			for (int i = 0; i < fields; i++) picture(i, shelf.get(i));
			// Some more than promised, so that not every single one has to be found.
			wanted.addAll(all.subList(0, Math.min(fields - 2, target + 2)));
		}
	}

	/** The picture is gone. Now the candidate has to know. */
	private void hide() {
		int fields = columns() * rows();
		if (kind == Kind.SPOTS) {
			wanted.forEach(i -> light(i, false));
		} else if (kind == Kind.SHELF) {
			clearPictures();
			List<String> mixed = new ArrayList<>(shelf.subList(0, fields));
			Collections.shuffle(mixed, random);
			for (int i = 0; i < fields; i++) {
				picture(i, mixed.get(i));
				if (shelf.indexOf(mixed.get(i)) < target) wanted.add(i);
			}
		} else {
			clearPictures();
			List<String> now = new ArrayList<>(shelf.subList(0, fields));
			if (kind == Kind.SWAPS) {
				List<Integer> w = new ArrayList<>(wanted);
				String first = now.get(w.getFirst());
				for (int i = 0; i + 1 < w.size(); i++) now.set(w.get(i), now.get(w.get(i + 1)));
				now.set(w.getLast(), first);
			} else {
				int spare = fields;
				for (int i : wanted) now.set(i, shelf.get(spare++ % shelf.size()));
			}
			for (int i = 0; i < fields; i++) picture(i, now.get(i));
		}
		input = true;
		deadline = age + 20 * (12 + target * 3);
	}

	@Override
	public boolean onUseBlock(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
		if (!input) return true;
		BlockPos l = local(pos);
		for (int i = 0; i < columns() * rows(); i++) if (field(i).equals(l)) {
			choose(c, i);
			break;
		}
		return true;
	}

	@Override
	public boolean onUse(Candidate c, ServerPlayer p, Entity target) {
		return true;
	}

	private int lastClick, glow = -1;

	private void choose(Candidate c, int i) {
		if (age - lastClick < 4) return;
		lastClick = age;
		if (sequence()) {
			light(i, true);
			if (glow >= 0 && glow != i) light(glow, false);
			glow = i;
			if (sequence.get(at) != i) {
				add(c, 0);
				failed = true;
				return;
			}
			if (++at == sequence.size()) {
				add(c, sequence.size() - score(c));
				input = false;
				step = -1;
				showing = age + 26;
			}
		} else if (wanted.remove(i)) {
			BlockPos f = field(i);
			site.set(f.getX(), f.getY(), f.getZ(), "lime_concrete");
			add(c, 1);
		} else {
			BlockPos f = field(i);
			if (site.get(f.getX(), f.getY(), f.getZ()).equals(site.state("lime_concrete"))) return;
			site.set(f.getX(), f.getY(), f.getZ(), "red_concrete");
			failed = true;
		}
	}

	@Override
	protected String goal(Candidate c) {
		if (!input) return "Merken";
		return switch (kind) {
			case SHELF -> "Klicke an, was vorher da war";
			case ERRORS -> "Klicke an, was ausgetauscht wurde";
			case SWAPS -> "Klicke an, was woanders steht";
			case SPOTS -> "Klicke die Felder an";
			case MOBS -> "In derselben Reihenfolge.";
			default -> "In derselben Reihenfolge";
		};
	}
}
