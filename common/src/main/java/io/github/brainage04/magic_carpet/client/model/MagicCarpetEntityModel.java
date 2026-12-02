package io.github.brainage04.magic_carpet.client.model;

import io.github.brainage04.magic_carpet.client.renderer.state.MagicCarpetEntityRenderState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * The texture layout (96x48 texture units) is shared with {@code tools/generate_carpet_assets.py},
 * which paints the textures and item models; change both together.
 */
public class MagicCarpetEntityModel extends EntityModel<MagicCarpetEntityRenderState> {
    public static final int TEXTURE_WIDTH = 96;
    public static final int TEXTURE_HEIGHT = 48;

    private static final int SEGMENTS = 8;
    private static final float SEGMENT_LENGTH = 4.0F;
    private static final float FRONT_Z = -16.0F;
    private static final float[] TASSEL_X = {-6.0F, -3.0F, 0.0F, 3.0F, 6.0F};
    private static final float TASSEL_DROOP = 0.6F;
    private static final float CURL_PITCH = 0.9F;
    private static final float CURL_ROLL = 0.5F;

    private static final float HOVER_HEIGHT = 1.0F;

    private static final int EDGE_TEXTURE_U = 56;
    private static final int TRIM_TEXTURE_V = 40;
    private static final int CUT_TRIM_TEXTURE_V = 43;
    private static final int SEGMENT_TEXTURE_STRIDE = 5;
    private static final int TASSEL_TEXTURE_U = 44;
    private static final int CURL_TEXTURE_U = 68;
    private static final int CURL_LIP_TEXTURE_V = 5;
    private static final float CUT_HALF_WIDTH = 8.0F;
    private static final float CUT_WIDTH = 16.0F;
    private static final float BODY_HALF_WIDTH = 12.0F;
    private static final float BODY_WIDTH = 24.0F;
    private static final float RIGHT_EDGE_X = 10.0F;
    private static final float TRIM_HALF_WIDTH = 10.0F;
    private static final float TRIM_WIDTH = 20.0F;
    private static final float TASSEL_HALF_THICKNESS = 0.5F;
    private static final float TASSEL_LENGTH = 3.0F;
    private static final float CURL_SIZE = 4.0F;
    private static final float CURL_LIP_FRONT_Z = -5.0F;
    private static final float CURL_SIDE_OFFSET = 8.0F;

    private static final float SPEED_CALM_REDUCTION = 0.6F;
    private static final float BOB_AMPLITUDE = 0.5F;
    private static final float BOB_FREQUENCY = 0.1F;
    private static final float ROLL_AMPLITUDE = 0.03F;
    private static final float ROLL_FREQUENCY = 0.07F;
    private static final float PITCH_AMPLITUDE = 0.015F;
    private static final float PITCH_FREQUENCY = 0.05F;
    private static final float RIPPLE_BASE_AMPLITUDE = 0.4F;
    private static final float RIPPLE_SPEED_AMPLITUDE = 1.1F;
    private static final float RIPPLE_BASE_FREQUENCY = 0.08F;
    private static final float RIPPLE_SPEED_FREQUENCY = 0.42F;
    private static final float RIPPLE_FRONT_AMPLITUDE = 0.5F;
    private static final float RIPPLE_SPATIAL_FREQUENCY = 0.22F;
    private static final float FLIGHT_TAIL_LIFT = 1.4F;
    private static final float TASSEL_FLUTTER_BASE_AMPLITUDE = 0.12F;
    private static final float TASSEL_FLUTTER_SPEED_AMPLITUDE = 0.3F;
    private static final float TASSEL_FLUTTER_BASE_FREQUENCY = 0.12F;
    private static final float TASSEL_FLUTTER_SPEED_FREQUENCY = 0.6F;
    private static final float TASSEL_FLUTTER_PHASE_STEP = 1.3F;
    private static final float TASSEL_SWAY_AMPLITUDE = 0.12F;
    private static final float TASSEL_SWAY_FREQUENCY = 0.09F;
    private static final float TASSEL_SWAY_PHASE_STEP = 2.1F;
    private static final float BACK_TASSEL_FLIGHT_PITCH = 0.2F;
    private static final float FRONT_TASSEL_FLIGHT_PITCH = 2.2F;
    private static final float CURL_IDLE_AMPLITUDE = 0.05F;
    private static final float CURL_IDLE_FREQUENCY = 0.1F;
    private static final float CURL_SPEED_PITCH = 0.1F;

    private final ModelPart carpet;
    private final ModelPart[] segments = new ModelPart[SEGMENTS];
    private final ModelPart[] frontTassels;
    private final ModelPart[] backTassels;
    private final ModelPart[] curls;
    private final float[] heights = new float[SEGMENTS + 1];

    public MagicCarpetEntityModel(final ModelPart root) {
        super(root);
        this.carpet = root.getChild("carpet");
        for (int i = 0; i < SEGMENTS; i++) {
            this.segments[i] = this.carpet.getChild(segmentName(i));
        }

        final ModelPart front = this.segments[0];
        final ModelPart back = this.segments[SEGMENTS - 1];
        final boolean tassels = front.hasChild(tasselName("front", 0));
        this.frontTassels = new ModelPart[tassels ? TASSEL_X.length : 0];
        this.backTassels = new ModelPart[this.frontTassels.length];
        for (int i = 0; i < this.frontTassels.length; i++) {
            this.frontTassels[i] = front.getChild(tasselName("front", i));
            this.backTassels[i] = back.getChild(tasselName("back", i));
        }

        this.curls =
                front.hasChild("left_curl")
                        ? new ModelPart[] {
                            front.getChild("left_curl"), front.getChild("right_curl")
                        }
                        : new ModelPart[0];
    }

    public static LayerDefinition createBodyLayer(final boolean tassels, final boolean curls) {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition carpet =
                mesh.getRoot().addOrReplaceChild("carpet", CubeListBuilder.create(), PartPose.ZERO);

        for (int i = 0; i < SEGMENTS; i++) {
            final boolean first = i == 0;
            final boolean last = i == SEGMENTS - 1;
            final boolean cutCorners = first && curls;

            final CubeListBuilder cubes =
                    cutCorners
                            ? CubeListBuilder.create()
                                    .texOffs(EDGE_TEXTURE_U, TRIM_TEXTURE_V)
                                    .addBox(
                                            -CUT_HALF_WIDTH,
                                            -1.0F,
                                            0.0F,
                                            CUT_WIDTH,
                                            1.0F,
                                            SEGMENT_LENGTH)
                            : CubeListBuilder.create()
                                    .texOffs(0, SEGMENT_TEXTURE_STRIDE * i)
                                    .addBox(
                                            -BODY_HALF_WIDTH,
                                            -1.0F,
                                            0.0F,
                                            BODY_WIDTH,
                                            1.0F,
                                            SEGMENT_LENGTH);

            if (!cutCorners) {
                cubes.texOffs(EDGE_TEXTURE_U, SEGMENT_TEXTURE_STRIDE * i)
                        .addBox(-BODY_HALF_WIDTH, 0.0F, 0.0F, 2.0F, 1.0F, SEGMENT_LENGTH)
                        .addBox(RIGHT_EDGE_X, 0.0F, 0.0F, 2.0F, 1.0F, SEGMENT_LENGTH);
            }
            if (cutCorners) {
                cubes.texOffs(0, CUT_TRIM_TEXTURE_V)
                        .addBox(-CUT_HALF_WIDTH, 0.0F, 0.0F, CUT_WIDTH, 1.0F, 2.0F);
            } else if (first) {
                cubes.texOffs(0, TRIM_TEXTURE_V)
                        .addBox(-TRIM_HALF_WIDTH, 0.0F, 0.0F, TRIM_WIDTH, 1.0F, 2.0F);
            } else if (last) {
                cubes.texOffs(0, TRIM_TEXTURE_V)
                        .addBox(-TRIM_HALF_WIDTH, 0.0F, 2.0F, TRIM_WIDTH, 1.0F, 2.0F);
            }

            final PartDefinition segment =
                    carpet.addOrReplaceChild(
                            segmentName(i),
                            cubes,
                            PartPose.offset(0.0F, 1.0F, FRONT_Z + SEGMENT_LENGTH * i));

            if (tassels && first) {
                for (int t = 0; t < TASSEL_X.length; t++) {
                    segment.addOrReplaceChild(
                            tasselName("front", t),
                            CubeListBuilder.create()
                                    .texOffs(TASSEL_TEXTURE_U, TRIM_TEXTURE_V)
                                    .addBox(
                                            -TASSEL_HALF_THICKNESS,
                                            -TASSEL_HALF_THICKNESS,
                                            -TASSEL_LENGTH,
                                            1.0F,
                                            1.0F,
                                            TASSEL_LENGTH),
                            PartPose.offset(TASSEL_X[t], -TASSEL_HALF_THICKNESS, 0.0F));
                }
            }
            if (tassels && last) {
                for (int t = 0; t < TASSEL_X.length; t++) {
                    segment.addOrReplaceChild(
                            tasselName("back", t),
                            CubeListBuilder.create()
                                    .texOffs(TASSEL_TEXTURE_U, TRIM_TEXTURE_V)
                                    .addBox(
                                            -TASSEL_HALF_THICKNESS,
                                            -TASSEL_HALF_THICKNESS,
                                            0.0F,
                                            1.0F,
                                            1.0F,
                                            TASSEL_LENGTH),
                            PartPose.offset(TASSEL_X[t], -TASSEL_HALF_THICKNESS, SEGMENT_LENGTH));
                }
            }
            if (cutCorners) {
                addCurl(segment, "left_curl", -1.0F);
                addCurl(segment, "right_curl", 1.0F);
            }
        }

        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addCurl(final PartDefinition segment, final String name, final float side) {
        final float innerX = side < 0 ? -CURL_SIZE : 0.0F;
        segment.addOrReplaceChild(
                name,
                CubeListBuilder.create()
                        .mirror(side > 0)
                        .texOffs(CURL_TEXTURE_U, 0)
                        .addBox(innerX, -1.0F, -CURL_SIZE, CURL_SIZE, 1.0F, CURL_SIZE)
                        .texOffs(CURL_TEXTURE_U, CURL_LIP_TEXTURE_V)
                        .addBox(innerX, -1.0F, CURL_LIP_FRONT_Z, CURL_SIZE, 2.0F, 2.0F),
                PartPose.offsetAndRotation(
                        CURL_SIDE_OFFSET * side,
                        0.0F,
                        SEGMENT_LENGTH,
                        CURL_PITCH,
                        0.0F,
                        CURL_ROLL * side));
    }

    private static String segmentName(final int index) {
        return "segment_" + index;
    }

    private static String tasselName(final String end, final int index) {
        return end + "_tassel_" + index;
    }

    @Override
    public void setupAnim(final MagicCarpetEntityRenderState state) {
        super.setupAnim(state);

        final float time = state.ageInTicks + state.animationOffset;
        final float speed = state.speed;
        final float calm = 1.0F - SPEED_CALM_REDUCTION * speed;

        this.carpet.y = HOVER_HEIGHT + BOB_AMPLITUDE * Mth.sin(time * BOB_FREQUENCY) * calm;
        this.carpet.zRot = ROLL_AMPLITUDE * Mth.sin(time * ROLL_FREQUENCY) * calm;
        this.carpet.xRot = PITCH_AMPLITUDE * Mth.sin(time * PITCH_FREQUENCY + 1.0F) * calm;

        final float amplitude = RIPPLE_BASE_AMPLITUDE + RIPPLE_SPEED_AMPLITUDE * speed;
        final float frequency = RIPPLE_BASE_FREQUENCY + RIPPLE_SPEED_FREQUENCY * speed;
        for (int i = 0; i <= SEGMENTS; i++) {
            final float along = (float) i / SEGMENTS;
            final float z = SEGMENT_LENGTH * i;
            this.heights[i] =
                    amplitude
                                    * (RIPPLE_FRONT_AMPLITUDE + along)
                                    * Mth.sin(z * RIPPLE_SPATIAL_FREQUENCY - time * frequency)
                            + FLIGHT_TAIL_LIFT * speed * along * along;
        }
        for (int i = 0; i < SEGMENTS; i++) {
            final ModelPart segment = this.segments[i];
            segment.y += this.heights[i];
            segment.xRot =
                    (float) -Math.atan2(this.heights[i + 1] - this.heights[i], SEGMENT_LENGTH);
        }

        for (int i = 0; i < this.backTassels.length; i++) {
            final float flutter =
                    (TASSEL_FLUTTER_BASE_AMPLITUDE + TASSEL_FLUTTER_SPEED_AMPLITUDE * speed)
                            * Mth.sin(
                                    time
                                                    * (TASSEL_FLUTTER_BASE_FREQUENCY
                                                            + TASSEL_FLUTTER_SPEED_FREQUENCY
                                                                    * speed)
                                            + i * TASSEL_FLUTTER_PHASE_STEP);
            final float sway =
                    TASSEL_SWAY_AMPLITUDE
                            * Mth.sin(time * TASSEL_SWAY_FREQUENCY + i * TASSEL_SWAY_PHASE_STEP)
                            * calm;
            this.backTassels[i].xRot =
                    Mth.lerp(speed, TASSEL_DROOP, BACK_TASSEL_FLIGHT_PITCH) + flutter;
            this.backTassels[i].yRot = sway;
            this.frontTassels[i].xRot =
                    -(Mth.lerp(speed, TASSEL_DROOP, FRONT_TASSEL_FLIGHT_PITCH) + flutter);
            this.frontTassels[i].yRot = sway;
        }

        for (ModelPart curl : this.curls) {
            curl.xRot +=
                    CURL_IDLE_AMPLITUDE * Mth.sin(time * CURL_IDLE_FREQUENCY)
                            + CURL_SPEED_PITCH * speed;
        }
    }
}
