package dev.mobpossession.server;

import dev.mobpossession.mixin.SkeletonInvoker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public final class SkeletonAimSupport {
   private SkeletonAimSupport() {
   }

   public static int use(Mob var0) {
      if (var0 instanceof AbstractSkeleton var1 && var1.level() instanceof ServerLevel var2) {
         InteractionHand var8 = ProjectileUtil.getWeaponHoldingHand(var1, Items.BOW);
         ItemStack var4 = var1.getItemInHand(var8);
         ItemStack var5 = var1.getProjectile(var4);
         AbstractArrow var6 = ((SkeletonInvoker)var1).mobPossession$getArrow(var5, 1.0F, var4);
         Vec3 var7 = var1.getViewVector(1.0F).normalize();
         Projectile.spawnProjectileUsingShoot(var6, var2, var5, var7.x, var7.y, var7.z, 1.6F, 0.0F);
         var1.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (var1.getRandom().nextFloat() * 0.4F + 0.8F));
         return 20;
      } else {
         return 0;
      }
   }
}
