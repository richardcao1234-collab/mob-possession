package dev.mobpossession.mixin;

import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Shulker.class)
public interface ShulkerInvoker {
   @Invoker("teleportSomewhere")
   boolean mobPossession$teleportSomewhere();
}
