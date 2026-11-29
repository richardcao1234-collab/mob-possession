package dev.mobpossession.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.frog.ShootTongue;

final class FrogTongueControl {
   static final double RANGE = 1.75;

   private final Frog frog;
   private LivingEntity prey;
   private int elapsedTicks;

   FrogTongueControl(Frog frog) {
      this.frog = frog;
   }

   boolean isActive() {
      return this.prey != null;
   }

   void clearOnCapture() {
      this.frog.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
      this.frog.eraseTongueTarget();
      Pose pose = this.frog.getPose();
      if (pose == Pose.USING_TONGUE || pose == Pose.CROAKING) {
         this.frog.setPose(Pose.STANDING);
      }
   }

   int start(LivingEntity candidate) {
      if (!(this.frog.level() instanceof ServerLevel level)
         || this.prey != null
         || this.frog.getPose() != Pose.STANDING
         || !this.availablePrey(candidate)
         || this.frog.distanceToSqr(candidate) >= RANGE * RANGE) {
         return 5;
      }

      this.prey = candidate;
      this.elapsedTicks = 0;
      this.frog.setTongueTarget(candidate);
      this.frog.setPose(Pose.USING_TONGUE);
      level.playSound(null, this.frog, SoundEvents.FROG_TONGUE, SoundSource.NEUTRAL, 2.0F, 1.0F);
      candidate.setDeltaMovement(candidate.position().vectorTo(this.frog.position()).normalize().scale(0.75));
      return 40;
   }

   void tick() {
      if (this.prey == null) {
         return;
      }

      if (!(this.frog.level() instanceof ServerLevel level) || this.frog.getPose() != Pose.USING_TONGUE) {
         this.stop();
         return;
      }

      ++this.elapsedTicks;
      if (this.elapsedTicks <= ShootTongue.CATCH_ANIMATION_DURATION + 1 && !this.availablePrey(this.prey)) {
         this.stop();
      } else if (this.elapsedTicks == ShootTongue.CATCH_ANIMATION_DURATION + 1) {
         this.frog.playEatingSound();
         this.frog.doHurtTarget(level, this.prey);
         if (!this.prey.isAlive()) {
            this.prey.remove(RemovalReason.KILLED);
         }
      } else if (this.elapsedTicks >= ShootTongue.TONGUE_ANIMATION_DURATION + 1) {
         this.stop();
      }
   }

   void stop() {
      if (this.prey != null) {
         this.prey = null;
         this.frog.eraseTongueTarget();
         if (this.frog.getPose() == Pose.USING_TONGUE) {
            this.frog.setPose(Pose.STANDING);
         }
      }
   }

   private boolean availablePrey(LivingEntity candidate) {
      return candidate != null
         && candidate.isAlive()
         && candidate.level() == this.frog.level()
         && Frog.canEat(candidate)
         && this.frog.hasLineOfSight(candidate);
   }
}
