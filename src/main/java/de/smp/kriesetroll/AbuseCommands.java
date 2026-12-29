package de.smp.kriesetroll;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntBiFunction;

import static de.smp.kriesetroll.KrieseTroll.msg;

/**
 * /abuse &lt;event&gt; [sekunden]            meteore, tntregen, gewitter, huehner, horde, disco, mond, riesen, zwerge
 * /abuse chaos [sekunden]              drei zufaellige Events gleichzeitig
 * /abuse boss zombie|spinne|huhn [spieler]
 * /abuse kraft blitz|werfen|greifen|aus
 * /abuse schleudern &lt;spieler&gt;
 * /abuse stop
 */
final class AbuseCommands {

    private static final int DEFAULT_SECONDS = 45;
    private static final int BOSS_SECONDS = 240;

    private AbuseCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("abuse").requires(Owner::allowed);

        for (AbuseEvents.Event e : AbuseEvents.Event.values()) {
            root.then(timed(e.id, (c, s) -> startEvent(c, e, s)));
        }
        root.then(timed("chaos", AbuseCommands::chaos));

        LiteralArgumentBuilder<CommandSourceStack> boss = Commands.literal("boss");
        for (AbuseBoss.Kind k : AbuseBoss.Kind.values()) {
            boss.then(Commands.literal(k.id)
                .executes(c -> boss(c, c.getSource().getPlayerOrException(), k))
                .then(Commands.argument("spieler", EntityArgument.player())
                    .executes(c -> boss(c, EntityArgument.getPlayer(c, "spieler"), k))));
        }
        root.then(boss);

        LiteralArgumentBuilder<CommandSourceStack> kraft = Commands.literal("kraft");
        for (AbuseKraft.Kraft k : AbuseKraft.Kraft.values()) {
            kraft.then(Commands.literal(k.name().toLowerCase(Locale.ROOT)).executes(c -> {
                AbuseKraft.setMode(c.getSource().getPlayerOrException(), k);
                return ok(c, "Kraft §a" + k.name().toLowerCase(Locale.ROOT) + "§7: Lohenrute in die Hand nehmen und Rechtsklick");
            }));
        }
        kraft.then(Commands.literal("aus").executes(c -> {
            AbuseKraft.setMode(c.getSource().getPlayerOrException(), null);
            return ok(c, "Kraft aus");
        }));
        root.then(kraft);

        root.then(Commands.literal("schleudern").then(Commands.argument("spieler", EntityArgument.players()).executes(c -> {
            var targets = EntityArgument.getPlayers(c, "spieler");
            for (ServerPlayer p : targets) AbuseKraft.launch(p);
            ok(c, targets.size() + " Spieler geschleudert");
            return targets.size();
        })));

        root.then(Commands.literal("stop").executes(c -> {
            AbuseEvents.stopAll(c.getSource().getServer());
            AbuseBoss.stop();
            AbuseKraft.releaseAll();
            return ok(c, "Alles gestoppt");
        }));
        d.register(root);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> timed(String name, ToIntBiFunction<CommandContext<CommandSourceStack>, Integer> run) {
        return Commands.literal(name)
            .executes(c -> run.applyAsInt(c, DEFAULT_SECONDS))
            .then(Commands.argument("sekunden", IntegerArgumentType.integer(5, 600))
                .executes(c -> run.applyAsInt(c, IntegerArgumentType.getInteger(c, "sekunden"))));
    }

    private static int startEvent(CommandContext<CommandSourceStack> c, AbuseEvents.Event e, int seconds) {
        String error = AbuseEvents.start(c.getSource().getServer(), e, seconds);
        if (error != null) return fail(c, e.id + " nicht moeglich: " + error);
        return ok(c, "§a" + e.id + " §7laeuft fuer " + seconds + " s");
    }

    private static int chaos(CommandContext<CommandSourceStack> c, int seconds) {
        List<AbuseEvents.Event> all = new ArrayList<>(List.of(AbuseEvents.Event.values()));
        Collections.shuffle(all);
        // Riesen und Zwerge schliessen sich aus
        all.remove(all.indexOf(AbuseEvents.Event.RIESEN) < all.indexOf(AbuseEvents.Event.ZWERGE)
            ? AbuseEvents.Event.ZWERGE : AbuseEvents.Event.RIESEN);
        int n = 0;
        for (int i = 0; i < 3; i++) n += startEvent(c, all.get(i), seconds);
        return n;
    }

    private static int boss(CommandContext<CommandSourceStack> c, ServerPlayer near, AbuseBoss.Kind k) throws CommandSyntaxException {
        String error = AbuseBoss.start(c.getSource().getServer(), near, k, BOSS_SECONDS);
        if (error != null) return fail(c, "Boss nicht moeglich: " + error);
        return ok(c, "§a" + k.id + " §7ist da");
    }

    private static int ok(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> msg("§7" + text), false);
        KrieseTroll.LOG.info("{}: /{}", c.getSource().getTextName(), c.getInput());
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendFailure(msg("§c" + text));
        return 0;
    }
}
