package de.smp.kriesetroll.mixin;

import de.smp.kriesetroll.AbuseHooks;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin {

    /** Unsere Entities landen nie auf der Festplatte, auch nicht bei Absturz oder Chunk-Unload. */
    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void kriesetroll$neverSave(CallbackInfoReturnable<Boolean> cir) {
        if (AbuseHooks.isOurs((Entity) (Object) this)) cir.setReturnValue(false);
    }

    /** ... gehen nicht durch Portale ... */
    @Inject(method = "setAsInsidePortal", at = @At("HEAD"), cancellable = true)
    private void kriesetroll$noPortal(CallbackInfo ci) {
        if (AbuseHooks.isOurs((Entity) (Object) this)) ci.cancel();
    }

    /** ... und schieben keine Tiere oder Dorfbewohner weg. */
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void kriesetroll$noPush(Entity other, CallbackInfo ci) {
        if (AbuseHooks.isOurs((Entity) (Object) this) || AbuseHooks.isOurs(other)) ci.cancel();
    }
}
