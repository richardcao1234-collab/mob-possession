package dev.mobpossession.server;

import dev.mobpossession.network.ControlInputPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.class_1420;
import net.minecraft.class_11187;
import net.minecraft.class_1268;
import net.minecraft.class_1308;
import net.minecraft.class_1309;
import net.minecraft.class_9069;
import net.minecraft.class_1331;
import net.minecraft.class_1496;
import net.minecraft.class_1510;
import net.minecraft.class_1527;
import net.minecraft.class_1528;
import net.minecraft.class_1545;
import net.minecraft.class_1548;
import net.minecraft.class_1560;
import net.minecraft.class_1571;
import net.minecraft.class_1577;
import net.minecraft.class_1593;
import net.minecraft.class_1603;
import net.minecraft.class_1634;
import net.minecraft.class_1675;
import net.minecraft.class_1928;
import net.minecraft.class_1934;
import net.minecraft.class_2246;
import net.minecraft.class_2248;
import net.minecraft.class_2338;
import net.minecraft.class_238;
import net.minecraft.class_243;
import net.minecraft.class_2561;
import net.minecraft.class_2680;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraft.class_3414;
import net.minecraft.class_3417;
import net.minecraft.class_3419;
import net.minecraft.class_3481;
import net.minecraft.class_3532;
import net.minecraft.class_3959;
import net.minecraft.class_3965;
import net.minecraft.class_3966;
import net.minecraft.class_4050;
import net.minecraft.class_4140;
import net.minecraft.class_5134;
import net.minecraft.class_5712;
import net.minecraft.class_6030;
import net.minecraft.class_6053;
import net.minecraft.class_7102;
import net.minecraft.class_7439;
import net.minecraft.class_7689;
import net.minecraft.class_8946;
import net.minecraft.class_239.class_240;
import net.minecraft.class_3959.class_242;
import net.minecraft.class_3959.class_3960;
import net.minecraft.class_5712.class_7397;
import net.minecraft.server.MinecraftServer;

public final class PossessionManager {
   public static final PossessionManager INSTANCE = new PossessionManager();
   private static final double MAX_POSSESSION_DISTANCE_SQUARED = 576.0;
   private final Map<UUID, PossessionManager.Session> byPlayer = new HashMap<>();
   private final Map<UUID, PossessionManager.Session> byTarget = new HashMap<>();

   private PossessionManager() {
   }

   public void toggle(class_3222 player, int targetEntityId) {
      if (this.byPlayer.containsKey(player.method_5667())) {
         this.stopPossessing(player, true);
      } else if (!player.method_5805() || !(player.method_51469().method_8469(targetEntityId) instanceof class_1308 target) || !viableTarget(target)) {
         message(player, "message.mob_possession.invalid_target");
      } else if (player.method_5858(target) > 576.0 || !player.method_6057(target)) {
         message(player, "message.mob_possession.too_far");
      } else if (this.byTarget.containsKey(target.method_5667())) {
         message(player, "message.mob_possession.already_controlled");
      } else {
         this.startPossessing(player, target);
      }
   }

   private static boolean viableTarget(class_1308 target) {
      return target.method_5805() && !target.method_31481()
         && (!(target instanceof class_1510 dragon) || dragon.method_6831().method_6864().method_6849() != class_1527.field_7068);
   }

   private void startPossessing(class_3222 player, class_1308 target) {
      PossessionManager.Session session = new PossessionManager.Session(
         player,
         target,
         player.method_51469(),
         player.method_73189(),
         player.method_36454(),
         player.method_36455(),
         player.method_68876(),
         new ControlInputPayload(0.0F, 0.0F, target.method_36454(), target.method_36455(), false, false, false, false, false, false)
      );
      this.byPlayer.put(player.method_5667(), session);
      this.byTarget.put(target.method_5667(), session);
      target.method_5942().method_6340();
      target.method_5980(null);
      player.method_5648(true);
      player.method_5684(true);
      player.method_7336(class_1934.field_9219);
      player.method_14224(target);
      if (!player.method_5873(target, true, true)) {
         this.byPlayer.remove(player.method_5667());
         this.byTarget.remove(target.method_5667());
         player.method_14224(player);
         player.method_7336(session.returnGameMode);
         player.method_5648(session.returnInvisible);
         player.method_5684(session.returnInvulnerable);
         message(player, "message.mob_possession.invalid_target");
      } else {
         GuardianBeam.clearOnCapture(target);
         FrogTongueControl.clearOnCapture(target);
         if (target instanceof class_1420 bat && bat.method_6450()) {
            bat.method_6449(false);
         }
         message(player, "message.mob_possession.started", target.method_5476());
      }
   }

   public void stopPossessing(class_3222 player, boolean notify) {
      PossessionManager.Session session = this.byPlayer.remove(player.method_5667());
      if (session != null) {
         this.byTarget.remove(session.target.method_5667());
         if (session.controlledLongJump) {
            clearLongJump(session.target);
         }
         if (session.guardianBeam != null) {
            session.guardianBeam.stop();
         }
         if (session.frogTongue != null) {
            session.frogTongue.stop();
         }
         session.target.method_6100(false);
         session.target.method_5938(0.0F);
         session.target.method_5976(0.0F);
         session.target.method_5930(0.0F);
         player.method_5848();
         player.method_14224(player);
         player.method_7336(session.returnGameMode);
         player.method_5648(session.returnInvisible);
         player.method_5684(session.returnInvulnerable);
         player.method_48105(
            session.returnLevel,
            session.returnPosition.field_1352,
            session.returnPosition.field_1351,
            session.returnPosition.field_1350,
            Set.of(),
            session.returnYaw,
            session.returnPitch,
            true
         );
         if (notify) {
            message(player, "message.mob_possession.stopped");
         }
      }
   }

   public void updateInput(class_3222 player, ControlInputPayload rawInput) {
      PossessionManager.Session session = this.byPlayer.get(player.method_5667());
      if (session != null) {
         session.input = sanitize(rawInput, session.input);
         session.ticksWithoutInput = 0;
      }
   }

   public void tick(MinecraftServer server) {
      for (PossessionManager.Session session : new ArrayList<>(this.byPlayer.values())) {
         if (session.player.method_14239()) {
            this.stopPossessing(session.player, false);
         } else if (session.player.method_5805() && viableTarget(session.target) && session.target.method_73183() == session.player.method_51469()) {
            if (session.player.method_14242() != session.target) {
               session.player.method_14224(session.target);
            }

            if (session.player.method_5854() != session.target) {
               session.player.method_5848();
               if (!session.player.method_5873(session.target, true, true)) {
                  this.stopPossessing(session.player, true);
                  continue;
               }
            }

            session.ticksWithoutInput++;
            if (session.ticksWithoutInput > 20) {
               session.input = idleAtCurrentRotation(session);
            }

            boolean abilityPressed = session.input.ability() && !session.previousAbility;
            boolean secondaryPressed = session.input.secondaryAbility() && !session.previousSecondaryAbility;
            if (session.actionCooldown > 0) {
               session.actionCooldown--;
            }

            if (session.input.attack() && session.actionCooldown == 0) {
               performMeleeAttack(session);
               session.actionCooldown = 8;
            }

            if (session.guardianBeam != null && !session.guardianBeam.tick()) {
               session.guardianBeam = null;
            }
            if (session.frogTongue != null) {
               session.frogTongue.tick();
            }

            if (abilityPressed && session.abilityCooldown == 0) {
               performAbility(session);
            }

            if (secondaryPressed && session.secondaryAbilityCooldown == 0) {
               int cooldown = SpecialMobAbilities.useSecondary(session.target, session.player);
               if (cooldown > 0) {
                  session.secondaryAbilityCooldown = cooldown;
               }
            }

            if (session.abilityCooldown > 0) {
               session.abilityCooldown--;
            }

            if (session.secondaryAbilityCooldown > 0) {
               session.secondaryAbilityCooldown--;
            }

            session.previousAbility = false;
            session.previousSecondaryAbility = false;
         } else {
            this.stopPossessing(session.player, true);
         }
      }
   }

   public void stopAll(MinecraftServer server) {
      for (PossessionManager.Session session : new ArrayList<>(this.byPlayer.values())) {
         this.stopPossessing(session.player, false);
      }
   }

   public boolean isPossessed(class_1308 mob) {
      return this.byTarget.containsKey(mob.method_5667());
   }

   public boolean isPossessing(class_3222 player) {
      return this.byPlayer.containsKey(player.method_5667());
   }

   public boolean applyControl(class_1308 mob) {
      PossessionManager.Session session = this.byTarget.get(mob.method_5667());
      if (session == null) {
         return false;
      } else {
         if (mob instanceof class_9069 armadillo && armadillo.method_52535() && armadillo.method_55723()) {
            armadillo.method_55724();
         }
         TrajectoryPreviewSupport.show(mob, session.player);
         ControlInputPayload input = session.input;
         mob.method_36456(input.yaw());
         mob.method_36457(input.pitch());
         mob.method_5847(input.yaw());
         mob.method_5636(input.yaw());
         if (mob instanceof class_7102 frog && applyFrogLongJump(session, frog, input)) {
            return true;
         } else if (mob instanceof class_6053 goat && applyGoatLongJump(session, goat, input)) {
            return true;
         } else {
            if (mob instanceof class_1496 horse && !(horse instanceof class_7689)) {
               applyHorseJump(session, horse, input);
            }

            boolean freeSwimming = mob.method_5799();
            boolean flying = isFlyingMob(mob);
            if (!freeSwimming && !flying) {
               float speed = (float)mob.method_45325(class_5134.field_23719);
               mob.method_6125(speed * (input.descend() ? 0.7F : 0.35F));
               mob.method_5938(input.strafe() * 0.75F);
               mob.method_5976(0.0F);
               mob.method_5930(input.forward());
               mob.method_6100(input.jump() && !(mob instanceof class_1496));
            } else {
               applyThreeDimensionalMovement(mob, input, flying);
            }

            return true;
         }
      }
   }

   private static boolean applyFrogLongJump(PossessionManager.Session session, class_7102 frog, ControlInputPayload input) {
      if (session.frogTongue != null && session.frogTongue.isActive()) {
         session.previousJump = input.jump();
         return false;
      }
      boolean midJump = updateLongJump(session, frog);
      boolean jumpPressed = input.jump() && !session.previousJump;
      session.previousJump = input.jump();
      if (jumpPressed && !midJump && frog.method_24828() && !frog.method_52535()) {
         midJump = startControlledLongJump(frog, 4.0, class_3417.field_37318);
         session.controlledLongJump = midJump;
      }

      if (!midJump) {
         frog.method_6100(false);
         return false;
      } else {
         frog.method_5938(0.0F);
         frog.method_5976(0.0F);
         frog.method_5930(0.0F);
         frog.method_6100(false);
         return true;
      }
   }

   private static boolean applyGoatLongJump(PossessionManager.Session session, class_6053 goat, ControlInputPayload input) {
      boolean midJump = updateLongJump(session, goat);
      boolean jumpPressed = input.jump() && !session.previousJump;
      session.previousJump = input.jump();
      if (jumpPressed && !midJump && goat.method_24828() && !goat.method_52535()) {
         class_3414 sound = goat.method_35178() ? class_3417.field_33434 : class_3417.field_33438;
         midJump = startControlledLongJump(goat, 5.0, sound);
         session.controlledLongJump = midJump;
      }

      if (!midJump) {
         goat.method_6100(false);
         return false;
      } else {
         goat.method_5938(0.0F);
         goat.method_5976(0.0F);
         goat.method_5930(0.0F);
         goat.method_6100(false);
         return true;
      }
   }

   private static boolean updateLongJump(Session session, class_1308 mob) {
      boolean midJump = mob.method_18868().method_18904(class_4140.field_30245).isPresent() || mob.method_18376() == class_4050.field_30095;
      if (midJump && (mob.method_24828() || mob.method_52535())) {
         clearLongJump(mob);
         session.controlledLongJump = false;
         return false;
      }
      return midJump;
   }

   private static void clearLongJump(class_1308 mob) {
      mob.method_18868().method_18875(class_4140.field_30245);
      if (mob.method_18376() == class_4050.field_30095) {
         mob.method_18380(class_4050.field_18076);
      }
      mob.method_35054(false);
   }

   private static boolean startControlledLongJump(class_1308 mob, double maxDistance, class_3414 sound) {
      class_243 direction = mob.method_5828(1.0F).method_18805(1.0, 0.0, 1.0);
      if (direction.method_1027() < 1.0E-4) {
         return false;
      }

      direction = direction.method_1029();
      float maxVelocity = (float)(mob.method_45325(class_5134.field_23728) * 3.5714288F);
      int[] angles = new int[]{80, 75, 70, 65};

      for (double distance = maxDistance; distance >= 2.0; distance -= 0.5) {
         class_243 horizontalTarget = mob.method_73189().method_1019(direction.method_1021(distance));

         for (int verticalOffset = (int)maxDistance; verticalOffset >= -((int)maxDistance); verticalOffset--) {
            class_2338 landing = class_2338.method_49637(horizontalTarget.field_1352, mob.method_23318() + verticalOffset, horizontalTarget.field_1350);
            if (class_6030.method_45333(mob, landing)) {
               class_243 target = class_243.method_24953(landing);

               for (int angle : angles) {
                  Optional<class_243> candidate = class_8946.method_54990(mob, target, maxVelocity, angle, true);
                  if (!candidate.isEmpty()) {
                     class_243 velocity = candidate.get();
                     double originalLength = velocity.method_1033();
                     double boostedLength = originalLength + mob.method_37416();
                     mob.method_35054(true);
                     mob.method_18380(class_4050.field_30095);
                     mob.method_18799(velocity.method_1021(boostedLength / originalLength));
                     mob.method_18868().method_18878(class_4140.field_30245, true);
                     if (mob.method_73183() instanceof class_3218 level) {
                        level.method_43129(null, mob, sound, class_3419.field_15254, 1.0F, 1.0F);
                     }

                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private static void applyHorseJump(PossessionManager.Session session, class_1496 horse, ControlInputPayload input) {
      boolean jumpPressed = input.jump() && !session.previousJump;
      session.previousJump = input.jump();
      if (jumpPressed && horse.method_24828()) {
         double impulse = horse.method_45325(class_5134.field_23728) + horse.method_37416();
         class_243 movement = horse.method_18798();
         horse.method_18800(movement.field_1352, impulse, movement.field_1350);
         class_243 forward = horse.method_5828(1.0F).method_18805(1.0, 0.0, 1.0);
         if (input.forward() > 0.0F && forward.method_1027() > 1.0E-4) {
            horse.method_45319(forward.method_1029().method_1021(0.4));
         }
      }
   }

   private static boolean isFlyingMob(class_1308 mob) {
      return mob instanceof class_1545
         ? true
         : mob.method_5962() instanceof class_1331
            || mob.method_5740()
            || mob instanceof class_1420
         || mob instanceof class_1571
            || mob instanceof class_11187
            || mob instanceof class_1593
            || mob instanceof class_1634
            || mob instanceof class_1510
            || mob instanceof class_1528;
   }

   private static void applyThreeDimensionalMovement(class_1308 mob, ControlInputPayload input, boolean flying) {
      double yaw = Math.toRadians(input.yaw());
      class_243 forward = flying ? mob.method_5828(1.0F) : new class_243(-Math.sin(yaw), 0.0, Math.cos(yaw));
      class_243 right = new class_243(Math.cos(yaw), 0.0, Math.sin(yaw));
      double vertical = (input.jump() ? 1.0 : 0.0) - (input.sprint() ? 1.0 : 0.0);
      class_243 wanted = forward.method_1021(input.forward()).method_1019(right.method_1021(input.strafe())).method_1031(0.0, vertical, 0.0);
      double baseSpeed = Math.max(0.05, mob.method_45325(class_5134.field_23719) * 0.5);
      if (input.descend()) {
         baseSpeed *= 1.35;
      }

      if (wanted.method_1027() > 1.0) {
         wanted = wanted.method_1029();
      }

      mob.method_5938(0.0F);
      mob.method_5976(0.0F);
      mob.method_5930(0.0F);
      mob.method_6100(false);
      mob.method_18799(mob.method_18798().method_35590(wanted.method_1021(baseSpeed), 0.45));
   }

   private static void performMeleeAttack(PossessionManager.Session session) {
      class_3966 hit = findLookTarget(session.target, 4.5, session.player);
      if (hit != null && session.target.method_73183() instanceof class_3218 level) {
         session.target.method_6121(level, hit.method_17782());
         session.target.method_6104(class_1268.field_5808);
      }
   }

   private static void performAbility(PossessionManager.Session session) {
      int var10000 = SkeletonAimSupport.use(session.target);
      if (var10000 != 0) {
         session.abilityCooldown = var10000;
      } else {
         class_1308 mob = session.target;
         if (mob instanceof class_1548 creeper) {
            creeper.method_7004();
            session.abilityCooldown = 30;
         } else if (mob instanceof class_1560 enderMan) {
            if (interactWithEndermanBlock(session, enderMan)) {
               session.abilityCooldown = 6;
            } else {
               class_243 destination = enderMan.method_73189().method_1019(enderMan.method_5828(1.0F).method_1021(16.0));
               boolean teleported = enderMan.method_6082(destination.field_1352, destination.field_1351, destination.field_1350, true);
               session.abilityCooldown = teleported ? 20 : 5;
            }
         } else {
            if (mob instanceof class_7102 frog) {
               class_3966 hit = findLookTarget(frog, FrogTongueControl.RANGE, session.player);
               if (session.frogTongue == null) {
                  session.frogTongue = new FrogTongueControl(frog);
               }
               class_1309 prey = hit != null && hit.method_17782() instanceof class_1309 candidate ? candidate : null;
               session.abilityCooldown = session.frogTongue.start(prey);
               return;
            }

            if (mob instanceof class_1577 guardian) {
               class_3966 hit = findLookTarget(guardian, GuardianBeam.RANGE, session.player);
               if (hit != null && hit.method_17782() instanceof class_1309 target) {
                  session.guardianBeam = GuardianBeam.start(guardian, target, session.player);
               }
               session.abilityCooldown = session.guardianBeam == null ? 5 : session.guardianBeam.chargeTicks() + 1;
               return;
            }

            int specialCooldown = SpecialMobAbilities.use(mob, session.player);
            if (specialCooldown > 0) {
               session.abilityCooldown = specialCooldown;
            } else {
               if (mob instanceof class_1603 ranged) {
                  class_3966 hit = findLookTarget(mob, 32.0, session.player);
                  if (hit != null && hit.method_17782() instanceof class_1309 living) {
                     mob.method_5980(living);
                     ranged.method_7105(living, 1.0F);
                     session.abilityCooldown = 20;
                  }
               }
            }
         }
      }
   }

   private static boolean interactWithEndermanBlock(PossessionManager.Session session, class_1560 enderMan) {
      if (enderMan.method_73183() instanceof class_3218 level) {
         class_243 from = enderMan.method_33571();
         class_243 to = from.method_1019(enderMan.method_5828(1.0F).method_1021(6.0));
         class_3965 hit = level.method_17742(new class_3959(from, to, class_3960.field_17559, class_242.field_1348, enderMan));
         if (hit.method_17783() == class_240.field_1333) {
            return false;
         }

         if (!(Boolean)level.method_64395().method_76185(class_1928.field_19388)) {
            return false;
         }

         class_2680 carried = enderMan.method_7027();
         if (carried != null) {
            class_2338 placePos = hit.method_17777().method_10093(hit.method_17780());
            class_2680 targetState = level.method_8320(placePos);
            class_2338 belowPos = placePos.method_10074();
            class_2680 belowState = level.method_8320(belowPos);
            class_2680 updatedCarried = class_2248.method_9510(carried, level, placePos);
            boolean canPlace = targetState.method_26215()
               && !belowState.method_26215()
               && !belowState.method_27852(class_2246.field_9987)
               && belowState.method_26234(level, belowPos)
               && updatedCarried.method_26184(level, placePos)
               && level.method_8335(enderMan, class_238.method_29968(class_243.method_24954(placePos))).isEmpty();
            if (canPlace && level.method_8652(placePos, updatedCarried, 3)) {
               level.method_43276(class_5712.field_28164, placePos, class_7397.method_43286(enderMan, updatedCarried));
               enderMan.method_7032(null);
               return true;
            }

            return false;
         }

         class_2338 pos = hit.method_17777();
         class_2680 selected = level.method_8320(pos);
         if (selected.method_26164(class_3481.field_15460) && level.method_8650(pos, false)) {
            level.method_43276(class_5712.field_28165, pos, class_7397.method_43286(enderMan, selected));
            enderMan.method_7032(selected.method_26204().method_9564());
            return true;
         }
      }

      return false;
   }

   private static class_3966 findLookTarget(class_1308 source, double reach, class_3222 controller) {
      class_243 from = source.method_33571();
      class_243 direction = source.method_5828(1.0F);
      class_243 to = from.method_1019(direction.method_1021(reach));
      return class_1675.method_18075(
         source,
         from,
         to,
         source.method_5829().method_18804(direction.method_1021(reach)).method_1014(1.0),
         entity -> entity != controller && entity instanceof class_1309 living && living.method_5805(),
         reach * reach
      );
   }

   private static ControlInputPayload sanitize(ControlInputPayload input, ControlInputPayload previous) {
      float yaw = Float.isFinite(input.yaw()) ? class_3532.method_15393(input.yaw()) : previous.yaw();
      float pitch = Float.isFinite(input.pitch()) ? class_3532.method_15363(input.pitch(), -90.0F, 90.0F) : previous.pitch();
      float forward = Float.isFinite(input.forward()) ? class_3532.method_15363(input.forward(), -1.0F, 1.0F) : 0.0F;
      float strafe = Float.isFinite(input.strafe()) ? class_3532.method_15363(input.strafe(), -1.0F, 1.0F) : 0.0F;
      return new ControlInputPayload(
         forward, strafe, yaw, pitch, input.jump(), input.descend(), input.sprint(), input.attack(), input.ability(), input.secondaryAbility()
      );
   }

   private static ControlInputPayload idleAtCurrentRotation(PossessionManager.Session session) {
      return new ControlInputPayload(0.0F, 0.0F, session.target.method_36454(), session.target.method_36455(), false, false, false, false, false, false);
   }

   private static void message(class_3222 player, String translationKey, Object... arguments) {
      player.field_13987.method_14364(new class_7439(class_2561.method_43469(translationKey, arguments), true));
   }

   private static final class Session {
      private final class_3222 player;
      private final class_1308 target;
      private final class_3218 returnLevel;
      private final class_243 returnPosition;
      private final float returnYaw;
      private final float returnPitch;
      private final class_1934 returnGameMode;
      private final boolean returnInvisible;
      private final boolean returnInvulnerable;
      private ControlInputPayload input;
      private int ticksWithoutInput;
      private int actionCooldown;
      private int abilityCooldown;
      private int secondaryAbilityCooldown;
      private GuardianBeam guardianBeam;
      private FrogTongueControl frogTongue;
      private boolean previousAbility;
      private boolean previousSecondaryAbility;
      private boolean previousJump;
      private boolean controlledLongJump;

      private Session(
         class_3222 player,
         class_1308 target,
         class_3218 returnLevel,
         class_243 returnPosition,
         float returnYaw,
         float returnPitch,
         class_1934 returnGameMode,
         ControlInputPayload input
      ) {
         this.player = player;
         this.target = target;
         this.returnLevel = returnLevel;
         this.returnPosition = returnPosition;
         this.returnYaw = returnYaw;
         this.returnPitch = returnPitch;
         this.returnGameMode = returnGameMode;
         this.returnInvisible = player.method_5767();
         this.returnInvulnerable = player.method_5655();
         this.input = input;
      }
   }
}
