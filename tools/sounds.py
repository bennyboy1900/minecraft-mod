#!/usr/bin/env python3
"""Sound design of the mod. Nothing is synthesised: every cue is a small arrangement of recordings that ship with
Minecraft, played by name and in layers. Writes assets/lockout/sounds.json and assets/lockout/cues.json.

Usage: python3 tools/sounds.py                     (run from the repository root)
       python3 tools/sounds.py --check <assets>    mixes every cue and prints how loud it is (numpy and ffmpeg)

<assets> is a folder with Minecraft's indexes/ and objects/, for example ~/.gradle/caches/fabric-loom/assets.
"""
import json
import pathlib
import sys

import quiz_band

OUT = pathlib.Path("src/main/resources/assets/lockout")
CUES = {}


def L(files, volume=1.0, pitch=1.0, at=0):
    """One layer: a file or several to choose from, volume up to 1, pitch 0.5 to 2, delay in ticks."""
    return dict(files=files.split(), volume=round(volume, 3), pitch=round(min(2, max(0.5, pitch)), 4), at=at)


def n(step):
    """Pitch of a note block, 0 to 24."""
    return 2 ** ((step - 12) / 12)


def tune(instrument, notes, volume=1.0):
    """notes: (tick, step) pairs. Several steps on one tick make a chord."""
    return [L("note/" + instrument, volume, n(step), at) for at, *steps in notes for step in steps]


def roll(ticks, start=0, low=0.15, high=0.7, instrument="snare"):
    """Drum roll that grows."""
    return [L("note/" + instrument, low + (high - low) * i / max(1, ticks - 1), 0.92 + 0.08 * (i % 2), start + i) for i in range(ticks)]


def cue(name, *layers):
    flat = []
    for layer in layers:
        flat += layer if isinstance(layer, list) else [layer]
    CUES[name] = sorted(map(dict, flat), key=lambda x: x["at"])


CLAPS = "mob/villager/yes1 mob/villager/yes2 mob/wandering_trader/yes1 mob/wandering_trader/yes2 mob/wandering_trader/yes3"
CHEERS = "mob/pillager/celebrate1 mob/pillager/celebrate2 mob/pillager/celebrate3 mob/pillager/celebrate4 mob/vindication_illager/celebrate1 mob/vindication_illager/celebrate2 mob/evocation_illager/celebrate entity/witch/celebrate"
COINS = "item/armor/equip_gold1 item/armor/equip_gold2 item/armor/equip_gold3 item/armor/equip_gold4 item/armor/equip_gold5 item/armor/equip_gold6"
CHAIN = "item/armor/equip_chain1 item/armor/equip_chain2 item/armor/equip_chain4 item/armor/equip_chain5"
GAVEL = "item/shield/block1 item/shield/block3 item/shield/block4 item/shield/block5"
ORB = "random/orb"
SMASH = "item/mace/smash_ground1 item/mace/smash_ground2 item/mace/smash_ground3"
BLASTS = "fireworks/largeblast1 fireworks/blast1"
TOLL = "block/bell/bell_use01 block/bell/bell_use02"


def crowd(start, count, volume=0.35, spread=3):
    """The villagers on the ranks."""
    return [L(CLAPS if i % 3 else CHEERS, volume * (0.7 + 0.3 * (i * 7 % 5) / 4), 0.85 + 0.09 * (i * 5 % 6), start + i * spread // 2) for i in range(count)]


def coins(start, count, volume=0.7):
    return [L(COINS if i % 2 else CHAIN, volume, 1.25 + 0.11 * (i * 3 % 7), start + i) for i in range(count)]


# ---------------------------------------------------------------- interface
cue("ui.hover", L("entity/itemframe/rotate_item1 entity/itemframe/rotate_item2 entity/itemframe/rotate_item3", 0.55, 1.5))
cue("ui.click", L("random/wood_click", 0.55, 1.35), L("random/click", 0.5, 1.5))
cue("ui.change", L("random/wood_click", 0.4, 1.6), L("item/armor/equip_generic1 item/armor/equip_generic4", 0.5, 1.5), tune("iron_xylophone", [(1, 19)], 0.25))
cue("ui.deny", L("block/decorated_pot/insert_fail1 block/decorated_pot/insert_fail2", 0.9, 0.8), tune("bass", [(0, 6), (3, 3)], 0.6))
cue("ui.join", L("block/scaffold/place1 block/scaffold/place3", 0.6, 1.1), tune("harp2", [(0, 7), (2, 12)], 0.7), L("item/armor/equip_leather1", 0.6, 1.2, 1))
cue("ui.ready", L(GAVEL, 0.3, 1.5), tune("iron_xylophone", [(0, 12), (2, 16), (4, 19)], 0.55), L(ORB, 0.4, 1.3, 4))

# ---------------------------------------------------------------- show
cue("show.tick", L("random/wood_click", 0.9, 0.9), L("note/hat", 0.8, 1), L("note/bd", 0.35, 1.2))
cue("show.go", L(SMASH, 0.8, 1.1), tune("trumpet", [(0, 7, 12, 16, 19), (2, 7, 12, 16, 19), (4, 12, 16, 19, 24)], 0.5), L("item/goat_horn/call1", 0.55, 1.2, 1),
    L(BLASTS, 0.9, 1, 4), L("fireworks/twinkle1", 0.6, 1, 12), crowd(6, 6, 0.3))
cue("show.intro", roll(22), L("block/end_portal/endportal", 0.35, 1.25), tune("trumpet", [(22, 12, 7), (26, 12, 7), (28, 12, 7), (30, 16, 12, 7), (36, 14, 11, 7), (40, 16, 12), (44, 19, 16, 12), (46, 19, 16, 12), (48, 24, 19, 16, 12)], 0.5),
    tune("bd", [(22, 6), (30, 6), (36, 6), (44, 6), (48, 4)], 0.8), tune("bell", [(48, 12, 19, 24)], 0.6), L(BLASTS, 0.9, 0.9, 48), L("fireworks/twinkle1", 0.6, 1, 56), crowd(48, 12, 0.36))
cue("show.reel_tick", L("random/wood_click", 0.7, 1.45), L("note/xylobone", 0.3, 1.5))
cue("show.reel_stop", L("tile/piston/in", 0.6, 1.4), L(GAVEL, 0.45, 1.25), tune("cow_bell", [(0, 14)], 0.6), tune("bell", [(0, 19)], 0.5))
cue("show.reveal", L("block/vault/eject1 block/vault/eject2 block/vault/eject3", 0.9, 1.1), tune("iron_xylophone", [(0, 7), (2, 12), (4, 16), (6, 19)], 0.6), tune("bell", [(6, 19, 24)], 0.45), crowd(8, 3, 0.25))
cue("show.reveal_rare", L("item/trident/return1", 0.7, 1.2), tune("iron_xylophone", [(0, 7), (1, 12), (2, 16), (3, 19), (5, 24)], 0.6), tune("trumpet", [(5, 12, 16, 19), (9, 14, 17, 21), (13, 16, 19, 24)], 0.42),
    L("random/levelup", 0.6, 1.1, 5), L("fireworks/twinkle1", 0.7, 1.1, 14), crowd(12, 7, 0.33))
cue("show.reveal_legendary", roll(12, 0, 0.2, 0.8), L("item/totem/use_totem", 0.55, 1, 12), L(SMASH, 0.9, 0.9, 12), tune("trumpet", [(12, 7, 12, 16), (16, 7, 12, 16), (18, 9, 14, 17), (20, 12, 16, 19), (26, 16, 19, 24), (28, 16, 19, 24)], 0.5),
    tune("bell", [(28, 12, 16, 19, 24)], 0.6), L("ui/toast/challenge_complete", 0.45, 1, 14), L(BLASTS, 1, 0.9, 28), L("fireworks/twinkle1", 0.8, 1, 34), crowd(28, 14, 0.42, 2))
cue("show.bid", L(GAVEL, 0.35, 1.45), tune("cow_bell", [(0, 12)], 0.45), tune("bell", [(1, 16), (3, 21)], 0.6), L("mob/villager/haggle1 mob/villager/haggle2 mob/wandering_trader/haggle1 mob/wandering_trader/haggle2", 0.45, 1, 3))
cue("show.outbid", tune("guitar", [(0, 14), (3, 11), (6, 6)], 0.8), tune("bass", [(6, 6)], 0.8), L("mob/villager/no1 mob/villager/no2 mob/villager/no3", 0.7, 0.95, 4))
cue("show.final_call", L("mob/warden/heartbeat_1", 0.8, 1.1), tune("bell", [(0, 12), (5, 12)], 0.8), L(TOLL, 1, 1), L(TOLL, 1, 1, 5))
cue("show.sold", L(GAVEL, 0.7, 0.75), L("random/wood_click", 0.8, 0.6), L(GAVEL, 0.7, 0.75, 5), L("random/wood_click", 0.8, 0.6, 5), L(GAVEL, 1, 0.65, 11), L("damage/fallbig", 0.6, 0.8, 11),
    tune("trumpet", [(13, 12, 16, 19), (15, 12, 16, 19), (17, 16, 19, 24)], 0.4), coins(13, 8, 0.6), crowd(14, 10, 0.4, 2))
cue("show.passed", tune("trumpet_oxidized", [(0, 9), (4, 7), (8, 4)], 0.45), L("mob/wandering_trader/no1 mob/villager/no2", 0.35, 0.95, 6))

# ---------------------------------------------------------------- LOCKOUT
cue("play.claim", L("block/vault/insert", 0.8, 1.2), tune("iron_xylophone", [(0, 7), (2, 12), (4, 16), (6, 19), (8, 24)], 0.6), tune("bell", [(8, 12, 19)], 0.5), L("random/levelup", 0.5, 1.15, 5), L("fireworks/blast1", 0.6, 1.2, 8))
cue("play.claim_other", L("block/iron_trapdoor/close1", 0.8, 0.8), tune("guitar", [(0, 11), (4, 7)], 0.7), tune("bass", [(0, 11), (4, 7)], 0.6))
cue("play.lead", tune("flute", [(0, 12), (2, 16), (4, 19), (6, 24)], 0.5), tune("trumpet", [(6, 12, 16, 19), (9, 16, 19, 24)], 0.4), L("item/armor/equip_netherite1", 0.6, 1.2, 6))
cue("play.match_point", L("mob/warden/heartbeat_1", 1, 1), L("mob/warden/heartbeat_2", 1, 1.05, 12), L("event/raid/raidhorn_02", 0.45, 1.15, 4), tune("bell", [(0, 6), (12, 6), (24, 6)], 0.8), L(TOLL, 1, 0.7), L("mob/warden/heartbeat_3", 1, 1.1, 24))
cue("play.victory", roll(10, 0, 0.3, 0.8), L(SMASH, 0.9, 1, 10), tune("trumpet", [(10, 7, 12, 16), (13, 7, 12, 16), (16, 7, 12, 16), (19, 12, 16, 19), (26, 9, 14, 17), (32, 14, 17, 21), (38, 16, 19, 24), (41, 16, 19, 24), (44, 16, 19, 24)], 0.5),
    tune("bd", [(10, 6), (19, 6), (26, 6), (32, 6), (38, 4)], 0.8), tune("bell", [(38, 12, 16, 19, 24)], 0.7), L("ui/toast/challenge_complete", 0.6, 1, 38), L("item/totem/use_totem", 0.4, 1, 38),
    [L("fireworks/launch1", 0.6, 1, t) for t in (22, 34, 46)], [L(BLASTS, 0.9, 0.85 + 0.1 * i, 40 + i * 9) for i in range(5)], [L("fireworks/twinkle1", 0.7, 1, 46 + i * 14) for i in range(3)], crowd(38, 26, 0.42, 4))
cue("play.ability", L("entity/wind_charge/wind_burst2", 0.7, 1.25), L("block/beacon/power1", 0.6, 1.6), tune("iron_xylophone", [(0, 19), (1, 24)], 0.35))
cue("play.ability_ready", tune("bell", [(0, 12), (3, 19)], 0.6), tune("icechime", [(3, 12)], 0.8))

# ---------------------------------------------------------------- Random Events
cue("event.warn", L("event/mob_effects/raid_omen", 0.55, 1.25), tune("pling", [(0, 12), (3, 6), (6, 12), (9, 6)], 0.6), tune("bd", [(0, 6), (6, 6)], 0.6))
START = [L(SMASH, 0.7, 1), L("mob/breeze/shoot", 0.7, 0.9)]
EVENTS = {
    "physics": [L("block/beacon/activate", 0.9, 1.3), tune("flute", [(2, 6), (4, 12), (6, 18), (8, 24)], 0.45)],
    "body": [L("mob/evocation_illager/prepare_wololo", 0.6, 1.2), L("item/bottle/drink_honey1", 0.8, 0.8, 2)],
    "mechanics": [L("tile/piston/out", 1, 0.9, 2), L("tile/piston/in", 1, 1.1, 7), L("random/anvil_use", 0.35, 1.2, 4), L("block/grindstone/grindstone3", 0.7, 1, 9)],
    "challenge": [tune("trumpet", [(2, 12), (4, 12), (6, 12, 16), (9, 16, 19)], 0.5), roll(6, 0, 0.3, 0.6)],
    "world": [L("ambient/weather/thunder1", 0.7, 1, 2), L("random/explode2", 0.35, 0.6)],
    "loot": [L("block/vault/open_shutter", 0.7, 1.1), coins(4, 9, 0.8), tune("bell", [(6, 16), (8, 19), (10, 24)], 0.6)],
    "camera": [L("block/conduit/activate", 0.8, 1.3), L("item/spyglass/use", 1, 1, 2), L("mob/endermen/portal", 0.5, 1.4, 4)],
    "mobs": [L("event/raid/raidhorn_04", 0.6, 1.1), L("mob/warden/heartbeat_2", 0.8, 1.2, 6)],
    "multiplayer": [tune("bell", [(2, 12), (5, 16), (8, 12)], 0.7), crowd(4, 6, 0.4)],
    "rules": [L(GAVEL, 0.8, 0.7, 3), L(GAVEL, 0.8, 0.7, 7), L("item/book/open_flip1", 1, 0.9, 10)],
}
cue("event.start", START, tune("trumpet", [(2, 6, 12), (5, 6, 13)], 0.4))
for name, layers in EVENTS.items():
    cue("event.start_" + name, START, *layers)
cue("event.special", L("block/end_portal/endportal", 0.6, 1.1), L("mob/enderdragon/growl3", 0.3, 1.1, 2), L("item/totem/use_totem", 0.4, 0.9, 8), roll(8, 0, 0.3, 0.8), tune("trumpet", [(8, 6, 12, 15), (12, 6, 12, 15), (14, 8, 14, 17), (18, 12, 18, 21)], 0.5), L(BLASTS, 0.9, 0.8, 18))
cue("event.end", L("block/beacon/deactivate", 0.5, 1.5), tune("harp2", [(0, 19), (3, 16), (6, 12)], 0.6))

# ---------------------------------------------------------------- Death Swap
cue("swap.swap", L("mob/endermen/portal", 0.9, 0.8), L("mob/endermen/portal2", 0.6, 1.3, 3), L("item/trident/riptide3", 0.8, 1.2), L("portal/trigger", 0.4, 1.6), L("mob/warden/heartbeat_1", 0.7, 1.2, 12))
cue("swap.warn", L("mob/warden/heartbeat_4", 1, 1.2), tune("pling", [(0, 18), (3, 18)], 0.5), L("note/hat", 0.8, 1))
cue("swap.trap", L("mob/evocation_illager/fangs", 1, 0.9), L("random/anvil_land", 0.4, 0.8, 2), L("block/iron_trapdoor/close1", 1, 0.7, 2), tune("trumpet", [(6, 7, 12, 16), (9, 12, 16, 19)], 0.42), crowd(8, 4, 0.35))

# ---------------------------------------------------------------- Market
cue("market.coin", coins(0, 3, 0.8), L(ORB, 0.3, 1.5, 1), tune("cow_bell", [(0, 19)], 0.2))
# The gambling events. The pling comes up to twenty times a second, so it is short, thin and quiet.
cue("gamble.pling", tune("iron_xylophone", [(0, 19)], 0.3), L("note/hat", 0.12, 1.6))
cue("gamble.tick", L("random/wood_click", 0.4, 1.7), L("note/xylobone", 0.16, 1.7))
cue("gamble.insert", L("block/vault/insert", 0.7, 1.3), L("item/armor/equip_chain1 item/armor/equip_chain2", 0.5, 1.5, 1))
cue("gamble.unlock", L("block/iron_trapdoor/open1", 0.6, 1.3), L("block/chest/open", 0.7, 0.9, 2), tune("bell", [(3, 12), (5, 19)], 0.35))
cue("gamble.win", L("block/vault/eject1 block/vault/eject2 block/vault/eject3", 0.8, 1.1), tune("iron_xylophone", [(0, 12), (2, 16), (4, 19), (6, 24)], 0.6), tune("bell", [(6, 12, 19, 24)], 0.45), L("random/levelup", 0.45, 1.25, 5), coins(4, 6, 0.5))
cue("gamble.jackpot", L("item/totem/use_totem", 0.35, 1.1), tune("trumpet", [(0, 7, 12, 16), (3, 7, 12, 16), (6, 12, 16, 19), (10, 16, 19, 24), (12, 16, 19, 24)], 0.32), tune("bell", [(12, 12, 16, 19, 24)], 0.6), L("ui/toast/challenge_complete", 0.5, 1, 4), L(BLASTS, 0.6, 1, 12), L("fireworks/twinkle1", 0.6, 1.1, 18), coins(6, 14, 0.5))
cue("gamble.meh", L("block/vault/eject1 block/vault/eject2", 0.6, 0.9), tune("iron_xylophone", [(0, 12), (3, 11)], 0.45))
cue("gamble.lose", tune("trumpet_oxidized", [(0, 11), (4, 10), (8, 9), (12, 4)], 0.4), L("block/decorated_pot/insert_fail1 block/decorated_pot/insert_fail2", 0.8, 0.7), L("damage/fallbig", 0.4, 0.7, 12))
cue("gamble.launch", L("fireworks/launch1", 1, 0.8), L("mob/ghast/fireball4", 0.5, 0.7), L("note/bd", 0.8, 0.7), tune("pling", [(0, 7), (2, 12), (4, 19)], 0.35))
cue("gamble.climb", tune("pling", [(0, 12)], 0.22), L("note/hat", 0.15, 1.3))
cue("gamble.boom", L("random/explode1 random/explode2", 0.6, 1), L("fireworks/largeblast1", 0.7, 0.8), L("random/glass1 random/glass2", 0.6, 0.8, 1), L("fireworks/twinkle1", 0.5, 0.8, 8), tune("trumpet_oxidized", [(6, 9), (10, 4)], 0.4))
cue("gamble.cash", coins(0, 7, 0.75), L(ORB, 0.4, 1.3, 1), tune("bell", [(0, 16), (2, 19), (4, 24)], 0.55), L("random/levelup", 0.35, 1.4, 3))
cue("gamble.mix", L("block/smithing_table/smithing_table1 block/smithing_table/smithing_table2 block/smithing_table/smithing_table3", 0.4, 1.3), L("item/trident/return1", 0.35, 0.8), tune("pling", [(i * 4, 4 + i * 2) for i in range(9)], 0.25))
# Gene Lab: glass, bubbles and a beacon. The work takes exactly as long as the eyes are shut.
cue("gene.appear", L("mob/evocation_illager/cast1", 0.35, 1.5), L("block/iron_trapdoor/open1", 0.6, 0.8, 2), L("block/iron_trapdoor/close1", 0.6, 0.7, 7), tune("bit", [(4, 7), (6, 12), (8, 14), (10, 19)], 0.22), L("item/bottle/fill1", 0.5, 1.2, 8))
cue("gene.sit", L("item/armor/equip_leather1", 0.9, 0.8), L("tile/piston/in", 0.35, 0.7, 3), L("tile/piston/out", 0.3, 0.6, 14), tune("bit", [(22, 12), (24, 19)], 0.16))
cue("gene.open", L("block/beacon/activate", 0.3, 1.5), tune("bit", [(0, 7), (2, 12), (4, 14), (6, 19), (8, 24)], 0.2), tune("iron_xylophone", [(1, 12), (5, 19), (9, 24)], 0.35))
cue("gene.hover", L("note/bit", 0.12, 1.6), L("random/wood_click", 0.2, 1.9))
cue("gene.pick", L("item/bottle/fill1", 0.6, 1.3), tune("iron_xylophone", [(0, 12), (2, 16), (4, 19)], 0.5), tune("bit", [(0, 12), (2, 19), (4, 24)], 0.2), L("block/beacon/power1", 0.3, 1.6, 2))
cue("gene.work", [L("mob/warden/heartbeat_1", 0.5, 0.9, 16 + i * 19) for i in range(5)], [L("mob/sheep/shear", 0.45, 1.1 + 0.1 * (i % 3), t) for i, t in enumerate((22, 29, 47, 74, 80))],
    [L("item/bottle/fill1 item/bottle/fill2", 0.4, 1 + 0.12 * i, 36 + i * 22) for i in range(3)], L("block/beacon/ambient", 0.35, 1.5, 12), L("block/beacon/ambient", 0.35, 1.7, 60), tune("bit", [(18 + i * 19, 19) for i in range(5)], 0.13), L("random/pop", 0.6, 0.7, 90))
cue("gene.done", L("block/beacon/power1", 0.4, 1.3), tune("iron_xylophone", [(0, 7), (2, 12), (4, 16), (6, 19), (8, 24)], 0.45), L("mob/pufferfish/blow_up1", 0.4, 1.3), L(ORB, 0.3, 1.2, 6))
cue("gene.wake", tune("harp2", [(0, 7), (5, 12), (10, 14), (16, 19)], 0.45), L("block/beacon/deactivate", 0.2, 1.4))
cue("gene.poof", L("mob/evocation_illager/cast1", 0.3, 1.7), L("random/pop", 0.8, 0.8), L("random/fizz", 0.3, 1.3), tune("bell", [(2, 19), (4, 24)], 0.35))

# Nanobots: chains, copper and the joints of the copper golem. Many small things of metal, never one big one.
STEPS = "mob/coppergolem/regular/step1 mob/coppergolem/regular/step3 mob/coppergolem/regular/step5 mob/coppergolem/regular/step7 mob/coppergolem/regular/step9 block/chain/step1 block/chain/step2 block/chain/step4 mob/silverfish/step1 mob/silverfish/step3"
LINKS = "block/chain/break1 block/chain/break2 block/chain/break3 block/chain/break4"
SPIN = "mob/coppergolem/regular/spin1 mob/coppergolem/regular/spin2 mob/coppergolem/regular/spin4 mob/coppergolem/regular/spin6"


def rattle(count, start=0, low=0.15, high=0.4, pitch=1.4, every=1):
    """Lots of little legs, louder and higher towards the end."""
    return [L(STEPS, low + (high - low) * i / max(1, count - 1), pitch + 0.04 * i + 0.11 * (i * 5 % 4), start + i * every) for i in range(count)]


cue("nano.burst", L("block/heavy_core/break2", 0.7, 0.9), L(LINKS, 0.8, 0.8), L("block/copper_statue/break1", 0.6, 1.1, 1), rattle(14, 2, 0.4, 0.1), tune("bit", [(0, 7), (2, 14), (4, 19)], 0.14))
cue("nano.gather", L(SPIN, 0.6, 0.8), rattle(30, 0, 0.1, 0.5, 1.0), L("block/beacon/activate", 0.25, 1.7), tune("bit", [(t, 7 + t // 3) for t in range(6, 34, 4)], 0.13), L("block/smithing_table/smithing_table1", 0.5, 1.4, 22))
cue("nano.end", L("item/trident/return2", 0.6, 0.7), L("block/heavy_core/break1", 0.9, 0.7, 5), L("block/beacon/deactivate", 0.45, 1.5, 3), L("fireworks/blast1", 0.35, 1.5, 6), rattle(10, 7, 0.35, 0.05), tune("bit", [(6, 24), (9, 19), (12, 12)], 0.14))
cue("nano.order", tune("bit", [(0, 12), (2, 19)], 0.2), L(SPIN, 0.4, 1.5), L("block/copper_bulb/toggle", 0.4, 1.7, 1))
cue("nano.assemble", rattle(9, 0, 0.2, 0.55, 1.2), L("block/copper_grate/step2 block/copper_grate/step4", 0.7, 1.1, 4), L("item/armor/equip_chain1 item/armor/equip_chain4", 0.6, 1.2, 7), L("block/smithing_table/smithing_table1 block/smithing_table/smithing_table3", 0.4, 1.4, 11))
cue("nano.strike", L("block/netherite/break1 block/netherite/break3", 0.5, 1.4), L("block/copper/step1 block/copper/step4", 0.5, 0.8), L(LINKS, 0.3, 1.6, 1))
cue("nano.chop", L("item/axe/strip1 item/axe/strip2 item/axe/strip3 item/axe/strip4", 0.9, 0.7), L("block/heavy_core/step1 block/heavy_core/step3", 0.6, 0.9), L(LINKS, 0.3, 1.5, 1))
cue("nano.slash", L("entity/player/attack/sweep2 entity/player/attack/sweep5", 0.5, 1.3), L("block/chain/step3 block/chain/step6", 0.6, 1.4))
cue("nano.grab", L("mob/coppergolem/item_no_drop", 0.6, 1.2), L("item/armor/equip_chain2 item/armor/equip_chain5", 0.4, 1.6, 1))
cue("nano.clank", L("item/shield/block1 item/shield/block4", 0.5, 1.5), L(LINKS, 0.6, 1.2), L("block/copper_statue/hit1 block/copper_statue/hit3", 0.5, 1.3))
cue("nano.alarm", tune("bit", [(0, 14), (2, 8), (4, 14), (6, 8)], 0.2), L(SPIN, 0.6, 1.8), rattle(10, 0, 0.5, 0.3, 1.5))
cue("nano.armor", rattle(22, 0, 0.3, 0.5, 0.9), L("item/armor/equip_chain4", 0.6, 0.9, 4), L("item/armor/equip_iron2", 0.6, 0.9, 11), L("item/armor/equip_netherite2", 0.8, 0.9, 19), L("block/copper_trapdoor/toggle2", 0.6, 1.3, 23), tune("bit", [(23, 12), (24, 19)], 0.16))
cue("nano.armor_off", L("block/copper_trapdoor/toggle1", 0.6, 1.1), L("item/armor/equip_chain5", 0.6, 0.9, 2), rattle(14, 2, 0.45, 0.12, 1.2))
cue("nano.menu", L(SPIN, 0.4, 1.4), L("block/copper_grate/step1", 0.5, 1.5, 1), tune("bit", [(0, 12), (1, 17), (2, 19)], 0.13))
cue("nano.pick", L("block/copper_bulb/toggle", 0.6, 1.5), tune("bit", [(0, 14), (1, 21)], 0.17))
cue("nano.hover", L("block/chain/step2 block/chain/step5", 0.25, 1.9))
# Mog Battle. The cowbell of the winner is the one every video with a chiselled jaw has.
PHONK = [(0, 9), (2, 9), (3, 12), (5, 9), (6, 16), (8, 14), (10, 12), (11, 9), (13, 7), (14, 12)]
cue("mog.asked", L("item/armor/equip_netherite1", 0.6, 1.1), tune("cow_bell", [(0, 9), (2, 12), (4, 16)], 0.6), tune("bd", [(0, 6), (4, 6)], 0.7))
cue("mog.start", L("item/trident/return1", 0.6, 0.8), L(SMASH, 0.7, 0.8, 8), tune("bass", [(8, 4), (14, 4), (17, 7)], 0.8), tune("cow_bell", [(8, 9), (14, 9), (17, 12)], 0.4), tune("bd", [(8, 4), (14, 4)], 0.8))
cue("mog.scan", L("block/beacon/power1", 0.4, 1.7), L("item/spyglass/use", 0.8, 1.2), tune("bit", [(i * 3, 12 + 7 * (i % 2)) for i in range(14)], 0.14), L("block/beacon/power2", 0.35, 1.8, 24))
cue("mog.roll", L("random/wood_click", 0.35, 1.8), L("note/hat", 0.14, 1.5))
cue("mog.score", L("block/iron_trapdoor/close1", 0.4, 1.5), tune("iron_xylophone", [(0, 12), (1, 19)], 0.5), tune("bd", [(0, 6)], 0.7), tune("cow_bell", [(0, 12)], 0.25))
cue("mog.tension", roll(44, 0, 0.08, 0.7), [L("mob/warden/heartbeat_1", 0.9, 1 + 0.06 * i, t) for i, t in enumerate((0, 13, 24, 33, 40))])
cue("mog.win", L(SMASH, 0.8, 0.9), L("item/totem/use_totem", 0.25, 1.1), tune("cow_bell", PHONK + [(at + 16, step) for at, step in PHONK], 0.65), tune("bass", [(0, 9), (3, 9), (6, 9), (10, 7), (16, 9), (19, 9), (22, 9), (26, 7)], 0.8),
    tune("bd", [(0, 4), (4, 4), (8, 4), (12, 4), (16, 4), (20, 4), (24, 4), (28, 4)], 0.9), tune("snare", [(4, 12), (12, 12), (20, 12), (28, 12)], 0.4), crowd(6, 8, 0.3))
cue("mog.lose", L("ambient/weather/thunder1", 0.4, 0.8), tune("trumpet_oxidized", [(12, 11), (16, 10), (20, 9), (24, 4)], 0.42), tune("bass", [(12, 11), (16, 10), (20, 9), (24, 4)], 0.6), L("mob/villager/no1 mob/villager/no2 mob/villager/no3", 0.5, 0.8, 30))
cue("mog.stamp", L(GAVEL, 1, 0.55), L("random/anvil_land", 0.45, 0.6), L("damage/fallbig", 0.8, 0.6), tune("bd", [(0, 1)], 1))
cue("market.jackpot", coins(0, 16, 0.9), tune("bell", [(0, 12), (2, 16), (4, 19), (6, 24)], 0.7), L("random/levelup", 0.6, 1.2, 4), L("block/vault/open_shutter", 0.5, 1.3), crowd(8, 3, 0.35))
cue("market.buy", L("item/bundle/insert_fail", 0.35, 1.4), coins(1, 2, 0.6), tune("bell", [(3, 19)], 0.6), L("block/trial_spawner/eject_item1", 0.8, 1.2, 2), L("mob/villager/yes1 mob/villager/yes3 mob/wandering_trader/yes1", 0.4, 1, 6))
cue("market.bell", [L(TOLL, 1, 1, t) for t in (0, 0, 8, 8, 16, 16)], tune("bell", [(0, 7), (8, 7), (16, 7)], 0.8), L("block/bell/resonate", 1, 1, 2))
cue("market.throw", L("item/trident/throw1", 0.6, 1.3), L("mob/bat/takeoff", 0.35, 0.8), L("fire/ignite", 0.9, 1.2, 2))
cue("market.stick", L("random/anvil_land", 0.2, 1.7), L("item/trident/ground_impact1 item/trident/ground_impact3", 1, 1.2), L("random/fuse", 1, 1.2, 2))
cue("market.blast", L("random/explode1", 1, 0.7), L("random/explode2", 0.8, 0.95, 1), L("ambient/weather/thunder1", 0.6, 1.1, 2), L("mob/warden/attack_impact_2", 0.9, 0.7), L("item/mace/smash_ground_heavy", 0.9, 0.9, 2),
    [L("block/decorated_pot/shatter1 block/decorated_pot/shatter3 block/decorated_pot/shatter4", 0.5, 0.6 + 0.06 * i, 9 + i * 4) for i in range(6)])

# ---------------------------------------------------------------- Force
cue("force.quest", L("item/book/open_flip1", 1, 1.1), L("item/armor/equip_generic4", 0.7, 0.9), tune("iron_xylophone", [(2, 12), (4, 19)], 0.55), tune("trumpet", [(6, 12, 16), (8, 16, 19)], 0.4), tune("bd", [(6, 6)], 0.6))
cue("force.point", L("random/successful_hit", 0.8, 1.2), tune("iron_xylophone", [(0, 12), (2, 16), (4, 19), (6, 24)], 0.6), tune("trumpet", [(6, 12, 16, 19), (9, 16, 19, 24)], 0.42), L("fireworks/blast1", 0.6, 1.2, 9), crowd(10, 5, 0.33))
cue("force.lost", tune("guitar", [(0, 14), (3, 11), (6, 7)], 0.7), L("mob/villager/no1 mob/villager/no3", 0.4, 0.95, 4))
cue("force.skipped", L("random/bow", 0.8, 0.8), tune("bass", [(1, 9), (4, 4)], 0.7), L("item/book/close_put1", 1, 0.9, 3))

# ---------------------------------------------------------------- entrances of the rewards
STAGE = {
    "freeze": [L("event/mob_effects/freezing", 0.45, 1.3), L("random/glass1 random/glass3", 0.5, 1.4, 14), tune("icechime", [(4, 7), (8, 12), (12, 19)], 0.7)],
    "spring": [L("mob/breeze/jump1", 0.8, 1), L("entity/wind_charge/wind_burst3", 0.6, 1.2, 4), tune("banjo", [(4, 7), (6, 12), (8, 16), (10, 24)], 0.5)],
    "lightning": [L("item/trident/thunder1", 0.7, 1.1), L("ambient/weather/thunder3", 0.5, 1.1, 2)],
    "ender": [L("mob/endermen/portal", 0.8, 0.8), L("block/enderchest/open", 0.8, 1, 6), L("portal/trigger", 0.3, 1.4)],
    "wind": [L("entity/wind_charge/wind_burst1", 0.9, 0.9), L("item/trident/riptide1", 0.6, 1, 4)],
    "fire": [L("fire/ignite", 1, 0.9), L("mob/blaze/breathe1", 0.6, 0.9, 2), L("random/fizz", 0.4, 0.9, 12)],
    "water": [L("item/trident/riptide2", 0.7, 0.9), L("liquid/heavy_splash", 0.7, 1.1, 6)],
    "timber": [L("random/break", 0.8, 0.7), L("dig/wood1 dig/wood2 dig/wood3", 0.9, 0.7, 5), L("damage/fallbig", 1, 0.6, 14)],
    "mine": [L("dig/stone1 dig/stone2", 0.9, 0.9), L("dig/stone3 dig/stone4", 0.9, 0.8, 5), L("dig/stone1 dig/stone3", 1, 0.7, 10), L("random/anvil_use", 0.35, 1.1, 14)],
    "pulse": [L("block/beacon/power1 block/beacon/power2", 0.8, 0.9), L("mob/warden/heartbeat_1", 0.8, 1, 6), L("mob/warden/sonic_charge1", 0.3, 1.3, 2)],
    "totem": [L("item/totem/use_totem", 0.6, 1), L("block/respawn_anchor/set_spawn1", 0.7, 1, 6)],
    "life": [L("mob/allay/item_given1 mob/allay/item_given3", 0.7, 1), L("block/beacon/activate", 0.7, 1.4), tune("harp2", [(4, 12), (7, 16), (10, 19), (13, 24)], 0.6)],
    "time": [L("random/wood_click", 0.9, 1, 0), L("random/wood_click", 0.9, 0.8, 5), L("random/wood_click", 0.9, 1, 10), L("random/wood_click", 0.9, 0.8, 15), L("block/respawn_anchor/deplete2", 0.7, 0.8, 4), L(TOLL, 1, 0.8, 16)],
    "build": [L("block/scaffold/place1", 1, 1), L("block/scaffold/place2", 1, 1.1, 4), L("block/scaffold/place3", 1, 1.2, 8), L("block/smithing_table/smithing_table1", 0.8, 1, 12)],
    "orbit": [L("block/respawn_anchor/charge1", 0.6, 1.2), L("block/conduit/activate", 0.5, 1.4, 4)],
}
for name, layers in STAGE.items():
    cue("stage." + name, *layers)

# ---------------------------------------------------------------- Quiz
cue("quiz.theme", roll(10, 0, 0.2, 0.7), tune("trumpet", [(10, 13), (14, 18), (18, 22), (22, 20), (28, 10, 13, 18), (34, 10, 13, 18, 22)], 0.55), tune("bell", [(10, 13), (14, 18), (18, 22), (22, 20), (34, 18, 22)], 0.4),
    tune("bd", [(10, 6), (18, 6), (28, 6), (34, 4)], 0.8), tune("bass", [(10, 6), (18, 3), (28, 1), (34, 6)], 0.8), L(BLASTS, 0.8, 0.9, 34), L("fireworks/twinkle1", 0.6, 1, 42))
cue("quiz.format", L("item/trident/riptide1", 0.35, 1.5), tune("iron_xylophone", [(3, 13), (5, 18), (7, 22), (9, 20)], 0.6), tune("trumpet", [(12, 10, 13, 18)], 0.42), tune("bd", [(3, 6), (12, 5)], 0.7))
cue("quiz.question", tune("bell", [(0, 13), (3, 18)], 0.4), tune("harp2", [(0, 6, 13), (3, 10, 18)], 0.6), L("item/book/open_flip1", 0.6, 1.2))
cue("quiz.lock", L("random/wood_click", 0.8, 0.8), L("block/iron_trapdoor/close1", 0.4, 1.4), tune("bass", [(0, 6)], 0.7))
cue("quiz.right", tune("iron_xylophone", [(0, 13), (2, 18), (4, 22)], 0.7), tune("bell", [(4, 18, 22)], 0.45), L(ORB, 0.35, 1.3, 4))
cue("quiz.wrong", tune("trumpet_oxidized", [(0, 7, 8), (5, 1, 2)], 0.5), tune("didgeridoo", [(0, 6), (5, 1)], 0.6))
cue("quiz.nope", tune("bass", [(0, 6), (3, 2)], 0.8), L("block/decorated_pot/insert_fail1 block/decorated_pot/insert_fail2", 0.7, 0.8))
cue("quiz.pling", tune("bell", [(0, 18)], 0.45), tune("iron_xylophone", [(0, 18)], 0.5), L(GAVEL, 0.2, 1.5))
cue("quiz.step", L("random/wood_click", 0.35, 1.5))
cue("quiz.tick", L("random/wood_click", 0.9, 0.9), L("note/hat", 0.6, 1))
cue("quiz.count", L("random/wood_click", 0.9, 0.7), tune("bd", [(0, 6)], 0.7), tune("harp2", [(0, 6)], 0.6))
cue("quiz.gong", L(TOLL, 1, 0.75), L("block/bell/resonate", 0.4, 0.8, 1), tune("bell", [(0, 1, 6)], 0.5), L(SMASH, 0.35, 0.8))
cue("quiz.buzz", tune("trumpet_weathered", [(0, 5, 6), (2, 5, 6), (4, 5, 6)], 0.6), tune("didgeridoo", [(0, 8)], 0.8), L(GAVEL, 0.7, 0.8), L("random/click", 1, 0.7))
cue("quiz.whoosh", L("item/trident/throw1", 0.4, 0.9), L("entity/wind_charge/wind_burst2", 0.35, 1.3))
cue("quiz.reveal", tune("bd", [(0, 4)], 0.9), L(SMASH, 0.5, 1), tune("trumpet", [(0, 10, 13, 18), (4, 13, 18, 22)], 0.42), tune("bell", [(4, 18, 22)], 0.5), L("block/bell/resonate", 0.25, 1.4, 2))
cue("quiz.name", tune("trumpet", [(0, 13), (2, 18)], 0.36), tune("iron_xylophone", [(0, 13), (2, 18), (4, 22)], 0.5), L("item/trident/throw1", 0.25, 1.2))
cue("quiz.points", coins(0, 9, 0.6), tune("iron_xylophone", [(0, 10), (2, 13), (4, 18)], 0.45))
cue("quiz.joker", L("block/enchantment_table/enchant1", 0.6, 1.2), tune("bell", [(1, 13), (3, 17), (5, 20), (7, 23)], 0.5))
cue("quiz.jackpot", coins(2, 14, 0.8), tune("trumpet", [(0, 10, 13, 18), (3, 10, 13, 18), (6, 13, 18, 22)], 0.45), tune("bell", [(6, 18, 22)], 0.6), L("random/levelup", 0.5, 1.1, 5), L("fireworks/twinkle1", 0.6, 1.1, 12))
cue("quiz.roll", roll(40, 0, 0.12, 0.62), tune("bd", [(40, 4)], 0.9), L(SMASH, 0.6, 1, 40))
cue("quiz.fanfare", L(SMASH, 0.8, 1), tune("trumpet", [(0, 10, 13, 18), (4, 10, 13, 18), (6, 10, 13, 18), (8, 13, 18, 22), (16, 11, 15, 20), (20, 13, 17, 20), (24, 13, 18, 22), (27, 13, 18, 22), (30, 13, 18, 22)], 0.5),
    tune("bd", [(0, 6), (8, 6), (16, 6), (24, 4)], 0.8), tune("bell", [(24, 6, 13, 18, 22)], 0.6), L(BLASTS, 0.9, 1, 24), L(BLASTS, 0.8, 0.85, 34), L("fireworks/twinkle1", 0.8, 1, 32))
cue("quiz.finale", roll(16, 0, 0.2, 0.8), L(TOLL, 1, 0.7, 16), L(SMASH, 0.9, 0.8, 16), tune("trumpet", [(16, 6, 9, 13), (22, 6, 9, 14), (28, 8, 13, 17), (36, 6, 10, 13, 18)], 0.5), tune("bd", [(16, 4), (22, 4), (28, 4), (36, 3)], 0.9), L("block/bell/resonate", 0.5, 0.7, 16))
cue("quiz.gate_open", L("block/iron_door/open1", 0.5, 0.6), L("tile/piston/out", 0.6, 0.6), L("block/end_portal/endportal", 0.3, 0.7, 2), [L("tile/piston/out", 0.35, 0.5 + 0.05 * i, 6 + i * 6) for i in range(6)], L("damage/fallbig", 0.6, 0.5, 44))
cue("quiz.gate_close", [L("tile/piston/in", 0.4, 0.75 - 0.04 * i, i * 6) for i in range(7)], L("block/iron_door/close1", 0.7, 0.55, 44), L(SMASH, 0.5, 0.7, 44))
cue("quiz.lift", L("block/beacon/power1", 0.35, 0.8), [L("tile/piston/out", 0.25, 0.7 + 0.05 * i, i * 4) for i in range(4)], L("block/iron_trapdoor/close1", 0.4, 0.7, 17))
cue("quiz.curtain", L("item/armor/equip_leather1", 1, 0.6), L("item/armor/equip_leather1", 1, 0.8, 3), L("mob/bat/takeoff", 0.3, 0.6, 1))
# ---------------------------------------------------------------- the mole
DRIP = "ambient/cave/cave3"
cue("mole.tablet", L("item/armor/equip_leather1", 0.8, 0.9), L("block/copper/step1 block/copper/step3", 0.8, 0.9, 2), L("item/book/open_flip1", 0.5, 1.1, 4), tune("iron_xylophone", [(8, 10), (10, 17)], 0.3))
cue("mole.press", L("random/click", 0.7, 0.8), L("tile/piston/out", 0.25, 1.4, 1), tune("bass", [(0, 3)], 0.6))
cue("mole.stamp", L("block/decorated_pot/insert1 block/decorated_pot/insert2", 0.8, 0.7), L(GAVEL, 0.6, 0.8, 3), tune("bd", [(3, 6)], 0.8))
cue("mole.step", tune("iron_xylophone", [(0, 10), (2, 15)], 0.5), L(ORB, 0.2, 1.4))
cue("mole.quest", tune("iron_xylophone", [(0, 10), (2, 13), (4, 17), (6, 22)], 0.6), tune("bell", [(6, 10, 17)], 0.45), L(ORB, 0.35, 1.2, 6), L("minecart/base", 0.25, 1.4, 2))
cue("mole.start", tune("bd", [(0, 4), (10, 4), (20, 4)], 0.8), tune("didgeridoo", [(0, 1), (10, 1), (20, 4)], 0.6), tune("harp2", [(0, 1, 8), (10, 4, 11), (20, 8, 13, 16)], 0.5), L(DRIP, 0.35, 0.8))
cue("mole.reveal_crew", L(SMASH, 0.5, 1), tune("trumpet", [(0, 6, 10, 13), (5, 8, 11, 15), (10, 10, 13, 18)], 0.42), tune("bell", [(10, 13, 18, 22)], 0.5), tune("iron_xylophone", [(10, 18), (12, 22)], 0.5))
cue("mole.reveal_mole", L(SMASH, 0.8, 0.6), tune("didgeridoo", [(0, 1), (12, 0)], 0.9), tune("trumpet_oxidized", [(0, 1, 7), (12, 0, 6, 9)], 0.5), tune("harp2", [(4, 13), (7, 12), (10, 7), (13, 6)], 0.5), L("mob/warden/heartbeat_1 mob/warden/heartbeat_2", 1, 0.8, 14), L("mob/warden/heartbeat_3 mob/warden/heartbeat_4", 1, 0.8, 26))
cue("mole.kill", L(SMASH, 0.6, 0.7), tune("didgeridoo", [(0, 0), (8, 0)], 0.8), tune("bass", [(0, 1), (3, 0)], 0.7), L("mob/warden/heartbeat_1", 1, 0.7, 10))
cue("mole.body", L(TOLL, 1, 0.7), L(TOLL, 0.8, 0.7, 14), tune("trumpet_oxidized", [(0, 6, 7), (7, 1, 7)], 0.5), L(SMASH, 0.6, 0.8), tune("bd", [(0, 3), (14, 3)], 0.8))
cue("mole.bell", tune("bell", [(0, 1, 8), (10, 1, 8), (20, 1, 8, 13)], 0.8), tune("harp2", [(0, 1), (10, 1), (20, 1)], 0.7), L(TOLL, 1, 1), L(TOLL, 1, 1, 10), L(TOLL, 1, 1, 20), L("block/bell/resonate", 0.4, 1, 20))
cue("mole.alarm", tune("trumpet_weathered", [(0, 6), (5, 0), (12, 6), (17, 0), (24, 6), (29, 0)], 0.5), tune("bass", [(0, 0), (12, 0), (24, 0)], 0.7), L("block/iron_trapdoor/close1", 0.5, 0.6))
cue("mole.fixed", L("block/iron_trapdoor/open1", 0.6, 1.1), tune("iron_xylophone", [(2, 10), (4, 14), (6, 17)], 0.55), tune("bell", [(6, 17)], 0.35))
cue("mole.ballots", roll(12, 0, 0.12, 0.5), L(TOLL, 0.7, 1.2, 12), tune("harp2", [(12, 6, 13)], 0.6))
cue("mole.fall", L("item/trident/throw1", 0.6, 0.5), L("mob/bat/takeoff", 0.4, 0.5), tune("harp2", [(0, 24), (2, 21), (4, 18), (6, 15), (8, 12), (10, 9), (12, 6), (14, 3)], 0.4), L(SMASH, 0.7, 0.6, 26))
cue("mole.soul", tune("bell", [(0, 13), (3, 20)], 0.4), L("block/enchantment_table/enchant2", 0.4, 1.6), tune("harp2", [(0, 1, 8), (3, 13)], 0.5))
cue("mole.finale", roll(16, 0, 0.2, 0.8), L(TOLL, 1, 0.6, 16), L(SMASH, 0.9, 0.7, 16), tune("trumpet_oxidized", [(16, 1, 7), (24, 2, 8), (32, 4, 10)], 0.5), tune("bd", [(16, 3), (20, 3), (24, 3), (28, 3), (32, 3)], 0.9))
cue("mole.win", L(SMASH, 0.6, 1), tune("trumpet", [(0, 6, 10, 13), (5, 6, 10, 13), (8, 10, 13, 18), (18, 8, 11, 15), (23, 10, 13, 18), (28, 13, 18, 22)], 0.45), tune("bell", [(28, 18, 22)], 0.6), [L(BLASTS, 0.4, 1, 30 + i * 9) for i in range(3)])
cue("mole.lose", L(SMASH, 0.8, 0.6), tune("trumpet_oxidized", [(0, 7, 10), (8, 5, 8), (16, 3, 6), (26, 0, 3, 7)], 0.5), tune("didgeridoo", [(0, 3), (16, 0), (26, 0)], 0.7), L("mob/warden/heartbeat_2", 1, 0.7, 34))
cue("mole.heart", L("mob/warden/heartbeat_1 mob/warden/heartbeat_2 mob/warden/heartbeat_3", 1, 1))

# How many recordings make_crowd.py cuts for every mood, and how loud they are.
CROWD = {"clap": (4, 0.8), "cheer": (4, 1), "stand": (2, 1), "gasp": (5, 0.9), "laugh": (7, 0.95), "aww": (1, 0.9), "count": (1, 0.6), "wave": (2, 0.9)}

# ---------------------------------------------------------------- music: the discs everybody knows, evened out in volume
MUSIC = {
    "music.lobby": [("records/otherside", 1.0), ("records/relic", 0.85), ("records/creator", 0.85)],
    "music.auction": [("records/pigstep", 0.75)],
    "music.ceremony": [("records/lava_chicken", 1.0)],
}


# How much each arrangement as a whole is turned up or down, found with --check. Loud moments stay loud, clicks stay soft.
GAIN = {"ui.hover": 1.8, "ui.click": 1.6, "ui.change": 1.4, "ui.deny": 0.45, "show.reel_tick": 1.3, "show.intro": 0.8, "show.go": 0.85,
        "show.reveal_legendary": 0.62, "show.sold": 0.8, "show.outbid": 0.7, "show.passed": 1.5, "play.claim_other": 0.6, "play.victory": 0.5,
        "play.ability_ready": 1.4, "event.warn": 0.7, "event.start_rules": 0.6, "event.special": 0.75, "swap.warn": 0.7, "market.coin": 1.2,
        "market.buy": 1.5, "market.bell": 1.3, "market.blast": 0.6, "force.skipped": 0.5, "force.lost": 1.3, "stage.totem": 0.55, "stage.orbit": 1.4,
        "quiz.theme": 0.62, "quiz.nope": 0.7, "quiz.buzz": 0.8, "quiz.finale": 0.6, "quiz.fanfare": 0.72, "quiz.reveal": 0.8, "quiz.pling": 1.5, "quiz.joker": 1.7, "quiz.lift": 1.4, "quiz.question": 1.3,
        "mole.tablet": 1.5, "mole.finale": 0.6, "mole.reveal_mole": 0.8, "mole.kill": 0.75, "mole.stamp": 0.8, "mole.lose": 0.8, "mole.soul": 1.5, "mole.step": 1.2, "mole.start": 0.8}
GAIN |= {name: 0.8 for name in CUES if name.startswith("event.start") and name not in GAIN}
for name, gain in GAIN.items():
    for part in CUES[name]:
        part["volume"] = round(min(1, part["volume"] * gain), 3)


def write():
    path = OUT / "sounds.json"
    old = json.loads(path.read_text()) if path.exists() else {}
    # Voices belong to the tutorials, the heroes to hero_sounds.py, the machines to gear_sounds.py, duo_sounds.py has those of two friends. All are kept as they are.
    events = {k: v for k, v in old.items() if k.startswith(("voice.", "hero.", "gear.", "doener.", "boeller.", "duo.", "exo.", "gun.", "car.", "racer.", "sick."))}
    lang = json.loads((OUT / "lang/en_us.json").read_text())
    cues, layers = {}, {}
    for name, parts in CUES.items():
        event = {}
        subtitle = "subtitles.lockout." + name
        if subtitle in lang:
            event["subtitle"] = subtitle
        event["sounds"] = ["minecraft:" + f for f in parts[0]["files"]]
        events[name] = event
        cues[name] = []
        for part in parts:
            key = "layer." + "_".join(part["files"][0].split("/")[-2:]) + ("" if len(part["files"]) == 1 else "_or_" + "_".join(f.split("/")[-1] for f in part["files"][1:3]))
            sounds = ["minecraft:" + f for f in part["files"]]
            if layers.setdefault(key, sounds) != sounds:
                raise SystemExit(f"two layers called {key}")
            cues[name].append(["lockout:" + key, part["at"], part["volume"], part["pitch"]])
    for key, sounds in sorted(layers.items()):
        events[key] = {"sounds": sounds}
    for name, tracks in MUSIC.items():
        events[name] = {"sounds": [{"name": "minecraft:" + f, "stream": True, "volume": v} for f, v in tracks]}
    band = {}
    for name, track in quiz_band.TRACKS.items():
        band[name] = {"length": track.length, "notes": []}
        for file, at, volume, pitch in sorted(track.notes, key=lambda x: x[1]):
            key = "layer." + "_".join(file.split("/")[-2:])
            events.setdefault(key, {"sounds": ["minecraft:" + file]})
            band[name]["notes"].append(["lockout:" + key, at, round(volume, 3), round(min(2, max(0.5, pitch)), 4)])
    (OUT / "band.json").write_text("{\n" + ",\n".join(f"\t{json.dumps(k)}: {json.dumps(v)}" for k, v in band.items()) + "\n}\n")
    for mood, (count, volume) in CROWD.items():
        # The same people sound like others when they are a little bigger or smaller.
        events["quiz.crowd." + mood] = {"sounds": [{"name": f"lockout:quiz/crowd_{mood}_{i}", "volume": volume, "pitch": p} for i in range(count) for p in (0.94, 1.0, 1.06)]}
    # Five pieces of the song Ben has chosen for the game with the chairs.
    for i in range(1, 6):
        events[f"event.jerusalem_{i}"] = {"sounds": [{"name": f"lockout:event/jerusalem_{i}", "stream": True}]}
    # The wind around somebody who sits on an arrow.
    events["gear.wind"] = {"sounds": ["minecraft:item/elytra/elytra_loop"]}
    # Rotors: a small, angry bee.
    events["gear.drone"] = {"sounds": [{"name": "minecraft:entity.bee.loop_aggressive", "type": "event"}]}
    # Nanobots: their feet, and a drill that is made of them.
    events["gear.nano_step"] = {"sounds": [{"name": "minecraft:" + f, "volume": v, "pitch": p} for f, v, p in [(x, 0.6 if "silverfish" in x else 1.0, q) for x in STEPS.split() for q in (1.3, 1.7)]]}
    events["gear.nano_drill"] = {"sounds": ["minecraft:minecart/base"]}
    # Chosen by Ben for everybody who falls to pieces in the world of bricks.
    events["event.brick_death"] = {"sounds": ["lockout:event/brick_death"]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    (OUT / "cues.json").write_text("{\n" + ",\n".join(f"\t{json.dumps(k)}: {json.dumps(v)}" for k, v in cues.items()) + "\n}\n")
    print(len(CUES), "cues from", len({f for c in CUES.values() for p in c for f in p["files"]}), "recordings")


def check(assets):
    import subprocess
    import numpy as np
    rate = 44100
    index = json.loads(max(pathlib.Path(assets, "indexes").glob("*.json"), key=lambda p: p.stat().st_mtime).read_text())["objects"]
    cache = {}

    def load(name):
        if name not in cache:
            h = index["minecraft/sounds/" + name + ".ogg"]["hash"]
            raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(pathlib.Path(assets, "objects", h[:2], h)), "-ac", "1", "-ar", str(rate), "-f", "f32le", "-"], capture_output=True, check=True).stdout
            cache[name] = np.frombuffer(raw, np.float32)
        return cache[name]

    band = {"band." + name: [dict(files=[f], volume=v, pitch=min(2, max(0.5, p)), at=at) for f, at, v, p in track.notes if at < 320] for name, track in quiz_band.TRACKS.items()}
    for name, parts in (CUES | band).items():
        mix = np.zeros(rate * 16)
        for part in parts:
            key = part["files"][0], part["pitch"]
            if key not in cache:
                wave = load(key[0])
                cache[key] = np.interp(np.arange(0, len(wave) - 1, key[1]), np.arange(len(wave)), wave)
            wave = cache[key]
            start = part["at"] * rate // 20
            end = min(len(mix), start + len(wave))
            mix[start:end] += wave[:end - start] * part["volume"]
        window = rate * 2 // 5
        total = np.concatenate([[0], np.cumsum(mix ** 2)])
        power = ((total[window:] - total[:-window]) / window)[::441]
        loud = 10 * np.log10(power.max() + 1e-12)
        length = np.nonzero(np.abs(mix) > 0.01)[0]
        print(f"{name:26} loudest {loud:6.1f} dB  peak {np.abs(mix).max():5.2f}  {length[-1] / rate if len(length) else 0:5.1f} s  {len(parts):3} layers")


if __name__ == "__main__":
    write()
    if len(sys.argv) > 2 and sys.argv[1] == "--check":
        check(sys.argv[2])
