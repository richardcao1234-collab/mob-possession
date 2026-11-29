package dev.mobpossession.mixin;

import net.minecraft.class_1584;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(class_1584.class)
public interface RavagerInvoker {
   @Invoker("method_7071")
   void mobPossession$roar();
}
