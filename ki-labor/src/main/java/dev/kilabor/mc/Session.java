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

	/** A good place to look at all of it. */
	Vec3 overview();

	/** What the screens show about one bot. */
	record View(int bot, String name, int entity, float health, String doing, float progress, boolean dead) {
	}
}
