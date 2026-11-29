package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.cubemob.SulfurCube;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class PossessedMobAiMixin {
   @Shadow
   protected abstract void customServerAiStep(ServerLevel level);

   @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
   private void mobPossession$pauseAiWhilePossessed(CallbackInfo var1) {
      Mob var2 = (Mob)(Object)this;
      if (PossessionManager.INSTANCE.isPossessed(var2)) {
         var2.setTarget(null);
         var2.getNavigation().stop();
         if ((var2 instanceof ElderGuardian || var2 instanceof SulfurCube) && var2.level() instanceof ServerLevel level) {
            // These hooks maintain the native curse, home and material timers without ticking goals or Brain.
            this.customServerAiStep(level);
         }
         PossessionManager.INSTANCE.applyControl(var2);
         var1.cancel();
      }
   }
}
