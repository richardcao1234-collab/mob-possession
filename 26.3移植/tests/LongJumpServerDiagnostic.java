package dev.mobpossession.server;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.LongJumpToRandomPos;
import net.minecraft.world.entity.ai.behavior.LongJumpUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

public final class LongJumpServerDiagnostic implements ModInitializer {
   private List<Subject> subjects;
   private int tick;

   @Override
   public void onInitialize() {
      ServerTickEvents.END_SERVER_TICK.register(this::tick);
   }

   private void tick(MinecraftServer server) {
      try {
         if (this.subjects == null) {
            ServerLevel level = server.overworld();
            this.platform(level, 8);
            this.platform(level, 40);
            Mob frog = EntityTypes.FROG.create(level, EntitySpawnReason.COMMAND);
            Mob goat = EntityTypes.GOAT.create(level, EntitySpawnReason.COMMAND);
            this.subjects = List.of(
               new Subject("frog", frog, 8, 4, SoundEvents.FROG_LONG_JUMP),
               new Subject("goat", goat, 40, 5, SoundEvents.GOAT_LONG_JUMP)
            );
            for (Subject subject : this.subjects) {
               subject.mob().setPos(subject.x() + 0.5, 120.1, 8.5);
               level.addFreshEntity(subject.mob());
            }
            return;
         }

         ++this.tick;
         if (this.tick <= 70) {
            if (!this.subjects.stream().allMatch(subject -> subject.mob().onGround())) {
               if (this.tick == 70) {
                  throw new IllegalStateException("Frog and goat did not settle on their test platforms");
               }
               return;
            }
            for (Subject subject : this.subjects) {
               this.tryJump(subject);
            }
            this.tick = 71;
            return;
         }

         for (Subject subject : this.subjects) {
            Mob mob = subject.mob();
            System.out.printf("LONG_JUMP_DIAGNOSTIC motion %s tick=%d pos=%s velocity=%s grounded=%s pose=%s%n",
               subject.name(), this.tick - 71, mob.position(), mob.getDeltaMovement(), mob.onGround(), mob.getPose());
         }
         if (this.tick >= 93) {
            System.out.println("LONG_JUMP_DIAGNOSTIC_DONE");
            server.halt(false);
         }
      } catch (ReflectiveOperationException | RuntimeException exception) {
         System.err.println("LONG_JUMP_DIAGNOSTIC_ERROR");
         exception.printStackTrace(System.err);
         server.halt(false);
      }
   }

   private void platform(ServerLevel level, int centerX) {
      level.setChunkForced(centerX >> 4, 0, true);
      for (int x = centerX - 6; x <= centerX + 6; x++) {
         for (int z = 1; z <= 15; z++) {
            level.setBlockAndUpdate(new BlockPos(x, 119, z), Blocks.SMOOTH_STONE.defaultBlockState());
         }
      }
   }

   private void tryJump(Subject subject) throws ReflectiveOperationException {
      Mob mob = subject.mob();
      mob.setYRot(0.0F);
      mob.yRotO = 0.0F;
      mob.setXRot(0.0F);
      mob.xRotO = 0.0F;
      mob.setDeltaMovement(Vec3.ZERO);
      float cap = (float)(mob.getAttributeValue(Attributes.JUMP_STRENGTH) * 3.5714288F);
      System.out.printf("LONG_JUMP_DIAGNOSTIC start %s pos=%s grounded=%s view=%s cap=%f%n",
         subject.name(), mob.position(), mob.onGround(), mob.getViewVector(1.0F), cap);
      for (double distance = subject.range(); distance >= 2.0; distance -= 0.5) {
         Vec3 direction = mob.getViewVector(1.0F).multiply(1, 0, 1).normalize();
         Vec3 target = mob.position().add(direction.scale(distance));
         BlockPos cell = BlockPos.containing(target);
         boolean legal = LongJumpToRandomPos.defaultAcceptableLandingSpot(mob, cell);
         for (int angle : new int[]{80, 75, 70, 65}) {
            Optional<Vec3> checked = LongJumpUtil.calculateJumpVectorForAngle(mob, Vec3.atCenterOf(cell), cap, angle, true);
            Optional<Vec3> noCollision = LongJumpUtil.calculateJumpVectorForAngle(mob, Vec3.atCenterOf(cell), cap, angle, false);
            System.out.printf("LONG_JUMP_DIAGNOSTIC candidates %s dist=%.1f block=%s path=%s legal=%s angle=%d checked=%s ignoreCollision=%s%n",
               subject.name(), distance, cell, WalkNodeEvaluator.getPathTypeStatic(mob, cell), legal, angle, checked, noCollision);
         }
      }
      Method launch = PossessionManager.class.getDeclaredMethod("startControlledLongJump", Mob.class, double.class, SoundEvent.class);
      launch.setAccessible(true);
      boolean accepted = (boolean) launch.invoke(null, mob, subject.range(), subject.sound());
      System.out.printf("LONG_JUMP_DIAGNOSTIC launch %s accepted=%s pos=%s velocity=%s pose=%s%n",
         subject.name(), accepted, mob.position(), mob.getDeltaMovement(), mob.getPose());
      if (!accepted || mob.getDeltaMovement().horizontalDistance() <= 0.0) {
         throw new IllegalStateException(subject.name() + " had no accepted forward jump vector");
      }
   }

   private record Subject(String name, Mob mob, int x, double range, SoundEvent sound) {}
}
