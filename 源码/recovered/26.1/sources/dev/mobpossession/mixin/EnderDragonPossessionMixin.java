package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragon.class)
abstract class EnderDragonPossessionMixin {
    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;isNoAi()Z")
    )
    private boolean mobPossession$respectNoAiOutsideControl(EnderDragon dragon) {
        return dragon.isNoAi() && !mobPossession$showControlledPose(dragon);
    }

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/boss/enderdragon/phases/DragonPhaseInstance;doServerTick(Lnet/minecraft/server/level/ServerLevel;)V"),
        require = 2
    )
    private void mobPossession$tickUncontrolledPhase(DragonPhaseInstance phase, ServerLevel level) {
        EnderDragon dragon = (EnderDragon) (Object) this;
        if (!mobPossession$hasServerControl(dragon)) {
            phase.doServerTick(level);
        }
    }

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/boss/enderdragon/phases/DragonPhaseInstance;doClientTick()V")
    )
    private void mobPossession$tickUncontrolledClientPhase(DragonPhaseInstance phase) {
        if (!mobPossession$showControlledPose((EnderDragon) (Object) this)) {
            phase.doClientTick();
        }
    }

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/boss/enderdragon/phases/DragonPhaseInstance;getFlyTargetLocation()Lnet/minecraft/world/phys/Vec3;")
    )
    private Vec3 mobPossession$moveWithPlayerInput(DragonPhaseInstance phase) {
        EnderDragon dragon = (EnderDragon) (Object) this;
        if (!mobPossession$hasServerControl(dragon) || !PossessionManager.INSTANCE.applyControl(dragon)) {
            return phase.getFlyTargetLocation();
        }

        Vec3 movement = dragon.getDeltaMovement();
        if (movement.lengthSqr() < 1.0e-6) {
            dragon.setDeltaMovement(Vec3.ZERO);
        } else {
            dragon.move(MoverType.SELF, dragon.inWall ? movement.scale(0.8) : movement);
        }
        return null;
    }

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;getYRot()F", ordinal = 1)
    )
    private float mobPossession$recordModelYaw(EnderDragon dragon) {
        return mobPossession$modelYaw(dragon);
    }

    @Redirect(
        method = "aiStep",
        slice = @Slice(from = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;applyEffectsFromBlocks()V")),
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;getYRot()F"),
        require = 5
    )
    private float mobPossession$rotatePartsWithModel(EnderDragon dragon) {
        return mobPossession$modelYaw(dragon);
    }

    @Redirect(
        method = "knockBack(Lnet/minecraft/server/level/ServerLevel;Ljava/util/List;)V",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/boss/enderdragon/phases/DragonPhaseInstance;isSitting()Z")
    )
    private boolean mobPossession$suppressWingContactDamage(DragonPhaseInstance phase) {
        return PossessionManager.INSTANCE.isPossessed((EnderDragon) (Object) this) || phase.isSitting();
    }

    @Inject(
        method = "hurt(Lnet/minecraft/server/level/ServerLevel;Ljava/util/List;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mobPossession$suppressHeadContactDamage(CallbackInfo callback) {
        if (PossessionManager.INSTANCE.isPossessed((EnderDragon) (Object) this)) {
            callback.cancel();
        }
    }

    @Unique
    private static float mobPossession$modelYaw(EnderDragon dragon) {
        float yaw = dragon.getYRot();
        // The dragon's model and parts face opposite to the camera's view vector.
        return mobPossession$showControlledPose(dragon) ? Mth.wrapDegrees(yaw + 180.0F) : yaw;
    }

    @Unique
    private static boolean mobPossession$showControlledPose(EnderDragon dragon) {
        if (!dragon.level().isClientSide()) {
            return mobPossession$hasServerControl(dragon);
        }
        return dragon.getPhaseManager().getCurrentPhase().getPhase() != EnderDragonPhase.DYING
            && dragon.hasPassenger(entity -> entity instanceof Player player && player.isSpectator());
    }

    @Unique
    private static boolean mobPossession$hasServerControl(EnderDragon dragon) {
        return dragon.getPhaseManager().getCurrentPhase().getPhase() != EnderDragonPhase.DYING
            && PossessionManager.INSTANCE.isPossessed(dragon);
    }
}
