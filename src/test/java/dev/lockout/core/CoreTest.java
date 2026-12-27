package dev.lockout.core;

import dev.lockout.events.MogStats;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CoreTest {
	private static final GameData DATA = GameData.load(null);
	private static final Map<String, Integer> ALL = new Settings().shares();
	private static final Set<String> FEATURES = Set.of("nether", "end", "structures");

	private static BoardGenerator.Request request(int size, int minutes, String difficulty, long seed) {
		return new BoardGenerator.Request(size, minutes, difficulty, ALL, FEATURES, 2, seed);
	}

	@Test
	void contentIsLargeEnough() {
		assertTrue(DATA.objectives.size() >= 250);
		assertTrue(DATA.rewards.size() >= 40);
		assertTrue(DATA.handicaps.values().stream().filter(h -> !h.chaos()).count() >= 18);
	}

	@Test
	void boardsNeverContainRelatedOrUnrealisticTasks() {
		BoardGenerator generator = new BoardGenerator(DATA.objectives.values());
		for (long seed = 0; seed < 300; seed++) {
			for (int[] shape : new int[][] {{3, 15}, {5, 35}, {7, 90}}) {
				List<ObjectiveDef> board = generator.generate(request(shape[0], shape[1], "mixed", seed));
				assertEquals(shape[0] * shape[0], board.size());
				Set<String> groups = new HashSet<>();
				for (ObjectiveDef o : board) {
					assertTrue(o.minutes() <= shape[1] * 0.55, o.id());
					for (String group : o.groups()) assertTrue(groups.add(group), group + " twice, seed " + seed);
				}
			}
		}
	}

	@Test
	void shortRoundsStillFillASmallBoard() {
		BoardGenerator generator = new BoardGenerator(DATA.objectives.values());
		for (String difficulty : Settings.def("difficulty").options()) {
			for (String minutes : Settings.def("time_limit").options()) {
				int size = Integer.parseInt(minutes) < 20 ? 5 : 7;
				BoardGenerator.Request r = new BoardGenerator.Request(size, Integer.parseInt(minutes), difficulty, ALL,
						Set.of(), 2, 5);
				int smallest = Integer.parseInt(minutes) < 20 ? 3 : 5;
				assertTrue(generator.largestSize(r) >= smallest, difficulty + " " + minutes + ": " + generator.largestSize(r));
			}
		}
	}

	@Test
	void sameSeedGivesTheSameBoardAndCategoriesAreRespected() {
		BoardGenerator generator = new BoardGenerator(DATA.objectives.values());
		assertEquals(generator.generate(request(5, 35, "mixed", 9)), generator.generate(request(5, 35, "mixed", 9)));
		var limited = new BoardGenerator.Request(3, 35, "mixed", Map.of("combat", 50, "movement", 50), Set.of(), 2, 1);
		for (ObjectiveDef o : generator.generate(limited)) {
			assertTrue(limited.shares().containsKey(o.category()));
			assertTrue(o.requires().isEmpty());
		}
	}

	@Test
	void replacementKeepsTheBoardValid() {
		BoardGenerator generator = new BoardGenerator(DATA.objectives.values());
		List<ObjectiveDef> board = generator.generate(request(5, 35, "mixed", 3));
		ObjectiveDef fresh = generator.replacement(board, 4, request(5, 35, "mixed", 77));
		assertNotNull(fresh);
		assertFalse(board.contains(fresh));
	}

	@Test
	void thirteenOfTwentyFiveWinsImmediately() {
		assertFalse(Scoring.evaluate(Map.of(0, 12, 1, 0), 13, false).over());
		assertEquals(0, Scoring.evaluate(Map.of(0, 13, 1, 0), 12, false).winner());
		assertTrue(Scoring.matchPoint(Map.of(0, 12, 1, 3), 10, 1));
	}

	@Test
	void tiesAndTimeLimits() {
		assertTrue(Scoring.evaluate(Map.of(0, 5, 1, 5), 4, true).tie());
		assertEquals(1, Scoring.evaluate(Map.of(0, 4, 1, 5), 9, true).winner());
		assertFalse(Scoring.evaluate(Map.of(0, 5, 1, 5, 2, 1), 1, false).over());
		assertFalse(Scoring.evaluate(Map.of(0, 24), 1, false).over());
		assertTrue(Scoring.evaluate(Map.of(0, 25), 0, false).over());
	}

	@Test
	void biddingRules() {
		Auction auction = new Auction(Map.of(0, 8, 1, 8, 2, 3), 300, false, 1);
		assertEquals(Auction.Refusal.NONE, auction.bid(0, 2));
		assertEquals(new Auction.Bid(0, 2), auction.tick());
		assertEquals(Auction.Refusal.LEADING, auction.bid(0, 5));
		assertEquals(Auction.Refusal.TOO_LOW, auction.bid(1, 2));
		assertEquals(Auction.Refusal.NOT_ALLOWED, auction.bid(2, 4));
		assertFalse(auction.pass(0));
		assertTrue(auction.pass(1));
		assertEquals(Auction.Refusal.PASSED, auction.bid(1, 8));
		assertTrue(auction.pass(2));
		auction.tick();
		assertEquals(Auction.Phase.FINAL_CALL, auction.phase());
		for (int i = 0; i < Auction.FINAL_CALL_TICKS; i++) auction.tick();
		assertEquals(Auction.Phase.SOLD, auction.phase());
		assertEquals(Auction.Refusal.CLOSED, auction.bid(2, 3));
	}

	@Test
	void simultaneousTopBidsAreDrawnFairly() {
		int first = 0;
		for (int seed = 0; seed < 2000; seed++) {
			Auction auction = new Auction(Map.of(0, 8, 1, 8), 300, false, seed);
			auction.bid(0, 4);
			auction.bid(1, 4);
			if (auction.tick().team() == 0) first++;
		}
		assertTrue(first > 850 && first < 1150, "team 0 won " + first);
	}

	@Test
	void lateBidsExtendButNeverForever() {
		Map<Integer, Integer> teams = Map.of(0, 8, 1, 8);
		Auction auction = new Auction(teams, 100, false, 1);
		int ticks = 0;
		int step = 0;
		while (auction.phase() != Auction.Phase.SOLD) {
			if (auction.remainingTicks() < 5 && step < 9) {
				auction.bid(step % 2, step);
				step++;
			}
			auction.tick();
			assertTrue(++ticks < 1000);
		}
		assertTrue(step > 1);
	}

	@Test
	void unsoldWhenEveryonePassesOrNobodyBids() {
		Auction passed = new Auction(Map.of(0, 8, 1, -1), 300, false, 1);
		passed.pass(0);
		passed.tick();
		assertEquals(Auction.Phase.UNSOLD, passed.phase());
		Auction silent = new Auction(Map.of(0, 8, 1, 8), 20, false, 1);
		for (int i = 0; i < 20 + Auction.FINAL_CALL_TICKS; i++) silent.tick();
		assertEquals(Auction.Phase.UNSOLD, silent.phase());
	}

	@Test
	void sealedBidsStayHiddenAndHighestPays() {
		Auction auction = new Auction(Map.of(0, 8, 1, 8, 2, 8), 300, true, 1);
		auction.bid(0, 3);
		auction.bid(1, 6);
		auction.tick();
		assertNull(auction.leading());
		assertEquals(Auction.Refusal.ALREADY_SEALED, auction.bid(1, 8));
		auction.pass(2);
		for (int i = 0; i <= Auction.FINAL_CALL_TICKS; i++) auction.tick();
		assertEquals(new Auction.Bid(1, 6), auction.leading());
		assertEquals(3, auction.sealedReveal().getFirst().step());
	}

	@Test
	void handicapsRespectTheirLimits() {
		HandicapDef hearts = DATA.handicaps.get("max_health");
		assertEquals(8, hearts.maxStep(0, 1, 2100));
		assertEquals(2, hearts.maxStep(4.5, 1, 2100));
		assertEquals(-1, hearts.maxStep(6, 1, 2100));
		HandicapDef delay = DATA.handicaps.get("start_delay");
		assertTrue(delay.value(delay.maxStep(0, 1, 600), 1) <= 60);
		for (HandicapDef h : DATA.handicaps.values()) {
			for (double strength : new double[] {0.7, 1, 1.3}) {
				for (int i = 1; i < 9; i++) assertTrue(h.value(i, strength) >= h.value(i - 1, strength), h.id());
				assertTrue(h.maxStep(0, strength, 2100) >= 0, h.id());
			}
		}
		assertTrue(DATA.handicaps.get("movement_speed").cap() <= 30);
		assertTrue(DATA.handicaps.get("mining_speed").cap() <= 50);
	}

	@Test
	void lotsAreUniqueAndNeverMakeTheBoardImpossible() {
		BoardGenerator generator = new BoardGenerator(DATA.objectives.values());
		AuctionPlanner planner = new AuctionPlanner(DATA.rewards.values(), DATA.handicaps.values(), DATA.balance());
		for (long seed = 0; seed < 300; seed++) {
			List<ObjectiveDef> board = generator.generate(request(5, 35, "mixed", seed));
			var lots = planner.plan(new AuctionPlanner.Request(8, board, false, "normal", 0.45, true, true,
					Set.of("ability", "kit", "item", "strategic"), 4, seed));
			assertEquals(8, lots.size());
			Set<String> tags = new HashSet<>();
			board.forEach(o -> tags.addAll(o.tags()));
			Set<String> seen = new HashSet<>();
			for (var lot : lots) {
				for (RewardDef r : lot.rewards()) {
					assertTrue(seen.add(r.id()));
					assertTrue(AuctionPlanner.trivialised(r, board) < 2);
				}
				assertFalse(lot.handicaps().isEmpty());
				for (HandicapDef h : lot.handicaps()) assertTrue(h.conflicts().stream().noneMatch(tags::contains));
			}
		}
	}

	@Test
	void presetsAndSettingsRoundTrip() {
		Settings settings = new Settings();
		assertEquals("auction", settings.get("mode"));
		assertEquals(3, settings.maxWins());
		settings.set("preset", "marathon");
		assertEquals(7, settings.getInt("board_size"));
		settings.cycle("board_size", 1);
		assertEquals("custom", settings.get("preset"));
		Settings copy = new Settings();
		assertTrue(copy.fromArray(settings.toArray()));
		assertEquals(settings, copy);
		assertFalse(copy.fromArray(new int[] {1, 2}));
	}

	@Test
	void pillarPresetsLeaveTheMapAndTheOtherModesAlone() {
		Settings settings = new Settings();
		settings.set("board_size", "7");
		settings.set("pl_map", "vault");
		assertEquals("enhanced", settings.get("pl_preset"));
		settings.set("pl_preset", "party");
		assertEquals("3", settings.get("pl_lives"));
		assertEquals("vault", settings.get("pl_map"));
		settings.set("pl_preset", "competitive");
		assertEquals("1", settings.get("pl_lives"));
		assertEquals("same", settings.get("pl_assign"));
		assertEquals(7, settings.getInt("board_size"));
		settings.set("pl_lives", "5");
		assertEquals("custom", settings.get("pl_preset"));
	}

	@Test
	void pillarSettingsWithoutEffectAreHidden() {
		Settings settings = new Settings();
		settings.set("pl_abilities", "off");
		assertFalse(settings.relevant("pl_assign"));
		assertFalse(settings.relevant("pl_cooldown"));
		settings.set("pl_abilities", "on");
		settings.set("pl_assign", "rotate");
		assertTrue(settings.relevant("pl_rotate"));
		settings.set("pl_custom", "off");
		assertFalse(settings.relevant("pl_custom_rate"));
		assertFalse(settings.relevant("pl_custom_max"));
	}

	@Test
	void slidersAlwaysMakeAHundredPercent() {
		Settings settings = new Settings();
		java.util.Random random = new java.util.Random(4);
		for (int i = 0; i < 2000; i++) {
			String category = Settings.CATEGORIES.get(random.nextInt(Settings.CATEGORIES.size()));
			int percent = random.nextInt(21) * 5;
			settings.share(category, percent);
			assertEquals(percent, settings.shares().get(category));
			assertEquals(100, settings.shares().values().stream().mapToInt(Integer::intValue).sum());
		}
		settings.evenShares();
		assertEquals(new Settings().shares(), settings.shares());
	}

	@Test
	void boardsFollowTheSliders() {
		BoardGenerator generator = new BoardGenerator(DATA.objectives.values());
		Settings settings = new Settings();
		for (String c : Settings.CATEGORIES) if (!List.of("survival", "items").contains(c)) settings.share(c, 0);
		settings.share("survival", 40);
		assertEquals(60, settings.shares().get("items"));
		for (long seed = 0; seed < 100; seed++) {
			var board = generator.generate(new BoardGenerator.Request(5, 35, "mixed", settings.shares(), FEATURES, 2, seed));
			assertEquals(10, board.stream().filter(o -> o.category().equals("survival")).count(), "seed " + seed);
			assertEquals(15, board.stream().filter(o -> o.category().equals("items")).count(), "seed " + seed);
		}
		for (String only : Settings.CATEGORIES) {
			settings.share(only, 100);
			assertEquals(25, generator.generate(new BoardGenerator.Request(5, 35, "mixed", settings.shares(), FEATURES, 2, 1)).size());
		}
	}

	@Test
	void stateMachineAlwaysLeadsBackToTheLobby() {
		for (GameState state : GameState.values()) {
			if (state != GameState.LOBBY && state != GameState.RESET) assertTrue(state.canMoveTo(GameState.RESET), state.name());
		}
		assertFalse(GameState.LOBBY.canMoveTo(GameState.RUNNING));
	}

	@Test
	void eventsDoNotRepeatAndRespectChannels() {
		List<EventPicker.Entry> entries = new java.util.ArrayList<>();
		for (int i = 0; i < 40; i++) {
			entries.add(new EventPicker.Entry("e" + i, "c" + i % 8, 1, i % 4 == 0 ? Set.of("gravity") : Set.of(), i % 2 == 0 ? "bad" : "good"));
		}
		EventPicker picker = new EventPicker(4);
		Map<String, Integer> counts = new HashMap<>();
		for (int i = 0; i < 30; i++) {
			EventPicker.Entry entry = picker.pick(entries, Set.of("gravity"));
			assertFalse(entry.channels().contains("gravity"));
			counts.merge(entry.id(), 1, Integer::sum);
		}
		assertTrue(counts.size() >= 25, "only " + counts.size() + " different events in 30 picks");
	}

	@Test
	void swapsNeverLeaveAnybodyInPlace() {
		var random = new java.util.Random(4);
		for (int players = 2; players <= 9; players++) {
			List<Integer> all = java.util.stream.IntStream.range(0, players).boxed().toList();
			java.util.Map<Integer, Integer> last = java.util.Map.of();
			for (int round = 0; round < 50; round++) {
				var pairs = SwapPairs.pair(all, p -> p, last, random);
				assertEquals(players, pairs.size());
				assertEquals(players, new java.util.HashSet<>(pairs.values()).size());
				pairs.forEach((player, place) -> assertNotEquals(player, place));
				if (players > 3) for (var entry : pairs.entrySet()) assertNotEquals(entry.getValue(), last.get(entry.getKey()));
				last = pairs;
			}
		}
		assertTrue(SwapPairs.pair(List.of(1), p -> p, java.util.Map.of(), random).isEmpty());
	}

	@Test
	void everyModeHasAPicture() {
		for (String mode : Settings.def("mode").options()) {
			assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/lockout/textures/gui/mode/" + mode + ".png")), mode + ": draw one in tools/make_modes.py");
		}
	}

	@Test
	void everySettingIsInTheMenuOnce() {
		java.util.Set<String> all = new java.util.HashSet<>(List.of("mode"));
		for (String mode : Settings.def("mode").options()) {
			List<String> ids = Settings.ids(mode);
			assertEquals(ids.size(), java.util.Set.copyOf(ids).size(), mode);
			all.addAll(ids);
		}
		Settings.defs().forEach(d -> assertTrue(all.contains(d.id()), d.id()));
	}

	@Test
	void aRoundAdoptsSingleSettings() {
		Settings running = new Settings(), planned = new Settings();
		planned.set("preset", "quick");
		planned.set("time_limit", "60");
		running.adopt(planned, "time_limit");
		assertEquals("60", running.get("time_limit"));
		assertEquals("5", running.get("board_size"));
		running.copy(planned);
		assertEquals(planned, running);
		planned.restore(Settings.ids("auction"));
		assertEquals(new Settings(), planned);
		assertTrue(Settings.live("pvp") && Settings.live("ev_mobs") && !Settings.live("board_size") && !Settings.live("mode"));
	}

	@Test
	void savedSettingsSurviveRemovedOnes() {
		Settings settings = new Settings();
		settings.set("swap_slots", "5");
		settings.set("market_time", "90");
		Map<String, String> saved = new HashMap<>(settings.toMap());
		saved.put("long_gone", "on");
		Settings named = new Settings();
		named.fromMap(saved);
		assertEquals(settings, named);

		int at = List.copyOf(settings.toMap().keySet()).indexOf("swap_slots") + 1;
		int[] now = settings.toArray();
		int[] old = new int[now.length + 1];
		System.arraycopy(now, 0, old, 0, at);
		old[at] = 1;
		System.arraycopy(now, at, old, at + 1, now.length - at);
		Settings numbers = new Settings();
		numbers.fromOldSave(old);
		assertEquals(settings, numbers);
	}

	@Test
	void teamMatesTakeTheOpponentsPlaces() {
		var random = new java.util.Random(4);
		for (int round = 0; round < 50; round++) {
			SwapPairs.pair(List.of(0, 1, 2, 3), p -> p / 2, java.util.Map.of(), random).forEach((player, place) -> assertNotEquals(player / 2, place / 2));
		}
	}

	private static Market market(double swing) {
		Market market = new Market(swing);
		market.add(new Market.Good("iron", 12, market.root("iron", "ores", 12), true));
		market.add(new Market.Good("iron_block", 116, market.root("iron", "ores", 12), false));
		market.add(new Market.Good("wheat", 2.5, market.root("wheat", "nature", 2.5), true));
		return market;
	}

	@Test
	void sellingLowersThePriceAndTimeRepairsIt() {
		Market market = market(1);
		Market.Good iron = market.good("iron");
		double before = market.price(iron);
		assertTrue(market.sell(iron, 64) < 64 * before);
		assertTrue(market.price(iron) < before * 0.6);
		assertEquals(market.price(iron) / iron.base(), market.price(market.good("iron_block")) / 116, 1e-9, "blocks share the glut of ingots");
		assertEquals(2.5, market.price(market.good("wheat")), 1e-9);
		var random = new java.util.Random(1);
		for (int i = 0; i < 1500; i++) market.second(List.of(), random);
		assertEquals(1, market.state(0)[0], 0.02);
	}

	@Test
	void manySmallSalesBringAsMuchAsOneBigOne() {
		Market big = market(1);
		Market small = market(1);
		double once = big.sell(big.good("iron"), 640);
		double often = 0;
		for (int i = 0; i < 640; i++) often += small.sell(small.good("iron"), 1);
		assertEquals(once, often, 0.5);
		assertEquals(big.price(big.good("iron")), small.price(small.good("iron")), 1e-6);
	}

	@Test
	void tradingInCirclesNeverPays() {
		for (double swing : new double[] {0.6, 1, 1.6}) {
			for (int amount : new int[] {1, 16, 64, 900}) {
				Market market = market(swing);
				Market.Good iron = market.good("iron");
				double paid = market.buy(iron, amount) * (1 + Market.SURCHARGE);
				assertTrue(market.sell(iron, amount) < paid);
			}
		}
	}

	@Test
	void economyEventsReachWhatTheyName() {
		var event = new MarketDef.Economy("x", "x", 60, Map.of("iron", 2.0, "nature", 0.5), 1, null);
		Market market = market(1);
		var random = new java.util.Random(1);
		for (int i = 0; i < 40; i++) market.second(List.of(event), random);
		assertEquals(2, market.state(0)[1], 0.02);
		assertEquals(0.5, market.state(1)[1], 0.02);
		var roots = new HashSet<String>();
		var categories = new HashSet<String>(Set.of("*"));
		DATA.prices.values().forEach(p -> {
			roots.add(p.root());
			categories.add(p.category());
		});
		DATA.economy.values().forEach(e -> e.factors().keySet().forEach(k -> assertTrue(roots.contains(k) || categories.contains(k), e.id() + " names unknown " + k)));
	}

	@Test
	void everyForceKindCoversTheWholeRound() {
		assertTrue(DATA.force.size() >= 500);
		for (String kind : Settings.FORCE_KINDS) {
			var levels = DATA.force.values().stream().filter(q -> q.category().equals(kind)).map(ObjectiveDef::difficulty).collect(java.util.stream.Collectors.toSet());
			assertTrue(levels.size() >= 4, kind + " only has " + levels);
		}
		DATA.force.values().forEach(q -> assertTrue(Settings.FORCE_KINDS.contains(q.category()) && q.minutes() > 0, q.id()));
	}

	@Test
	void forceQuestsGetHarderAndDoNotRepeat() {
		for (long seed = 0; seed < 40; seed++) {
			var random = new java.util.Random(seed);
			ForcePicker picker = new ForcePicker(DATA.force.values());
			Set<String> seen = new HashSet<>();
			double early = 0;
			double late = 0;
			String before = "";
			for (int i = 0; i < 60; i++) {
				double wanted = ForcePicker.difficulty("normal", i / 59.0);
				ObjectiveDef quest = picker.next(wanted, q -> true, q -> random.nextInt(4) > 0, random);
				assertTrue(seen.add(quest.id()), "repeated " + quest.id());
				assertNotEquals(before, quest.category());
				assertTrue(Math.abs(quest.difficulty() - wanted) <= 1.3);
				before = quest.category();
				if (i < 20) early += quest.difficulty();
				if (i >= 40) late += quest.difficulty();
			}
			assertTrue(late > early + 25, early + " to " + late);
		}
	}

	@Test
	void forceAlwaysFindsAQuestEvenWithOneKind() {
		var random = new java.util.Random(5);
		ForcePicker picker = new ForcePicker(DATA.force.values());
		for (int i = 0; i < 100; i++) assertEquals("height", picker.next(3, q -> q.category().equals("height"), q -> true, random).category());
		assertNull(picker.next(3, q -> false, q -> true, random));
	}

	@Test
	void mogBattlesAlwaysHaveAWinner() {
		var random = new java.util.Random(7);
		int[] wins = new int[2];
		for (int i = 0; i < 4000; i++) {
			int[] a = MogStats.roll(MogStats.player(new java.util.UUID(random.nextLong(), random.nextLong())), random), b = MogStats.roll(MogStats.mob(i % 2 == 0 ? "enderman" : "slime"), random);
			MogStats.settle(a, b, random);
			for (int score : a) assertTrue(score >= 0 && score <= MogStats.BEST);
			for (int score : b) assertTrue(score >= 0 && score <= MogStats.BEST);
			assertNotEquals(MogStats.total(a), MogStats.total(b));
			if (MogStats.total(a) > MogStats.total(b)) wins[i % 2]++;
		}
		// The looks of a creature decide more than luck.
		assertTrue(wins[0] < 600 && wins[1] > 1400, wins[0] + " / " + wins[1]);
	}
}
