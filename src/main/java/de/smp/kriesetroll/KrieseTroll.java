package de.smp.kriesetroll;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * KrieseTroll – serverseitige Troll-Mod fuer Kriese SMP.
 * Befehle siehe {@link TrollCommands}, die einzelnen Trolls siehe {@link Trolls}.
 * Admin-Abuse-Events siehe {@link AbuseCommands}, der Schutz dabei {@link Schutz}.
 */
public class KrieseTroll implements ModInitializer {

    static final Logger LOG = LoggerFactory.getLogger("KrieseTroll");
    static final String PREFIX = "§8[§dTroll§8] §r";
    /** Markierung fuer alle Entities, die die Mod spawnt (zum Aufraeumen). */
    static final String TAG = "kriesetroll";

    /** Position jedes Spielers am Ende des letzten Ticks – fuer "steht still?". */
    private static final Map<UUID, Vec3> lastPos = new HashMap<>();
    /** Entities, die nach Ablauf wieder verschwinden (Jumpscare). */
    private static final List<Temp> temporary = new ArrayList<>();
    private static long ticks;

    private record Temp(Entity entity, long removeAt) {}

    /** Verzoegerte Troll-Schritte (z. B. Kamera wackeln). */
    private record Later(ServerPlayer player, long at, Runnable action) {}
    private static final List<Later> later = new ArrayList<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> {
            TrollCommands.register(dispatcher);
            AbuseCommands.register(dispatcher);
        });
        Schutz.register();
        AbuseKraft.register();
        ServerTickEvents.END_SERVER_TICK.register(KrieseTroll::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            lastPos.remove(handler.getPlayer().getUUID());
            AbuseKraft.forget(handler.getPlayer().getUUID());
        });
        // Beim Stoppen nichts in der Welt zuruecklassen
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            AbuseRunde.reset();
            AbuseEvents.stopAll(server);
            AbuseBoss.stop();
            AbuseKraft.clear();
            Schutz.clear();
            clearTemporary();
        });
    }

    private static void tick(MinecraftServer server) {
        ticks++;
        AbuseRunde.tick(server);
        AbuseEvents.tick(server);
        AbuseBoss.tick(server);
        AbuseKraft.tick(server);
        Schutz.tick(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            lastPos.put(p.getUUID(), p.position());
        }
        if (!later.isEmpty()) {
            List<Later> due = new ArrayList<>();
            later.removeIf(l -> {
                if (l.player().isRemoved()) return true;      // ausgeloggt -> verwerfen
                if (ticks >= l.at()) { due.add(l); return true; }
                return false;
            });
            for (Later l : due) {
                try { l.action().run(); } catch (Exception e) { LOG.warn("Troll-Schritt fehlgeschlagen", e); }
            }
        }
        Iterator<Temp> it = temporary.iterator();
        while (it.hasNext()) {
            Temp t = it.next();
            if (ticks >= t.removeAt() || t.entity().isRemoved()) {
                if (!t.entity().isRemoved()) t.entity().discard();
                it.remove();
            }
        }
    }

    /** Fuehrt {@code action} in {@code delayTicks} Ticks aus, solange der Spieler online ist. */
    static void later(ServerPlayer p, int delayTicks, Runnable action) {
        later.add(new Later(p, ticks + Math.max(0, delayTicks), action));
    }

    /** Laesst das Entity nach {@code lifeTicks} Ticks wieder verschwinden (ohne Drops). */
    static void removeLater(Entity e, int lifeTicks) {
        temporary.add(new Temp(e, ticks + lifeTicks));
    }

    /** Kleine Wolke, wenn etwas auftaucht oder verschwindet. */
    static void poof(Entity e) {
        if (e.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CLOUD, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 10,
                e.getBbWidth() / 2, e.getBbHeight() / 3, e.getBbWidth() / 2, 0.02);
        }
    }

    private static void clearTemporary() {
        for (Temp t : temporary) {
            if (!t.entity().isRemoved()) t.entity().discard();
        }
        temporary.clear();
    }

    /** true, wenn sich der Spieler seit dem letzten Tick (fast) nicht bewegt hat. */
    static boolean isStandingStill(ServerPlayer p) {
        Vec3 last = lastPos.get(p.getUUID());
        return last != null && last.distanceToSqr(p.position()) < 1.0E-4;
    }

    static Component msg(String text) {
        return Component.literal(PREFIX + text);
    }
}
