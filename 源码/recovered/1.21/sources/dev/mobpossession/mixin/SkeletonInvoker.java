package dev.mobpossession.mixin;

import net.minecraft.class_1547;
import net.minecraft.class_1665;
import net.minecraft.class_1799;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(class_1547.class)
public interface SkeletonInvoker {
   @Invoker("method_6996")
   class_1665 mobPossession$getArrow(class_1799 var1, float var2, class_1799 var3);
}
