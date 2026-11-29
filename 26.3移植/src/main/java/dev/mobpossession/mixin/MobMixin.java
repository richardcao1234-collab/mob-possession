package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class MobMixin {
   @Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
   private void mobPossession$keepPossessedMobLoaded(CallbackInfo var1) {
      if (PossessionManager.INSTANCE.isPossessed((Mob)(Object)this)) {
         var1.cancel();
      }
   }
}
