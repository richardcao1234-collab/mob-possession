package dev.mobpossession.network;

import dev.mobpossession.MobPossession;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record ControlInputPayload(
   float forward,
   float strafe,
   float yaw,
   float pitch,
   boolean jump,
   boolean descend,
   boolean sprint,
   boolean attack,
   boolean ability,
   boolean secondaryAbility
) implements CustomPacketPayload {
   public static final Type<ControlInputPayload> TYPE = new Type<>(MobPossession.id("control"));
   public static final StreamCodec<FriendlyByteBuf, ControlInputPayload> STREAM_CODEC = CustomPacketPayload.codec(
      ControlInputPayload::write, ControlInputPayload::new
   );
   public static final ControlInputPayload IDLE = new ControlInputPayload(0.0F, 0.0F, 0.0F, 0.0F, false, false, false, false, false, false);

   private ControlInputPayload(FriendlyByteBuf buffer) {
      this(
         buffer.readFloat(),
         buffer.readFloat(),
         buffer.readFloat(),
         buffer.readFloat(),
         buffer.readBoolean(),
         buffer.readBoolean(),
         buffer.readBoolean(),
         buffer.readBoolean(),
         buffer.readBoolean(),
         buffer.readBoolean()
      );
   }

   private void write(FriendlyByteBuf buffer) {
      buffer.writeFloat(this.forward);
      buffer.writeFloat(this.strafe);
      buffer.writeFloat(this.yaw);
      buffer.writeFloat(this.pitch);
      buffer.writeBoolean(this.jump);
      buffer.writeBoolean(this.descend);
      buffer.writeBoolean(this.sprint);
      buffer.writeBoolean(this.attack);
      buffer.writeBoolean(this.ability);
      buffer.writeBoolean(this.secondaryAbility);
   }

   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
