package de.smp.kriesetroll;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.function.Function;

import static de.smp.kriesetroll.KrieseTroll.msg;

/**
 * /troll <spieler> zurueck              1 Block nach hinten teleportieren
 * /troll <spieler> jockey               Chicken-Jockey-Jumpscare (1,5 s, harmlos)
 * /troll <spieler> tausch               zwei zufaellige Items im Inventar vertauschen
 * /troll <spieler> helm                 Helm ins Inventar legen
 * /troll <spieler> drop                 zufaelliges Item droppen (nur im Stehen vor einer Wand)
 * /troll <spieler> effekt [name]        Troll-Effekt (zufaellig oder gezielt)
 * /troll <spieler> creeper|enderman|hoehle   Geraeusch nur fuer das Opfer
 * /troll <spieler> tnt                  Fake-TNT, verschwindet vor der Explosion
 * /troll <spieler> blitz                Blitz ohne Schaden/Feuer hinter dem Spieler
 * /troll <spieler> dreh|hops|wackeln    umdrehen, kleiner Hopser, Kamera wackelt
 * /troll <spieler> fakeop               falsche "Made ... a server operator"-Meldung
 * /troll <spieler> hotbar               Hotbar mischen
 * /troll <spieler> zufall               irgendein Troll, der gerade moeglich ist
 *
 * <spieler> darf auch ein Selektor sein, z. B. @a. Rueckmeldung bekommt nur der Admin.
 */
final class TrollCommands {

    private TrollCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("troll")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .then(Commands.argument("spieler", EntityArgument.players())
                .then(action("zurueck", Trolls::pushBack))
                .then(action("jockey", Trolls::chickenJockey))
                .then(action("tausch", Trolls::swapItems))
                .then(action("helm", Trolls::removeHelmet))
                .then(action("drop", Trolls::dropItem))
                .then(action("creeper", MoreTrolls::creeper))
                .then(action("enderman", MoreTrolls::enderman))
                .then(action("hoehle", MoreTrolls::cave))
                .then(action("tnt", MoreTrolls::fakeTnt))
                .then(action("blitz", MoreTrolls::lightning))
                .then(action("dreh", MoreTrolls::turnAround))
                .then(action("hops", MoreTrolls::hop))
                .then(action("wackeln", MoreTrolls::shake))
                .then(action("fakeop", MoreTrolls::fakeOp))
                .then(action("hotbar", MoreTrolls::shuffleHotbar))
                .then(Commands.literal("effekt")
                    .executes(c -> run(c, "effekt", p -> Trolls.effect(p, null)))
                    .then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Trolls.EFFECTS.keySet(), b))
                        .executes(c -> {
                            String name = StringArgumentType.getString(c, "name");
                            return run(c, "effekt " + name, p -> Trolls.effect(p, name));
                        })))
                .then(Commands.literal("zufall").executes(TrollCommands::random))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> action(String name, Function<ServerPlayer, String> troll) {
        return Commands.literal(name).executes(c -> run(c, name, troll));
    }

    /** Fuehrt den Troll fuer alle Ziele aus und meldet dem Admin, was geklappt hat. */
    private static int run(CommandContext<CommandSourceStack> c, String label, Function<ServerPlayer, String> troll)
            throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(c, "spieler");
        int ok = 0;
        for (ServerPlayer p : targets) {
            String name = p.getName().getString();
            String error = troll.apply(p);
            if (error == null) {
                ok++;
                c.getSource().sendSuccess(() -> msg("§a" + label + " §7-> §f" + name), false);
                KrieseTroll.LOG.info("{} trollt {} ({})", c.getSource().getTextName(), name, label);
            } else {
                c.getSource().sendFailure(msg("§c" + label + " bei §f" + name + "§c nicht moeglich: §7" + error));
            }
        }
        return ok;
    }

    private static int random(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int ok = 0;
        for (ServerPlayer p : EntityArgument.getPlayers(c, "spieler")) {
            String name = p.getName().getString();
            Trolls.Action done = Trolls.random(p);
            if (done != null) {
                ok++;
                c.getSource().sendSuccess(() -> msg("§a" + done.id + " §7(zufall) -> §f" + name), false);
                KrieseTroll.LOG.info("{} trollt {} (zufall: {})", c.getSource().getTextName(), name, done.id);
            } else {
                c.getSource().sendFailure(msg("§cBei §f" + name + "§c ist gerade kein Troll moeglich."));
            }
        }
        return ok;
    }
}
