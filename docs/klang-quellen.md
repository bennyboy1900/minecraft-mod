# Woher die Klänge kommen

Fast alles, was man hört, sind Aufnahmen, die Minecraft selbst mitbringt. Sie werden nur beim Namen aufgerufen
(`tools/sounds.py`), im Repo liegt keine davon.

Der Trailer-Sprecher ist eine künstliche Stimme (Qwen3-TTS, Apache 2.0, `tools/make_voice.py`). Kein echter
Mensch wurde nachgemacht.

Die Klänge der Superhelden sind ebenfalls Aufnahmen aus dem Spiel, jeweils mehrere übereinander (`hero.` in `tools/sounds.py`,
gespielt von `HeroSounds`). Nur der Anzug und die Strahlen von Iron Man leihen sich etwas aus `sounds/exo/` und `sounds/prism/`.
Nichts davon stammt aus den Filmen.

Zwei npm-Pakete liefern freie Aufnahmen für mehrere andere Events („die zwei npm-Pakete der Superhelden“, weil sie dort zuerst
benutzt wurden): `game-sound-effects` 0.2.6 (Kenney, OpenGameArt und Freesound, davon nur CC0) und `@fastmotion/sfx` 0.7.0 (SFX Kit
von Wyzowl). Den Mischer dafür enthält `tools/hero_sounds.py`.

Aus diesen beiden Paketen mischt `tools/party_sounds.py` die Klänge von Dönerstand und Böllern (`sounds/doener/`,
`sounds/boeller/`). Das Pfeifen des Screamers, das Pfeifen im Ohr und den Döner-Furz rechnet das Skript selbst.

Das Auto des Böllerhändlers (`sounds/car/`) macht `tools/car_sounds.py`: Den Motor rechnet das Skript selbst, der Rest kommt aus
denselben Paketen.

Die Klänge von E-Scooter, Feuerlöscher und Presslufthammer (`sounds/gear/`) rechnet `tools/gear_sounds.py` selbst aus, es sind keine
Aufnahmen.

Die Klänge vom Exoskeleton (`sounds/exo/`) mischt `tools/exo_sounds.py` aus den zwei npm-Paketen der Superhelden (Schlösser, Riegel, Schieber).

Die Klänge von „High Five“ und „Selber essen verboten“ (`sounds/duo/`) mischt `tools/duo_sounds.py` aus den zwei npm-Paketen der Superhelden.

Die Klänge vom „Goofy Pack“ (`sounds/goofy/`) macht `tools/goofy_sounds.py`. Alles darin sind bekannte Memes
(Metal Pipe, Vine Boom, Bruh, Tim Gioh und so weiter), nichts ist selbst gemacht. Es sind Clips von
[myinstants.com](https://www.myinstants.com), die Namen stehen im Skript. Anders als alle anderen Aufnahmen hier haben sie **keine
freie Lizenz**, die Rechte liegen bei den jeweiligen Urhebern.

Nitro und Startknall von Überschall (`sounds/racer/`) kommen aus den npm-Paketen der Superhelden, das Abblasventil ist gerechnet.

Husten, Niesen und alles andere aus dem Event Krankheiten kommt ebenfalls aus FSD50K, alles CC0. Geschnitten wird es von
`tools/sick_sounds.py`. Zähneklappern und Herzschlag sind gerechnet.

| Nummer | Name | Von |
|---|---|---|
| 154434 | Cough 1.wav | ecfike |
| 142603 | cough2.mp3 | loisgwenllian |
| 319363 | facet kaszle - guy coughs 01.wav | monosfera |
| 426271 | cough_female.m4a | Clurky |
| 198374 | sneeze 2 | organicmanpl |
| 142605 | sneeze3.mp3 | loisgwenllian |
| 54505 | sneeze.wav | sagetyrtle |
| 157835 | (eval) Guy retching water and gasping for air.wav | Tonsofpaperbrokenpen |
| 370710 | Vomiting on the ground - Remixed | Podsburgh |
| 190580 | gurgle.wav | conradts |
| 423959 | Bubbling | Infernus2 |
| 218894 | human grunts 2 | Halgrimm |
| 240139 | Yawn (Male) | Fortyseven203 |
| 238399 | Yawn.wav | amorralteixe |
| 202105 | Yawn.wav | spookymodem |
| 188708 | Flying Mosquito.wav | Zywx |
| 409608 | Pincel en lienzo | Pipe98x |
| 395423 | Bone break/crack 4 | ihitokage |
| 249811 | Crunching Bones.wav | spookymodem |
| 238495 | 5_Heavy_Breath.wav | mariiao2 |
| 339182 | werderchile_tired-breath.wav | WerderChile |
| 377337 | Zombie Breathing Groan | xSylviaMoonx |
| 261336 | Slowmo Voice Growl.wav | Stereo Surgeon |
| 432996 | Male Snore 2.wav | mattyharm |
| 108525 | Super Slow Snore.wav | bsmacbride |
| 344407, 344417, 344415 | Male Gasp 1, 2 und 4.wav | jawbutch |
| 324518, 324523 | Fart 1.wav, Fart 5.wav | Adam_N |
| 435242, 435255 | Farts_04.wav, Farts_29.wav | penetrermind |
| 346679, 346681 | Sniffles_03.wav, Sniffles_07.wav | Adam_N |
| 272031 | Male Sniff | aldenroth2 |
| 50924 | Vocal Man Hit 'Ohhh'.aif | RutgerMuller |
| 166124 | Groan_male.wav | Adam_N |
| 103048 | Flies_Fighting.wav | Department64 |

Die Klänge der Orbital Railgun (`sounds/rail/`) und vom Prisma (`sounds/prism/`) mischt `tools/cyber_sounds.py` aus echten Aufnahmen.
Alle sind CC0-Clips aus [FSD50K](https://huggingface.co/datasets/Fhrozen/FSD50k), dazu kommen ein paar Klänge aus denselben beiden
CC0-Paketen wie bei den Superhelden:

| Aufnahme | Titel | Von |
|---|---|---|
| 162260 | Railgun - Extremely LOUD Cannon | qubodup |
| 155790 | shipboard_railgun.mp3 | roper1911 |
| 182050 | Sonic Boom | qubodup |
| 186907 | Lightning_direct_hit-Rowy101.wav | Rowy101 |
| 251759 | BOOMING PUNCHY EXPLOSION - close, big SCHOEPS MK41.wav | misosound |
| 366086 | Huge Explosion Part 3 - Long Crash | benjaminharveydesign |
| 366088 | Huge Explosion Part 2 - Impact | benjaminharveydesign |
| 366090 | Tectonic Plates Collide | benjaminharveydesign |
| 367622 | Explosion with Debris.wav | FxKid2 |
| 110818 | HUGE Explosion.mp3 | TristanLuigi |
| 237974 | Large Rocket Engine | Zovex |
| 189446 | Jet Plane Flyby.flac | qubodup |
| 162417 | Jet Plane Wind Noise Loop of a KC-135 Stratotanker 1.flac | qubodup |
| 121942 | implosion_near.WAV | Klerrp |
| 121941 | implosion_far.WAV | Klerrp |
| 341609 | Electricity 1 | PureAudioNinja |
| 341612 | Electricity 4 | PureAudioNinja |
| 396240 | Welding_Electric Sparks.wav | weaveofkev |
| 262510 | Gym Lights Powering Up | OBXJohn |
| 328359 | Machine2.wav | lupalenzuela |
| 350602 | Ship_Hit_Shields.wav | Lambich |
| 413220 | Energy explosion 1 | ihitokage |
| 256222 | Wine Glass Sustained Note Bb3 | spectral9 |
| 396536 | Glass Bowed 04.wav | SinewaveLab |
| 411481 | singing bowl - single strike 4 | s-light |
| 349905 | Slow Motion Glass Shatter | benjaminharveydesign |
| 71274 | Dull Decompression Punch Impact Explodes 96kHz | qubodup |

Die Schrotflinte (`gun/blast`, `open`, `casing`, `shell`, `close`) schneidet `tools/shotgun_sounds.py` aus Aufnahmen echter Flinten von
[freesound.org](https://freesound.org), alle CC0: 382219 und 473846 (MATRIXXX_), 486055 (craigsmith), 436070 (rammbostein), 522296 (FilmmakersManual)
und fürs Nachladen 145209 „shotgun sounds“ (lensflare8642, aus [FSD50K](https://huggingface.co/datasets/Fhrozen/FSD50k)). Alles andere in `sounds/gun/` rechnet `tools/gun_sounds.py` selbst.

London, UK (`london/`) schneidet `tools/london_sounds.py` aus echten Aufnahmen von [freesound.org](https://freesound.org), alle CC0 und aus
[FSD50K](https://huggingface.co/datasets/Fhrozen/FSD50k): 427592 „9mm pistol shot“ (michorvath), 392229 „Single Pistol Gunshot 3.3“ (morganpurkis),
344403 „Knife Swish 1“ (jawbutch), 269483 „Chop Hard and Withdraw“ (editor_adp), 387957 „Metal sound 9 (knife unsheathed)“ (giddster)
und 159750 „MISC_Police_Siren_Start_Away_001“ (conleec).
