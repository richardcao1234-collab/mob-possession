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
      PayloadTypeRegistry<?> registry = serverboundPayloadRegistry();
      registry.register(TogglePossessionPayload.TYPE, TogglePossessionPayload.STREAM_CODEC);
      registry.register(ControlInputPayload.TYPE, ControlInputPayload.STREAM_CODEC);
      ServerPlayNetworking.registerGlobalReceiver(
         TogglePossessionPayload.TYPE, (payload, context) -> PossessionManager.INSTANCE.toggle(context.player(), payload.targetEntityId())
      );
      ServerPlayNetworking.registerGlobalReceiver(
         ControlInputPayload.TYPE, (payload, context) -> PossessionManager.INSTANCE.updateInput(context.player(), payload)
      );
      ServerTickEvents.END_SERVER_TICK.register(PossessionManager.INSTANCE::tick);
      ServerPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, server) -> PossessionManager.INSTANCE.stopPossessing(handler.player, false));
      ServerLifecycleEvents.SERVER_STOPPING.register(PossessionManager.INSTANCE::stopAll);
      LOGGER.info("Mob Possession initialized");
   }

   private static PayloadTypeRegistry<?> serverboundPayloadRegistry() {
      for (String methodName : new String[]{"serverboundPlay", "playC2S"}) {
         try {
            return (PayloadTypeRegistry<?>)PayloadTypeRegistry.class.getMethod(methodName).invoke(null);
         } catch (ReflectiveOperationException var5) {
         }
      }

      throw new IllegalStateException("Unsupported Fabric networking API");
   }

   public static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath("mob_possession", path);
   }
}
