package dev.kilabor.lab;

import dev.kilabor.sim.Voxels;

/**
 * An arena that somebody built. Bots can train in a copy of it at full speed.
 *
 * @param place where it stands in the world, x y z with spaces
 */
public record Template(String name, Voxels cells, double[][] spawns, String place) {
}
