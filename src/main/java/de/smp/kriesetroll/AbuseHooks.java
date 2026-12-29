package de.smp.kriesetroll;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Kleine Abfragen fuer die Mixins (muessen public sein, weil die Mixins in einem anderen Paket liegen). */
public final class AbuseHooks {

    private AbuseHooks() {}

    /** Von dieser Mod gespawnt? */
    public static boolean isOurs(Entity e) {
        return e != null && e.entityTags().contains(KrieseTroll.TAG);
    }

    /** Spieler, der gerade unter Event-Schutz steht? */
    public static boolean isProtected(Entity e) {
        return e instanceof Player && Schutz.isProtected(e.getUUID());
    }

    /** Darf dieses Entity gerade nichts in der Welt kaputt machen? */
    public static boolean isHarmless(Entity e) {
        return isOurs(e) || isProtected(e);
    }
}
