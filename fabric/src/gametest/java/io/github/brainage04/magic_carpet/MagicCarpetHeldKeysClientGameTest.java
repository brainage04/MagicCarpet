package io.github.brainage04.magic_carpet;

import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * A rider on each tier holds the forward and jump keys through the client's real key handling, with
 * the mouse still, for several seconds. After the ramp, every server tick's carpet velocity must
 * stay at the tier's top speed (horizontal) and half of it (vertical), and the rider's client must
 * draw the carpet moving at the same speed.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MagicCarpetHeldKeysClientGameTest implements FabricClientGameTest {
    private static final double START_Y = -40.0;
    private static final int VIEW_DISTANCE = 8;
    private static final int MOUNT_TIMEOUT_TICKS = 200;
    private static final int KEY_TIMEOUT_TICKS = 100;
    private static final int HELD_TICKS = 140;
    private static final double TOLERANCE = 0.005;

    /**
     * The client interpolates between server updates, so only an average over a second is exact.
     */
    private static final int CLIENT_WINDOW_TICKS = 20;

    private static final double CLIENT_TOLERANCE = 0.03;

    private record Sample(long gameTime, double horizontal, double vertical) {}

    @Override
    public void runTest(final ClientGameTestContext context) {
        final Properties properties = ClientGameTestServers.flatServerProperties();
        properties.setProperty("view-distance", Integer.toString(VIEW_DISTANCE));
        ClientGameTestServers.withDedicatedServer(
                context,
                properties,
                "MagicCarpet held keys GameTest",
                server -> {},
                server -> {
                    ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                    context.waitTicks(20);
                    for (EntityType<MagicCarpetEntity> type :
                            List.of(
                                    ModEntities.basic(),
                                    ModEntities.advanced(),
                                    ModEntities.legendary())) {
                        fly(context, server, type);
                    }
                });
    }

    private static void fly(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final EntityType<MagicCarpetEntity> type) {
        final int[] carpetId = new int[1];
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer player = player(minecraftServer);
                    final ServerLevel level = player.level();
                    player.stopRiding();
                    player.setGameMode(GameType.CREATIVE);
                    player.teleportTo(level, 0.5, START_Y, 0.5, Set.of(), 0.0F, 0.0F, true);
                    final MagicCarpetEntity carpet = type.create(level, EntitySpawnReason.COMMAND);
                    check(carpet != null, "Expected a registered carpet for " + type);
                    carpet.setPos(0.5, START_Y, 0.5);
                    check(level.addFreshEntity(carpet), "Failed to spawn " + type);
                    check(player.startRiding(carpet), "Could not mount " + type);
                    carpetId[0] = carpet.getId();
                });
        context.waitFor(
                client ->
                        client.player.getVehicle() != null
                                && client.player.getVehicle().getId() == carpetId[0]
                                && client.player.getXRot() == 0.0F,
                MOUNT_TIMEOUT_TICKS);
        final float yaw = context.computeOnClient(client -> client.player.getYRot());

        final List<Sample> samples = new ArrayList<>();
        final List<Vec3> drawn = new ArrayList<>();
        context.getInput().holdKey(options -> options.keyUp);
        context.getInput().holdKey(options -> options.keyJump);
        try {
            ClientGameTestWaits.waitForServer(
                    context,
                    server,
                    minecraftServer -> {
                        final Input input = player(minecraftServer).getLastClientInput();
                        return input.forward() && input.jump();
                    },
                    KEY_TIMEOUT_TICKS,
                    "the held keys reach the server");
            long lastTime = -1;
            while (samples.size() < HELD_TICKS) {
                context.waitTick();
                final Sample sample = sample(server);
                if (sample.gameTime() != lastTime) {
                    samples.add(sample);
                    lastTime = sample.gameTime();
                    drawn.add(
                            context.computeOnClient(
                                    client -> drawnMovement(client.player.getVehicle())));
                }
            }
            check(
                    context.computeOnClient(client -> client.player.getYRot()) == yaw
                            && context.computeOnClient(client -> client.player.getXRot()) == 0.0F,
                    "The mouse stayed still, so the rider's look must not change");
        } finally {
            context.getInput().releaseKey(options -> options.keyJump);
            context.getInput().releaseKey(options -> options.keyUp);
        }

        final double top =
                server.computeOnServer(
                        minecraftServer ->
                                ((MagicCarpetEntity) player(minecraftServer).getVehicle())
                                        .tier()
                                        .maxSpeed());
        final double accelerationSeconds =
                server.computeOnServer(
                        minecraftServer ->
                                ((MagicCarpetEntity) player(minecraftServer).getVehicle())
                                        .tier()
                                        .accelerationTime());
        final int ramp = (int) Math.ceil(accelerationSeconds * 20 * 2) + 2;
        check(samples.size() > ramp + CLIENT_WINDOW_TICKS * 2, "Too few ticks sampled for " + type);
        double previous = 0;
        for (int i = 0; i < samples.size(); i++) {
            final Sample sample = samples.get(i);
            final String at = type + " server tick " + sample.gameTime() + " (sample " + i + ")";
            check(sample.horizontal() <= top * (1 + TOLERANCE), at + " overshot: " + sample);
            check(sample.horizontal() >= previous - 1.0E-9, at + " lost speed: " + sample);
            previous = sample.horizontal();
            if (i >= ramp) {
                check(
                        Math.abs(sample.horizontal() - top) <= top * TOLERANCE,
                        at + " horizontal: " + sample);
                check(
                        Math.abs(sample.vertical() - top / 2) <= top * TOLERANCE,
                        at + " climb: " + sample);
            }
        }
        double drawnHorizontal = 0;
        double drawnVertical = 0;
        for (int i = samples.size() - CLIENT_WINDOW_TICKS; i < samples.size(); i++) {
            drawnHorizontal += drawn.get(i).horizontalDistance();
            drawnVertical += drawn.get(i).y;
        }
        drawnHorizontal /= CLIENT_WINDOW_TICKS;
        drawnVertical /= CLIENT_WINDOW_TICKS;
        System.out.println(
                "MAGICCARPET_HELD_KEYS "
                        + type
                        + " top="
                        + top
                        + " serverHorizontal="
                        + samples.getLast().horizontal()
                        + " serverVertical="
                        + samples.getLast().vertical()
                        + " drawnHorizontal="
                        + drawnHorizontal
                        + " drawnVertical="
                        + drawnVertical);
        check(
                Math.abs(drawnHorizontal - top) <= top * CLIENT_TOLERANCE,
                type
                        + " must be drawn at "
                        + top
                        + " blocks per tick, drawn at "
                        + drawnHorizontal);
        check(
                Math.abs(drawnVertical - top / 2) <= top * CLIENT_TOLERANCE,
                type + " must be drawn climbing at " + top / 2 + ", drawn at " + drawnVertical);

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer player = player(minecraftServer);
                    final var carpet = player.getVehicle();
                    player.stopRiding();
                    carpet.discard();
                });
        context.waitFor(client -> client.player.getVehicle() == null, MOUNT_TIMEOUT_TICKS);
    }

    private static Vec3 drawnMovement(final net.minecraft.world.entity.Entity vehicle) {
        return ((MagicCarpetEntity) vehicle).getDrawnMovement();
    }

    private static Sample sample(final TestDedicatedServerContext server) {
        return server.computeOnServer(
                minecraftServer -> {
                    final ServerPlayer player = player(minecraftServer);
                    final Vec3 velocity = player.getVehicle().getDeltaMovement();
                    return new Sample(
                            player.level().getGameTime(),
                            velocity.horizontalDistance(),
                            velocity.y);
                });
    }

    private static ServerPlayer player(final MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
