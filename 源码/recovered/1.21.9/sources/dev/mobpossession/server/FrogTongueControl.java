package dev.mobpossession.server;

import net.minecraft.class_1297.class_5529;
import net.minecraft.class_1309;
import net.minecraft.class_3218;
import net.minecraft.class_3417;
import net.minecraft.class_3419;
import net.minecraft.class_4050;
import net.minecraft.class_4140;
import net.minecraft.class_7102;
import net.minecraft.class_7108;

final class FrogTongueControl {
   static final double RANGE = 1.75;

   private final class_7102 frog;
   private class_1309 prey;
   private int elapsedTicks;

   FrogTongueControl(class_7102 frog) {
      this.frog = frog;
   }

   boolean isActive() {
      return prey != null;
   }

   int start(class_1309 candidate) {
      if (!(frog.method_73183() instanceof class_3218 level)
         || prey != null
         || frog.method_18376() != class_4050.field_18076
         || !availablePrey(candidate)
         || frog.method_5858(candidate) >= RANGE * RANGE) {
         return 5;
      }

      prey = candidate;
      elapsedTicks = 0;
      frog.method_41352(candidate);
      frog.method_18380(class_4050.field_37423);
      level.method_43129(null, frog, class_3417.field_37320, class_3419.field_15254, 2.0F, 1.0F);
      candidate.method_18799(candidate.method_73189().method_1035(frog.method_73189()).method_1029().method_1021(0.75));
      return 40;
   }

   void tick() {
      if (prey == null) {
         return;
      }

      if (!(frog.method_73183() instanceof class_3218 level) || frog.method_18376() != class_4050.field_37423) {
         stop();
         return;
      }

      elapsedTicks++;
      if (elapsedTicks <= class_7108.field_38414 + 1 && !availablePrey(prey)) {
         stop();
      } else if (elapsedTicks == class_7108.field_38414 + 1) {
         level.method_43129(null, frog, class_3417.field_37315, class_3419.field_15254, 2.0F, 1.0F);
         frog.method_6121(level, prey);
         if (!prey.method_5805()) {
            prey.method_5650(class_5529.field_26998);
         }
      } else if (elapsedTicks >= class_7108.field_37480 + 1) {
         stop();
      }
   }

   static void clearOnCapture(class_1309 target) {
      if (target instanceof class_7102 frog) {
         frog.method_18868().method_18875(class_4140.field_22355);
         frog.method_41359();
         class_4050 pose = frog.method_18376();
         if (pose == class_4050.field_37423 || pose == class_4050.field_37422) {
            frog.method_18380(class_4050.field_18076);
         }
      }
   }

   private static void clearTongue(class_7102 frog) {
      frog.method_41359();
      if (frog.method_18376() == class_4050.field_37423) {
         frog.method_18380(class_4050.field_18076);
      }
   }

   void stop() {
      if (prey != null) {
         prey = null;
         clearTongue(frog);
      }
   }

   private boolean availablePrey(class_1309 candidate) {
      return candidate != null
         && candidate.method_5805()
         && candidate.method_73183() == frog.method_73183()
         && class_7102.method_41358(candidate)
         && frog.method_6057(candidate);
   }
}
