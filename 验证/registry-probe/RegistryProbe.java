package dev.mobpossession.verification;

import com.google.gson.GsonBuilder;
import dev.mobpossession.network.ControlInputPayload;
import dev.mobpossession.server.PossessionManager;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RegistryProbe implements DedicatedServerModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("mob-possession-registry-probe");
    private static final String PLAYER_NAME = "RosterVerifier";
    private static final String FLAG = "mobpossession.registryProbe";
    private static final int GROUND_Y = 150;
    private static final Vec3 RETURN_POSITION = new Vec3(8.5, GROUND_Y + 1.0, 5.5);
    private static final Vec3 TARGET_POSITION = new Vec3(8.5, GROUND_Y + 1.0, 10.5);
    private static final float CONTROL_YAW = 27.0F;
    private static final float CONTROL_PITCH = -12.0F;
    private static final PossessionManager POSSESSION = PossessionManager.INSTANCE;

    private final Map<String, EntityType<?>> mobs = new TreeMap<>();
    private final List<Result> results = new ArrayList<>();
    private final Set<String> observedIds = new TreeSet<>();
    private final Set<String> missingIds = new TreeSet<>();
    private final Set<String> unexpectedIds = new TreeSet<>();
    private Set<String> expectedIds;
    private List<String> targetIds;
    private int targetIndex;
    private ServerPlayer verifier;
    private Mob current;
    private PlayerSnapshot before;
    private boolean finished;

    @Override
    public void onInitializeServer() {
        if (Boolean.getBoolean(FLAG)) {
            ServerTickEvents.END_SERVER_TICK.register(this::tick);
        }
    }

    private void tick(MinecraftServer server) {
        if (finished) {
            return;
        }
        if (verifier == null) {
            ServerPlayer player = server.getPlayerList().getPlayerByName(PLAYER_NAME);
            if (!server.getLocalIp().equals("127.0.0.1") || player == null
                    || !(player.connection.getRemoteAddress() instanceof InetSocketAddress address)
                    || !address.getAddress().isLoopbackAddress()) {
                return;
            }
            verifier = player;
            try {
                prepareArena(server);
                readRegistry(server.overworld());
            } catch (Exception error) {
                finish(error.toString());
            }
            return;
        }
        if (verifier.hasDisconnected() || !verifier.isAlive()) {
            cleanup();
            finish("Loopback verifier disconnected or died during the roster run");
            return;
        }
        if (targetIndex >= targetIds.size()) {
            finish(null);
            return;
        }
        String id = targetIds.get(targetIndex);
        try {
            if (current == null) {
                capture(server.overworld(), id);
            } else {
                verifyAndRelease();
                results.add(new Result(id, "passed", null));
                cleanup();
                targetIndex++;
            }
        } catch (RuntimeException | LinkageError failure) {
            results.add(new Result(id, "failed", failure.toString()));
            LOG.error("Registry probe failed for {}", id, failure);
            cleanup();
            targetIndex++;
        }
    }

    private void prepareArena(MinecraftServer server) {
        ServerLevel level = server.overworld();
        level.getGameRules().set(GameRules.MOB_GRIEFING, false, server);
        level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        level.getGameRules().set(GameRules.SPAWN_MONSTERS, false, server);
        for (BlockPos position : BlockPos.betweenClosed(0, GROUND_Y, 0, 16, GROUND_Y, 16)) {
            level.setBlock(position, Blocks.STONE.defaultBlockState(), 2);
        }
    }

    private void readRegistry(ServerLevel level) throws Exception {
        try (var fixture = RegistryProbe.class.getResourceAsStream("/registry-probe-mobs.txt")) {
            if (fixture == null) {
                throw new IllegalStateException("Missing official mob ID fixture");
            }
            try (var reader = new BufferedReader(new InputStreamReader(fixture, StandardCharsets.UTF_8))) {
                expectedIds = new TreeSet<>(reader.lines().toList());
            }
        }
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
            try {
                if (type.create(level, EntitySpawnReason.COMMAND) instanceof Mob) {
                    mobs.put(id, type);
                    observedIds.add(id);
                }
            } catch (RuntimeException | LinkageError error) {
                if (expectedIds.contains(id)) {
                    LOG.error("Could not instantiate registered entity {}", id, error);
                }
            }
        }
        missingIds.addAll(expectedIds);
        missingIds.removeAll(observedIds);
        unexpectedIds.addAll(observedIds);
        unexpectedIds.removeAll(expectedIds);
        var ids = new TreeSet<>(expectedIds);
        ids.addAll(observedIds);
        targetIds = List.copyOf(ids);
        LOG.info("Testing {} registered mob IDs from a real loopback player", targetIds.size());
    }

    private void capture(ServerLevel level, String id) {
        EntityType<?> type = mobs.get(id);
        require(type != null, "Registered Mob instance is missing");
        Entity entity = type.create(level, EntitySpawnReason.COMMAND);
        require(entity instanceof Mob, "Entity ceased to instantiate as a Mob");
        current = (Mob) entity;
        current.snapTo(TARGET_POSITION, 0.0F, 0.0F);
        current.setPersistenceRequired();
        require(level.addFreshEntity(current), "Server rejected the Mob spawn");
        verifier.setGameMode(targetIndex % 2 == 0 ? GameType.SURVIVAL : GameType.CREATIVE);
        verifier.teleportTo(level, RETURN_POSITION.x, RETURN_POSITION.y, RETURN_POSITION.z,
                Set.of(), 0.0F, 8.0F, true);
        verifier.setInvisible((targetIndex & 2) != 0);
        verifier.setPermanentlyInvulnerable((targetIndex & 4) != 0);
        before = PlayerSnapshot.capture(verifier);
        require(verifier.hasLineOfSight(current), "Fixture has no line of sight");
        POSSESSION.toggle(verifier, current.getId());
        controlled();
        POSSESSION.updateInput(verifier, new ControlInputPayload(
                1.0F, 0.0F, CONTROL_YAW, CONTROL_PITCH, false, false, false, false, false, false));
        require(POSSESSION.applyControl(current), "Base controller rejected the active Mob");
        require(Math.abs(Mth.wrapDegrees(current.getYRot() - CONTROL_YAW)) < 0.05,
                "Base controller did not apply yaw");
        require(Float.isFinite(current.getSpeed()) && Double.isFinite(current.getDeltaMovement().lengthSqr()),
                "Non-finite control speed or velocity");
    }

    private void controlled() {
        require(POSSESSION.isPossessed(current), "Mob ownership was not registered");
        require(POSSESSION.isPossessing(verifier), "Player session was not registered");
        require(verifier.getCamera() == current, "Camera did not follow this Mob");
        require(verifier.getVehicle() == current, "Player was not riding this Mob");
        require(verifier.gameMode() == GameType.SPECTATOR, "Player did not become a spectator");
        require(verifier.isInvisible() && verifier.isPermanentlyInvulnerable(),
                "Possession protection was not enabled");
    }

    private void verifyAndRelease() {
        controlled();
        POSSESSION.toggle(verifier, -1);
        require(!POSSESSION.isPossessed(current) && !POSSESSION.isPossessing(verifier), "Ownership remained after release");
        require(verifier.getCamera() == verifier, "Player camera was not restored");
        require(verifier.getVehicle() == null, "Player remained mounted after release");
        PlayerSnapshot actual = PlayerSnapshot.capture(verifier);
        require(actual.level() == before.level() && actual.position().distanceToSqr(before.position()) < 0.0001,
                "Return position or level differs");
        require(Math.abs(Mth.wrapDegrees(actual.yaw() - before.yaw())) < 0.05
                        && Math.abs(actual.pitch() - before.pitch()) < 0.05,
                "Return rotation differs");
        require(actual.mode() == before.mode() && actual.invisible() == before.invisible()
                        && actual.invulnerable() == before.invulnerable(),
                "Original player mode or protection flags were not restored");
    }

    private void cleanup() {
        POSSESSION.stopPossessing(verifier, false);
        if (current != null) {
            current.discard();
            current = null;
        }
        before = null;
    }

    private void finish(String error) {
        finished = true;
        long passed = results.stream().filter(row -> row.status().equals("passed")).count();
        int expected = expectedIds == null ? 0 : expectedIds.size();
        boolean success = error == null && passed == expected && expected == 90
                && missingIds.isEmpty() && unexpectedIds.isEmpty();
        Report report = new Report(success ? "passed" : "failed", expected, observedIds.size(), passed,
                results.size() - passed, missingIds, unexpectedIds, results, error);
        String json = new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(report);
        try {
            Path pending = Path.of("registry-probe-results.json.tmp");
            Files.writeString(pending, json + "\n", StandardCharsets.UTF_8);
            Files.move(pending, Path.of("registry-probe-results.json"), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception writeError) {
            LOG.error("Could not write registry probe report", writeError);
        }
        LOG.info("Registry probe {}. Passed {}/{} expected IDs", report.status(), passed, expected);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private record PlayerSnapshot(ServerLevel level, Vec3 position, float yaw, float pitch,
                                  GameType mode, boolean invisible, boolean invulnerable) {
        static PlayerSnapshot capture(ServerPlayer player) {
            return new PlayerSnapshot(player.level(), player.position(), player.getYRot(), player.getXRot(),
                    player.gameMode(), player.isInvisible(), player.isPermanentlyInvulnerable());
        }
    }

    private record Result(String id, String status, String failure) {}

    private record Report(String status, int expected, int observed, long passed, long failed,
                          Set<String> missing, Set<String> unexpected, List<Result> results, String error) {}
}
