package de.smp.kriesetroll;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Die einzelnen Trolls. Jede Methode gibt {@code null} zurueck, wenn es geklappt hat,
 * sonst einen kurzen Grund, warum nicht (geht nur an den Admin, nie an das Opfer).
 */
final class Trolls {

    /** Hauptinventar inkl. Hotbar (Slots 0-35), ohne Ruestung und Nebenhand. */
    private static final int MAIN_SLOTS = 36;

    /** Wie lange der Chicken Jockey zu sehen ist (Ticks). */
    private static final int JUMPSCARE_TICKS = 30;

    /** Troll-Effekte: Name -> Effekt, Dauer (Ticks), Stufe (0 = I). Bewusst nichts, was Schaden macht. */
    static final Map<String, EffectDef> EFFECTS = new LinkedHashMap<>();

    record EffectDef(Holder<MobEffect> effect, int ticks, int amplifier) {}

    static {
        EFFECTS.put("uebelkeit",     new EffectDef(MobEffects.NAUSEA,         12 * 20, 0));
        EFFECTS.put("langsamkeit",   new EffectDef(MobEffects.SLOWNESS,       10 * 20, 1));
        EFFECTS.put("abbaulahmung",  new EffectDef(MobEffects.MINING_FATIGUE, 15 * 20, 1));
        EFFECTS.put("blindheit",     new EffectDef(MobEffects.BLINDNESS,       3 * 20, 0));
        EFFECTS.put("dunkelheit",    new EffectDef(MobEffects.DARKNESS,        6 * 20, 0));
        EFFECTS.put("leuchten",      new EffectDef(MobEffects.GLOWING,        20 * 20, 0));
        EFFECTS.put("hunger",        new EffectDef(MobEffects.HUNGER,         10 * 20, 0));
        EFFECTS.put("schwaeche",     new EffectDef(MobEffects.WEAKNESS,       10 * 20, 0));
    }

    /** Alle Trolls fuer /troll <spieler> zufall. */
    enum Action {
        ZURUECK("zurueck"), JOCKEY("jockey"), TAUSCH("tausch"), HELM("helm"), DROP("drop"), EFFEKT("effekt"),
        CREEPER("creeper"), ENDERMAN("enderman"), HOEHLE("hoehle"), TNT("tnt"), BLITZ("blitz"),
        DREH("dreh"), HOPS("hops"), WACKELN("wackeln"), FAKEOP("fakeop"), HOTBAR("hotbar");

        final String id;
        Action(String id) { this.id = id; }

        String run(ServerPlayer p) {
            return switch (this) {
                case ZURUECK -> pushBack(p);
                case JOCKEY -> chickenJockey(p);
                case TAUSCH -> swapItems(p);
                case HELM -> removeHelmet(p);
                case DROP -> dropItem(p);
                case EFFEKT -> effect(p, null);
                case CREEPER -> MoreTrolls.creeper(p);
                case ENDERMAN -> MoreTrolls.enderman(p);
                case HOEHLE -> MoreTrolls.cave(p);
                case TNT -> MoreTrolls.fakeTnt(p);
                case BLITZ -> MoreTrolls.lightning(p);
                case DREH -> MoreTrolls.turnAround(p);
                case HOPS -> MoreTrolls.hop(p);
                case WACKELN -> MoreTrolls.shake(p);
                case FAKEOP -> MoreTrolls.fakeOp(p);
                case HOTBAR -> MoreTrolls.shuffleHotbar(p);
            };
        }
    }

    private Trolls() {}

    // ================================================================ 1 Block zurueck

    static String pushBack(ServerPlayer p) {
        if (p.isPassenger()) return "sitzt in/auf etwas";
        if (p.isFallFlying() || p.getAbilities().flying) return "fliegt gerade";

        // Blickrichtung nur horizontal, dann umdrehen
        double yaw = Math.toRadians(p.getYRot());
        double dx = Math.sin(yaw);   // = -(-sin)  -> nach hinten
        double dz = -Math.cos(yaw);

        ServerLevel level = (ServerLevel) p.level();
        AABB moved = p.getBoundingBox().move(dx, 0, dz);
        if (!level.noCollision(p, moved)) return "hinter dem Spieler ist kein Platz";
        if (level.containsAnyLiquid(moved)) return "hinter dem Spieler ist Wasser/Lava";

        // Steht er am Boden, muss hinter ihm auch Boden sein (nicht von Kanten schubsen)
        if (p.onGround() && level.noCollision(p, moved.move(0, -0.6, 0))) {
            return "hinter dem Spieler geht es runter";
        }

        // Blickrichtung relativ lassen, damit die Kamera nicht ruckelt
        p.teleportTo(level, p.getX() + dx, p.getY(), p.getZ() + dz,
            Set.of(Relative.Y_ROT, Relative.X_ROT), 0f, 0f, true);
        return null;
    }

    // ================================================================ Chicken-Jockey-Jumpscare

    static String chickenJockey(ServerPlayer p) {
        ServerLevel level = (ServerLevel) p.level();

        // Direkt vors Gesicht: so weit vorne wie moeglich (max. 1,6 Bloecke), aber nicht in einer Wand
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot()); // nur horizontal
        Vec3 spot = null;
        for (double dist = 1.6; dist >= 0.8; dist -= 0.4) {
            Vec3 s = p.position().add(look.scale(dist));
            AABB box = EntityTypes.CHICKEN.getDimensions().makeBoundingBox(s).expandTowards(0, 0.8, 0);
            if (level.noCollision(box)) { spot = s; break; }
        }
        if (spot == null) return "vor dem Spieler ist kein Platz";

        Mob chicken = EntityTypes.CHICKEN.create(level, EntitySpawnReason.COMMAND);
        Mob zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        if (chicken == null || zombie == null) return "Entity konnte nicht erzeugt werden";

        float faceYaw = p.getYRot() + 180f;   // schaut den Spieler an
        for (Mob m : List.of(chicken, zombie)) {
            m.setPos(spot.x, spot.y, spot.z);
            m.setYRot(faceYaw);
            m.setYHeadRot(faceYaw);
            m.setYBodyRot(faceYaw);
            m.setNoAi(true);           // greift nicht an, laeuft nicht weg
            m.setPermanentlyInvulnerable(true);
            m.addTag(KrieseTroll.TAG);
        }
        zombie.setBaby(true);

        if (!level.addFreshEntity(chicken)) return "Spawn blockiert";
        if (!level.addFreshEntity(zombie)) {
            chicken.discard();
            return "Spawn blockiert";
        }
        zombie.startRiding(chicken);

        level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.ZOMBIE_AMBIENT, SoundSource.HOSTILE, 2.0f, 1.4f);
        level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.CHICKEN_HURT_BABY.value(), SoundSource.HOSTILE, 1.5f, 1.0f);

        // Nach 1,5 s ohne Drops wieder weg
        KrieseTroll.removeLater(zombie, JUMPSCARE_TICKS);
        KrieseTroll.removeLater(chicken, JUMPSCARE_TICKS);
        return null;
    }

    // ================================================================ Zwei Items tauschen

    static String swapItems(ServerPlayer p) {
        Inventory inv = p.getInventory();
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < MAIN_SLOTS; i++) {
            if (!inv.getItem(i).isEmpty()) filled.add(i);
        }
        if (filled.size() < 2) return "hat weniger als 2 Items im Inventar";

        // Moeglichst zwei verschiedene Items nehmen, sonst merkt man den Tausch nicht
        Collections.shuffle(filled);
        int a = filled.get(0), b = -1;
        for (int i = 1; i < filled.size(); i++) {
            if (!ItemStack.isSameItemSameComponents(inv.getItem(a), inv.getItem(filled.get(i)))) {
                b = filled.get(i);
                break;
            }
        }
        if (b < 0) return "hat nur gleiche Items im Inventar";

        ItemStack sa = inv.getItem(a), sb = inv.getItem(b);
        inv.setItem(a, sb);
        inv.setItem(b, sa);
        inv.setChanged();
        p.containerMenu.broadcastChanges();
        return null;
    }

    // ================================================================ Helm ausziehen

    static String removeHelmet(ServerPlayer p) {
        ItemStack helm = p.getItemBySlot(EquipmentSlot.HEAD);
        if (helm.isEmpty()) return "traegt keinen Helm";

        Inventory inv = p.getInventory();
        if (inv.getFreeSlot() < 0) return "Inventar ist voll (Helm wird nicht gedroppt)";

        ItemStack copy = helm.copy();
        if (!inv.add(copy) || !copy.isEmpty()) return "Helm passt nicht ins Inventar";

        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
            SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 0.8f);
        p.containerMenu.broadcastChanges();
        return null;
    }

    // ================================================================ Item droppen (nur sicher)

    static String dropItem(ServerPlayer p) {
        // Sicherheit: nur im Stehen und nur gegen eine Wand, damit das Item direkt vor ihm liegen bleibt
        if (!p.onGround()) return "steht nicht auf dem Boden";
        if (p.isPassenger() || p.isSwimming() || p.isInWater() || p.isInLava()) return "steht nicht sicher";
        if (!KrieseTroll.isStandingStill(p)) return "bewegt sich gerade";
        if (p.getXRot() < -20f) return "schaut nach oben";

        ServerLevel level = (ServerLevel) p.level();
        Direction dir = p.getDirection();   // horizontale Blickrichtung
        BlockPos eye = BlockPos.containing(p.getEyePosition());
        BlockPos front = eye.relative(dir);
        if (level.getBlockState(front).getCollisionShape(level, front).isEmpty()) {
            return "vor dem Spieler (auf Kopfhoehe) ist kein Block";
        }
        // Wo das Item hinfaellt, darf keine Lava/kein Feuer sein
        BlockPos feet = p.blockPosition();
        if (level.containsAnyLiquid(new AABB(feet).inflate(1, 0, 1))) return "Fluessigkeit in der Naehe";

        Inventory inv = p.getInventory();
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < MAIN_SLOTS; i++) {
            if (!inv.getItem(i).isEmpty()) filled.add(i);
        }
        if (filled.isEmpty()) return "hat keine Items";

        int slot = filled.get(ThreadLocalRandom.current().nextInt(filled.size()));
        ItemStack stack = inv.removeItemNoUpdate(slot);
        ItemEntity dropped = p.drop(stack, false, Prediction.SERVER_ONLY);
        if (dropped == null) {
            inv.setItem(slot, stack);   // Drop hat nicht geklappt -> zurueck ins Inventar
            return "Drop wurde verhindert";
        }
        p.containerMenu.broadcastChanges();
        return null;
    }

    // ================================================================ Troll-Effekte

    /** @param name Effektname aus {@link #EFFECTS} oder null fuer zufaellig */
    static String effect(ServerPlayer p, String name) {
        EffectDef def;
        if (name == null) {
            List<EffectDef> all = new ArrayList<>(EFFECTS.values());
            def = all.get(ThreadLocalRandom.current().nextInt(all.size()));
        } else {
            def = EFFECTS.get(name);
            if (def == null) return "unbekannter Effekt (" + String.join(", ", EFFECTS.keySet()) + ")";
        }
        // ambient=false, Partikel unsichtbar, kein Icon -> wirkt "einfach so"
        p.addEffect(new MobEffectInstance(def.effect(), def.ticks(), def.amplifier(), false, false, false));
        return null;
    }

    // ================================================================ Zufall

    /** Probiert Trolls in zufaelliger Reihenfolge, bis einer klappt. Gibt den ausgefuehrten zurueck oder null. */
    static Action random(ServerPlayer p) {
        List<Action> order = new ArrayList<>(Arrays.asList(Action.values()));
        Collections.shuffle(order);
        for (Action a : order) {
            if (a.run(p) == null) return a;
        }
        return null;
    }
}
