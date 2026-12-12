package io.github.brainage04.magic_carpet.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

/**
 * Draws the carpet body as one continuous surface bent at the nine joints of {@link
 * MagicCarpetPose}. Adjacent strips share exact vertex positions at every joint, leaving no cracks
 * between segments, and no two quads share a plane, avoiding Z-fighting under {@code
 * RenderPipelines.ENTITY_CUTOUT} (which sets {@code withCull(false)} at RenderPipelines.java:507 in
 * 26.3).
 *
 * <p>The 96x48 texture layout matches {@code tools/generate_carpet_assets.py}; change both
 * together.
 */
public final class MagicCarpetBodyMesh {
    private static final float TEXTURE_WIDTH = MagicCarpetEntityModel.TEXTURE_WIDTH;
    private static final float TEXTURE_HEIGHT = MagicCarpetEntityModel.TEXTURE_HEIGHT;
    private static final float BLOCK_SCALE = MagicCarpetPose.BLOCK_SCALE;

    private static final float HALF_WIDTH = 12.0F;
    private static final float BODY_WIDTH = 24.0F;
    private static final float INNER = 10.0F;
    private static final float TRIM_WIDTH = 20.0F;
    private static final float CUT_HALF_WIDTH = 8.0F;
    private static final float CUT_WIDTH = 16.0F;
    private static final float EDGE_WIDTH = 2.0F;
    private static final float BOTTOM = -1.0F;
    private static final float SLAB_TOP = 0.0F;
    private static final float BORDER_TOP = 1.0F;
    private static final float FRONT_BORDER_END = 2.0F;
    private static final float BACK_BORDER_START = 30.0F;
    private static final float LENGTH = MagicCarpetPose.SEGMENTS * MagicCarpetPose.SEGMENT_LENGTH;

    private static final float EDGE_TEXTURE_U = 56.0F;
    private static final float TRIM_TEXTURE_V = 40.0F;
    private static final float CUT_TRIM_TEXTURE_V = 43.0F;
    private static final float SEGMENT_TEXTURE_STRIDE = 5.0F;

    /**
     * Offsets along the body where vertex rings sit: the nine segment joints plus the two steps
     * where the raised front and back borders end.
     */
    private static final float[] STATIONS = {
        0.0F, 2.0F, 4.0F, 8.0F, 12.0F, 16.0F, 20.0F, 24.0F, 28.0F, 30.0F, 32.0F
    };

    private static final Box[] SLABS = createSlabs();
    private static final Box CUT_SLAB =
            new Box(
                    EDGE_TEXTURE_U,
                    TRIM_TEXTURE_V,
                    CUT_WIDTH,
                    MagicCarpetPose.SEGMENT_LENGTH,
                    -CUT_HALF_WIDTH,
                    BOTTOM,
                    MagicCarpetPose.FRONT_Z);
    private static final Box[] LEFT_BORDERS = createSideBorders(-HALF_WIDTH);
    private static final Box[] RIGHT_BORDERS = createSideBorders(INNER);
    private static final Box FRONT_BORDER =
            new Box(
                    0.0F,
                    TRIM_TEXTURE_V,
                    TRIM_WIDTH,
                    EDGE_WIDTH,
                    -INNER,
                    SLAB_TOP,
                    MagicCarpetPose.FRONT_Z);
    private static final Box CUT_FRONT_BORDER =
            new Box(
                    0.0F,
                    CUT_TRIM_TEXTURE_V,
                    CUT_WIDTH,
                    EDGE_WIDTH,
                    -CUT_HALF_WIDTH,
                    SLAB_TOP,
                    MagicCarpetPose.FRONT_Z);
    private static final Box BACK_BORDER =
            new Box(
                    0.0F,
                    TRIM_TEXTURE_V,
                    TRIM_WIDTH,
                    EDGE_WIDTH,
                    -INNER,
                    SLAB_TOP,
                    MagicCarpetPose.FRONT_Z + BACK_BORDER_START);

    private MagicCarpetBodyMesh() {}

    public static void render(
            final PoseStack.Pose pose,
            final VertexConsumer buffer,
            final MagicCarpetPose carpet,
            final boolean curls,
            final int light,
            final int overlay,
            final int color) {
        final float[] heights = carpet.heights();
        for (int station = 0; station < STATIONS.length - 1; station++) {
            final float from = STATIONS[station];
            final float to = STATIONS[station + 1];
            final float zFrom = MagicCarpetPose.FRONT_Z + from;
            final float zTo = MagicCarpetPose.FRONT_Z + to;
            final float hFrom = heightAt(heights, from);
            final float hTo = heightAt(heights, to);
            final int segment = (int) (from / MagicCarpetPose.SEGMENT_LENGTH);
            final boolean cut = curls && segment == 0;
            final boolean inEndBorder = to <= FRONT_BORDER_END || from >= BACK_BORDER_START;
            final float half = cut ? CUT_HALF_WIDTH : HALF_WIDTH;
            final float inner = cut ? CUT_HALF_WIDTH : INNER;
            final Box slab = cut ? CUT_SLAB : SLABS[segment];
            final boolean splitAtCutStep = curls && !cut;

            if (splitAtCutStep) {
                emitHorizontal(
                        pose,
                        buffer,
                        slab,
                        EnumSide.DOWN,
                        -HALF_WIDTH,
                        -CUT_HALF_WIDTH,
                        BOTTOM,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
                emitHorizontal(
                        pose,
                        buffer,
                        slab,
                        EnumSide.DOWN,
                        -CUT_HALF_WIDTH,
                        CUT_HALF_WIDTH,
                        BOTTOM,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
                emitHorizontal(
                        pose,
                        buffer,
                        slab,
                        EnumSide.DOWN,
                        CUT_HALF_WIDTH,
                        HALF_WIDTH,
                        BOTTOM,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
            } else {
                emitHorizontal(
                        pose,
                        buffer,
                        slab,
                        EnumSide.DOWN,
                        -half,
                        half,
                        BOTTOM,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
            }
            emitWall(
                    pose,
                    buffer,
                    slab,
                    EnumSide.WEST,
                    -half,
                    BOTTOM,
                    SLAB_TOP,
                    zFrom,
                    zTo,
                    hFrom,
                    hTo,
                    light,
                    overlay,
                    color);
            emitWall(
                    pose,
                    buffer,
                    slab,
                    EnumSide.EAST,
                    half,
                    BOTTOM,
                    SLAB_TOP,
                    zFrom,
                    zTo,
                    hFrom,
                    hTo,
                    light,
                    overlay,
                    color);

            if (!inEndBorder) {
                if (splitAtCutStep) {
                    emitHorizontal(
                            pose,
                            buffer,
                            slab,
                            EnumSide.UP,
                            -INNER,
                            -CUT_HALF_WIDTH,
                            SLAB_TOP,
                            zFrom,
                            zTo,
                            hFrom,
                            hTo,
                            light,
                            overlay,
                            color);
                    emitHorizontal(
                            pose,
                            buffer,
                            slab,
                            EnumSide.UP,
                            -CUT_HALF_WIDTH,
                            CUT_HALF_WIDTH,
                            SLAB_TOP,
                            zFrom,
                            zTo,
                            hFrom,
                            hTo,
                            light,
                            overlay,
                            color);
                    emitHorizontal(
                            pose,
                            buffer,
                            slab,
                            EnumSide.UP,
                            CUT_HALF_WIDTH,
                            INNER,
                            SLAB_TOP,
                            zFrom,
                            zTo,
                            hFrom,
                            hTo,
                            light,
                            overlay,
                            color);
                } else {
                    emitHorizontal(
                            pose,
                            buffer,
                            slab,
                            EnumSide.UP,
                            -inner,
                            inner,
                            SLAB_TOP,
                            zFrom,
                            zTo,
                            hFrom,
                            hTo,
                            light,
                            overlay,
                            color);
                }
            }

            if (!cut) {
                final Box left = LEFT_BORDERS[segment];
                final Box right = RIGHT_BORDERS[segment];
                emitHorizontal(
                        pose,
                        buffer,
                        left,
                        EnumSide.UP,
                        -HALF_WIDTH,
                        -INNER,
                        BORDER_TOP,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
                emitHorizontal(
                        pose,
                        buffer,
                        right,
                        EnumSide.UP,
                        INNER,
                        HALF_WIDTH,
                        BORDER_TOP,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
                emitWall(
                        pose,
                        buffer,
                        left,
                        EnumSide.WEST,
                        -HALF_WIDTH,
                        SLAB_TOP,
                        BORDER_TOP,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
                emitWall(
                        pose,
                        buffer,
                        right,
                        EnumSide.EAST,
                        HALF_WIDTH,
                        SLAB_TOP,
                        BORDER_TOP,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
                if (!inEndBorder) {
                    emitWall(
                            pose,
                            buffer,
                            left,
                            EnumSide.EAST,
                            -INNER,
                            SLAB_TOP,
                            BORDER_TOP,
                            zFrom,
                            zTo,
                            hFrom,
                            hTo,
                            light,
                            overlay,
                            color);
                    emitWall(
                            pose,
                            buffer,
                            right,
                            EnumSide.WEST,
                            INNER,
                            SLAB_TOP,
                            BORDER_TOP,
                            zFrom,
                            zTo,
                            hFrom,
                            hTo,
                            light,
                            overlay,
                            color);
                }
            }

            if (to <= FRONT_BORDER_END) {
                emitHorizontal(
                        pose,
                        buffer,
                        curls ? CUT_FRONT_BORDER : FRONT_BORDER,
                        EnumSide.UP,
                        -inner,
                        inner,
                        BORDER_TOP,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
            }
            if (from >= BACK_BORDER_START) {
                emitHorizontal(
                        pose,
                        buffer,
                        BACK_BORDER,
                        EnumSide.UP,
                        -INNER,
                        INNER,
                        BORDER_TOP,
                        zFrom,
                        zTo,
                        hFrom,
                        hTo,
                        light,
                        overlay,
                        color);
            }
        }

        emitEndCaps(pose, buffer, heights, curls, light, overlay, color);
    }

    private static void emitEndCaps(
            final PoseStack.Pose pose,
            final VertexConsumer buffer,
            final float[] heights,
            final boolean curls,
            final int light,
            final int overlay,
            final int color) {
        final float front = heights[0];
        final float back = heights[MagicCarpetPose.SEGMENTS];
        final float half = curls ? CUT_HALF_WIDTH : HALF_WIDTH;
        final float inner = curls ? CUT_HALF_WIDTH : INNER;
        final float frontZ = MagicCarpetPose.FRONT_Z;
        final float backZ = MagicCarpetPose.FRONT_Z + LENGTH;
        final int lastSegment = MagicCarpetPose.SEGMENTS - 1;
        final Box frontSlab = curls ? CUT_SLAB : SLABS[0];
        final Box backSlab = SLABS[lastSegment];
        final Box frontBorder = curls ? CUT_FRONT_BORDER : FRONT_BORDER;

        emitCap(
                pose,
                buffer,
                frontSlab,
                EnumSide.NORTH,
                -half,
                half,
                BOTTOM,
                SLAB_TOP,
                frontZ,
                front,
                light,
                overlay,
                color);
        emitCap(
                pose,
                buffer,
                backSlab,
                EnumSide.SOUTH,
                -HALF_WIDTH,
                HALF_WIDTH,
                BOTTOM,
                SLAB_TOP,
                backZ,
                back,
                light,
                overlay,
                color);
        emitCap(
                pose,
                buffer,
                frontBorder,
                EnumSide.NORTH,
                -inner,
                inner,
                SLAB_TOP,
                BORDER_TOP,
                frontZ,
                front,
                light,
                overlay,
                color);
        emitCap(
                pose,
                buffer,
                BACK_BORDER,
                EnumSide.SOUTH,
                -INNER,
                INNER,
                SLAB_TOP,
                BORDER_TOP,
                backZ,
                back,
                light,
                overlay,
                color);
        emitCap(
                pose,
                buffer,
                frontBorder,
                EnumSide.SOUTH,
                -inner,
                inner,
                SLAB_TOP,
                BORDER_TOP,
                frontZ + FRONT_BORDER_END,
                heightAt(heights, FRONT_BORDER_END),
                light,
                overlay,
                color);
        emitCap(
                pose,
                buffer,
                BACK_BORDER,
                EnumSide.NORTH,
                -INNER,
                INNER,
                SLAB_TOP,
                BORDER_TOP,
                frontZ + BACK_BORDER_START,
                heightAt(heights, BACK_BORDER_START),
                light,
                overlay,
                color);
        emitCap(
                pose,
                buffer,
                LEFT_BORDERS[lastSegment],
                EnumSide.SOUTH,
                -HALF_WIDTH,
                -INNER,
                SLAB_TOP,
                BORDER_TOP,
                backZ,
                back,
                light,
                overlay,
                color);
        emitCap(
                pose,
                buffer,
                RIGHT_BORDERS[lastSegment],
                EnumSide.SOUTH,
                INNER,
                HALF_WIDTH,
                SLAB_TOP,
                BORDER_TOP,
                backZ,
                back,
                light,
                overlay,
                color);

        if (curls) {
            final float stepZ = frontZ + MagicCarpetPose.SEGMENT_LENGTH;
            final float step = heightAt(heights, MagicCarpetPose.SEGMENT_LENGTH);
            final Box secondSlab = SLABS[1];
            emitCap(
                    pose,
                    buffer,
                    secondSlab,
                    EnumSide.NORTH,
                    -HALF_WIDTH,
                    -CUT_HALF_WIDTH,
                    BOTTOM,
                    SLAB_TOP,
                    stepZ,
                    step,
                    light,
                    overlay,
                    color);
            emitCap(
                    pose,
                    buffer,
                    secondSlab,
                    EnumSide.NORTH,
                    CUT_HALF_WIDTH,
                    HALF_WIDTH,
                    BOTTOM,
                    SLAB_TOP,
                    stepZ,
                    step,
                    light,
                    overlay,
                    color);
            emitCap(
                    pose,
                    buffer,
                    LEFT_BORDERS[1],
                    EnumSide.NORTH,
                    -HALF_WIDTH,
                    -INNER,
                    SLAB_TOP,
                    BORDER_TOP,
                    stepZ,
                    step,
                    light,
                    overlay,
                    color);
            emitCap(
                    pose,
                    buffer,
                    RIGHT_BORDERS[1],
                    EnumSide.NORTH,
                    INNER,
                    HALF_WIDTH,
                    SLAB_TOP,
                    BORDER_TOP,
                    stepZ,
                    step,
                    light,
                    overlay,
                    color);
            final float borderEnd = heightAt(heights, FRONT_BORDER_END);
            emitWall(
                    pose,
                    buffer,
                    frontBorder,
                    EnumSide.WEST,
                    -CUT_HALF_WIDTH,
                    SLAB_TOP,
                    BORDER_TOP,
                    frontZ,
                    frontZ + FRONT_BORDER_END,
                    front,
                    borderEnd,
                    light,
                    overlay,
                    color);
            emitWall(
                    pose,
                    buffer,
                    frontBorder,
                    EnumSide.EAST,
                    CUT_HALF_WIDTH,
                    SLAB_TOP,
                    BORDER_TOP,
                    frontZ,
                    frontZ + FRONT_BORDER_END,
                    front,
                    borderEnd,
                    light,
                    overlay,
                    color);
            return;
        }

        emitCap(
                pose,
                buffer,
                LEFT_BORDERS[0],
                EnumSide.NORTH,
                -HALF_WIDTH,
                -INNER,
                SLAB_TOP,
                BORDER_TOP,
                frontZ,
                front,
                light,
                overlay,
                color);
        emitCap(
                pose,
                buffer,
                RIGHT_BORDERS[0],
                EnumSide.NORTH,
                INNER,
                HALF_WIDTH,
                SLAB_TOP,
                BORDER_TOP,
                frontZ,
                front,
                light,
                overlay,
                color);
    }

    private static void emitHorizontal(
            final PoseStack.Pose pose,
            final VertexConsumer buffer,
            final Box box,
            final EnumSide side,
            final float x0,
            final float x1,
            final float y,
            final float zFrom,
            final float zTo,
            final float hFrom,
            final float hTo,
            final int light,
            final int overlay,
            final int color) {
        final float dz = zTo - zFrom;
        final float dh = hTo - hFrom;
        final float length = Mth.sqrt(dz * dz + dh * dh);
        final float sign = side == EnumSide.UP ? 1.0F : -1.0F;
        final float ny = sign * dz / length;
        final float nz = -sign * dh / length;
        if (side == EnumSide.UP) {
            emitVertex(
                    pose, buffer, box, side, x1, y, zFrom, hFrom, 0.0F, ny, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x0, y, zFrom, hFrom, 0.0F, ny, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x0, y, zTo, hTo, 0.0F, ny, nz, light, overlay, color);
            emitVertex(
                    pose, buffer, box, side, x1, y, zTo, hTo, 0.0F, ny, nz, light, overlay, color);
        } else {
            emitVertex(
                    pose, buffer, box, side, x1, y, zTo, hTo, 0.0F, ny, nz, light, overlay, color);
            emitVertex(
                    pose, buffer, box, side, x0, y, zTo, hTo, 0.0F, ny, nz, light, overlay, color);
            emitVertex(
                    pose, buffer, box, side, x0, y, zFrom, hFrom, 0.0F, ny, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x1, y, zFrom, hFrom, 0.0F, ny, nz, light, overlay,
                    color);
        }
    }

    private static void emitWall(
            final PoseStack.Pose pose,
            final VertexConsumer buffer,
            final Box box,
            final EnumSide side,
            final float x,
            final float y0,
            final float y1,
            final float zFrom,
            final float zTo,
            final float hFrom,
            final float hTo,
            final int light,
            final int overlay,
            final int color) {
        final float nx = side == EnumSide.WEST ? -1.0F : 1.0F;
        if (side == EnumSide.WEST) {
            emitVertex(
                    pose, buffer, box, side, x, y0, zFrom, hFrom, nx, 0.0F, 0.0F, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x, y0, zTo, hTo, nx, 0.0F, 0.0F, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x, y1, zTo, hTo, nx, 0.0F, 0.0F, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x, y1, zFrom, hFrom, nx, 0.0F, 0.0F, light, overlay,
                    color);
        } else {
            emitVertex(
                    pose, buffer, box, side, x, y0, zTo, hTo, nx, 0.0F, 0.0F, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x, y0, zFrom, hFrom, nx, 0.0F, 0.0F, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x, y1, zFrom, hFrom, nx, 0.0F, 0.0F, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x, y1, zTo, hTo, nx, 0.0F, 0.0F, light, overlay,
                    color);
        }
    }

    private static void emitCap(
            final PoseStack.Pose pose,
            final VertexConsumer buffer,
            final Box box,
            final EnumSide side,
            final float x0,
            final float x1,
            final float y0,
            final float y1,
            final float z,
            final float height,
            final int light,
            final int overlay,
            final int color) {
        final float nz = side == EnumSide.NORTH ? -1.0F : 1.0F;
        if (side == EnumSide.NORTH) {
            emitVertex(
                    pose, buffer, box, side, x1, y0, z, height, 0.0F, 0.0F, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x0, y0, z, height, 0.0F, 0.0F, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x0, y1, z, height, 0.0F, 0.0F, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x1, y1, z, height, 0.0F, 0.0F, nz, light, overlay,
                    color);
        } else {
            emitVertex(
                    pose, buffer, box, side, x0, y0, z, height, 0.0F, 0.0F, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x1, y0, z, height, 0.0F, 0.0F, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x1, y1, z, height, 0.0F, 0.0F, nz, light, overlay,
                    color);
            emitVertex(
                    pose, buffer, box, side, x0, y1, z, height, 0.0F, 0.0F, nz, light, overlay,
                    color);
        }
    }

    private static void emitVertex(
            final PoseStack.Pose pose,
            final VertexConsumer buffer,
            final Box box,
            final EnumSide side,
            final float x,
            final float y,
            final float z,
            final float height,
            final float nx,
            final float ny,
            final float nz,
            final int light,
            final int overlay,
            final int color) {
        final float localZ = z - box.minZ();
        buffer.addVertex(pose, x / BLOCK_SCALE, (y + height) / BLOCK_SCALE, z / BLOCK_SCALE)
                .setColor(color)
                .setUv(
                        box.u(side, x, localZ) / TEXTURE_WIDTH,
                        box.v(side, y, localZ) / TEXTURE_HEIGHT)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    private static float heightAt(final float[] heights, final float offset) {
        final int segment = (int) (offset / MagicCarpetPose.SEGMENT_LENGTH);
        if (segment >= MagicCarpetPose.SEGMENTS) {
            return heights[MagicCarpetPose.SEGMENTS];
        }
        final float along =
                (offset - segment * MagicCarpetPose.SEGMENT_LENGTH)
                        / MagicCarpetPose.SEGMENT_LENGTH;
        return Mth.lerp(along, heights[segment], heights[segment + 1]);
    }

    private static Box[] createSlabs() {
        final Box[] boxes = new Box[MagicCarpetPose.SEGMENTS];
        for (int i = 0; i < boxes.length; i++) {
            boxes[i] =
                    new Box(
                            0.0F,
                            SEGMENT_TEXTURE_STRIDE * i,
                            BODY_WIDTH,
                            MagicCarpetPose.SEGMENT_LENGTH,
                            -HALF_WIDTH,
                            BOTTOM,
                            MagicCarpetPose.FRONT_Z + MagicCarpetPose.SEGMENT_LENGTH * i);
        }
        return boxes;
    }

    private static Box[] createSideBorders(final float minX) {
        final Box[] boxes = new Box[MagicCarpetPose.SEGMENTS];
        for (int i = 0; i < boxes.length; i++) {
            boxes[i] =
                    new Box(
                            EDGE_TEXTURE_U,
                            SEGMENT_TEXTURE_STRIDE * i,
                            EDGE_WIDTH,
                            MagicCarpetPose.SEGMENT_LENGTH,
                            minX,
                            SLAB_TOP,
                            MagicCarpetPose.FRONT_Z + MagicCarpetPose.SEGMENT_LENGTH * i);
        }
        return boxes;
    }

    private enum EnumSide {
        UP,
        DOWN,
        WEST,
        EAST,
        NORTH,
        SOUTH
    }

    /** UV mapping matching vanilla {@code ModelPart.Cube} (ModelPart.java:286-318 in 26.3). */
    private record Box(
            float texU, float texV, float width, float depth, float minX, float minY, float minZ) {
        private float u1() {
            return this.texU + this.depth;
        }

        private float u2() {
            return this.texU + this.depth + this.width;
        }

        private float u4() {
            return this.texU + this.depth + this.width + this.depth + this.width;
        }

        private float u(final EnumSide side, final float x, final float localZ) {
            return switch (side) {
                case UP -> this.u2() + (x - this.minX);
                case DOWN -> this.u1() + (x - this.minX);
                case WEST -> this.u1() - localZ;
                case EAST -> this.u2() + localZ;
                case NORTH -> this.u1() + (x - this.minX);
                case SOUTH -> this.u4() - (x - this.minX);
            };
        }

        private float v(final EnumSide side, final float y, final float localZ) {
            return switch (side) {
                case UP, DOWN -> this.texV + this.depth - localZ;
                case WEST, EAST, NORTH, SOUTH -> this.texV + this.depth + (y - this.minY);
            };
        }
    }
}
