package dev.mobpossession.mixin;

import net.minecraft.class_1606;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(class_1606.class)
public interface ShulkerInvoker {
   @Invoker("method_7127")
   boolean mobPossession$teleportSomewhere();
}
