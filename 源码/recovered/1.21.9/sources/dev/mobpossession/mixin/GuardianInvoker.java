package dev.mobpossession.mixin;

import net.minecraft.class_1577;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(class_1577.class)
public interface GuardianInvoker {
   @Invoker("method_7060")
   void mobPossession$setActiveAttackTarget(int entityId);
}
