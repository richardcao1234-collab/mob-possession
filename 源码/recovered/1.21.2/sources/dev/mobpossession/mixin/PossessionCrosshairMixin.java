package dev.mobpossession.mixin;

import net.minecraft.class_239;
import net.minecraft.class_310;
import net.minecraft.class_329;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(class_329.class)
abstract class PossessionCrosshairMixin {
   @Shadow
   @Final
   private class_310 field_2035;

   @Inject(method = "method_17534", at = @At("HEAD"), cancellable = true)
   private void mobPossession$showCrosshair(class_239 var1, CallbackInfoReturnable<Boolean> var2) {
      if (this.field_2035.field_1724 != null
         && this.field_2035.field_1724.method_5854() != null
         && this.field_2035.method_1560() == this.field_2035.field_1724.method_5854()) {
         var2.setReturnValue(true);
      }
   }
}
