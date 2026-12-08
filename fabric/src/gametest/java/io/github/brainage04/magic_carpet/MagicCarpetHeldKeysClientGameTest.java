package io.github.brainage04.magic_carpet;

import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecordingSession;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * A rider on each tier holds the forward and jump keys through the client's real key handling, with
 * the mouse still. After the ramp, every server tick's carpet velocity must stay at the tier's top
 * speed (horizontal) and half of it (vertical), and the rider's client must draw the carpet moving
 * at the same speed.
 *
 * <p>The server's velocity is read by a tick event on the server thread, so no tick is missed or
 * counted twice however the client's frames fall. The test starts no recording of its own and does
 * nothing in a recording run, so it neither takes the film's one recording session nor appears in
 * it.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MagicCarpetHeldKeysClientGameTest {
    private static final double START_Y = -40.0;
    private static final int VIEW_DISTANCE = 8;
    private static final int SETTLE_TICKS = 20;
    private static final int MOUNT_TIMEOUT_TICKS = 200;
    private static final int KEY_TIMEOUT_TICKS = 100;
    private static final int HELD_TICKS = 60;
    private static final double TOLERANCE = 0.005;
    private static final double NO_DRIFT = 1.0E-9;

    /** Slack on top of the ticks a flight needs, so a slow runner fails by timeout, not by hang. */
    private static final int FLIGHT_TIMEOUT_SLACK_TICKS = 400;

    /**
     * The rider's client draws the carpet from position updates the server sends every few ticks.
     * Over a window of this many ticks, a step more or less changes the average by under 5 %.
     */
    private static final int CLIENT_WINDOW_TICKS = 60;

    private static final double CLIENT_TOLERANCE = 0.05;

    private static final List<HeldKeysSample> SERVER_SAMPLES =
            Collections.synchronizedList(new ArrayList<>());
    private static final List<HeldKeysSample> CLIENT_SAMPLES =
            Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean sampling;
    private static volatile long serverTime;
    private static boolean hooked;

    private MagicCarpetHeldKeysClientGameTest() {}

    /** Run from {@link MagicCarpetClientGameTest}, before the showcase. */
    public static void run(final ClientGameTestContext context) {
        if (ClientGameTestRecordingSession.isEnabled()) {
            return;
        }
        hook();
        final Properties properties = ClientGameTestServers.flatServerProperties();
        properties.setProperty("view-distance", Integer.toString(VIEW_DISTANCE));
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
            ClientGameTestServers.connectToDedicatedServer(
                    context, server, "MagicCarpet held keys GameTest");
            try {
                ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                context.waitTicks(SETTLE_TICKS);
                for (EntityType<MagicCarpetEntity> type :
                        List.of(
                                ModEntities.basic(),
                                ModEntities.advanced(),
                                ModEntities.legendary())) {
                    fly(context, server, type);
                }
            } finally {
                ClientGameTestServers.disconnectFromDedicatedServer(context);
            }
        }
    }

    private static void hook() {
        if (hooked) {
            return;
        }
        hooked = true;
        ServerTickEvents.END_SERVER_TICK.register(
                minecraftServer -> {
                    final ServerPlayer player = firstPlayer(minecraftServer);
                    if (player == null) {
                        return;
                    }
                    serverTime = player.level().getGameTime();
                    if (sampling && player.getVehicle() instanceof MagicCarpetEntity carpet) {
                        final Vec3 velocity = carpet.getDeltaMovement();
                        SERVER_SAMPLES.add(
                                new HeldKeysSample(
                                        serverTime, velocity.horizontalDistance(), velocity.y));
                    }
                });
        ClientTickEvents.END_CLIENT_TICK.register(
                client -> {
                    if (sampling
                            && client.player != null
                            && client.player.getVehicle() instanceof MagicCarpetEntity carpet) {
                        final Vec3 drawn = carpet.getDrawnMovement();
                        CLIENT_SAMPLES.add(
                                new HeldKeysSample(
                                        serverTime, drawn.horizontalDistance(), drawn.y));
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
        final double top =
                server.computeOnServer(
                        minecraftServer -> carpet(minecraftServer).tier().maxSpeed());
        final double accelerationSeconds =
                server.computeOnServer(
                        minecraftServer -> carpet(minecraftServer).tier().accelerationTime());
        final int ramp =
                (int) Math.ceil(accelerationSeconds * SharedConstants.TICKS_PER_SECOND * 2) + 2;
        final int flightTicks = ramp + HELD_TICKS;
        check(HELD_TICKS >= CLIENT_WINDOW_TICKS, "The held ticks must cover the client's window");

        SERVER_SAMPLES.clear();
        CLIENT_SAMPLES.clear();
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
            sampling = true;
            context.waitFor(
                    client -> SERVER_SAMPLES.size() >= flightTicks,
                    flightTicks + FLIGHT_TIMEOUT_SLACK_TICKS);
            sampling = false;
            check(
                    context.computeOnClient(client -> client.player.getYRot()) == yaw
                            && context.computeOnClient(client -> client.player.getXRot()) == 0.0F,
                    "The mouse stayed still, so the rider's look must not change");
        } finally {
            sampling = false;
            context.getInput().releaseKey(options -> options.keyJump);
            context.getInput().releaseKey(options -> options.keyUp);
        }
        ClientGameTestWaits.waitForServer(
                context,
                server,
                minecraftServer -> {
                    final Input input = player(minecraftServer).getLastClientInput();
                    return !input.forward() && !input.jump();
                },
                KEY_TIMEOUT_TICKS,
                "the released keys reach the server");

        checkServerSamples(type, top, ramp);
        checkDrawnSpeed(type, top);

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer player = player(minecraftServer);
                    final Entity vehicle = player.getVehicle();
                    player.stopRiding();
                    vehicle.discard();
                });
        context.waitFor(client -> client.player.getVehicle() == null, MOUNT_TIMEOUT_TICKS);
    }

    private static void checkServerSamples(
            final EntityType<MagicCarpetEntity> type, final double top, final int ramp) {
        final List<HeldKeysSample> samples;
        synchronized (SERVER_SAMPLES) {
            samples = List.copyOf(SERVER_SAMPLES);
        }
        double previous = 0;
        for (int i = 0; i < samples.size(); i++) {
            final HeldKeysSample sample = samples.get(i);
            final String at = type + " server tick " + sample.gameTime() + " (sample " + i + ")";
            check(
                    i == 0 || sample.gameTime() == samples.get(i - 1).gameTime() + 1,
                    at + " is not the tick after the previous sample");
            check(sample.horizontal() <= top * (1 + TOLERANCE), at + " overshot: " + sample);
            check(sample.horizontal() >= previous - NO_DRIFT, at + " lost speed: " + sample);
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
    }

    /**
     * The distance the rider's client drew over its last window of ticks, over the server ticks
     * that passed in that time.
     */
    private static void checkDrawnSpeed(
            final EntityType<MagicCarpetEntity> type, final double top) {
        final List<HeldKeysSample> samples;
        synchronized (CLIENT_SAMPLES) {
            samples = List.copyOf(CLIENT_SAMPLES);
        }
        check(samples.size() > CLIENT_WINDOW_TICKS, "Too few client ticks drawn for " + type);
        final List<HeldKeysSample> window =
                samples.subList(samples.size() - CLIENT_WINDOW_TICKS, samples.size());
        final long serverTicks = window.getLast().gameTime() - window.getFirst().gameTime();
        check(serverTicks > 0, "No server tick passed in the client's window for " + type);
        double horizontal = 0;
        double vertical = 0;
        for (int i = 1; i < window.size(); i++) {
            horizontal += window.get(i).horizontal();
            vertical += window.get(i).vertical();
        }
        horizontal /= serverTicks;
        vertical /= serverTicks;
        System.out.println(
                "MAGICCARPET_HELD_KEYS "
                        + type
                        + " top="
                        + top
                        + " drawnHorizontal="
                        + horizontal
                        + " drawnVertical="
                        + vertical);
        check(
                Math.abs(horizontal - top) <= top * CLIENT_TOLERANCE,
                type + " must be drawn at " + top + " blocks per tick, drawn at " + horizontal);
        check(
                Math.abs(vertical - top / 2) <= top * CLIENT_TOLERANCE,
                type + " must be drawn climbing at " + top / 2 + ", drawn at " + vertical);
    }

    private static MagicCarpetEntity carpet(final MinecraftServer server) {
        return (MagicCarpetEntity) player(server).getVehicle();
    }

    private static ServerPlayer player(final MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static ServerPlayer firstPlayer(final MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().findFirst().orElse(null);
    }

    private static void check(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
