package dev.kilabor.mc;

import dev.kilabor.lab.Group;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Something that is going on in the real world. */
public interface Session {
	Group group();

	String title();

	void tick();

	/** Takes everything away that belongs to it. */
	void close();

	/** All bots that can be watched. */
	List<View> views();

	ServerLevel level();

	/** The world that one of them is in. */
	default ServerLevel level(int bot) {
		return level();
	}

	/** A good place to look at all of it. */
	Vec3 overview();

	/** What one of them carries. Only on the server thread.
	 * @param at his place in {@link #views()} */
	default Bag bag(int at) {
		View v = views().get(at);
		return Bag.seen(v.entity() >= 0 && level(v.bot()).getEntity(v.entity()) instanceof net.minecraft.world.entity.LivingEntity e ? e : null, v);
	}

	/** What the screens show about one bot.
	 * @param entity -1 as long as nobody is close enough to see it
	 * @param points decide who is in first place
	 * @param way what became of each step to the goal of the group: + done, - left out, a space for not yet, or null */
	record View(int bot, String name, int entity, float health, String doing, float progress, boolean dead, float points, Vec3 pos, Group group, String way) {
		public View(int bot, String name, int entity, float health, String doing, float progress, boolean dead, float points, Vec3 pos, Group group) {
			this(bot, name, entity, health, doing, progress, dead, points, pos, group, null);
		}
	}
}
