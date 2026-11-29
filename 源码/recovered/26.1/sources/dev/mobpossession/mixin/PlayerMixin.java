package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin {
   @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
   private void mobPossession$keepCameraWhileDescending(CallbackInfoReturnable<Boolean> callback) {
      if ((Object)this instanceof ServerPlayer player && PossessionManager.INSTANCE.isPossessing(player)) {
         callback.setReturnValue(false);
      }
   }
}
