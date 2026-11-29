package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class MobMixin {
   @Inject(method = "serverAiStep", at = @At("TAIL"))
   private void mobPossession$applyPlayerInputAfterAi(CallbackInfo var1) {
   }

   @Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
   private void mobPossession$keepPossessedMobLoaded(CallbackInfo callback) {
      if (PossessionManager.INSTANCE.isPossessed((Mob)(Object)this)) {
         callback.cancel();
      }
   }
}
