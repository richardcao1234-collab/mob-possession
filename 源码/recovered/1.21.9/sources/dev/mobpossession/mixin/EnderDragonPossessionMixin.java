package dev.mobpossession.mixin;

import dev.mobpossession.server.PossessionManager;
import net.minecraft.class_3218;
import net.minecraft.class_3532;
import net.minecraft.class_1313;
import net.minecraft.class_1510;
import net.minecraft.class_1521;
import net.minecraft.class_1527;
import net.minecraft.class_1657;
import net.minecraft.class_243;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(class_1510.class)
abstract class EnderDragonPossessionMixin {
    @Redirect(
        method = "method_6007",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/class_1510;method_5987()Z")
    )
    private boolean mobPossession$respectNoAiOutsideControl(class_1510 dragon) {
        return dragon.method_5987() && !mobPossession$showControlledPose(dragon);
    }

    @Redirect(
        method = "method_6007",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/class_1521;method_6855(Lnet/minecraft/class_3218;)V"),
        require = 2
    )
    private void mobPossession$tickUncontrolledPhase(class_1521 phase, class_3218 level) {
        class_1510 dragon = (class_1510) (Object) this;
        if (!mobPossession$hasServerControl(dragon)) {
            phase.method_6855(level);
        }
    }

    @Redirect(
        method = "method_6007",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/class_1521;method_6853()V")
    )
    private void mobPossession$tickUncontrolledClientPhase(class_1521 phase) {
        if (!mobPossession$showControlledPose((class_1510) (Object) this)) {
            phase.method_6853();
        }
    }

    @Redirect(
        method = "method_6007",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/class_1521;method_6851()Lnet/minecraft/class_243;")
    )
    private class_243 mobPossession$moveWithPlayerInput(class_1521 phase) {
        class_1510 dragon = (class_1510) (Object) this;
        if (!mobPossession$hasServerControl(dragon) || !PossessionManager.INSTANCE.applyControl(dragon)) {
            return phase.method_6851();
        }

        class_243 movement = dragon.method_18798();
        if (movement.method_1027() < 1.0e-6) {
            dragon.method_18799(class_243.field_1353);
        } else {
            dragon.method_5784(class_1313.field_6308, dragon.field_7027 ? movement.method_1021(0.8) : movement);
        }
        return null;
    }

    @Redirect(
        method = "method_6007",
        slice = @Slice(
            from = @At(value = "INVOKE", target = "Lnet/minecraft/class_1510;method_5987()Z"),
            to = @At(value = "INVOKE", target = "Lnet/minecraft/class_1521;method_6853()V")
        ),
        at = @At(value = "INVOKE", target = "Lnet/minecraft/class_1510;method_36454()F")
    )
    private float mobPossession$recordModelYaw(class_1510 dragon) {
        return mobPossession$modelYaw(dragon);
    }

    @Redirect(
        method = "method_6007",
        slice = @Slice(from = @At(value = "INVOKE", target =
            "Lnet/minecraft/class_1510;method_5784(Lnet/minecraft/class_1313;Lnet/minecraft/class_243;)V", ordinal = 1)),
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/class_1510;method_36454()F"),
        require = 5
    )
    private float mobPossession$rotatePartsWithModel(class_1510 dragon) {
        return mobPossession$modelYaw(dragon);
    }

    @Redirect(
        method = "method_6825(Lnet/minecraft/class_3218;Ljava/util/List;)V",
        at = @At(value = "INVOKE", target =
            "Lnet/minecraft/class_1521;method_6848()Z")
    )
    private boolean mobPossession$suppressWingContactDamage(class_1521 phase) {
        return PossessionManager.INSTANCE.isPossessed((class_1510) (Object) this) || phase.method_6848();
    }

    @Inject(
        method = "method_6827(Lnet/minecraft/class_3218;Ljava/util/List;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mobPossession$suppressHeadContactDamage(CallbackInfo callback) {
        if (PossessionManager.INSTANCE.isPossessed((class_1510) (Object) this)) {
            callback.cancel();
        }
    }

    @Unique
    private static float mobPossession$modelYaw(class_1510 dragon) {
        float yaw = dragon.method_36454();
        // The dragon's model and parts face opposite to the camera's view vector.
        return mobPossession$showControlledPose(dragon) ? class_3532.method_15393(yaw + 180.0F) : yaw;
    }

    @Unique
    private static boolean mobPossession$showControlledPose(class_1510 dragon) {
        if (!dragon.method_73183().method_8608()) {
            return mobPossession$hasServerControl(dragon);
        }
        return dragon.method_6831().method_6864().method_6849() != class_1527.field_7068
            && dragon.method_5703(entity -> entity instanceof class_1657 player && player.method_7325());
    }

    @Unique
    private static boolean mobPossession$hasServerControl(class_1510 dragon) {
        return dragon.method_6831().method_6864().method_6849() != class_1527.field_7068
            && PossessionManager.INSTANCE.isPossessed(dragon);
    }
}
