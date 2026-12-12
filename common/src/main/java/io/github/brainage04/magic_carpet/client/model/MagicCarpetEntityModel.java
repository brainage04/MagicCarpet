package io.github.brainage04.magic_carpet.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.brainage04.magic_carpet.client.renderer.state.MagicCarpetEntityRenderState;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/**
 * Tassels, curled corners, and segment pose for a magic carpet. The carpet body itself is drawn as
 * a single continuous surface by {@link MagicCarpetBodyMesh} so segment joints cannot open seams or
 * Z-fight.
 *
 * <p>The texture layout (96x48 texture units) is shared with {@code
 * tools/generate_carpet_assets.py}, which paints the textures and item models; change both
 * together.
 */
public class MagicCarpetEntityModel extends EntityModel<MagicCarpetEntityRenderState> {
    public static final int TEXTURE_WIDTH = 96;
    public static final int TEXTURE_HEIGHT = 48;

    private static final float BLOCK_SCALE = MagicCarpetPose.BLOCK_SCALE;
    private static final float[] TASSEL_X = {-6.0F, -3.0F, 0.0F, 3.0F, 6.0F};
    private static final float TASSEL_DROOP = 0.6F;
    private static final float CURL_PITCH = 0.9F;
    private static final float CURL_ROLL = 0.5F;

    private static final int TRIM_TEXTURE_V = 40;
    private static final int TASSEL_TEXTURE_U = 44;
    private static final int CURL_TEXTURE_U = 68;
    private static final int CURL_LIP_TEXTURE_V = 5;
    private static final float TASSEL_HALF_THICKNESS = 0.5F;
    private static final float TASSEL_LENGTH = 3.0F;
    private static final float CURL_WIDTH = 4.0F;
    private static final float CURL_FLAP_DEPTH = 3.0F;
    private static final float CURL_LIP_FRONT_Z = -5.0F;
    private static final float CURL_LIP_HEIGHT = 2.0F;
    private static final float CURL_LIP_DEPTH = 2.0F;
    private static final float CURL_SIDE_OFFSET = 8.0F;

    private static final float SPEED_CALM_REDUCTION = MagicCarpetPose.SPEED_CALM_REDUCTION;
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

    /**
     * The curl flap abuts the roll's back face at {@code z = -3}; omitting {@code NORTH} avoids
     * coplanar Z-fighting under {@code RenderPipelines.ENTITY_CUTOUT} (RenderPipelines.java:507 in
     * 26.3).
     */
    private static final Set<Direction> CURL_FLAP_SIDES = without(Direction.NORTH);

    private final ModelPart carpet;
    private final ModelPart[] segments = new ModelPart[MagicCarpetPose.SEGMENTS];
    private final ModelPart[] frontTassels;
    private final ModelPart[] backTassels;
    private final ModelPart[] curls;

    public MagicCarpetEntityModel(final ModelPart root) {
        super(root);
        this.carpet = root.getChild("carpet");
        for (int i = 0; i < MagicCarpetPose.SEGMENTS; i++) {
            this.segments[i] = this.carpet.getChild(segmentName(i));
        }

        final ModelPart front = this.segments[0];
        final ModelPart back = this.segments[MagicCarpetPose.SEGMENTS - 1];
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

        for (int i = 0; i < MagicCarpetPose.SEGMENTS; i++) {
            final boolean first = i == 0;
            final boolean last = i == MagicCarpetPose.SEGMENTS - 1;
            final boolean cutCorners = first && curls;

            final PartDefinition segment =
                    carpet.addOrReplaceChild(
                            segmentName(i),
                            CubeListBuilder.create(),
                            PartPose.offset(
                                    0.0F,
                                    1.0F,
                                    MagicCarpetPose.FRONT_Z + MagicCarpetPose.SEGMENT_LENGTH * i));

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
                            PartPose.offset(
                                    TASSEL_X[t],
                                    -TASSEL_HALF_THICKNESS,
                                    MagicCarpetPose.SEGMENT_LENGTH));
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
        final float innerX = side < 0 ? -CURL_WIDTH : 0.0F;
        segment.addOrReplaceChild(
                name,
                CubeListBuilder.create()
                        .mirror(side > 0)
                        .texOffs(CURL_TEXTURE_U, 0)
                        .addBox(
                                innerX,
                                -1.0F,
                                -CURL_FLAP_DEPTH,
                                CURL_WIDTH,
                                1.0F,
                                CURL_FLAP_DEPTH,
                                CURL_FLAP_SIDES)
                        .texOffs(CURL_TEXTURE_U, CURL_LIP_TEXTURE_V)
                        .addBox(
                                innerX,
                                -1.0F,
                                CURL_LIP_FRONT_Z,
                                CURL_WIDTH,
                                CURL_LIP_HEIGHT,
                                CURL_LIP_DEPTH),
                PartPose.offsetAndRotation(
                        CURL_SIDE_OFFSET * side,
                        0.0F,
                        MagicCarpetPose.SEGMENT_LENGTH,
                        CURL_PITCH,
                        0.0F,
                        CURL_ROLL * side));
    }

    private static Set<Direction> without(final Direction... hidden) {
        final Set<Direction> sides = EnumSet.allOf(Direction.class);
        sides.removeAll(EnumSet.copyOf(List.of(hidden)));
        return sides;
    }

    private static String segmentName(final int index) {
        return "segment_" + index;
    }

    private static String tasselName(final String end, final int index) {
        return end + "_tassel_" + index;
    }

    /**
     * Applies the same hover, sway, and baseline offset to {@code matrices} that {@link #setupAnim}
     * applies to the {@code carpet} and {@code segment_*} part tree.
     */
    public static void transformBody(final PoseStack matrices, final MagicCarpetPose pose) {
        matrices.translate(0.0F, pose.y() / BLOCK_SCALE, 0.0F);
        matrices.rotate(Axis.ZP, pose.zRot());
        matrices.rotate(Axis.XP, pose.xRot());
        matrices.translate(0.0F, 1.0F / BLOCK_SCALE, 0.0F);
    }

    /** Draws the continuous body surface at the pose carried by {@code carpetPose}. */
    public void renderBody(
            final PoseStack.Pose pose,
            final VertexConsumer buffer,
            final MagicCarpetPose carpetPose,
            final int light,
            final int overlay,
            final int color) {
        MagicCarpetBodyMesh.render(
                pose, buffer, carpetPose, this.curls.length > 0, light, overlay, color);
    }

    @Override
    public void setupAnim(final MagicCarpetEntityRenderState state) {
        super.setupAnim(state);

        final float time = state.ageInTicks + state.animationOffset;
        final float speed = state.speed;
        final float calm = 1.0F - SPEED_CALM_REDUCTION * speed;

        final MagicCarpetPose pose = state.pose;
        pose.set(state);
        this.carpet.y = pose.y();
        this.carpet.zRot = pose.zRot();
        this.carpet.xRot = pose.xRot();

        final float[] heights = pose.heights();
        for (int i = 0; i < MagicCarpetPose.SEGMENTS; i++) {
            final ModelPart segment = this.segments[i];
            segment.y += heights[i];
            segment.xRot =
                    (float)
                            -Math.atan2(
                                    heights[i + 1] - heights[i], MagicCarpetPose.SEGMENT_LENGTH);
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
