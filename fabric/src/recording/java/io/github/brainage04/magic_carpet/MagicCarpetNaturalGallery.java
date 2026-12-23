package io.github.brainage04.magic_carpet;

import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.CarpetMotion;
import io.github.brainage04.magic_carpet.entity.custom.CarpetTier;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.minecraftmodconventions.ClientGameTestScenes;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.GalleryBot;
import io.github.brainage04.minecraftmodconventions.GalleryKit;
import io.github.brainage04.minecraftmodconventions.GalleryPreset;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.minecraftmodconventions.NaturalGallery;
import io.github.brainage04.minecraftmodconventions.ShowcaseStandard;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Takes the six store pictures of Magic Carpet, and its close-ups when asked for by name. */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class MagicCarpetNaturalGallery implements FabricClientGameTest {
    // The previous shot leaves the viewer on a carpet far away.
    private static final double NEAR_BLOCKS = 1.5D;
    private static final String THREE_TIERS = "01-three-tiers";
    private static final String BASIC_FLIGHT = "02-basic-flight";
    private static final String MULTI_RIDER = "03-multiplayer-flying-rider-pov";
    private static final String MULTI_SPECTATOR = "04-multiplayer-flying-spectator-pov";
    private static final String COMBAT_RIDER = "05-carpet-ranged-combat-rider-pov";
    private static final String COMBAT_SPECTATOR = "06-carpet-ranged-combat-spectator-pov";
    private static final String END_CLOSEUP = "bugfix-end-closeup";
    private static final String SEAM_CLOSEUP = "bugfix-seam-closeup";

    // The places are picked for the clearing-frozen-peak-ring world in gallery-worlds.json.
    private static final GalleryView CHERRY_GROVE =
            new GalleryView(-23.5D, 159.0D, 0.5D, 45.0F, 0.0F);
    private static final GalleryView SAVANNA_PLATEAU =
            new GalleryView(96.5D, 148.0D, -295.5D, 90.0F, 16.0F);
    private static final GalleryView JAGGED_PEAKS =
            new GalleryView(96.5D, 172.0D, 376.5D, 135.0F, 5.5F);
    private static final GalleryView JUNGLE =
            new GalleryView(-87.5D, 157.0D, -679.5D, 180.0F, 0.0F);
    private static final GalleryView DESERT =
            new GalleryView(-2471.5D, 80.0D, -2511.5D, 90.0F, 10.0F);
    private static final GalleryView PINE_TAIGA =
            new GalleryView(488.5D, 86.0D, 600.5D, -90.0F, 0.0F);

    private static final int CLOSEUP_FOV = 60;
    private static final int PARTICLE_TICKS = 16;
    private static final int BASIC_FLIGHT_TICKS = 22;
    private static final int MULTI_FLIGHT_TICKS = 16;
    private static final int COMBAT_FLIGHT_TICKS = 20;
    private static final int ARROW_FLIGHT_TICKS = 4;
    private static final double RIDER_SCALE = 0.58D;
    private static final double SPECTATOR_SCALE = 0.46D;
    private static final int MIN_RIDER_HEIGHT_PX = 20;
    private static final int SYNC_TIMEOUT_TICKS = 140;
    private static final double SCENE_RADIUS = 192.0D;
    private static final double EYE_HEIGHT = 1.55D;
    private static final float ARROW_SPEED = 1.65F;
    private static final double ARROW_NOCK_DISTANCE = 1.35D;

    private static final Input FORWARD = new Input(true, false, false, false, false, false, false);
    private static final Input FORWARD_LEFT =
            new Input(true, false, true, false, false, false, false);
    private static final Input FORWARD_RIGHT =
            new Input(true, false, false, true, false, false, false);
    private static final Input CLIMB = new Input(true, false, false, false, true, false, false);
    private static final Input LEFT = new Input(false, false, true, false, false, false, false);
    private static final Input RIGHT = new Input(false, false, false, true, false, false, false);

    private NaturalGallery gallery;
    private List<GalleryBot> bots;

    // Item stacks need the world loaded, and the entrypoint class loads before it.
    private static final class Kits {
        static final GalleryKit IRON =
                GalleryKit.wearing(
                        Items.IRON_HELMET,
                        Items.IRON_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.IRON_BOOTS);
        static final GalleryKit IRON_AND_DIAMOND_CHEST =
                GalleryKit.wearing(
                        Items.IRON_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.IRON_BOOTS);
        static final GalleryKit IRON_AND_DIAMOND =
                GalleryKit.wearing(
                        Items.IRON_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.DIAMOND_BOOTS);
        static final GalleryKit MOSTLY_DIAMOND =
                GalleryKit.wearing(
                        Items.DIAMOND_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.DIAMOND_BOOTS);
        static final GalleryKit DIAMOND =
                GalleryKit.wearing(
                        Items.DIAMOND_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.DIAMOND_LEGGINGS,
                        Items.DIAMOND_BOOTS);
        static final GalleryKit IRON_FENCER = IRON.holding(Items.IRON_SWORD);
        static final GalleryKit IRON_KNIGHT = IRON_FENCER.offhand(Items.SHIELD);
        static final GalleryKit MIXED_KNIGHT =
                IRON_AND_DIAMOND.holding(Items.IRON_SWORD).offhand(Items.SHIELD);
        static final GalleryKit ARCHER = IRON_AND_DIAMOND_CHEST.holding(Items.BOW);
        static final GalleryKit DIAMOND_FENCER = MOSTLY_DIAMOND.holding(Items.DIAMOND_SWORD);
        static final GalleryKit DIAMOND_KNIGHT =
                DIAMOND.holding(Items.DIAMOND_SWORD).offhand(Items.SHIELD);
        static final GalleryKit DIAMOND_BOW_KNIGHT =
                DIAMOND.holding(Items.BOW).offhand(Items.SHIELD);
    }

    @Override
    public void runTest(final ClientGameTestContext context) {
        NaturalGallery.run(context, Difficulty.EASY, _ -> CHERRY_GROVE, this::takePictures);
    }

    private void takePictures(final NaturalGallery session) {
        this.gallery = session;
        this.bots = this.gallery.join(this.gallery.roster().friends());
        if (this.gallery.wants(THREE_TIERS)) {
            this.threeTiers();
        }
        if (this.gallery.wants(BASIC_FLIGHT)) {
            this.basicFlight();
        }
        if (this.gallery.wants(MULTI_RIDER)) {
            this.multiplayerRider();
        }
        if (this.gallery.wants(MULTI_SPECTATOR)) {
            this.multiplayerSpectator();
        }
        if (this.gallery.wants(COMBAT_RIDER)) {
            this.combatRider();
        }
        if (this.gallery.wants(COMBAT_SPECTATOR)) {
            this.combatSpectator();
        }
        if (this.gallery.asksFor(END_CLOSEUP)) {
            this.closeup(
                    END_CLOSEUP,
                    CHERRY_GROVE,
                    ModEntities.legendary(),
                    180.0F,
                    new Vec3(-1.55D, 1.15D, -1.05D),
                    new Vec3(-0.65D, 0.45D, 0.0D));
        }
        if (this.gallery.asksFor(SEAM_CLOSEUP)) {
            this.closeup(
                    SEAM_CLOSEUP,
                    SAVANNA_PLATEAU,
                    ModEntities.basic(),
                    90.0F,
                    new Vec3(-1.25D, 0.15D, 0.15D),
                    new Vec3(0.0D, 0.0D, 0.15D));
        }
    }

    private void threeTiers() {
        final Vec3 centre = CHERRY_GROVE.at(3.5D, 0.0D, 1.15D);
        final Vec3 camera = CHERRY_GROVE.at(0.0D, 0.0D, 0.65D);
        final GalleryView view =
                CHERRY_GROVE
                        .movedTo(camera)
                        .withPitch(
                                GalleryView.pitchTowards(
                                        camera.add(0.0D, EYE_HEIGHT, 0.0D), centre));
        final List<EntityType<MagicCarpetEntity>> tiers =
                List.of(ModEntities.basic(), ModEntities.advanced(), ModEntities.legendary());
        this.showCarpets(
                THREE_TIERS,
                view,
                level -> {
                    for (int tier = 0; tier < tiers.size(); tier++) {
                        spawnCarpet(
                                level,
                                tiers.get(tier),
                                CHERRY_GROVE.at(3.5D, (tier - 1) * 2.25D, 1.15D),
                                CHERRY_GROVE.yaw() + 180.0F);
                    }
                });
    }

    /** The camera and target are offsets from the carpet: ahead, to the right and up. */
    private void closeup(
            final String shot,
            final GalleryView site,
            final EntityType<MagicCarpetEntity> tier,
            final float turn,
            final Vec3 cameraOffset,
            final Vec3 targetOffset) {
        final GalleryView carpet = site.movedTo(site.at(4.0D, 0.0D, 1.4D));
        final Vec3 camera = carpet.at(cameraOffset.x, cameraOffset.y, cameraOffset.z);
        final Vec3 target = carpet.at(targetOffset.x, targetOffset.y, targetOffset.z);
        final ClientGameTestContext context = this.gallery.context();
        // film-setting: the close-up pictures use a narrower lens
        context.runOnClient(client -> client.options.fov().set(CLOSEUP_FOV));
        try {
            this.showCarpets(
                    shot,
                    new GalleryView(
                            camera,
                            GalleryView.yawTowards(camera, target),
                            GalleryView.pitchTowards(camera.add(0.0D, EYE_HEIGHT, 0.0D), target)),
                    level -> spawnCarpet(level, tier, carpet.position(), site.yaw() + turn));
        } finally {
            // film-setting: the next picture is not a close-up
            context.runOnClient(client -> client.options.fov().set(GalleryPreset.FOV));
        }
    }

    private void showCarpets(
            final String shot, final GalleryView view, final Consumer<ServerLevel> spawn) {
        this.spectate(view, spawn);
        this.gallery.hideHud(true);
        try {
            this.gallery.settle();
            this.gallery.context().waitTicks(PARTICLE_TICKS);
            this.capture(shot);
        } finally {
            this.gallery.hideHud(false);
        }
    }

    private void basicFlight() {
        final GalleryView hero = SAVANNA_PLATEAU.movedTo(SAVANNA_PLATEAU.at(10.0D, 0.0D, 20.0D));
        final GalleryKit kit =
                Kits.IRON_AND_DIAMOND_CHEST
                        .offhand(Items.SHIELD)
                        .hotbar(
                                new ItemStack(Items.IRON_SWORD),
                                new ItemStack(Items.IRON_AXE),
                                new ItemStack(Items.IRON_SHOVEL),
                                new ItemStack(Items.IRON_PICKAXE),
                                new ItemStack(Items.BREAD, 23),
                                new ItemStack(Items.GOLDEN_APPLE, 2),
                                new ItemStack(Items.LAVA_BUCKET),
                                new ItemStack(Items.COBBLESTONE, 47),
                                new ItemStack(Items.WATER_BUCKET))
                        .vitals(20.0F, 18, 14, 0.35F, 0.0F);
        this.flyViewer(
                hero,
                ModEntities.basic(),
                kit,
                List.of(),
                BASIC_FLIGHT_TICKS,
                () -> {
                    this.gallery.context().waitTicks(BASIC_FLIGHT_TICKS);
                    this.freshen(kit);
                    this.capture(BASIC_FLIGHT);
                });
    }

    private void multiplayerRider() {
        final GalleryView hero = JAGGED_PEAKS.movedTo(JAGGED_PEAKS.at(14.0D, 0.0D, 28.0D));
        final List<Rider> riders =
                List.of(
                        this.flyer(
                                1,
                                ModEntities.legendary(),
                                hero,
                                RIDER_SCALE,
                                90.0D,
                                -15.0D,
                                6.5D,
                                4.0F,
                                -2.5F,
                                CLIMB,
                                Kits.DIAMOND_KNIGHT),
                        this.flyer(
                                2,
                                ModEntities.legendary(),
                                hero,
                                RIDER_SCALE,
                                100.0D,
                                14.0D,
                                8.5D,
                                -5.0F,
                                -2.0F,
                                FORWARD,
                                Kits.DIAMOND_FENCER),
                        this.flyer(
                                3,
                                ModEntities.advanced(),
                                hero,
                                RIDER_SCALE,
                                44.0D,
                                -17.0D,
                                2.2D,
                                5.0F,
                                0.0F,
                                FORWARD_RIGHT,
                                Kits.MIXED_KNIGHT),
                        this.flyer(
                                4,
                                ModEntities.advanced(),
                                hero,
                                RIDER_SCALE,
                                54.0D,
                                18.5D,
                                1.0D,
                                -6.0F,
                                0.5F,
                                FORWARD_LEFT,
                                Kits.ARCHER),
                        this.flyer(
                                5,
                                ModEntities.basic(),
                                hero,
                                RIDER_SCALE,
                                12.0D,
                                9.5D,
                                -1.8D,
                                -3.0F,
                                2.0F,
                                FORWARD,
                                Kits.IRON_FENCER));
        final GalleryKit kit =
                Kits.IRON_AND_DIAMOND
                        .hotbar(
                                new ItemStack(Items.DIAMOND_SWORD),
                                new ItemStack(Items.FISHING_ROD),
                                new ItemStack(Items.DIAMOND_SHOVEL),
                                new ItemStack(Items.DIAMOND_PICKAXE),
                                new ItemStack(Items.COOKED_BEEF, 19),
                                new ItemStack(Items.GOLDEN_APPLE, 5),
                                new ItemStack(Items.LAVA_BUCKET),
                                new ItemStack(Items.OAK_PLANKS, 54),
                                new ItemStack(Items.WATER_BUCKET))
                        .vitals(18.0F, 19, 27, 0.72F, 0.0F);
        this.flyViewer(
                hero,
                ModEntities.basic(),
                kit,
                riders,
                MULTI_FLIGHT_TICKS,
                () -> {
                    this.gallery.onServer(_ -> riders.forEach(Rider::steer));
                    this.gallery.context().waitTicks(MULTI_FLIGHT_TICKS);
                    this.freshen(kit);
                    this.gallery.clearHud();
                    this.requireVisible(MULTI_RIDER, riders.size());
                    this.capture(MULTI_RIDER);
                });
    }

    private Rider flyer(
            final int bot,
            final EntityType<MagicCarpetEntity> tier,
            final GalleryView hero,
            final double scale,
            final double ahead,
            final double right,
            final double up,
            final float turn,
            final float pitch,
            final Input input,
            final GalleryKit kit) {
        return new Rider(
                this.bots.get(bot % this.bots.size()),
                tier,
                new GalleryView(
                        hero.at(ahead * scale, right * scale, up), hero.yaw() + turn, pitch),
                input,
                kit);
    }

    private void multiplayerSpectator() {
        final GalleryView squad =
                new GalleryView(JUNGLE.at(26.0D, 0.0D, 40.0D), JUNGLE.yaw() - 12.0F, 0.0F);
        final List<Rider> riders =
                List.of(
                        this.flyer(
                                6,
                                ModEntities.legendary(),
                                squad,
                                SPECTATOR_SCALE,
                                48.0D,
                                -12.0D,
                                6.8D,
                                -4.0F,
                                -3.0F,
                                CLIMB,
                                Kits.DIAMOND_KNIGHT),
                        this.flyer(
                                7,
                                ModEntities.legendary(),
                                squad,
                                SPECTATOR_SCALE,
                                56.0D,
                                12.0D,
                                5.5D,
                                -5.0F,
                                -2.0F,
                                FORWARD,
                                Kits.DIAMOND_FENCER),
                        this.flyer(
                                8,
                                ModEntities.advanced(),
                                squad,
                                SPECTATOR_SCALE,
                                2.0D,
                                -14.0D,
                                1.2D,
                                0.0F,
                                0.0F,
                                FORWARD_LEFT,
                                Kits.MIXED_KNIGHT),
                        this.flyer(
                                9,
                                ModEntities.advanced(),
                                squad,
                                SPECTATOR_SCALE,
                                12.0D,
                                12.0D,
                                0.4D,
                                3.0F,
                                0.0F,
                                FORWARD,
                                Kits.ARCHER),
                        this.flyer(
                                10,
                                ModEntities.basic(),
                                squad,
                                SPECTATOR_SCALE,
                                -46.0D,
                                -5.0D,
                                -1.5D,
                                4.0F,
                                2.0F,
                                FORWARD_RIGHT,
                                Kits.IRON_KNIGHT),
                        this.flyer(
                                11,
                                ModEntities.basic(),
                                squad,
                                SPECTATOR_SCALE,
                                -38.0D,
                                10.0D,
                                -0.5D,
                                2.0F,
                                2.5F,
                                FORWARD_LEFT,
                                Kits.IRON_FENCER));
        final Vec3 camera = squad.at(-74.0D * SPECTATOR_SCALE, 12.0D * SPECTATOR_SCALE, 7.0D);
        this.spectate(
                lookingAt(camera, squad.position()),
                level -> riders.forEach(rider -> rider.mount(level, MULTI_FLIGHT_TICKS)));
        this.gallery.settle();
        this.gallery.onServer(_ -> riders.forEach(Rider::steer));
        this.gallery.context().waitTicks(MULTI_FLIGHT_TICKS);
        this.gallery.clearHud();
        this.requireVisible(MULTI_SPECTATOR, riders.size());
        this.capture(MULTI_SPECTATOR);
    }

    private void combatRider() {
        final GalleryView ahead = DESERT.movedTo(DESERT.at(16.0D, 0.0D, 30.0D));
        final Vec3 rival = ahead.at(14.0D, -1.2D, 0.8D);
        final Vec3 leftNear = ahead.at(22.0D, -20.0D, 2.2D);
        final Vec3 leftFar = ahead.at(26.5D, -10.5D, -0.8D);
        final Vec3 rightNear = ahead.at(23.0D, 14.5D, 3.0D);
        final Vec3 rightFar = ahead.at(27.5D, 24.0D, 0.4D);
        final List<Rider> riders =
                List.of(
                        this.duellist(
                                0,
                                ModEntities.legendary(),
                                rival,
                                ahead.position(),
                                RIGHT,
                                Kits.DIAMOND_BOW_KNIGHT),
                        this.duellist(
                                1,
                                ModEntities.advanced(),
                                leftNear,
                                leftFar,
                                LEFT,
                                Kits.IRON_AND_DIAMOND.holding(Items.BOW)),
                        this.duellist(
                                2,
                                ModEntities.basic(),
                                leftFar,
                                leftNear,
                                RIGHT,
                                Kits.IRON.hotbar(chargedCrossbow()).offhand(Items.SHIELD)),
                        this.duellist(
                                3,
                                ModEntities.legendary(),
                                rightNear,
                                rightFar,
                                RIGHT,
                                Kits.MOSTLY_DIAMOND.holding(Items.BOW)),
                        this.duellist(
                                4,
                                ModEntities.advanced(),
                                rightFar,
                                rightNear,
                                LEFT,
                                Kits.IRON_AND_DIAMOND_CHEST
                                        .hotbar(chargedCrossbow())
                                        .offhand(Items.SHIELD)));
        final GalleryKit kit =
                Kits.DIAMOND
                        .offhand(Items.SHIELD)
                        .hotbar(
                                new ItemStack(Items.DIAMOND_SWORD),
                                new ItemStack(Items.DIAMOND_AXE),
                                new ItemStack(Items.BOW),
                                new ItemStack(Items.ENDER_PEARL, 11),
                                new ItemStack(Items.GOLDEN_CARROT, 31),
                                new ItemStack(Items.GOLDEN_APPLE, 7),
                                new ItemStack(Items.LAVA_BUCKET),
                                new ItemStack(Items.COBBLED_DEEPSLATE, 39),
                                new ItemStack(Items.WATER_BUCKET))
                        .backpack(new ItemStack(Items.ARROW, 52))
                        .selected(2)
                        .vitals(15.0F, 17, 39, 0.18F, 4.0F);
        final GalleryView hero =
                new GalleryView(
                        ahead.position(),
                        GalleryView.yawTowards(ahead.position(), rival),
                        DESERT.pitch());
        final ClientGameTestContext context = this.gallery.context();
        this.flyViewer(
                hero,
                ModEntities.advanced(),
                kit,
                riders,
                COMBAT_FLIGHT_TICKS,
                () -> {
                    context.getInput().holdKey(options -> options.keyUse);
                    try {
                        this.fight(
                                riders,
                                viewer -> {
                                    final ServerPlayer opponent = riders.getFirst().player();
                                    final GalleryView from = ahead.movedTo(viewer.position());
                                    shoot(
                                            viewer,
                                            from.at(2.8D, 0.0D, EYE_HEIGHT - 0.2D),
                                            eyes(opponent, 0.3D),
                                            false);
                                    shoot(
                                            opponent,
                                            eyes(opponent, 0.0D),
                                            from.at(3.6D, -1.2D, EYE_HEIGHT + 0.4D),
                                            true);
                                    exchange(riders.get(1), riders.get(2));
                                    exchange(riders.get(3), riders.get(4));
                                });
                        this.freshen(kit);
                        this.capture(COMBAT_RIDER);
                    } finally {
                        context.getInput().releaseKey(options -> options.keyUse);
                    }
                });
    }

    private void combatSpectator() {
        final GalleryView arena = PINE_TAIGA.movedTo(PINE_TAIGA.at(28.0D, 0.0D, 30.0D));
        final Vec3 leftNear = arena.at(-4.0D, -16.0D, 1.6D);
        final Vec3 leftFar = arena.at(2.5D, -7.5D, -0.6D);
        final Vec3 rightNear = arena.at(-3.5D, 8.5D, -1.2D);
        final Vec3 rightFar = arena.at(2.0D, 17.5D, 1.0D);
        final Vec3 solo = arena.at(12.5D, 1.0D, 6.2D);
        final Vec3 flankLeft = arena.at(8.5D, -5.5D, 3.8D);
        final Vec3 flankRight = arena.at(9.0D, 7.0D, 4.2D);
        final List<Rider> riders =
                List.of(
                        this.duellist(
                                6,
                                ModEntities.legendary(),
                                leftNear,
                                leftFar,
                                LEFT,
                                Kits.DIAMOND_BOW_KNIGHT),
                        this.duellist(
                                7,
                                ModEntities.advanced(),
                                leftFar,
                                leftNear,
                                RIGHT,
                                Kits.IRON_AND_DIAMOND.hotbar(chargedCrossbow())),
                        this.duellist(
                                8,
                                ModEntities.advanced(),
                                rightNear,
                                rightFar,
                                RIGHT,
                                Kits.IRON_AND_DIAMOND_CHEST.holding(Items.BOW)),
                        this.duellist(
                                9,
                                ModEntities.basic(),
                                rightFar,
                                rightNear,
                                LEFT,
                                Kits.IRON.hotbar(chargedCrossbow()).offhand(Items.SHIELD)),
                        this.duellist(
                                10,
                                ModEntities.legendary(),
                                solo,
                                flankLeft,
                                RIGHT,
                                Kits.DIAMOND.holding(Items.BOW)),
                        this.duellist(
                                11,
                                ModEntities.advanced(),
                                flankLeft,
                                solo,
                                LEFT,
                                Kits.MOSTLY_DIAMOND.holding(Items.BOW).offhand(Items.SHIELD)),
                        this.duellist(
                                12,
                                ModEntities.basic(),
                                flankRight,
                                solo,
                                FORWARD_LEFT,
                                Kits.IRON.hotbar(chargedCrossbow())));
        this.spectate(
                lookingAt(arena.at(-22.0D, 4.0D, 8.5D), arena.at(0.0D, 0.0D, 1.0D)),
                level -> riders.forEach(rider -> rider.mount(level, COMBAT_FLIGHT_TICKS)));
        this.gallery.settle();
        this.gallery.waitForHands();
        this.fight(
                riders,
                _ -> {
                    exchange(riders.get(0), riders.get(1));
                    exchange(riders.get(2), riders.get(3));
                    exchange(riders.get(4), riders.get(5));
                    shootAt(riders.get(6), riders.get(4), 0.4D, false);
                });
        this.capture(COMBAT_SPECTATOR);
    }

    private Rider duellist(
            final int bot,
            final EntityType<MagicCarpetEntity> tier,
            final Vec3 position,
            final Vec3 opponent,
            final Input input,
            final GalleryKit kit) {
        return new Rider(
                this.bots.get(bot % this.bots.size()),
                tier,
                lookingAt(position, opponent),
                input,
                kit);
    }

    private void fight(final List<Rider> riders, final Consumer<ServerPlayer> volley) {
        this.gallery.onServer(
                _ -> {
                    riders.forEach(Rider::steer);
                    riders.stream()
                            .map(Rider::player)
                            .filter(player -> player.getMainHandItem().is(Items.BOW))
                            .forEach(player -> player.startUsingItem(InteractionHand.MAIN_HAND));
                });
        this.gallery.context().waitTicks(COMBAT_FLIGHT_TICKS - ARROW_FLIGHT_TICKS);
        this.gallery.onServer(volley);
        this.gallery.context().waitTicks(ARROW_FLIGHT_TICKS);
    }

    private static void exchange(final Rider first, final Rider second) {
        shootAt(first, second, 0.6D, false);
        shootAt(second, first, 0.6D, true);
    }

    private static void shootAt(
            final Rider shooter, final Rider target, final double rise, final boolean spectral) {
        shoot(
                shooter.player(),
                eyes(shooter.player(), 0.0D),
                eyes(target.player(), rise),
                spectral);
    }

    private static void shoot(
            final ServerPlayer shooter, final Vec3 from, final Vec3 to, final boolean spectral) {
        final Vec3 nock = from.add(to.subtract(from).normalize().scale(ARROW_NOCK_DISTANCE));
        ClientGameTestScenes.shootArrow(shooter.level(), shooter, nock, to, ARROW_SPEED, spectral);
    }

    private static Vec3 eyes(final ServerPlayer player, final double rise) {
        return player.position().add(0.0D, EYE_HEIGHT + rise, 0.0D);
    }

    private static GalleryView lookingAt(final Vec3 from, final Vec3 to) {
        return new GalleryView(
                from, GalleryView.yawTowards(from, to), GalleryView.pitchTowards(from, to));
    }

    private void spectate(final GalleryView view, final Consumer<ServerLevel> stage) {
        this.gallery.onServer(
                viewer -> {
                    this.clearScene(viewer, view);
                    viewer.setGameMode(GameType.SPECTATOR);
                    view.place(viewer);
                    stage.accept(viewer.level());
                });
        this.gallery.look(view, CameraType.FIRST_PERSON);
    }

    /** Films the viewer from behind, reaching the hero view after {@code ticks} of flight. */
    private void flyViewer(
            final GalleryView hero,
            final EntityType<MagicCarpetEntity> tier,
            final GalleryKit kit,
            final List<Rider> riders,
            final int ticks,
            final Runnable flight) {
        final ClientGameTestContext context = this.gallery.context();
        final GalleryView start =
                this.gallery
                        .server()
                        .computeOnServer(
                                server -> {
                                    final ServerPlayer viewer = this.gallery.viewer(server);
                                    this.clearScene(viewer, hero);
                                    viewer.setGameMode(GameType.SURVIVAL);
                                    kit.equip(viewer);
                                    final GalleryView from =
                                            takeOff(viewer.level(), tier, hero, FORWARD, ticks);
                                    mount(viewer, tier, from);
                                    riders.forEach(rider -> rider.mount(viewer.level(), ticks));
                                    return from;
                                });
        context.waitFor(
                client ->
                        client.player.getVehicle() instanceof MagicCarpetEntity carpet
                                && carpet.position().closerThan(start.position(), NEAR_BLOCKS),
                SYNC_TIMEOUT_TICKS);
        this.gallery.look(start, CameraType.THIRD_PERSON_BACK);
        this.gallery.settle();
        this.gallery.waitForHands();
        context.getInput().holdKey(options -> options.keyUp);
        try {
            ClientGameTestWaits.waitForServer(
                    context,
                    this.gallery.server(),
                    server -> this.gallery.viewer(server).getLastClientInput().forward(),
                    SYNC_TIMEOUT_TICKS,
                    "the forward key reaches the server");
            flight.run();
        } finally {
            context.getInput().releaseKey(options -> options.keyUp);
        }
    }

    private void clearScene(final ServerPlayer viewer, final GalleryView view) {
        viewer.stopRiding();
        this.gallery.clearScene(viewer.level(), view.position());
        viewer.level()
                .getEntitiesOfClass(
                        MagicCarpetEntity.class,
                        new AABB(view.position(), view.position()).inflate(SCENE_RADIUS))
                .forEach(Entity::discard);
    }

    /** Gives the viewer its vitals back, which the flight may have changed. */
    private void freshen(final GalleryKit kit) {
        this.gallery.onServer(viewer -> kit.vitals().apply(viewer));
        this.gallery
                .context()
                .waitFor(
                        client ->
                                Math.abs(client.player.getHealth() - kit.vitals().health()) < 0.1F
                                        && client.player.getFoodData().getFoodLevel()
                                                == kit.vitals().food()
                                        && client.player.experienceLevel == kit.vitals().level(),
                        SYNC_TIMEOUT_TICKS);
    }

    private void capture(final String shot) {
        this.gallery.clearHud();
        this.gallery.capture(shot);
    }

    /** Fails the picture when a rider is cut off by its edge or too small to recognise. */
    private void requireVisible(final String shot, final int expected) {
        this.gallery
                .context()
                .runOnClient(
                        client -> {
                            int riders = 0;
                            for (AbstractClientPlayer player : client.level.players()) {
                                if (player == client.player
                                        || !(player.getVehicle() instanceof MagicCarpetEntity)) {
                                    continue;
                                }
                                double top = -1.0D;
                                double bottom = 1.0D;
                                for (Vec3 corner : corners(player.getBoundingBox())) {
                                    final Vec3 point =
                                            client.gameRenderer.projectPointToScreen(corner);
                                    ClientGameTestScenes.require(
                                            Math.abs(point.x) <= 1
                                                    && Math.abs(point.y) <= 1
                                                    && point.z >= 0
                                                    && point.z <= 1,
                                            shot + ": clipped " + player.getScoreboardName());
                                    top = Math.max(top, point.y);
                                    bottom = Math.min(bottom, point.y);
                                }
                                final int pixels =
                                        (int)
                                                ((top - bottom)
                                                        * ShowcaseStandard.SHOWCASE_HEIGHT
                                                        / 2);
                                ClientGameTestScenes.require(
                                        pixels > MIN_RIDER_HEIGHT_PX,
                                        shot + ": " + player.getScoreboardName() + " too small");
                                riders++;
                            }
                            ClientGameTestScenes.require(
                                    riders == expected, shot + ": found " + riders + " riders");
                        });
    }

    private static List<Vec3> corners(final AABB box) {
        final List<Vec3> corners = new ArrayList<>();
        for (double x : new double[] {box.minX, box.maxX}) {
            for (double y : new double[] {box.minY, box.maxY}) {
                corners.add(new Vec3(x, y, box.minZ));
                corners.add(new Vec3(x, y, box.maxZ));
            }
        }
        return corners;
    }

    /** Where a carpet has to start to reach the hero view with this input after some ticks. */
    private static GalleryView takeOff(
            final ServerLevel level,
            final EntityType<MagicCarpetEntity> type,
            final GalleryView hero,
            final Input input,
            final int ticks) {
        final CarpetTier tier =
                level.registryAccess()
                        .lookupOrThrow(CarpetTier.REGISTRY)
                        .getValueOrThrow(CarpetTier.key(EntityType.getKey(type)));
        final Vec3 target =
                CarpetMotion.targetVelocity(
                        input, hero.pitch(), (float) Math.toRadians(hero.yaw()), tier.maxSpeed());
        Vec3 velocity = Vec3.ZERO;
        Vec3 start = hero.position();
        for (int tick = 0; tick < ticks; tick++) {
            velocity = CarpetMotion.smoothVelocity(velocity, target, tier.accelerationTime());
            start = start.subtract(velocity);
        }
        return hero.movedTo(start);
    }

    private static void mount(
            final ServerPlayer player,
            final EntityType<MagicCarpetEntity> tier,
            final GalleryView start) {
        final MagicCarpetEntity carpet =
                spawnCarpet(player.level(), tier, start.position(), start.yaw());
        start.place(player);
        ClientGameTestScenes.require(
                player.startRiding(carpet), player.getScoreboardName() + " must mount " + tier);
    }

    private static MagicCarpetEntity spawnCarpet(
            final ServerLevel level,
            final EntityType<MagicCarpetEntity> tier,
            final Vec3 position,
            final float yaw) {
        final MagicCarpetEntity carpet = tier.create(level, EntitySpawnReason.COMMAND);
        carpet.snapTo(position.x, position.y, position.z, yaw, 0.0F);
        ClientGameTestScenes.require(level.addFreshEntity(carpet), "Failed to add " + tier);
        return carpet;
    }

    private static ItemStack chargedCrossbow() {
        final ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        crossbow.set(
                DataComponents.CHARGED_PROJECTILES,
                ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        return crossbow;
    }

    private record Rider(
            GalleryBot bot,
            EntityType<MagicCarpetEntity> tier,
            GalleryView hero,
            Input input,
            GalleryKit kit) {
        private ServerPlayer player() {
            return this.bot.player();
        }

        private void mount(final ServerLevel level, final int ticks) {
            this.player().setGameMode(GameType.SURVIVAL);
            this.kit.equip(this.player());
            MagicCarpetNaturalGallery.mount(
                    this.player(),
                    this.tier,
                    takeOff(level, this.tier, this.hero, this.input, ticks));
        }

        private void steer() {
            this.player().setLastClientInput(this.input);
        }
    }
}
