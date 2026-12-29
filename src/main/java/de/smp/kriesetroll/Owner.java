package de.smp.kriesetroll;

import net.fabricmc.loader.api.FabricLoader;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Wer darf /abuse? Mit LuckPerms nur die Gruppe "owner", ohne LuckPerms nur OP-Level 4.
 * Die Server-Konsole darf immer. Waehrend einer {@link AbuseRunde} duerfen alle mitmachen.
 */
final class Owner {

    static final String GROUP = "owner";
    private static final boolean LUCKPERMS = FabricLoader.getInstance().isModLoaded("luckperms");

    private Owner() {}

    static boolean allowed(CommandSourceStack source) {
        if (source.getEntity() == null) {
            // Konsole hat Level 4, Befehlsbloecke und Datapacks nur Level 2
            return Commands.<CommandSourceStack>hasPermission(Commands.LEVEL_OWNERS).test(source);
        }
        return source.getPlayer() != null && isOwner(source.getPlayer());
    }

    static boolean isOwner(ServerPlayer p) {
        if (LUCKPERMS) return LuckPermsCheck.isOwner(p.getUUID());
        return Commands.<CommandSourceStack>hasPermission(Commands.LEVEL_OWNERS).test(p.createCommandSourceStack());
    }

    /** Owner immer, alle anderen nur waehrend einer Admin-Abuse-Runde. */
    static boolean mayUse(CommandSourceStack source) {
        return allowed(source) || (source.getPlayer() != null && AbuseRunde.isOpen());
    }

    static boolean mayUse(ServerPlayer p) {
        return AbuseRunde.isOpen() || isOwner(p);
    }

    /** Eigene Klasse, damit ohne LuckPerms nichts davon geladen wird. */
    private static final class LuckPermsCheck {
        static boolean isOwner(UUID id) {
            try {
                User user = LuckPermsProvider.get().getUserManager().getUser(id);
                return user != null && user.getInheritedGroups(user.getQueryOptions()).stream()
                    .anyMatch(g -> g.getName().equalsIgnoreCase(GROUP));
            } catch (IllegalStateException notReady) {
                return false;       // im Zweifel nein
            }
        }
    }
}
