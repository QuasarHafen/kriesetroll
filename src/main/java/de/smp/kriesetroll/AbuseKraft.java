package de.smp.kriesetroll;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Admin-Kraefte: Rechtsklick mit einem Stock oder einer Lohenrute in der Hand. */
final class AbuseKraft {

    enum Kraft { BLITZ, WERFEN, GREIFEN }

    private static final double REACH = 80;
    private static final double HOLD_DISTANCE = 4;
    private static final int MAX_HOLD = 60 * 20;

    private record Grab(ServerPlayer owner, ServerPlayer target, long since) {}

    private static final Map<UUID, Kraft> mode = new HashMap<>();
    private static final Map<UUID, Long> lastUse = new HashMap<>();
    /** Owner -> gegriffener Spieler */
    private static final Map<UUID, Grab> grabs = new HashMap<>();
    private static long now;

    private AbuseKraft() {}

    static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> use(player, hand));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> use(player, hand));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            InteractionResult r = use(player, hand);
            // Event-Mobs nicht anleinen, benennen oder fuettern (das Item waere danach weg)
            if (r == InteractionResult.PASS && AbuseHooks.isOurs(entity)) return InteractionResult.FAIL;
            return r;
        });
    }

    static void setMode(ServerPlayer p, Kraft k) {
        release(p.getUUID(), false);
        if (k == null) mode.remove(p.getUUID());
        else mode.put(p.getUUID(), k);
    }

    static void forget(UUID id) {
        release(id, false);
        for (Grab g : List.copyOf(grabs.values())) {
            if (g.target().getUUID().equals(id)) release(g.owner().getUUID(), false);
        }
        mode.remove(id);
        lastUse.remove(id);
    }

    static boolean isGrabbed(ServerPlayer p) {
        for (Grab g : grabs.values()) if (g.target() == p) return true;
        return false;
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
        Kraft k = mode.get(p.getUUID());
        if (k == null || !isWand(p) || !Owner.mayUse(p)) return InteractionResult.PASS;
        // Ein Klick kann als Block- UND Item-Klick ankommen -> nur einmal ausloesen
        Long last = lastUse.get(p.getUUID());
        if (last == null || now - last >= 4) {
            lastUse.put(p.getUUID(), now);
            fire(p, k);
        }
        return InteractionResult.SUCCESS;
    }

    /** Lohenrute oder einfacher Stock, damit bei einer Runde jeder mitmachen kann. */
    private static boolean isWand(ServerPlayer p) {
        return p.getMainHandItem().is(Items.BLAZE_ROD) || p.getMainHandItem().is(Items.STICK);
    }

    static void fire(ServerPlayer p, Kraft k) {
        if (k == Kraft.GREIFEN && grabs.containsKey(p.getUUID())) {
            release(p.getUUID(), p.isShiftKeyDown());
            return;
        }
        ServerLevel level = p.level();
        Vec3 from = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        HitResult block = level.clip(new ClipContext(from, from.add(look.scale(REACH)),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 to = block.getLocation();

        if (k == Kraft.BLITZ) {
            if (block.getType() != HitResult.Type.MISS) AbuseEvents.lightning(level, to);
            return;
        }
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, from, to,
            p.getBoundingBox().expandTowards(look.scale(REACH)).inflate(1),
            e -> e instanceof ServerPlayer t && t != p && !t.isSpectator(), from.distanceToSqr(to));
        if (hit == null || !(hit.getEntity() instanceof ServerPlayer target)) {
            p.sendOverlayMessage(KrieseTroll.msg("§7kein Spieler im Visier"));
            return;
        }
        if (k == Kraft.WERFEN) launch(target);
        else grab(p, target);
    }

    static void launch(ServerPlayer target) {
        release(ownerOf(target), false);
        Schutz.push(target, new Vec3(0, 1.8, 0));
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
            SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 1f, 0.8f);
    }

    private static UUID ownerOf(Entity target) {
        for (Grab g : grabs.values()) if (g.target() == target) return g.owner().getUUID();
        return null;
    }

    static void grab(ServerPlayer owner, ServerPlayer target) {
        if (ownerOf(target) != null) return;
        target.stopRiding();
        // Ohne Schwerkraft schwebt er ruhig und fliegt nicht wegen "Flying is not enabled" raus
        AbuseEvents.set(target, Attributes.GRAVITY, AbuseEvents.id("griff"), -1.0);
        Schutz.protect(target, Schutz.NACHLAUF);
        grabs.put(owner.getUUID(), new Grab(owner, target, now));
        owner.sendOverlayMessage(KrieseTroll.msg("§a" + target.getName().getString() + " §7gegriffen – Klick: loslassen, Schleichen+Klick: werfen"));
    }

    private static void release(UUID ownerId, boolean toss) {
        Grab g = ownerId == null ? null : grabs.remove(ownerId);
        if (g == null) return;
        AbuseEvents.unset(g.target(), Attributes.GRAVITY, AbuseEvents.id("griff"));
        if (g.target().isRemoved()) return;
        if (toss) {
            Vec3 l = g.owner().getLookAngle().scale(1.6);
            Schutz.push(g.target(), new Vec3(l.x, Math.max(0.75, l.y), l.z));
        } else {
            Schutz.protect(g.target(), Schutz.NACHLAUF);
            g.target().addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false, true));
        }
    }

    static void tick(MinecraftServer server) {
        now++;
        for (Grab g : List.copyOf(grabs.values())) {
            ServerPlayer o = g.owner(), t = g.target();
            if (o.isRemoved() || t.isRemoved() || !o.isAlive() || !t.isAlive()
                || o.level() != t.level() || now - g.since() > MAX_HOLD) {
                release(o.getUUID(), false);
                continue;
            }
            Schutz.protect(t, Schutz.NACHLAUF);
            Vec3 spot = o.getEyePosition().add(o.getLookAngle().scale(HOLD_DISTANCE)).add(0, -t.getBbHeight() / 2, 0);
            Vec3 move = spot.subtract(t.position());
            t.setDeltaMovement(Vec3.ZERO);
            if (move.lengthSqr() < 0.01) continue;
            // Nie in Bloecke ziehen
            if (!t.level().noCollision(t, t.getBoundingBox().move(move))) continue;
            t.teleportTo(t.level(), spot.x, spot.y, spot.z, Set.of(Relative.Y_ROT, Relative.X_ROT), 0f, 0f, false);
        }
    }

    static void clear() {
        for (UUID id : List.copyOf(grabs.keySet())) release(id, false);
        mode.clear();
        lastUse.clear();
    }

    static void releaseAll() {
        for (UUID id : List.copyOf(grabs.keySet())) release(id, false);
    }
}
