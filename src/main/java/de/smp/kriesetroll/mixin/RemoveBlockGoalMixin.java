package de.smp.kriesetroll.mixin;

import de.smp.kriesetroll.AbuseHooks;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.RemoveBlockGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zombies suchen sonst gezielt nach Schildkroeteneiern. */
@Mixin(RemoveBlockGoal.class)
abstract class RemoveBlockGoalMixin {
    @Shadow @Final private Mob removerMob;

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void kriesetroll$never(CallbackInfoReturnable<Boolean> cir) {
        if (AbuseHooks.isOurs(removerMob)) cir.setReturnValue(false);
    }
}
