package de.smp.kriesetroll;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Weitere harmlose Trolls. Wie in {@link Trolls}: {@code null} = geklappt, sonst Grund fuer den Admin.
 * Sounds gehen nur an das Opfer, niemand sonst hoert sie.
 */
final class MoreTrolls {

    /** Wie lange das Fake-TNT zu sehen ist (Ticks). Die Zuendschnur ist laenger, es explodiert also nie. */
    private static final int FAKE_TNT_TICKS = 50;
    private static final int FAKE_TNT_FUSE = 200;

    private MoreTrolls() {}

    // ================================================================ Sounds nur fuer das Opfer

    private static void soundFor(ServerPlayer p, Holder<SoundEvent> sound, Vec3 at, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(sound, SoundSource.HOSTILE, at.x, at.y, at.z, volume, pitch,
            ThreadLocalRandom.current().nextLong()));
    }

    private static void soundFor(ServerPlayer p, SoundEvent sound, Vec3 at, float volume, float pitch) {
        soundFor(p, Holder.direct(sound), at, volume, pitch);
    }

    /** Punkt {@code dist} Bloecke hinter dem Spieler (horizontal). */
    private static Vec3 behind(ServerPlayer p, double dist) {
        return p.position().subtract(Vec3.directionFromRotation(0, p.getYRot()).scale(dist)).add(0, 1, 0);
    }

    // ================================================================ Creeper hinter dir

    static String creeper(ServerPlayer p) {
        soundFor(p, SoundEvents.CREEPER_PRIMED, behind(p, 1.5), 1.0f, 0.5f);
        return null;
    }

    // ================================================================ Enderman starrt

    static String enderman(ServerPlayer p) {
        soundFor(p, SoundEvents.ENDERMAN_STARE, behind(p, 2), 1.0f, 1.0f);
        KrieseTroll.later(p, 30, () -> soundFor(p, SoundEvents.ENDERMAN_TELEPORT, behind(p, 2), 1.0f, 1.0f));
        return null;
    }

    // ================================================================ Hoehlengeraeusch

    static String cave(ServerPlayer p) {
        soundFor(p, SoundEvents.AMBIENT_CAVE, behind(p, 3), 1.0f, 1.0f);
        return null;
    }

    // ================================================================ Fake-TNT

    static String fakeTnt(ServerPlayer p) {
        ServerLevel level = p.level();
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 spot = null;
        for (double dist = 2.5; dist >= 1.5; dist -= 0.5) {
            Vec3 s = p.position().add(look.scale(dist));
            AABB box = new AABB(s.x - 0.5, s.y, s.z - 0.5, s.x + 0.5, s.y + 1, s.z + 0.5);
            if (level.noCollision(box)) { spot = s; break; }
        }
        if (spot == null) return "vor dem Spieler ist kein Platz";

        PrimedTnt tnt = EntityTypes.TNT.create(level, EntitySpawnReason.COMMAND);
        if (tnt == null) return "TNT konnte nicht erzeugt werden";
        tnt.setPos(spot.x, spot.y, spot.z);
        tnt.setFuse(FAKE_TNT_FUSE);          // laenger als es lebt -> keine Explosion
        tnt.addTag(KrieseTroll.TAG);
        if (!level.addFreshEntity(tnt)) return "Spawn blockiert";
        soundFor(p, SoundEvents.TNT_PRIMED, spot, 1.0f, 1.0f);
        KrieseTroll.removeLater(tnt, FAKE_TNT_TICKS);
        return null;
    }

    // ================================================================ Blitz (nur Optik)

    static String lightning(ServerPlayer p) {
        ServerLevel level = p.level();
        LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.COMMAND);
        if (bolt == null) return "Blitz konnte nicht erzeugt werden";
        Vec3 spot = behind(p, 3).add(0, -1, 0);
        bolt.setPos(spot.x, spot.y, spot.z);
        bolt.setVisualOnly(true);            // kein Schaden, kein Feuer
        bolt.addTag(KrieseTroll.TAG);
        if (!level.addFreshEntity(bolt)) return "Spawn blockiert";
        return null;
    }

    // ================================================================ Umdrehen

    static String turnAround(ServerPlayer p) {
        if (p.isPassenger()) return "sitzt in/auf etwas";
        p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(),
            EnumSet.of(Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z), p.getYRot() + 180f, p.getXRot(), true);
        return null;
    }

    // ================================================================ Hops

    static String hop(ServerPlayer p) {
        if (!p.onGround()) return "steht nicht auf dem Boden";
        if (p.isPassenger() || p.isInWater() || p.isInLava()) return "steht nicht sicher";
        // Platz nach oben?
        if (!p.level().noCollision(p, p.getBoundingBox().move(0, 1.2, 0))) return "ueber dem Spieler ist kein Platz";
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, 0.55, v.z);   // ~1,2 Bloecke hoch, kein Fallschaden
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
        return null;
    }

    // ================================================================ Kamera wackeln

    static String shake(ServerPlayer p) {
        if (p.isPassenger()) return "sitzt in/auf etwas";
        Set<Relative> rel = EnumSet.of(Relative.X, Relative.Y, Relative.Z,
            Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z, Relative.X_ROT, Relative.Y_ROT);
        float[] steps = {4f, -8f, 7f, -6f, 5f, -4f, 3f, -1f};
        for (int i = 0; i < steps.length; i++) {
            float dyaw = steps[i];
            float dpitch = (i % 2 == 0 ? 1.5f : -1.5f);
            KrieseTroll.later(p, i * 2, () -> p.teleportTo(p.level(), 0, 0, 0, rel, dyaw, dpitch, false));
        }
        return null;
    }

    // ================================================================ Fake-OP-Nachricht

    static String fakeOp(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("§7§o[Server: Made " + p.getName().getString() + " a server operator]"));
        return null;
    }

    // ================================================================ Hotbar mischen

    static String shuffleHotbar(ServerPlayer p) {
        Inventory inv = p.getInventory();
        List<ItemStack> items = new ArrayList<>();
        int filled = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) filled++;
            items.add(s);
        }
        if (filled < 2) return "hat weniger als 2 Items in der Hotbar";
        List<ItemStack> before = new ArrayList<>(items);
        for (int tries = 0; tries < 5 && items.equals(before); tries++) Collections.shuffle(items);
        for (int i = 0; i < 9; i++) inv.setItem(i, items.get(i));
        inv.setChanged();
        p.containerMenu.broadcastChanges();
        return null;
    }
}
