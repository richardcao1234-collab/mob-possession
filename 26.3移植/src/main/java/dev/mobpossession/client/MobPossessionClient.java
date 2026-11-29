package dev.mobpossession.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.mobpossession.MobPossession;
import dev.mobpossession.network.ControlInputPayload;
import dev.mobpossession.network.TogglePossessionPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MobPossessionClient implements ClientModInitializer {
   private static final double TARGET_RANGE = 24.0;
   private static final Category CATEGORY = Category.register(MobPossession.id("controls"));
   private static final KeyMapping POSSESS_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mob_possession.possess", Type.KEYBOARD, InputConstants.KEY_R, CATEGORY));
   private static final KeyMapping SECONDARY_ABILITY_KEY = KeyMappingHelper.registerKeyMapping(
      new KeyMapping("key.mob_possession.secondary_ability", Type.KEYBOARD, InputConstants.KEY_G, CATEGORY)
   );

   public void onInitializeClient() {
      ClientTickEvents.END_CLIENT_TICK.register(MobPossessionClient::onClientTick);
   }

   private static void onClientTick(Minecraft var0) {
      if (var0.player != null && var0.level != null) {
         while (POSSESS_KEY.consumeClick()) {
            Entity var1 = var0.getCameraEntity();
            if (var1 instanceof Mob && var1 != var0.player) {
               ClientPlayNetworking.send(new TogglePossessionPayload(-1));
            } else {
               Mob var2 = findLookedAtMob(var0);
               if (var2 == null) {
                  var0.player.sendOverlayMessage(Component.translatable("message.mob_possession.no_target"));
               } else {
                  ClientPlayNetworking.send(new TogglePossessionPayload(var2.getId()));
               }
            }
         }

         Entity var7 = var0.getCameraEntity();
         if (var7 instanceof Mob var8 && var7 != var0.player) {
            float var3 = var0.player.getYRot();
            float var4 = var0.player.getXRot();
            var8.setYRot(var3);
            var8.setXRot(var4);
            var8.setYHeadRot(var3);
            var8.setYBodyRot(var3);
            float var5 = axis(var0.options.keyUp.isDown(), var0.options.keyDown.isDown());
            float var6 = axis(var0.options.keyLeft.isDown(), var0.options.keyRight.isDown());
            ClientPlayNetworking.send(
               new ControlInputPayload(
                  var5,
                  var6,
                  var3,
                  var4,
                  var0.options.keyJump.isDown(),
                  var0.options.keyShift.isDown(),
                  var0.options.keySprint.isDown(),
                  var0.options.keyAttack.isDown(),
                  var0.options.keyUse.isDown(),
                  SECONDARY_ABILITY_KEY.isDown()
               )
            );
         }
      }
   }

   private static Mob findLookedAtMob(Minecraft var0) {
      Entity var1 = var0.player;
      Vec3 var2 = var1.getEyePosition(1.0F);
      Vec3 var3 = var1.getViewVector(1.0F);
      Vec3 var4 = var2.add(var3.scale(24.0));
      HitResult var5 = var1.pick(24.0, 1.0F, false);
      double var6 = 576.0;
      if (var5 instanceof BlockHitResult && var5.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
         var6 = var2.distanceToSqr(var5.getLocation());
      }

      EntityHitResult var8 = ProjectileUtil.getEntityHitResult(
         var1, var2, var4, var1.getBoundingBox().expandTowards(var3.scale(24.0)).inflate(1.0), entity -> possessionTarget(entity) != null, var6
      );
      return var8 == null ? null : possessionTarget(var8.getEntity());
   }

   private static Mob possessionTarget(Entity entity) {
      Entity target = entity instanceof EnderDragonPart part ? part.parentMob : entity;
      return target instanceof Mob mob && mob.isAlive() ? mob : null;
   }

   private static float axis(boolean var0, boolean var1) {
      return var0 == var1 ? 0.0F : (var0 ? 1.0F : -1.0F);
   }
}
