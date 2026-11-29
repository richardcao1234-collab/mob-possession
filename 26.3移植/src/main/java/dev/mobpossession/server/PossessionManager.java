package dev.mobpossession.server;

import dev.mobpossession.network.ControlInputPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.LongJumpToRandomPos;
import net.minecraft.world.entity.ai.behavior.LongJumpUtil;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEvent.Context;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class PossessionManager {
   public static final PossessionManager INSTANCE = new PossessionManager();
   private static final double MAX_POSSESSION_DISTANCE_SQUARED = 576.0;
   private final Map<UUID, PossessionManager.Session> byPlayer = new HashMap<>();
   private final Map<UUID, PossessionManager.Session> byTarget = new HashMap<>();

   private PossessionManager() {
   }

   public void toggle(ServerPlayer var1, int var2) {
      if (this.byPlayer.containsKey(var1.getUUID())) {
         this.stopPossessing(var1, true);
      } else if (!var1.isAlive() || !(var1.level().getEntity(var2) instanceof Mob var4) || !viableTarget(var4)) {
         message(var1, "message.mob_possession.invalid_target");
      } else if (var1.distanceToSqr(var4) > 576.0 || !var1.hasLineOfSight(var4)) {
         message(var1, "message.mob_possession.too_far");
      } else if (this.byTarget.containsKey(var4.getUUID())) {
         message(var1, "message.mob_possession.already_controlled");
      } else {
         this.startPossessing(var1, var4);
      }
   }

   private static boolean viableTarget(Mob target) {
      return target.isAlive() && !target.isRemoved()
         && (!(target instanceof EnderDragon dragon)
            || dragon.getPhaseManager().getCurrentPhase().getPhase() != EnderDragonPhase.DYING);
   }

   private void startPossessing(ServerPlayer var1, Mob var2) {
      PossessionManager.Session var3 = new PossessionManager.Session(
         var1,
         var2,
         var1.level(),
         var1.position(),
         var1.getYRot(),
         var1.getXRot(),
         var1.gameMode(),
         new ControlInputPayload(0.0F, 0.0F, var2.getYRot(), var2.getXRot(), false, false, false, false, false, false)
      );
      this.byPlayer.put(var1.getUUID(), var3);
      this.byTarget.put(var2.getUUID(), var3);
      var2.getNavigation().stop();
      var2.setTarget(null);
      var1.setInvisible(true);
      var1.setPermanentlyInvulnerable(true);
      var1.setGameMode(GameType.SPECTATOR);
      var1.setCamera(var2);
      if (!var1.startRiding(var2, true, true)) {
         this.byPlayer.remove(var1.getUUID());
         this.byTarget.remove(var2.getUUID());
         var1.setCamera(var1);
         var1.setGameMode(var3.returnGameMode);
         var1.setInvisible(var3.returnInvisible);
         var1.setPermanentlyInvulnerable(var3.returnInvulnerable);
         message(var1, "message.mob_possession.invalid_target");
      } else {
         if (var3.guardianBeam != null) {
            var3.guardianBeam.stop();
         }
         if (var3.frogTongue != null) {
            var3.frogTongue.clearOnCapture();
         }
         if (var2 instanceof Bat bat && bat.isResting()) {
            bat.setResting(false);
         }
         message(var1, "message.mob_possession.started", var2.getDisplayName());
      }
   }

   public void stopPossessing(ServerPlayer var1, boolean var2) {
      PossessionManager.Session var3 = this.byPlayer.remove(var1.getUUID());
      if (var3 != null) {
         this.byTarget.remove(var3.target.getUUID());
         if (var3.guardianBeam != null) {
            var3.guardianBeam.stop();
         }
         if (var3.frogTongue != null) {
            var3.frogTongue.stop();
         }
         if (var3.controlledLongJump) {
            finishLongJump(var3.target);
         }
         var3.target.setJumping(false);
         var3.target.setXxa(0.0F);
         var3.target.setYya(0.0F);
         var3.target.setZza(0.0F);
         var1.stopRiding();
         var1.setCamera(var1);
         var1.setGameMode(var3.returnGameMode);
         var1.setInvisible(var3.returnInvisible);
         var1.setPermanentlyInvulnerable(var3.returnInvulnerable);
         var1.teleportTo(
            var3.returnLevel, var3.returnPosition.x, var3.returnPosition.y, var3.returnPosition.z, Set.of(), var3.returnYaw, var3.returnPitch, true
         );
         if (var2) {
            message(var1, "message.mob_possession.stopped");
         }
      }
   }

   public void updateInput(ServerPlayer var1, ControlInputPayload var2) {
      PossessionManager.Session var3 = this.byPlayer.get(var1.getUUID());
      if (var3 != null) {
         var3.input = sanitize(var2, var3.input);
         var3.ticksWithoutInput = 0;
      }
   }

   public void tick(MinecraftServer var1) {
      for (PossessionManager.Session var3 : new ArrayList<>(this.byPlayer.values())) {
         if (var3.player.hasDisconnected()) {
            this.stopPossessing(var3.player, false);
         } else if (var3.player.isAlive() && viableTarget(var3.target) && var3.target.level() == var3.player.level()) {
            if (var3.player.getCamera() != var3.target) {
               var3.player.setCamera(var3.target);
            }

            if (var3.player.getVehicle() != var3.target) {
               var3.player.stopRiding();
               if (!var3.player.startRiding(var3.target, true, true)) {
                  this.stopPossessing(var3.player, true);
                  continue;
               }
            }

            var3.ticksWithoutInput++;
            if (var3.ticksWithoutInput > 20) {
               var3.input = idleAtCurrentRotation(var3);
            }

            if (var3.guardianBeam != null) {
               var3.guardianBeam.tick();
            }
            if (var3.frogTongue != null) {
               var3.frogTongue.tick();
            }
            if (var3.target instanceof Armadillo armadillo && armadillo.isInLiquid() && armadillo.isScared()) {
               armadillo.rollOut();
            }

            boolean var4 = var3.input.ability() && !var3.previousAbility;
            boolean var5 = var3.input.secondaryAbility() && !var3.previousSecondaryAbility;
            if (var3.actionCooldown > 0) {
               var3.actionCooldown--;
            }

            if (var3.input.attack() && var3.actionCooldown == 0) {
               performMeleeAttack(var3);
               var3.actionCooldown = 8;
            }

            if (var4 && var3.abilityCooldown == 0) {
               performAbility(var3);
            }

            if (var5 && var3.secondaryAbilityCooldown == 0) {
               int var6 = SpecialMobAbilities.useSecondary(var3.target, var3.player);
               if (var6 > 0) {
                  var3.secondaryAbilityCooldown = var6;
               }
            }

            if (var3.abilityCooldown > 0) {
               var3.abilityCooldown--;
            }

            if (var3.secondaryAbilityCooldown > 0) {
               var3.secondaryAbilityCooldown--;
            }

            var3.previousAbility = false;
            var3.previousSecondaryAbility = false;
         } else {
            this.stopPossessing(var3.player, true);
         }
      }
   }

   public void stopAll(MinecraftServer var1) {
      for (PossessionManager.Session var3 : new ArrayList<>(this.byPlayer.values())) {
         this.stopPossessing(var3.player, false);
      }
   }

   public boolean isPossessed(Mob var1) {
      return this.byTarget.containsKey(var1.getUUID());
   }

   public boolean isPossessing(ServerPlayer var1) {
      return this.byPlayer.containsKey(var1.getUUID());
   }

   public boolean applyControl(Mob var1) {
      PossessionManager.Session var2 = this.byTarget.get(var1.getUUID());
      if (var2 == null) {
         return false;
      } else {
         TrajectoryPreviewSupport.show(var1, var2.player);
         ControlInputPayload var3 = var2.input;
         var1.setYRot(var3.yaw());
         var1.setXRot(var3.pitch());
         var1.setYHeadRot(var3.yaw());
         var1.setYBodyRot(var3.yaw());
         if (var1 instanceof Frog var4 && applyFrogLongJump(var2, var4, var3)) {
            return true;
         } else if (var1 instanceof Goat var7 && applyGoatLongJump(var2, var7, var3)) {
            return true;
         } else {
            if (var1 instanceof AbstractHorse var8 && !(var8 instanceof Camel)) {
               applyHorseJump(var2, var8, var3);
            }

            boolean var9 = var1.isInWater();
            boolean var5 = isFlyingMob(var1);
            if (!var9 && !var5) {
               float var6 = (float)var1.getAttributeValue(Attributes.MOVEMENT_SPEED);
               var1.setSpeed(var6 * (var3.descend() ? 0.7F : 0.35F));
               var1.setXxa(var3.strafe() * 0.75F);
               var1.setYya(0.0F);
               var1.setZza(var3.forward());
               var1.setJumping(var3.jump() && !(var1 instanceof AbstractHorse));
            } else {
               applyThreeDimensionalMovement(var1, var3, var5);
            }

            return true;
         }
      }
   }

   private static boolean applyFrogLongJump(PossessionManager.Session var0, Frog var1, ControlInputPayload var2) {
      if (var0.frogTongue.isActive()) {
         var0.previousJump = var2.jump();
         return false;
      }
      return applyLongJump(var0, var1, var2, 4.0, SoundEvents.FROG_LONG_JUMP);
   }

   private static boolean applyGoatLongJump(PossessionManager.Session var0, Goat var1, ControlInputPayload var2) {
      SoundEvent sound = var1.isScreamingGoat() ? SoundEvents.GOAT_SCREAMING_LONG_JUMP : SoundEvents.GOAT_LONG_JUMP;
      return applyLongJump(var0, var1, var2, 5.0, sound);
   }

   private static boolean applyLongJump(Session session, Mob mob, ControlInputPayload input, double range, SoundEvent sound) {
      boolean pressed = input.jump() && !session.previousJump;
      session.previousJump = input.jump();
      if (session.controlledLongJump || mob.getPose() == Pose.LONG_JUMPING) {
         if (mob.onGround() || mob.isInLiquid()) {
            finishLongJump(mob);
            session.controlledLongJump = false;
         } else {
            session.controlledLongJump = true;
         }
      }
      if (pressed && !session.controlledLongJump && mob.onGround() && !mob.isInLiquid()) {
         session.controlledLongJump = startControlledLongJump(mob, range, sound);
      }
      if (session.controlledLongJump) {
         mob.setXxa(0.0F);
         mob.setYya(0.0F);
         mob.setZza(0.0F);
         mob.setJumping(false);
      }
      return session.controlledLongJump;
   }

   private static void finishLongJump(Mob mob) {
      mob.getBrain().eraseMemory(MemoryModuleType.LONG_JUMP_MID_JUMP);
      mob.setDiscardFriction(false);
      if (mob.getPose() == Pose.LONG_JUMPING) {
         mob.setPose(Pose.STANDING);
      }
   }

   private static boolean startControlledLongJump(Mob var0, double var1, SoundEvent var3) {
      Vec3 var4 = var0.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
      if (var4.lengthSqr() < 1.0E-4) {
         return false;
      }

      var4 = var4.normalize();
      float var5 = (float)(var0.getAttributeValue(Attributes.JUMP_STRENGTH) * 3.5714288F);
      int[] var6 = new int[]{80, 75, 70, 65};

      for (double var7 = var1; var7 >= 2.0; var7 -= 0.5) {
         Vec3 var9 = var0.position().add(var4.scale(var7));

         for (int var10 = (int)var1; var10 >= -((int)var1); var10--) {
            BlockPos var11 = BlockPos.containing(var9.x, var0.getY() + var10, var9.z);
            if (LongJumpToRandomPos.defaultAcceptableLandingSpot(var0, var11)) {
               Vec3 var12 = Vec3.atCenterOf(var11);

               for (int var16 : var6) {
                  Optional<Vec3> var17 = LongJumpUtil.calculateJumpVectorForAngle(var0, var12, var5, var16, true);
                  if (!var17.isEmpty()) {
                     Vec3 var18 = var17.get();
                     double var19 = var18.length();
                     double var21 = var19 + var0.getJumpBoostPower();
                     var0.setDiscardFriction(true);
                     var0.setPose(Pose.LONG_JUMPING);
                     var0.setDeltaMovement(var18.scale(var21 / var19));
                     var0.getBrain().setMemory(MemoryModuleType.LONG_JUMP_MID_JUMP, true);
                     if (var0.level() instanceof ServerLevel var23) {
                        var23.playSound(null, var0, var3, SoundSource.NEUTRAL, 1.0F, 1.0F);
                     }

                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private static void applyHorseJump(PossessionManager.Session var0, AbstractHorse var1, ControlInputPayload var2) {
      boolean var3 = var2.jump() && !var0.previousJump;
      var0.previousJump = var2.jump();
      if (var3 && var1.onGround()) {
         double var4 = var1.getAttributeValue(Attributes.JUMP_STRENGTH) + var1.getJumpBoostPower();
         Vec3 var6 = var1.getDeltaMovement();
         var1.setDeltaMovement(var6.x, var4, var6.z);
         Vec3 var7 = var1.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
         if (var2.forward() > 0.0F && var7.lengthSqr() > 1.0E-4) {
            var1.addDeltaMovement(var7.normalize().scale(0.4));
         }
      }
   }

   private static boolean isFlyingMob(Mob var0) {
      return var0 instanceof Blaze
         ? true
         : var0.getMoveControl() instanceof FlyingMoveControl
            || var0.isNoGravity()
            || var0 instanceof Bat
            || var0 instanceof Ghast
            || var0 instanceof HappyGhast
            || var0 instanceof Phantom
            || var0 instanceof Vex
            || var0 instanceof EnderDragon
            || var0 instanceof WitherBoss;
   }

   private static void applyThreeDimensionalMovement(Mob var0, ControlInputPayload var1, boolean var2) {
      double var3 = Math.toRadians(var1.yaw());
      Vec3 var5 = var2 ? var0.getViewVector(1.0F) : new Vec3(-Math.sin(var3), 0.0, Math.cos(var3));
      Vec3 var6 = new Vec3(Math.cos(var3), 0.0, Math.sin(var3));
      double var7 = (var1.jump() ? 1.0 : 0.0) - (var1.sprint() ? 1.0 : 0.0);
      Vec3 var9 = var5.scale(var1.forward()).add(var6.scale(var1.strafe())).add(0.0, var7, 0.0);
      double var10 = Math.max(0.05, var0.getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.5);
      if (var1.descend()) {
         var10 *= 1.35;
      }

      if (var9.lengthSqr() > 1.0) {
         var9 = var9.normalize();
      }

      var0.setXxa(0.0F);
      var0.setYya(0.0F);
      var0.setZza(0.0F);
      var0.setJumping(false);
      var0.setDeltaMovement(var0.getDeltaMovement().lerp(var9.scale(var10), 0.45));
   }

   private static void performMeleeAttack(PossessionManager.Session var0) {
      EntityHitResult var1 = findLookTarget(var0.target, 4.5, var0.player);
      if (var1 != null && var0.target.level() instanceof ServerLevel var2) {
         var0.target.doHurtTarget(var2, var1.getEntity());
         var0.target.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
      }
   }

   private static void performAbility(PossessionManager.Session var0) {
      if (var0.guardianBeam != null) {
         var0.abilityCooldown = var0.guardianBeam.start(findLivingTarget(var0, GuardianBeam.RANGE));
         return;
      }
      if (var0.frogTongue != null) {
         var0.abilityCooldown = var0.frogTongue.start(findLivingTarget(var0, FrogTongueControl.RANGE));
         return;
      }
      int var10000 = SkeletonAimSupport.use(var0.target);
      if (var10000 != 0) {
         var0.abilityCooldown = var10000;
      } else {
         var10000 = EndermanAbilityFix.use(var0.target, var0.player);
         if (var10000 != 0) {
            var0.abilityCooldown = var10000;
         } else {
            Mob var1 = var0.target;
            if (var1 instanceof Creeper var8) {
               var8.ignite();
               var0.abilityCooldown = 30;
            } else if (var1 instanceof Enderman var7) {
               if (interactWithEndermanBlock(var0, var7)) {
                  var0.abilityCooldown = 6;
               } else {
                  Vec3 var9 = var7.position().add(var7.getViewVector(1.0F).scale(16.0));
                  var7.teleport(var9.x, var9.y, var9.z);
                  var0.abilityCooldown = 20;
               }
            } else {
               int var2 = SpecialMobAbilities.use(var1, var0.player);
               if (var2 > 0) {
                  var0.abilityCooldown = var2;
               } else {
                  if (var1 instanceof RangedAttackMob var3) {
                     EntityHitResult var4 = findLookTarget(var1, 32.0, var0.player);
                     if (var4 != null && var4.getEntity() instanceof LivingEntity var5) {
                        var1.setTarget(var5);
                        var3.performRangedAttack(var5, 1.0F);
                        var0.abilityCooldown = 20;
                     }
                  }
               }
            }
         }
      }
   }

   private static LivingEntity findLivingTarget(Session session, double range) {
      EntityHitResult hit = findLookTarget(session.target, range, session.player);
      return hit != null && hit.getEntity() instanceof LivingEntity target ? target : null;
   }

   private static boolean interactWithEndermanBlock(PossessionManager.Session var0, Enderman var1) {
      if (var1.level() instanceof ServerLevel var2) {
         Vec3 var13 = var1.getEyePosition();
         Vec3 var4 = var13.add(var1.getViewVector(1.0F).scale(6.0));
         BlockHitResult var5 = var2.clip(new ClipContext(var13, var4, Block.OUTLINE, Fluid.NONE, var1));
         if (var5.getType() == Type.MISS) {
            return false;
         }

         if (!(Boolean)var2.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return true;
         }

         BlockState var6 = var1.getCarriedBlock();
         if (var6 == null) {
            BlockPos var14 = var5.getBlockPos();
            BlockState var15 = var2.getBlockState(var14);
            if (var15.is(BlockTags.ENDERMAN_HOLDABLE)) {
               var2.removeBlock(var14, false);
               var2.gameEvent(GameEvent.BLOCK_DESTROY, var14, Context.of(var1, var15));
               var1.setCarriedBlock(var15.getBlock().defaultBlockState());
            }

            return true;
         } else {
            BlockPos var7 = var5.getBlockPos().relative(var5.getDirection());
            BlockState var8 = var2.getBlockState(var7);
            BlockPos var9 = var7.below();
            BlockState var10 = var2.getBlockState(var9);
            BlockState var11 = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(var6, var2, var7);
            boolean var12 = var8.isAir()
               && !var10.isAir()
               && !var10.is(Blocks.BEDROCK)
               && var10.isCollisionShapeFullBlock(var2, var9)
               && var11.canSurvive(var2, var7)
               && var2.getEntities(var1, AABB.unitCubeFromLowerCorner(Vec3.atLowerCornerOf(var7))).isEmpty();
            if (var12) {
               var2.setBlock(var7, var11, 3);
               var2.gameEvent(GameEvent.BLOCK_PLACE, var7, Context.of(var1, var11));
               var1.setCarriedBlock(null);
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static EntityHitResult findLookTarget(Mob var0, double var1, ServerPlayer var3) {
      Vec3 var4 = var0.getEyePosition();
      Vec3 var5 = var0.getViewVector(1.0F);
      Vec3 var6 = var4.add(var5.scale(var1));
      return ProjectileUtil.getEntityHitResult(
         var0,
         var4,
         var6,
         var0.getBoundingBox().expandTowards(var5.scale(var1)).inflate(1.0),
         var1x -> var1x != var3 && var1x instanceof LivingEntity var2 && var2.isAlive(),
         var1 * var1
      );
   }

   private static ControlInputPayload sanitize(ControlInputPayload var0, ControlInputPayload var1) {
      float var2 = Float.isFinite(var0.yaw()) ? Mth.wrapDegrees(var0.yaw()) : var1.yaw();
      float var3 = Float.isFinite(var0.pitch()) ? Mth.clamp(var0.pitch(), -90.0F, 90.0F) : var1.pitch();
      float var4 = Float.isFinite(var0.forward()) ? Mth.clamp(var0.forward(), -1.0F, 1.0F) : 0.0F;
      float var5 = Float.isFinite(var0.strafe()) ? Mth.clamp(var0.strafe(), -1.0F, 1.0F) : 0.0F;
      return new ControlInputPayload(var4, var5, var2, var3, var0.jump(), var0.descend(), var0.sprint(), var0.attack(), var0.ability(), var0.secondaryAbility());
   }

   private static ControlInputPayload idleAtCurrentRotation(PossessionManager.Session var0) {
      return new ControlInputPayload(0.0F, 0.0F, var0.target.getYRot(), var0.target.getXRot(), false, false, false, false, false, false);
   }

   private static void message(ServerPlayer var0, String var1, Object... var2) {
      var0.connection.send(new ClientboundSystemChatPacket(Component.translatable(var1, var2), true));
   }

   private static final class Session {
      private final ServerPlayer player;
      private final Mob target;
      private final ServerLevel returnLevel;
      private final Vec3 returnPosition;
      private final float returnYaw;
      private final float returnPitch;
      private final GameType returnGameMode;
      private final boolean returnInvisible;
      private final boolean returnInvulnerable;
      private final GuardianBeam guardianBeam;
      private final FrogTongueControl frogTongue;
      private ControlInputPayload input;
      private int ticksWithoutInput;
      private int actionCooldown;
      private int abilityCooldown;
      private int secondaryAbilityCooldown;
      private boolean previousAbility;
      private boolean previousSecondaryAbility;
      private boolean previousJump;
      private boolean controlledLongJump;

      private Session(ServerPlayer var1, Mob var2, ServerLevel var3, Vec3 var4, float var5, float var6, GameType var7, ControlInputPayload var8) {
         this.player = var1;
         this.target = var2;
         this.returnLevel = var3;
         this.returnPosition = var4;
         this.returnYaw = var5;
         this.returnPitch = var6;
         this.returnGameMode = var7;
         this.returnInvisible = var1.isInvisible();
         this.returnInvulnerable = var1.isPermanentlyInvulnerable();
         this.guardianBeam = var2 instanceof Guardian guardian ? new GuardianBeam(guardian, var1) : null;
         this.frogTongue = var2 instanceof Frog frog ? new FrogTongueControl(frog) : null;
         this.input = var8;
      }
   }
}
