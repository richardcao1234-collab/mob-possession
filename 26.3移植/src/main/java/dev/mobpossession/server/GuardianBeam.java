package dev.mobpossession.server;

import dev.mobpossession.mixin.GuardianInvoker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.player.Player;

/** The player-directed beam runs while the autonomous GuardianAttackGoal is paused. */
final class GuardianBeam {
   static final double RANGE = 64.0;
   private static final int WINDUP = 10;
   private final Guardian guardian;
   private final ServerPlayer controller;
   private LivingEntity target;
   private int chargeTick;

   GuardianBeam(Guardian guardian, ServerPlayer controller) {
      this.guardian = guardian;
      this.controller = controller;
   }

   int start(LivingEntity candidate) {
      if (target != null || !canStrike(candidate)) {
         return 5;
      }
      target = candidate;
      chargeTick = -WINDUP;
      return WINDUP + guardian.getAttackDuration() + 1;
   }

   void tick() {
      if (target == null) {
         return;
      }
      if (!(guardian.level() instanceof ServerLevel level) || !canStrike(target)) {
         stop();
         return;
      }
      chargeTick++;
      if (chargeTick == 0) {
         setTrackedTarget(target.getId());
         if (!guardian.isSilent()) {
            level.broadcastEntityEvent(guardian, (byte)21);
         }
      } else if (chargeTick >= guardian.getAttackDuration()) {
         float magicDamage = 1.0F;
         if (level.getDifficulty() == Difficulty.HARD) {
            magicDamage += 2.0F;
         }
         if (guardian instanceof ElderGuardian) {
            magicDamage += 2.0F;
         }
         target.hurtServer(level, guardian.damageSources().indirectMagic(guardian, guardian), magicDamage);
         guardian.doHurtTarget(level, target);
         stop();
      }
   }

   void stop() {
      target = null;
      setTrackedTarget(0);
   }

   private boolean canStrike(LivingEntity candidate) {
      return candidate != null && candidate.isAlive() && !candidate.isRemoved()
         && candidate.level() == guardian.level() && guardian.distanceToSqr(candidate) <= RANGE * RANGE
         && candidate.isAttackable() && guardian.canAttack(candidate) && guardian.hasLineOfSight(candidate)
         && (!(candidate instanceof Player player) || controller.canHarmPlayer(player));
   }

   private void setTrackedTarget(int id) {
      ((GuardianInvoker)guardian).mobPossession$setActiveAttackTarget(id);
   }
}
