package de.smp.kriesetroll.mixin;

import de.smp.kriesetroll.AbuseHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Felder werden bei Events nicht zertrampelt. */
@Mixin(FarmlandBlock.class)
abstract class FarmlandBlockMixin {
    @Inject(method = "fallOn", at = @At("HEAD"), cancellable = true)
    private void kriesetroll$noTrample(Level level, BlockState state, BlockPos pos, Entity entity, double distance, CallbackInfo ci) {
        if (AbuseHooks.isHarmless(entity)) ci.cancel();
    }
}
