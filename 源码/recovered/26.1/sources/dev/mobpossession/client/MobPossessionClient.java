package dev.mobpossession.client;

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
   private static final KeyMapping POSSESS_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mob_possession.possess", Type.KEYSYM, 82, CATEGORY));
   private static final KeyMapping SECONDARY_ABILITY_KEY = KeyMappingHelper.registerKeyMapping(
      new KeyMapping("key.mob_possession.secondary_ability", Type.KEYSYM, 71, CATEGORY)
   );

   public void onInitializeClient() {
      ClientTickEvents.END_CLIENT_TICK.register(MobPossessionClient::onClientTick);
   }

   private static void onClientTick(Minecraft client) {
      if (client.player != null && client.level != null) {
         while (POSSESS_KEY.consumeClick()) {
            Entity camera = client.getCameraEntity();
            if (camera instanceof Mob && camera != client.player) {
               ClientPlayNetworking.send(new TogglePossessionPayload(-1));
            } else {
               Mob target = findLookedAtMob(client);
               if (target == null) {
                  client.player.sendOverlayMessage(Component.translatable("message.mob_possession.no_target"));
               } else {
                  ClientPlayNetworking.send(new TogglePossessionPayload(target.getId()));
               }
            }
         }

         Entity camera = client.getCameraEntity();
         if (camera instanceof Mob mob && camera != client.player) {
            float yaw = client.player.getYRot();
            float pitch = client.player.getXRot();
            mob.setYRot(yaw);
            mob.setXRot(pitch);
            mob.setYHeadRot(yaw);
            mob.setYBodyRot(yaw);
            float forward = axis(client.options.keyUp.isDown(), client.options.keyDown.isDown());
            float strafe = axis(client.options.keyLeft.isDown(), client.options.keyRight.isDown());
            ClientPlayNetworking.send(
               new ControlInputPayload(
                  forward,
                  strafe,
                  yaw,
                  pitch,
                  client.options.keyJump.isDown(),
                  client.options.keyShift.isDown(),
                  client.options.keySprint.isDown(),
                  client.options.keyAttack.isDown(),
                  client.options.keyUse.isDown(),
                  SECONDARY_ABILITY_KEY.isDown()
               )
            );
         }
      }
   }

   private static Mob findLookedAtMob(Minecraft client) {
      Entity source = client.player;
      Vec3 from = source.getEyePosition(1.0F);
      Vec3 direction = source.getViewVector(1.0F);
      Vec3 to = from.add(direction.scale(24.0));
      HitResult blockHit = source.pick(24.0, 1.0F, false);
      double maxDistanceSquared = 576.0;
      if (blockHit instanceof BlockHitResult && blockHit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
         maxDistanceSquared = from.distanceToSqr(blockHit.getLocation());
      }

      EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
         source,
         from,
         to,
         source.getBoundingBox().expandTowards(direction.scale(24.0)).inflate(1.0),
         entity -> possessionTarget(entity) != null,
         maxDistanceSquared
      );
      return entityHit == null ? null : possessionTarget(entityHit.getEntity());
   }

   private static Mob possessionTarget(Entity entity) {
      Entity target = entity instanceof EnderDragonPart part ? part.parentMob : entity;
      return target instanceof Mob mob && mob.isAlive() ? mob : null;
   }

   private static float axis(boolean positive, boolean negative) {
      return positive == negative ? 0.0F : (positive ? 1.0F : -1.0F);
   }
}
