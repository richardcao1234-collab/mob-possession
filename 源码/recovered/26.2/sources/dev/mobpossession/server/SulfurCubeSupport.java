package dev.mobpossession.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.cubemob.SulfurCube;
import net.minecraft.world.item.ItemStack;

public final class SulfurCubeSupport {
   private SulfurCubeSupport() {
   }

   public static int usePrimary(Mob var0, ServerPlayer var1) {
      if (var0 instanceof SulfurCube var2) {
         ItemStack var3 = var1.getMainHandItem();
         if (var3.isEmpty() || !var2.isEquippableInSlot(var3, EquipmentSlot.BODY)) {
            return 5;
         }

         if (!var2.equipItem(var3)) {
            return 5;
         }

         var3.consume(1, var1);
         return 10;
      } else {
         return 0;
      }
   }

   public static int useSecondary(Mob var0, ServerPlayer var1) {
      if (var0 instanceof SulfurCube var2) {
         if (var2.readyForShearing() && var2.level() instanceof ServerLevel var3) {
            var2.shear(var3, SoundSource.PLAYERS, ItemStack.EMPTY);
            return 20;
         } else {
            return 5;
         }
      } else {
         return 0;
      }
   }
}
