package dev.mobpossession.server;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.level.block.Blocks;

public final class GuardianBeamServerTest implements ModInitializer {
    private static final BlockPos WALL = new BlockPos(8, 120, 10);
    private static final int WINDUP = 10;

    private Guardian guardian;
    private Axolotl prey;
    private GuardianBeam beam;
    private int scenario;
    private int ticks;
    private int trackingTicks;
    private boolean charging;
    private boolean complete;
    private float health;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void tick(MinecraftServer server) {
        if (complete) {
            return;
        }
        try {
            ServerLevel level = server.overworld();
            if (guardian == null) {
                prepare(level);
            } else if (!charging) {
                if (level.getEntity(prey.getId()) == prey) {
                    start(level);
                } else {
                    require(++trackingTicks < 100, "Prey never entered the server tracker");
                }
            } else {
                examine(level);
            }
            if (scenario == 4) {
                complete = true;
                System.out.println("GUARDIAN_BEAM_TEST_PASS");
                server.halt(false);
            }
        } catch (AssertionError | RuntimeException error) {
            complete = true;
            System.err.println("GUARDIAN_BEAM_TEST_FAIL");
            error.printStackTrace(System.err);
            server.halt(false);
        }
    }

    private void prepare(ServerLevel level) {
        level.setChunkForced(0, 0, true);
        level.getChunkAt(WALL);
        guardian = scenario == 1
            ? EntityTypes.ELDER_GUARDIAN.create(level, EntitySpawnReason.COMMAND)
            : EntityTypes.GUARDIAN.create(level, EntitySpawnReason.COMMAND);
        prey = EntityTypes.AXOLOTL.create(level, EntitySpawnReason.COMMAND);
        require(guardian != null && prey != null, "Create real vanilla guardian and axolotl");
        guardian.setPos(8.5, 120, 8.5);
        guardian.setNoAi(true);
        guardian.setNoGravity(true);
        prey.setPos(8.5, 120, 13.5);
        prey.setNoAi(true);
        prey.setNoGravity(true);
        require(level.addFreshEntity(guardian) && level.addFreshEntity(prey), "Spawn real vanilla entities");
        // These scenarios select only vanilla axolotls, so no player PvP context is needed.
        beam = new GuardianBeam(guardian, null);
    }

    private void start(ServerLevel level) {
        health = prey.getHealth();
        // Confirm this reject path uses an actual obstructing block in the server level.
        level.setBlockAndUpdate(WALL, Blocks.STONE.defaultBlockState());
        require(beam.start(prey) == 5 && !guardian.hasActiveAttackTarget(), "Reject obstructed prey");
        level.setBlockAndUpdate(WALL, Blocks.AIR.defaultBlockState());
        require(beam.start(prey) == WINDUP + guardian.getAttackDuration() + 1, "Begin valid charge");
        require(!guardian.hasActiveAttackTarget(), "No native beam before windup");
        charging = true;
    }

    private void examine(ServerLevel level) {
        ++ticks;
        beam.tick();
        int damageTick = WINDUP + guardian.getAttackDuration();
        if (ticks == WINDUP - 1) {
            require(!guardian.hasActiveAttackTarget() && prey.getHealth() == health, "Windup cannot hit or display beam early");
        } else if (ticks == WINDUP) {
            require(guardian.hasActiveAttackTarget() && prey.getHealth() == health, "Mark the native tracked target after windup");
            if (scenario == 2) {
                level.setBlockAndUpdate(WALL, Blocks.STONE.defaultBlockState());
            } else if (scenario == 3) {
                beam.stop();
            }
        } else if (ticks == WINDUP + 1 && scenario >= 2) {
            require(!guardian.hasActiveAttackTarget() && prey.getHealth() == health, "Cancellation clears the native target");
        } else if (ticks == damageTick - 1 && scenario < 2) {
            require(guardian.hasActiveAttackTarget() && prey.getHealth() == health, "A charging beam cannot damage before its duration");
        } else if (ticks == damageTick) {
            if (scenario < 2) {
                require(prey.getHealth() < health && !guardian.hasActiveAttackTarget(), "Native damage and cleared target after charge");
            } else {
                require(prey.getHealth() == health && !guardian.hasActiveAttackTarget(), "No delayed damage after cancellation");
            }
            System.out.println("GUARDIAN_BEAM_SCENARIO_PASS " + scenario + " ticks=" + ticks
                + " health=" + health + "->" + prey.getHealth());
            level.setBlockAndUpdate(WALL, Blocks.AIR.defaultBlockState());
            guardian.discard();
            prey.discard();
            guardian = null;
            charging = false;
            ticks = 0;
            trackingTicks = 0;
            ++scenario;
        }
    }

    private static void require(boolean result, String message) {
        if (!result) {
            throw new AssertionError(message);
        }
    }
}
