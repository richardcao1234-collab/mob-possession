package dev.mobpossession;

import dev.mobpossession.network.ControlInputPayload;
import dev.mobpossession.network.TogglePossessionPayload;
import dev.mobpossession.server.PossessionManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Disconnect;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MobPossession implements ModInitializer {
   public static final String MOD_ID = "mob_possession";
   public static final Logger LOGGER = LoggerFactory.getLogger("mob_possession");

   public void onInitialize() {
      PayloadTypeRegistry var1 = serverboundPayloadRegistry();
      var1.register(TogglePossessionPayload.TYPE, TogglePossessionPayload.STREAM_CODEC);
      var1.register(ControlInputPayload.TYPE, ControlInputPayload.STREAM_CODEC);
      ServerPlayNetworking.registerGlobalReceiver(
         TogglePossessionPayload.TYPE, (var0, var1x) -> PossessionManager.INSTANCE.toggle(var1x.player(), var0.targetEntityId())
      );
      ServerPlayNetworking.registerGlobalReceiver(ControlInputPayload.TYPE, (var0, var1x) -> PossessionManager.INSTANCE.updateInput(var1x.player(), var0));
      ServerTickEvents.END_SERVER_TICK.register(PossessionManager.INSTANCE::tick);
      ServerPlayConnectionEvents.DISCONNECT.register((Disconnect)(var0, var1x) -> PossessionManager.INSTANCE.stopPossessing(var0.player, false));
      ServerLifecycleEvents.SERVER_STOPPING.register(PossessionManager.INSTANCE::stopAll);
      LOGGER.info("Mob Possession initialized");
   }

   private static PayloadTypeRegistry serverboundPayloadRegistry() {
      for (String var3 : new String[]{"serverboundPlay", "playC2S"}) {
         try {
            return (PayloadTypeRegistry)PayloadTypeRegistry.class.getMethod(var3).invoke(null);
         } catch (ReflectiveOperationException var5) {
         }
      }

      throw new IllegalStateException("Unsupported Fabric networking API");
   }

   public static Identifier id(String var0) {
      return Identifier.fromNamespaceAndPath("mob_possession", var0);
   }
}
