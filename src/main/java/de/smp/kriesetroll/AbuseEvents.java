package de.smp.kriesetroll;

import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Server-weite Chaos-Events. Alles, was faellt oder einschlaegt, ist reine Optik (Block-Displays, Partikel, Sound). */
final class AbuseEvents {

    enum Event {
        METEORE("meteore", "§c§lMETEORITEN!", "Kopf einziehen!", BossEvent.BossBarColor.RED),
        TNTREGEN("tntregen", "§4§lTNT-REGEN!", "Sieht schlimmer aus, als es ist", BossEvent.BossBarColor.RED),
        GEWITTER("gewitter", "§e§lGEWITTER!", "Zeus hat schlechte Laune", BossEvent.BossBarColor.YELLOW),
        HUEHNER("huehner", "§f§lHÜHNERREGEN!", "Gack.", BossEvent.BossBarColor.WHITE),
        HORDE("horde", "§2§lMINI-HORDE!", "Klein, schnell, nervig", BossEvent.BossBarColor.GREEN),
        DISCO("disco", "§d§lDISCO!", "Alle tanzen!", BossEvent.BossBarColor.PINK),
        MOND("mond", "§b§lMOND-SCHWERKRAFT!", "Spring mal", BossEvent.BossBarColor.BLUE),
        RIESEN("riesen", "§6§lALLE SIND RIESEN!", "Pass auf deinen Kopf auf", BossEvent.BossBarColor.YELLOW),
        ZWERGE("zwerge", "§a§lALLE SIND ZWERGE!", "Hallo da oben", BossEvent.BossBarColor.GREEN);

        final String id, title, subtitle;
        final BossEvent.BossBarColor color;

        Event(String id, String title, String subtitle, BossEvent.BossBarColor color) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.color = color;
        }
    }

    // Obergrenzen, damit der Server nicht ins Schwitzen kommt
    private static final int MAX_FALLERS = 50;
    private static final int MAX_CHICKENS = 40;
    private static final int MAX_HORDE = 20;

    private static final Identifier MOD_ID = id("abuse_event");
    private static final int[] COLORS = {0xFF3030, 0x30FF30, 0x3060FF, 0xFFFF30, 0xFF30FF, 0x30FFFF};

    private static final class Running {
        final long start, end;
        final ServerBossEvent bar;
        Running(long start, long end, ServerBossEvent bar) { this.start = start; this.end = end; this.bar = bar; }
    }

    private static final class Faller {
        final Display.BlockDisplay display;
        final ServerLevel level;
        final Vec3 step;
        final boolean meteor;
        Vec3 pos;
        int ticksLeft;
        Faller(Display.BlockDisplay display, ServerLevel level, Vec3 pos, Vec3 step, int ticksLeft, boolean meteor) {
            this.display = display; this.level = level; this.pos = pos; this.step = step;
            this.ticksLeft = ticksLeft; this.meteor = meteor;
        }
    }

    private static final Map<Event, Running> active = new EnumMap<>(Event.class);
    private static final List<Faller> fallers = new ArrayList<>();
    private static final List<Mob> chickens = new ArrayList<>();
    private static final List<Mob> horde = new ArrayList<>();
    private static long now;

    private AbuseEvents() {}

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("kriesetroll", path);
    }

    static boolean anyActive() {
        return !active.isEmpty() || AbuseBoss.isActive();
    }

    static List<String> activeIds() {
        return active.keySet().stream().map(e -> e.id).toList();
    }

    // ================================================================ Start / Stop

    static String start(MinecraftServer server, Event e, int seconds) {
        if (e == Event.HORDE && server.overworld().getDifficulty() == Difficulty.PEACEFUL) {
            return "auf Friedlich gibt es keine Monster";
        }
        if (e == Event.RIESEN) end(server, Event.ZWERGE);
        if (e == Event.ZWERGE) end(server, Event.RIESEN);
        Running old = active.remove(e);
        if (old != null) old.bar.removeAllPlayers();

        ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.literal(e.title), e.color,
            BossEvent.BossBarOverlay.PROGRESS);
        active.put(e, new Running(now, now + seconds * 20L, bar));
        announce(server, e.title, e.subtitle);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) Schutz.protect(p, Schutz.NACHLAUF);
        return null;
    }

    static void announce(MinecraftServer server, String title, String subtitle) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("§7" + subtitle)));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.MASTER, 0.5f, 1.2f);
        }
    }

    private static void end(MinecraftServer server, Event e) {
        Running r = active.remove(e);
        if (r == null) return;
        r.bar.removeAllPlayers();
        switch (e) {
            case HUEHNER -> discardAll(chickens);
            case HORDE -> discardAll(horde);
            case MOND, RIESEN, ZWERGE -> {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    clearModifiers(p, e);
                    // Falls jemand als Zwerg irgendwo drinsteckt, wo er normal gross nicht hinpasst
                    KrieseTroll.later(p, 10, () -> { if (Schutz.isStuck(p)) Schutz.rescue(p); });
                }
            }
            default -> { }
        }
    }

    static void stopAll(MinecraftServer server) {
        for (Event e : List.copyOf(active.keySet())) end(server, e);
        for (Faller f : fallers) f.display.discard();
        fallers.clear();
        discardAll(chickens);
        discardAll(horde);
    }

    private static void discardAll(List<Mob> mobs) {
        for (Mob m : mobs) {
            if (m.isRemoved()) continue;
            KrieseTroll.poof(m);
            m.discard();
        }
        mobs.clear();
    }

    // ================================================================ Tick

    static void tick(MinecraftServer server) {
        now++;
        tickFallers();
        if (!anyActive()) return;

        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (ServerPlayer p : players) Schutz.protect(p, Schutz.NACHLAUF);

        for (Event e : List.copyOf(active.keySet())) {
            Running r = active.get(e);
            if (now >= r.end) { end(server, e); continue; }
            if (now % 20 == 0) {
                r.bar.setProgress(Math.clamp((r.end - now) / (float) (r.end - r.start), 0f, 1f));
                for (ServerPlayer p : players) r.bar.addPlayer(p);
            }
            for (ServerPlayer p : players) {
                if (p.isSpectator()) continue;
                run(e, p, now - r.start);
            }
        }
        if (now % 20 == 0) {
            chickens.removeIf(Mob::isRemoved);
            horde.removeIf(Mob::isRemoved);
            for (Mob m : horde) chase(m);
        }
    }

    private static void run(Event e, ServerPlayer p, long t) {
        switch (e) {
            case METEORE -> { if (t % 16 == 0) dropBlock(p, true); }
            case TNTREGEN -> { if (t % 6 == 0) dropBlock(p, false); }
            case GEWITTER -> { if (t % 14 == 0) lightningNear(p); }
            case HUEHNER -> { if (t % 10 == 0) chicken(p); }
            case HORDE -> { if (t % 30 == 0) hordeMob(p); }
            case DISCO -> disco(p, t);
            case MOND, RIESEN, ZWERGE -> { if (t % 20 == 0) applyModifiers(p, e); }
        }
    }

    // ================================================================ Groesse und Schwerkraft

    private static void applyModifiers(ServerPlayer p, Event e) {
        switch (e) {
            case MOND -> set(p, Attributes.GRAVITY, id("mond"), -0.8);
            case RIESEN -> {
                // Nur wachsen, wenn Platz ist (sonst steckt man in der Decke)
                AttributeInstance scale = p.getAttribute(Attributes.SCALE);
                if (scale != null && !scale.hasModifier(MOD_ID)) {
                    AABB big = EntityTypes.PLAYER.getDimensions().scale(2.5f).makeBoundingBox(p.position()).move(0, 0.05, 0);
                    if (!p.level().noCollision(p, big)) return;
                }
                set(p, Attributes.SCALE, MOD_ID, 1.5);
                set(p, Attributes.STEP_HEIGHT, MOD_ID, 1.0);
            }
            case ZWERGE -> set(p, Attributes.SCALE, MOD_ID, -0.6);
            default -> { }
        }
    }

    private static void clearModifiers(ServerPlayer p, Event e) {
        if (e == Event.MOND) {
            unset(p, Attributes.GRAVITY, id("mond"));
        } else {
            unset(p, Attributes.SCALE, MOD_ID);
            unset(p, Attributes.STEP_HEIGHT, MOD_ID);
        }
    }

    /** Transient: wird nie gespeichert, ist nach Relog/Neustart also garantiert weg. */
    static void set(ServerPlayer p, Holder<Attribute> attribute, Identifier id, double factor) {
        AttributeInstance a = p.getAttribute(attribute);
        if (a != null && !a.hasModifier(id)) {
            a.addTransientModifier(new AttributeModifier(id, factor, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    static void unset(ServerPlayer p, Holder<Attribute> attribute, Identifier id) {
        AttributeInstance a = p.getAttribute(attribute);
        if (a != null) a.removeModifier(id);
    }

    // ================================================================ Platz in der Naehe suchen

    /** Boden + freie Hoehe darueber. */
    record Column(Vec3 ground, double height) {}

    /** Zufaellige Stelle um den Spieler, auch in Hoehlen und im Nether. {@code null}, wenn dort gerade nichts passt. */
    static Column column(ServerPlayer p, double min, double max) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        ServerLevel level = p.level();
        double angle = rnd.nextDouble(Math.PI * 2), dist = rnd.nextDouble(min, max);
        double x = p.getX() + Math.cos(angle) * dist, z = p.getZ() + Math.sin(angle) * dist;
        BlockPos at = BlockPos.containing(x, p.getY(), z);
        if (!level.hasChunkAt(at)) return null;     // nie Chunks nachladen

        if (level.canSeeSky(p.blockPosition())) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
            if (y <= level.getMinY() || Math.abs(y - p.getY()) > 40) return null;
            return new Column(new Vec3(x, y, z), 30);
        }
        Vec3 mid = new Vec3(x, p.getY() + 1.2, z);
        if (!level.noCollision(new AABB(mid, mid).inflate(0.4))) return null;
        HitResult down = level.clip(new ClipContext(mid, mid.add(0, -15, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        if (down.getType() == HitResult.Type.MISS) return null;
        HitResult up = level.clip(new ClipContext(mid, mid.add(0, 20, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return new Column(down.getLocation(), up.getLocation().y - down.getLocation().y);
    }

    // ================================================================ Meteoriten und TNT (nur Block-Displays)

    private static void dropBlock(ServerPlayer p, boolean meteor) {
        if (fallers.size() >= MAX_FALLERS) return;
        Column c = column(p, 2, 16);
        if (c == null) return;
        ServerLevel level = p.level();
        Display.BlockDisplay d = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.COMMAND);
        if (d == null) return;

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        BlockState state = meteor ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.TNT.defaultBlockState();
        float size = meteor ? 1.5f + rnd.nextFloat() * 1.5f : 0.98f;
        boolean open = c.height() >= 30;
        Vec3 from = c.ground().add(meteor && open ? rnd.nextDouble(-10, 10) : 0, c.height(), meteor && open ? rnd.nextDouble(-10, 10) : 0);
        int ticks = Math.max(8, (int) (c.height() / (meteor ? 1.0 : 0.7)));

        d.setBlockState(state);
        d.setTransformation(new Transformation(new Vector3f(-size / 2, 0, -size / 2), new Quaternionf(),
            new Vector3f(size, size, size), new Quaternionf()));
        d.setPosRotInterpolationDuration(2);
        d.setPos(from.x, from.y, from.z);
        d.addTag(KrieseTroll.TAG);
        if (!level.addFreshEntity(d)) return;
        fallers.add(new Faller(d, level, from, c.ground().subtract(from).scale(1.0 / ticks), ticks, meteor));
    }

    private static void tickFallers() {
        Iterator<Faller> it = fallers.iterator();
        while (it.hasNext()) {
            Faller f = it.next();
            if (f.display.isRemoved()) { it.remove(); continue; }
            f.pos = f.pos.add(f.step);
            f.display.setPos(f.pos.x, f.pos.y, f.pos.z);
            if (f.meteor) f.level.sendParticles(ParticleTypes.FLAME, f.pos.x, f.pos.y + 1, f.pos.z, 4, 0.4, 0.4, 0.4, 0.02);
            if (--f.ticksLeft > 0) continue;
            impact(f);
            f.display.discard();
            it.remove();
        }
    }

    private static void impact(Faller f) {
        Vec3 at = f.pos;
        f.level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, f.meteor ? 4 : 1, 0.8, 0.4, 0.8, 0);
        if (f.meteor) f.level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.5, at.z, 12, 0.5, 0.2, 0.5, 0);
        f.level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, f.meteor ? 1.5f : 0.6f, f.meteor ? 0.7f : 1.1f);
        if (!f.meteor) return;
        for (ServerPlayer p : f.level.players()) {
            if (p.isSpectator() || p.getAbilities().flying || p.distanceToSqr(at) > 16) continue;
            Vec3 away = p.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.6);
            Schutz.push(p, new Vec3(away.x, 0.8, away.z));
        }
    }

    // ================================================================ Gewitter

    private static void lightningNear(ServerPlayer p) {
        Column c = column(p, 3, 20);
        if (c != null) lightning(p.level(), c.ground());
    }

    /** Blitz nur als Optik. Das Mixin sorgt dafuer, dass auch Kupfer und Blitzableiter nichts merken. */
    static boolean lightning(ServerLevel level, Vec3 at) {
        LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.COMMAND);
        if (bolt == null) return false;
        bolt.setPos(at.x, at.y, at.z);
        bolt.setVisualOnly(true);
        bolt.addTag(KrieseTroll.TAG);
        return level.addFreshEntity(bolt);
    }

    // ================================================================ Huehner und Horde

    static <T extends Mob> T mob(EntityType<T> type, ServerLevel level, Vec3 at) {
        T m = type.create(level, EntitySpawnReason.COMMAND);
        if (m == null) return null;
        m.setPos(at.x, at.y, at.z);
        m.setYRot(ThreadLocalRandom.current().nextFloat() * 360f);
        m.setCanPickUpLoot(false);
        m.setPersistenceRequired();
        m.addTag(KrieseTroll.TAG);
        return m;
    }

    private static void chicken(ServerPlayer p) {
        if (chickens.size() >= MAX_CHICKENS) return;
        Column c = column(p, 1, 12);
        if (c == null) return;
        Mob m = mob(EntityTypes.CHICKEN, p.level(), c.ground().add(0, Math.max(0, Math.min(c.height(), 18) - 1.5), 0));
        if (m == null || !p.level().addFreshEntity(m)) return;
        chickens.add(m);
        KrieseTroll.removeLater(m, 300);
    }

    private static void hordeMob(ServerPlayer p) {
        if (horde.size() >= MAX_HORDE) return;
        Column c = column(p, 5, 12);
        if (c == null) return;
        Husk m = mob(EntityTypes.HUSK, p.level(), c.ground().add(0, 0.05, 0));
        if (m == null) return;
        m.setBaby(true);
        if (!p.level().addFreshEntity(m)) return;
        KrieseTroll.poof(m);
        horde.add(m);
        chase(m);
    }

    /** Immer Spieler jagen, nie Dorfbewohner. */
    static void chase(Mob m) {
        ServerPlayer best = null;
        double bestDist = 64 * 64;
        for (ServerPlayer p : ((ServerLevel) m.level()).players()) {
            double d = p.distanceToSqr(m);
            if (!p.isSpectator() && !p.isCreative() && d < bestDist) { best = p; bestDist = d; }
        }
        m.setTarget(best);
    }

    // ================================================================ Disco

    private static void disco(ServerPlayer p, long t) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        ServerLevel level = p.level();
        if (t % 4 == 0) {
            DustParticleOptions dust = new DustParticleOptions(COLORS[rnd.nextInt(COLORS.length)], 2f);
            level.sendParticles(dust, p.getX(), p.getY() + 1.5, p.getZ(), 25, 3, 1.5, 3, 0);
        }
        if (t % 40 == 0) p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false, false));
        if (t % 10 == 0) level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BASS, SoundSource.RECORDS, 0.8f, 0.7f);
        if (t % 5 == 0) {
            int[] notes = {0, 3, 5, 7, 10, 12};
            float pitch = (float) Math.pow(2, (notes[rnd.nextInt(notes.length)] - 6) / 12.0);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_PLING, SoundSource.RECORDS, 0.6f, pitch);
        }
    }
}
