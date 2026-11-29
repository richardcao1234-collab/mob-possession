package dev.mobpossession.server;

import dev.mobpossession.network.ControlInputPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.entity.ambient.Bat;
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
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.projectile.ProjectileUtil;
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

   public void toggle(ServerPlayer player, int targetEntityId) {
      if (this.byPlayer.containsKey(player.getUUID())) {
         this.stopPossessing(player, true);
      } else if (!player.isAlive() || !(player.level().getEntity(targetEntityId) instanceof Mob target) || !viableTarget(target)) {
         message(player, "message.mob_possession.invalid_target");
      } else if (player.distanceToSqr(target) > 576.0 || !player.hasLineOfSight(target)) {
         message(player, "message.mob_possession.too_far");
      } else if (this.byTarget.containsKey(target.getUUID())) {
         message(player, "message.mob_possession.already_controlled");
      } else {
         this.startPossessing(player, target);
      }
   }

   private static boolean viableTarget(Mob target) {
      return target.isAlive() && !target.isRemoved()
         && (!(target instanceof EnderDragon dragon) || dragon.getPhaseManager().getCurrentPhase().getPhase() != EnderDragonPhase.DYING);
   }

   private void startPossessing(ServerPlayer player, Mob target) {
      PossessionManager.Session session = new PossessionManager.Session(
         player,
         target,
         player.level(),
         player.position(),
         player.getYRot(),
         player.getXRot(),
         player.gameMode(),
         new ControlInputPayload(0.0F, 0.0F, target.getYRot(), target.getXRot(), false, false, false, false, false, false)
      );
      this.byPlayer.put(player.getUUID(), session);
      this.byTarget.put(target.getUUID(), session);
      target.getNavigation().stop();
      target.setTarget(null);
      player.setInvisible(true);
      player.setInvulnerable(true);
      player.setGameMode(GameType.SPECTATOR);
      player.setCamera(target);
      if (!player.startRiding(target, true, true)) {
         this.byPlayer.remove(player.getUUID());
         this.byTarget.remove(target.getUUID());
         player.setCamera(player);
         player.setGameMode(session.returnGameMode);
         player.setInvisible(session.returnInvisible);
         player.setInvulnerable(session.returnInvulnerable);
         message(player, "message.mob_possession.invalid_target");
      } else {
         if (target instanceof Guardian guardian) {
            GuardianBeam.clearTarget(guardian);
         }
         if (session.frogTongue != null) {
            session.frogTongue.clearOnCapture();
         }
         if (target instanceof Bat bat && bat.isResting()) {
            bat.setResting(false);
         }
         message(player, "message.mob_possession.started", target.getDisplayName());
      }
   }

   public void stopPossessing(ServerPlayer player, boolean notify) {
      PossessionManager.Session session = this.byPlayer.remove(player.getUUID());
      if (session != null) {
         if (session.guardianBeam != null) {
            session.guardianBeam.stop();
         }
         if (session.frogTongue != null) {
            session.frogTongue.stop();
         }
         this.byTarget.remove(session.target.getUUID());
         if (session.controlledLongJump) {
            clearLongJump(session.target);
         }
         session.target.setJumping(false);
         session.target.setXxa(0.0F);
         session.target.setYya(0.0F);
         session.target.setZza(0.0F);
         player.stopRiding();
         player.setCamera(player);
         player.setGameMode(session.returnGameMode);
         player.setInvisible(session.returnInvisible);
         player.setInvulnerable(session.returnInvulnerable);
         player.teleportTo(
            session.returnLevel,
            session.returnPosition.x,
            session.returnPosition.y,
            session.returnPosition.z,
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

   public void updateInput(ServerPlayer player, ControlInputPayload rawInput) {
      PossessionManager.Session session = this.byPlayer.get(player.getUUID());
      if (session != null) {
         session.input = sanitize(rawInput, session.input);
         session.ticksWithoutInput = 0;
      }
   }

   public void tick(MinecraftServer server) {
      for (PossessionManager.Session session : new ArrayList<>(this.byPlayer.values())) {
         if (session.player.hasDisconnected()) {
            this.stopPossessing(session.player, false);
         } else if (session.player.isAlive() && viableTarget(session.target) && session.target.level() == session.player.level()) {
            if (session.player.getCamera() != session.target) {
               session.player.setCamera(session.target);
            }

            if (session.player.getVehicle() != session.target) {
               session.player.stopRiding();
               if (!session.player.startRiding(session.target, true, true)) {
                  this.stopPossessing(session.player, true);
                  continue;
               }
            }

            session.ticksWithoutInput++;
            if (session.ticksWithoutInput > 20) {
               session.input = idleAtCurrentRotation(session);
            }

            if (session.guardianBeam != null && !session.guardianBeam.tick()) {
               session.guardianBeam = null;
            }
            if (session.frogTongue != null) {
               session.frogTongue.tick();
            }
            if (session.target instanceof Armadillo armadillo && armadillo.isInLiquid() && armadillo.isScared()) {
               armadillo.rollOut();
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

   public boolean isPossessed(Mob mob) {
      return this.byTarget.containsKey(mob.getUUID());
   }

   public boolean isPossessing(ServerPlayer player) {
      return this.byPlayer.containsKey(player.getUUID());
   }

   public boolean applyControl(Mob mob) {
      PossessionManager.Session session = this.byTarget.get(mob.getUUID());
      if (session == null) {
         return false;
      } else {
         TrajectoryPreviewSupport.show(mob, session.player);
         ControlInputPayload input = session.input;
         mob.setYRot(input.yaw());
         mob.setXRot(input.pitch());
         mob.setYHeadRot(input.yaw());
         mob.setYBodyRot(input.yaw());
         if (mob instanceof Frog frog && applyFrogLongJump(session, frog, input)) {
            return true;
         } else if (mob instanceof Goat goat && applyGoatLongJump(session, goat, input)) {
            return true;
         } else {
            if (mob instanceof AbstractHorse horse && !(horse instanceof Camel)) {
               applyHorseJump(session, horse, input);
            }

            boolean freeSwimming = mob.isInWater();
            boolean flying = isFlyingMob(mob);
            if (!freeSwimming && !flying) {
               float speed = (float)mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
               mob.setSpeed(speed * (input.descend() ? 0.7F : 0.35F));
               mob.setXxa(input.strafe() * 0.75F);
               mob.setYya(0.0F);
               mob.setZza(input.forward());
               mob.setJumping(input.jump() && !(mob instanceof AbstractHorse));
            } else {
               applyThreeDimensionalMovement(mob, input, flying);
            }

            return true;
         }
      }
   }

   private static boolean applyFrogLongJump(PossessionManager.Session session, Frog frog, ControlInputPayload input) {
      if (session.frogTongue != null && session.frogTongue.isActive()) {
         session.previousJump = input.jump();
         return false;
      }
      boolean midJump = updateLongJump(session, frog);
      boolean jumpPressed = input.jump() && !session.previousJump;
      session.previousJump = input.jump();
      if (jumpPressed && !midJump && frog.onGround() && !frog.isInLiquid()) {
         midJump = startControlledLongJump(frog, 4.0, SoundEvents.FROG_LONG_JUMP);
         session.controlledLongJump = midJump;
      }

      if (!midJump) {
         frog.setJumping(false);
         return false;
      } else {
         frog.setXxa(0.0F);
         frog.setYya(0.0F);
         frog.setZza(0.0F);
         frog.setJumping(false);
         return true;
      }
   }

   private static boolean applyGoatLongJump(PossessionManager.Session session, Goat goat, ControlInputPayload input) {
      boolean midJump = updateLongJump(session, goat);
      boolean jumpPressed = input.jump() && !session.previousJump;
      session.previousJump = input.jump();
      if (jumpPressed && !midJump && goat.onGround() && !goat.isInLiquid()) {
         SoundEvent sound = goat.isScreamingGoat() ? SoundEvents.GOAT_SCREAMING_LONG_JUMP : SoundEvents.GOAT_LONG_JUMP;
         midJump = startControlledLongJump(goat, 5.0, sound);
         session.controlledLongJump = midJump;
      }

      if (!midJump) {
         goat.setJumping(false);
         return false;
      } else {
         goat.setXxa(0.0F);
         goat.setYya(0.0F);
         goat.setZza(0.0F);
         goat.setJumping(false);
         return true;
      }
   }

   private static boolean updateLongJump(Session session, Mob mob) {
      boolean midJump = mob.getBrain().getMemory(MemoryModuleType.LONG_JUMP_MID_JUMP).isPresent() || mob.getPose() == Pose.LONG_JUMPING;
      if (midJump && (mob.onGround() || mob.isInLiquid())) {
         clearLongJump(mob);
         session.controlledLongJump = false;
         return false;
      }
      return midJump;
   }

   private static void clearLongJump(Mob mob) {
      mob.getBrain().eraseMemory(MemoryModuleType.LONG_JUMP_MID_JUMP);
      if (mob.getPose() == Pose.LONG_JUMPING) {
         mob.setPose(Pose.STANDING);
      }
      mob.setDiscardFriction(false);
   }

   private static boolean startControlledLongJump(Mob mob, double maxDistance, SoundEvent sound) {
      Vec3 direction = mob.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
      if (direction.lengthSqr() < 1.0E-4) {
         return false;
      }

      direction = direction.normalize();
      float maxVelocity = (float)(mob.getAttributeValue(Attributes.JUMP_STRENGTH) * 3.5714288F);
      int[] angles = new int[]{80, 75, 70, 65};

      for (double distance = maxDistance; distance >= 2.0; distance -= 0.5) {
         Vec3 horizontalTarget = mob.position().add(direction.scale(distance));

         for (int verticalOffset = (int)maxDistance; verticalOffset >= -((int)maxDistance); verticalOffset--) {
            BlockPos landing = BlockPos.containing(horizontalTarget.x, mob.getY() + verticalOffset, horizontalTarget.z);
            if (LongJumpToRandomPos.defaultAcceptableLandingSpot(mob, landing)) {
               Vec3 target = Vec3.atCenterOf(landing);

               for (int angle : angles) {
                  Optional<Vec3> candidate = LongJumpUtil.calculateJumpVectorForAngle(mob, target, maxVelocity, angle, true);
                  if (!candidate.isEmpty()) {
                     Vec3 velocity = candidate.get();
                     double originalLength = velocity.length();
                     double boostedLength = originalLength + mob.getJumpBoostPower();
                     mob.setDiscardFriction(true);
                     mob.setPose(Pose.LONG_JUMPING);
                     mob.setDeltaMovement(velocity.scale(boostedLength / originalLength));
                     mob.getBrain().setMemory(MemoryModuleType.LONG_JUMP_MID_JUMP, true);
                     if (mob.level() instanceof ServerLevel level) {
                        level.playSound(null, mob, sound, SoundSource.NEUTRAL, 1.0F, 1.0F);
                     }

                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private static void applyHorseJump(PossessionManager.Session session, AbstractHorse horse, ControlInputPayload input) {
      boolean jumpPressed = input.jump() && !session.previousJump;
      session.previousJump = input.jump();
      if (jumpPressed && horse.onGround()) {
         double impulse = horse.getAttributeValue(Attributes.JUMP_STRENGTH) + horse.getJumpBoostPower();
         Vec3 movement = horse.getDeltaMovement();
         horse.setDeltaMovement(movement.x, impulse, movement.z);
         Vec3 forward = horse.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
         if (input.forward() > 0.0F && forward.lengthSqr() > 1.0E-4) {
            horse.addDeltaMovement(forward.normalize().scale(0.4));
         }
      }
   }

   private static boolean isFlyingMob(Mob mob) {
      return mob instanceof Blaze
         ? true
         : mob.getMoveControl() instanceof FlyingMoveControl
            || mob.isNoGravity()
            || mob instanceof Bat
         || mob instanceof Ghast
            || mob instanceof HappyGhast
            || mob instanceof Phantom
            || mob instanceof Vex
            || mob instanceof EnderDragon
            || mob instanceof WitherBoss;
   }

   private static void applyThreeDimensionalMovement(Mob mob, ControlInputPayload input, boolean flying) {
      double yaw = Math.toRadians(input.yaw());
      Vec3 forward = flying ? mob.getViewVector(1.0F) : new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
      Vec3 right = new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw));
      double vertical = (input.jump() ? 1.0 : 0.0) - (input.sprint() ? 1.0 : 0.0);
      Vec3 wanted = forward.scale(input.forward()).add(right.scale(input.strafe())).add(0.0, vertical, 0.0);
      double baseSpeed = Math.max(0.05, mob.getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.5);
      if (input.descend()) {
         baseSpeed *= 1.35;
      }

      if (wanted.lengthSqr() > 1.0) {
         wanted = wanted.normalize();
      }

      mob.setXxa(0.0F);
      mob.setYya(0.0F);
      mob.setZza(0.0F);
      mob.setJumping(false);
      mob.setDeltaMovement(mob.getDeltaMovement().lerp(wanted.scale(baseSpeed), 0.45));
   }

   private static void performMeleeAttack(PossessionManager.Session session) {
      EntityHitResult hit = findLookTarget(session.target, 4.5, session.player);
      if (hit != null && session.target.level() instanceof ServerLevel level) {
         session.target.doHurtTarget(level, hit.getEntity());
         session.target.swing(InteractionHand.MAIN_HAND);
      }
   }

   private static void performAbility(PossessionManager.Session session) {
      if (session.frogTongue != null) {
         EntityHitResult hit = findLookTarget(session.target, FrogTongueControl.RANGE, session.player);
         session.abilityCooldown = hit != null && hit.getEntity() instanceof LivingEntity lookedAt
            ? session.frogTongue.start(lookedAt)
            : 5;
         return;
      }

      if (session.target instanceof Guardian guardian) {
         EntityHitResult hit = findLookTarget(guardian, GuardianBeam.RANGE, session.player);
         if (hit != null && hit.getEntity() instanceof LivingEntity lookedAt) {
            session.guardianBeam = GuardianBeam.start(guardian, lookedAt, session.player);
         }
         session.abilityCooldown = session.guardianBeam == null ? 5 : session.guardianBeam.duration();
         return;
      }

      int var10000 = SkeletonAimSupport.use(session.target);
      if (var10000 != 0) {
         session.abilityCooldown = var10000;
      } else {
         var10000 = EndermanAbilityFix.use(session.target, session.player);
         if (var10000 != 0) {
            session.abilityCooldown = var10000;
         } else {
            Mob mob = session.target;
            if (mob instanceof Creeper creeper) {
               creeper.ignite();
               session.abilityCooldown = 30;
            } else if (mob instanceof EnderMan enderMan) {
               if (interactWithEndermanBlock(session, enderMan)) {
                  session.abilityCooldown = 6;
               } else {
                  Vec3 destination = enderMan.position().add(enderMan.getViewVector(1.0F).scale(16.0));
                  enderMan.randomTeleport(destination.x, destination.y, destination.z, true);
                  session.abilityCooldown = 20;
               }
            } else {
               int specialCooldown = SpecialMobAbilities.use(mob, session.player);
               if (specialCooldown > 0) {
                  session.abilityCooldown = specialCooldown;
               } else {
                  if (mob instanceof RangedAttackMob ranged) {
                     EntityHitResult hit = findLookTarget(mob, 32.0, session.player);
                     if (hit != null && hit.getEntity() instanceof LivingEntity living) {
                        mob.setTarget(living);
                        ranged.performRangedAttack(living, 1.0F);
                        session.abilityCooldown = 20;
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean interactWithEndermanBlock(PossessionManager.Session session, EnderMan enderMan) {
      if (enderMan.level() instanceof ServerLevel level) {
         Vec3 from = enderMan.getEyePosition();
         Vec3 to = from.add(enderMan.getViewVector(1.0F).scale(6.0));
         BlockHitResult hit = level.clip(new ClipContext(from, to, Block.OUTLINE, Fluid.NONE, enderMan));
         if (hit.getType() == Type.MISS) {
            return false;
         }

         if (!(Boolean)level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return true;
         }

         BlockState carried = enderMan.getCarriedBlock();
         if (carried == null) {
            BlockPos pos = hit.getBlockPos();
            BlockState selected = level.getBlockState(pos);
            if (selected.is(BlockTags.ENDERMAN_HOLDABLE)) {
               level.removeBlock(pos, false);
               level.gameEvent(GameEvent.BLOCK_DESTROY, pos, Context.of(enderMan, selected));
               enderMan.setCarriedBlock(selected.getBlock().defaultBlockState());
            }

            return true;
         } else {
            BlockPos placePos = hit.getBlockPos().relative(hit.getDirection());
            BlockState targetState = level.getBlockState(placePos);
            BlockPos belowPos = placePos.below();
            BlockState belowState = level.getBlockState(belowPos);
            BlockState updatedCarried = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(carried, level, placePos);
            boolean canPlace = targetState.isAir()
               && !belowState.isAir()
               && !belowState.is(Blocks.BEDROCK)
               && belowState.isCollisionShapeFullBlock(level, belowPos)
               && updatedCarried.canSurvive(level, placePos)
               && level.getEntities(enderMan, AABB.unitCubeFromLowerCorner(Vec3.atLowerCornerOf(placePos))).isEmpty();
            if (canPlace) {
               level.setBlock(placePos, updatedCarried, 3);
               level.gameEvent(GameEvent.BLOCK_PLACE, placePos, Context.of(enderMan, updatedCarried));
               enderMan.setCarriedBlock(null);
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static EntityHitResult findLookTarget(Mob source, double reach, ServerPlayer controller) {
      Vec3 from = source.getEyePosition();
      Vec3 direction = source.getViewVector(1.0F);
      Vec3 to = from.add(direction.scale(reach));
      return ProjectileUtil.getEntityHitResult(
         source,
         from,
         to,
         source.getBoundingBox().expandTowards(direction.scale(reach)).inflate(1.0),
         entity -> entity != controller && entity instanceof LivingEntity living && living.isAlive(),
         reach * reach
      );
   }

   private static ControlInputPayload sanitize(ControlInputPayload input, ControlInputPayload previous) {
      float yaw = Float.isFinite(input.yaw()) ? Mth.wrapDegrees(input.yaw()) : previous.yaw();
      float pitch = Float.isFinite(input.pitch()) ? Mth.clamp(input.pitch(), -90.0F, 90.0F) : previous.pitch();
      float forward = Float.isFinite(input.forward()) ? Mth.clamp(input.forward(), -1.0F, 1.0F) : 0.0F;
      float strafe = Float.isFinite(input.strafe()) ? Mth.clamp(input.strafe(), -1.0F, 1.0F) : 0.0F;
      return new ControlInputPayload(
         forward, strafe, yaw, pitch, input.jump(), input.descend(), input.sprint(), input.attack(), input.ability(), input.secondaryAbility()
      );
   }

   private static ControlInputPayload idleAtCurrentRotation(PossessionManager.Session session) {
      return new ControlInputPayload(0.0F, 0.0F, session.target.getYRot(), session.target.getXRot(), false, false, false, false, false, false);
   }

   private static void message(ServerPlayer player, String translationKey, Object... arguments) {
      player.connection.send(new ClientboundSystemChatPacket(Component.translatable(translationKey, arguments), true));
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
      private final FrogTongueControl frogTongue;
      private ControlInputPayload input;
      private GuardianBeam guardianBeam;
      private int ticksWithoutInput;
      private int actionCooldown;
      private int abilityCooldown;
      private int secondaryAbilityCooldown;
      private boolean previousAbility;
      private boolean previousSecondaryAbility;
      private boolean previousJump;
      private boolean controlledLongJump;

      private Session(
         ServerPlayer player,
         Mob target,
         ServerLevel returnLevel,
         Vec3 returnPosition,
         float returnYaw,
         float returnPitch,
         GameType returnGameMode,
         ControlInputPayload input
      ) {
         this.player = player;
         this.target = target;
         this.frogTongue = target instanceof Frog frog ? new FrogTongueControl(frog) : null;
         this.returnLevel = returnLevel;
         this.returnPosition = returnPosition;
         this.returnYaw = returnYaw;
         this.returnPitch = returnPitch;
         this.returnGameMode = returnGameMode;
         this.returnInvisible = player.isInvisible();
         this.returnInvulnerable = player.isInvulnerable();
         this.input = input;
      }
   }
}
