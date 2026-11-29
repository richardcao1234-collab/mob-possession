package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.class_1657;
import net.minecraft.class_3222;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(class_1657.class)
abstract class PlayerMixin {
   @Inject(method = "method_21824", at = @At("HEAD"), cancellable = true)
   private void mobPossession$keepCameraWhileDescending(CallbackInfoReturnable<Boolean> callback) {
      if ((Object)this instanceof class_3222 player && PossessionManager.INSTANCE.isPossessing(player)) {
         callback.setReturnValue(false);
      }
   }
}
