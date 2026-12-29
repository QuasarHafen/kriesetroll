package de.smp.kriesetroll.mixin;

import de.smp.kriesetroll.AbuseHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Waehrend eines Events verlieren Waffen und Ruestung keine Haltbarkeit. */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {
    @Inject(method = "processDurabilityChange", at = @At("HEAD"), cancellable = true)
    private void kriesetroll$keepDurability(int amount, ServerLevel level, ServerPlayer player, CallbackInfoReturnable<Integer> cir) {
        if (amount > 0 && AbuseHooks.isProtected(player)) cir.setReturnValue(0);
    }
}
