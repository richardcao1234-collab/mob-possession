package dev.mobpossession.mixin;

import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractNautilus.class)
public interface NautilusInvoker {
   @Invoker("executeRidersJump")
   void mobPossession$executeRidersJump(float jumpPower, Player rider);
}
