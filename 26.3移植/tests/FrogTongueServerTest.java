package dev.mobpossession.server;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.level.block.Blocks;

public final class FrogTongueServerTest implements ModInitializer {
   private static final BlockPos WALL = new BlockPos(8, 120, 8);
   private Frog frog;
   private Slime prey;
   private FrogTongueControl control;
   private int testTicks;
   private int ticksAwaitingTracking;
   private boolean attackStarted;
   private boolean complete;

   @Override
   public void onInitialize() {
      ServerTickEvents.END_SERVER_TICK.register(this::tick);
   }

   private void tick(MinecraftServer server) {
      if (this.complete) {
         return;
      }
      try {
         if (this.frog == null) {
            this.setup(server.overworld());
         } else if (!this.attackStarted) {
            ServerLevel level = server.overworld();
            if (level.getEntity(this.prey.getId()) == this.prey) {
               this.verifyEligibility(level);
               this.attackStarted = true;
            } else {
               require(++this.ticksAwaitingTracking < 100, "Allow vanilla to track the slime");
            }
         } else {
            this.verifyAttack();
         }
      } catch (AssertionError | RuntimeException error) {
         this.complete = true;
         System.err.println("FROG_TONGUE_TEST_FAIL");
         error.printStackTrace(System.err);
         server.halt(false);
         return;
      }
      if (this.complete) {
         System.out.println("FROG_TONGUE_TEST_PASS");
         server.halt(false);
      }
   }

   private void setup(ServerLevel level) {
      level.setChunkForced(0, 0, true);
      level.getChunkAt(WALL);
      this.frog = EntityTypes.FROG.create(level, EntitySpawnReason.COMMAND);
      this.prey = EntityTypes.SLIME.create(level, EntitySpawnReason.COMMAND);
      require(this.frog != null && this.prey != null, "Create vanilla frog and slime");
      this.frog.setPos(8.5, 120, 7.8);
      this.frog.setNoAi(true);
      this.frog.setNoGravity(true);
      this.prey.setPos(8.5, 120, 9.2);
      this.prey.setNoAi(true);
      this.prey.setNoGravity(true);
      require(level.addFreshEntity(this.frog) && level.addFreshEntity(this.prey), "Spawn vanilla frog and slime");
      this.control = new FrogTongueControl(this.frog);
   }

   private void verifyEligibility(ServerLevel level) {
      this.prey.setSize(2, true);
      require(this.control.start(this.prey) == 5, "Reject medium slime");
      this.prey.setSize(1, true);
      this.prey.setPos(8.5, 120, 9.8);
      require(this.control.start(this.prey) == 5, "Reject out-of-range slime");

      this.prey.setPos(8.5, 120, 9.2);
      level.setBlockAndUpdate(WALL, Blocks.STONE.defaultBlockState());
      require(this.control.start(this.prey) == 5, "Reject slime behind wall");
      level.setBlockAndUpdate(WALL, Blocks.AIR.defaultBlockState());

      this.frog.setTongueTarget(this.prey);
      this.frog.setPose(Pose.USING_TONGUE);
      this.frog.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, this.prey);
      this.control.clearOnCapture();
      require(this.frog.getTongueTarget().isEmpty() && this.frog.getPose() == Pose.STANDING
         && !this.frog.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET), "Clear native action on capture");

      require(this.control.start(this.prey) == 40, "Catch small slime");
      require(this.frog.getPose() == Pose.USING_TONGUE, "Set native tongue pose");
      require(this.frog.getTongueTarget().orElse(null) == this.prey, "Sync tongue target");
      require(this.prey.getDeltaMovement().z < -0.7, "Pull prey toward the frog");
      this.control.stop();
      require(this.prey.isAlive() && this.frog.getTongueTarget().isEmpty()
         && this.frog.getPose() == Pose.STANDING, "Release cancels catch before damage and clears animation");

      require(this.control.start(this.prey) == 40, "Start another catch after cancellation");
   }

   private void verifyAttack() {
      ++this.testTicks;
      this.control.tick();
      if (this.testTicks == 6) {
         require(this.prey.isAlive(), "Preserve charging animation before damage");
      } else if (this.testTicks == 7) {
         require(!this.prey.isAlive() && this.prey.isRemoved(), "Native damage consumes prey");
      } else if (this.testTicks == 11) {
         require(this.frog.getTongueTarget().isEmpty() && this.frog.getPose() == Pose.STANDING,
            "Clear tongue target and pose after animation");
         this.complete = true;
      }
   }

   private static void require(boolean success, String message) {
      if (!success) {
         throw new AssertionError(message);
      }
   }
}
