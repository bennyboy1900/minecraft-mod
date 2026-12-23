# Zusammen spielen

**Alle** brauchen dieselbe Version von Minecraft, Fabric API und dieser Mod.

## Über Essential

Diese Mod greift nicht auf Essential zu. Essential stellt nur die Verbindung her, für die Mod sieht das aus wie jede geöffnete Welt.

1. Essential installieren: <https://essential.gg>.
2. Der Host erstellt die Rambazamba-Welt und lädt im Pausenmenü über Essential ein.
3. Die anderen treten über die Einladung bei und landen in der Lobby.

> **Nicht getestet:** Das Zusammenspiel mit Essential wurde nicht ausprobiert. Beim Bau der Mod war Essential 1.5.3 nur für Minecraft 26.4 gelistet, nicht für 26.4.1. Startet Essential unter 26.4.1 nicht, warte auf ein Update oder nimm einen der Wege unten.

## Über LAN

Pausenmenü, „Im LAN öffnen“. Alle im selben Netzwerk sehen die Welt in ihrer Serverliste.

## Eigener Server

Dieser Weg ist mit zwei Spielern getestet.

1. Fabric-Server für 26.4.1 einrichten: <https://fabricmc.net/use/server/>
2. Fabric API und `rambazamba-….jar` in den Ordner `mods` des Servers legen.
3. In `server.properties` vor dem ersten Start eintragen:

   ```properties
   level-type=lockout\:lockout
   ```
4. Server starten. Wer als Operator beitritt, ist Host. Sonst ist es die erste Person auf dem Server.

## Wenn jemand rausfliegt

Einfach wieder beitreten. Team, Inventar und Fortschritt bleiben erhalten. Wie lange eine Runde wartet, bis ein Team als ausgeschieden gilt, stellt ihr mit „Rückkehrzeit“ ein.
