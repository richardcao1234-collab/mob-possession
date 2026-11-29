package dev.mobpossession.server;

import dev.mobpossession.mixin.NautilusInvoker;
import dev.mobpossession.mixin.RavagerInvoker;
import dev.mobpossession.mixin.ShulkerInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.fish.Pufferfish;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.monster.illager.Illusioner;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.BreezeWindCharge;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class SpecialMobAbilities {
   private SpecialMobAbilities() {
   }

   public static int use(Mob var0, ServerPlayer var1) {
      int var10000 = SulfurCubeSupport.usePrimary(var0, var1);
      if (var10000 != 0) {
         return var10000;
      }

      if (var0.level() instanceof ServerLevel var2) {
         if (var0 instanceof Armadillo var13) {
            if (var13.isScared()) {
               var13.rollOut();
            } else if (!var13.isInLiquid()) {
               var13.rollUp();
            }

            return 10;
         } else if (var0 instanceof Pufferfish var12) {
            boolean var28 = var12.getPuffState() == 0;
            var12.setPuffState(var28 ? 2 : 0);
            var12.playSound(var28 ? SoundEvents.PUFFER_FISH_BLOW_UP : SoundEvents.PUFFER_FISH_BLOW_OUT, 1.0F, 1.0F);
            return 10;
         } else if (var0 instanceof Camel var7 && var7.getJumpCooldown() == 0 && var7.onGround()) {
            Vec3 var27 = horizontalLook(var7);
            double var29 = var7.getAttributeValue(Attributes.JUMP_STRENGTH) + var7.getJumpBoostPower();
            var7.addDeltaMovement(var27.scale(22.2222F * var7.getAttributeValue(Attributes.MOVEMENT_SPEED)).add(0.0, 1.4285F * var29, 0.0));
            var7.handleStartJump(100);
            return 55;
         } else if (var0 instanceof AbstractNautilus nautilus && nautilus.getJumpCooldown() == 0) {
            dashNautilus(nautilus, var1);
            return 40;
         } else if (var0 instanceof Ravager var11) {
            var11.playSound(SoundEvents.RAVAGER_ROAR, 1.0F, 1.0F);
            ((RavagerInvoker)var11).mobPossession$roar();
            return 80;
         } else if (var0 instanceof Silverfish var10) {
            mergeSilverfishIntoBlock(var2, var10);
            return 10;
         } else {
            LivingEntity var9 = findLookTarget(var0, 64.0, var1);
            if (var0 instanceof Goat var24) {
               if (var9 != null && var9.distanceToSqr(var24) <= 49.0) {
                  var24.doHurtTarget(var2, var9);
                  double var5 = var24.isBaby() ? 1.0 : 2.5;
                  applyKnockback(var9, var5, var24.getX() - var9.getX(), var24.getZ() - var9.getZ());
                  var24.playSound(var24.isScreamingGoat() ? SoundEvents.GOAT_SCREAMING_RAM_IMPACT : SoundEvents.GOAT_RAM_IMPACT, 1.0F, 1.0F);
                  return var24.isScreamingGoat() ? 100 : 200;
               } else {
                  return 5;
               }
            } else if (var0 instanceof Vex var23) {
               var23.setIsCharging(true);
               var23.setDeltaMovement(var23.getViewVector(1.0F).scale(1.2));
               var23.playSound(SoundEvents.VEX_CHARGE, 1.0F, 1.0F);
               return 20;
            } else if (var0 instanceof Phantom var22) {
               var22.setDeltaMovement(var22.getViewVector(1.0F).scale(1.4));
               var22.playSound(SoundEvents.PHANTOM_SWOOP, 1.0F, 1.0F);
               return 20;
            } else if (var0 instanceof Warden var21) {
               if (var9 != null && var9.closerThan(var21, 15.0, 20.0)) {
                  performSonicBoom(var2, var21, var9);
                  return 40;
               } else {
                  return 5;
               }
            } else if (var0 instanceof Ghast var20) {
               shootGhastFireball(var2, var20);
               return 40;
            } else if (var0 instanceof Blaze var19) {
               shootBlazeFireball(var2, var19);
               return 8;
            } else if (var0 instanceof Breeze var18) {
               shootWindCharge(var2, var18);
               return 30;
            } else if (var0 instanceof EnderDragon var17) {
               shootDragonFireball(var2, var17);
               return 30;
            } else if (var0 instanceof WitherBoss var16) {
               shootWitherSkull(var2, var16, false);
               return 10;
            } else if (var0 instanceof Shulker var15) {
               if (var9 != null) {
                  var2.addFreshEntity(new ShulkerBullet(var2, var15, var9, var15.getAttachFace().getAxis()));
                  var15.playSound(SoundEvents.SHULKER_SHOOT, 2.0F, 1.0F);
                  return 20;
               } else {
                  ((ShulkerInvoker)var15).mobPossession$teleportSomewhere();
                  return 20;
               }
            } else if (var0 instanceof Evoker var4) {
               spawnEvokerFangs(var2, var4);
               return 40;
            } else {
               return 0;
            }
         }
      } else {
         return 0;
      }
   }

   private static void dashNautilus(AbstractNautilus nautilus, ServerPlayer controller) {
      float savedYaw = controller.getYRot();
      float savedPitch = controller.getXRot();
      try {
         // Vanilla reads the rider's look. Possession validates and applies its aim to the mob.
         controller.setYRot(nautilus.getYRot());
         controller.setXRot(nautilus.getXRot());
         nautilus.handleStartJump(100);
         ((NautilusInvoker)nautilus).mobPossession$executeRidersJump(1.0F, controller);
      } finally {
         controller.setYRot(savedYaw);
         controller.setXRot(savedPitch);
      }
   }

   public static int useSecondary(Mob var0, ServerPlayer var1) {
      int var10000 = SulfurCubeSupport.useSecondary(var0, var1);
      if (var10000 != 0) {
         return var10000;
      }

      if (var0.level() instanceof ServerLevel var2) {
         if (var0 instanceof WitherBoss var9) {
            shootWitherSkull(var2, var9, true);
            return 40;
         } else if (var0 instanceof Evoker var8) {
            summonVexes(var2, var8);
            return 340;
         } else if (var0 instanceof Illusioner var7) {
            LivingEntity var10 = findLookTarget(var7, 32.0, var1);
            if (var10 != null) {
               var10.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 400), var7);
            } else {
               var7.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 1200));
            }

            var7.playSound(SoundEvents.ILLUSIONER_CAST_SPELL, 1.0F, 1.0F);
            return var10 != null ? 180 : 340;
         } else if (var0 instanceof Shulker var6) {
            ((ShulkerInvoker)var6).mobPossession$teleportSomewhere();
            return 20;
         } else if (var0 instanceof Enderman var5) {
            Vec3 var4 = var5.position().add(var5.getViewVector(1.0F).scale(16.0));
            var5.teleport(var4.x, var4.y, var4.z);
            return 20;
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   private static void mergeSilverfishIntoBlock(ServerLevel var0, Silverfish var1) {
      if ((Boolean)var0.getGameRules().get(GameRules.MOB_GRIEFING)) {
         Vec3 var2 = var1.getEyePosition();
         Vec3 var3 = var2.add(var1.getViewVector(1.0F).scale(2.5));
         BlockHitResult var4 = var0.clip(new ClipContext(var2, var3, Block.OUTLINE, Fluid.NONE, var1));
         if (var4.getType() != Type.MISS) {
            BlockPos var5 = var4.getBlockPos();
            BlockState var6 = var0.getBlockState(var5);
            if (InfestedBlock.isCompatibleHostBlock(var6)) {
               var0.setBlock(var5, InfestedBlock.infestedStateByHost(var6), 3);
               var1.spawnAnim();
               var1.discard();
            }
         }
      }
   }

   private static void shootGhastFireball(ServerLevel var0, Ghast var1) {
      Vec3 var2 = var1.getViewVector(1.0F).normalize();
      Vec3 var3 = var1.getEyePosition().add(var2.scale(4.0));
      var0.levelEvent(null, 1016, var1.blockPosition(), 0);
      LargeFireball var4 = new LargeFireball(var0, var1, var2, var1.getExplosionPower());
      var4.setPos(var3);
      var0.addFreshEntity(var4);
   }

   private static void shootBlazeFireball(ServerLevel var0, Blaze var1) {
      Vec3 var2 = var1.getViewVector(1.0F).normalize();
      var0.levelEvent(null, 1018, var1.blockPosition(), 0);
      SmallFireball var3 = new SmallFireball(var0, var1, var2);
      var3.setPos(var1.getEyePosition().add(var2));
      var0.addFreshEntity(var3);
   }

   private static void shootWindCharge(ServerLevel var0, Breeze var1) {
      Vec3 var2 = var1.getViewVector(1.0F);
      Projectile.spawnProjectileUsingShoot(new BreezeWindCharge(var1, var0), var0, ItemStack.EMPTY, var2.x, var2.y, var2.z, 0.7F, 0.0F);
      var1.playSound(SoundEvents.BREEZE_SHOOT, 1.5F, 1.0F);
   }

   private static void shootDragonFireball(ServerLevel var0, EnderDragon var1) {
      Vec3 var2 = var1.getViewVector(1.0F).normalize();
      DragonFireball var3 = new DragonFireball(var0, var1, var2);
      var3.setPos(var1.getEyePosition().add(var2.scale(2.0)));
      var0.addFreshEntity(var3);
   }

   private static void shootWitherSkull(ServerLevel var0, WitherBoss var1, boolean var2) {
      Vec3 var3 = var1.getViewVector(1.0F).normalize();
      Vec3 var4 = var1.getEyePosition().add(var3.scale(1.5));
      if (!var1.isSilent()) {
         var0.levelEvent(null, 1024, var1.blockPosition(), 0);
      }

      WitherSkull var5 = new WitherSkull(var0, var1, var3);
      var5.setOwner(var1);
      var5.setDangerous(var2);
      var5.setPos(var4);
      var0.addFreshEntity(var5);
   }

   private static void summonVexes(ServerLevel var0, Evoker var1) {
      EntityType var2 = findEntityType("minecraft:vex");
      if (var2 != null) {
         for (int var3 = 0; var3 < 3; var3++) {
            BlockPos var4 = var1.blockPosition().offset(-2 + var1.getRandom().nextInt(5), 1, -2 + var1.getRandom().nextInt(5));
            if (var2.create(var0, EntitySpawnReason.MOB_SUMMONED) instanceof Vex var6) {
               var6.snapTo(var4, 0.0F, 0.0F);
               var6.finalizeSpawn(var0, var0.getCurrentDifficultyAt(var4), EntitySpawnReason.MOB_SUMMONED, null);
               var6.setOwner(var1);
               var6.setBoundOrigin(var4);
               var6.setLimitedLife(20 * (30 + var1.getRandom().nextInt(90)));
               var0.addFreshEntityWithPassengers(var6);
            }
         }

         var1.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, 1.0F);
      }
   }

   private static EntityType<?> findEntityType(String var0) {
      for (EntityType var2 : BuiltInRegistries.ENTITY_TYPE) {
         if (var0.equals(BuiltInRegistries.ENTITY_TYPE.getKey(var2).toString())) {
            return var2;
         }
      }

      return null;
   }

   private static void applyKnockback(LivingEntity var0, double var1, double var3, double var5) {
      double var7 = var1 * (1.0 - var0.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
      if (!(var7 <= 0.0)) {
         Vec3 var9 = new Vec3(var3, 0.0, var5).normalize().scale(var7);
         Vec3 var10 = var0.getDeltaMovement();
         var0.setDeltaMovement(var10.x * 0.5 - var9.x, Math.min(0.4, var10.y * 0.5 + var7), var10.z * 0.5 - var9.z);
         var0.syncVelocity = true;
      }
   }

   private static void spawnEvokerFangs(ServerLevel var0, Evoker var1) {
      Vec3 var2 = horizontalLook(var1);
      float var3 = (float)Math.atan2(var2.z, var2.x);

      for (int var4 = 1; var4 <= 8; var4++) {
         Vec3 var5 = var1.position().add(var2.scale(var4 * 1.25));
         double var6 = findGroundY(var0, var5.x, var1.getY() + 1.0, var5.z);
         var0.addFreshEntity(new EvokerFangs(var0, var5.x, var6, var5.z, var3, var4, var1));
      }

      var1.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, 1.0F);
   }

   private static double findGroundY(ServerLevel var0, double var1, double var3, double var5) {
      MutableBlockPos var7 = BlockPos.containing(var1, var3, var5).mutable();

      for (int var8 = 0; var8 < 6 && var7.getY() > var0.getMinY(); var8++) {
         if (var0.getBlockState(var7.below()).isCollisionShapeFullBlock(var0, var7.below())) {
            return var7.getY();
         }

         var7.move(Direction.DOWN);
      }

      return var3;
   }

   private static void performSonicBoom(ServerLevel var0, Warden var1, LivingEntity var2) {
      Vec3 var3 = var1.getEyePosition();
      Vec3 var4 = var2.getEyePosition().subtract(var3);
      Vec3 var5 = var4.normalize();

      for (int var6 = 1; var6 < (int)var4.length() + 7; var6++) {
         Vec3 var7 = var3.add(var5.scale(var6));
         var0.sendParticles(ParticleTypes.SONIC_BOOM, var7.x, var7.y, var7.z, 1, 0.0, 0.0, 0.0, 0.0);
      }

      var1.playSound(SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 1.0F);
      if (var2.hurtServer(var0, var0.damageSources().sonicBoom(var1), 10.0F)) {
         double var10 = 0.5 * (1.0 - var2.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
         double var8 = 2.5 * (1.0 - var2.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
         var2.push(var5.x * var8, var5.y * var10, var5.z * var8);
      }
   }

   private static LivingEntity findLookTarget(Mob var0, double var1, ServerPlayer var3) {
      Vec3 var4 = var0.getEyePosition();
      Vec3 var5 = var0.getViewVector(1.0F);
      Vec3 var6 = var4.add(var5.scale(var1));
      EntityHitResult var7 = ProjectileUtil.getEntityHitResult(
         var0,
         var4,
         var6,
         var0.getBoundingBox().expandTowards(var5.scale(var1)).inflate(1.0),
         var1x -> var1x != var3 && var1x instanceof LivingEntity var2 && var2.isAlive(),
         var1 * var1
      );
      return var7 != null && var7.getEntity() instanceof LivingEntity var8 ? var8 : null;
   }

   private static Vec3 horizontalLook(Entity var0) {
      Vec3 var1 = var0.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
      return var1.lengthSqr() > 1.0E-4 ? var1.normalize() : new Vec3(0.0, 0.0, 1.0);
   }
}
