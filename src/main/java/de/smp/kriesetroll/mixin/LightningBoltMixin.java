package de.smp.kriesetroll.mixin;

import de.smp.kriesetroll.AbuseHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Auch ein "visualOnly"-Blitz entrostet Kupfer und loest Blitzableiter aus.
 * Darum "trifft" unser Blitz eine Stelle weit ausserhalb der Welt.
 */
@Mixin(LightningBolt.class)
abstract class LightningBoltMixin {
    @Inject(method = "getStrikePosition", at = @At("HEAD"), cancellable = true)
    private void kriesetroll$hitNothing(CallbackInfoReturnable<BlockPos> cir) {
        Entity self = (Entity) (Object) this;
        if (AbuseHooks.isOurs(self)) cir.setReturnValue(self.blockPosition().atY(self.level().getMinY() - 64));
    }
}
