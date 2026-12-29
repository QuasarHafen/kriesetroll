package de.smp.kriesetroll;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sorgt dafuer, dass bei Admin-Abuse nichts kaputt geht:
 * geschuetzte Spieler nehmen keinen Schaden, verlieren keine Haltbarkeit und werden aus Void, Lava und Waenden gerettet.
 * Entities der Mod koennen niemandem schaden und droppen nichts.
 */
final class Schutz {

    /** Nachlauf nach jedem Event/Wurf (Ticks). */
    static final int NACHLAUF = 200;
    /** Wer danach noch in der Luft ist, bleibt bis zur Landung geschuetzt, hoechstens so lange. */
    private static final int MAX_LUFT = 600;

    private record Ort(ServerLevel level, Vec3 pos) {}

    private static final Map<UUID, Long> until = new HashMap<>();
    private static final Map<UUID, Ort> safe = new HashMap<>();
    private static long now;

    private Schutz() {}

    static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(Schutz::allowDamage);
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!AbuseHooks.isOurs(entity)) return true;
            // Unsere Mobs sterben nie richtig: keine Drops, keine XP, kein Aufteilen
            entity.setHealth(1f);
            AbuseBoss.onDefeated(entity, source);
            KrieseTroll.poof(entity);
            entity.discard();
            return false;
        });
    }

    static boolean isProtected(UUID id) {
        return until.containsKey(id);
    }

    static void protect(ServerPlayer p, int ticks) {
        until.merge(p.getUUID(), now + ticks, Math::max);
    }

    /** Spieler anschubsen; bei hohen Wuerfen mit sanftem Fall. */
    static void push(ServerPlayer p, Vec3 v) {
        protect(p, NACHLAUF);
        if (p.isPassenger()) p.stopRiding();
        if (v.y > 0.7) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false, true));
        p.setDeltaMovement(v);
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }

    private static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL)) return true;       // /kill bleibt /kill
        Entity attacker = source.getEntity();

        // Unsere Mobs tun niemandem weh, auch keinen Tieren und Dorfbewohnern
        if (AbuseHooks.isOurs(attacker) || AbuseHooks.isOurs(source.getDirectEntity())) {
            if (victim instanceof ServerPlayer p) AbuseBoss.onHit(attacker, p);
            return false;
        }
        // Unseren Mobs koennen nur Spieler schaden (nicht Lava, Golems, Ertrinken ...)
        if (AbuseHooks.isOurs(victim)) return attacker instanceof ServerPlayer;
        // Gedraenge durch Event-Mobs darf keine Tiere zerquetschen
        if (source.is(DamageTypes.CRAMMING) && AbuseEvents.anyActive()) return false;

        if (victim instanceof ServerPlayer p && isProtected(p.getUUID())) {
            if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
                if (!safe.containsKey(p.getUUID())) return true;
                KrieseTroll.later(p, 0, () -> rescue(p));
            }
            return false;
        }
        return true;
    }

    static void tick(MinecraftServer server) {
        now++;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            if (now % 10 == 0 && isSafeSpot(p)) safe.put(id, new Ort(p.level(), p.position()));

            Long end = until.get(id);
            if (end == null) continue;
            p.resetFallDistance();
            if (now < end) continue;
            boolean inAir = !p.onGround() && !p.isInWater() && !p.isPassenger() && !p.onClimbable()
                && !p.getAbilities().flying && !p.isFallFlying() && !p.isSpectator();
            if (inAir && now < end + MAX_LUFT) continue;

            if (p.isInLava() || isStuck(p) || onEggs(p)) rescue(p);
            p.clearFire();
            until.remove(id);
        }
    }

    /** Steht normal gross auf festem Boden, nicht in Fluessigkeit und nicht gerade gegriffen. */
    private static boolean isSafeSpot(ServerPlayer p) {
        if (!p.onGround() || p.isInWater() || p.isInLava() || p.isSpectator() || p.isPassenger()) return false;
        if (AbuseKraft.isGrabbed(p) || onEggs(p)) return false;
        return p.level().noCollision(p, EntityTypes.PLAYER.getDimensions().makeBoundingBox(p.position()).deflate(1.0E-3));
    }

    /** Auf Schildkroeteneiern stehen bleiben wuerde sie nach dem Schutz zertreten. */
    private static boolean onEggs(ServerPlayer p) {
        return p.level().getBlockState(p.getOnPos()).is(Blocks.TURTLE_EGG);
    }

    static boolean isStuck(ServerPlayer p) {
        if (p.isSpectator() || p.isPassenger()) return false;
        return !p.level().noCollision(p, p.getBoundingBox().deflate(0.05));
    }

    /** Zurueck an den letzten sicheren Platz. */
    static void rescue(ServerPlayer p) {
        Ort o = safe.get(p.getUUID());
        if (o == null) return;
        p.stopRiding();
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.teleportTo(o.level(), o.pos().x, o.pos().y, o.pos().z, Set.of(Relative.Y_ROT, Relative.X_ROT), 0f, 0f, true);
        p.clearFire();
    }

    static void clear() {
        until.clear();
        safe.clear();
    }
}
