package dev.lockout.quiz.arena;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** Bars of light that sweep across the floor. What hurts is calculated here, not by what is drawn. */
final class Beams {
	private Beams() {
	}

	/** A bar through the middle. It turns, and whoever is touched by it gets hurt. */
	static void turn(Game game, ServerPlayer p, Entity bar, double angle, double reach, double y, double thick) {
		place(bar, game, 0, y, 0, angle, reach * 2, thick);
		if (p != null && touches(game.local(p.position()), p.getBbHeight(), 0, 0, angle, reach, y, thick)) p.hurtServer(game.level, game.level.damageSources().magic(), 5);
	}

	/** Whether a body at this place reaches into the bar. */
	static boolean touches(Vec3 me, double height, double x, double z, double angle, double reach, double y, double thick) {
		if (me.y > y + thick || me.y + height < y) return false;
		double dx = me.x - x, dz = me.z - z;
		double along = dx * Math.cos(angle) - dz * Math.sin(angle), across = dx * Math.sin(angle) + dz * Math.cos(angle);
		return Math.abs(along) < reach && Math.abs(across) < 0.28 + thick / 2;
	}

	/** Turns and stretches the block display. It lies along x before it is turned. */
	static void place(Entity bar, Game game, double x, double y, double z, double angle, double length, double thick) {
		if (bar.tickCount < 2 && bar instanceof Display display) {
			display.setTransformation(new com.mojang.math.Transformation(new org.joml.Vector3f((float) -length / 2, 0, (float) -thick / 2), null, new org.joml.Vector3f((float) length, (float) thick, (float) thick), null));
		}
		Vec3 p = game.at(x, y, z);
		bar.snapTo(p.x, p.y, p.z, (float) -Math.toDegrees(angle), 0);
	}
}
