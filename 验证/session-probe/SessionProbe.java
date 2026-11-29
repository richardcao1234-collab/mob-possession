package dev.mobpossession.verification;

import com.google.gson.GsonBuilder;
import dev.mobpossession.server.PossessionManager;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SessionProbe implements DedicatedServerModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("mob-possession-session-probe");
    private static final PossessionManager MANAGER = PossessionManager.INSTANCE;
    private static final Path READY = Path.of("session-probe-disconnect.ready");
    private static final Path REPORT_PATH = Path.of("session-probe-results.json");
    private static final int Y = 151;
    private static final Vec3 ALPHA_START = new Vec3(8.5, Y, 5.5);
    private static final Vec3 BETA_START = new Vec3(11.5, Y, 5.5);
    private static final Vec3 MOB_START = new Vec3(8.5, Y, 10.5);

    private final List<Scenario> scenarios = new ArrayList<>();
    private Phase phase = Phase.CONNECT;
    private ServerPlayer alpha;
    private ServerPlayer beta;
    private Mob target;
    private Snapshot origin;
    private int remainingDisconnectTicks;

    private enum Phase { CONNECT, RETURN_FROM_DIMENSION, RETURN_AFTER_DEATH, SIGNAL_DISCONNECT, WAIT_FOR_DISCONNECT, DONE }

    @Override
    public void onInitializeServer() {
        if (Boolean.getBoolean("mobpossession.sessionProbe")) {
            ServerTickEvents.END_SERVER_TICK.register(this::tick);
        }
    }

    private void tick(MinecraftServer server) {
        if (phase == Phase.DONE || !server.getLocalIp().equals("127.0.0.1")) {
            return;
        }
        try {
            switch (phase) {
                case CONNECT -> beginWhenJoined(server);
                case RETURN_FROM_DIMENSION -> checkDimensionAndBeginTargetDeath(server);
                case RETURN_AFTER_DEATH -> checkTargetDeathAndBeginDisconnect(server);
                case SIGNAL_DISCONNECT -> requestDisconnect();
                case WAIT_FOR_DISCONNECT -> checkDisconnect(server);
                case DONE -> {}
            }
        } catch (Exception | LinkageError error) {
            LOG.error("Session probe failed during {}", phase, error);
            finish(error.toString());
        }
    }

    private void beginWhenJoined(MinecraftServer server) {
        alpha = server.getPlayerList().getPlayerByName("SessionAlpha");
        beta = server.getPlayerList().getPlayerByName("SessionBeta");
        if (!loopback(alpha) || !loopback(beta)) {
            return;
        }
        ServerLevel world = server.overworld();
        world.getGameRules().set(GameRules.MOB_GRIEFING, false, server);
        world.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        world.getGameRules().set(GameRules.SPAWN_MONSTERS, false, server);
        for (BlockPos position : BlockPos.betweenClosed(0, Y - 1, 0, 16, Y - 1, 16)) {
            world.setBlock(position, Blocks.STONE.defaultBlockState(), 2);
        }
        preparePlayer(alpha, world, ALPHA_START, GameType.ADVENTURE);
        preparePlayer(beta, world, BETA_START, GameType.SURVIVAL);
        target = spawnCow(world);
        origin = Snapshot.capture(alpha);
        acquire(alpha);
        runScenario("second_client_contention", () -> {
            Snapshot originalBeta = Snapshot.capture(beta);
            MANAGER.toggle(beta, target.getId());
            require(!MANAGER.isPossessing(beta), "Second player took an already owned Mob");
            require(beta.getCamera() == beta && beta.getVehicle() == null,
                    "Second player's camera or riding was changed");
            originalBeta.check(beta);
            checkPossession(alpha);
        });
        ServerLevel nether = server.getLevel(Level.NETHER);
        require(nether != null, "Dedicated server has no Nether");
        require(alpha.teleportTo(nether, 8.5, Y, 5.5, Set.of(), 17.0F, 10.0F, true),
                "Could not teleport the connected mounted player to the Nether");
        require(alpha.level() == nether, "Teleport did not change the player's dimension");
        phase = Phase.RETURN_FROM_DIMENSION;
    }

    private void checkDimensionAndBeginTargetDeath(MinecraftServer server) {
        runScenario("cross_dimension_restoration", () -> {
            requireReleased(alpha);
            origin.check(alpha);
        });
        resetTarget();
        preparePlayer(alpha, server.overworld(), ALPHA_START, GameType.ADVENTURE);
        target = spawnCow(server.overworld());
        origin = Snapshot.capture(alpha);
        acquire(alpha);
        target.setHealth(0.0F);
        require(!target.isAlive(), "Failed to cause real target death");
        phase = Phase.RETURN_AFTER_DEATH;
    }

    private void checkTargetDeathAndBeginDisconnect(MinecraftServer server) {
        runScenario("target_death_restoration", () -> {
            requireReleased(alpha);
            origin.check(alpha);
        });
        resetTarget();
        preparePlayer(alpha, server.overworld(), ALPHA_START, GameType.ADVENTURE);
        target = spawnCow(server.overworld());
        origin = Snapshot.capture(alpha);
        acquire(alpha);
        phase = Phase.SIGNAL_DISCONNECT;
    }

    private void requestDisconnect() throws Exception {
        checkPossession(alpha);
        Files.writeString(READY, "Terminate SessionAlpha's real client process.\n", StandardCharsets.UTF_8);
        remainingDisconnectTicks = 1_200;
        phase = Phase.WAIT_FOR_DISCONNECT;
    }

    private void checkDisconnect(MinecraftServer server) {
        if (server.getPlayerList().getPlayerByName("SessionAlpha") != null) {
            require(--remainingDisconnectTicks > 0, "Timed out waiting for the actual client disconnect");
            return;
        }
        runScenario("real_client_disconnect_and_reacquisition", () -> {
            require(loopback(beta), "Second actual client disconnected");
            requireReleased(alpha);
            origin.check(alpha);
            require(target.isAlive(), "Original target died before contention could be rechecked");
            Snapshot originalBeta = Snapshot.capture(beta);
            acquire(beta);
            MANAGER.toggle(beta, -1);
            requireReleased(beta);
            originalBeta.check(beta);
        });
        resetTarget();
        finish(null);
    }

    private void resetTarget() {
        MANAGER.stopPossessing(alpha, false);
        if (target != null) {
            target.discard();
            target = null;
        }
    }

    private void acquire(ServerPlayer player) {
        require(player.hasLineOfSight(target), "Arena participant does not have line of sight to the Mob");
        MANAGER.toggle(player, target.getId());
        checkPossession(player);
    }

    private void checkPossession(ServerPlayer player) {
        require(MANAGER.isPossessing(player) && MANAGER.isPossessed(target), "Possession maps omitted the owner or target");
        require(player.getCamera() == target && player.getVehicle() == target, "Possession camera or mount was not set");
        require(player.gameMode() == GameType.SPECTATOR && player.isInvisible() && player.isPermanentlyInvulnerable(),
                "Possession protection or spectator mode was not set");
    }

    private void requireReleased(ServerPlayer player) {
        require(!MANAGER.isPossessing(player) && !MANAGER.isPossessed(target), "The possession state or target lock remained");
        require(player.getCamera() == player && player.getVehicle() == null, "Player camera or mount was not restored");
    }

    private static void preparePlayer(ServerPlayer player, ServerLevel world, Vec3 position, GameType mode) {
        player.setGameMode(mode);
        player.setInvisible(false);
        player.setPermanentlyInvulnerable(false);
        require(player.teleportTo(world, position.x, position.y, position.z, Set.of(), 4.0F, 13.0F, true),
                "Player could not enter the test arena");
    }

    private static Mob spawnCow(ServerLevel world) {
        Mob cow = EntityTypes.COW.create(world, EntitySpawnReason.COMMAND);
        require(cow != null, "Could not instantiate a cow in the dedicated test");
        cow.snapTo(MOB_START, 0.0F, 0.0F);
        cow.setNoAi(true);
        cow.setPersistenceRequired();
        require(world.addFreshEntity(cow), "Could not add the target to the server level");
        return cow;
    }

    private static boolean loopback(ServerPlayer player) {
        return player != null && !player.hasDisconnected()
                && player.connection.getRemoteAddress() instanceof InetSocketAddress address
                && address.getAddress().isLoopbackAddress();
    }

    private void runScenario(String name, Runnable assertions) {
        try {
            assertions.run();
            scenarios.add(new Scenario(name, "passed", null));
        } catch (RuntimeException | LinkageError error) {
            scenarios.add(new Scenario(name, "failed", error.toString()));
            LOG.error("Scenario {} failed", name, error);
        }
    }

    private void finish(String error) {
        phase = Phase.DONE;
        boolean passed = error == null && scenarios.size() == 4
                && scenarios.stream().allMatch(result -> result.status().equals("passed"));
        Report report = new Report(passed ? "passed" : "failed", scenarios, error);
        String json = new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(report);
        try {
            Path pending = REPORT_PATH.resolveSibling(REPORT_PATH.getFileName() + ".tmp");
            Files.writeString(pending, json + "\n", StandardCharsets.UTF_8);
            Files.move(pending, REPORT_PATH, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception writeError) {
            LOG.error("Could not write session probe report", writeError);
        }
        LOG.info("Session probe {}. {} scenarios recorded", report.status(), scenarios.size());
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private record Snapshot(ServerLevel level, Vec3 position, float yaw, float pitch,
                            GameType mode, boolean invisible, boolean invulnerable) {
        static Snapshot capture(ServerPlayer player) {
            return new Snapshot(player.level(), player.position(), player.getYRot(), player.getXRot(),
                    player.gameMode(), player.isInvisible(), player.isPermanentlyInvulnerable());
        }

        void check(ServerPlayer player) {
            require(player.level() == level && player.position().distanceToSqr(position) < 0.0001,
                    "Original player position or dimension differs");
            require(Math.abs(Mth.wrapDegrees(yaw - player.getYRot())) < 0.05 && Math.abs(pitch - player.getXRot()) < 0.05,
                    "Original player view differs");
            require(player.gameMode() == mode && player.isInvisible() == invisible
                    && player.isPermanentlyInvulnerable() == invulnerable, "Original game mode or protection flags differ");
        }
    }

    private record Scenario(String name, String status, String failure) {}
    private record Report(String status, List<Scenario> scenarios, String error) {}
}
