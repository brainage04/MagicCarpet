package io.github.brainage04.magic_carpet;

import io.github.brainage04.magic_carpet.client.ServerSupport;
import io.github.brainage04.magic_carpet.client.model.MagicCarpetEntityModel;
import io.github.brainage04.magic_carpet.client.renderer.MagicCarpetEntityRenderer;
import io.github.brainage04.magic_carpet.client.renderer.state.MagicCarpetEntityRenderState;
import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.CarpetMotion;
import io.github.brainage04.magic_carpet.entity.custom.CarpetTier;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.item.ModItems;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import java.util.List;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.inventory.Hotbar;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

@SuppressWarnings("UnstableApiUsage") // Fabric's GameTest API is marked unstable
public final class MagicCarpetClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(final ClientGameTestContext context) {
        final Properties serverProperties =
                MagicCarpetShowcase.serverProperties(ClientGameTestServers.flatServerProperties());

        ClientGameTestServers.withDedicatedServer(
                context,
                serverProperties,
                "MagicCarpet showcase GameTest",
                server -> server.runOnServer(MagicCarpetShowcase::buildStage),
                server -> {
                    ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                    context.waitTicks(30);
                    context.runOnClient(
                            MagicCarpetClientGameTest::verifyCreativeOnServerWithMagicCarpet);
                    context.runOnClient(MagicCarpetClientGameTest::verifyTierModels);
                    context.runOnClient(client -> verifyAnimation());
                    context.runOnClient(MagicCarpetClientGameTest::verifyLevelsOutForPlatform);
                    context.runOnClient(MagicCarpetClientGameTest::verifyLevelsOutForDive);
                    MagicCarpetShowcase.film(context, server);
                });
    }

    private static void verifyCreativeOnServerWithMagicCarpet(final Minecraft client) {
        if (!ServerSupport.serverHasMagicCarpet()) {
            throw new AssertionError("The test server has MagicCarpet");
        }
        CreativeModeTabs.tryRebuildTabContents(
                client.player.connection.enabledFeatures(), true, client.level.registryAccess());
        final CreativeModeTab tools =
                BuiltInRegistries.CREATIVE_MODE_TAB.getValueOrThrow(
                        CreativeModeTabs.TOOLS_AND_UTILITIES);
        for (Item item : List.of(ModItems.basic(), ModItems.advanced(), ModItems.legendary())) {
            final ItemStack stack = new ItemStack(item);
            if (!ServerSupport.isMagicCarpetItem(stack)) {
                throw new AssertionError(item + " must count as a MagicCarpet item");
            }
            if (!tools.contains(stack) || !CreativeModeTabs.searchTab().contains(stack)) {
                throw new AssertionError(item + " must be in the tools tab and the search");
            }
        }
        if (ServerSupport.isMagicCarpetItem(new ItemStack(Items.MOSS_CARPET))) {
            throw new AssertionError("Vanilla carpets are not MagicCarpet items");
        }
        final ItemStack previous = client.player.getInventory().getItem(0);
        client.player.getInventory().setItem(0, new ItemStack(ModItems.basic()));
        final Hotbar hotbar = new Hotbar();
        hotbar.storeFrom(client.player.getInventory(), client.level.registryAccess());
        client.player.getInventory().setItem(0, previous);
        if (!hotbar.load(client.level.registryAccess()).getFirst().is(ModItems.basic())) {
            throw new AssertionError("A saved hotbar must keep its carpet");
        }
    }

    /**
     * The entity names, and each tier as the client received it from the dedicated server: the top
     * speed, the glow, and the parts its model is built from. The basic carpet has neither tassels
     * nor curls, the advanced carpet has tassels only, and the legendary carpet has both and glows.
     * This is the negative that keeps the three tiers from rendering as the same carpet.
     */
    private static void verifyTierModels(final Minecraft client) {
        final List<EntityType<MagicCarpetEntity>> types =
                List.of(ModEntities.basic(), ModEntities.advanced(), ModEntities.legendary());
        final String[] names = {
            "Basic Magic Carpet", "Advanced Magic Carpet", "Legendary Magic Carpet"
        };
        final double[] speeds = {0.6, 1.2, 2.4};
        final boolean[] tassels = {false, true, true};
        final boolean[] curls = {false, false, true};
        final boolean[] glows = {false, false, true};
        final Registry<CarpetTier> tiers =
                client.level.registryAccess().lookupOrThrow(CarpetTier.REGISTRY);
        for (int index = 0; index < types.size(); index++) {
            final EntityType<MagicCarpetEntity> type = types.get(index);
            if (!names[index].equals(type.getDescription().getString())) {
                throw new AssertionError("Missing translated entity name for " + type);
            }
            final CarpetTier tier =
                    tiers.getOptional(CarpetTier.key(EntityType.getKey(type)))
                            .orElseThrow(
                                    () ->
                                            new AssertionError(
                                                    "The server sent no tier for " + type));
            if (tier.maxSpeed() != speeds[index] || tier.model().glow() != glows[index]) {
                throw new AssertionError("The client received a changed tier: " + tier);
            }
            assertTierParts(
                    MagicCarpetEntityRenderer.createBodyLayer(
                            MagicCarpetEntityRenderer.shape(tier.model())),
                    tassels[index],
                    curls[index],
                    names[index]);
        }
    }

    private static void assertTierParts(
            final LayerDefinition layer,
            final boolean tassels,
            final boolean curls,
            final String tier) {
        final ModelPart front = layer.bakeRoot().getChild("carpet").getChild("segment_0");
        if (front.hasChild("front_tassel_0") != tassels) {
            throw new AssertionError(
                    tassels
                            ? "The " + tier + " must have tassels"
                            : "The " + tier + " must not have tassels");
        }
        if (front.hasChild("left_curl") != curls) {
            throw new AssertionError(
                    curls
                            ? "The " + tier + " must have curled corners"
                            : "The " + tier + " must not have curled corners");
        }
    }

    /**
     * A carpet at full speed that crosses onto a platform just below it is level enough by then to
     * stay above it, and gets there without a snap.
     */
    private static void verifyLevelsOutForPlatform(final Minecraft client) {
        final BlockPos start = client.player.blockPosition().above(20);
        final List<BlockPos> platform =
                BlockPos.betweenClosedStream(start.offset(-2, 0, 18), start.offset(2, 0, 28))
                        .map(BlockPos::immutable)
                        .toList();
        platform.forEach(pos -> client.level.setBlock(pos, Blocks.STONE.defaultBlockState(), 0));
        final MagicCarpetEntity carpet =
                ModEntities.legendary().create(client.level, EntitySpawnReason.COMMAND);
        final double height = 0.05;
        carpet.setPos(start.getX() + 0.5, start.getY() + 1 + height, start.getZ() - 10);
        float steepest = 0;
        for (int tick = 0; tick < 15; tick++) {
            final float before = carpet.renderPitch;
            carpet.setOldPosAndRot();
            carpet.setPos(carpet.position().add(0, 0, carpet.tier().maxSpeed()));
            carpet.tick();
            steepest = Math.max(steepest, Math.abs(carpet.renderPitch));
            if (Math.abs(carpet.renderPitch - before) > CarpetMotion.MAX_TILT_STEP + 0.01F) {
                throw new AssertionError("The tilt snapped to " + carpet.renderPitch);
            }
            final boolean above =
                    !client.level.noCollision(
                            carpet, carpet.getBoundingBox().move(0, -2 * height, 0));
            final double drop = CarpetMotion.tiltReach(carpet.renderPitch, carpet.renderRoll, 0);
            if (above && drop > height + 0.01) {
                throw new AssertionError("The edge is " + drop + " blocks down over the platform");
            }
        }
        platform.forEach(pos -> client.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 0));
        if (steepest < 10) {
            throw new AssertionError("The carpet never tilted in free air: " + steepest);
        }
    }

    /** A carpet in level flight just above a floor that dives at once stays above the floor. */
    private static void verifyLevelsOutForDive(final Minecraft client) {
        final BlockPos start = client.player.blockPosition().above(20);
        final List<BlockPos> floor =
                BlockPos.betweenClosedStream(start.offset(-3, 0, -3), start.offset(3, 0, 40))
                        .map(BlockPos::immutable)
                        .toList();
        floor.forEach(pos -> client.level.setBlock(pos, Blocks.STONE.defaultBlockState(), 0));
        for (double height : new double[] {0.3, 0.5, 1, 2, 4}) {
            final MagicCarpetEntity carpet =
                    ModEntities.legendary().create(client.level, EntitySpawnReason.COMMAND);
            final double speed = carpet.tier().maxSpeed();
            carpet.setPos(start.getX() + 0.5, start.getY() + 1 + height, start.getZ());
            double gap = height;
            for (int tick = 0; tick < 14; tick++) {
                final double sink = tick < 9 ? 0 : Math.min(gap, speed / 2);
                gap -= sink;
                carpet.setOldPosAndRot();
                carpet.setPos(carpet.position().add(0, -sink, speed));
                carpet.tick();
                final double drop =
                        CarpetMotion.tiltReach(carpet.renderPitch, carpet.renderRoll, 0);
                if (drop > gap + 0.01) {
                    throw new AssertionError(
                            "A dive from " + height + " puts the edge " + (drop - gap) + " under");
                }
            }
        }
        floor.forEach(pos -> client.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 0));
    }

    /** The idle hover and the flight ripple must differ, and the animation must not accumulate. */
    private static void verifyAnimation() {
        final var root = MagicCarpetEntityModel.createBodyLayer(true, true).bakeRoot();
        final var model = new MagicCarpetEntityModel(root);
        final var state = new MagicCarpetEntityRenderState();
        state.ageInTicks = 20;
        model.setupAnim(state);
        final float idle = root.getChild("carpet").getChild("segment_7").y;
        state.speed = 1;
        model.setupAnim(state);
        final float flying = root.getChild("carpet").getChild("segment_7").y;
        if (Math.abs(idle - flying) < 0.01) {
            throw new AssertionError("Flight must change the carpet's ripple");
        }
        model.setupAnim(state);
        if (root.getChild("carpet").getChild("segment_7").y != flying) {
            throw new AssertionError("Animation must not accumulate offsets between frames");
        }
        state.flightTime = 1;
        model.setupAnim(state);
        if (root.getChild("carpet").getChild("segment_7").y == flying) {
            throw new AssertionError("Time in flight must move the ripple along the carpet");
        }
    }
}
