package dev.lockout.quiz.rounds;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Hand made material for the rounds on the stage: hints, rooms and crime scenes. */
final class Riddles {
	/** @param answers the right one first */
	record Riddle(String id, String show, String sound, List<String> hints, List<String> answers, String info) {
	}

	/** @param things blocks and items that belong into this room */
	record Scene(String name, List<String> things) {
	}

	/** @param scene "block x y z size", "item:id x y z size" or "mob:id x y z yaw" */
	record Case(String id, String title, String question, List<String> answers, String info, List<String> scene) {
	}

	static final List<Riddle> WHO = new ArrayList<>();
	static final List<Scene> SCENES = new ArrayList<>();
	static final List<Case> CASES = new ArrayList<>();
	/** Block items that look better as an item. */
	static final Set<String> FLAT = Set.of("lantern", "torch", "candle", "flower_pot", "lever", "poppy", "red_mushroom", "soul_torch", "bell", "cake", "red_bed", "iron_chain", "brewing_stand", "ladder", "rail", "cobweb", "nether_wart", "chain", "campfire", "wheat_seeds", "carrot", "potato", "redstone", "string");

	private Riddles() {
	}

	private static void who(String id, String show, String sound, String hints, String answers, String info) {
		WHO.add(new Riddle(id, show, sound, List.of(hints.split(" \\| ")), List.of(answers.split(", ")), info));
	}

	private static void scene(String name, String things) {
		SCENES.add(new Scene(name, List.of(things.split(" "))));
	}

	private static void crime(String id, String title, String question, String answers, String info, String... scene) {
		CASES.add(new Case(id, title, question, List.of(answers.split(" \\| ")), info, List.of(scene)));
	}

	static {
		who("w_enderman", "mob:enderman", "entity.enderman.ambient", "Ich trage gern Dinge herum, die mir nicht gehören. | Regen ist nichts für mich. | Schau mir nicht in die Augen.", "Enderman, Hexe, Knarz, Schleim, Lohe, Hilfsgeist", "Er kann nur bestimmte Blöcke tragen, zum Beispiel Erde, Sand und Kürbisse.");
		who("w_witch", "mob:witch", "entity.witch.ambient", "Ich werfe mit Glas. | Mein Zuhause steht auf Stelzen im Sumpf. | Bei Verletzungen trinke ich etwas.", "Hexe, Magier, Plünderer, Dorfbewohner, Ertrunkener, Diener", "Schlägt ein Blitz neben einem Dorfbewohner ein, wird daraus eine Hexe.");
		who("w_creeper", "mob:creeper", "entity.creeper.primed", "Ich habe keine Arme. | Mein Vorbild war ein misslungenes Schwein. | Katzen machen mir Angst.", "Creeper, Skelett, Spinne, Enderman, Schleim, Zombie", "Beim Schweinemodell waren Höhe und Länge vertauscht. So entstand der Creeper.");
		who("w_axolotl", "mob:axolotl", "entity.axolotl.idle_water", "Mich gibt es in fünf Farben. | Eine davon ist sehr selten. | Wenn ich verletzt bin, stelle ich mich tot.", "Axolotl, Frosch, Tropenfisch, Kaulquappe, Tintenfisch, Schildkröte", "Der blaue Axolotl kommt nur mit einer Chance von 1 zu 1200 beim Züchten vor.");
		who("w_warden", "mob:warden", "entity.warden.heartbeat", "Ich bin blind. | Man hört mein Herz schlagen. | Wer schleicht, lebt länger.", "Warden, Eisengolem, Verwüster, Wither, Enderdrache, Creaking", "Er riecht und hört dich. Schallwellen macht er durch Wände hindurch.");
		who("w_allay", "mob:allay", "entity.allay.ambient_with_item", "Ich sammle, was du mir zeigst. | Ich mag Notenblöcke. | Plünderer sperren mich gern ein.", "Hilfsgeist, Plagegeist, Biene, Papagei, Fledermaus, Phantom", "Mit einem Amethystsplitter verdoppelt er sich beim Tanzen.");
		who("w_sniffer", "mob:sniffer", "entity.sniffer.idle", "Eigentlich war ich ausgestorben. | Mein Ei findet man mit einem Pinsel. | Ich habe die Nase immer am Boden.", "Schnüffler, Gürteltier, Verwüster, Kamel, Schildkröte, Pilzkuh", "Er gräbt Fackelliliensamen und Kannenpflanzenkapseln aus.");
		who("w_iron_golem", "mob:iron_golem", "entity.iron_golem.hurt", "Kinder bekommen von mir eine Blume. | Zum Heilen braucht man Metall. | Ich passe auf das Dorf auf.", "Eisengolem, Schneegolem, Warden, Verwüster, Dorfbewohner, Wither", "Er lässt Eisen und manchmal eine Mohnblume fallen.");
		who("w_ghast", "mob:ghast", "entity.ghast.ambient", "Ich weine viel. | Meine Geschosse kann man zurückschlagen. | Ich lebe im Nether und bin riesig.", "Ghast, Lohe, Phantom, Wither, Enderdrache, Plagegeist", "Mit seinem eigenen Feuerball besiegt, gibt es dafür einen Fortschritt.");
		who("w_shulker", "mob:shulker", "entity.shulker.ambient", "Ich verlasse mein Haus fast nie. | Wer mich trifft, schwebt. | Aus mir macht man sehr praktische Kisten.", "Shulker, Wächter, Endermite, Silberfisch, Schildkröte, Lohe", "Seine Geschosse verfolgen dich um Ecken.");
		who("w_goat", "mob:goat", "entity.goat.ambient", "Ich springe höher als alle anderen Hoftiere. | Ich schubse gern. | Mein Horn macht Musik.", "Ziege, Schaf, Lama, Pferd, Kaninchen, Polarbär", "Das Horn verliert sie, wenn sie gegen einen harten Block rennt.");
		who("w_villager", "mob:villager", "entity.villager.ambient", "Ich arbeite, schlafe und tratsche. | Meine Preise hängen von deinem Ruf ab. | Hm.", "Dorfbewohner, Hexe, Diener, Magier, Fahrender Händler, Piglin", "Nur der Nichtsnutz in Grün arbeitet nie.");
		who("w_phantom", "mob:phantom", "entity.phantom.ambient", "Ich bin die Rache für zu wenig Schlaf. | Tagsüber verbrenne ich. | Mit meiner Haut repariert man Flügel.", "Phantom, Fledermaus, Plagegeist, Ghast, Papagei, Hilfsgeist", "Es kommt frühestens nach drei Nächten ohne Schlaf.");
		who("w_strider", "mob:strider", "entity.strider.ambient", "Mir ist oft kalt. | Ich laufe da, wo andere verbrennen. | Gelenkt werde ich mit einem Pilz an der Angel.", "Schreiter, Hoglin, Kamel, Magmawürfel, Piglin, Schwein", "Außerhalb der Lava zittert er und wird langsamer.");
		who("w_turtle", "mob:turtle", "entity.turtle.ambient_land", "Ich komme immer wieder nach Hause. | Meine Kinder schlüpfen am Strand. | Aus meinem Panzer wird ein Helm.", "Schildkröte, Axolotl, Frosch, Delfin, Gürteltier, Polarbär", "Sie merkt sich den Strand, an dem sie geschlüpft ist.");
		who("w_bee", "mob:bee", "entity.bee.loop", "Ich steche nur einmal. | Rauch beruhigt mich. | Ich helfe den Feldern beim Wachsen.", "Biene, Hilfsgeist, Silberfisch, Papagei, Fledermaus, Spinne", "Nach dem Stich lebt sie nur noch etwa eine Minute.");
		who("w_snow_golem", "mob:snow_golem", "entity.snow_golem.ambient", "Ich habe Gemüse auf dem Kopf. | In der Wüste halte ich nicht lange. | Ich werfe, ohne weh zu tun.", "Schneegolem, Eisengolem, Eiswanderer, Schleim, Wasserleiche, Zombie", "Mit einer Schere kann man ihm den Kürbis abnehmen.");
		who("w_guardian", "mob:guardian", "entity.guardian.ambient", "Ich bewache etwas unter Wasser. | Mein Blick tut weh. | Ich habe nur ein Auge und viele Stacheln.", "Wächter, Kugelfisch, Ertrunkener, Tintenfisch, Shulker, Axolotl", "Wer ihn berührt, bekommt seine Stacheln zu spüren.");
		who("w_blaze", "mob:blaze", "entity.blaze.ambient", "Schneebälle tun mir weh. | Ohne mich gibt es keine Tränke. | Ich bewache Festungen und brenne.", "Lohe, Magmawürfel, Ghast, Wither-Skelett, Breeze, Piglin", "Lohenstaub ist auch der Brennstoff für den Braustand.");
		who("w_breeze", "mob:breeze", "entity.breeze.idle_ground", "Ich lebe in Prüfungskammern. | Pfeile lenke ich einfach ab. | Meine Schüsse bestehen aus Wind.", "Breeze, Lohe, Plagegeist, Hilfsgeist, Phantom, Creaking", "Aus einer Böenrute entstehen vier Windkugeln.");
		who("w_armadillo", "mob:armadillo", "entity.armadillo.ambient", "Spinnen machen einen Bogen um mich. | Bei Gefahr werde ich rund. | Aus mir kommt Rüstung für Wölfe.", "Gürteltier, Schildkröte, Schnüffler, Kaninchen, Ziege, Silberfisch", "Die Hornplatten bekommt man auch mit einem Pinsel.");
		who("w_llama", "mob:llama", "entity.llama.ambient", "Wer mich ärgert, wird nass. | Ich trage Teppich. | Händler nehmen mich gern mit.", "Lama, Kamel, Ziege, Esel, Schaf, Pferd", "Lamas folgen einander in einer Karawane.");
		who("w_silverfish", "mob:silverfish", "entity.silverfish.ambient", "Ich verstecke mich im Stein. | Werde ich verletzt, kommen meine Freunde. | Ich wohne beim Endportal.", "Silberfisch, Endermite, Höhlenspinne, Kaulquappe, Fledermaus, Biene", "Befallener Stein lässt sich deutlich schneller abbauen als echter.");
		who("w_panda", "mob:panda", "entity.panda.ambient", "Ich habe eine Persönlichkeit, zum Beispiel faul oder ängstlich. | Ich esse nur eine Sache. | Wenn mein Kind niest, erschrecke ich.", "Panda, Polarbär, Schaf, Wolf, Ozelot, Pilzkuh", "Beim Niesen fällt manchmal ein Schleimball heraus.");
		who("w_beacon", "block:beacon", "block.beacon.ambient", "Ich brauche ein teures Fundament. | Ich kann dich schneller und stärker machen. | Man sieht mich von sehr weit weg.", "Leuchtfeuer, Seelenlaterne, Aquisator, Endkristall, Seelenanker, Leitstein", "Die größte Pyramide besteht aus 164 Blöcken.");
		who("w_tnt", "block:tnt", "entity.tnt.primed", "Vier Sekunden, mehr bekommst du nicht. | Ich bestehe aus Sand und Schwarzpulver. | Unter Wasser mache ich nichts kaputt.", "TNT, Creeperkopf, Seelenanker, Endkristall, Feuerkugel, Magmablock", "Fünf Schwarzpulver und vier Sand ergeben ein TNT.");
		who("w_anvil", "block:anvil", "block.anvil.land", "Ich falle und tue weh. | Nach vielen Benutzungen gehe ich kaputt. | Bei mir bekommt man neue Namen.", "Amboss, Schleifstein, Schmiedetisch, Kessel, Glocke, Steinsäge", "In einem Amboss stecken 31 Eisenbarren.");
		who("w_respawn_anchor", "block:respawn_anchor", "block.respawn_anchor.charge", "In der Oberwelt sollte man mich nicht benutzen. | Ich werde mit leuchtenden Blöcken gefüttert. | Ich ersetze im Nether das Bett.", "Seelenanker, Leitstein, Endertruhe, Leuchtfeuer, Netherportal, Obsidian", "Er hat Platz für vier Ladungen Leuchtstein.");
		who("w_composter", "block:composter", "block.composter.fill", "Ich bin der Arbeitsplatz eines Bauern. | Ich fresse Reste. | Zurück bekommst du etwas für die Pflanzen.", "Komposter, Fass, Kessel, Trichter, Bienenstock, Webstuhl", "Bei sieben gefüllten Schichten gibt es ein Knochenmehl.");
		who("w_ender_chest", "block:ender_chest", "block.ender_chest.open", "Mein Inhalt ist überall derselbe. | Niemand sonst sieht deine Sachen darin. | Ohne Behutsamkeit bleibt von mir nur Obsidian.", "Endertruhe, Shulkerkiste, Fass, Redstone-Truhe, Trichter, Spender", "Sie hat 27 Plätze, für jeden Spieler eigene.");
		who("w_elytra", "item:elytra", "item.elytra.flying", "Mich gibt es nur an einem Ort. | Ich hänge in einem Rahmen auf einem Schiff. | Mit Raketen komme ich weit.", "Elytren, Phantomhaut, Dreizack, Sattel, Totem der Unsterblichkeit, Drachenkopf", "Bei einem Punkt Haltbarkeit hören sie auf zu fliegen, gehen aber nie ganz kaputt.");
		who("w_totem", "item:totem_of_undying", "item.totem.use", "Ich helfe nur ein einziges Mal. | Man bekommt mich von einem Magier. | Halte mich in der Hand, wenn es gefährlich wird.", "Totem der Unsterblichkeit, Verzauberter goldener Apfel, Netherstern, Herz des Meeres, Enderperle, Goldene Karotte", "Gegen einen Sturz ins Nichts hilft auch das Totem nicht.");
		who("w_trident", "item:trident", "item.trident.throw", "Man kann mich nicht herstellen. | Blitze gibt es mit der richtigen Verzauberung dazu. | Ertrunkene haben mich manchmal dabei.", "Dreizack, Streitkolben, Armbrust, Blitzableiter, Angel, Speer", "Sog zieht dich bei Regen mit ihm durch die Luft.");
		who("w_mace", "item:mace", "item.mace.smash_ground", "Je tiefer du fällst, desto besser bin ich. | Mein Kern ist schwer. | Man baut mich mit einer Böenrute.", "Streitkolben, Dreizack, Netheritaxt, Amboss, Armbrust, Diamantschwert", "Ein Treffer im Fallen verhindert den Fallschaden.");

		scene("Küche", "furnace smoker barrel crafting_table cauldron hay_block pumpkin melon oak_planks bread cake cooked_beef honey_bottle bowl");
		scene("Schmiede", "blast_furnace anvil smithing_table grindstone cauldron iron_block coal_block stone_bricks chest iron_sword iron_ingot shears flint_and_steel");
		scene("Bauernhof", "hay_block composter pumpkin melon beehive barrel oak_log coarse_dirt loom wheat carrot egg iron_hoe milk_bucket");
		scene("Mine", "coal_ore iron_ore gold_ore diamond_ore redstone_ore rail tnt cobblestone chest torch iron_pickaxe raw_iron lantern");
		scene("Schlafzimmer", "white_wool bookshelf chest jukebox oak_planks red_wool glass blue_wool note_block painting clock book candle");
		scene("Nether-Lager", "netherrack soul_sand magma_block glowstone blackstone gold_block shroomlight crying_obsidian ancient_debris blaze_rod ghast_tear nether_wart magma_cream");
		scene("Dorfplatz", "lectern fletching_table cartography_table bell barrel stonecutter hay_block cobblestone oak_log emerald bread poppy iron_ingot");
		scene("Zauberzimmer", "enchanting_table bookshelf obsidian lapis_block amethyst_block ender_chest purpur_block respawn_anchor crying_obsidian enchanted_book potion ender_eye experience_bottle");
		scene("Strandhütte", "sand barrel prismarine sponge sea_lantern dried_kelp_block oak_planks bubble_coral_block tube_coral_block fishing_rod cod nautilus_shell heart_of_the_sea");
		scene("Redstone-Keller", "redstone_block piston sticky_piston observer dispenser dropper target redstone_lamp slime_block repeater comparator lever redstone");
		scene("Winterlager", "snow_block packed_ice blue_ice spruce_log furnace spruce_planks chest white_wool jack_o_lantern snowball leather_boots campfire cooked_salmon");
		scene("Imkerei", "bee_nest beehive honey_block honeycomb_block hay_block oak_leaves moss_block flowering_azalea barrel honey_bottle honeycomb shears glass_bottle");

		crime("c_creeper", "Loch im Garten", "Wer hat hier zugeschlagen?", "Ein Creeper | Ein Enderman | Eine Hexe | Ein Zombie", "Krater, Schwarzpulver, und die Katze war nicht zu Hause: ein Creeper.",
				"grass_block -2.4 0 -1.6 1", "grass_block 2.4 0 -1.6 1", "grass_block -2.6 0 0.4 1", "grass_block 2.6 0 0.4 1", "coarse_dirt -1.3 0 -2 0.7", "coarse_dirt 1.3 0 -2 0.7", "gravel 0 0 -2.6 0.5", "item:gunpowder 0.3 0.4 0.6 0.8", "item:gunpowder -0.6 0.4 -0.2 0.6", "oak_planks 1.6 0 1.6 0.35", "oak_planks -1.8 0 1.5 0.3");
		crime("c_enderman", "Der verschwundene Block", "Wer war hier zu Besuch?", "Ein Enderman | Ein Creeper | Ein Silberfisch | Ein Plünderer", "Ein sauberes Loch, ein Block Gras an der falschen Stelle und eine Perle: ein Enderman.",
				"grass_block -2 0 -1 1", "grass_block -1 0 -1 1", "grass_block 1 0 -1 1", "grass_block 2 0 -1 1", "grass_block 0 0 -2 1", "oak_planks 2 1 -1 1", "grass_block 2 2 -1 1", "item:ender_pearl -0.2 0.6 1 0.9");
		crime("c_farm", "Die trockene Ernte", "Warum wächst hier nichts?", "Es fehlt Wasser | Es ist zu hell | Der Zaun ist zu niedrig | Es fehlt eine Biene", "Die Erde ist trocken. Wasser reicht vier Blöcke weit, hier ist weit und breit keins.",
				"farmland[moisture=0] -1.5 0 -1 1", "farmland[moisture=0] -0.5 0 -1 1", "farmland[moisture=0] 0.5 0 -1 1", "farmland[moisture=0] 1.5 0 -1 1", "farmland[moisture=0] -1.5 0 0 1", "farmland[moisture=0] -0.5 0 0 1", "farmland[moisture=0] 0.5 0 0 1", "dirt 1.5 0 0 1", "wheat[age=1] -1.5 0.94 -1 1", "wheat[age=1] 0.5 0.94 -1 1", "wheat[age=1] -0.5 0.94 0 1", "item:bucket 2.2 0.5 1.6 0.8", "torch -2.6 0 -2 1");
		crime("c_golem", "Eisen im Dorf", "Was ist hier umgefallen?", "Ein Eisengolem | Ein Schmied | Ein Plünderer | Ein Schneegolem", "Eisenbarren und eine Mohnblume, das lässt nur ein Eisengolem zurück.",
				"dirt_path -1.5 0 -1 1", "dirt_path -0.5 0 -1 1", "dirt_path 0.5 0 -1 1", "cobblestone 2 0 -2 1", "bell 2 1 -2 1", "item:iron_ingot 0 0.5 0.8 0.8", "item:iron_ingot 0.8 0.5 0.4 0.8", "item:iron_ingot -0.8 0.5 0.6 0.8", "item:poppy 0.2 0.6 1.8 0.9");
		crime("c_bed", "Gute Nacht im Nether", "Was ist hier explodiert?", "Ein Bett | TNT | Ein Creeper | Ein Seelenanker", "Im Nether explodieren Betten, sobald jemand schlafen will. Der Seelenanker ist genau dafür da und steht unbenutzt daneben.",
				"netherrack -2.2 0 -1.8 1", "netherrack 2.2 0 -1.6 1", "netherrack -2.4 0 0.6 0.7", "fire -1.4 0 -1.6 1", "fire 1.2 0 -0.8 1", "red_wool -0.4 0 0.6 0.35", "white_wool 0.6 0 0.9 0.35", "oak_planks 0.1 0 1.7 0.3", "respawn_anchor[charges=0] 2.4 0 1.2 0.8");
		crime("c_portal", "Kein Durchkommen", "Warum geht das Portal nicht an?", "Der Rahmen ist zu klein | Es fehlt Feuerzeug | Man braucht weinendes Obsidian | Es ist Tag", "Innen muss mindestens zwei breit und drei hoch Platz sein. Hier sind es zwei mal zwei.",
				"obsidian -1.5 0 -1 1", "obsidian -0.5 0 -1 1", "obsidian 0.5 0 -1 1", "obsidian 1.5 0 -1 1", "obsidian -1.5 1 -1 1", "obsidian -1.5 2 -1 1", "obsidian 1.5 1 -1 1", "obsidian 1.5 2 -1 1", "obsidian -1.5 3 -1 1", "obsidian -0.5 3 -1 1", "obsidian 0.5 3 -1 1", "obsidian 1.5 3 -1 1", "item:flint_and_steel 0 0.6 1.2 0.9");
		crime("c_wither", "Schwarze Blumen", "Wer hat hier gekämpft?", "Der Wither | Der Wärter | Eine Hexe | Ein Ghast", "Witherrosen wachsen nur dort, wo der Wither jemanden besiegt hat.",
				"soul_sand 0 0 -1.6 1", "soul_sand 0 1 -1.6 1", "soul_sand -1 1 -1.6 1", "cobblestone 2 0 -1.4 0.5", "cobblestone -2.2 0 -0.6 0.4", "wither_rose -0.8 0 0.6 1", "wither_rose 0.9 0 0.9 1", "wither_rose 0 0 1.8 1", "item:wither_skeleton_skull 2 0.6 0.9 0.9");
		crime("c_sculk", "Leise bitte", "Was passiert, wenn hier jemand rennt?", "Ein Wärter kommt | Der Boden bricht ein | Es wird Nacht | Silberfische kriechen heraus", "Sensor und Schreier stehen nebeneinander. Beim vierten Mal kommt der Wärter.",
				"sculk -1.5 0 -1 1", "sculk -0.5 0 -1 1", "sculk 0.5 0 -1 1", "sculk 1.5 0 -1 1", "sculk -0.5 0 0 1", "sculk 0.5 0 0 1", "sculk_sensor -0.5 1 -1 1", "sculk_shrieker[can_summon=true] 0.5 1 0 1", "deepslate -2.5 0 -1 1", "deepslate 2.5 0 -1 1");
		crime("c_cat", "Ruhige Nacht", "Warum kommt hier kein Creeper näher?", "Wegen der Katze | Wegen der Laterne | Wegen des Betts | Wegen des Gartens", "Creeper laufen vor Katzen und Ozelots davon.",
				"grass_block -2 0 -1.6 1", "grass_block 2 0 -1.6 1", "hay_block 1.8 0 0.8 0.9", "mob:cat -0.4 0 0.8 0", "poppy 2 1 -1.6 1", "oak_planks 0 0 -2 1", "lantern 0 1 -2 1");
		crime("c_ice", "Nasse Füße", "Warum ist das Eis hier weg?", "Das Licht hat es geschmolzen | Jemand hat Salz gestreut | Ein Schneegolem war da | Es hat geregnet", "Eis und Schnee schmelzen neben hellen Lichtquellen, zum Beispiel Laternen. Packeis nicht.",
				"ice -2 0 -1.5 1", "ice 2 0 -1.5 1", "ice -2.4 0 0.2 1", "ice 2.4 0 0.2 1", "blue_stained_glass -0.5 0 -0.8 1", "blue_stained_glass 0.5 0 -0.8 1", "blue_stained_glass 0 0 0.2 1", "spruce_log 0 0 -2.4 1", "lantern 0 1 -2.4 1");
		crime("c_dispenser", "Der Schuss im Gang", "Wo war diese Falle versteckt?", "In einem Dschungeltempel | In einem Dorf | In einer Netherfestung | In einem Iglu", "Stolperdraht, Spender und Ranken an bemoostem Stein: der Dschungeltempel.",
				"mossy_cobblestone -2 0 -1.6 1", "mossy_cobblestone -1 0 -1.6 1", "cobblestone 0 0 -1.6 1", "mossy_cobblestone 1 0 -1.6 1", "cobblestone 2 0 -1.6 1", "dispenser[facing=south] 0 1 -1.6 1", "mossy_cobblestone -2 1 -1.6 1", "mossy_cobblestone 2 1 -1.6 1", "item:arrow 0.2 0.5 0.4 0.8", "item:tripwire_hook -2 0.7 0.6 0.8", "item:string 0.9 0.5 1.2 0.8", "item:vine 1.9 0.8 0.6 0.9");
		crime("c_thunder", "Nach dem Gewitter", "Was war das vorher für ein Tier?", "Ein Schwein | Eine Kuh | Ein Schaf | Ein Huhn", "Schlägt neben einem Schwein der Blitz ein, steht dort danach ein zombifizierter Piglin.",
				"grass_block -2 0 -1.4 1", "grass_block 2 0 -1.4 1", "oak_fence -1 0 -1.8 1", "oak_fence 0 0 -1.8 1", "oak_fence 1 0 -1.8 1", "fire -1.6 0 0.6 0.8", "mob:zombified_piglin 0 0 0.4 0", "item:carrot 1.6 0.5 1.2 0.8", "lightning_rod 2 1 -1.4 1");
		crime("c_conduit", "Leuchtendes Meer", "Welcher Block fehlt in der Mitte?", "Ein Aquisator | Ein Leuchtfeuer | Ein Schwamm | Eine Endertruhe", "Ein Rahmen aus Prismarin gehört zum Aquisator. Er lässt dich unter Wasser atmen und sehen.",
				"prismarine -1.5 0 0 0.7", "prismarine 1.5 0 0 0.7", "prismarine 0 0 -1.5 0.7", "prismarine -1.5 1.4 0 0.7", "prismarine 1.5 1.4 0 0.7", "sea_lantern -1.5 0.7 0 0.7", "sea_lantern 1.5 0.7 0 0.7", "prismarine_bricks 0 2.1 0 0.7", "item:nautilus_shell 2.4 0.5 1.4 0.8", "item:heart_of_the_sea -2.4 0.5 1.4 0.8");
		crime("c_piglin", "Schlechte Laune", "Was hat die Piglins hier wütend gemacht?", "Jemand hat die Truhe geöffnet | Es lag zu viel Gold herum | Das Feuer war aus | Es war zu laut", "Piglins mögen es nicht, wenn man vor ihren Augen Truhen öffnet oder Gold abbaut.",
				"blackstone -2 0 -1.6 1", "gilded_blackstone -1 0 -1.6 1", "blackstone 2 0 -1.6 1", "gold_block 1 0 -1.6 1", "chest 0 0 -0.6 1", "mob:piglin -1.8 0 0.6 -60", "mob:piglin 1.8 0 0.6 60", "item:gold_ingot 0.2 0.5 1.2 0.8");
	}

	static Scene scene(String name) {
		return SCENES.stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
	}
}
