package io.github.brainage04.magic_carpet;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.datafixers.util.Pair;
import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.CarpetMotion;
import io.github.brainage04.magic_carpet.entity.custom.CarpetTier;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.item.ModItems;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.SpectralArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Captures natural-world 1920x1080 gallery screenshots for MagicCarpet across six distinct
 * Overworld biomes without recorder HUD overlays, locator bars, chat messages, or flat test
 * platforms.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MagicCarpetNaturalGallery implements FabricClientGameTest {
    private static final String OUTPUT_DIR_PROPERTY = "magic_carpet.gallery.outputDir";
    private static final String ROSTER_FILE_PROPERTY = "magic_carpet.gallery.rosterFile";
    private static final String SHOTS_FILTER_PROPERTY = "magic_carpet.gallery.shots";
    private static final String DEFAULT_OUTPUT_DIR = "build/gallery";
    private static final String DEFAULT_ROSTER_FILE =
            Path.of(System.getProperty("user.home"), "agent-work", "gallery-roster.json")
                    .toString();
    private static final String GALLERY_SEED = System.getProperty("gallery.seed");
    private static final String FILTER_ALL = "all";

    private static final Identifier RECORDING_HUD_ID =
            Identifier.fromNamespaceAndPath(
                    "minecraftmodconventions", "gametest_recording_feedback");

    private static final int SCREENSHOT_WIDTH = 1920;
    private static final int SCREENSHOT_HEIGHT = 1080;
    private static final int GALLERY_GUI_SCALE = 3;
    private static final int GALLERY_VIEW_DISTANCE = 32;
    private static final int GALLERY_SIMULATION_DISTANCE = 8;
    private static final String DELUXE_DAVE_NAME = "Deluxe_Dave";
    private static final int NORMAL_FOV = 70;
    private static final int CLOSEUP_FOV = 60;
    private static final int CHUNK_WINDOW_RADIUS = 12;
    private static final int CHUNK_WAIT_TIMEOUT_TICKS = 1600;
    private static final int RENDER_STABLE_TICKS = 12;
    private static final int RENDER_WAIT_TIMEOUT_TICKS = 800;
    private static final int SYNC_TIMEOUT_TICKS = 140;
    private static final int SKIN_WAIT_TICKS = 240;
    private static final int SETTLE_TICKS = 6;

    private static final int TIME_DAYTIME = 6000;

    private static final int MAX_PLAYERS = 16;
    private static final int REQUIRED_BOTS = 7;
    private static final int MAX_ROSTER_BOTS = 13;
    private static final int FLOOR_BIOME_BONUS = 300;
    private static final int VISTA_BIOME_BONUS = 200;
    private static final double HALF_BLOCK = 0.5D;
    private static final float QUARTER_TURN_DEGREES = 90.0F;
    private static final float HALF_TURN_DEGREES = 180.0F;

    private static final int BIOME_SEARCH_RADIUS = 6400;
    private static final int BIOME_SAMPLE_HORIZONTAL = 32;
    private static final int BIOME_SAMPLE_VERTICAL = 64;
    private static final int BIOME_SEARCH_Y = 80;
    private static final double MIN_SCENE_SEPARATION = 300.0D;
    private static final int SCAN_RADIUS = 64;
    private static final int SCAN_STEP = 8;
    private static final int SCENIC_MIN_DISTANCE = 16;
    private static final int SCENIC_MAX_DISTANCE = 64;
    private static final int SCENIC_STEP = 8;
    private static final int SCENIC_LATERAL_HALF_SPAN = 24;
    private static final int OVERLOOK_DROP_MIN = 3;
    private static final int OVERLOOK_DROP_MAX = 24;
    private static final int SCENIC_RELIEF_WEIGHT = 3;
    private static final int SCENIC_TREE_WEIGHT = 2;
    private static final int SCENIC_WATER_WEIGHT = 4;
    private static final int SCENIC_OPEN_SKY_WEIGHT = 2;
    private static final int GROUND_CLEARANCE_RADIUS = 4;
    private static final int GROUND_CLEARANCE_HEIGHT = 4;
    private static final int SCENE_CLEANUP_RADIUS = 192;
    private static final float[] CANDIDATE_YAWS = {
        0.0F, 45.0F, 90.0F, 135.0F, 180.0F, -135.0F, -90.0F, -45.0F
    };

    private static final double TIERS_FORWARD_OFFSET = 3.5D;
    private static final double TIERS_SPACING = 2.25D;
    private static final double TIERS_HEIGHT_OFFSET = 1.15D;
    private static final double TIERS_CAMERA_HEIGHT = 0.65D;
    private static final float TIERS_PITCH = 14.0F;
    private static final int TIERS_PARTICLE_TICKS = 16;

    private static final double FLIGHT_CLEARANCE_ABOVE_GROUND = 20.0D;
    private static final float BASIC_FLIGHT_PITCH = 16.0F;
    private static final int BASIC_FLIGHT_TICKS = 22;

    private static final double MULTI_ALTITUDE_ABOVE_GROUND = 28.0D;
    private static final float MULTI_RIDER_PITCH = 5.5F;
    private static final int MULTI_FLIGHT_TICKS = 16;
    private static final double RIDER_FORMATION_SCALE = 0.58D;
    private static final double SPECTATOR_FORMATION_SCALE = 0.46D;
    private static final int MIN_RIDER_HEIGHT_PX = 20;
    private static final double MULTI_SPECTATOR_BACK = 74.0D;
    private static final double MULTI_SPECTATOR_RIGHT = 12.0D;
    private static final double MULTI_SPECTATOR_HEIGHT = 7.0D;

    private static final double COMBAT_ALTITUDE_ABOVE_GROUND = 30.0D;
    private static final float COMBAT_RIDER_PITCH = 10.0F;
    private static final int COMBAT_FLIGHT_TICKS = 20;
    private static final int COMBAT_ARROW_FLIGHT_TICKS = 4;
    private static final double COMBAT_SPECTATOR_BACK = 22.0D;
    private static final double COMBAT_SPECTATOR_RIGHT = 4.0D;
    private static final double COMBAT_SPECTATOR_HEIGHT = 8.5D;
    private static final double ARROW_LAUNCH_SPEED = 1.65D;
    private static final double EYE_HEIGHT_OFFSET = 1.55D;

    private static final int SLOT_SWORD = 0;
    private static final int SLOT_AXE_OR_ROD = 1;
    private static final int SLOT_SHOVEL_OR_BOW = 2;
    private static final int SLOT_PICK_OR_PEARL = 3;
    private static final int SLOT_REGULAR_FOOD = 4;
    private static final int SLOT_HEALING_FOOD = 5;
    private static final int SLOT_LAVA = 6;
    private static final int SLOT_BLOCKS = 7;
    private static final int SLOT_WATER = 8;
    private static final int INV_SLOT_ARROWS = 9;
    private static final int INV_SLOT_EXTRA_TOOL_A = 10;
    private static final int INV_SLOT_EXTRA_TOOL_B = 11;
    private static final int INV_SLOT_CARPET = 12;

    private static final int BASIC_BREAD_COUNT = 23;
    private static final int BASIC_GAPPLE_COUNT = 2;
    private static final int BASIC_BLOCKS_COUNT = 47;
    private static final int BASIC_ARROWS_COUNT = 38;
    private static final float BASIC_HEALTH = 20.0F;
    private static final int BASIC_FOOD = 18;
    private static final int BASIC_XP_LEVEL = 14;
    private static final float BASIC_XP_PROGRESS = 0.35F;

    private static final int MULTI_STEAK_COUNT = 19;
    private static final int MULTI_GAPPLE_COUNT = 5;
    private static final int MULTI_BLOCKS_COUNT = 54;
    private static final int MULTI_ARROWS_COUNT = 44;
    private static final float MULTI_HEALTH = 18.0F;
    private static final int MULTI_FOOD = 19;
    private static final int MULTI_XP_LEVEL = 27;
    private static final float MULTI_XP_PROGRESS = 0.72F;

    private static final int COMBAT_PEARLS_COUNT = 11;
    private static final int COMBAT_CARROTS_COUNT = 31;
    private static final int COMBAT_GAPPLE_COUNT = 7;
    private static final int COMBAT_BLOCKS_COUNT = 39;
    private static final int COMBAT_ARROWS_COUNT = 52;
    private static final float COMBAT_HEALTH = 15.0F;
    private static final int COMBAT_FOOD = 17;
    private static final int COMBAT_XP_LEVEL = 39;
    private static final float COMBAT_XP_PROGRESS = 0.18F;
    private static final int ABSORPTION_DURATION_TICKS = 2400;

    private static final int BOT_ARROW_COUNT = 48;

    private static final String SHOT_THREE_TIERS = "01-three-tiers";
    private static final String SHOT_BASIC_FLIGHT = "02-basic-flight";
    private static final String SHOT_MULTI_RIDER = "03-multiplayer-flying-rider-pov";
    private static final String SHOT_MULTI_SPECTATOR = "04-multiplayer-flying-spectator-pov";
    private static final String SHOT_COMBAT_RIDER = "05-carpet-ranged-combat-rider-pov";
    private static final String SHOT_COMBAT_SPECTATOR = "06-carpet-ranged-combat-spectator-pov";
    private static final String SHOT_BUGFIX_END_CLOSEUP = "bugfix-end-closeup";
    private static final String SHOT_BUGFIX_SEAM_CLOSEUP = "bugfix-seam-closeup";

    private static final List<String> DEFAULT_BOT_NAMES =
            List.of("Sam", "Kai", "Noor", "Maya", "Eli", "Tess", "Owen");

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
        if (GALLERY_SEED == null || GALLERY_SEED.isBlank()) {
            throw new IllegalStateException(
                    "Missing gallery.seed: run with MMC gallery.init.gradle");
        }
        final Path outputDir = Path.of(System.getProperty(OUTPUT_DIR_PROPERTY, DEFAULT_OUTPUT_DIR));
        final Path rosterPath =
                Path.of(System.getProperty(ROSTER_FILE_PROPERTY, DEFAULT_ROSTER_FILE));
        final Set<String> requestedShots =
                parseShotFilter(System.getProperty(SHOTS_FILTER_PROPERTY, FILTER_ALL));
        final String playerName = context.computeOnClient(client -> client.getUser().getName());
        final GalleryRoster roster = loadRoster(rosterPath, playerName);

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
        final GallerySites[] sitesHolder = new GallerySites[1];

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
                            configureDaylightAndRules(minecraftServer, TIME_DAYTIME);
                            final GallerySites sites = locateGallerySites(level);
                            sitesHolder[0] = sites;
                            final ScenicOverlook initial = sites.threeTiers();
                            minecraftServer.setRespawnData(
                                    LevelData.RespawnData.of(
                                            level.dimension(),
                                            BlockPos.containing(initial.standPos()),
                                            initial.yaw(),
                                            TIERS_PITCH));
                            for (RosterPlayer entry : roster.bots()) {
                                bots.add(GalleryBot.join(minecraftServer, level, entry));
                            }
                            for (GalleryBot bot : bots) {
                                parkBotAway(bot.player(), initial);
                            }
                        });
                ClientGameTestServers.connectToDedicatedServer(
                        context, server, "MagicCarpet Natural Gallery");
                connected = true;
                ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                final long actualSeed = server.computeOnServer(s -> s.overworld().getSeed());
                if (actualSeed != Long.parseLong(GALLERY_SEED)) {
                    throw new IllegalStateException("Wrong gallery world seed: " + actualSeed);
                }
                ServiceLoader.load(FabricClientGameTest.class).stream()
                        .filter(
                                provider ->
                                        provider.type()
                                                .getName()
                                                .equals(
                                                        "io.github.brainage04.gallery.GalleryTerrain"))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Missing GalleryTerrain: run with MMC gallery.init.gradle"))
                        .get()
                        .runTest(context);
                applyViewerRosterSkin(context, server, playerName, roster.viewer());
                waitForRosterSkins(context, roster);
                applySlimArmOverrideIfPresent(context, DELUXE_DAVE_NAME);
                context.runOnClient(
                        client -> {
                            client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                            client.options.broadcastOptions();
                            client.options.particles().set(ParticleStatus.ALL);
                            client.gui.hud.getChat().clearMessages(false);
                            client.gui.hud.setOverlayMessage(Component.empty(), false);
                        });

                final GallerySites sites = sitesHolder[0];
                if (shouldCapture(requestedShots, SHOT_THREE_TIERS)) {
                    captureThreeTiers(
                            context, server, playerName, bots, sites.threeTiers(), outputDir);
                }
                if (shouldCapture(requestedShots, SHOT_BASIC_FLIGHT)) {
                    captureBasicFlight(
                            context, server, playerName, bots, sites.basicFlight(), outputDir);
                }
                if (shouldCapture(requestedShots, SHOT_MULTI_RIDER)) {
                    captureMultiplayerFlyingRiderPov(
                            context, server, playerName, bots, sites.multiRider(), outputDir);
                }
                if (shouldCapture(requestedShots, SHOT_MULTI_SPECTATOR)) {
                    captureMultiplayerFlyingSpectatorPov(
                            context, server, playerName, bots, sites.multiSpectator(), outputDir);
                }
                if (shouldCapture(requestedShots, SHOT_COMBAT_RIDER)) {
                    captureRangedCombatRiderPov(
                            context, server, playerName, bots, sites.combatRider(), outputDir);
                }
                if (shouldCapture(requestedShots, SHOT_COMBAT_SPECTATOR)) {
                    captureRangedCombatSpectatorPov(
                            context, server, playerName, bots, sites.combatSpectator(), outputDir);
                }
                if (requestedShots.contains(SHOT_BUGFIX_END_CLOSEUP)) {
                    captureBugfixEndCloseup(
                            context, server, playerName, bots, sites.threeTiers(), outputDir);
                }
                if (requestedShots.contains(SHOT_BUGFIX_SEAM_CLOSEUP)) {
                    captureBugfixSeamCloseup(
                            context, server, playerName, bots, sites.basicFlight(), outputDir);
                }
            } finally {
                setHudHidden(context, false);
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

    private static Set<String> parseShotFilter(final String filter) {
        final Set<String> shots = new LinkedHashSet<>();
        if (filter == null || filter.isBlank()) {
            shots.add(FILTER_ALL);
            return shots;
        }
        for (String part : filter.split(",")) {
            final String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                shots.add(trimmed);
            }
        }
        if (shots.isEmpty()) {
            shots.add(FILTER_ALL);
        }
        return shots;
    }

    private static boolean shouldCapture(final Set<String> requestedShots, final String shot) {
        return requestedShots.contains(FILTER_ALL) || requestedShots.contains(shot);
    }

    private static GalleryRoster loadRoster(final Path rosterPath, final String defaultViewerName) {
        if (!Files.isRegularFile(rosterPath)) {
            MagicCarpet.LOGGER.info(
                    "No roster file at {}; using viewer '{}' and placeholder bot names",
                    rosterPath,
                    defaultViewerName);
            final List<RosterPlayer> fallbackBots = new ArrayList<>();
            for (String name : DEFAULT_BOT_NAMES) {
                fallbackBots.add(
                        new RosterPlayer(name, UUIDUtil.createOfflinePlayerUUID(name), null, null));
            }
            return new GalleryRoster(
                    new RosterPlayer(
                            defaultViewerName,
                            UUIDUtil.createOfflinePlayerUUID(defaultViewerName),
                            null,
                            null),
                    fallbackBots);
        }

        try {
            final JsonObject root =
                    JsonParser.parseString(Files.readString(rosterPath, StandardCharsets.UTF_8))
                            .getAsJsonObject();
            RosterPlayer viewer = null;
            final List<RosterPlayer> bots = new ArrayList<>();
            if (root.has("players") && root.get("players").isJsonArray()) {
                final String ownerName = optionalString(root, "owner", defaultViewerName);
                final JsonArray players = root.getAsJsonArray("players");
                for (JsonElement element : players) {
                    if (!element.isJsonObject()) {
                        continue;
                    }
                    final RosterPlayer parsed =
                            parseRosterPlayer(element.getAsJsonObject(), ownerName);
                    if (parsed.name().equalsIgnoreCase(defaultViewerName)
                            || (viewer == null && parsed.name().equalsIgnoreCase(ownerName))) {
                        viewer = parsed;
                    } else if (bots.size() < MAX_ROSTER_BOTS) {
                        bots.add(parsed);
                    }
                }
            } else {
                throw new IllegalStateException(
                        "Gallery roster " + rosterPath + " is missing required 'players' array");
            }
            if (viewer == null) {
                viewer =
                        new RosterPlayer(
                                defaultViewerName,
                                UUIDUtil.createOfflinePlayerUUID(defaultViewerName),
                                null,
                                null);
            }
            while (bots.size() < REQUIRED_BOTS) {
                final String name = DEFAULT_BOT_NAMES.get(bots.size());
                bots.add(
                        new RosterPlayer(name, UUIDUtil.createOfflinePlayerUUID(name), null, null));
            }
            MagicCarpet.LOGGER.info(
                    "Loaded gallery roster from {} (viewer='{}' textured={}, bots={})",
                    rosterPath,
                    viewer.name(),
                    viewer.texturesValue() != null,
                    bots.stream().map(RosterPlayer::name).toList());
            return new GalleryRoster(viewer, bots);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read gallery roster " + rosterPath, e);
        }
    }

    private static RosterPlayer parseRosterPlayer(
            final JsonObject object, final String fallbackName) {
        final String name = optionalString(object, "name", fallbackName);
        final String uuidString = optionalString(object, "uuid", null);
        final UUID uuid =
                uuidString == null ? UUIDUtil.createOfflinePlayerUUID(name) : parseUuid(uuidString);
        final String texturesValue = optionalString(object, "textures_value", null);
        final String texturesSignature = optionalString(object, "textures_signature", null);
        return new RosterPlayer(name, uuid, texturesValue, texturesSignature);
    }

    private static @Nullable String optionalString(
            final JsonObject object, final String key, final @Nullable String defaultValue) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return defaultValue;
        }
        final String value = object.get(key).getAsString();
        return value.isBlank() ? defaultValue : value;
    }

    private static UUID parseUuid(final String raw) {
        if (raw.contains("-")) {
            return UUID.fromString(raw);
        }
        final String dashed =
                raw.replaceFirst(
                        "(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)",
                        "$1-$2-$3-$4-$5");
        return UUID.fromString(dashed);
    }

    private static GameProfile buildProfile(final RosterPlayer entry, final UUID overrideId) {
        if (entry.texturesValue() == null) {
            return new GameProfile(overrideId, entry.name());
        }
        final ImmutableMultimap.Builder<String, Property> builder = ImmutableMultimap.builder();
        builder.put(
                "textures",
                new Property("textures", entry.texturesValue(), entry.texturesSignature()));
        return new GameProfile(overrideId, entry.name(), new PropertyMap(builder.build()));
    }

    private static void applyViewerRosterSkin(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final RosterPlayer viewerRoster) {
        if (viewerRoster.texturesValue() == null) {
            return;
        }
        final LocalPlayer previousPlayer = context.computeOnClient(client -> client.player);
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final GameProfile texturedProfile =
                            buildProfile(viewerRoster, viewer.getUUID());
                    final RegistryFriendlyByteBuf buf =
                            new RegistryFriendlyByteBuf(
                                    Unpooled.buffer(), minecraftServer.registryAccess());
                    try {
                        final EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions =
                                EnumSet.of(
                                        ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                                        ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
                                        ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
                                        ClientboundPlayerInfoUpdatePacket.Action.UPDATE_HAT);
                        buf.writeEnumSet(actions, ClientboundPlayerInfoUpdatePacket.Action.class);
                        buf.writeVarInt(1);
                        buf.writeUUID(viewer.getUUID());
                        ByteBufCodecs.PLAYER_NAME.encode(buf, texturedProfile.name());
                        ByteBufCodecs.GAME_PROFILE_PROPERTIES.encode(
                                buf, texturedProfile.properties());
                        GameType.STREAM_CODEC.encode(buf, viewer.gameMode());
                        buf.writeBoolean(true);
                        buf.writeBoolean(true);
                        final ClientboundPlayerInfoUpdatePacket addPacket =
                                ClientboundPlayerInfoUpdatePacket.STREAM_CODEC.decode(buf);
                        viewer.connection.send(
                                new ClientboundPlayerInfoRemovePacket(List.of(viewer.getUUID())));
                        viewer.connection.send(addPacket);
                        // AbstractClientPlayer caches playerInfo once
                        // (AbstractClientPlayer.java:20, 35-41 in 26.3). A same-dimension respawn
                        // plus LEVEL_CHUNKS_LOAD_START creates a fresh LocalPlayer bound to the
                        // new PlayerInfo and completes LevelLoadTracker
                        // (ClientPacketListener.java:1289-1330, 1602-1603 in 26.3).
                        viewer.connection.send(
                                new ClientboundRespawnPacket(
                                        viewer.createCommonSpawnInfo(viewer.level()),
                                        ClientboundRespawnPacket.KEEP_ALL_DATA));
                        viewer.connection.send(
                                new ClientboundGameEventPacket(
                                        ClientboundGameEventPacket.LEVEL_CHUNKS_LOAD_START, 0.0F));
                        teleportPlayer(
                                viewer, viewer.position(), viewer.getYRot(), viewer.getXRot());
                    } finally {
                        buf.release();
                    }
                });
        context.waitFor(
                client ->
                        client.player != null
                                && client.player != previousPlayer
                                && client.gui.screen() == null
                                && client.getConnection() != null
                                && client.getConnection().hasClientLoaded(),
                SYNC_TIMEOUT_TICKS);
    }

    private static void waitForRosterSkins(
            final ClientGameTestContext context, final GalleryRoster roster) {
        final boolean anyTextures =
                roster.viewer().texturesValue() != null
                        || roster.bots().stream().anyMatch(entry -> entry.texturesValue() != null);
        if (!anyTextures) {
            return;
        }
        context.waitFor(
                client -> {
                    if (client.getConnection() == null || client.player == null) {
                        return false;
                    }
                    for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                        info.getSkin();
                        final CompletableFuture<?> future =
                                client.getSkinManager().get(info.getProfile());
                        if (!future.isDone()) {
                            return false;
                        }
                    }
                    return true;
                },
                SKIN_WAIT_TICKS);
        context.runOnClient(
                client -> {
                    if (client.getConnection() == null || client.player == null) {
                        return;
                    }
                    for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                        MagicCarpet.LOGGER.info(
                                "Loaded skin for '{}' -> {} (secure={})",
                                info.getProfile().name(),
                                info.getSkin().body().texturePath(),
                                info.getSkin().secure());
                    }
                    if (roster.viewer().texturesValue() != null) {
                        final PlayerInfo viewerInfo =
                                client.getConnection().getPlayerInfo(client.player.getUUID());
                        require(viewerInfo != null, "Expected PlayerInfo for local viewer");
                        require(
                                client.player
                                        .getSkin()
                                        .body()
                                        .texturePath()
                                        .equals(viewerInfo.getSkin().body().texturePath()),
                                "LocalPlayer cached stale skin "
                                        + client.player.getSkin().body().texturePath()
                                        + " instead of "
                                        + viewerInfo.getSkin().body().texturePath());
                        require(
                                client.player.getSkin().secure(),
                                "Expected signed Mojang skin on local viewer");
                    }
                });
    }

    /**
     * Overrides the client skin model to 3px slim arms for {@code targetName} when present in the
     * online roster (PlayerInfo.java:17, 83-89; AbstractClientPlayer.java:59-62;
     * EntityRenderDispatcher.java:98-106).
     */
    private static void applySlimArmOverrideIfPresent(
            final ClientGameTestContext context, final String targetName) {
        context.runOnClient(
                client -> {
                    if (client.getConnection() == null) {
                        return;
                    }
                    for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                        if (!targetName.equalsIgnoreCase(info.getProfile().name())) {
                            continue;
                        }
                        // Force lazy skinLookup initialization before wrapping
                        // (PlayerInfo.java:83-88).
                        info.getSkin();
                        try {
                            final Field lookupField =
                                    PlayerInfo.class.getDeclaredField("skinLookup");
                            lookupField.setAccessible(true);
                            @SuppressWarnings("unchecked")
                            final Supplier<PlayerSkin> original =
                                    (Supplier<PlayerSkin>) lookupField.get(info);
                            final Supplier<PlayerSkin> slimSupplier =
                                    () -> {
                                        final PlayerSkin base = original.get();
                                        return new PlayerSkin(
                                                base.body(),
                                                base.cape(),
                                                base.elytra(),
                                                PlayerModelType.SLIM,
                                                base.secure());
                                    };
                            lookupField.set(info, slimSupplier);
                        } catch (ReflectiveOperationException e) {
                            throw new IllegalStateException(
                                    "Failed to apply SLIM arm model override for " + targetName, e);
                        }
                        require(
                                info.getSkin().model() == PlayerModelType.SLIM,
                                "Expected SLIM model for " + targetName);
                    }
                });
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
        uiState.setDifficulty(Difficulty.EASY);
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
        properties.setProperty("difficulty", "easy");
        properties.setProperty("spawn-monsters", "false");
        properties.setProperty("pvp", "true");
        properties.setProperty("max-players", Integer.toString(MAX_PLAYERS));
        properties.setProperty("max-tick-time", "-1");
        return properties;
    }

    private static void configureDaylightAndRules(
            final MinecraftServer server, final int timeOfDay) {
        setTimeOfDay(server, timeOfDay);
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
        server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        server.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
        server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        server.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
        server.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, server);
        // Disable natural regeneration (GameRules.java:62 in 26.3) so varied survival health and
        // food levels remain intact across shots.
        server.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
        // Disable the waypoint locator bar via the vanilla game rule (GameRules.java:49 in 26.3)
        // so spectator shots stay clean and survival shots display the XP bar.
        server.getGameRules().set(GameRules.LOCATOR_BAR, false, server);
    }

    private static void setTimeOfDay(final MinecraftServer server, final int timeOfDay) {
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(),
                        "time set " + timeOfDay);
    }

    private static GallerySites locateGallerySites(final ServerLevel level) {
        final BlockPos spawn = level.getRespawnData().pos();
        final List<Vec3> used = new ArrayList<>();

        final ScenicOverlook threeTiers =
                locateBiomeOverlook(
                        level,
                        spawn,
                        used,
                        SHOT_THREE_TIERS,
                        List.of(Biomes.CHERRY_GROVE, Biomes.MEADOW, Biomes.FLOWER_FOREST));
        final ScenicOverlook basicFlight =
                locateBiomeOverlook(
                        level,
                        spawn,
                        used,
                        SHOT_BASIC_FLIGHT,
                        List.of(
                                Biomes.BADLANDS,
                                Biomes.ERODED_BADLANDS,
                                Biomes.WOODED_BADLANDS,
                                Biomes.SAVANNA_PLATEAU,
                                Biomes.SAVANNA));
        final ScenicOverlook multiRider =
                locateBiomeOverlook(
                        level,
                        spawn,
                        used,
                        SHOT_MULTI_RIDER,
                        List.of(
                                Biomes.SNOWY_SLOPES,
                                Biomes.FROZEN_PEAKS,
                                Biomes.JAGGED_PEAKS,
                                Biomes.SNOWY_TAIGA));
        final ScenicOverlook multiSpectator =
                locateBiomeOverlook(
                        level,
                        spawn,
                        used,
                        SHOT_MULTI_SPECTATOR,
                        List.of(Biomes.JUNGLE, Biomes.BAMBOO_JUNGLE, Biomes.SPARSE_JUNGLE));
        final ScenicOverlook combatRider =
                locateBiomeOverlook(
                        level,
                        spawn,
                        used,
                        SHOT_COMBAT_RIDER,
                        List.of(Biomes.DESERT, Biomes.WINDSWEPT_SAVANNA, Biomes.STONY_PEAKS));
        final ScenicOverlook combatSpectator =
                locateBiomeOverlook(
                        level,
                        spawn,
                        used,
                        SHOT_COMBAT_SPECTATOR,
                        List.of(
                                Biomes.OLD_GROWTH_PINE_TAIGA,
                                Biomes.OLD_GROWTH_SPRUCE_TAIGA,
                                Biomes.TAIGA,
                                Biomes.STONY_SHORE));

        return new GallerySites(
                threeTiers, basicFlight, multiRider, multiSpectator, combatRider, combatSpectator);
    }

    private static ScenicOverlook locateBiomeOverlook(
            final ServerLevel level,
            final BlockPos spawn,
            final List<Vec3> usedSites,
            final String label,
            final List<ResourceKey<Biome>> preferredBiomes) {
        final BlockPos searchOrigin = new BlockPos(spawn.getX(), BIOME_SEARCH_Y, spawn.getZ());
        for (ResourceKey<Biome> biomeKey : preferredBiomes) {
            final Pair<BlockPos, Holder<Biome>> located =
                    level.findClosestBiome3d(
                            holder -> holder.is(biomeKey),
                            searchOrigin,
                            BIOME_SEARCH_RADIUS,
                            BIOME_SAMPLE_HORIZONTAL,
                            BIOME_SAMPLE_VERTICAL);
            if (located == null) {
                continue;
            }
            final BlockPos center = located.getFirst();
            final Vec3 candidate = new Vec3(center.getX(), center.getY(), center.getZ());
            if (isTooCloseToUsed(candidate, usedSites)) {
                continue;
            }
            final ScenicOverlook overlook = findScenicOverlookNear(level, center, biomeKey);
            if (overlook != null) {
                usedSites.add(overlook.standPos());
                MagicCarpet.LOGGER.info(
                        "Shot '{}' biome {} at {} yaw {} (score {})",
                        label,
                        biomeKey.identifier(),
                        overlook.standPos(),
                        overlook.yaw(),
                        overlook.score());
                return overlook;
            }
        }
        throw new AssertionError(
                "Failed to find a distinct scenic biome overlook for "
                        + label
                        + " among "
                        + preferredBiomes);
    }

    private static boolean isTooCloseToUsed(final Vec3 candidate, final List<Vec3> usedSites) {
        for (Vec3 existing : usedSites) {
            final double dx = candidate.x - existing.x;
            final double dz = candidate.z - existing.z;
            if (Math.hypot(dx, dz) < MIN_SCENE_SEPARATION) {
                return true;
            }
        }
        return false;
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
        final Vec3 cameraPos = overlook.standPos().add(0.0D, TIERS_CAMERA_HEIGHT, 0.0D);
        final Vec3 center =
                overlook.standPos()
                        .add(forward.scale(TIERS_FORWARD_OFFSET))
                        .add(0.0D, TIERS_HEIGHT_OFFSET, 0.0D);
        final float faceViewerYaw = wrapDegrees(overlook.yaw() + HALF_TURN_DEGREES);
        final float cameraPitch =
                pitchTowards(cameraPos.add(0.0D, EYE_HEIGHT_OFFSET, 0.0D), center);

        server.runOnServer(
                minecraftServer -> {
                    setTimeOfDay(minecraftServer, TIME_DAYTIME);
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.stopRiding();
                    viewer.setGameMode(GameType.SPECTATOR);
                    teleportPlayer(viewer, cameraPos, overlook.yaw(), cameraPitch);

                    final double[] offsets = {-TIERS_SPACING, 0.0D, TIERS_SPACING};
                    final List<EntityType<MagicCarpetEntity>> types = allTiers();
                    for (int i = 0; i < types.size(); i++) {
                        final Vec3 pos = center.add(right.scale(offsets[i]));
                        spawnCarpet(level, types.get(i), pos, faceViewerYaw);
                    }
                });

        waitForPlayerAt(context, cameraPos);
        setHudHidden(context, true);
        try {
            context.runOnClient(
                    client -> {
                        client.options.setCameraType(CameraType.FIRST_PERSON);
                        client.options.fov().set(NORMAL_FOV);
                        client.player.setYRot(overlook.yaw());
                        client.player.setXRot(cameraPitch);
                    });
            waitForSceneReady(context);
            context.waitTicks(TIERS_PARTICLE_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_THREE_TIERS);
        } finally {
            setHudHidden(context, false);
        }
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
                    setTimeOfDay(minecraftServer, TIME_DAYTIME);
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.setGameMode(GameType.SURVIVAL);
                    viewer.stopRiding();
                    equipViewerBasicFlight(viewer);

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
        setHudHidden(context, false);
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.getInventory().setSelectedSlot(SLOT_SWORD);
                    client.player.setYRot(overlook.yaw());
                    client.player.setXRot(BASIC_FLIGHT_PITCH);
                });
        waitForSceneReady(context);

        context.getInput().holdKey(options -> options.keyUp);
        try {
            waitForServerForward(context, server, playerName);
            context.waitTicks(BASIC_FLIGHT_TICKS);
            syncViewerHudState(
                    context,
                    server,
                    playerName,
                    BASIC_HEALTH,
                    BASIC_FOOD,
                    false,
                    BASIC_XP_LEVEL,
                    BASIC_XP_PROGRESS);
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
                                botAt(bots, 1),
                                ModEntities.legendary(),
                                heroAnchor
                                        .add(forward.scale(90.0D * RIDER_FORMATION_SCALE))
                                        .add(right.scale(-15.0D * RIDER_FORMATION_SCALE))
                                        .add(0.0D, 6.5D, 0.0D),
                                wrapDegrees(overlook.yaw() + 4.0F),
                                -2.5F,
                                INPUT_FORWARD_CLIMB,
                                EnumArmorKit.FULL_DIAMOND,
                                EnumWeaponKit.DIAMOND_SWORD_SHIELD),
                        new RiderPlan(
                                botAt(bots, 2),
                                ModEntities.legendary(),
                                heroAnchor
                                        .add(forward.scale(100.0D * RIDER_FORMATION_SCALE))
                                        .add(right.scale(14.0D * RIDER_FORMATION_SCALE))
                                        .add(0.0D, 8.5D, 0.0D),
                                wrapDegrees(overlook.yaw() - 5.0F),
                                -2.0F,
                                INPUT_FORWARD,
                                EnumArmorKit.MOSTLY_DIAMOND,
                                EnumWeaponKit.DIAMOND_SWORD_OPEN),
                        new RiderPlan(
                                botAt(bots, 3),
                                ModEntities.advanced(),
                                heroAnchor
                                        .add(forward.scale(44.0D * RIDER_FORMATION_SCALE))
                                        .add(right.scale(-17.0D * RIDER_FORMATION_SCALE))
                                        .add(0.0D, 2.2D, 0.0D),
                                wrapDegrees(overlook.yaw() + 5.0F),
                                0.0F,
                                INPUT_FORWARD_RIGHT,
                                EnumArmorKit.HALF_IRON_HALF_DIAMOND,
                                EnumWeaponKit.IRON_SWORD_SHIELD),
                        new RiderPlan(
                                botAt(bots, 4),
                                ModEntities.advanced(),
                                heroAnchor
                                        .add(forward.scale(54.0D * RIDER_FORMATION_SCALE))
                                        .add(right.scale(18.5D * RIDER_FORMATION_SCALE))
                                        .add(0.0D, 1.0D, 0.0D),
                                wrapDegrees(overlook.yaw() - 6.0F),
                                0.5F,
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.IRON_PLUS_DIAMOND_CHEST,
                                EnumWeaponKit.BOW_IDLE_OPEN),
                        new RiderPlan(
                                botAt(bots, 5),
                                ModEntities.basic(),
                                heroAnchor
                                        .add(forward.scale(12.0D * RIDER_FORMATION_SCALE))
                                        .add(right.scale(9.5D * RIDER_FORMATION_SCALE))
                                        .add(0.0D, -1.8D, 0.0D),
                                wrapDegrees(overlook.yaw() - 3.0F),
                                2.0F,
                                INPUT_FORWARD,
                                EnumArmorKit.FULL_IRON,
                                EnumWeaponKit.IRON_SWORD_OPEN));

        final Vec3[] viewerStartHolder = new Vec3[1];
        server.runOnServer(
                minecraftServer -> {
                    setTimeOfDay(minecraftServer, TIME_DAYTIME);
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.setGameMode(GameType.SURVIVAL);
                    viewer.stopRiding();
                    equipViewerMultiFlight(viewer);

                    final CarpetTier viewerTier = tierOf(level, ModEntities.basic());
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
                            spawnCarpet(level, ModEntities.basic(), viewerStart, overlook.yaw());
                    teleportPlayer(viewer, viewerStart, overlook.yaw(), MULTI_RIDER_PITCH);
                    require(
                            viewer.startRiding(viewerCarpet),
                            "Viewer must mount Basic Magic Carpet");

                    stageBotsAtStart(level, plans, MULTI_FLIGHT_TICKS);
                });

        waitForMounted(context, viewerStartHolder[0]);
        setHudHidden(context, false);
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.getInventory().setSelectedSlot(SLOT_SWORD);
                    client.player.setYRot(overlook.yaw());
                    client.player.setXRot(MULTI_RIDER_PITCH);
                });
        waitForSceneReady(context);

        context.getInput().holdKey(options -> options.keyUp);
        try {
            waitForServerForward(context, server, playerName);
            activateBotInputs(server, plans);
            context.waitTicks(MULTI_FLIGHT_TICKS);
            syncViewerHudState(
                    context,
                    server,
                    playerName,
                    MULTI_HEALTH,
                    MULTI_FOOD,
                    false,
                    MULTI_XP_LEVEL,
                    MULTI_XP_PROGRESS);
            clearHudNoise(context);
            checkRiders(context, SHOT_MULTI_RIDER, plans.size());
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
        final Vec3 formationCenter =
                overlook.standPos()
                        .add(forward.scale(26.0D))
                        .add(0.0D, MULTI_ALTITUDE_ABOVE_GROUND + 12.0D, 0.0D);

        final float squadYaw = wrapDegrees(overlook.yaw() - 12.0F);
        final Vec3 squadForward = horizontalForward(squadYaw);
        final Vec3 squadRight = horizontalRight(squadYaw);

        final Vec3 spectatorPos =
                formationCenter
                        .add(squadForward.scale(-MULTI_SPECTATOR_BACK * SPECTATOR_FORMATION_SCALE))
                        .add(squadRight.scale(MULTI_SPECTATOR_RIGHT * SPECTATOR_FORMATION_SCALE))
                        .add(0.0D, MULTI_SPECTATOR_HEIGHT, 0.0D);
        final Vec3 lookTarget = formationCenter;
        final float spectatorYaw = yawTowards(spectatorPos, lookTarget);
        final float spectatorPitch = pitchTowards(spectatorPos, lookTarget);

        final List<RiderPlan> plans =
                List.of(
                        new RiderPlan(
                                botAt(bots, 6),
                                ModEntities.legendary(),
                                formationCenter
                                        .add(squadForward.scale(48.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(squadRight.scale(-12.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(0.0D, 6.8D, 0.0D),
                                wrapDegrees(squadYaw - 4.0F),
                                -3.0F,
                                INPUT_FORWARD_CLIMB,
                                EnumArmorKit.FULL_DIAMOND,
                                EnumWeaponKit.DIAMOND_SWORD_SHIELD),
                        new RiderPlan(
                                botAt(bots, 7),
                                ModEntities.legendary(),
                                formationCenter
                                        .add(squadForward.scale(56.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(squadRight.scale(12.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(0.0D, 5.5D, 0.0D),
                                wrapDegrees(squadYaw - 5.0F),
                                -2.0F,
                                INPUT_FORWARD,
                                EnumArmorKit.MOSTLY_DIAMOND,
                                EnumWeaponKit.DIAMOND_SWORD_OPEN),
                        new RiderPlan(
                                botAt(bots, 8),
                                ModEntities.advanced(),
                                formationCenter
                                        .add(squadForward.scale(2.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(squadRight.scale(-14.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(0.0D, 1.2D, 0.0D),
                                squadYaw,
                                0.0F,
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.HALF_IRON_HALF_DIAMOND,
                                EnumWeaponKit.IRON_SWORD_SHIELD),
                        new RiderPlan(
                                botAt(bots, 9),
                                ModEntities.advanced(),
                                formationCenter
                                        .add(squadForward.scale(12.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(squadRight.scale(12.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(0.0D, 0.4D, 0.0D),
                                wrapDegrees(squadYaw + 3.0F),
                                0.0F,
                                INPUT_FORWARD,
                                EnumArmorKit.IRON_PLUS_DIAMOND_CHEST,
                                EnumWeaponKit.BOW_IDLE_OPEN),
                        new RiderPlan(
                                botAt(bots, 10),
                                ModEntities.basic(),
                                formationCenter
                                        .add(squadForward.scale(-46.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(squadRight.scale(-5.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(0.0D, -1.5D, 0.0D),
                                wrapDegrees(squadYaw + 4.0F),
                                2.0F,
                                INPUT_FORWARD_RIGHT,
                                EnumArmorKit.FULL_IRON,
                                EnumWeaponKit.IRON_SWORD_SHIELD),
                        new RiderPlan(
                                botAt(bots, 11),
                                ModEntities.basic(),
                                formationCenter
                                        .add(squadForward.scale(-38.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(squadRight.scale(10.0D * SPECTATOR_FORMATION_SCALE))
                                        .add(0.0D, -0.5D, 0.0D),
                                wrapDegrees(squadYaw + 2.0F),
                                2.5F,
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.FULL_IRON,
                                EnumWeaponKit.IRON_SWORD_OPEN));

        server.runOnServer(
                minecraftServer -> {
                    setTimeOfDay(minecraftServer, TIME_DAYTIME);
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.stopRiding();
                    viewer.setGameMode(GameType.SPECTATOR);
                    teleportPlayer(viewer, spectatorPos, spectatorYaw, spectatorPitch);
                    stageBotsAtStart(level, plans, MULTI_FLIGHT_TICKS);
                });

        waitForPlayerAt(context, spectatorPos);
        setHudHidden(context, false);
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
            checkRiders(context, SHOT_MULTI_SPECTATOR, plans.size());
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

        final Vec3 rivalHero =
                viewerHero.add(forward.scale(14.0D)).add(right.scale(-1.2D)).add(0.0D, 0.8D, 0.0D);
        final Vec3 leftDuelA =
                viewerHero.add(forward.scale(22.0D)).add(right.scale(-20.0D)).add(0.0D, 2.2D, 0.0D);
        final Vec3 leftDuelB =
                viewerHero
                        .add(forward.scale(26.5D))
                        .add(right.scale(-10.5D))
                        .add(0.0D, -0.8D, 0.0D);
        final Vec3 rightDuelA =
                viewerHero.add(forward.scale(23.0D)).add(right.scale(14.5D)).add(0.0D, 3.0D, 0.0D);
        final Vec3 rightDuelB =
                viewerHero.add(forward.scale(27.5D)).add(right.scale(24.0D)).add(0.0D, 0.4D, 0.0D);

        final float viewerYaw = yawTowards(viewerHero, rivalHero);
        final float viewerPitch = COMBAT_RIDER_PITCH;

        final List<RiderPlan> plans =
                List.of(
                        new RiderPlan(
                                botAt(bots, 0),
                                ModEntities.legendary(),
                                rivalHero,
                                yawTowards(rivalHero, viewerHero),
                                pitchTowards(rivalHero, viewerHero),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.FULL_DIAMOND,
                                EnumWeaponKit.BOW_DRAWING_SHIELD),
                        new RiderPlan(
                                botAt(bots, 1),
                                ModEntities.advanced(),
                                leftDuelA,
                                yawTowards(leftDuelA, leftDuelB),
                                pitchTowards(leftDuelA, leftDuelB),
                                INPUT_STRAFE_LEFT,
                                EnumArmorKit.HALF_IRON_HALF_DIAMOND,
                                EnumWeaponKit.BOW_DRAWING_OPEN),
                        new RiderPlan(
                                botAt(bots, 2),
                                ModEntities.basic(),
                                leftDuelB,
                                yawTowards(leftDuelB, leftDuelA),
                                pitchTowards(leftDuelB, leftDuelA),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.FULL_IRON,
                                EnumWeaponKit.CHARGED_CROSSBOW_SHIELD),
                        new RiderPlan(
                                botAt(bots, 3),
                                ModEntities.legendary(),
                                rightDuelA,
                                yawTowards(rightDuelA, rightDuelB),
                                pitchTowards(rightDuelA, rightDuelB),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.MOSTLY_DIAMOND,
                                EnumWeaponKit.BOW_DRAWING_OPEN),
                        new RiderPlan(
                                botAt(bots, 4),
                                ModEntities.advanced(),
                                rightDuelB,
                                yawTowards(rightDuelB, rightDuelA),
                                pitchTowards(rightDuelB, rightDuelA),
                                INPUT_STRAFE_LEFT,
                                EnumArmorKit.IRON_PLUS_DIAMOND_CHEST,
                                EnumWeaponKit.CHARGED_CROSSBOW_SHIELD));

        final Vec3[] viewerStartHolder = new Vec3[1];
        server.runOnServer(
                minecraftServer -> {
                    setTimeOfDay(minecraftServer, TIME_DAYTIME);
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.setGameMode(GameType.SURVIVAL);
                    viewer.stopRiding();
                    equipViewerCombat(viewer);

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
        setHudHidden(context, false);
        context.runOnClient(
                client -> {
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    client.options.fov().set(NORMAL_FOV);
                    client.player.getInventory().setSelectedSlot(SLOT_SHOVEL_OR_BOW);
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
                        final ServerPlayer rival = plans.get(0).bot().player();
                        final ServerPlayer b1 = plans.get(1).bot().player();
                        final ServerPlayer b2 = plans.get(2).bot().player();
                        final ServerPlayer b3 = plans.get(3).bot().player();
                        final ServerPlayer b4 = plans.get(4).bot().player();

                        // Foreground 1v1 exchange: viewer <-> rival.
                        launchArrow(
                                level,
                                viewer,
                                viewer.position()
                                        .add(forward.scale(2.8D))
                                        .add(0.0D, EYE_HEIGHT_OFFSET - 0.2D, 0.0D),
                                rival.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.3D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                rival,
                                rival.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                viewer.position()
                                        .add(forward.scale(3.6D))
                                        .add(right.scale(-1.2D))
                                        .add(0.0D, EYE_HEIGHT_OFFSET + 0.4D, 0.0D),
                                EnumArrowStyle.SPECTRAL);

                        // Left 1v1 exchange: b1 <-> b2.
                        launchArrow(
                                level,
                                b1,
                                b1.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b2.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.6D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b2,
                                b2.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b1.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.5D, 0.0D),
                                EnumArrowStyle.SPECTRAL);

                        // Right 1v1 exchange: b3 <-> b4.
                        launchArrow(
                                level,
                                b3,
                                b3.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b4.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.6D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b4,
                                b4.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b3.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.5D, 0.0D),
                                EnumArrowStyle.SPECTRAL);
                    });
            context.waitTicks(COMBAT_ARROW_FLIGHT_TICKS);
            syncViewerHudState(
                    context,
                    server,
                    playerName,
                    COMBAT_HEALTH,
                    COMBAT_FOOD,
                    true,
                    COMBAT_XP_LEVEL,
                    COMBAT_XP_PROGRESS);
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
                        .add(forward.scale(28.0D))
                        .add(0.0D, COMBAT_ALTITUDE_ABOVE_GROUND, 0.0D);

        final Vec3 spectatorPos =
                arenaCenter
                        .add(forward.scale(-COMBAT_SPECTATOR_BACK))
                        .add(right.scale(COMBAT_SPECTATOR_RIGHT))
                        .add(0.0D, COMBAT_SPECTATOR_HEIGHT, 0.0D);
        final Vec3 lookTarget = arenaCenter.add(0.0D, 1.0D, 0.0D);
        final float spectatorYaw = yawTowards(spectatorPos, lookTarget);
        final float spectatorPitch = pitchTowards(spectatorPos, lookTarget);

        // Duel A (left 1v1): b0 vs b1.
        final Vec3 duelA1 =
                arenaCenter
                        .add(right.scale(-16.0D))
                        .add(forward.scale(-4.0D))
                        .add(0.0D, 1.6D, 0.0D);
        final Vec3 duelA2 =
                arenaCenter.add(right.scale(-7.5D)).add(forward.scale(2.5D)).add(0.0D, -0.6D, 0.0D);

        // Duel B (right 1v1): b2 vs b3.
        final Vec3 duelB1 =
                arenaCenter.add(right.scale(8.5D)).add(forward.scale(-3.5D)).add(0.0D, -1.2D, 0.0D);
        final Vec3 duelB2 =
                arenaCenter.add(right.scale(17.5D)).add(forward.scale(2.0D)).add(0.0D, 1.0D, 0.0D);

        // Duel C (upper-center 1v2): b4 (Legendary) vs b5 & b6 (Advanced + Basic).
        final Vec3 duelCSolo =
                arenaCenter.add(right.scale(1.0D)).add(forward.scale(12.5D)).add(0.0D, 6.2D, 0.0D);
        final Vec3 duelCFlankLeft =
                arenaCenter.add(right.scale(-5.5D)).add(forward.scale(8.5D)).add(0.0D, 3.8D, 0.0D);
        final Vec3 duelCFlankRight =
                arenaCenter.add(right.scale(7.0D)).add(forward.scale(9.0D)).add(0.0D, 4.2D, 0.0D);

        final List<RiderPlan> plans =
                List.of(
                        new RiderPlan(
                                botAt(bots, 6),
                                ModEntities.legendary(),
                                duelA1,
                                yawTowards(duelA1, duelA2),
                                pitchTowards(duelA1, duelA2),
                                INPUT_STRAFE_LEFT,
                                EnumArmorKit.FULL_DIAMOND,
                                EnumWeaponKit.BOW_DRAWING_SHIELD),
                        new RiderPlan(
                                botAt(bots, 7),
                                ModEntities.advanced(),
                                duelA2,
                                yawTowards(duelA2, duelA1),
                                pitchTowards(duelA2, duelA1),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.HALF_IRON_HALF_DIAMOND,
                                EnumWeaponKit.CHARGED_CROSSBOW_OPEN),
                        new RiderPlan(
                                botAt(bots, 8),
                                ModEntities.advanced(),
                                duelB1,
                                yawTowards(duelB1, duelB2),
                                pitchTowards(duelB1, duelB2),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.IRON_PLUS_DIAMOND_CHEST,
                                EnumWeaponKit.BOW_DRAWING_OPEN),
                        new RiderPlan(
                                botAt(bots, 9),
                                ModEntities.basic(),
                                duelB2,
                                yawTowards(duelB2, duelB1),
                                pitchTowards(duelB2, duelB1),
                                INPUT_STRAFE_LEFT,
                                EnumArmorKit.FULL_IRON,
                                EnumWeaponKit.CHARGED_CROSSBOW_SHIELD),
                        new RiderPlan(
                                botAt(bots, 10),
                                ModEntities.legendary(),
                                duelCSolo,
                                yawTowards(duelCSolo, duelCFlankLeft),
                                pitchTowards(duelCSolo, duelCFlankLeft),
                                INPUT_STRAFE_RIGHT,
                                EnumArmorKit.FULL_DIAMOND,
                                EnumWeaponKit.BOW_DRAWING_OPEN),
                        new RiderPlan(
                                botAt(bots, 11),
                                ModEntities.advanced(),
                                duelCFlankLeft,
                                yawTowards(duelCFlankLeft, duelCSolo),
                                pitchTowards(duelCFlankLeft, duelCSolo),
                                INPUT_STRAFE_LEFT,
                                EnumArmorKit.MOSTLY_DIAMOND,
                                EnumWeaponKit.BOW_DRAWING_SHIELD),
                        new RiderPlan(
                                botAt(bots, 12),
                                ModEntities.basic(),
                                duelCFlankRight,
                                yawTowards(duelCFlankRight, duelCSolo),
                                pitchTowards(duelCFlankRight, duelCSolo),
                                INPUT_FORWARD_LEFT,
                                EnumArmorKit.FULL_IRON,
                                EnumWeaponKit.CHARGED_CROSSBOW_OPEN));

        server.runOnServer(
                minecraftServer -> {
                    setTimeOfDay(minecraftServer, TIME_DAYTIME);
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.stopRiding();
                    viewer.setGameMode(GameType.SPECTATOR);
                    teleportPlayer(viewer, spectatorPos, spectatorYaw, spectatorPitch);
                    stageBotsAtStart(level, plans, COMBAT_FLIGHT_TICKS);
                });

        waitForPlayerAt(context, spectatorPos);
        setHudHidden(context, false);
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
                        final ServerPlayer b0 = plans.get(0).bot().player();
                        final ServerPlayer b1 = plans.get(1).bot().player();
                        final ServerPlayer b2 = plans.get(2).bot().player();
                        final ServerPlayer b3 = plans.get(3).bot().player();
                        final ServerPlayer b4 = plans.get(4).bot().player();
                        final ServerPlayer b5 = plans.get(5).bot().player();
                        final ServerPlayer b6 = plans.get(6).bot().player();

                        // Duel A (1v1): b0 <-> b1.
                        launchArrow(
                                level,
                                b0,
                                b0.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b1.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.6D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b1,
                                b1.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b0.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.7D, 0.0D),
                                EnumArrowStyle.SPECTRAL);

                        // Duel B (1v1): b2 <-> b3.
                        launchArrow(
                                level,
                                b2,
                                b2.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b3.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.6D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b3,
                                b3.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b2.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.7D, 0.0D),
                                EnumArrowStyle.SPECTRAL);

                        // Duel C (1v2): b4 <-> (b5, b6).
                        launchArrow(
                                level,
                                b4,
                                b4.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b5.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.5D, 0.0D),
                                EnumArrowStyle.CRIT);
                        launchArrow(
                                level,
                                b5,
                                b5.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b4.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.7D, 0.0D),
                                EnumArrowStyle.SPECTRAL);
                        launchArrow(
                                level,
                                b6,
                                b6.position().add(0.0D, EYE_HEIGHT_OFFSET, 0.0D),
                                b4.position().add(0.0D, EYE_HEIGHT_OFFSET + 0.4D, 0.0D),
                                EnumArrowStyle.CRIT);
                    });
            context.waitTicks(COMBAT_ARROW_FLIGHT_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_COMBAT_SPECTATOR);
        } finally {
            stopBotInputs(server, plans);
        }
    }

    /** Diagnostic close-up of the End-tier carpet corner curl and underside edge (Bug 1 proof). */
    private static void captureBugfixEndCloseup(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook,
            final Path outputDir) {
        final Vec3 forward = horizontalForward(overlook.yaw());
        final Vec3 right = horizontalRight(overlook.yaw());
        final Vec3 carpetPos = overlook.standPos().add(forward.scale(4.0D)).add(0.0D, 1.4D, 0.0D);
        final float carpetYaw = wrapDegrees(overlook.yaw() + HALF_TURN_DEGREES);
        // Frame the front-right curl corner and underside edge up close.
        final Vec3 cameraPos =
                carpetPos
                        .add(forward.scale(-1.55D))
                        .add(right.scale(1.15D))
                        .add(0.0D, -1.05D, 0.0D);
        final Vec3 target = carpetPos.add(forward.scale(-0.65D)).add(right.scale(0.45D));
        final float camYaw = yawTowards(cameraPos, target);
        final float camPitch = pitchTowards(cameraPos.add(0.0D, EYE_HEIGHT_OFFSET, 0.0D), target);

        server.runOnServer(
                minecraftServer -> {
                    setTimeOfDay(minecraftServer, TIME_DAYTIME);
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.stopRiding();
                    viewer.setGameMode(GameType.SPECTATOR);
                    teleportPlayer(viewer, cameraPos, camYaw, camPitch);
                    spawnCarpet(level, ModEntities.legendary(), carpetPos, carpetYaw);
                });

        waitForPlayerAt(context, cameraPos);
        setHudHidden(context, true);
        try {
            context.runOnClient(
                    client -> {
                        client.options.setCameraType(CameraType.FIRST_PERSON);
                        client.options.fov().set(CLOSEUP_FOV);
                        client.player.setYRot(camYaw);
                        client.player.setXRot(camPitch);
                    });
            waitForSceneReady(context);
            context.waitTicks(TIERS_PARTICLE_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_BUGFIX_END_CLOSEUP);
        } finally {
            setHudHidden(context, false);
            context.runOnClient(client -> client.options.fov().set(NORMAL_FOV));
        }
    }

    /** Diagnostic close-up of a rippling crimson Basic carpet's central medallion (Bug 2 proof). */
    private static void captureBugfixSeamCloseup(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final ScenicOverlook overlook,
            final Path outputDir) {
        final Vec3 forward = horizontalForward(overlook.yaw());
        final Vec3 right = horizontalRight(overlook.yaw());
        final Vec3 carpetPos = overlook.standPos().add(forward.scale(4.0D)).add(0.0D, 1.4D, 0.0D);
        final float carpetYaw = wrapDegrees(overlook.yaw() + QUARTER_TURN_DEGREES);
        final Vec3 cameraPos =
                carpetPos.add(forward.scale(-1.25D)).add(right.scale(0.15D)).add(0.0D, 0.15D, 0.0D);
        final Vec3 target = carpetPos.add(0.0D, 0.15D, 0.0D);
        final float camYaw = yawTowards(cameraPos, target);
        final float camPitch = pitchTowards(cameraPos.add(0.0D, EYE_HEIGHT_OFFSET, 0.0D), target);

        server.runOnServer(
                minecraftServer -> {
                    setTimeOfDay(minecraftServer, TIME_DAYTIME);
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearSceneEntities(level, overlook.standPos(), bots, overlook);
                    viewer.stopRiding();
                    viewer.setGameMode(GameType.SPECTATOR);
                    teleportPlayer(viewer, cameraPos, camYaw, camPitch);
                    spawnCarpet(level, ModEntities.basic(), carpetPos, carpetYaw);
                });

        waitForPlayerAt(context, cameraPos);
        setHudHidden(context, true);
        try {
            context.runOnClient(
                    client -> {
                        client.options.setCameraType(CameraType.FIRST_PERSON);
                        client.options.fov().set(CLOSEUP_FOV);
                        client.player.setYRot(camYaw);
                        client.player.setXRot(camPitch);
                    });
            waitForSceneReady(context);
            context.waitTicks(TIERS_PARTICLE_TICKS);
            clearHudNoise(context);
            captureShot(context, outputDir, SHOT_BUGFIX_SEAM_CLOSEUP);
        } finally {
            setHudHidden(context, false);
            context.runOnClient(client -> client.options.fov().set(NORMAL_FOV));
        }
    }

    private static void setHudHidden(final ClientGameTestContext context, final boolean hidden) {
        context.runOnClient(
                client -> {
                    if (client.gui.hud.isHidden() != hidden) {
                        client.gui.hud.toggle();
                    }
                });
    }

    private static void stageBotsAtStart(
            final ServerLevel level, final List<RiderPlan> plans, final int flightTicks) {
        final Set<UUID> seenBots = new HashSet<>();
        for (RiderPlan plan : plans) {
            final ServerPlayer bot = plan.bot().player();
            require(
                    seenBots.add(bot.getUUID()),
                    "Duplicate bot " + bot.getPlainTextName() + " in gallery scene plan");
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
                        if (plan.weapon().isBowDrawing()) {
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

    /**
     * Standard survival hotbar (early/mid playthrough): sword, axe, shovel, pickaxe, bread, golden
     * apples, lava bucket, cobblestone, water bucket; arrows in inventory.
     */
    private static void equipViewerBasicFlight(final ServerPlayer viewer) {
        viewer.getInventory().clearContent();
        viewer.getInventory().setItem(SLOT_SWORD, new ItemStack(Items.IRON_SWORD));
        viewer.getInventory().setItem(SLOT_AXE_OR_ROD, new ItemStack(Items.IRON_AXE));
        viewer.getInventory().setItem(SLOT_SHOVEL_OR_BOW, new ItemStack(Items.IRON_SHOVEL));
        viewer.getInventory().setItem(SLOT_PICK_OR_PEARL, new ItemStack(Items.IRON_PICKAXE));
        viewer.getInventory()
                .setItem(SLOT_REGULAR_FOOD, new ItemStack(Items.BREAD, BASIC_BREAD_COUNT));
        viewer.getInventory()
                .setItem(SLOT_HEALING_FOOD, new ItemStack(Items.GOLDEN_APPLE, BASIC_GAPPLE_COUNT));
        viewer.getInventory().setItem(SLOT_LAVA, new ItemStack(Items.LAVA_BUCKET));
        viewer.getInventory()
                .setItem(SLOT_BLOCKS, new ItemStack(Items.COBBLESTONE, BASIC_BLOCKS_COUNT));
        viewer.getInventory().setItem(SLOT_WATER, new ItemStack(Items.WATER_BUCKET));
        viewer.getInventory()
                .setItem(INV_SLOT_ARROWS, new ItemStack(Items.ARROW, BASIC_ARROWS_COUNT));
        viewer.getInventory().setItem(INV_SLOT_EXTRA_TOOL_A, new ItemStack(Items.BOW));
        viewer.getInventory().setItem(INV_SLOT_CARPET, new ItemStack(ModItems.basic()));
        viewer.getInventory().setSelectedSlot(SLOT_SWORD);
        applyArmorKit(viewer, EnumArmorKit.IRON_PLUS_DIAMOND_CHEST);
        viewer.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        applyVitals(viewer, BASIC_HEALTH, BASIC_FOOD, false, BASIC_XP_LEVEL, BASIC_XP_PROGRESS);
    }

    /**
     * Standard survival hotbar (mid/late playthrough): diamond sword, fishing rod (axe in inv),
     * diamond shovel, diamond pickaxe, steak, golden apples, lava, oak planks, water.
     */
    private static void equipViewerMultiFlight(final ServerPlayer viewer) {
        viewer.getInventory().clearContent();
        viewer.getInventory().setItem(SLOT_SWORD, new ItemStack(Items.DIAMOND_SWORD));
        viewer.getInventory().setItem(SLOT_AXE_OR_ROD, new ItemStack(Items.FISHING_ROD));
        viewer.getInventory().setItem(SLOT_SHOVEL_OR_BOW, new ItemStack(Items.DIAMOND_SHOVEL));
        viewer.getInventory().setItem(SLOT_PICK_OR_PEARL, new ItemStack(Items.DIAMOND_PICKAXE));
        viewer.getInventory()
                .setItem(SLOT_REGULAR_FOOD, new ItemStack(Items.COOKED_BEEF, MULTI_STEAK_COUNT));
        viewer.getInventory()
                .setItem(SLOT_HEALING_FOOD, new ItemStack(Items.GOLDEN_APPLE, MULTI_GAPPLE_COUNT));
        viewer.getInventory().setItem(SLOT_LAVA, new ItemStack(Items.LAVA_BUCKET));
        viewer.getInventory()
                .setItem(SLOT_BLOCKS, new ItemStack(Items.OAK_PLANKS, MULTI_BLOCKS_COUNT));
        viewer.getInventory().setItem(SLOT_WATER, new ItemStack(Items.WATER_BUCKET));
        viewer.getInventory()
                .setItem(INV_SLOT_ARROWS, new ItemStack(Items.ARROW, MULTI_ARROWS_COUNT));
        viewer.getInventory().setItem(INV_SLOT_EXTRA_TOOL_A, new ItemStack(Items.DIAMOND_AXE));
        viewer.getInventory().setItem(INV_SLOT_EXTRA_TOOL_B, new ItemStack(Items.BOW));
        viewer.getInventory().setItem(INV_SLOT_CARPET, new ItemStack(ModItems.basic()));
        viewer.getInventory().setSelectedSlot(SLOT_SWORD);
        applyArmorKit(viewer, EnumArmorKit.HALF_IRON_HALF_DIAMOND);
        viewer.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        applyVitals(viewer, MULTI_HEALTH, MULTI_FOOD, false, MULTI_XP_LEVEL, MULTI_XP_PROGRESS);
    }

    /**
     * Standard survival hotbar (endgame PvP playthrough): diamond sword, diamond axe, bow (shovel
     * in inv), ender pearls (pickaxe in inv), golden carrots, golden apples, lava, cobbled
     * deepslate, water; arrows in inventory; active golden-apple absorption hearts.
     */
    private static void equipViewerCombat(final ServerPlayer viewer) {
        viewer.getInventory().clearContent();
        viewer.getInventory().setItem(SLOT_SWORD, new ItemStack(Items.DIAMOND_SWORD));
        viewer.getInventory().setItem(SLOT_AXE_OR_ROD, new ItemStack(Items.DIAMOND_AXE));
        viewer.getInventory().setItem(SLOT_SHOVEL_OR_BOW, new ItemStack(Items.BOW));
        viewer.getInventory()
                .setItem(SLOT_PICK_OR_PEARL, new ItemStack(Items.ENDER_PEARL, COMBAT_PEARLS_COUNT));
        viewer.getInventory()
                .setItem(
                        SLOT_REGULAR_FOOD,
                        new ItemStack(Items.GOLDEN_CARROT, COMBAT_CARROTS_COUNT));
        viewer.getInventory()
                .setItem(SLOT_HEALING_FOOD, new ItemStack(Items.GOLDEN_APPLE, COMBAT_GAPPLE_COUNT));
        viewer.getInventory().setItem(SLOT_LAVA, new ItemStack(Items.LAVA_BUCKET));
        viewer.getInventory()
                .setItem(SLOT_BLOCKS, new ItemStack(Items.COBBLED_DEEPSLATE, COMBAT_BLOCKS_COUNT));
        viewer.getInventory().setItem(SLOT_WATER, new ItemStack(Items.WATER_BUCKET));
        viewer.getInventory()
                .setItem(INV_SLOT_ARROWS, new ItemStack(Items.ARROW, COMBAT_ARROWS_COUNT));
        viewer.getInventory().setItem(INV_SLOT_EXTRA_TOOL_A, new ItemStack(Items.DIAMOND_SHOVEL));
        viewer.getInventory().setItem(INV_SLOT_EXTRA_TOOL_B, new ItemStack(Items.DIAMOND_PICKAXE));
        viewer.getInventory().setItem(INV_SLOT_CARPET, new ItemStack(ModItems.basic()));
        viewer.getInventory().setSelectedSlot(SLOT_SHOVEL_OR_BOW);
        applyArmorKit(viewer, EnumArmorKit.FULL_DIAMOND);
        viewer.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        applyVitals(viewer, COMBAT_HEALTH, COMBAT_FOOD, true, COMBAT_XP_LEVEL, COMBAT_XP_PROGRESS);
    }

    private static void equipBot(
            final ServerPlayer bot, final EnumArmorKit armor, final EnumWeaponKit weapon) {
        bot.getInventory().clearContent();
        applyArmorKit(bot, armor);
        switch (weapon) {
            case IRON_SWORD_SHIELD -> {
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
            case IRON_SWORD_OPEN -> {
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            }
            case DIAMOND_SWORD_SHIELD -> {
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
            case DIAMOND_SWORD_OPEN -> {
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            }
            case BOW_IDLE_OPEN, BOW_DRAWING_OPEN -> {
                bot.getInventory()
                        .setItem(INV_SLOT_ARROWS, new ItemStack(Items.ARROW, BOT_ARROW_COUNT));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                bot.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            }
            case BOW_DRAWING_SHIELD -> {
                bot.getInventory()
                        .setItem(INV_SLOT_ARROWS, new ItemStack(Items.ARROW, BOT_ARROW_COUNT));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
            case CHARGED_CROSSBOW_SHIELD -> {
                bot.getInventory()
                        .setItem(INV_SLOT_ARROWS, new ItemStack(Items.ARROW, BOT_ARROW_COUNT));
                bot.setItemSlot(EquipmentSlot.MAINHAND, chargedCrossbow());
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
            case CHARGED_CROSSBOW_OPEN -> {
                bot.getInventory()
                        .setItem(INV_SLOT_ARROWS, new ItemStack(Items.ARROW, BOT_ARROW_COUNT));
                bot.setItemSlot(EquipmentSlot.MAINHAND, chargedCrossbow());
                bot.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            }
        }
        applyVitals(bot, bot.getMaxHealth(), BASIC_FOOD, false, 0, 0.0F);
    }

    private static void applyArmorKit(final ServerPlayer player, final EnumArmorKit armor) {
        switch (armor) {
            case FULL_IRON -> {
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            }
            case IRON_PLUS_DIAMOND_CHEST -> {
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            }
            case HALF_IRON_HALF_DIAMOND -> {
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }
            case MOSTLY_DIAMOND -> {
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }
            case FULL_DIAMOND -> {
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }
        }
    }

    private static ItemStack chargedCrossbow() {
        final ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        crossbow.set(
                DataComponents.CHARGED_PROJECTILES,
                ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        return crossbow;
    }

    private static void applyVitals(
            final ServerPlayer player,
            final float health,
            final int foodLevel,
            final boolean goldenAppleAbsorption,
            final int xpLevel,
            final float xpProgress) {
        player.removeAllEffects();
        player.setHealth(health);
        player.getFoodData().setFoodLevel(foodLevel);
        if (goldenAppleAbsorption) {
            player.addEffect(
                    new MobEffectInstance(
                            MobEffects.ABSORPTION,
                            ABSORPTION_DURATION_TICKS,
                            0,
                            false,
                            false,
                            false));
        }
        player.setExperienceLevels(xpLevel);
        player.setExperiencePoints(Math.round(xpProgress * player.getXpNeededForNextLevel()));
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
                                                                plan.weapon().isBowDrawing()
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

    private static void checkRiders(
            final ClientGameTestContext context, final String name, final int expected) {
        context.runOnClient(
                client -> {
                    int riders = 0;
                    for (final var player : client.level.players()) {
                        if (player == client.player
                                || !(player.getVehicle() instanceof MagicCarpetEntity)) {
                            continue;
                        }
                        final var box = player.getBoundingBox();
                        double top = -1.0D;
                        double bottom = 1.0D;
                        for (double x : new double[] {box.minX, box.maxX}) {
                            for (double z : new double[] {box.minZ, box.maxZ}) {
                                for (double y : new double[] {box.minY, box.maxY}) {
                                    final Vec3 point =
                                            client.gameRenderer.projectPointToScreen(
                                                    new Vec3(x, y, z));
                                    require(
                                            Math.abs(point.x) <= 1
                                                    && Math.abs(point.y) <= 1
                                                    && point.z >= 0
                                                    && point.z <= 1,
                                            name + ": clipped rider " + player.getScoreboardName());
                                    top = Math.max(top, point.y);
                                    bottom = Math.min(bottom, point.y);
                                }
                            }
                        }
                        final int pixels = (int) ((top - bottom) * SCREENSHOT_HEIGHT / 2);
                        System.out.println(
                                name
                                        + ": "
                                        + player.getScoreboardName()
                                        + " height="
                                        + pixels
                                        + "px");
                        require(pixels > MIN_RIDER_HEIGHT_PX, name + ": distant rider too small");
                        riders++;
                    }
                    require(riders == expected, name + ": missing riders");
                });
    }

    private static void captureShot(
            final ClientGameTestContext context, final Path outputDir, final String name) {
        context.takeScreenshot(
                TestScreenshotOptions.of(name)
                        .disableCounterPrefix()
                        .withSize(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT)
                        .withDestinationDir(outputDir));
    }

    private static void syncViewerHudState(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final float health,
            final int foodLevel,
            final boolean goldenAppleAbsorption,
            final int xpLevel,
            final float xpProgress) {
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    applyVitals(
                            viewer, health, foodLevel, goldenAppleAbsorption, xpLevel, xpProgress);
                });
        context.waitFor(
                client ->
                        client.player != null
                                && Math.abs(client.player.getHealth() - health) < 0.1F
                                && client.player.getFoodData().getFoodLevel() == foodLevel
                                && client.player.experienceLevel == xpLevel,
                SYNC_TIMEOUT_TICKS);
    }

    private static @Nullable ScenicOverlook findScenicOverlookNear(
            final ServerLevel level, final BlockPos center, final ResourceKey<Biome> targetBiome) {
        ScenicOverlook best = null;
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx += SCAN_STEP) {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz += SCAN_STEP) {
                final int x = center.getX() + dx;
                final int z = center.getZ() + dz;
                final int y = surfaceY(level, x, z);
                final BlockPos floorPos = new BlockPos(x, y - 1, z);
                final BlockState floor = level.getBlockState(floorPos);
                if (!level.getFluidState(floorPos).isEmpty()
                        || !level.getFluidState(new BlockPos(x, y, z)).isEmpty()
                        || !(floor.is(BlockTags.DIRT)
                                || floor.is(BlockTags.SAND)
                                || floor.is(BlockTags.TERRACOTTA)
                                || floor.is(BlockTags.SNOW)
                                || floor.is(BlockTags.BASE_STONE_OVERWORLD))
                        || !hasOpenStandingArea(level, x, y, z)) {
                    continue;
                }
                final int floorBiomeBonus =
                        level.getBiome(floorPos).is(targetBiome) ? FLOOR_BIOME_BONUS : 0;
                for (float yaw : CANDIDATE_YAWS) {
                    if (!hasClearCarpetLine(level, x, y, z, yaw)) {
                        continue;
                    }
                    final Vec3 ahead =
                            new Vec3(x + HALF_BLOCK, y, z + HALF_BLOCK)
                                    .add(horizontalForward(yaw).scale(24.0D));
                    final BlockPos aheadPos =
                            new BlockPos(Mth.floor(ahead.x), y, Mth.floor(ahead.z));
                    final int vistaBiomeBonus =
                            level.getBiome(aheadPos).is(targetBiome) ? VISTA_BIOME_BONUS : 0;
                    final int score =
                            scoreVista(level, x, y, z, yaw) + floorBiomeBonus + vistaBiomeBonus;
                    if (best == null || score > best.score()) {
                        best =
                                new ScenicOverlook(
                                        new Vec3(x + HALF_BLOCK, y, z + HALF_BLOCK), yaw, score);
                    }
                }
            }
        }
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

    private static GalleryBot botAt(final List<GalleryBot> bots, final int index) {
        return bots.get(index % bots.size());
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
        FULL_IRON,
        IRON_PLUS_DIAMOND_CHEST,
        HALF_IRON_HALF_DIAMOND,
        MOSTLY_DIAMOND,
        FULL_DIAMOND
    }

    private enum EnumWeaponKit {
        IRON_SWORD_SHIELD,
        IRON_SWORD_OPEN,
        DIAMOND_SWORD_SHIELD,
        DIAMOND_SWORD_OPEN,
        BOW_IDLE_OPEN,
        BOW_DRAWING_SHIELD,
        BOW_DRAWING_OPEN,
        CHARGED_CROSSBOW_SHIELD,
        CHARGED_CROSSBOW_OPEN;

        private boolean isBowDrawing() {
            return this == BOW_DRAWING_SHIELD || this == BOW_DRAWING_OPEN;
        }
    }

    private enum EnumArrowStyle {
        CRIT,
        SPECTRAL
    }

    private record RosterPlayer(
            String name,
            UUID uuid,
            @Nullable String texturesValue,
            @Nullable String texturesSignature) {}

    private record GalleryRoster(RosterPlayer viewer, List<RosterPlayer> bots) {}

    private record ScenicOverlook(Vec3 standPos, float yaw, int score) {}

    private record GallerySites(
            ScenicOverlook threeTiers,
            ScenicOverlook basicFlight,
            ScenicOverlook multiRider,
            ScenicOverlook multiSpectator,
            ScenicOverlook combatRider,
            ScenicOverlook combatSpectator) {}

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
                final MinecraftServer server,
                final ServerLevel level,
                final RosterPlayer rosterEntry) {
            final GameProfile profile = buildProfile(rosterEntry, rosterEntry.uuid());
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
