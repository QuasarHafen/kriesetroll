# KrieseTroll

Serverseitige Troll-Mod für Kriese SMP (Fabric, Minecraft 26.3). Die Spieler brauchen nichts zu installieren.
Alle Befehle brauchen OP-Level 2. Rückmeldung bekommt nur der Admin, das Opfer merkt nur den Troll.

## Befehle

| Befehl | Was passiert | Sicherheit |
|---|---|---|
| `/troll <spieler> zurueck` | 1 Block nach hinten teleportiert, Blickrichtung bleibt | nicht in Wände, Wasser/Lava oder über Kanten |
| `/troll <spieler> jockey` | Baby-Zombie auf Huhn taucht für 1,5 s direkt vor dem Gesicht auf, mit Sound | ohne KI, unverwundbar, verschwindet ohne Drops |
| `/troll <spieler> tausch` | zwei zufällige, unterschiedliche Items im Inventar tauschen die Plätze | – |
| `/troll <spieler> helm` | Helm wird ausgezogen und ins Inventar gelegt | bei vollem Inventar passiert nichts (kein Drop) |
| `/troll <spieler> drop` | zufälliges Item (ganzer Stapel) wird gedroppt | nur auf dem Boden, im Stillstehen, nicht nach oben schauend, mit Block vor dem Kopf, keine Flüssigkeit in der Nähe |
| `/troll <spieler> effekt [name]` | Troll-Effekt ohne Partikel und ohne Icon | nur Effekte ohne Schaden |
| `/troll <spieler> creeper` | Creeper-Zischen direkt hinter ihm | nur Sound, nur er hört es |
| `/troll <spieler> enderman` | Enderman-Starren, dann Teleport-Geräusch | nur Sound, nur er hört es |
| `/troll <spieler> hoehle` | gruseliges Höhlengeräusch | nur Sound, nur er hört es |
| `/troll <spieler> tnt` | gezündetes TNT taucht vor ihm auf | verschwindet nach 2,5 s, Zündschnur 10 s → explodiert nie |
| `/troll <spieler> blitz` | Blitz schlägt hinter ihm ein | nur Optik: kein Schaden, kein Feuer |
| `/troll <spieler> dreh` | dreht ihn um 180° | Position und Schwung bleiben |
| `/troll <spieler> hops` | kleiner unfreiwilliger Hopser | nur am Boden, Platz nach oben, kein Fallschaden |
| `/troll <spieler> wackeln` | Kamera wackelt kurz | Position bleibt |
| `/troll <spieler> fakeop` | falsche Meldung „Made … a server operator“ | nur Chat-Text, keine Rechte |
| `/troll <spieler> hotbar` | Hotbar wird gemischt | nichts geht verloren |
| `/troll <spieler> zufall` | irgendein Troll, der gerade möglich ist | – |

`<spieler>` kann auch ein Selektor sein, z. B. `/troll @a zufall`.

Effekte: `uebelkeit`, `langsamkeit`, `abbaulahmung`, `blindheit`, `dunkelheit`, `leuchten`, `hunger`, `schwaeche`
(Dauer und Stufe in `Trolls.java` oben).

## Bauen

In VS Code über die Gradle-Seitenleiste `build` ausführen, oder `gradle build` (JDK 25).
Die Jar liegt danach in `build/libs/` und kommt in den `mods`-Ordner des Servers.
