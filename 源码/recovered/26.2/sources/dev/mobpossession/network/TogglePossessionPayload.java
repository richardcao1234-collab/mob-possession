package dev.mobpossession.network;

import dev.mobpossession.MobPossession;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record TogglePossessionPayload(int targetEntityId) implements CustomPacketPayload {
   public static final Type<TogglePossessionPayload> TYPE = new Type<>(MobPossession.id("toggle"));
   public static final StreamCodec<FriendlyByteBuf, TogglePossessionPayload> STREAM_CODEC = CustomPacketPayload.codec(
      TogglePossessionPayload::write, TogglePossessionPayload::new
   );

   private TogglePossessionPayload(FriendlyByteBuf buffer) {
      this(buffer.readVarInt());
   }

   private void write(FriendlyByteBuf buffer) {
      buffer.writeVarInt(this.targetEntityId);
   }

   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
