package de.smp.kriesetroll;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Riesen-Boss: jagt und schleudert Spieler, macht aber keinen Schaden und verschwindet ohne Drops. */
final class AbuseBoss {

    enum Kind {
        ZOMBIE("zombie", "§2§lRiesen-Zombie", 5.0, 0.30, true),
        SPINNE("spinne", "§4§lRiesen-Spinne", 4.0, 0.35, true),
        HUHN("huhn", "§e§lRiesen-Huhn", 7.0, 0.30, false);

        final String id, title;
        final double scale, speed;
        final boolean hostile;

        Kind(String id, String title, double scale, double speed, boolean hostile) {
            this.id = id;
            this.title = title;
            this.scale = scale;
            this.speed = speed;
            this.hostile = hostile;
        }

        EntityType<? extends Mob> type() {
            return switch (this) {
                case ZOMBIE -> EntityTypes.HUSK;      // Wuestenzombie: brennt nicht in der Sonne
                case SPINNE -> EntityTypes.SPIDER;
                case HUHN -> EntityTypes.CHICKEN;
            };
        }
    }

    private static final int HEALTH_PER_PLAYER = 150;
    /** Alle 6 s stampft der Boss auf und schleudert alle in der Naehe hoch. */
    private static final int STOMP_EVERY = 120;
    private static final double STOMP_RADIUS = 10;

    private static Mob boss;
    private static Kind kind;
    private static ServerBossEvent bar;
    private static Vec3 home;
    private static long now, endAt, startAt;

    private AbuseBoss() {}

    static boolean isActive() {
        return boss != null;
    }

    static String start(MinecraftServer server, ServerPlayer near, Kind k, int seconds) {
        if (boss != null) return "es laeuft schon ein Boss (erst /abuse stop)";
        ServerLevel level = near.level();
        if (k.hostile && level.getDifficulty() == Difficulty.PEACEFUL) return "auf Friedlich gibt es keine Monster";

        Vec3 spot = null;
        for (int i = 0; i < 40 && spot == null; i++) {
            AbuseEvents.Column c = AbuseEvents.column(near, 6, 16);
            if (c == null) continue;
            Vec3 at = c.ground().add(0, 0.1, 0);
            var box = k.type().getDimensions().scale((float) k.scale).makeBoundingBox(at);
            if (level.noCollision(box) && !level.containsAnyLiquid(box)) spot = at;
        }
        if (spot == null) return "bei " + near.getName().getString() + " ist nicht genug Platz";

        Mob m = AbuseEvents.mob(k.type(), level, spot);
        if (m == null) return "Boss konnte nicht erzeugt werden";
        base(m, Attributes.SCALE, k.scale);
        base(m, Attributes.MAX_HEALTH, Math.min(1000, HEALTH_PER_PLAYER * Math.max(1, server.getPlayerList().getPlayerCount())));
        base(m, Attributes.MOVEMENT_SPEED, k.speed);
        base(m, Attributes.FOLLOW_RANGE, 64);
        base(m, Attributes.KNOCKBACK_RESISTANCE, 1.0);
        base(m, Attributes.STEP_HEIGHT, 2.5);
        base(m, Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0);
        m.setHealth(m.getMaxHealth());
        m.setCustomName(Component.literal(k.title));
        if (!level.addFreshEntity(m)) return "Spawn blockiert";

        boss = m;
        kind = k;
        home = spot;
        startAt = now;
        endAt = now + seconds * 20L;
        bar = new ServerBossEvent(UUID.randomUUID(), Component.literal(k.title), BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.NOTCHED_10);
        AbuseEvents.announce(server, k.title, "ist bei " + near.getName().getString() + " aufgetaucht!");
        return null;
    }

    private static void base(Mob m, Holder<Attribute> attribute, double value) {
        AttributeInstance a = m.getAttribute(attribute);
        if (a != null) a.setBaseValue(value);
    }

    static void tick(MinecraftServer server) {
        now++;
        if (boss == null) return;
        if (boss.isRemoved() || now >= endAt) {
            boolean timeout = !boss.isRemoved();
            String title = kind.title;
            stop();
            if (timeout) server.getPlayerList().broadcastSystemMessage(KrieseTroll.msg(title + " §7hat keine Lust mehr und verschwindet."), false);
            return;
        }
        ServerLevel level = (ServerLevel) boss.level();
        // Nicht im Wasser, in Lava oder im Void verschwinden
        if (boss.isInWater() || boss.isInLava() || boss.getY() < level.getMinY()) {
            boss.teleportTo(home.x, home.y, home.z);
            boss.setDeltaMovement(Vec3.ZERO);
        }
        long t = now - startAt;
        if (t % 5 == 0) bar.setProgress(Math.clamp(boss.getHealth() / boss.getMaxHealth(), 0f, 1f));
        if (t % 20 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) bar.addPlayer(p);
            if (kind.hostile) AbuseEvents.chase(boss);
        }
        if (t > 0 && t % STOMP_EVERY == 0) stomp(level);
    }

    private static void stomp(ServerLevel level) {
        level.sendParticles(ParticleTypes.EXPLOSION, boss.getX(), boss.getY() + 0.3, boss.getZ(), 10, 3, 0.2, 3, 0);
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.5f, 0.5f);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.getAbilities().flying || p.distanceToSqr(boss) > STOMP_RADIUS * STOMP_RADIUS) continue;
            throwFrom(boss, p, 0.7, 1.0);
        }
    }

    private static void throwFrom(Entity from, ServerPlayer p, double side, double up) {
        Vec3 away = p.position().subtract(from.position()).multiply(1, 0, 1).normalize().scale(side);
        Schutz.push(p, new Vec3(away.x, up, away.z));
    }

    /** Statt Schaden gibt es einen Schubs. */
    static void onHit(Entity attacker, ServerPlayer p) {
        if (attacker == null) return;
        if (attacker == boss) throwFrom(attacker, p, 1.0, 0.9);
        else throwFrom(attacker, p, 0.4, 0.35);
    }

    static void onDefeated(LivingEntity e, DamageSource source) {
        if (e != boss) return;
        ServerLevel level = (ServerLevel) e.level();
        Entity killer = source.getEntity();
        String by = killer == null ? "" : "von " + killer.getName().getString();
        level.sendParticles(ParticleTypes.FIREWORK, e.getX(), e.getY() + 3, e.getZ(), 150, 3, 3, 3, 0.2);
        String title = kind.title;
        AbuseEvents.announce(level.getServer(), title + " §a§lbesiegt!", by);
    }

    static void stop() {
        if (boss != null && !boss.isRemoved()) {
            KrieseTroll.poof(boss);
            boss.discard();
        }
        if (bar != null) bar.removeAllPlayers();
        boss = null;
        bar = null;
    }
}
