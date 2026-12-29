package de.smp.kriesetroll;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Admin-Abuse-Runde: Der Owner startet sie, solange sie laeuft duerfen alle Spieler /abuse benutzen.
 * Wird nie gespeichert, nach einem Neustart ist die Runde also immer zu.
 */
final class AbuseRunde {

    /** Pause zwischen zwei Aktionen pro Spieler (gilt nicht fuer Owner). */
    private static final int COOLDOWN = 10 * 20;
    /** Laengste Event-Dauer, die Mitspieler einstellen duerfen (Sekunden). */
    static final int MAX_SECONDS = 60;

    private static final Map<UUID, Long> nextUse = new HashMap<>();
    private static ServerBossEvent bar;
    private static long now, startAt, endAt;

    private AbuseRunde() {}

    static boolean isOpen() {
        return bar != null;
    }

    static void open(MinecraftServer server, int minutes) {
        if (bar != null) bar.removeAllPlayers();
        startAt = now;
        endAt = now + minutes * 60L * 20L;
        nextUse.clear();
        bar = new ServerBossEvent(UUID.randomUUID(), Component.literal(""), BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.PROGRESS);
        updateBar(server);
        AbuseEvents.announce(server, "§5§lADMIN ABUSE!", "Jetzt darf jeder: /abuse");
        server.getPlayerList().broadcastSystemMessage(KrieseTroll.msg("§d§lAdmin Abuse ist offen! §7Alle können für §f" + minutes
            + " min §f/abuse §7benutzen. Kaputtgehen kann dabei nichts."), false);
        refreshCommands(server);
    }

    /** Runde zu, alles stoppen. */
    static void close(MinecraftServer server) {
        if (bar == null) return;
        bar.removeAllPlayers();
        bar = null;
        nextUse.clear();
        AbuseEvents.stopAll(server);
        AbuseBoss.stop();
        AbuseKraft.clear();
        server.getPlayerList().broadcastSystemMessage(KrieseTroll.msg("§7Admin Abuse ist vorbei. Danke fürs Mitmachen!"), false);
        refreshCommands(server);
    }

    static void tick(MinecraftServer server) {
        now++;
        if (bar == null) return;
        if (now >= endAt) close(server);
        else if (now % 20 == 0) updateBar(server);
    }

    private static void updateBar(MinecraftServer server) {
        long left = Math.max(0, (endAt - now) / 20);
        bar.setName(Component.literal(String.format("§5§lADMIN ABUSE §7– §f/abuse §7für alle – §f%d:%02d", left / 60, left % 60)));
        bar.setProgress(Math.clamp((endAt - now) / (float) (endAt - startAt), 0f, 1f));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) bar.addPlayer(p);
    }

    /** Damit /abuse sofort in der Vervollstaendigung auftaucht bzw. verschwindet. */
    private static void refreshCommands(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) server.getCommands().sendCommands(p);
    }

    /** Restliche Wartezeit in Sekunden, 0 = darf. */
    static long waitSeconds(ServerPlayer p) {
        long left = nextUse.getOrDefault(p.getUUID(), 0L) - now;
        return left <= 0 ? 0 : (left + 19) / 20;
    }

    static void used(ServerPlayer p) {
        nextUse.put(p.getUUID(), now + COOLDOWN);
    }

    static void reset() {
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        nextUse.clear();
    }
}
