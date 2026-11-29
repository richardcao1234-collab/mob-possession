package dev.mobpossession.server;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEvent.Context;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class EndermanAbilityFix {
   private EndermanAbilityFix() {
   }

   public static int use(Mob var0, ServerPlayer var1) {
      if (var0 instanceof EnderMan var2) {
         if (interactWithBlock(var2)) {
            return 6;
         }

         Vec3 var3 = var2.position().add(var2.getViewVector(1.0F).scale(16.0));
         return var2.randomTeleport(var3.x, var3.y, var3.z, true) ? 20 : 5;
      } else {
         return 0;
      }
   }

   private static boolean interactWithBlock(EnderMan var0) {
      if (!(var0.level() instanceof ServerLevel var2)) {
         return false;
      } else {
         Vec3 var3 = var0.getEyePosition();
         Vec3 var4 = var3.add(var0.getViewVector(1.0F).scale(6.0));
         BlockHitResult var5 = var2.clip(new ClipContext(var3, var4, Block.OUTLINE, Fluid.NONE, var0));
         if (var5.getType() != Type.MISS && (Boolean)var2.getGameRules().get(GameRules.MOB_GRIEFING)) {
            BlockState var6 = var0.getCarriedBlock();
            if (var6 == null) {
               BlockPos var13 = var5.getBlockPos();
               BlockState var14 = var2.getBlockState(var13);
               if (!var14.is(BlockTags.ENDERMAN_HOLDABLE)) {
                  return false;
               }

               if (!var2.removeBlock(var13, false)) {
                  return false;
               }

               var2.gameEvent(GameEvent.BLOCK_DESTROY, var13, Context.of(var0, var14));
               var0.setCarriedBlock(var14.getBlock().defaultBlockState());
               return true;
            } else {
               BlockPos var7 = var5.getBlockPos().relative(var5.getDirection());
               BlockState var8 = var2.getBlockState(var7);
               BlockPos var9 = var7.below();
               BlockState var10 = var2.getBlockState(var9);
               BlockState var11 = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(var6, var2, var7);
               boolean var12 = var8.isAir()
                  && !var10.isAir()
                  && !var10.is(Blocks.BEDROCK)
                  && var10.isCollisionShapeFullBlock(var2, var9)
                  && var11.canSurvive(var2, var7)
                  && var2.getEntities(var0, AABB.unitCubeFromLowerCorner(Vec3.atLowerCornerOf(var7))).isEmpty();
               if (!var12) {
                  return false;
               }

               if (!var2.setBlock(var7, var11, 3)) {
                  return false;
               }

               var2.gameEvent(GameEvent.BLOCK_PLACE, var7, Context.of(var0, var11));
               var0.setCarriedBlock(null);
               return true;
            }
         } else {
            return false;
         }
      }
   }
}
