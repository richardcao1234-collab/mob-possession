package dev.mobpossession.mixin;

import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractSkeleton.class)
public interface SkeletonInvoker {
   @Invoker("getArrow")
   AbstractArrow mobPossession$getArrow(ItemStack var1, float var2, ItemStack var3);
}
