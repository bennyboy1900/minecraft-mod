package dev.lockout.events;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Where the big heads are drawn, measured on the models in the running game. */
final class HeadBoxes {
	/** Middle in front of the feet and above them, half the length, height and width. A height at the end belongs to creatures of many sizes. */
	private record Box(double front, double up, double length, double height, double width, double tall) {
	}

	private static final String TABLE = """
			allay 0 0.7 0.42 0.42 0.42 0
			armadillo 0.54 0.07 0.32 0.47 0.25 0
			armadillo/baby 0.53 0.15 0.36 0.36 0.17 0
			axolotl 0.6 0.46 0.5 0.54 0.75 0
			bat 0.04 0.76 0.21 0.29 0.34 0
			bee 0 0.66 0.78 0.58 0.62 0
			blaze 0 1.5 0.67 0.7 0.68 0
			bogged,drowned,parched,stray,zombie 0 2.15 0.67 0.65 0.67 0
			breeze 0.01 1.94 0.7 0.65 0.84 0
			camel,camel_husk 1.68 2.65 1.55 1.33 0.44 0
			camel/baby 1.15 1.61 0.62 0.86 0.31 0
			cat 0.58 0.52 0.41 0.32 0.34 0
			cat/baby 0.43 0.51 0.42 0.43 0.42 0
			cave_spider 0.6 0.4 0.48 0.45 0.47 0
			chicken 0.5 1.08 0.42 0.53 0.34 0
			cod 0.35 0.1 0.28 0.17 0.42 0
			copper_golem 0.04 1.24 0.71 0.71 0.67 0
			cow 1.09 1.33 0.59 0.79 0.84 0
			cow/baby 0.8 1.02 0.51 0.61 0.68 0
			creaking 0 2.46 0.55 0.75 0.55 0
			creeper 0 1.77 0.67 0.65 0.68 0
			dolphin 0.69 0.29 0.7 0.56 0.6 0
			dolphin/baby 0.59 0.26 0.34 0.41 0.51 0
			donkey 1.17 1.52 0.98 0.77 0.44 0
			donkey/baby,mule/baby 1.01 0.79 0.86 1.09 0.61 0
			drowned/baby,husk/baby,zombie/baby 0 1.07 0.51 0.51 0.51 0
			elder_guardian 0 0.45 2.52 2.6 2.52 0
			enderman 0 2.96 0.67 0.65 0.68 0
			evoker,illusioner,pillager,vindicator 0 2.01 0.63 0.91 0.63 0
			fox 0.53 0.31 0.51 0.48 0.78 0
			fox/baby 0.6 0.47 0.59 0.57 0.51 0
			frog 0.23 0.52 0.76 0.43 0.59 0
			ghast 0 -0.99 4.05 4.01 4.05 0
			glow_squid,squid 0 1.5 0.68 0.65 0.68 0
			glow_squid/baby,squid/baby 0 1.12 0.45 0.42 0.45 0
			goat 1.94 1.24 0.42 1.31 0.95 0
			goat/baby 0.65 0.68 0.6 0.52 0.34 0
			guardian 0 0.94 1.24 1.29 1.24 0
			happy_ghast 0 0.2 3.6 3.44 3.6 0
			happy_ghast/baby 0 0.92 0.85 0.86 0.85 0
			hoglin,zoglin 1.78 0.15 1.43 1.56 1.18 0
			hoglin/baby,zoglin/baby 0.98 0.13 0.93 1 1.18 0
			horse 1.47 1.93 1.23 0.98 0.56 0
			horse/baby,skeleton_horse/baby,zombie_horse/baby 1.04 1.28 0.84 0.67 0.51 0
			husk 0 2.28 0.72 0.69 0.72 0
			iron_golem 0.54 2.99 0.84 0.89 0.67 0
			llama,trader_llama 1 2.08 0.62 1.26 0.5 0
			llama/baby,trader_llama/baby 0.69 1.3 0.44 0.79 0.38 0
			magma_cube 0 0.47 0.45 0.47 0.45 0.52
			mannequin 0 2.02 0.63 0.61 0.63 0
			mooshroom 1.09 1.33 0.59 0.73 0.84 0
			mooshroom/baby 0.8 0.99 0.51 0.58 0.68 0
			mule 1.23 1.61 1.03 0.82 0.47 0
			nautilus,zombie_nautilus -0.6 0.93 1.5 1 0.79 0
			nautilus/baby -0.32 0.42 0.71 0.46 0.39 0
			ocelot 0.73 0.65 0.51 0.44 0.42 0
			ocelot/baby 0.43 0.52 0.42 0.43 0.42 0
			panda 1.15 1.02 0.93 1.04 1.43 0
			panda/baby 0.69 0.4 0.51 0.57 0.76 0
			parrot 0.18 0.92 0.51 0.7 0.17 0
			phantom 0.68 0.21 0.44 0.28 0.68 0.5
			pig 1.14 0.76 0.75 0.64 0.68 0
			pig/baby 0.55 0.64 0.59 0.49 0.59 0
			piglin,piglin_brute,zombified_piglin 0.08 2.15 0.76 0.65 0.84 0
			piglin/baby 0.09 1.06 0.68 0.49 0.76 0
			polar_bear 1.4 1.05 1.01 0.84 0.91 0
			polar_bear/baby 0.91 0.45 0.5 0.53 0.68 0
			rabbit 0.29 0.74 0.55 0.57 0.42 0
			ravager 1.72 2.1 1.26 1.42 1 0
			salmon 0.7 0.1 0.28 0.17 0.47 0
			sheep 0.83 1.29 0.68 0.48 0.51 0
			sheep/baby 0.33 0.87 0.42 0.42 0.42 0
			shulker 0 0.36 0.38 0.39 0.38 0
			silverfish -0.42 0.46 0.98 0.46 0.57 0
			skeleton 0 2.15 0.67 0.65 0.68 0
			skeleton_horse,zombie_horse 1.33 1.75 1.12 0.89 0.51 0
			slime 0.02 0.45 0.36 0.34 0.37 0.52
			sniffer 2.53 0.59 1.25 1.15 0.81 0
			sniffer/baby 1.22 0.46 0.81 0.58 0.63 0
			snow_golem 0 1.9 0.67 0.65 0.67 0
			spider 0.86 0.56 0.68 0.65 0.67 0
			strider 0 1.8 0.9 1.2 0.9 0
			strider/baby 0 0.74 0.45 0.74 0.39 0
			sulfur_cube 0 0.94 0.51 0.53 0.51 0.49
			tadpole -0.2 0.23 0.55 0.11 0.22 0
			tropical_fish -0.28 0.16 0.62 0.33 0.56 0
			turtle 0.62 0.05 0.5 0.43 0.51 0
			vex 0 0.83 0.42 0.43 0.42 0
			villager,wandering_trader,witch 0 2.17 0.63 0.76 0.63 0
			villager/baby,zombie_villager/baby 0 1.1 0.51 0.6 0.51 0
			warden 0.07 3.12 0.69 1.08 1 0
			wither -0.06 2.99 1.06 0.97 2.15 0
			wither_skeleton 0 2.58 0.81 0.78 0.81 0
			wolf 0.69 0.83 0.59 0.71 0.61 0
			zombie_villager 0 2.21 0.67 0.8 0.67 0
			zombified_piglin/baby 0.09 1.07 0.68 0.51 0.76 0
			""";
	private static final Map<String, Box> BOXES = new HashMap<>();

	static {
		for (String line : TABLE.strip().split("\n")) {
			String[] part = line.strip().split(" ");
			double[] n = new double[6];
			for (int i = 0; i < 6; i++) n[i] = Double.parseDouble(part[i + 1]);
			for (String kind : part[0].split(",")) BOXES.put(kind, new Box(n[0], n[1], n[2], n[3], n[4], n[5]));
		}
	}

	private HeadBoxes() {
	}

	/** @return the big head of this creature, or null if nobody has measured it */
	static AABB of(LivingEntity e) {
		String kind = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
		Box box = BOXES.get(e.isBaby() ? kind + "/baby" : kind);
		if (box == null) return null;
		double s = box.tall > 0 ? e.getBbHeight() / box.tall : e.getScale();
		// The neck turns with the body, the rest with the head.
		Vec3 body = Vec3.directionFromRotation(0, e.yBodyRot), look = Vec3.directionFromRotation(0, e.getYHeadRot());
		Vec3 middle = e.position().add(body.scale(box.front * 0.4 * s)).add(look.scale(box.front * 0.6 * s)).add(0, box.up * s, 0);
		double x = Math.hypot(look.x * box.length, look.z * box.width) * s, z = Math.hypot(look.z * box.length, look.x * box.width) * s, y = box.height * s;
		return new AABB(middle.x - x, middle.y - y, middle.z - z, middle.x + x, middle.y + y, middle.z + z);
	}
}
