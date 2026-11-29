package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.class_1308;
import net.minecraft.class_1550;
import net.minecraft.class_3218;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(class_1308.class)
abstract class MobMixin {
   @Shadow
   protected abstract void method_5958(class_3218 level);

   @Inject(method = "method_6023", at = @At("HEAD"), cancellable = true)
   private void mobPossession$applyPlayerInputAfterAi(CallbackInfo callback) {
      class_1308 mob = (class_1308)(Object)this;
      if (PossessionManager.INSTANCE.isPossessed(mob)) {
         if (mob instanceof class_1550 && mob.method_73183() instanceof class_3218 level) {
            // Maintain the native home and mining fatigue without ticking autonomous goals.
            this.method_5958(level);
         }
         PossessionManager.INSTANCE.applyControl(mob);
         callback.cancel();
      }
   }

   @Inject(method = "method_5982", at = @At("HEAD"), cancellable = true)
   private void mobPossession$keepPossessedMobLoaded(CallbackInfo callback) {
      if (PossessionManager.INSTANCE.isPossessed((class_1308)(Object)this)) {
         callback.cancel();
      }
   }
}
