package io.github.brainage04.magic_carpet;

import com.mojang.authlib.GameProfile;
import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.CarpetMotion;
import io.github.brainage04.magic_carpet.entity.custom.CarpetTier;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.item.ModItems;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.SpectralArrow;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Captures natural-world 1920x1080 gallery screenshots for MagicCarpet without recorder HUD
 * overlays, chat messages, or flat test platforms.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MagicCarpetNaturalGallery implements FabricClientGameTest {
    private static final String OUTPUT_DIR_PROPERTY = "magic_carpet.gallery.outputDir";
    private static final String DEFAULT_OUTPUT_DIR = "build/gallery";
    private static final String GALLERY_SEED = "8675309";

    private static final Identifier RECORDING_HUD_ID =
            Identifier.fromNamespaceAndPath(
                    "minecraftmodconventions", "gametest_recording_feedback");

    private static final int SCREENSHOT_WIDTH = 1920;
    private static final int SCREENSHOT_HEIGHT = 1080;
    private static final int GALLERY_GUI_SCALE = 3;
    private static final int GALLERY_VIEW_DISTANCE = 12;
    private static final int GALLERY_SIMULATION_DISTANCE = 8;
    private static final int NORMAL_FOV = 70;
    private static final int CHUNK_WINDOW_RADIUS = 8;
    private static final int CHUNK_WAIT_TIMEOUT_TICKS = 1200;
    private static final int RENDER_STABLE_TICKS = 12;
    private static final int RENDER_WAIT_TIMEOUT_TICKS = 600;
    private static final int SYNC_TIMEOUT_TICKS = 100;
    private static final int SETTLE_TICKS = 6;

    private static final int MORNING_TIME = 3800;
    private static final int MAX_PLAYERS = 8;
    private static final double HALF_BLOCK = 0.5D;
    private static final float QUARTER_TURN_DEGREES = 90.0F;
    private static final float HALF_TURN_DEGREES = 180.0F;

    private static final int SCAN_RADIUS = 96;
    private static final int SCAN_STEP = 8;
    private static final int SCENIC_MIN_DISTANCE = 16;
    private static final int SCENIC_MAX_DISTANCE = 64;
    private static final int SCENIC_STEP = 8;
    private static final int SCENIC_LATERAL_HALF_SPAN = 24;
    private static final int OVERLOOK_DROP_MIN = 3;
    private static final int OVERLOOK_DROP_MAX = 22;
    private static final int SCENIC_RELIEF_WEIGHT = 3;
    private static final int SCENIC_TREE_WEIGHT = 2;
    private static final int SCENIC_WATER_WEIGHT = 4;
    private static final int SCENIC_OPEN_SKY_WEIGHT = 2;
    private static final int GROUND_CLEARANCE_RADIUS = 4;
    private static final int GROUND_CLEARANCE_HEIGHT = 4;
    private static final int SCENE_CLEANUP_RADIUS = 160;
    private static final float[] CANDIDATE_YAWS = {
        0.0F, 45.0F, 90.0F, 135.0F, 180.0F, -135.0F, -90.0F, -45.0F
    };

    private static final double TIERS_FORWARD_OFFSET = 3.6D;
    private static final double TIERS_SPACING = 2.05D;
    private static final double TIERS_HEIGHT_OFFSET = 0.55D;
    private static final float TIERS_PITCH = 18.0F;
    private static final int TIERS_PARTICLE_TICKS = 16;

    private static final double FLIGHT_CLEARANCE_ABOVE_GROUND = 16.0D;
    private static final float BASIC_FLIGHT_PITCH = 18.0F;
    private static final int BASIC_FLIGHT_TICKS = 22;

    private static final double MULTI_ALTITUDE_ABOVE_GROUND = 18.0D;
    private static final float MULTI_RIDER_PITCH = 12.0F;
    private static final int MULTI_FLIGHT_TICKS = 14;

    private static final double SPECTATOR_HEIGHT_OFFSET = 5.0D;
    private static final double SPECTATOR_BACK_OFFSET = 11.5D;
    private static final double SPECTATOR_RIGHT_OFFSET = 8.5D;

    private static final double COMBAT_ALTITUDE_ABOVE_GROUND = 22.0D;
    private static final float COMBAT_RIDER_PITCH = 12.0F;
    private static final int COMBAT_FLIGHT_TICKS = 20;
    private static final int COMBAT_ARROW_FLIGHT_TICKS = 4;
    private static final double ARROW_LAUNCH_SPEED = 1.65D;
    private static final double EYE_HEIGHT_OFFSET = 1.55D;

    private static final int ARROW_STACK_COUNT = 64;
    private static final int STEAK_COUNT = 16;
    private static final int TORCH_COUNT = 32;
    private static final int GOLDEN_CARROT_COUNT = 24;
    private static final int EMPTY_HOTBAR_SLOT = 8;

    private static final int SLOT_ZERO = 0;
    private static final int SLOT_ONE = 1;
    private static final int SLOT_TWO = 2;
    private static final int SLOT_THREE = 3;
    private static final int SLOT_FOUR = 4;
    private static final int SLOT_FIVE = 5;
    private static final int SLOT_SIX = 6;
    private static final int SLOT_SEVEN = 7;

    private static final String SHOT_THREE_TIERS = "01-three-tiers";
    private static final String SHOT_BASIC_FLIGHT = "02-basic-flight";
    private static final String SHOT_MULTI_RIDER = "03-multiplayer-flying-rider-pov";
    private static final String SHOT_MULTI_SPECTATOR = "04-multiplayer-flying-spectator-pov";
    private static final String SHOT_COMBAT_RIDER = "05-carpet-ranged-combat-rider-pov";
    private static final String SHOT_COMBAT_SPECTATOR = "06-carpet-ranged-combat-spectator-pov";

    private static final Input INPUT_FORWARD =
            new Input(true, false, false, false, false, false, false);
    private static final Input INPUT_FORWARD_LEFT =
            new Input(true, false, true, false, false, false, false);
    private static final Input INPUT_FORWARD_RIGHT =
            new Input(true, false, false, true, false, false, false);
    private static final Input INPUT_FORWARD_CLIMB =
            new Input(true, false, false, false, true, false, false);
    private static final Input INPUT_STRAFE_LEFT =
            new Input(false, false, true, false, false, false, false);
    private static final Input INPUT_STRAFE_RIGHT =
            new Input(false, false, false, true, false, false, false);

    @Override
    public void runTest(final ClientGameTestContext context) {
        final Path outputDir = Path.of(System.getProperty(OUTPUT_DIR_PROPERTY, DEFAULT_OUTPUT_DIR));
        final String playerName = context.computeOnClient(client -> client.getUser().getName());

        context.runOnClient(
                client -> {
                    HudElementRegistry.removeElement(RECORDING_HUD_ID);
                    client.options.guiScale().set(GALLERY_GUI_SCALE);
                    client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                    client.options.particles().set(ParticleStatus.ALL);
                    client.options.chunkSectionFadeInTime().set(0.0D);
                    client.options.notificationDisplayTime().set(0.5D);
                    client.options.fov().set(NORMAL_FOV);
                });

        final Properties serverProperties = naturalServerProperties();
        final ScenicOverlook[] overlookHolder = new ScenicOverlook[1];

        try (TestDedicatedServerContext server =
                context.worldBuilder()
                        .setUseConsistentSettings(false)
                        .adjustSettings(MagicCarpetNaturalGallery::configureNormalWorld)
                        .createServer(serverProperties)) {
            final List<GalleryBot> bots = new ArrayList<>();
            boolean connected = false;
            try {
                server.runOnServer(
                        minecraftServer -> {
                            final ServerLevel level = minecraftServer.overworld();
                            if (level.isFlat()) {
                                throw new AssertionError(
                                        "Gallery world must be a normal Overworld, not superflat.");
                            }
                            configureDaylightAndRules(minecraftServer);
                            final ScenicOverlook overlook = findScenicOverlook(level);
                            overlookHolder[0] = overlook;
                            minecraftServer.setRespawnData(
                                    LevelData.RespawnData.of(
                                            level.dimension(),
                                            BlockPos.containing(overlook.standPos()),
                                            overlook.yaw(),
                                            TIERS_PITCH));
                            bots.add(GalleryBot.join(minecraftServer, level, "Sam"));
                            bots.add(GalleryBot.join(minecraftServer, level, "Kai"));
                            bots.add(GalleryBot.join(minecraftServer, level, "Noor"));
                            bots.add(GalleryBot.join(minecraftServer, level, "Maya"));
                            bots.add(GalleryBot.join(minecraftServer, level, "Eli"));
                            for (GalleryBot bot : bots) {
                                parkBotAway(bot.player(), overlook);
                            }
                        });
                ClientGameTestServers.connectToDedicatedServer(
                        context, server, "MagicCarpet Natural Gallery");
                connected = true;
                ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                context.runOnClient(
                        client -> {
                            client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                            client.options.broadcastOptions();
                            client.options.particles().set(ParticleStatus.ALL);
                            client.gui.hud.getChat().clearMessages(false);
                            client.gui.hud.setOverlayMessage(Component.empty(), false);
                        });

                final ScenicOverlook overlook = overlookHolder[0];
                captureThreeTiers(context, server, playerName, bots, overlook, outputDir);
                captureBasicFlight(context, server, playerName, bots, overlook, outputDir);
                captureMultiplayerFlyingRiderPov(
                        context, server, playerName, bots, overlook, outputDir);
                captureMultiplayerFlyingSpectatorPov(
                        context, server, playerName, bots, overlook, outputDir);
                captureRangedCombatRiderPov(context, server, playerName, bots, overlook, outputDir);
                captureRangedCombatSpectatorPov(
                        context, server, playerName, bots, overlook, outputDir);
            } finally {
                try {
                    if (!bots.isEmpty()) {
                        server.runOnServer(
                                minecraftServer -> {
                                    for (GalleryBot bot : bots) {
                                        bot.close();
                                    }
                                });
                    }
                } finally {
                    if (connected) {
                        ClientGameTestServers.disconnectFromDedicatedServer(context);
                    }
                }
            }
        }
    }

    private static void configureNormalWorld(final WorldCreationUiState uiState) {
        final Holder<WorldPreset> normalPreset =
                uiState.getSettings()
                        .worldgenLoadContext()
                        .lookupOrThrow(Registries.WORLD_PRESET)
                        .getOrThrow(WorldPresets.NORMAL);
        uiState.setWorldType(new WorldCreationUiState.WorldTypeEntry(normalPreset));
        uiState.setSeed(GALLERY_SEED);
        uiState.setGenerateStructures(true);
        uiState.setDifficulty(Difficulty.PEACEFUL);
    }

    private static Properties naturalServerProperties() {
        final Properties properties = new Properties();
        properties.setProperty(
                "server-port", Integer.toString(ClientGameTestServers.findAvailablePort()));
        properties.setProperty("level-type", "minecraft:normal");
        properties.setProperty("level-seed", GALLERY_SEED);
        properties.setProperty("generate-structures", "true");
        properties.setProperty("view-distance", Integer.toString(GALLERY_VIEW_DISTANCE));
        properties.setProperty(
                "simulation-distance", Integer.toString(GALLERY_SIMULATION_DISTANCE));
        properties.setProperty("spawn-protection", "0");
        properties.setProperty("difficulty", "peaceful");
        properties.setProperty("spawn-monsters", "false");
        properties.setProperty("pvp", "true");
        properties.setProperty("max-players", Integer.toString(MAX_PLAYERS));
        properties.setProperty("max-tick-time", "-1");
        return properties;
    }

    private static void configureDaylightAndRules(final MinecraftServer server) {
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(),
                        "time set " + MORNING_TIME);
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
        server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        server.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
        server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        server.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
        server.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, server);
    }

    private static void captureThreeTiers(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook,
            final Path outputDir) {
        final Vec3 forward = horizontalForward(overlook.yaw());
        final Vec3 right = horizontalRight(overlook.yaw());
        final Vec3 center =
                overlook.standPos()
                        .add(forward.scale(TIERS_FORWARD_OFFSET))
                        .add(0.0D, TIERS_HEIGHT_OFFSET, 0.0D);
        final float faceViewerYaw = wrapDegrees(overlook.yaw() + HALF_TURN_DEGREES);

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.setGameMode(GameType.SURVIVAL);
                    viewer.stopRiding();
                    equipViewerThreeTiers(viewer);
                    teleportPlayer(viewer, overlook.standPos(), overlook.yaw(), TIERS_PITCH);

                    final double[] offsets = {-TIERS_SPACING, 0.0D, TIERS_SPACING};
                    final List<EntityType<MagicCarpetEntity>> types = allTiers();
                    for (int i = 0; i < types.size(); i++) {
                        final Vec3 pos = center.add(right.scale(offsets[i]));
                        spawnCarpet(level, types.get(i), pos, faceViewerYaw);
                    }
                });

        waitForPlayerAt(context, overlook.standPos());
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.FIRST_PERSON);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.getInventory().setSelectedSlot(EMPTY_HOTBAR_SLOT);
                    client.player.setYRot(overlook.yaw());
                    client.player.setXRot(TIERS_PITCH);
                });
        waitForSceneReady(context);
        context.waitTicks(TIERS_PARTICLE_TICKS);
        clearHudNoise(context);
        captureShot(context, outputDir, SHOT_THREE_TIERS);
    }

    private static void captureBasicFlight(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook,
            final Path outputDir) {
        final Vec3 forward = horizontalForward(overlook.yaw());
        final Vec3 heroCenter =
                overlook.standPos()
                        .add(forward.scale(10.0D))
                        .add(0.0D, FLIGHT_CLEARANCE_ABOVE_GROUND, 0.0D);
        final Vec3[] startHolder = new Vec3[1];

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.setGameMode(GameType.SURVIVAL);
                    viewer.stopRiding();
                    equipViewerFlight(viewer, ModItems.basic(), false);

                    final CarpetTier tier = tierOf(level, ModEntities.basic());
                    final Vec3 travel =
                            simulateDisplacement(
                                    tier,
                                    INPUT_FORWARD,
                                    BASIC_FLIGHT_PITCH,
                                    overlook.yaw(),
                                    BASIC_FLIGHT_TICKS);
                    final Vec3 start = heroCenter.subtract(travel);
                    startHolder[0] = start;

                    final MagicCarpetEntity carpet =
                            spawnCarpet(level, ModEntities.basic(), start, overlook.yaw());
                    teleportPlayer(viewer, start, overlook.yaw(), BASIC_FLIGHT_PITCH);
                    require(viewer.startRiding(carpet), "Viewer must mount Basic Magic Carpet");
                });

        waitForMounted(context, startHolder[0]);
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.getInventory().setSelectedSlot(SLOT_ZERO);
                    client.player.setYRot(overlook.yaw());
                    client.player.setXRot(BASIC_FLIGHT_PITCH);
                });
        waitForSceneReady(context);

        context.getInput().holdKey(options -> options.keyUp);
        try {
            waitForServerForward(context, server, playerName);
            context.waitTicks(BASIC_FLIGHT_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_BASIC_FLIGHT);
        } finally {
            context.getInput().releaseKey(options -> options.keyUp);
        }
    }

    private static void captureMultiplayerFlyingRiderPov(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook,
            final Path outputDir) {
        final Vec3 forward = horizontalForward(overlook.yaw());
        final Vec3 right = horizontalRight(overlook.yaw());
        final Vec3 heroAnchor =
                overlook.standPos()
                        .add(forward.scale(14.0D))
                        .add(0.0D, MULTI_ALTITUDE_ABOVE_GROUND, 0.0D);

        final List<RiderPlan> plans =
                List.of(
                        new RiderPlan(
                                bots.get(0),
                                ModEntities.basic(),
                                heroAnchor
                                        .add(forward.scale(10.0D))
                                        .add(right.scale(-7.0D))
                                        .add(0.0D, 0.8D, 0.0D),
                                wrapDegrees(overlook.yaw() + 12.0F),
                                0.0F,
                                INPUT_FORWARD_RIGHT,
                                EnumArmorKit.IRON_EXPLORER,
                                EnumWeaponKit.SWORD_AND_SHIELD),
                        new RiderPlan(
                                bots.get(1),
                                ModEntities.legendary(),
                                heroAnchor
                                        .add(forward.scale(11.5D))
                                        .add(right.scale(6.8D))
                                        .add(0.0D, 1.4D, 0.0D),
                                wrapDegrees(overlook.yaw() - 14.0F),
                                -4.0F,
                                INPUT_FORWARD_CLIMB,
                                EnumArmorKit.DIAMOND_KNIGHT,
                                EnumWeaponKit.DIAMOND_SWORD_AND_TOTEM),
                        new RiderPlan(
                                bots.get(2),
                                ModEntities.advanced(),
                                heroAnchor
                                        .add(forward.scale(16.5D))
                                        .add(right.scale(-3.8D))
                                        .add(0.0D, 2.2D, 0.0D),
                                wrapDegrees(overlook.yaw() + 6.0F),
                                2.0F,
                                INPUT_FORWARD,
                                EnumArmorKit.GOLDEN_SCOUT,
                                EnumWeaponKit.SPYGLASS_AND_TORCH),
                        new RiderPlan(
                                bots.get(3),
                                ModEntities.basic(),
                                heroAnchor
                                        .add(forward.scale(15.5D))
                                        .add(right.scale(10.5D))
                                        .add(0.0D, -1.8D, 0.0D),
                                wrapDegrees(overlook.yaw() - 8.0F),
                                4.0F,
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.NETHERITE_RANGER,
                                EnumWeaponKit.BOW_IDLE));

        final Vec3[] viewerStartHolder = new Vec3[1];
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.setGameMode(GameType.SURVIVAL);
                    viewer.stopRiding();
                    equipViewerFlight(viewer, ModItems.advanced(), false);

                    final CarpetTier viewerTier = tierOf(level, ModEntities.advanced());
                    final Vec3 viewerTravel =
                            simulateDisplacement(
                                    viewerTier,
                                    INPUT_FORWARD,
                                    MULTI_RIDER_PITCH,
                                    overlook.yaw(),
                                    MULTI_FLIGHT_TICKS);
                    final Vec3 viewerStart = heroAnchor.subtract(viewerTravel);
                    viewerStartHolder[0] = viewerStart;
                    final MagicCarpetEntity viewerCarpet =
                            spawnCarpet(level, ModEntities.advanced(), viewerStart, overlook.yaw());
                    teleportPlayer(viewer, viewerStart, overlook.yaw(), MULTI_RIDER_PITCH);
                    require(
                            viewer.startRiding(viewerCarpet),
                            "Viewer must mount Advanced Magic Carpet");

                    stageBotsAtStart(level, plans, MULTI_FLIGHT_TICKS);
                });

        waitForMounted(context, viewerStartHolder[0]);
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.getInventory().setSelectedSlot(SLOT_ZERO);
                    client.player.setYRot(overlook.yaw());
                    client.player.setXRot(MULTI_RIDER_PITCH);
                });
        waitForSceneReady(context);

        context.getInput().holdKey(options -> options.keyUp);
        try {
            waitForServerForward(context, server, playerName);
            activateBotInputs(server, plans);
            context.waitTicks(MULTI_FLIGHT_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_MULTI_RIDER);
        } finally {
            context.getInput().releaseKey(options -> options.keyUp);
            stopBotInputs(server, plans);
        }
    }

    private static void captureMultiplayerFlyingSpectatorPov(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook,
            final Path outputDir) {
        final Vec3 forward = horizontalForward(overlook.yaw());
        final Vec3 right = horizontalRight(overlook.yaw());
        final Vec3 formationCenter =
                overlook.standPos()
                        .add(forward.scale(24.0D))
                        .add(0.0D, MULTI_ALTITUDE_ABOVE_GROUND, 0.0D);

        final Vec3 spectatorPos =
                formationCenter
                        .add(forward.scale(-SPECTATOR_BACK_OFFSET))
                        .add(right.scale(SPECTATOR_RIGHT_OFFSET))
                        .add(0.0D, SPECTATOR_HEIGHT_OFFSET, 0.0D);
        final Vec3 lookTarget = formationCenter.add(0.0D, -1.0D, 0.0D);
        final float spectatorYaw = yawTowards(spectatorPos, lookTarget);
        final float spectatorPitch = pitchTowards(spectatorPos, lookTarget);

        final float squadYaw = wrapDegrees(overlook.yaw() - 18.0F);
        final List<RiderPlan> plans =
                List.of(
                        new RiderPlan(
                                bots.get(0),
                                ModEntities.legendary(),
                                formationCenter
                                        .add(forward.scale(3.0D))
                                        .add(right.scale(-3.5D))
                                        .add(0.0D, 2.5D, 0.0D),
                                wrapDegrees(squadYaw - 8.0F),
                                -5.0F,
                                INPUT_FORWARD_CLIMB,
                                EnumArmorKit.DIAMOND_KNIGHT,
                                EnumWeaponKit.DIAMOND_SWORD_AND_TOTEM),
                        new RiderPlan(
                                bots.get(1),
                                ModEntities.advanced(),
                                formationCenter
                                        .add(forward.scale(-1.5D))
                                        .add(right.scale(1.5D))
                                        .add(0.0D, 0.5D, 0.0D),
                                squadYaw,
                                0.0F,
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.GOLDEN_SCOUT,
                                EnumWeaponKit.SWORD_AND_SHIELD),
                        new RiderPlan(
                                bots.get(2),
                                ModEntities.basic(),
                                formationCenter
                                        .add(forward.scale(-4.5D))
                                        .add(right.scale(-4.0D))
                                        .add(0.0D, -1.5D, 0.0D),
                                wrapDegrees(squadYaw + 10.0F),
                                3.0F,
                                INPUT_FORWARD_RIGHT,
                                EnumArmorKit.IRON_EXPLORER,
                                EnumWeaponKit.SPYGLASS_AND_TORCH),
                        new RiderPlan(
                                bots.get(3),
                                ModEntities.advanced(),
                                formationCenter
                                        .add(forward.scale(5.5D))
                                        .add(right.scale(4.0D))
                                        .add(0.0D, 1.8D, 0.0D),
                                wrapDegrees(squadYaw - 12.0F),
                                -2.0F,
                                INPUT_FORWARD,
                                EnumArmorKit.NETHERITE_RANGER,
                                EnumWeaponKit.BOW_IDLE),
                        new RiderPlan(
                                bots.get(4),
                                ModEntities.basic(),
                                formationCenter
                                        .add(forward.scale(-2.0D))
                                        .add(right.scale(5.5D))
                                        .add(0.0D, -2.0D, 0.0D),
                                wrapDegrees(squadYaw + 6.0F),
                                2.0F,
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.DIAMOND_SCOUT,
                                EnumWeaponKit.SWORD_AND_SHIELD));

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.stopRiding();
                    viewer.setGameMode(GameType.SPECTATOR);
                    teleportPlayer(viewer, spectatorPos, spectatorYaw, spectatorPitch);
                    stageBotsAtStart(level, plans, MULTI_FLIGHT_TICKS);
                });

        waitForPlayerAt(context, spectatorPos);
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.FIRST_PERSON);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.setYRot(spectatorYaw);
                    client.player.setXRot(spectatorPitch);
                });
        waitForSceneReady(context);

        activateBotInputs(server, plans);
        try {
            context.waitTicks(MULTI_FLIGHT_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_MULTI_SPECTATOR);
        } finally {
            stopBotInputs(server, plans);
        }
    }

    private static void captureRangedCombatRiderPov(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook,
            final Path outputDir) {
        final Vec3 forward = horizontalForward(overlook.yaw());
        final Vec3 right = horizontalRight(overlook.yaw());
        final Vec3 viewerHero =
                overlook.standPos()
                        .add(forward.scale(16.0D))
                        .add(0.0D, COMBAT_ALTITUDE_ABOVE_GROUND, 0.0D);

        final Vec3 samHero =
                viewerHero.add(forward.scale(11.5D)).add(right.scale(-7.0D)).add(0.0D, -1.0D, 0.0D);
        final Vec3 kaiHero =
                viewerHero.add(forward.scale(16.0D)).add(right.scale(-3.8D)).add(0.0D, -2.0D, 0.0D);
        final Vec3 noorHero =
                viewerHero.add(forward.scale(12.5D)).add(right.scale(4.8D)).add(0.0D, -1.6D, 0.0D);
        final Vec3 mayaHero =
                viewerHero.add(forward.scale(17.5D)).add(right.scale(9.0D)).add(0.0D, -0.8D, 0.0D);

        final float viewerYaw = overlook.yaw();
        final float viewerPitch = COMBAT_RIDER_PITCH;

        final List<RiderPlan> plans =
                List.of(
                        new RiderPlan(
                                bots.get(0),
                                ModEntities.legendary(),
                                samHero,
                                yawTowards(samHero, viewerHero),
                                pitchTowards(samHero, viewerHero),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.DIAMOND_KNIGHT,
                                EnumWeaponKit.BOW_DRAWING),
                        new RiderPlan(
                                bots.get(1),
                                ModEntities.advanced(),
                                kaiHero,
                                yawTowards(kaiHero, viewerHero),
                                pitchTowards(kaiHero, viewerHero),
                                INPUT_STRAFE_LEFT,
                                EnumArmorKit.NETHERITE_RANGER,
                                EnumWeaponKit.CHARGED_CROSSBOW),
                        new RiderPlan(
                                bots.get(2),
                                ModEntities.basic(),
                                noorHero,
                                yawTowards(noorHero, viewerHero),
                                pitchTowards(noorHero, viewerHero),
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.IRON_EXPLORER,
                                EnumWeaponKit.BOW_DRAWING),
                        new RiderPlan(
                                bots.get(3),
                                ModEntities.advanced(),
                                mayaHero,
                                yawTowards(mayaHero, viewerHero),
                                pitchTowards(mayaHero, viewerHero),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.GOLDEN_SCOUT,
                                EnumWeaponKit.CHARGED_CROSSBOW));

        final Vec3[] viewerStartHolder = new Vec3[1];
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.setGameMode(GameType.SURVIVAL);
                    viewer.stopRiding();
                    equipViewerFlight(viewer, ModItems.advanced(), true);

                    final CarpetTier viewerTier = tierOf(level, ModEntities.advanced());
                    final Vec3 viewerTravel =
                            simulateDisplacement(
                                    viewerTier,
                                    INPUT_FORWARD,
                                    viewerPitch,
                                    viewerYaw,
                                    COMBAT_FLIGHT_TICKS);
                    final Vec3 viewerStart = viewerHero.subtract(viewerTravel);
                    viewerStartHolder[0] = viewerStart;
                    final MagicCarpetEntity viewerCarpet =
                            spawnCarpet(level, ModEntities.advanced(), viewerStart, viewerYaw);
                    teleportPlayer(viewer, viewerStart, viewerYaw, viewerPitch);
                    require(
                            viewer.startRiding(viewerCarpet),
                            "Viewer must mount Advanced Magic Carpet for ranged combat");

                    stageBotsAtStart(level, plans, COMBAT_FLIGHT_TICKS);
                });

        waitForMounted(context, viewerStartHolder[0]);
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.getInventory().setSelectedSlot(SLOT_ZERO);
                    client.player.setYRot(viewerYaw);
                    client.player.setXRot(viewerPitch);
                });
        waitForSceneReady(context);
        verifyBotCombatEquipmentSynced(context, server, plans);

        context.getInput().holdKey(options -> options.keyUp);
        try {
            context.getInput().holdKey(options -> options.keyUse);
            waitForServerForward(context, server, playerName);
            activateBotInputs(server, plans);
            startBotRangedPoses(server, plans);
            context.waitTicks(COMBAT_FLIGHT_TICKS - COMBAT_ARROW_FLIGHT_TICKS);
            server.runOnServer(
                    minecraftServer -> {
                        final ServerPlayer viewer = player(minecraftServer, playerName);
                        final ServerLevel level = viewer.level();
                        final ServerPlayer sam = bots.get(0).player();
                        final ServerPlayer kai = bots.get(1).player();
                        final ServerPlayer noor = bots.get(2).player();
                        final ServerPlayer maya = bots.get(3).player();

                        launchArrow(
                                level,
                                viewer,
                                viewer.position()
                                        .add(forward.scale(3.0D))
                                        .add(right.scale(-0.6D))
                                        .add(0.0D, EYE_HEIGHT_OFFSET - 0.3D, 0.0D),
                                sam.position().add(0.6D, 1.2D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                viewer,
                                viewer.position()
                                        .add(forward.scale(3.2D))
                                        .add(right.scale(0.8D))
                                        .add(0.0D, EYE_HEIGHT_OFFSET - 0.3D, 0.0D),
                                noor.position().add(-0.5D, 1.3D, 0.0D),
                                EnumArrowStyle.SPECTRAL);

                        launchArrow(
                                level,
                                sam,
                                sam.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                viewer.position()
                                        .add(forward.scale(4.0D))
                                        .add(right.scale(-2.6D))
                                        .add(0.0D, EYE_HEIGHT_OFFSET + 0.4D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                kai,
                                kai.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                viewer.position()
                                        .add(forward.scale(4.5D))
                                        .add(right.scale(1.8D))
                                        .add(0.0D, EYE_HEIGHT_OFFSET + 0.2D, 0.0D),
                                EnumArrowStyle.SPECTRAL);
                        launchArrow(
                                level,
                                noor,
                                noor.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                viewer.position()
                                        .add(forward.scale(4.0D))
                                        .add(right.scale(2.8D))
                                        .add(0.0D, EYE_HEIGHT_OFFSET + 0.5D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                maya,
                                maya.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                sam.position().add(0.0D, EYE_HEIGHT_OFFSET + 1.0D, 0.0D),
                                EnumArrowStyle.SPECTRAL);
                    });
            context.waitTicks(COMBAT_ARROW_FLIGHT_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_COMBAT_RIDER);
        } finally {
            context.getInput().releaseKey(options -> options.keyUse);
            context.getInput().releaseKey(options -> options.keyUp);
            stopBotInputs(server, plans);
        }
    }

    private static void captureRangedCombatSpectatorPov(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook,
            final Path outputDir) {
        final Vec3 forward = horizontalForward(overlook.yaw());
        final Vec3 right = horizontalRight(overlook.yaw());
        final Vec3 arenaCenter =
                overlook.standPos()
                        .add(forward.scale(26.0D))
                        .add(0.0D, COMBAT_ALTITUDE_ABOVE_GROUND, 0.0D);

        final Vec3 spectatorPos =
                arenaCenter.add(forward.scale(-13.5D)).add(right.scale(2.5D)).add(0.0D, 5.0D, 0.0D);
        final Vec3 lookTarget = arenaCenter.add(0.0D, 0.5D, 0.0D);
        final float spectatorYaw = yawTowards(spectatorPos, lookTarget);
        final float spectatorPitch = pitchTowards(spectatorPos, lookTarget);

        final Vec3 westLead =
                arenaCenter.add(right.scale(-8.0D)).add(forward.scale(-1.0D)).add(0.0D, 1.8D, 0.0D);
        final Vec3 westWing =
                arenaCenter.add(right.scale(-6.0D)).add(forward.scale(3.5D)).add(0.0D, -1.6D, 0.0D);
        final Vec3 eastLead =
                arenaCenter.add(right.scale(7.5D)).add(forward.scale(1.5D)).add(0.0D, 2.2D, 0.0D);
        final Vec3 eastFlank =
                arenaCenter.add(right.scale(6.5D)).add(forward.scale(-2.5D)).add(0.0D, -1.2D, 0.0D);
        final Vec3 eastHigh =
                arenaCenter.add(right.scale(2.5D)).add(forward.scale(6.5D)).add(0.0D, 4.2D, 0.0D);

        final List<RiderPlan> plans =
                List.of(
                        new RiderPlan(
                                bots.get(0),
                                ModEntities.legendary(),
                                westLead,
                                yawTowards(westLead, eastLead),
                                pitchTowards(westLead, eastLead),
                                INPUT_STRAFE_LEFT,
                                EnumArmorKit.DIAMOND_KNIGHT,
                                EnumWeaponKit.BOW_DRAWING),
                        new RiderPlan(
                                bots.get(1),
                                ModEntities.advanced(),
                                westWing,
                                yawTowards(westWing, eastFlank),
                                pitchTowards(westWing, eastFlank),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.GOLDEN_SCOUT,
                                EnumWeaponKit.CHARGED_CROSSBOW),
                        new RiderPlan(
                                bots.get(2),
                                ModEntities.advanced(),
                                eastLead,
                                yawTowards(eastLead, westLead),
                                pitchTowards(eastLead, westLead),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.NETHERITE_RANGER,
                                EnumWeaponKit.BOW_DRAWING),
                        new RiderPlan(
                                bots.get(3),
                                ModEntities.basic(),
                                eastFlank,
                                yawTowards(eastFlank, westWing),
                                pitchTowards(eastFlank, westWing),
                                INPUT_STRAFE_LEFT,
                                EnumArmorKit.IRON_EXPLORER,
                                EnumWeaponKit.CHARGED_CROSSBOW),
                        new RiderPlan(
                                bots.get(4),
                                ModEntities.basic(),
                                eastHigh,
                                yawTowards(eastHigh, westLead),
                                pitchTowards(eastHigh, westLead),
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.DIAMOND_SCOUT,
                                EnumWeaponKit.BOW_DRAWING));

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.stopRiding();
                    viewer.setGameMode(GameType.SPECTATOR);
                    teleportPlayer(viewer, spectatorPos, spectatorYaw, spectatorPitch);
                    stageBotsAtStart(level, plans, COMBAT_FLIGHT_TICKS);
                });

        waitForPlayerAt(context, spectatorPos);
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.FIRST_PERSON);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.setYRot(spectatorYaw);
                    client.player.setXRot(spectatorPitch);
                });
        waitForSceneReady(context);
        verifyBotCombatEquipmentSynced(context, server, plans);

        activateBotInputs(server, plans);
        startBotRangedPoses(server, plans);
        try {
            context.waitTicks(COMBAT_FLIGHT_TICKS - COMBAT_ARROW_FLIGHT_TICKS);
            server.runOnServer(
                    minecraftServer -> {
                        final ServerLevel level = minecraftServer.overworld();
                        final ServerPlayer b0 = bots.get(0).player();
                        final ServerPlayer b1 = bots.get(1).player();
                        final ServerPlayer b2 = bots.get(2).player();
                        final ServerPlayer b3 = bots.get(3).player();
                        final ServerPlayer b4 = bots.get(4).player();

                        launchArrow(
                                level,
                                b0,
                                b0.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b2.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.9D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b0,
                                b0.position().add(0.0D, EYE_HEIGHT_OFFSET - 0.2D, 0.0D),
                                b3.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.6D, 0.0D),
                                EnumArrowStyle.SPECTRAL);
                        launchArrow(
                                level,
                                b1,
                                b1.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b3.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.4D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b2,
                                b2.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b0.position().add(0.0D, EYE_HEIGHT_OFFSET + 1.1D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b3,
                                b3.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b1.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.8D, 0.0D),
                                EnumArrowStyle.SPECTRAL);
                        launchArrow(
                                level,
                                b4,
                                b4.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b0.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.4D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b1,
                                b1.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.3D, 0.0D),
                                b4.position().add(0.0D, EYE_HEIGHT_OFFSET - 0.3D, 0.0D),
                                EnumArrowStyle.SPECTRAL);
                    });
            context.waitTicks(COMBAT_ARROW_FLIGHT_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_COMBAT_SPECTATOR);
        } finally {
            stopBotInputs(server, plans);
        }
    }

    private static void stageBotsAtStart(
            final ServerLevel level, final List<RiderPlan> plans, final int flightTicks) {
        for (RiderPlan plan : plans) {
            final ServerPlayer bot = plan.bot().player();
            bot.stopUsingItem();
            bot.stopRiding();
            bot.setGameMode(GameType.SURVIVAL);
            bot.setLastClientInput(Input.EMPTY);
            equipBot(bot, plan.armor(), plan.weapon());

            final CarpetTier tier = tierOf(level, plan.carpetType());
            final Vec3 travel =
                    simulateDisplacement(tier, plan.input(), plan.pitch(), plan.yaw(), flightTicks);
            final Vec3 start = plan.heroPos().subtract(travel);
            final MagicCarpetEntity carpet =
                    spawnCarpet(level, plan.carpetType(), start, plan.yaw());
            teleportPlayer(bot, start, plan.yaw(), plan.pitch());
            require(
                    bot.startRiding(carpet),
                    "Bot " + bot.getPlainTextName() + " must mount " + plan.carpetType());
        }
    }

    private static void activateBotInputs(
            final TestDedicatedServerContext server, final List<RiderPlan> plans) {
        server.runOnServer(
                minecraftServer -> {
                    for (RiderPlan plan : plans) {
                        plan.bot().player().setLastClientInput(plan.input());
                    }
                });
    }

    private static void startBotRangedPoses(
            final TestDedicatedServerContext server, final List<RiderPlan> plans) {
        server.runOnServer(
                minecraftServer -> {
                    for (RiderPlan plan : plans) {
                        if (plan.weapon() == EnumWeaponKit.BOW_DRAWING) {
                            plan.bot().player().startUsingItem(InteractionHand.MAIN_HAND);
                        }
                    }
                });
    }

    private static void stopBotInputs(
            final TestDedicatedServerContext server, final List<RiderPlan> plans) {
        server.runOnServer(
                minecraftServer -> {
                    for (RiderPlan plan : plans) {
                        final ServerPlayer bot = plan.bot().player();
                        bot.setLastClientInput(Input.EMPTY);
                        bot.stopUsingItem();
                    }
                });
    }

    private static void launchArrow(
            final ServerLevel level,
            final ServerPlayer shooter,
            final Vec3 origin,
            final Vec3 target,
            final EnumArrowStyle style) {
        final Vec3 direction = target.subtract(origin).normalize();
        final Vec3 start = origin.add(direction.scale(1.35D));
        final AbstractArrow projectile;
        if (style == EnumArrowStyle.SPECTRAL) {
            projectile =
                    new SpectralArrow(
                            level,
                            start.x,
                            start.y,
                            start.z,
                            new ItemStack(Items.SPECTRAL_ARROW),
                            new ItemStack(Items.BOW));
        } else {
            projectile =
                    new Arrow(
                            level,
                            start.x,
                            start.y,
                            start.z,
                            new ItemStack(Items.ARROW),
                            new ItemStack(Items.BOW));
        }
        projectile.setOwner(shooter);
        projectile.setCritArrow(true);
        projectile.shoot(
                direction.x, direction.y + 0.04D, direction.z, (float) ARROW_LAUNCH_SPEED, 0.0F);
        level.addFreshEntity(projectile);
    }

    private static Vec3 simulateDisplacement(
            final CarpetTier tier,
            final Input input,
            final float pitch,
            final float yawDegrees,
            final int ticks) {
        Vec3 velocity = Vec3.ZERO;
        Vec3 total = Vec3.ZERO;
        final Vec3 target =
                CarpetMotion.targetVelocity(
                        input, pitch, (float) Math.toRadians(yawDegrees), tier.maxSpeed());
        for (int tick = 0; tick < ticks; tick++) {
            velocity = CarpetMotion.smoothVelocity(velocity, target, tier.accelerationTime());
            total = total.add(velocity);
        }
        return total;
    }

    private static CarpetTier tierOf(
            final ServerLevel level, final EntityType<MagicCarpetEntity> type) {
        return level.registryAccess()
                .lookupOrThrow(CarpetTier.REGISTRY)
                .getValueOrThrow(CarpetTier.key(EntityType.getKey(type)));
    }

    private static MagicCarpetEntity spawnCarpet(
            final ServerLevel level,
            final EntityType<MagicCarpetEntity> type,
            final Vec3 pos,
            final float yaw) {
        final MagicCarpetEntity carpet = type.create(level, EntitySpawnReason.COMMAND);
        require(carpet != null, "Expected registered MagicCarpet entity for " + type);
        carpet.setPos(pos.x, pos.y, pos.z);
        carpet.setYRot(yaw);
        carpet.yRotO = yaw;
        require(level.addFreshEntity(carpet), "Failed to add carpet " + type + " to level");
        return carpet;
    }

    private static void clearSceneEntities(
            final ServerLevel level,
            final Vec3 center,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook) {
        for (GalleryBot bot : bots) {
            final ServerPlayer player = bot.player();
            player.stopUsingItem();
            player.stopRiding();
            player.setLastClientInput(Input.EMPTY);
            parkBotAway(player, overlook);
        }
        final AABB box = new AABB(center, center).inflate(SCENE_CLEANUP_RADIUS);
        level.getEntitiesOfClass(MagicCarpetEntity.class, box).forEach(Entity::discard);
        level.getEntitiesOfClass(AbstractArrow.class, box).forEach(Entity::discard);
    }

    private static void parkBotAway(final ServerPlayer bot, final ScenicOverlook overlook) {
        final Vec3 behind = horizontalForward(overlook.yaw()).scale(-60.0D);
        final Vec3 parkPos = overlook.standPos().add(behind).add(0.0D, 30.0D, 0.0D);
        bot.setGameMode(GameType.SPECTATOR);
        teleportPlayer(bot, parkPos, overlook.yaw(), 0.0F);
    }

    private static void equipViewerThreeTiers(final ServerPlayer viewer) {
        viewer.getInventory().clearContent();
        viewer.getInventory().setItem(SLOT_ZERO, new ItemStack(ModItems.basic()));
        viewer.getInventory().setItem(SLOT_ONE, new ItemStack(ModItems.advanced()));
        viewer.getInventory().setItem(SLOT_TWO, new ItemStack(ModItems.legendary()));
        viewer.getInventory().setItem(SLOT_THREE, new ItemStack(Items.BOW));
        viewer.getInventory().setItem(SLOT_FOUR, new ItemStack(Items.DIAMOND_PICKAXE));
        viewer.getInventory().setItem(SLOT_FIVE, new ItemStack(Items.COOKED_BEEF, STEAK_COUNT));
        viewer.getInventory().setItem(SLOT_SIX, new ItemStack(Items.TORCH, TORCH_COUNT));
        viewer.getInventory().setItem(SLOT_SEVEN, new ItemStack(Items.WATER_BUCKET));
        viewer.getInventory().setSelectedSlot(EMPTY_HOTBAR_SLOT);
        viewer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        viewer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        viewer.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        viewer.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        restoreVitals(viewer);
    }

    private static void equipViewerFlight(
            final ServerPlayer viewer, final Item carpetItem, final boolean combat) {
        viewer.getInventory().clearContent();
        if (combat) {
            viewer.getInventory().setItem(SLOT_ZERO, new ItemStack(Items.BOW));
            viewer.getInventory().setItem(SLOT_ONE, chargedCrossbow());
            viewer.getInventory().setItem(SLOT_TWO, new ItemStack(Items.DIAMOND_SWORD));
            viewer.getInventory().setItem(SLOT_THREE, new ItemStack(carpetItem));
            viewer.getInventory()
                    .setItem(SLOT_FOUR, new ItemStack(Items.GOLDEN_CARROT, GOLDEN_CARROT_COUNT));
            viewer.getInventory().setItem(SLOT_FIVE, new ItemStack(Items.ARROW, ARROW_STACK_COUNT));
            viewer.getInventory().setItem(SLOT_SIX, new ItemStack(Items.WATER_BUCKET));
            viewer.getInventory().setItem(SLOT_SEVEN, new ItemStack(Items.SPYGLASS));
            viewer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
            viewer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            viewer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            viewer.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            viewer.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.ARROW));
        } else {
            viewer.getInventory().setItem(SLOT_ZERO, new ItemStack(Items.DIAMOND_SWORD));
            viewer.getInventory().setItem(SLOT_ONE, new ItemStack(Items.BOW));
            viewer.getInventory().setItem(SLOT_TWO, new ItemStack(Items.DIAMOND_PICKAXE));
            viewer.getInventory().setItem(SLOT_THREE, new ItemStack(carpetItem));
            viewer.getInventory().setItem(SLOT_FOUR, new ItemStack(Items.COOKED_BEEF, STEAK_COUNT));
            viewer.getInventory().setItem(SLOT_FIVE, new ItemStack(Items.TORCH, TORCH_COUNT));
            viewer.getInventory().setItem(SLOT_SIX, new ItemStack(Items.WATER_BUCKET));
            viewer.getInventory().setItem(SLOT_SEVEN, new ItemStack(Items.SPYGLASS));
            viewer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            viewer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            viewer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            viewer.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            viewer.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        viewer.getInventory().setSelectedSlot(SLOT_ZERO);
        restoreVitals(viewer);
    }

    private static void equipBot(
            final ServerPlayer bot, final EnumArmorKit armor, final EnumWeaponKit weapon) {
        bot.getInventory().clearContent();
        switch (armor) {
            case IRON_EXPLORER -> {
                bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            }
            case DIAMOND_KNIGHT -> {
                bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }
            case GOLDEN_SCOUT -> {
                bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
            }
            case NETHERITE_RANGER -> {
                bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
            }
            case DIAMOND_SCOUT -> {
                bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }
        }
        switch (weapon) {
            case SWORD_AND_SHIELD -> {
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
            case DIAMOND_SWORD_AND_TOTEM -> {
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            }
            case SPYGLASS_AND_TORCH -> {
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.SPYGLASS));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
            }
            case BOW_IDLE, BOW_DRAWING -> {
                bot.getInventory().setItem(SLOT_ONE, new ItemStack(Items.ARROW, ARROW_STACK_COUNT));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.ARROW));
            }
            case CHARGED_CROSSBOW -> {
                bot.getInventory().setItem(SLOT_ONE, new ItemStack(Items.ARROW, ARROW_STACK_COUNT));
                bot.setItemSlot(EquipmentSlot.MAINHAND, chargedCrossbow());
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
        }
        restoreVitals(bot);
    }

    private static ItemStack chargedCrossbow() {
        final ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        crossbow.set(
                DataComponents.CHARGED_PROJECTILES,
                ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        return crossbow;
    }

    private static void restoreVitals(final ServerPlayer player) {
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(FoodConstants.MAX_FOOD);
    }

    private static void teleportPlayer(
            final ServerPlayer player, final Vec3 pos, final float yaw, final float pitch) {
        player.teleportTo(player.level(), pos.x, pos.y, pos.z, Set.of(), yaw, pitch, true);
        player.setYHeadRot(yaw);
        player.setYBodyRot(yaw);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static void waitForPlayerAt(final ClientGameTestContext context, final Vec3 target) {
        context.waitFor(
                client ->
                        client.player != null
                                && client.player.position().distanceTo(target) < 1.0D
                                && client.player.getVehicle() == null,
                SYNC_TIMEOUT_TICKS);
    }

    private static void verifyBotCombatEquipmentSynced(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final List<RiderPlan> plans) {
        final List<SyncedWeaponCheck> checks =
                server.computeOnServer(
                        minecraftServer ->
                                plans.stream()
                                        .map(
                                                plan ->
                                                        new SyncedWeaponCheck(
                                                                plan.bot().player().getId(),
                                                                plan.bot()
                                                                        .player()
                                                                        .getPlainTextName(),
                                                                plan.weapon()
                                                                                == EnumWeaponKit
                                                                                        .BOW_DRAWING
                                                                        ? Items.BOW
                                                                        : Items.CROSSBOW))
                                        .toList());
        context.waitFor(
                client -> {
                    if (client.level == null) {
                        return false;
                    }
                    for (SyncedWeaponCheck check : checks) {
                        final Entity entity = client.level.getEntity(check.entityId());
                        if (!(entity instanceof Player remote)
                                || !remote.getMainHandItem().is(check.expectedMainHand())) {
                            return false;
                        }
                    }
                    return true;
                },
                SYNC_TIMEOUT_TICKS);
    }

    private static void waitForMounted(
            final ClientGameTestContext context, final Vec3 carpetStart) {
        context.waitFor(
                client ->
                        client.player != null
                                && client.player.getVehicle() instanceof MagicCarpetEntity carpet
                                && carpet.position().distanceTo(carpetStart) < 1.5D,
                SYNC_TIMEOUT_TICKS);
    }

    private static void waitForServerForward(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName) {
        ClientGameTestWaits.waitForServer(
                context,
                server,
                minecraftServer ->
                        player(minecraftServer, playerName).getLastClientInput().forward(),
                SYNC_TIMEOUT_TICKS,
                "forward input reaches the server");
    }

    private static void waitForSceneReady(final ClientGameTestContext context) {
        ClientGameTestWaits.waitForChunkWindow(
                context, CHUNK_WINDOW_RADIUS, CHUNK_WAIT_TIMEOUT_TICKS);
        ClientGameTestWaits.waitForRenderSettled(
                context, RENDER_STABLE_TICKS, RENDER_WAIT_TIMEOUT_TICKS);
        context.waitTicks(SETTLE_TICKS);
    }

    private static void clearHudNoise(final ClientGameTestContext context) {
        context.runOnClient(
                client -> {
                    client.gui.hud.getChat().clearMessages(false);
                    client.gui.hud.setOverlayMessage(Component.empty(), false);
                });
        context.waitTick();
    }

    private static void captureShot(
            final ClientGameTestContext context, final Path outputDir, final String name) {
        context.takeScreenshot(
                TestScreenshotOptions.of(name)
                        .disableCounterPrefix()
                        .withSize(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT)
                        .withDestinationDir(outputDir));
    }

    private static ScenicOverlook findScenicOverlook(final ServerLevel level) {
        final BlockPos spawn = level.getRespawnData().pos();
        ScenicOverlook best = null;
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx += SCAN_STEP) {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz += SCAN_STEP) {
                final int x = spawn.getX() + dx;
                final int z = spawn.getZ() + dz;
                final int y = surfaceY(level, x, z);
                final BlockPos floorPos = new BlockPos(x, y - 1, z);
                final BlockState floor = level.getBlockState(floorPos);
                if (!level.getFluidState(floorPos).isEmpty()
                        || !level.getFluidState(new BlockPos(x, y, z)).isEmpty()
                        || !(floor.is(BlockTags.DIRT)
                                || floor.is(BlockTags.SAND)
                                || floor.is(BlockTags.BASE_STONE_OVERWORLD))
                        || !hasOpenStandingArea(level, x, y, z)) {
                    continue;
                }
                for (float yaw : CANDIDATE_YAWS) {
                    if (!hasClearCarpetLine(level, x, y, z, yaw)) {
                        continue;
                    }
                    final int score = scoreVista(level, x, y, z, yaw);
                    if (best == null || score > best.score()) {
                        best =
                                new ScenicOverlook(
                                        new Vec3(x + HALF_BLOCK, y, z + HALF_BLOCK), yaw, score);
                    }
                }
            }
        }
        require(best != null, "Failed to find a scenic natural overlook near " + spawn);
        MagicCarpet.LOGGER.info(
                "Selected scenic overlook at {} yaw {} (score {})",
                best.standPos(),
                best.yaw(),
                best.score());
        return best;
    }

    private static boolean hasOpenStandingArea(
            final ServerLevel level, final int x, final int y, final int z) {
        final BlockPos feet = new BlockPos(x, y, z);
        if (!level.canSeeSky(feet.above())) {
            return false;
        }
        for (int dy = 0; dy < GROUND_CLEARANCE_HEIGHT; dy++) {
            if (!isPassable(level.getBlockState(feet.above(dy)))) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasClearCarpetLine(
            final ServerLevel level, final int x, final int y, final int z, final float yaw) {
        final Vec3 stand = new Vec3(x + HALF_BLOCK, y, z + HALF_BLOCK);
        final Vec3 forward = horizontalForward(yaw);
        final Vec3 right = horizontalRight(yaw);
        for (int step = 1; step <= GROUND_CLEARANCE_RADIUS + 2; step++) {
            for (int lat = -GROUND_CLEARANCE_RADIUS; lat <= GROUND_CLEARANCE_RADIUS; lat++) {
                final Vec3 sample = stand.add(forward.scale(step)).add(right.scale(lat));
                final int sx = Mth.floor(sample.x);
                final int sz = Mth.floor(sample.z);
                final int sy = surfaceY(level, sx, sz);
                if (sy > y + 1) {
                    return false;
                }
                for (int dy = 1; dy <= GROUND_CLEARANCE_HEIGHT; dy++) {
                    if (!isPassable(level.getBlockState(new BlockPos(sx, y + dy, sz)))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static int scoreVista(
            final ServerLevel level, final int x, final int y, final int z, final float yaw) {
        final Vec3 forward = horizontalForward(yaw);
        final Vec3 right = horizontalRight(yaw);
        int score = 0;
        int trees = 0;
        int valleyDropSamples = 0;
        int distantHills = 0;
        int waterSamples = 0;
        for (int dist = SCENIC_MIN_DISTANCE; dist <= SCENIC_MAX_DISTANCE; dist += SCENIC_STEP) {
            for (int side = -SCENIC_LATERAL_HALF_SPAN;
                    side <= SCENIC_LATERAL_HALF_SPAN;
                    side += SCENIC_STEP) {
                final int sx = Mth.floor(x + forward.x * dist + right.x * side);
                final int sz = Mth.floor(z + forward.z * dist + right.z * side);
                final int topMotion = level.getHeight(Heightmap.Types.MOTION_BLOCKING, sx, sz);
                final int topNoLeaves =
                        level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                if (topMotion > topNoLeaves
                        && level.getBlockState(new BlockPos(sx, topMotion - 1, sz))
                                .is(BlockTags.LEAVES)) {
                    trees++;
                }
                final int delta = y - topNoLeaves;
                if (dist <= 32 && delta >= OVERLOOK_DROP_MIN && delta <= OVERLOOK_DROP_MAX) {
                    valleyDropSamples++;
                }
                if (dist >= 40 && topNoLeaves >= y + 2 && topNoLeaves <= y + 24) {
                    distantHills++;
                }
                if (!level.getFluidState(new BlockPos(sx, topNoLeaves - 1, sz)).isEmpty()) {
                    waterSamples++;
                }
                if (level.canSeeSky(new BlockPos(sx, topMotion + 1, sz))) {
                    score += SCENIC_OPEN_SKY_WEIGHT;
                }
            }
        }
        score += Math.min(valleyDropSamples, 14) * SCENIC_RELIEF_WEIGHT;
        score += Math.min(distantHills, 12) * SCENIC_RELIEF_WEIGHT;
        score += Math.min(trees, 16) * SCENIC_TREE_WEIGHT;
        score += Math.min(waterSamples, 8) * SCENIC_WATER_WEIGHT;
        return score;
    }

    private static int surfaceY(final ServerLevel level, final int x, final int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private static boolean isPassable(final BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    private static List<EntityType<MagicCarpetEntity>> allTiers() {
        return List.of(ModEntities.basic(), ModEntities.advanced(), ModEntities.legendary());
    }

    private static Vec3 horizontalForward(final float yawDegrees) {
        final float rad = (float) Math.toRadians(yawDegrees);
        return new Vec3(-Mth.sin(rad), 0.0D, Mth.cos(rad));
    }

    private static Vec3 horizontalRight(final float yawDegrees) {
        final float rad = (float) Math.toRadians(yawDegrees);
        return new Vec3(-Mth.cos(rad), 0.0D, -Mth.sin(rad));
    }

    private static float yawTowards(final Vec3 from, final Vec3 to) {
        final Vec3 delta = to.subtract(from);
        return (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - QUARTER_TURN_DEGREES;
    }

    private static float pitchTowards(final Vec3 from, final Vec3 to) {
        final Vec3 delta = to.subtract(from);
        final double horizontal = Math.hypot(delta.x, delta.z);
        return (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
    }

    private static float wrapDegrees(final float yaw) {
        return Mth.wrapDegrees(yaw);
    }

    private static ServerPlayer player(final MinecraftServer server, final String name) {
        final ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        require(player != null, "Expected player " + name + " to remain connected");
        return player;
    }

    private static void require(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private enum EnumArmorKit {
        IRON_EXPLORER,
        DIAMOND_KNIGHT,
        GOLDEN_SCOUT,
        NETHERITE_RANGER,
        DIAMOND_SCOUT
    }

    private enum EnumWeaponKit {
        SWORD_AND_SHIELD,
        DIAMOND_SWORD_AND_TOTEM,
        SPYGLASS_AND_TORCH,
        BOW_IDLE,
        BOW_DRAWING,
        CHARGED_CROSSBOW
    }

    private enum EnumArrowStyle {
        CRIT,
        SPECTRAL
    }

    private record ScenicOverlook(Vec3 standPos, float yaw, int score) {}

    private record RiderPlan(
            GalleryBot bot,
            EntityType<MagicCarpetEntity> carpetType,
            Vec3 heroPos,
            float yaw,
            float pitch,
            Input input,
            EnumArmorKit armor,
            EnumWeaponKit weapon) {}

    private record SyncedWeaponCheck(int entityId, String name, Item expectedMainHand) {}

    private static final class GalleryBot implements AutoCloseable {
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final Connection connection;
        private final EmbeddedChannel channel;

        private GalleryBot(
                final MinecraftServer server,
                final ServerPlayer player,
                final Connection connection,
                final EmbeddedChannel channel) {
            this.server = server;
            this.player = player;
            this.connection = connection;
            this.channel = channel;
        }

        private static GalleryBot join(
                final MinecraftServer server, final ServerLevel level, final String name) {
            final GameProfile profile = UUIDUtil.createOfflineProfile(name);
            final ServerPlayer player =
                    new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            final ServerPlayer[] playerRef = new ServerPlayer[] {player};
            final Connection connection = new Connection(PacketFlow.SERVERBOUND);
            final EmbeddedChannel channel =
                    new EmbeddedChannel(
                            new ChannelOutboundHandlerAdapter() {
                                @Override
                                public void write(
                                        final ChannelHandlerContext ctx,
                                        final Object msg,
                                        final ChannelPromise promise) {
                                    if (msg instanceof ClientboundKeepAlivePacket keepAlive) {
                                        final ServerPlayer target = playerRef[0];
                                        if (target != null && target.connection != null) {
                                            server.execute(
                                                    () ->
                                                            target.connection.handleKeepAlive(
                                                                    new ServerboundKeepAlivePacket(
                                                                            keepAlive.getId())));
                                        }
                                    }
                                    // Swallow outbound packets and pipeline configuration tasks
                                    // after Connection records packetListener
                                    // (Connection.java:194-210 in 26.3).
                                    ReferenceCountUtil.release(msg);
                                    promise.setSuccess();
                                }
                            },
                            connection);
            server.getPlayerList()
                    .placeNewPlayer(
                            connection, player, CommonListenerCookie.createInitial(profile, false));
            player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            player.setGameMode(GameType.SURVIVAL);
            // ServerConnectionListener.tick() is the only caller of Connection.tick() ->
            // ServerGamePacketListenerImpl.tick() -> ServerPlayer.doTick(), which syncs
            // equipment changes and ticks item use (ServerConnectionListener.java:168-178,
            // ServerGamePacketListenerImpl.java:301-327, ServerPlayer.java:657-660 in 26.3).
            final List<Connection> connections = server.getConnection().getConnections();
            synchronized (connections) {
                connections.add(connection);
            }
            return new GalleryBot(server, player, connection, channel);
        }

        private ServerPlayer player() {
            return this.player;
        }

        @Override
        public void close() {
            final List<Connection> connections = this.server.getConnection().getConnections();
            synchronized (connections) {
                connections.remove(this.connection);
            }
            try {
                this.player.stopUsingItem();
                this.player.stopRiding();
                this.server.getPlayerList().remove(this.player);
            } finally {
                this.channel.close();
            }
        }
    }
}
