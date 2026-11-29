package dev.mobpossession.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Gui.class)
abstract class PossessionCrosshairMixin {
   @Shadow
   @Final
   private Minecraft minecraft;

   @Inject(method = "canRenderCrosshairForSpectator", at = @At("HEAD"), cancellable = true)
   private void mobPossession$showCrosshair(HitResult var1, CallbackInfoReturnable<Boolean> var2) {
      if (this.minecraft.player != null && this.minecraft.player.getVehicle() != null && this.minecraft.getCameraEntity() == this.minecraft.player.getVehicle()
         )
       {
         var2.setReturnValue(true);
      }
   }
}
