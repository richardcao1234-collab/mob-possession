package dev.mobpossession.server;

import dev.mobpossession.mixin.GuardianInvoker;
import net.minecraft.class_1267;
import net.minecraft.class_1309;
import net.minecraft.class_1550;
import net.minecraft.class_1577;
import net.minecraft.class_1657;
import net.minecraft.class_3218;
import net.minecraft.class_3222;

final class GuardianBeam {
   static final double RANGE = 64.0;
   private static final int WINDUP_TICKS = 10;
   private final class_1577 guardian;
   private final class_1309 target;
   private final class_3222 controller;
   private final class_3218 level;
   private int ticks;

   private GuardianBeam(class_1577 guardian, class_1309 target, class_3222 controller, class_3218 level) {
      this.guardian = guardian;
      this.target = target;
      this.controller = controller;
      this.level = level;
   }

   static GuardianBeam start(class_1577 guardian, class_1309 target, class_3222 controller) {
      if (target == null || !(guardian.method_37908() instanceof class_3218 level)) {
         return null;
      }

      GuardianBeam beam = new GuardianBeam(guardian, target, controller, level);
      return beam.canContinue() ? beam : null;
   }

   int chargeTicks() {
      return WINDUP_TICKS + guardian.method_7055();
   }

   boolean tick() {
      if (!canContinue()) {
         stop();
         return false;
      }

      ticks++;
      if (ticks == WINDUP_TICKS) {
         setActiveTarget(guardian, target.method_5628());
         if (!guardian.method_5701()) {
            level.method_8421(guardian, (byte)21);
         }
      }
      if (ticks < chargeTicks()) {
         return true;
      }

      float magicDamage = 1.0F;
      if (level.method_8407() == class_1267.field_5807) {
         magicDamage += 2.0F;
      }
      if (guardian instanceof class_1550) {
         magicDamage += 2.0F;
      }
      target.method_64397(level, guardian.method_48923().method_48815(guardian, guardian), magicDamage);
      guardian.method_6121(level, target);
      stop();
      return false;
   }

   private boolean canContinue() {
      return guardian.method_5805()
         && !guardian.method_31481()
         && guardian.method_37908() == level
         && target != controller
         && target.method_5805()
         && !target.method_31481()
         && target.method_37908() == level
         && target.method_33190()
         && target.method_5732()
         && guardian.method_18395(target)
         && !guardian.method_5722(target)
         && guardian.method_5858(target) <= RANGE * RANGE
         && guardian.method_6057(target)
         && (!(target instanceof class_1657 player) || controller.method_7256(player));
   }

   private static void setActiveTarget(class_1577 guardian, int entityId) {
      ((GuardianInvoker)guardian).mobPossession$setActiveAttackTarget(entityId);
   }

   static void clearOnCapture(class_1309 target) {
      if (target instanceof class_1577 guardian) {
         setActiveTarget(guardian, 0);
      }
   }

   void stop() {
      setActiveTarget(guardian, 0);
   }
}
