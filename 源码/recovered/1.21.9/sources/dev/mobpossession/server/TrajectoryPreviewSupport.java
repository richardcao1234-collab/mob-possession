package dev.mobpossession.server;

import net.minecraft.class_1308;
import net.minecraft.class_1510;
import net.minecraft.class_1528;
import net.minecraft.class_1545;
import net.minecraft.class_1547;
import net.minecraft.class_1571;
import net.minecraft.class_1603;
import net.minecraft.class_2398;
import net.minecraft.class_243;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraft.class_8949;

public final class TrajectoryPreviewSupport {
   private TrajectoryPreviewSupport() {
   }

   public static void show(class_1308 var0, class_3222 var1) {
   }

   private static void draw(class_1308 var0, class_3222 var1, class_3218 var2) {
      boolean var3 = var0 instanceof class_1547
         || var0 instanceof class_1603
            && !(var0 instanceof class_1545)
            && !(var0 instanceof class_1571)
            && !(var0 instanceof class_8949)
            && !(var0 instanceof class_1510)
            && !(var0 instanceof class_1528);
      boolean var4 = var0 instanceof class_1545
         || var0 instanceof class_1571
         || var0 instanceof class_8949
         || var0 instanceof class_1510
         || var0 instanceof class_1528;
      if (var3 || var4) {
         class_243 var5 = var0.method_5828(1.0F).method_1029();
         class_243 var6 = var0.method_33571().method_1019(var5.method_1021(1.1));
         class_243 var7 = var5.method_1021(var3 ? 1.6 : 1.0);

         for (int var8 = 0; var8 < 16; var8++) {
            var6 = var6.method_1019(var7.method_1021(0.5));
            var2.method_14166(var1, class_2398.field_11207, false, true, var6.field_1352, var6.field_1351, var6.field_1350, 1, 0.0, 0.0, 0.0, 0.0);
            if (var3) {
               var7 = var7.method_18805(0.995, 0.995, 0.995).method_1031(0.0, -0.025, 0.0);
            }
         }
      }
   }
}
