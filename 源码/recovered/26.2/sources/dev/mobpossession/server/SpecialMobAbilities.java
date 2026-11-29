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
import net.minecraft.world.entity.monster.EnderMan;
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

   public static int use(Mob mob, ServerPlayer controller) {
      int var10000 = SulfurCubeSupport.usePrimary(mob, controller);
      if (var10000 != 0) {
         return var10000;
      }

      if (mob.level() instanceof ServerLevel level) {
         if (mob instanceof Armadillo armadillo) {
            if (armadillo.isScared()) {
               armadillo.rollOut();
            } else if (armadillo.isInLiquid()) {
               return 5;
            } else {
               armadillo.rollUp();
            }

            return 10;
         } else if (mob instanceof Pufferfish pufferfish) {
            boolean inflate = pufferfish.getPuffState() == 0;
            pufferfish.setPuffState(inflate ? 2 : 0);
            pufferfish.playSound(inflate ? SoundEvents.PUFFER_FISH_BLOW_UP : SoundEvents.PUFFER_FISH_BLOW_OUT, 1.0F, 1.0F);
            return 10;
         } else if (mob instanceof Camel camel && camel.getJumpCooldown() == 0 && camel.onGround()) {
            Vec3 direction = horizontalLook(camel);
            double jumpPower = camel.getAttributeValue(Attributes.JUMP_STRENGTH) + camel.getJumpBoostPower();
            camel.addDeltaMovement(direction.scale(22.2222F * camel.getAttributeValue(Attributes.MOVEMENT_SPEED)).add(0.0, 1.4285F * jumpPower, 0.0));
            camel.handleStartJump(100);
            return 55;
         } else if (mob instanceof AbstractNautilus nautilus && nautilus.getJumpCooldown() == 0) {
            float savedYaw = controller.getYRot();
            float savedPitch = controller.getXRot();
            try {
               controller.setYRot(nautilus.getYRot());
               controller.setXRot(nautilus.getXRot());
               ((NautilusInvoker)nautilus).mobPossession$executeRidersJump(1.0F, controller);
               nautilus.handleStartJump(100);
            } finally {
               controller.setYRot(savedYaw);
               controller.setXRot(savedPitch);
            }
            return 40;
         } else if (mob instanceof Ravager ravager) {
            ravager.playSound(SoundEvents.RAVAGER_ROAR, 1.0F, 1.0F);
            ((RavagerInvoker)ravager).mobPossession$roar();
            return 80;
         } else if (mob instanceof Silverfish silverfish) {
            mergeSilverfishIntoBlock(level, silverfish);
            return 10;
         } else {
            LivingEntity target = findLookTarget(mob, 64.0, controller);
            if (mob instanceof Goat goat) {
               if (target != null && target.distanceToSqr(goat) <= 49.0) {
                  goat.doHurtTarget(level, target);
                  double force = goat.isBaby() ? 1.0 : 2.5;
                  applyKnockback(target, force, goat.getX() - target.getX(), goat.getZ() - target.getZ());
                  goat.playSound(goat.isScreamingGoat() ? SoundEvents.GOAT_SCREAMING_RAM_IMPACT : SoundEvents.GOAT_RAM_IMPACT, 1.0F, 1.0F);
                  return goat.isScreamingGoat() ? 100 : 200;
               } else {
                  return 5;
               }
            } else if (mob instanceof Vex vex) {
               vex.setIsCharging(true);
               vex.setDeltaMovement(vex.getViewVector(1.0F).scale(1.2));
               vex.playSound(SoundEvents.VEX_CHARGE, 1.0F, 1.0F);
               return 20;
            } else if (mob instanceof Phantom phantom) {
               phantom.setDeltaMovement(phantom.getViewVector(1.0F).scale(1.4));
               phantom.playSound(SoundEvents.PHANTOM_SWOOP, 1.0F, 1.0F);
               return 20;
            } else if (mob instanceof Warden warden) {
               if (target != null && target.closerThan(warden, 15.0, 20.0)) {
                  performSonicBoom(level, warden, target);
                  return 40;
               } else {
                  return 5;
               }
            } else if (mob instanceof Ghast ghast) {
               shootGhastFireball(level, ghast);
               return 40;
            } else if (mob instanceof Blaze blaze) {
               shootBlazeFireball(level, blaze);
               return 8;
            } else if (mob instanceof Breeze breeze) {
               shootWindCharge(level, breeze);
               return 30;
            } else if (mob instanceof EnderDragon dragon) {
               shootDragonFireball(level, dragon);
               return 30;
            } else if (mob instanceof WitherBoss wither) {
               shootWitherSkull(level, wither, false);
               return 10;
            } else if (mob instanceof Shulker shulker) {
               if (target != null) {
                  level.addFreshEntity(new ShulkerBullet(level, shulker, target, shulker.getAttachFace().getAxis()));
                  shulker.playSound(SoundEvents.SHULKER_SHOOT, 2.0F, 1.0F);
                  return 20;
               } else {
                  ((ShulkerInvoker)shulker).mobPossession$teleportSomewhere();
                  return 20;
               }
            } else if (mob instanceof Evoker evoker) {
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

   public static int useSecondary(Mob mob, ServerPlayer controller) {
      int var10000 = SulfurCubeSupport.useSecondary(mob, controller);
      if (var10000 != 0) {
         return var10000;
      }

      if (mob.level() instanceof ServerLevel level) {
         if (mob instanceof WitherBoss wither) {
            shootWitherSkull(level, wither, true);
            return 40;
         } else if (mob instanceof Evoker evoker) {
            summonVexes(level, evoker);
            return 340;
         } else if (mob instanceof Illusioner illusioner) {
            LivingEntity target = findLookTarget(illusioner, 32.0, controller);
            if (target != null) {
               target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 400), illusioner);
            } else {
               illusioner.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 1200));
            }

            illusioner.playSound(SoundEvents.ILLUSIONER_CAST_SPELL, 1.0F, 1.0F);
            return target != null ? 180 : 340;
         } else if (mob instanceof Shulker shulker) {
            ((ShulkerInvoker)shulker).mobPossession$teleportSomewhere();
            return 20;
         } else if (mob instanceof EnderMan enderMan) {
            Vec3 destination = enderMan.position().add(enderMan.getViewVector(1.0F).scale(16.0));
            enderMan.randomTeleport(destination.x, destination.y, destination.z, true);
            return 20;
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   private static void mergeSilverfishIntoBlock(ServerLevel level, Silverfish silverfish) {
      if ((Boolean)level.getGameRules().get(GameRules.MOB_GRIEFING)) {
         Vec3 from = silverfish.getEyePosition();
         Vec3 to = from.add(silverfish.getViewVector(1.0F).scale(2.5));
         BlockHitResult hit = level.clip(new ClipContext(from, to, Block.OUTLINE, Fluid.NONE, silverfish));
         if (hit.getType() != Type.MISS) {
            BlockPos pos = hit.getBlockPos();
            BlockState state = level.getBlockState(pos);
            if (InfestedBlock.isCompatibleHostBlock(state)) {
               level.setBlock(pos, InfestedBlock.infestedStateByHost(state), 3);
               silverfish.spawnAnim();
               silverfish.discard();
            }
         }
      }
   }

   private static void shootGhastFireball(ServerLevel level, Ghast ghast) {
      Vec3 direction = ghast.getViewVector(1.0F).normalize();
      Vec3 spawn = ghast.getEyePosition().add(direction.scale(4.0));
      level.levelEvent(null, 1016, ghast.blockPosition(), 0);
      LargeFireball fireball = new LargeFireball(level, ghast, direction, ghast.getExplosionPower());
      fireball.setPos(spawn);
      level.addFreshEntity(fireball);
   }

   private static void shootBlazeFireball(ServerLevel level, Blaze blaze) {
      Vec3 direction = blaze.getViewVector(1.0F).normalize();
      level.levelEvent(null, 1018, blaze.blockPosition(), 0);
      SmallFireball fireball = new SmallFireball(level, blaze, direction);
      fireball.setPos(blaze.getEyePosition().add(direction));
      level.addFreshEntity(fireball);
   }

   private static void shootWindCharge(ServerLevel level, Breeze breeze) {
      Vec3 direction = breeze.getViewVector(1.0F);
      Projectile.spawnProjectileUsingShoot(new BreezeWindCharge(breeze, level), level, ItemStack.EMPTY, direction.x, direction.y, direction.z, 0.7F, 0.0F);
      breeze.playSound(SoundEvents.BREEZE_SHOOT, 1.5F, 1.0F);
   }

   private static void shootDragonFireball(ServerLevel level, EnderDragon dragon) {
      Vec3 direction = dragon.getViewVector(1.0F).normalize();
      DragonFireball fireball = new DragonFireball(level, dragon, direction);
      fireball.setPos(dragon.getEyePosition().add(direction.scale(2.0)));
      level.addFreshEntity(fireball);
   }

   private static void shootWitherSkull(ServerLevel level, WitherBoss wither, boolean dangerous) {
      Vec3 direction = wither.getViewVector(1.0F).normalize();
      Vec3 spawn = wither.getEyePosition().add(direction.scale(1.5));
      if (!wither.isSilent()) {
         level.levelEvent(null, 1024, wither.blockPosition(), 0);
      }

      WitherSkull skull = new WitherSkull(level, wither, direction);
      skull.setOwner(wither);
      skull.setDangerous(dangerous);
      skull.setPos(spawn);
      level.addFreshEntity(skull);
   }

   private static void summonVexes(ServerLevel level, Evoker evoker) {
      EntityType<?> vexType = findEntityType("minecraft:vex");
      if (vexType != null) {
         for (int i = 0; i < 3; i++) {
            BlockPos pos = evoker.blockPosition().offset(-2 + evoker.getRandom().nextInt(5), 1, -2 + evoker.getRandom().nextInt(5));
            if (vexType.create(level, EntitySpawnReason.MOB_SUMMONED) instanceof Vex vex) {
               vex.snapTo(pos, 0.0F, 0.0F);
               vex.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.MOB_SUMMONED, null);
               vex.setOwner(evoker);
               vex.setBoundOrigin(pos);
               vex.setLimitedLife(20 * (30 + evoker.getRandom().nextInt(90)));
               level.addFreshEntityWithPassengers(vex);
            }
         }

         evoker.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, 1.0F);
      }
   }

   private static EntityType<?> findEntityType(String id) {
      for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
         if (id.equals(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString())) {
            return type;
         }
      }

      return null;
   }

   private static void applyKnockback(LivingEntity target, double force, double x, double z) {
      double strength = force * (1.0 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
      if (!(strength <= 0.0)) {
         Vec3 horizontal = new Vec3(x, 0.0, z).normalize().scale(strength);
         Vec3 movement = target.getDeltaMovement();
         target.setDeltaMovement(movement.x * 0.5 - horizontal.x, Math.min(0.4, movement.y * 0.5 + strength), movement.z * 0.5 - horizontal.z);
         target.hurtMarked = true;
      }
   }

   private static void spawnEvokerFangs(ServerLevel level, Evoker evoker) {
      Vec3 direction = horizontalLook(evoker);
      float rotation = (float)Math.atan2(direction.z, direction.x);

      for (int i = 1; i <= 8; i++) {
         Vec3 point = evoker.position().add(direction.scale(i * 1.25));
         double groundY = findGroundY(level, point.x, evoker.getY() + 1.0, point.z);
         level.addFreshEntity(new EvokerFangs(level, point.x, groundY, point.z, rotation, i, evoker));
      }

      evoker.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, 1.0F);
   }

   private static double findGroundY(ServerLevel level, double x, double startY, double z) {
      MutableBlockPos pos = BlockPos.containing(x, startY, z).mutable();

      for (int i = 0; i < 6 && pos.getY() > level.getMinY(); i++) {
         if (level.getBlockState(pos.below()).isCollisionShapeFullBlock(level, pos.below())) {
            return pos.getY();
         }

         pos.move(Direction.DOWN);
      }

      return startY;
   }

   private static void performSonicBoom(ServerLevel level, Warden warden, LivingEntity target) {
      Vec3 source = warden.getEyePosition();
      Vec3 delta = target.getEyePosition().subtract(source);
      Vec3 direction = delta.normalize();

      for (int i = 1; i < (int)delta.length() + 7; i++) {
         Vec3 particle = source.add(direction.scale(i));
         level.sendParticles(ParticleTypes.SONIC_BOOM, particle.x, particle.y, particle.z, 1, 0.0, 0.0, 0.0, 0.0);
      }

      warden.playSound(SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 1.0F);
      if (target.hurtServer(level, level.damageSources().sonicBoom(warden), 10.0F)) {
         double vertical = 0.5 * (1.0 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
         double horizontal = 2.5 * (1.0 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
         target.push(direction.x * horizontal, direction.y * vertical, direction.z * horizontal);
      }
   }

   private static LivingEntity findLookTarget(Mob source, double reach, ServerPlayer controller) {
      Vec3 from = source.getEyePosition();
      Vec3 direction = source.getViewVector(1.0F);
      Vec3 to = from.add(direction.scale(reach));
      EntityHitResult hit = ProjectileUtil.getEntityHitResult(
         source,
         from,
         to,
         source.getBoundingBox().expandTowards(direction.scale(reach)).inflate(1.0),
         entity -> entity != controller && entity instanceof LivingEntity livingx && livingx.isAlive(),
         reach * reach
      );
      return hit != null && hit.getEntity() instanceof LivingEntity living ? living : null;
   }

   private static Vec3 horizontalLook(Entity entity) {
      Vec3 direction = entity.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
      return direction.lengthSqr() > 1.0E-4 ? direction.normalize() : new Vec3(0.0, 0.0, 1.0);
   }
}
