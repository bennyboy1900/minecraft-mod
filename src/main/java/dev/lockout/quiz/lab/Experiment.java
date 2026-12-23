package dev.lockout.quiz.lab;

import dev.lockout.quiz.Hall;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Site;
import dev.lockout.quiz.Stagecraft;
import dev.lockout.quiz.Studio;
import dev.lockout.quiz.arena.Sets;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Something that is really tried out in the hall. Nobody knows the result beforehand, not even this class: it only
 * watches and says at the end what has happened.
 */
public abstract class Experiment {
	public String id = "", question = "", rules = "", icon = "", info = "";
	/** Either things to choose from ... */
	public List<String> options = new ArrayList<>();
	public List<String> icons = new ArrayList<>();
	/** ... or a number. */
	public int max, start;
	public String unit = "";
	/** Somebody pulls a lever and one single thing happens. */
	public boolean machine;
	protected Show show;
	protected ServerLevel level;
	protected Site site;
	protected Random random;
	protected int age;
	protected final List<Entity> things = new ArrayList<>();
	/** Short lines for the screen while it runs. */
	public final List<Row> rows = new ArrayList<>();

	/** One line of the live graphic. */
	public static final class Row {
		public final String label, icon;
		public double value, of;
		public String text = "";

		public Row(String label, String icon, double value, double of) {
			this.label = label;
			this.icon = icon;
			this.value = value;
			this.of = of;
		}
	}

	public boolean number() {
		return options.isEmpty();
	}

	/** Building work that belongs to the set. Everything that lives comes later, in {@link #place()}. */
	protected void build(Site s) {
	}

	protected String theme() {
		return "workshop";
	}

	public Stagecraft set() {
		return Sets.of(theme(), "lab:" + id, s -> s.step(() -> build(s)));
	}

	public final void prepare(Show show) {
		this.show = show;
		level = show.level;
		site = show.hall.site();
		random = show.random;
		place();
	}

	/** Mobs and other actors take their places and wait. */
	protected void place() {
	}

	/** The signal. */
	public abstract void go();

	public final void tick() {
		age++;
		run();
	}

	public int seconds() {
		return age / 20;
	}

	protected void run() {
	}

	public abstract boolean finished();

	/** Ticks after which it is broken off. {@link #result()} has to have an answer then as well. */
	public int limit() {
		return 20 * 30;
	}

	/** The number, or one bit for every option that came true. 0 bits when the experiment failed to decide. */
	public abstract int result();

	/** One sentence about how it went. */
	public String verdict() {
		return "";
	}

	/** What the camera should stay with, or null for the whole picture. */
	public Vec3 focus() {
		return null;
	}

	/** Distance of the camera. */
	public double wide() {
		return machine ? 8 : 15;
	}

	public void end() {
		things.forEach(Entity::discard);
		things.clear();
	}

	// ---- tools

	protected Vec3 at(double x, double y, double z) {
		return Hall.at(x, y, z);
	}

	protected <T extends Entity> T keep(T e) {
		things.add(e);
		return e;
	}

	protected Mob mob(String type, double x, double y, double z, float yaw) {
		Mob mob = Props.spawn(level, Props.mobType(type), at(x, y, z), yaw);
		mob.setNoAi(true);
		return keep(mob);
	}

	protected Entity text(String text, double x, double y, double z, int color) {
		return keep(Props.textDisplay(level, text, at(x, y, z), 2.4, color));
	}

	protected void noise(double x, double y, double z, String sound, double volume, double pitch) {
		Props.sound(level, at(x, y, z), sound, volume, pitch);
	}

	protected Vec3 local(Vec3 pos) {
		return pos.subtract(0.5, Studio.HALL.getY(), Studio.HALL.getZ() + 0.5);
	}

	protected AABB hall() {
		return new AABB(-32, Studio.HALL.getY() - 28, Studio.HALL.getZ() - 32, 33, Studio.HALL.getY() + 41, Studio.HALL.getZ() + 33);
	}

	protected <T extends Entity> List<T> all(Class<T> type) {
		return level.getEntitiesOfClass(type, hall());
	}

	protected BlockPos pos(int x, int y, int z) {
		return site.at(x, y, z);
	}

	/** Bits of everything that has the highest value. */
	protected static int best(double[] values) {
		double top = Double.NEGATIVE_INFINITY;
		for (double v : values) top = Math.max(top, v);
		int bits = 0;
		for (int i = 0; i < values.length; i++) if (values[i] >= top - 1e-6) bits |= 1 << i;
		return bits;
	}
}
