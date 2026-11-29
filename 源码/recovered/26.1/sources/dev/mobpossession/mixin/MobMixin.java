package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.ElderGuardian;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class MobMixin {
   @Shadow
   protected abstract void customServerAiStep(ServerLevel level);

   @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
   private void mobPossession$applyPlayerInputAfterAi(CallbackInfo var1) {
      Mob mob = (Mob)(Object)this;
      if (PossessionManager.INSTANCE.isPossessed(mob)) {
         if (mob instanceof ElderGuardian && mob.level() instanceof ServerLevel level) {
            // Maintain the native home and mining fatigue without ticking autonomous goals.
            this.customServerAiStep(level);
         }
         PossessionManager.INSTANCE.applyControl(mob);
         var1.cancel();
      }
   }

   @Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
   private void mobPossession$keepPossessedMobLoaded(CallbackInfo callback) {
      if (PossessionManager.INSTANCE.isPossessed((Mob)(Object)this)) {
         callback.cancel();
      }
   }
}
