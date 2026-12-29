package de.smp.kriesetroll.mixin;

import de.smp.kriesetroll.AbuseHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TurtleEggBlock.class)
abstract class TurtleEggBlockMixin {
    @Inject(method = "destroyEgg", at = @At("HEAD"), cancellable = true)
    private void kriesetroll$keepEggs(Level level, BlockState state, BlockPos pos, Entity entity, int chance, CallbackInfo ci) {
        if (AbuseHooks.isHarmless(entity)) ci.cancel();
    }
}
