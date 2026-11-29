package dev.mobpossession.server;

import dev.mobpossession.mixin.SkeletonInvoker;
import net.minecraft.class_1268;
import net.minecraft.class_1308;
import net.minecraft.class_1547;
import net.minecraft.class_1665;
import net.minecraft.class_1675;
import net.minecraft.class_1799;
import net.minecraft.class_1802;
import net.minecraft.class_243;
import net.minecraft.class_3218;

public final class SkeletonAimSupport {
   private SkeletonAimSupport() {
   }

   public static int use(class_1308 var0) {
      if (var0 instanceof class_1547 var1) {
         return var1.method_37908() instanceof class_3218 var3 ? shoot(var1, var3) : 0;
      } else {
         return 0;
      }
   }

   private static int shoot(class_1547 var0, class_3218 var1) {
      class_1268 var2 = class_1675.method_18812(var0, class_1802.field_8102);
      class_1799 var3 = var0.method_5998(var2);
      class_1799 var4 = var0.method_18808(var3);
      class_1665 var5 = ((SkeletonInvoker)var0).mobPossession$getArrow(var4, 1.0F, var3);
      class_243 var6 = var0.method_5828(1.0F).method_1029();
      var5.method_7485(var6.field_1352, var6.field_1351, var6.field_1350, 1.6F, 0.0F);
      var1.method_8649(var5);
      return 20;
   }
}
