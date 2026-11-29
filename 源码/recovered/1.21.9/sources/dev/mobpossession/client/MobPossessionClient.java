package dev.mobpossession.client;

import dev.mobpossession.MobPossession;
import dev.mobpossession.network.ControlInputPayload;
import dev.mobpossession.network.TogglePossessionPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.class_1297;
import net.minecraft.class_1308;
import net.minecraft.class_1508;
import net.minecraft.class_1675;
import net.minecraft.class_239;
import net.minecraft.class_243;
import net.minecraft.class_2561;
import net.minecraft.class_304;
import net.minecraft.class_310;
import net.minecraft.class_3965;
import net.minecraft.class_3966;
import net.minecraft.class_239.class_240;
import net.minecraft.class_304.class_11900;
import net.minecraft.class_3675.class_307;

@Environment(EnvType.CLIENT)
public final class MobPossessionClient implements ClientModInitializer {
   private static final double TARGET_RANGE = 24.0;
   private static final class_11900 CATEGORY = class_11900.method_74698(MobPossession.id("controls"));
   private static final class_304 POSSESS_KEY = KeyBindingHelper.registerKeyBinding(
      new class_304("key.mob_possession.possess", class_307.field_1668, 82, CATEGORY)
   );
   private static final class_304 SECONDARY_ABILITY_KEY = KeyBindingHelper.registerKeyBinding(
      new class_304("key.mob_possession.secondary_ability", class_307.field_1668, 71, CATEGORY)
   );

   public void onInitializeClient() {
      ClientTickEvents.END_CLIENT_TICK.register(MobPossessionClient::onClientTick);
   }

   private static void onClientTick(class_310 client) {
      if (client.field_1724 != null && client.field_1687 != null) {
         while (POSSESS_KEY.method_1436()) {
            class_1297 camera = client.method_1560();
            if (camera instanceof class_1308 && camera != client.field_1724) {
               ClientPlayNetworking.send(new TogglePossessionPayload(-1));
            } else {
               class_1308 target = findLookedAtMob(client);
               if (target == null) {
                  client.field_1724.method_7353(class_2561.method_43471("message.mob_possession.no_target"), true);
               } else {
                  ClientPlayNetworking.send(new TogglePossessionPayload(target.method_5628()));
               }
            }
         }

         class_1297 camera = client.method_1560();
         if (camera instanceof class_1308 mob && camera != client.field_1724) {
            float yaw = client.field_1724.method_36454();
            float pitch = client.field_1724.method_36455();
            mob.method_36456(yaw);
            mob.method_36457(pitch);
            mob.method_5847(yaw);
            mob.method_5636(yaw);
            ClientPlayNetworking.send(
               new ControlInputPayload(
                  axis(client.field_1690.field_1894.method_1434(), client.field_1690.field_1881.method_1434()),
                  axis(client.field_1690.field_1913.method_1434(), client.field_1690.field_1849.method_1434()),
                  yaw,
                  pitch,
                  client.field_1690.field_1903.method_1434(),
                  client.field_1690.field_1832.method_1434(),
                  client.field_1690.field_1867.method_1434(),
                  client.field_1690.field_1886.method_1434(),
                  client.field_1690.field_1904.method_1434(),
                  SECONDARY_ABILITY_KEY.method_1434()
               )
            );
         }
      }
   }

   private static class_1308 findLookedAtMob(class_310 client) {
      class_1297 source = client.field_1724;
      class_243 from = source.method_5836(1.0F);
      class_243 direction = source.method_5828(1.0F);
      class_243 to = from.method_1019(direction.method_1021(24.0));
      class_239 blockHit = source.method_5745(24.0, 1.0F, false);
      double maxDistanceSquared = 576.0;
      if (blockHit instanceof class_3965 && blockHit.method_17783() != class_240.field_1333) {
         maxDistanceSquared = from.method_1025(blockHit.method_17784());
      }

      class_3966 entityHit = class_1675.method_18075(
         source,
         from,
         to,
         source.method_5829().method_18804(direction.method_1021(24.0)).method_1014(1.0),
         entity -> possessionTarget(entity) != null,
         maxDistanceSquared
      );
      return entityHit == null ? null : possessionTarget(entityHit.method_17782());
   }

   private static class_1308 possessionTarget(class_1297 entity) {
      class_1297 target = entity instanceof class_1508 part ? part.field_7007 : entity;
      return target instanceof class_1308 mob && mob.method_5805() ? mob : null;
   }

   private static float axis(boolean positive, boolean negative) {
      return positive == negative ? 0.0F : (positive ? 1.0F : -1.0F);
   }
}
