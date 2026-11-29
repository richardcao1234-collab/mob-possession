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
   public static final Type<ControlInputPayload> TYPE = new Type(MobPossession.id("control"));
   public static final StreamCodec<FriendlyByteBuf, ControlInputPayload> STREAM_CODEC = CustomPacketPayload.codec(
      ControlInputPayload::write, ControlInputPayload::new
   );
   public static final ControlInputPayload IDLE = new ControlInputPayload(0.0F, 0.0F, 0.0F, 0.0F, false, false, false, false, false, false);

   private ControlInputPayload(FriendlyByteBuf var1) {
      this(
         var1.readFloat(),
         var1.readFloat(),
         var1.readFloat(),
         var1.readFloat(),
         var1.readBoolean(),
         var1.readBoolean(),
         var1.readBoolean(),
         var1.readBoolean(),
         var1.readBoolean(),
         var1.readBoolean()
      );
   }

   private void write(FriendlyByteBuf var1) {
      var1.writeFloat(this.forward);
      var1.writeFloat(this.strafe);
      var1.writeFloat(this.yaw);
      var1.writeFloat(this.pitch);
      var1.writeBoolean(this.jump);
      var1.writeBoolean(this.descend);
      var1.writeBoolean(this.sprint);
      var1.writeBoolean(this.attack);
      var1.writeBoolean(this.ability);
      var1.writeBoolean(this.secondaryAbility);
   }

   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
