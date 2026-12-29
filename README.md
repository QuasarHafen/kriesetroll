# KrieseTroll

Serverseitige Troll-Mod für Kriese SMP (Fabric, Minecraft 26.3). Die Spieler brauchen nichts zu installieren.
`/troll` braucht OP-Level 2, `/abuse` Rang `owner` (alle anderen nur während einer Admin-Abuse-Runde). Beim Trollen gilt: Rückmeldung bekommt nur der Admin, das Opfer merkt nur den Troll.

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

## Admin-Abuse (`/abuse`)

Immer verfügbar für die LuckPerms-Gruppe `owner` und die Konsole. Ohne LuckPerms: OP-Level 4.

**Runde für alle:** Mit `/abuse start [minuten]` (1–60, Standard 10) öffnet der Owner eine Runde. Bis sie abläuft
oder er `/abuse ende` eingibt, können alle Spieler `/abuse` benutzen. Am Ende wird alles gestoppt.
Mitspieler haben 10 s Pause zwischen zwei Aktionen, Events dauern bei ihnen höchstens 60 s, und
`start`, `ende` und `stop` bleiben beim Owner. Nach einem Neustart ist die Runde immer zu.

`[sekunden]` ist optional (5–600, Standard 45). Mehrere Events können gleichzeitig laufen.

| Befehl | Was passiert |
|---|---|
| `/abuse meteore [sekunden]` | Meteoriten schlagen ein und schubsen Spieler weg |
| `/abuse tntregen [sekunden]` | TNT fällt vom Himmel und „explodiert“ |
| `/abuse gewitter [sekunden]` | Blitze überall |
| `/abuse huehner [sekunden]` | Hühner regnen vom Himmel |
| `/abuse horde [sekunden]` | kleine, schnelle Wüstenzombies schubsen alle herum |
| `/abuse disco [sekunden]` | Musik, bunte Partikel, alle leuchten |
| `/abuse mond [sekunden]` | kaum Schwerkraft |
| `/abuse riesen [sekunden]` / `zwerge` | alle Spieler 2,5-fach bzw. 0,4-fach so groß |
| `/abuse chaos [sekunden]` | drei zufällige Events auf einmal |
| `/abuse boss zombie\|spinne\|huhn [spieler]` | Riesen-Boss mit Bossleiste, 150 Leben pro Spieler (max. 1000), höchstens 4 Minuten |
| `/abuse kraft blitz\|werfen\|greifen\|aus` | Rechtsklick mit Stock oder Lohenrute: Blitz, Spieler hochwerfen, Spieler greifen und tragen (Schleichen + Klick wirft) |
| `/abuse schleudern <spieler>` | hochschleudern, landet sanft |
| `/abuse stop` | beendet alle Events sofort, eine Runde bleibt offen (nur Owner) |
| `/abuse start [minuten]` / `ende` | Runde für alle öffnen / schließen (nur Owner) |

### Was dabei geschützt ist

- **Blöcke:** Meteoriten und TNT sind reine Optik. Felder und Schildkröteneier werden nicht zertrampelt, Blitze ändern weder Kupfer noch Blitzableiter.
- **Spieler:** während eines Events und 10 s danach (in der Luft bis zur Landung) kein Schaden, auch kein PvP. Wer in Lava, im Void oder in einer Wand landet, kommt an seinen letzten sicheren Platz zurück.
- **Items:** Waffen und Rüstung verlieren in der Zeit keine Haltbarkeit.
- **Tiere und Dorfbewohner:** Event-Mobs können ihnen nicht schaden und sie nicht wegschieben.
- **Welt:** Event-Mobs droppen nichts, gehen nicht durch Portale und werden nie gespeichert, auch nicht bei einem Absturz.

Normales Abbauen und Bauen geht während eines Events weiter. Mobs und Spieler können weiterhin Druckplatten auslösen.

## Bauen

In VS Code über die Gradle-Seitenleiste `build` ausführen, oder `gradle build` (JDK 25).
Die Jar liegt danach in `build/libs/` und kommt in den `mods`-Ordner des Servers.
