package dev.lockout.tutorial;

import dev.lockout.core.Settings;
import dev.lockout.quiz.Backlot;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The trailers as lists of shots: how long, which cameras. What happens in front of them is in {@link Scenes}, what is
 * said in tools/lang/ui_tutorial.py. Everything the settings of the round switch off is left out.
 */
public final class Scripts {
	private Scripts() {
	}

	/** The kind of trailer for an option of the "mode" setting. */
	public static String trailer(Settings settings) {
		return switch (settings.get("mode")) {
			case "auction", "classic" -> "lockout";
			default -> settings.get("mode");
		};
	}

	public static List<Shot> of(Settings settings) {
		return switch (settings.get("mode")) {
			case "events" -> events(settings);
			case "swap" -> swap(settings);
			case "market" -> market(settings);
			case "force" -> force();
			case "pillars" -> pillars(settings);
			case "quiz" -> quiz();
			case "mole" -> mole();
			default -> lockout(settings);
		};
	}

	/** Finds a shot on the client, where only its name is known. */
	public static Shot find(Settings settings, String id) {
		return of(settings).stream().filter(s -> s.id.equals(id)).findFirst().orElse(null);
	}

	private static Vec3 v(double x, double y, double z) {
		return new Vec3(x, y, z);
	}

	private static List<Shot> lockout(Settings settings) {
		List<Shot> list = new ArrayList<>();
		list.add(new Shot("lockout_board", 165).title()
				.cut(0, Cam.glide(v(0, 8, -27), v(0, 11, -27), 9, 1.2, 25, 5, 1.4, 14, 0.8, 2.2, 6, 0, 5, -1).fov(62, 68))
				.cut(108, Cam.fly(-15, 4, -13, -9, 13, -14, -3, 10, -27, 3, 14, -27).fov(58, 52).roll(-3, 2)));
		if (settings.get("mode").equals("auction")) {
			list.add(new Shot("lockout_auction", 115)
					.cut(0, Cam.orbit(0, 2.6, 12, 11, 7.5, -50, 25, 4.5, 1.2).fov(58, 50))
					.cut(72, Cam.fly(-1.4, 1.9, 9.2, 1.4, 1.9, 9.2, 0, 1.9, 18).fov(52, 44)));
			list.add(new Shot("lockout_price", 125)
					.cut(0, Cam.fly(-0.6, 1.2, 12.6, -1.6, 1.5, 13.4, -4, 2.0, 17).fov(56, 46))
					.cut(38, Cam.fly(0.6, 1.2, 12.6, 1.6, 1.5, 13.4, 4, 2.0, 17).fov(56, 46))
					.cut(70, Cam.orbit(4, 1.6, 17, 6.5, 4, 195, 130, 1.4, 0.4).fov(60, 50)).shake(72, 0.4));
		}
		list.add(new Shot("lockout_tasks", 135)
				.cut(0, Cam.fly(3.4, 1.0, -26.2, 2.4, 2.0, -26.6, 0, 1.2, -29.5).fov(60, 48))
				.cut(45, Cam.orbit(-13.4, 0.9, 6.2, 5, 4, 155, 200, 0.4, 1.1).fov(56, 50))
				.cut(88, Cam.orbit(12, 1.1, 10.8, 6, 4.2, 55, 100, 0.8, 0.5).fov(64, 54)).shake(102, 0.25).shake(114, 0.25));
		list.add(new Shot("lockout_claim", 145)
				.cut(0, Cam.fly(3.4, 1.3, -4.5, 2.4, 1.6, -14, 0, 1.6, -11.5, 0, 4, -24).fov(60, 56))
				.cut(48, Cam.fly(2.5, 9, -16, 1, 12, -19.5, 0, 11.3, -27).fov(58, 46)).shake(52, 0.5)
				.cut(88, Cam.fly(3.2, 1.7, -17.6, 2.3, 1.7, -17, -1.2, 1.7, -13).fov(56, 48)));
		list.add(new Shot("lockout_win", 140)
				.cut(0, Cam.fly(-11, 14, -12, 9, 11, -10, 0, 12, -27).fov(64, 58))
				.cut(66, Cam.glide(v(0, 2, -12), v(0, 9.5, -22), -3.2, 1.3, -8, 2.2, 1.6, -7, 0, 6, 3, 0, 11, 13).fov(58, 70)).shake(68, 0.2));
		return list;
	}

	private static List<Shot> events(Settings settings) {
		List<Shot> list = new ArrayList<>();
		list.add(new Shot("events_calm", 165).title()
				.cut(0, Cam.glide(v(-10, 6, -8), v(-12, 1.5, 2), 20, 12, 26, 8, 7, 18, -5.8, 2.3, 7).fov(70, 60))
				.cut(90, Cam.orbit(-12, 1.3, 2, 4.8, 4, 60, 105, 0.2, 0.8).fov(56, 50)));
		list.add(new Shot("events_warning", 85)
				.cut(0, Cam.fly(-4.6, 0.7, 9, -5.2, 0.5, 8.3, -5.8, 2.2, 4, -5.8, 2.9, 4).fov(56, 48).roll(0, 5)).shake(34, 0.9)
				.cut(48, Cam.fly(1, 3.5, 11, -0.5, 3, 9.5, -7, 3.6, 0).fov(66, 60)).shake(62, 0.9));
		list.add(new Shot("events_madness", 185).voice(20)
				.cut(0, Cam.fly(12, 1.2, 14, 9, 2.4, 11, -2, 4, 0, -2, 1.5, 0).fov(74, 66)).shake(26, 1).shake(38, 0.8).shake(50, 1)
				.cut(62, Cam.orbit(4, 0.35, 8, 2.2, 1.5, 20, 65, 0.15, 0.45).fov(48, 40))
				.cut(112, Cam.glide(v(-6, 2, -6), v(-6, 7, -8), 2, 0.9, 7, 1, 1, 6, -1, 1.3, 5).fov(70, 78)).shake(124, 0.5).shake(138, 0.5).shake(152, 0.5).shake(166, 0.7));
		list.add(new Shot("events_luck", 125)
				.cut(0, Cam.orbit(-4, 1.8, 6, 7, 4.6, -30, 20, 0.6, 1).fov(60, 52))
				.cut(70, Cam.fly(-4, 1.7, 9.6, -4, 1.8, 8.7, -4, 1.5, 4).fov(54, 42)).shake(108, 1.2));
		String goal = settings.get("event_goal").equals("endless") ? "events_endless" : "events_dragon";
		list.add(new Shot(goal, 140)
				.cut(0, Cam.fly(3, 1.3, 13, 0, 1.6, 11, -1, 3, 4, 0, 12, -14).fov(62, 72))
				.cut(66, Cam.glide(v(0, 9, -6), v(0, 5, 6), -20, 14, -14, -13, 9, -4, -8, 5, 3).fov(74, 64)).shake(84, 0.6)
				.cut(106, Cam.fly(0, 0.7, 2.0, 0, 0.9, 2.6, 0, 1.7, 7).fov(66, 56)));
		return list;
	}

	private static List<Shot> swap(Settings settings) {
		List<Shot> list = new ArrayList<>();
		list.add(new Shot("swap_gather", 130).title()
				.cut(0, Cam.glide(v(-14, 1, 0), v(-14, 1.2, 0), 2, 9, 14, -5, 4, 9, -10, 1.6, 4.4).fov(66, 56))
				.cut(76, Cam.fly(10, 2.2, -24.5, 11.6, 1.5, -26, 13.4, 1.2, -29).fov(58, 48)));
		list.add(new Shot("swap_switch", 120)
				.cut(0, Cam.fly(-10.5, 1.6, 3.4, -11.6, 1.7, 2.4, -14, 1.5, 0).fov(56, 46))
				.cut(36, Cam.fly(10.5, 1.6, 3.4, 11.6, 1.7, 2.4, 14, 1.5, 0).fov(56, 46)).shake(62, 0.8)
				.cut(66, Cam.orbit(14, 1.3, 0, 5, 3.6, -50, 10, 0.6, 0.8).fov(60, 52))
				.cut(94, Cam.orbit(-14, 1.3, 0, 5, 3.6, 50, 0, 0.6, 0.8).fov(60, 52)));
		list.add(new Shot("swap_trap", 200)
				.cut(0, Cam.orbit(0, 1.0, 4, 9, 6, 40, -25, 5.5, 3).fov(60, 54))
				.cut(76, Cam.fly(3.4, 2.4, 7.4, 2.4, 2.1, 6.4, 0, 1.5, 1.6).fov(54, 44))
				.cut(122, Cam.fly(0.4, 5.6, 10.5, 0.1, 4.0, 8.2, 0, 1, 3, 0, -1, 4).fov(58, 50)).shake(148, 0.7)
				.cut(170, Cam.fly(-15.4, 1.5, 3.2, -15, 1.6, 2.6, -14, 1.6, 0).fov(48, 40)));
		if (settings.on("swap_abilities")) list.add(new Shot("swap_choice", 135)
				.cut(0, Cam.fly(0, 1.9, 13.6, 0, 1.8, 12.2, 0, 1.7, 7).fov(58, 50))
				.cut(62, Cam.fly(-9, 2.5, 6, -6, 5, 4, -1, 2, 2, 1, 4, -4).fov(64, 58)).shake(92, 0.3));
		list.add(new Shot("swap_last", 120)
				.cut(0, Cam.fly(0.8, 1.0, 15.5, 0.6, 1.3, 18.5, 0, 2.4, 0, 0, 1.9, 4).fov(48, 44)).shake(44, 1.6).shake(54, 1).shake(62, 1));
		return list;
	}

	private static List<Shot> market(Settings settings) {
		List<Shot> list = new ArrayList<>();
		list.add(new Shot("market_open", 175).title()
				.cut(0, Cam.glide(v(0, 2, 0), v(0, 1.6, -3), 24, 13, 22, 14, 6, 14, 3, 2.3, 10, -3, 1.8, 6).fov(68, 60))
				.cut(112, Cam.fly(-6.5, 1.7, 1.6, 5.5, 1.7, 1.6, -5, 1.5, -5, 5, 1.5, -5).fov(54, 54)));
		list.add(new Shot("market_sell", 125)
				.cut(0, Cam.fly(3.6, 2.2, -25.4, 2.6, 1.4, -26.2, 0, 1.2, -29.5).fov(60, 50)).shake(26, 0.2)
				.cut(58, Cam.fly(3.2, 1.6, -0.4, 2.2, 1.7, -1.4, 0, 1.5, -4.4).fov(56, 46)));
		list.add(new Shot("market_crash", 130)
				.cut(0, Cam.fly(-11, 2, 17, -4, 5, 19, 0, 5, 3).fov(62, 60)).shake(48, 0.7)
				.cut(56, Cam.fly(7, 1.2, 14, 9, 2.6, 15, 4, 7, 3, 5, 2, 3).fov(66, 58)).shake(60, 0.6).shake(76, 0.6).shake(92, 0.8));
		if (settings.get("market_shop").equals("full")) list.add(new Shot("market_tools", 175)
				.cut(0, Cam.fly(4, 2.6, -25.6, 2.4, 1.9, -26, 0, 1.4, -30).fov(62, 52)).shake(16, 0.5).shake(34, 0.5)
				.cut(52, Cam.fly(-6.5, 1.1, 9.5, -7.5, 3, 11.5, -13, 5, 4, -13, 3, 4).fov(68, 62)).shake(72, 0.4)
				.cut(110, Cam.fly(12.4, 1.7, 11.6, 14.5, 2.6, 10.5, 10, 2, 4, 10, 1.8, -2).fov(60, 62)).shake(150, 1.6));
		list.add(new Shot("market_close", 130)
				.cut(0, Cam.fly(0, 6, -1.5, 0.6, 5.2, 0.2, 0, 5.6, -7).fov(48, 44)).shake(6, 0.4).shake(26, 0.4)
				.cut(44, Cam.orbit(0, 3.4, 8, 10, 6.5, -40, 45, 1, 3).fov(58, 52)));
		return list;
	}

	private static List<Shot> force() {
		List<Shot> list = new ArrayList<>();
		list.add(new Shot("force_quest", 125).title()
				.cut(0, Cam.fly(-6, 0.8, 6, 5, 1.2, 6.4, -2, 2.1, 12, 2, 2.1, 12).fov(60, 56))
				.cut(66, Cam.fly(0, 2.0, 17.5, 0, 2.6, 19.5, 0, 3.5, 6, 0, 5.4, 2).fov(56, 62)).shake(70, 0.4));
		list.add(new Shot("force_race", 150)
				.cut(0, Cam.fly(7, 1.0, 9, 7, 1.2, -9, 0, 1.4, 6, 0, 1.4, -14).fov(66, 60).linear())
				.cut(52, Cam.fly(3.2, 1.2, -25.4, 2.4, 1.9, -26.3, 0, 1.3, -29.5).fov(58, 48))
				.cut(88, Cam.fly(-0.8, 1.3, -24.8, -0.2, 1.4, -24, 0.4, 1.6, -28.6).fov(60, 50)).shake(90, 0.4)
				.cut(122, Cam.fly(0, 2.4, 4, 0, 3.4, 6, 0, 4.6, -8).fov(56, 60)).shake(124, 0.4));
		list.add(new Shot("force_kinds", 165).voice(10)
				.cut(0, Cam.orbit(-12, 1, 8, 4.6, 3.6, 40, 80, 0.8, 0.6).fov(56, 50))
				.cut(40, Cam.orbit(12, 1.1, 8, 6, 4.2, -60, -10, 0.6, 0.6).fov(62, 54)).shake(54, 0.25).shake(66, 0.25)
				.cut(80, Cam.fly(5, 3.6, 2, 5.5, 14.5, 3.5, 0, 2.2, 0, 0, 14.2, 0).fov(60, 66))
				.cut(120, Cam.fly(3.5, 2.4, 13.5, 3, 1.9, 13, 0, 1.6, 8, 0, 0, 8).fov(58, 50)).shake(142, 0.5));
		list.add(new Shot("force_harder", 135)
				.cut(0, Cam.fly(0, 1.2, 2, 0, 1.5, 15, 0, 1.5, -8, 0, 1.6, 4).fov(56, 60).linear()).shake(20, 0.2).shake(50, 0.3)
				.cut(74, Cam.fly(-4.5, 1.1, 8, -2.6, 1.4, 11.2, 0.9, 1.4, 5.5, 0.9, 1.3, 6.2).fov(66, 58).roll(4, -2)).shake(90, 0.4).shake(110, 0.4));
		list.add(new Shot("force_win", 125)
				.cut(0, Cam.fly(-5, 1, 15, 4, 1.6, 14, 0, 2.4, 6).fov(56, 52))
				.cut(66, Cam.glide(v(0, 3, 6), v(0, 6, 4), 3, 2.4, 11, 2, 4, 14, 0, 7.5, 19).fov(56, 66)).shake(68, 0.3));
		return list;
	}

	private static List<Shot> pillars(Settings settings) {
		List<Shot> list = new ArrayList<>();
		list.add(new Shot("pillars_start", 175).title()
				.cut(0, Cam.glide(v(0, 0, 0), v(0, 0, 18), 40, 15, 34, 22, 9, 42, 6, 3.4, 30).fov(68, 60))
				.cut(112, Cam.fly(2.6, 4.2, 25.6, 1.4, 6.8, 24.2, 0, 2.0, 21.6, 0, -5, 21.2).fov(62, 74).roll(0, 4)));
		list.add(new Shot("pillars_items", 175)
				.cut(0, Cam.fly(0.9, 1.5, 17.4, 0.6, 1.5, 17.0, 0, 2.6, 22).fov(60, 56))
				.cut(56, Cam.fly(14.6, 1.7, 9.8, 15.1, 1.6, 9.4, 19, 2.1, 11).fov(62, 54))
				.cut(112, Cam.orbit(0, -1, 0, 36, 33, 22, 48, 15, 13).fov(62, 58)));
		list.add(new Shot("pillars_bridge", 175)
				.cut(0, Cam.fly(7.5, 1.6, 21, 6.5, 2.4, 10, 0, 0.5, 19.5, 0, 0.7, 8).fov(62, 58).linear())
				.cut(94, Cam.fly(-2.4, 3.1, -2.6, -1.4, 2.7, -2.5, 0, 2.7, 1).fov(68, 62)));
		list.add(new Shot("pillars_fight", 150)
				.cut(0, Cam.orbit(0, 1.1, 11.6, 6.2, 4.4, 60, 100, 0.8, 0.3).fov(60, 52)).shake(44, 0.7)
				.cut(56, Cam.fly(0.8, 2.4, 17.4, 1.2, 1.8, 16.4, 3, 2, 14.4, 5, -20, 16.6).fov(68, 58))
				.cut(108, Cam.fly(3.2, 0.9, 14.4, 2.5, 1.0, 13.8, 0, 2.3, 10).fov(60, 54)));
		list.add(new Shot("pillars_clutch", 150).voice(4)
				.cut(0, Cam.fly(9.5, 7, 25, 9.5, -11, 25, 4, 6.5, 20, 4, -14.5, 20).fov(60, 56).linear().roll(-4, 4))
				.cut(38, Cam.fly(4.6, 3.2, 26.6, 4, 2.8, 26.2, 2.6, -5, 21, 1.6, -1.5, 21.6).fov(66, 60))
				.cut(54, Cam.fly(3.8, 1.4, 25.6, 2.8, 1.4, 25, 0, 1.9, 22).fov(58, 52))
				.cut(92, Cam.fly(0.7, 1.4, 17.6, 0.2, 1.5, 17.9, 0, 2.4, 22).fov(58, 52)));
		if (settings.on("pl_custom") || settings.on("pl_abilities")) list.add(new Shot("pillars_tricks", 190)
				.cut(0, Cam.fly(-5.5, 2.2, 6, -4.6, 2.6, 7.4, 0, 1.2, 11, 0, 1.1, 12).fov(66, 60)).shake(16, 0.5)
				.cut(84, Cam.fly(7.4, 1.6, 7.4, 6.6, 1.2, 8.2, 0.8, 0.8, 14, 1, -0.4, 11.8).fov(66, 62))
				.cut(146, Cam.fly(1.4, 1.2, 13.4, 1.0, 1.3, 13, 0, 2.2, 9).fov(58, 52)).shake(90, 0.3));
		list.add(new Shot("pillars_end", 165)
				.cut(0, Cam.fly(6, 3.5, 25, 8, 2.6, 23, 19, -1, 11, 19, -6, 11).fov(60, 54)).shake(22, 0.7)
				.cut(66, Cam.glide(v(0, 2.4, 22), v(0, 3, 18), 3, 1.2, 18, -4, 2.4, 17, -12, 7, 30, 6, 11, 44).fov(56, 68)));
		return list;
	}

	/** A camera that stands in one of the arenas around the studio. */
	private static Cam in(int[] arena, Cam cam) {
		return cam.moved(arena[0], 0, arena[1]);
	}

	private static List<Shot> quiz() {
		List<Shot> list = new ArrayList<>();
		list.add(new Shot("quiz_open", 120).dark(38).voice(56)
				.cut(0, Cam.fly(1.4, 2.9, 14.2, 0.7, 2.75, 10.6, 0, 2.5, 6.6).fov(46, 40)));
		list.add(new Shot("quiz_studio", 170).voice(14)
				.cut(0, Cam.glide(v(0, 4, 0), v(0, 12.6, -24), 21, 13, 21, 13, 9, 20, 4, 5.4, 18.5, 0, 6.4, 10, 0, 9.5, 2).fov(72, 62)));
		list.add(new Shot("quiz_formats", 200).voice(8)
				.cut(0, Cam.fly(-6.6, 2.2, 7.2, -4.6, 3.4, 7.6, 0, 1.6, 0, 0, 2.9, 0).fov(58, 52))
				.cut(58, Cam.fly(-2.6, 12.6, -5.6, -0.8, 13.2, -7, -0.2, 13.3, -24.6, 0, 13.3, -24.6).fov(58, 56))
				.cut(104, Cam.fly(2.4, 13.2, -7, 0.6, 13.3, -6, 0.2, 13.3, -24.6, 0, 13.3, -24.6).fov(57, 59))
				.cut(150, Cam.fly(-8.2, 3.4, 8.2, 7.4, 3.2, 8.8, -9.4, 2.1, 12.4, 9.4, 2.1, 12.4).fov(56, 56)).shake(158, 0.12));
		list.add(new Shot("quiz_bid", 290).voice(6)
				.cut(0, Cam.fly(-2.6, 12.8, -5.8, 0, 13.3, -7, 0, 13.3, -24.6).fov(59, 57))
				.cut(82, Cam.fly(-6.2, 3.1, 7.3, -5.6, 2.9, 8, -8, 2.2, 13).fov(46, 38))
				.cut(106, Cam.fly(4.9, 3.2, 10.9, 5.3, 2.75, 11.7, 6.13, 2.15, 13.15).fov(46, 38)).shake(118, 0.5)
				.cut(132, Cam.fly(0.8, 5.4, 9, 0, 4.4, -6, 0, 7.4, -34, 0, 4, -50).fov(62, 60))
				.cut(196, in(Backlot.HALL, Cam.fly(-1.7, 2.3, 11.8, -1.1, 1.9, 10.9, 0.4, 1.2, 0, 0.2, 1.3, 2).fov(68, 62)))
				.cut(246, in(Backlot.HALL, Cam.orbit(0, 1.2, 8, 9.5, 7.5, 60, 105, 4.4, 2.6).fov(62, 56))).shake(254, 0.15));
		list.add(new Shot("quiz_lab", 262).voice(10)
				.cut(0, in(Backlot.HALL, Cam.orbit(1.4, 1.5, 0, 11, 6.6, -30, 22, 2.6, 0.6).fov(62, 54))).shake(60, 0.7)
				.cut(96, Cam.fly(4.2, 1.9, -8.6, -3.8, 2.8, -8.2, 0, 1.8, 0, 0, 3.4, 0).fov(62, 58))
				.cut(146, in(Backlot.HALL, Cam.fly(9.5, 3.4, 12.5, 6.5, 2.6, 13.5, 0, 1.8, 0).fov(60, 66))).shake(172, 1.1).shake(176, 1.1).shake(180, 1.3)
				.cut(200, Cam.fly(-2.4, 12.9, -5.8, 0.6, 13.3, -7, 0, 13.3, -24.6).fov(59, 57))
				.cut(234, Cam.fly(-2, 7, -2, 2, 7.4, 1, -14, 5.6, 22, -4, 6, 26).fov(56, 60)));
		list.add(new Shot("quiz_games", 292).voice(8)
				.cut(0, in(Backlot.WINTER, Cam.orbit(0, 0.6, 0, 11.5, 9, 20, 62, 5.4, 3.8).fov(64, 58)))
				.cut(46, in(Backlot.SPLEEF, Cam.fly(6.6, 3, 7.4, 5.8, 3.8, 5.4, 1.2, 0.6, 2, 3.2, -2.4, 2).fov(62, 66)))
				.cut(92, in(Backlot.BOATS, Cam.fly(11.5, 3.2, 19.5, 12.5, 2.8, 18.5, -8, 0.3, 17, 0, 0.3, 17).fov(68, 62)))
				.cut(138, in(Backlot.TNTRUN, Cam.fly(0, 8.4, 9.4, 5, 7.4, 8.8, -6, 5.4, 0, 2.4, 3.8, 0).fov(64, 62)))
				.cut(184, in(Backlot.RANGE, Cam.fly(-4.2, 2.5, 14.6, 0.4, 2.5, 14.8, -1, 2.6, -10, 0.6, 3.2, -12).fov(54, 46)))
				.cut(226, in(Backlot.DISCO, Cam.fly(8.2, 4.8, 9.6, 5.4, 3.2, 8.8, 0.5, 0.6, 1, 1.2, 0.5, 1.4).fov(64, 58))).shake(258, 0.3));
		list.add(new Shot("quiz_finale", 262).voice(136)
				.cut(0, Cam.glide(v(0, 6, -10), v(0, 11, -20), 14, 16, 16, 5, 11, 15, 0, 7.5, 11).fov(74, 64))
				.cut(52, Cam.fly(0, 13.3, -5.2, 0, 13.3, -7, 0, 13.3, -24.6).fov(59, 57))
				.cut(108, Cam.fly(1.6, 3.1, 9, 0.6, 2.7, 10.2, 0, 2.1, 14.6).fov(48, 42))
				.cut(146, Cam.orbit(0, 4.4, 0, 9.4, 12.5, -46, 34, 0.6, 3).fov(58, 62)));
		list.add(new Shot("quiz_end", 156).voice(14)
				.cut(0, Cam.glide(v(0, 2.6, 6.6), v(0, 10.4, -20), 1.2, 2.9, 11.4, 0.6, 3.4, 14, 0, 6.2, 19, 0, 9, 22).fov(46, 66)));
		return list;
	}

	private static List<Shot> mole() {
		List<Shot> list = new ArrayList<>();
		int deep = dev.lockout.mole.Town.DEEP;
		list.add(new Shot("mole_town", 226).title().voice(30)
				.cut(0, Cam.glide(v(0, 9, 0), v(4, 4, -4), -48, 44, 46, -44, 24, 6, -14, 14, -24, 24, 10, -6).fov(72, 64))
				.cut(136, Cam.fly(-9.5, 1.2, 12.5, -5.6, 2.2, 8.6, 0, 1.6, 0, 0, 2.2, 0).fov(62, 52)));
		list.add(new Shot("mole_work", 226).voice(8)
				.cut(0, Cam.fly(1.4, deep + 1.5, -28.6, 0.2, deep + 1.3, -27.6, -2.4, deep + 1.2, -24.6).fov(62, 54))
				.cut(62, Cam.fly(-49.6, 2, -17.2, -49, 1.5, -18.2, -42, 0.8, -19.6).fov(56, 50))
				.cut(112, Cam.fly(6.7, deep + 1.7, -10, 6.7, deep + 1.5, -30.4, 8, deep + 0.9, -5, 8, deep + 0.9, -25.5).fov(66, 58).linear())
				.cut(166, Cam.fly(3.4, deep + 2.2, 27, 1.6, deep + 1.8, 28.8, -3, deep + 1.4, 33).fov(66, 58)));
		list.add(new Shot("mole_traitor", 196).voice(8)
				.cut(0, Cam.fly(-4.2, 1.5, 7.6, 3.4, 1.6, 7.8, -2.6, 1.5, 4.6, 1.6, 1.5, 4.6).fov(48, 46))
				.cut(58, Cam.fly(1.9, 1.3, 1.9, 1.3, 1.5, 2.5, 0.6, 1.1, 4.6).fov(52, 44))
				.cut(96, Cam.fly(13.6, deep + 1.5, -0.8, 13.2, deep + 1.4, -1.2, 13.2, deep + 1, -4).fov(58, 50)).shake(140, 0.5).shake(152, 0.5));
		list.add(new Shot("mole_kills", 212).voice(6)
				.cut(0, Cam.orbit(3, 0.8, 19, 4.6, 3.8, 20, 60, 1, 0.9).fov(56, 50)).shake(24, 0.4).shake(46, 0.4)
				.cut(72, Cam.fly(23, 1.4, 15, 23.6, 1.3, 14.6, 24, 1.2, 11).fov(58, 62)).shake(100, 0.8).shake(120, 0.4)
				.cut(134, Cam.fly(-2, 1.4, 20.6, -1.4, 1.7, 20.8, -6, 1.5, 17).fov(58, 62)).shake(174, 1.6));
		list.add(new Shot("mole_tablet", 224).voice(8)
				.cut(0, Cam.fly(-2.6, 12.4, 13, -0.6, 13, 11.6, 0, 13, 6).fov(52, 48))
				.cut(56, Cam.fly(1.4, 13.3, 11.2, 0.3, 13, 10.4, 0, 13, 6).fov(52, 46))
				.cut(112, Cam.fly(-6, 2.8, 12.6, -3.6, 2.2, 11.4, 1, 1.4, 5).fov(62, 56))
				.cut(172, Cam.fly(29.6, 3.4, 4.2, 31, 3.1, 3.4, 40, 2.6, -4).fov(66, 60)).shake(174, 0.8).shake(196, 0.4));
		list.add(new Shot("mole_meeting", 226).voice(8)
				.cut(0, Cam.fly(-18.6, deep + 0.7, -2.2, -18.2, deep + 0.9, -2.5, -15, deep + 0.9, -4).fov(58, 50)).shake(38, 0.5)
				.cut(74, Cam.orbit(0, 1, -28, 8.6, 7.4, 30, 70, 4.4, 2.4).fov(64, 58))
				.cut(146, Cam.fly(1.2, 3.4, -23.4, 0.2, 3.3, -24.2, 0, 3.2, -28).fov(54, 50)));
		list.add(new Shot("mole_vote", 160).voice(4)
				.cut(0, Cam.fly(2.1, 1.1, -24.1, 1.4, 1.1, -24.8, 0, 1.35, -28).fov(50, 48))
				.cut(58, Cam.fly(1.4, 1.2, -24.05, 0.05, 5.4, -27.2, 0, 1.2, -28, 0, -5.8, -28).fov(50, 64)).shake(64, 0.4).shake(92, 0.7)
				.cut(112, Cam.fly(-4.4, 1.4, -21.4, 3.2, 2.2, -21.2, 0, 1.4, -28).fov(62, 58)));
		list.add(new Shot("mole_end", 196).voice(10)
				.cut(0, Cam.orbit(0, 1.5, 6.4, 8.6, 6.4, -28, 10, 2.8, 0.9).fov(58, 54))
				.cut(96, Cam.glide(v(0, 2, 4), v(2, 12, -8), 5, 3, 14, 10, 9, 24, -6, 20, 40, -22, 34, 52).fov(58, 68)));
		return list;
	}
}
