# Woher die Klänge kommen

Fast alles, was man hört, sind Aufnahmen, die Minecraft selbst mitbringt. Sie werden nur beim Namen aufgerufen
(`tools/sounds.py`), im Repo liegt keine davon.

Das Publikum im Quiz sind echte Leute: Aufnahmen aus dem Datensatz [FSD50K](https://huggingface.co/datasets/Fhrozen/FSD50k),
alle mit der Lizenz [CC0](https://creativecommons.org/publicdomain/zero/1.0/). Geschnitten und angeglichen werden sie von
`tools/quiz/make_crowd.py`.

| Aufnahme | Titel | Von |
|---|---|---|
| 277021 | Applause 2.WAV | Sandermotions |
| 277022 | Applause 1.WAV | Sandermotions |
| 381355 | Applause 1.mp3 | FunWithSound |
| 333386 | Applause 2.wav | jayfrosting |
| 354036 | Applause 1.wav | nc3studios08 |
| 346684 | Crowd applause.wav | Adam_N |
| 182571 | Short Crowd Cheer.flac | qubodup |
| 139972 | Crowd.Yay.Applause.25ppl.Short.wav | jessepash |
| 354037 | Applause 2.wav | nc3studios08 |
| 381358 | Applause 4.mp3 | FunWithSound |
| 333397 | Gasp 5 with shock.wav | jayfrosting |
| 333412 | Gasp 1 with surprise.wav | jayfrosting |
| 333396 | Gasp 4.wav | jayfrosting |
| 324890 | Crowd Oooh.wav | Adam_N |
| 262978 | Audience_Laughing48.wav | Alcappuccino |
| 262979 | Audience_Laughing41.wav | Alcappuccino |
| 262980 | Audience_Laughing23.wav | Alcappuccino |
| 262981 | Audience_Laughing22.wav | Alcappuccino |
| 262982 | Audience_Laughing51.wav | Alcappuccino |
| 262983 | Audience_laughing50.wav | Alcappuccino |
| 262976 | Audience_Laughing_Applause03.wav | Alcappuccino |
| 124996 | aww.wav | phmiller42 |
| 424793 | crowd clap rhythmic.wav | johnnyguitar01 |
| 333404 | Cheer 2.wav | jayfrosting |
| 333405 | Cheer 1 short.wav | jayfrosting |

Rainer Zufall und der Trailer-Sprecher sind künstliche Stimmen (Qwen3-TTS, Apache 2.0, `tools/make_voice.py`). Kein echter
Mensch wurde nachgemacht.

Die Klänge der Superhelden (`sounds/hero/`) mischt `tools/hero_sounds.py` aus zwei npm-Paketen: `game-sound-effects` 0.2.6
(Kenney, OpenGameArt und Freesound, davon nur CC0) und `@fastmotion/sfx` 0.7.0 (SFX Kit von Wyzowl). Nichts davon stammt aus
den Filmen.

Aus denselben beiden Paketen mischt `tools/party_sounds.py` die Klänge von Dönerstand und Böllern (`sounds/doener/`,
`sounds/boeller/`). Das Pfeifen des Screamers, das Pfeifen im Ohr und den Döner-Furz rechnet das Skript selbst.

Das Auto des Böllerhändlers (`sounds/car/`) macht `tools/car_sounds.py`: Den Motor rechnet das Skript selbst, der Rest kommt aus
denselben Paketen.

Die Klänge von E-Scooter, Feuerlöscher und Presslufthammer (`sounds/gear/`) rechnet `tools/gear_sounds.py` selbst aus, es sind keine
Aufnahmen.

Die Klänge vom Exoskeleton (`sounds/exo/`) rechnet `tools/exo_sounds.py` auf dieselbe Weise aus.

Die Klänge von „High Five“ und „Selber essen verboten“ (`sounds/duo/`) mischt `tools/duo_sounds.py` aus den zwei npm-Paketen der Superhelden.

Die Klänge vom „Goofy Pack“ (`sounds/goofy/`) macht `tools/goofy_sounds.py`. Die Memes (Metal Pipe, Vine Boom, Bruh, Tim Gioh und so
weiter) sind Clips von [myinstants.com](https://www.myinstants.com), die Namen stehen im Skript. Anders als alle anderen Aufnahmen hier
haben sie **keine freie Lizenz**, die Rechte liegen bei den jeweiligen Urhebern. Furz-Zündschnur, Quietscheschuhe und Pfeifen rechnet das
Skript selbst, der Rest kommt aus denselben beiden Paketen.

Die Sportwagen (`sounds/racer/`) macht `tools/racer_sounds.py` aus echten Motoraufnahmen. Alle sind CC0-Clips aus
[FSD50K](https://huggingface.co/datasets/Fhrozen/FSD50k). Das Skript folgt der Tonhöhe beim Beschleunigen, biegt sie gerade und legt
einen gerechneten Motor mit der richtigen Zylinderzahl darunter. Nicht jede Aufnahme stammt vom selben Modell: Der Porsche ist ein
Porsche, der Zwölfzylinder kommt zum Teil von einem Aston Martin, der Achtzylinder von Ferrari und Audi. Turbo, Abblasventil und
Fahrtwind rechnet das Skript, Reifen, Nitro und Fehlzündungen kommen aus den npm-Paketen der Superhelden.

| Nummer | Name | Von |
|---|---|---|
| 90404 | Porsche.MP3 | mmplisskin |
| 320096 | Auston Martin Rapide Start Engine, Engine Revs & Stut Off.wav | Paul368 |
| 339703 | Audi V8 Acceleration Sound | FFKoenigsegg20012017 |
| 113188 | Ferarri 360 Exhaust.aif | victormalloy |
| 152660 | Car Acceleration Drive By.wav | alexftw123 |
| 406386 | motorcycle or throaty car auto real heavy revving echo pushing up hill Gaza 2016.wav | kyles |
| 339137 | V8 Supercar Acceleration | FFKoenigsegg20012017 |
| 113215 | Porsche fire ignition.aif | victormalloy |
| 433584 | Car Starting and Accelerating | jacklmurr27 |
| 182785 | AUTO_50sCorvette_StartUpRev_01.wav | wellalbee1 |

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
