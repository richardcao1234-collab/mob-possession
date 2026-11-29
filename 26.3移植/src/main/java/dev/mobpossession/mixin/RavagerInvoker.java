package dev.mobpossession.mixin;

import net.minecraft.world.entity.monster.Ravager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Ravager.class)
public interface RavagerInvoker {
   @Invoker("roar")
   void mobPossession$roar();
}
