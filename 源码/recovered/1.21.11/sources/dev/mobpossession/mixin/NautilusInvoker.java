package dev.mobpossession.mixin;

import net.minecraft.class_12116;
import net.minecraft.class_1657;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(class_12116.class)
public interface NautilusInvoker {
   @Invoker("method_75152")
   void mobPossession$executeRidersJump(float jumpPower, class_1657 rider);
}
