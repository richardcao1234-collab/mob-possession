package dev.mobpossession.server;

import dev.mobpossession.mixin.NautilusInvoker;
import dev.mobpossession.mixin.RavagerInvoker;
import dev.mobpossession.mixin.ShulkerInvoker;
import net.minecraft.class_12116;
import net.minecraft.class_1293;
import net.minecraft.class_1294;
import net.minecraft.class_1297;
import net.minecraft.class_1299;
import net.minecraft.class_1308;
import net.minecraft.class_1309;
import net.minecraft.class_1454;
import net.minecraft.class_1510;
import net.minecraft.class_1528;
import net.minecraft.class_1545;
import net.minecraft.class_1560;
import net.minecraft.class_1564;
import net.minecraft.class_1571;
import net.minecraft.class_1581;
import net.minecraft.class_1584;
import net.minecraft.class_1593;
import net.minecraft.class_1606;
import net.minecraft.class_1614;
import net.minecraft.class_1634;
import net.minecraft.class_1669;
import net.minecraft.class_1670;
import net.minecraft.class_1674;
import net.minecraft.class_1675;
import net.minecraft.class_1676;
import net.minecraft.class_1677;
import net.minecraft.class_1678;
import net.minecraft.class_1687;
import net.minecraft.class_1799;
import net.minecraft.class_1928;
import net.minecraft.class_2338;
import net.minecraft.class_2350;
import net.minecraft.class_2384;
import net.minecraft.class_2398;
import net.minecraft.class_243;
import net.minecraft.class_2680;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraft.class_3417;
import net.minecraft.class_3730;
import net.minecraft.class_3959;
import net.minecraft.class_3965;
import net.minecraft.class_3966;
import net.minecraft.class_5134;
import net.minecraft.class_6053;
import net.minecraft.class_7260;
import net.minecraft.class_7689;
import net.minecraft.class_7923;
import net.minecraft.class_8949;
import net.minecraft.class_9069;
import net.minecraft.class_9238;
import net.minecraft.class_2338.class_2339;
import net.minecraft.class_239.class_240;
import net.minecraft.class_3959.class_242;
import net.minecraft.class_3959.class_3960;

public final class SpecialMobAbilities {
   private SpecialMobAbilities() {
   }

   public static int use(class_1308 mob, class_3222 controller) {
      if (mob.method_73183() instanceof class_3218 level) {
         if (mob instanceof class_9069 armadillo) {
            if (armadillo.method_55723()) {
               armadillo.method_55724();
            } else if (!armadillo.method_52535()) {
               armadillo.method_55715();
            }

            return 10;
         } else if (mob instanceof class_1454 pufferfish) {
            boolean inflate = pufferfish.method_6594() == 0;
            pufferfish.method_6596(inflate ? 2 : 0);
            pufferfish.method_5783(inflate ? class_3417.field_15235 : class_3417.field_15133, 1.0F, 1.0F);
            return 10;
         } else if (mob instanceof class_7689 camel && camel.method_45327() == 0 && camel.method_24828()) {
            class_243 direction = horizontalLook(camel);
            double jumpPower = camel.method_45325(class_5134.field_23728) + camel.method_37416();
            camel.method_45319(direction.method_1021(22.2222F * camel.method_45325(class_5134.field_23719)).method_1031(0.0, 1.4285F * jumpPower, 0.0));
            camel.method_6155(100);
            return 55;
         } else if (mob instanceof class_12116 nautilus && nautilus.method_45327() == 0) {
            float savedYaw = controller.method_36454();
            float savedPitch = controller.method_36455();
            try {
               controller.method_36456(nautilus.method_36454());
               controller.method_36457(nautilus.method_36455());
               ((NautilusInvoker)nautilus).mobPossession$executeRidersJump(1.0F, controller);
               nautilus.method_6155(100);
            } finally {
               controller.method_36456(savedYaw);
               controller.method_36457(savedPitch);
            }
            return 40;
         } else if (mob instanceof class_1584 ravager) {
            ravager.method_5783(class_3417.field_14733, 1.0F, 1.0F);
            ((RavagerInvoker)ravager).mobPossession$roar();
            return 80;
         } else if (mob instanceof class_1614 silverfish) {
            mergeSilverfishIntoBlock(level, silverfish);
            return 10;
         } else {
            class_1309 target = findLookTarget(mob, 64.0, controller);
            if (mob instanceof class_6053 goat) {               if (target != null && target.method_5858(goat) <= 49.0) {
                  goat.method_6121(level, target);
                  double force = goat.method_6109() ? 1.0 : 2.5;
                  applyKnockback(target, force, goat.method_23317() - target.method_23317(), goat.method_23321() - target.method_23321());
                  goat.method_5783(goat.method_35178() ? class_3417.field_33436 : class_3417.field_33439, 1.0F, 1.0F);
                  return goat.method_35178() ? 100 : 200;
               } else {
                  return 5;
               }
            } else if (mob instanceof class_1634 vex) {
               vex.method_7177(true);
               vex.method_18799(vex.method_5828(1.0F).method_1021(1.2));
               vex.method_5783(class_3417.field_14898, 1.0F, 1.0F);
               return 20;
            } else if (mob instanceof class_1593 phantom) {
               phantom.method_18799(phantom.method_5828(1.0F).method_1021(1.4));
               phantom.method_5783(class_3417.field_15238, 1.0F, 1.0F);
               return 20;
            } else if (mob instanceof class_7260 warden) {
               if (target != null && target.method_43259(warden, 15.0, 20.0)) {
                  performSonicBoom(level, warden, target);
                  return 40;
               } else {
                  return 5;
               }
            } else if (mob instanceof class_1571 ghast) {
               shootGhastFireball(level, ghast);
               return 40;
            } else if (mob instanceof class_1545 blaze) {
               shootBlazeFireball(level, blaze);
               return 8;
            } else if (mob instanceof class_8949 breeze) {
               shootWindCharge(level, breeze);
               return 30;
            } else if (mob instanceof class_1510 dragon) {
               shootDragonFireball(level, dragon);
               return 30;
            } else if (mob instanceof class_1528 wither) {
               shootWitherSkull(level, wither, false);
               return 10;
            } else if (mob instanceof class_1606 shulker) {
               if (target != null) {
                  level.method_8649(new class_1678(level, shulker, target, shulker.method_7119().method_10166()));
                  shulker.method_5783(class_3417.field_15000, 2.0F, 1.0F);
                  return 20;
               } else {
                  ((ShulkerInvoker)shulker).mobPossession$teleportSomewhere();
                  return 20;
               }
            } else if (mob instanceof class_1564 evoker) {
               spawnEvokerFangs(level, evoker);
               return 40;
            } else {
               return 0;
            }
         }
      } else {
         return 0;
      }
   }

   public static int useSecondary(class_1308 mob, class_3222 controller) {
      if (mob.method_73183() instanceof class_3218 level) {
         if (mob instanceof class_1528 wither) {
            shootWitherSkull(level, wither, true);
            return 40;
         } else if (mob instanceof class_1564 evoker) {
            summonVexes(level, evoker);
            return 340;
         } else if (mob instanceof class_1581 illusioner) {
            class_1309 target = findLookTarget(illusioner, 32.0, controller);
            if (target != null) {
               target.method_37222(new class_1293(class_1294.field_5919, 400), illusioner);
            } else {
               illusioner.method_6092(new class_1293(class_1294.field_5905, 1200));
            }

            illusioner.method_5783(class_3417.field_14545, 1.0F, 1.0F);
            return target != null ? 180 : 340;
         } else if (mob instanceof class_1606 shulker) {
            ((ShulkerInvoker)shulker).mobPossession$teleportSomewhere();
            return 20;
         } else if (mob instanceof class_1560 enderMan) {
            class_243 destination = enderMan.method_73189().method_1019(enderMan.method_5828(1.0F).method_1021(16.0));
            enderMan.method_6082(destination.field_1352, destination.field_1351, destination.field_1350, true);
            return 20;
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   private static void mergeSilverfishIntoBlock(class_3218 level, class_1614 silverfish) {
      if ((Boolean)level.method_64395().method_76185(class_1928.field_19388)) {
         class_243 from = silverfish.method_33571();
         class_243 to = from.method_1019(silverfish.method_5828(1.0F).method_1021(2.5));
         class_3965 hit = level.method_17742(new class_3959(from, to, class_3960.field_17559, class_242.field_1348, silverfish));
         if (hit.method_17783() != class_240.field_1333) {
            class_2338 pos = hit.method_17777();
            class_2680 state = level.method_8320(pos);
            if (class_2384.method_10269(state)) {
               level.method_8652(pos, class_2384.method_36366(state), 3);
               silverfish.method_5990();
               silverfish.method_31472();
            }
         }
      }
   }

   private static void shootGhastFireball(class_3218 level, class_1571 ghast) {
      class_243 direction = ghast.method_5828(1.0F).method_1029();
      class_243 spawn = ghast.method_33571().method_1019(direction.method_1021(4.0));
      level.method_8444(null, 1016, ghast.method_24515(), 0);
      class_1674 fireball = new class_1674(level, ghast, direction, ghast.method_7049());
      fireball.method_33574(spawn);
      level.method_8649(fireball);
   }

   private static void shootBlazeFireball(class_3218 level, class_1545 blaze) {
      class_243 direction = blaze.method_5828(1.0F).method_1029();
      level.method_8444(null, 1018, blaze.method_24515(), 0);
      class_1677 fireball = new class_1677(level, blaze, direction);
      fireball.method_33574(blaze.method_33571().method_1019(direction));
      level.method_8649(fireball);
   }

   private static void shootWindCharge(class_3218 level, class_8949 breeze) {
      class_243 direction = breeze.method_5828(1.0F);
      class_1676.method_61552(
         new class_9238(breeze, level), level, class_1799.field_8037, direction.field_1352, direction.field_1351, direction.field_1350, 0.7F, 0.0F
      );
      breeze.method_5783(class_3417.field_47195, 1.5F, 1.0F);
   }

   private static void shootDragonFireball(class_3218 level, class_1510 dragon) {
      class_243 direction = dragon.method_5828(1.0F).method_1029();
      class_1670 fireball = new class_1670(level, dragon, direction);
      fireball.method_33574(dragon.method_33571().method_1019(direction.method_1021(2.0)));
      level.method_8649(fireball);
   }

   private static void shootWitherSkull(class_3218 level, class_1528 wither, boolean dangerous) {
      class_243 direction = wither.method_5828(1.0F).method_1029();
      class_243 spawn = wither.method_33571().method_1019(direction.method_1021(1.5));
      if (!wither.method_5701()) {
         level.method_8444(null, 1024, wither.method_24515(), 0);
      }

      class_1687 skull = new class_1687(level, wither, direction);
      skull.method_7432(wither);
      skull.method_7502(dangerous);
      skull.method_33574(spawn);
      level.method_8649(skull);
   }

   private static void summonVexes(class_3218 level, class_1564 evoker) {
      class_1299<?> vexType = findEntityType("minecraft:vex");
      if (vexType != null) {
         for (int i = 0; i < 3; i++) {
            class_2338 pos = evoker.method_24515().method_10069(-2 + evoker.method_59922().method_43048(5), 1, -2 + evoker.method_59922().method_43048(5));
            if (vexType.method_5883(level, class_3730.field_16471) instanceof class_1634 vex) {
               vex.method_5725(pos, 0.0F, 0.0F);
               vex.method_5943(level, level.method_8404(pos), class_3730.field_16471, null);
               vex.method_7178(evoker);
               vex.method_7188(pos);
               vex.method_7181(20 * (30 + evoker.method_59922().method_43048(90)));
               level.method_30771(vex);
            }
         }

         evoker.method_5783(class_3417.field_14858, 1.0F, 1.0F);
      }
   }

   private static class_1299<?> findEntityType(String id) {
      for (class_1299<?> type : class_7923.field_41177) {
         if (id.equals(class_7923.field_41177.method_10221(type).toString())) {
            return type;
         }
      }

      return null;
   }

   private static void applyKnockback(class_1309 target, double force, double x, double z) {
      double strength = force * (1.0 - target.method_45325(class_5134.field_23718));
      if (!(strength <= 0.0)) {
         class_243 horizontal = new class_243(x, 0.0, z).method_1029().method_1021(strength);
         class_243 movement = target.method_18798();
         target.method_18800(
            movement.field_1352 * 0.5 - horizontal.field_1352,
            Math.min(0.4, movement.field_1351 * 0.5 + strength),
            movement.field_1350 * 0.5 - horizontal.field_1350
         );
         target.field_6037 = true;
      }
   }

   private static void spawnEvokerFangs(class_3218 level, class_1564 evoker) {
      class_243 direction = horizontalLook(evoker);
      float rotation = (float)Math.atan2(direction.field_1350, direction.field_1352);

      for (int i = 1; i <= 8; i++) {
         class_243 point = evoker.method_73189().method_1019(direction.method_1021(i * 1.25));
         double groundY = findGroundY(level, point.field_1352, evoker.method_23318() + 1.0, point.field_1350);
         level.method_8649(new class_1669(level, point.field_1352, groundY, point.field_1350, rotation, i, evoker));
      }

      evoker.method_5783(class_3417.field_14858, 1.0F, 1.0F);
   }

   private static double findGroundY(class_3218 level, double x, double startY, double z) {
      class_2339 pos = class_2338.method_49637(x, startY, z).method_25503();

      for (int i = 0; i < 6 && pos.method_10264() > level.method_31607(); i++) {
         if (level.method_8320(pos.method_10074()).method_26234(level, pos.method_10074())) {
            return pos.method_10264();
         }

         pos.method_10098(class_2350.field_11033);
      }

      return startY;
   }

   private static void performSonicBoom(class_3218 level, class_7260 warden, class_1309 target) {
      class_243 source = warden.method_33571();
      class_243 delta = target.method_33571().method_1020(source);
      class_243 direction = delta.method_1029();

      for (int i = 1; i < (int)delta.method_1033() + 7; i++) {
         class_243 particle = source.method_1019(direction.method_1021(i));
         level.method_65096(class_2398.field_38908, particle.field_1352, particle.field_1351, particle.field_1350, 1, 0.0, 0.0, 0.0, 0.0);
      }

      warden.method_5783(class_3417.field_38830, 3.0F, 1.0F);
      if (target.method_64397(level, level.method_48963().method_48821(warden), 10.0F)) {
         double vertical = 0.5 * (1.0 - target.method_45325(class_5134.field_23718));
         double horizontal = 2.5 * (1.0 - target.method_45325(class_5134.field_23718));
         target.method_5762(direction.field_1352 * horizontal, direction.field_1351 * vertical, direction.field_1350 * horizontal);
      }
   }

   private static class_1309 findLookTarget(class_1308 source, double reach, class_3222 controller) {
      class_243 from = source.method_33571();
      class_243 direction = source.method_5828(1.0F);
      class_243 to = from.method_1019(direction.method_1021(reach));
      class_3966 hit = class_1675.method_18075(
         source,
         from,
         to,
         source.method_5829().method_18804(direction.method_1021(reach)).method_1014(1.0),
         entity -> entity != controller && entity instanceof class_1309 livingx && livingx.method_5805(),
         reach * reach
      );
      return hit != null && hit.method_17782() instanceof class_1309 living ? living : null;
   }

   private static class_243 horizontalLook(class_1297 entity) {
      class_243 direction = entity.method_5828(1.0F).method_18805(1.0, 0.0, 1.0);
      return direction.method_1027() > 1.0E-4 ? direction.method_1029() : new class_243(0.0, 0.0, 1.0);
   }
}
