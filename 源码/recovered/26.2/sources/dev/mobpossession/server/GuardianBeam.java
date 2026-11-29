package dev.mobpossession.server;

import dev.mobpossession.mixin.GuardianInvoker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.player.Player;

final class GuardianBeam {
   static final double RANGE = 64.0;
   private static final int WINDUP_TICKS = 10;
   private static final byte START_BEAM_EVENT = 21;

   private final Guardian guardian;
   private final LivingEntity target;
   private final ServerPlayer controller;
   private int ticks = -WINDUP_TICKS;

   private GuardianBeam(Guardian guardian, LivingEntity target, ServerPlayer controller) {
      this.guardian = guardian;
      this.target = target;
      this.controller = controller;
   }

   static GuardianBeam start(Guardian guardian, LivingEntity target, ServerPlayer controller) {
      GuardianBeam beam = new GuardianBeam(guardian, target, controller);
      return beam.canTarget() ? beam : null;
   }

   private boolean canTarget() {
      return target != controller
         && target.isAlive()
         && !target.isRemoved()
         && target.level() == guardian.level()
         && target.isAttackable()
         && guardian.canAttack(target)
         && (!(target instanceof Player player) || controller.canHarmPlayer(player))
         && guardian.distanceToSqr(target) <= RANGE * RANGE
         && guardian.hasLineOfSight(target);
   }

   int duration() {
      return WINDUP_TICKS + guardian.getAttackDuration();
   }

   boolean tick() {
      if (!(guardian.level() instanceof ServerLevel level) || !canTarget()) {
         stop();
         return false;
      }

      ticks++;
      if (ticks == 0) {
         ((GuardianInvoker)guardian).mobPossession$setActiveAttackTarget(target.getId());
         if (!guardian.isSilent()) {
            level.broadcastEntityEvent(guardian, START_BEAM_EVENT);
         }
      } else if (ticks >= guardian.getAttackDuration()) {
         float damage = 1.0F;
         if (level.getDifficulty() == Difficulty.HARD) {
            damage += 2.0F;
         }
         if (guardian instanceof ElderGuardian) {
            damage += 2.0F;
         }
         target.hurtServer(level, guardian.damageSources().indirectMagic(guardian, guardian), damage);
         guardian.doHurtTarget(level, target);
         stop();
         return false;
      }
      return true;
   }

   void stop() {
      clearTarget(guardian);
   }

   static void clearTarget(Guardian guardian) {
      ((GuardianInvoker)guardian).mobPossession$setActiveAttackTarget(0);
   }
}
