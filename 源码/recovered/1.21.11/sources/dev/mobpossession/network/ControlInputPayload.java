package dev.mobpossession.network;

import dev.mobpossession.MobPossession;
import net.minecraft.class_2540;
import net.minecraft.class_8710;
import net.minecraft.class_9139;
import net.minecraft.class_8710.class_9154;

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
) implements class_8710 {
   public static final class_9154<ControlInputPayload> TYPE = new class_9154(MobPossession.id("control"));
   public static final class_9139<class_2540, ControlInputPayload> STREAM_CODEC = class_8710.method_56484(ControlInputPayload::write, ControlInputPayload::new);
   public static final ControlInputPayload IDLE = new ControlInputPayload(0.0F, 0.0F, 0.0F, 0.0F, false, false, false, false, false, false);

   private ControlInputPayload(class_2540 buffer) {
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

   private void write(class_2540 buffer) {
      buffer.method_52941(this.forward);
      buffer.method_52941(this.strafe);
      buffer.method_52941(this.yaw);
      buffer.method_52941(this.pitch);
      buffer.method_52964(this.jump);
      buffer.method_52964(this.descend);
      buffer.method_52964(this.sprint);
      buffer.method_52964(this.attack);
      buffer.method_52964(this.ability);
      buffer.method_52964(this.secondaryAbility);
   }

   public class_9154<? extends class_8710> method_56479() {
      return TYPE;
   }
}
