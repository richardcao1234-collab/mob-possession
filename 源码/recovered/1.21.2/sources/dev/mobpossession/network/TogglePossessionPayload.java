package dev.mobpossession.network;

import dev.mobpossession.MobPossession;
import net.minecraft.class_2540;
import net.minecraft.class_8710;
import net.minecraft.class_9139;
import net.minecraft.class_8710.class_9154;

public record TogglePossessionPayload(int targetEntityId) implements class_8710 {
   public static final class_9154<TogglePossessionPayload> TYPE = new class_9154(MobPossession.id("toggle"));
   public static final class_9139<class_2540, TogglePossessionPayload> STREAM_CODEC = class_8710.method_56484(
      TogglePossessionPayload::write, TogglePossessionPayload::new
   );

   private TogglePossessionPayload(class_2540 buffer) {
      this(buffer.method_10816());
   }

   private void write(class_2540 buffer) {
      buffer.method_10804(this.targetEntityId);
   }

   public class_9154<? extends class_8710> method_56479() {
      return TYPE;
   }
}
