package io.github.brainage04.magic_carpet.client.model;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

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

    private static final int QUAD_VERTICES = 4;
    private static final int VERTEX_FLOATS = 5;
    private static final int ALPHA_SHIFT = 24;

    static final int STATION_COUNT = STATIONS.length;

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

    private static final MagicCarpetBodyMesh STRAIGHT = create(false);
    private static final MagicCarpetBodyMesh CURLED = create(true);

    /** One face. {@code ny} is only set for a face that lies along the bending surface. */
    private record Quad(
            float[] vertices,
            float nx,
            float ny,
            float nz,
            float zFrom,
            float zTo,
            int stationFrom,
            int stationTo) {
        Quad(
                final float[] vertices,
                final float nx,
                final float ny,
                final float nz,
                final float zFrom,
                final float zTo) {
            this(vertices, nx, ny, nz, zFrom, zTo, stationAt(zFrom), stationAt(zTo));
        }
    }

    private final Vector3f normal = new Vector3f();
    private final Vector3f position = new Vector3f();

    private final Quad[] quads;

    private MagicCarpetBodyMesh(final List<Quad> quads) {
        this.quads = quads.toArray(Quad[]::new);
    }

    public static MagicCarpetBodyMesh of(final boolean curls) {
        return curls ? CURLED : STRAIGHT;
    }

    /** The faces for which {@code texture} has any texel that is not fully transparent. */
    public MagicCarpetBodyMesh visibleWith(final NativeImage texture) {
        return new MagicCarpetBodyMesh(
                Arrays.stream(this.quads).filter(quad -> isVisible(quad, texture)).toList());
    }

    private static boolean isVisible(final Quad quad, final NativeImage texture) {
        float minU = 1.0F;
        float maxU = 0.0F;
        float minV = 1.0F;
        float maxV = 0.0F;
        for (int i = 0; i < quad.vertices.length; i += VERTEX_FLOATS) {
            minU = Math.min(minU, quad.vertices[i + 3]);
            maxU = Math.max(maxU, quad.vertices[i + 3]);
            minV = Math.min(minV, quad.vertices[i + 4]);
            maxV = Math.max(maxV, quad.vertices[i + 4]);
        }
        final int endX = Mth.ceil(maxU * texture.getWidth());
        final int endY = Mth.ceil(maxV * texture.getHeight());
        for (int y = Mth.floor(minV * texture.getHeight()); y < endY; y++) {
            for (int x = Mth.floor(minU * texture.getWidth()); x < endX; x++) {
                if (texture.getPixel(x, y) >>> ALPHA_SHIFT != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    public void render(
            final PoseStack.Pose pose,
            final VertexConsumer buffer,
            final MagicCarpetPose carpet,
            final int light,
            final int overlay,
            final int color) {
        final float[] stationHeights = carpet.stationHeights();
        for (final Quad quad : this.quads) {
            final float heightFrom = stationHeights[quad.stationFrom];
            final float heightTo = stationHeights[quad.stationTo];
            if (quad.ny == 0.0F) {
                pose.transformNormal(quad.nx, 0.0F, quad.nz, this.normal);
            } else {
                final float dz = quad.zTo - quad.zFrom;
                final float dh = heightTo - heightFrom;
                final float length = Mth.sqrt(dz * dz + dh * dh);
                pose.transformNormal(
                        0.0F, quad.ny * dz / length, -quad.ny * dh / length, this.normal);
            }
            final float[] vertices = quad.vertices;
            for (int i = 0; i < vertices.length; i += VERTEX_FLOATS) {
                final float z = vertices[i + 2];
                pose.pose()
                        .transformPosition(
                                vertices[i] / BLOCK_SCALE,
                                (vertices[i + 1] + (z == quad.zFrom ? heightFrom : heightTo))
                                        / BLOCK_SCALE,
                                z / BLOCK_SCALE,
                                this.position);
                buffer.addVertex(
                        this.position.x(),
                        this.position.y(),
                        this.position.z(),
                        color,
                        vertices[i + 3],
                        vertices[i + 4],
                        overlay,
                        light,
                        this.normal.x(),
                        this.normal.y(),
                        this.normal.z());
            }
        }
    }

    private static MagicCarpetBodyMesh create(final boolean curls) {
        final List<Quad> quads = new ArrayList<>();
        for (int station = 0; station < STATIONS.length - 1; station++) {
            final float from = STATIONS[station];
            final float to = STATIONS[station + 1];
            final float zFrom = MagicCarpetPose.FRONT_Z + from;
            final float zTo = MagicCarpetPose.FRONT_Z + to;
            final int segment = (int) (from / MagicCarpetPose.SEGMENT_LENGTH);
            final boolean cut = curls && segment == 0;
            final boolean inEndBorder = to <= FRONT_BORDER_END || from >= BACK_BORDER_START;
            final float half = cut ? CUT_HALF_WIDTH : HALF_WIDTH;
            final float inner = cut ? CUT_HALF_WIDTH : INNER;
            final Box slab = cut ? CUT_SLAB : SLABS[segment];
            final boolean splitAtCutStep = curls && !cut;

            if (splitAtCutStep) {
                addHorizontal(
                        quads,
                        slab,
                        EnumSide.DOWN,
                        -HALF_WIDTH,
                        -CUT_HALF_WIDTH,
                        BOTTOM,
                        zFrom,
                        zTo);
                addHorizontal(
                        quads,
                        slab,
                        EnumSide.DOWN,
                        -CUT_HALF_WIDTH,
                        CUT_HALF_WIDTH,
                        BOTTOM,
                        zFrom,
                        zTo);
                addHorizontal(
                        quads, slab, EnumSide.DOWN, CUT_HALF_WIDTH, HALF_WIDTH, BOTTOM, zFrom, zTo);
            } else {
                addHorizontal(quads, slab, EnumSide.DOWN, -half, half, BOTTOM, zFrom, zTo);
            }
            addWall(quads, slab, EnumSide.WEST, -half, BOTTOM, SLAB_TOP, zFrom, zTo);
            addWall(quads, slab, EnumSide.EAST, half, BOTTOM, SLAB_TOP, zFrom, zTo);

            if (!inEndBorder) {
                if (splitAtCutStep) {
                    addHorizontal(
                            quads,
                            slab,
                            EnumSide.UP,
                            -INNER,
                            -CUT_HALF_WIDTH,
                            SLAB_TOP,
                            zFrom,
                            zTo);
                    addHorizontal(
                            quads,
                            slab,
                            EnumSide.UP,
                            -CUT_HALF_WIDTH,
                            CUT_HALF_WIDTH,
                            SLAB_TOP,
                            zFrom,
                            zTo);
                    addHorizontal(
                            quads, slab, EnumSide.UP, CUT_HALF_WIDTH, INNER, SLAB_TOP, zFrom, zTo);
                } else {
                    addHorizontal(quads, slab, EnumSide.UP, -inner, inner, SLAB_TOP, zFrom, zTo);
                }
            }
            if (!cut) {
                final Box left = LEFT_BORDERS[segment];
                final Box right = RIGHT_BORDERS[segment];
                addHorizontal(
                        quads, left, EnumSide.UP, -HALF_WIDTH, -INNER, BORDER_TOP, zFrom, zTo);
                addHorizontal(quads, right, EnumSide.UP, INNER, HALF_WIDTH, BORDER_TOP, zFrom, zTo);
                addWall(quads, left, EnumSide.WEST, -HALF_WIDTH, SLAB_TOP, BORDER_TOP, zFrom, zTo);
                addWall(quads, right, EnumSide.EAST, HALF_WIDTH, SLAB_TOP, BORDER_TOP, zFrom, zTo);
                if (!inEndBorder) {
                    addWall(quads, left, EnumSide.EAST, -INNER, SLAB_TOP, BORDER_TOP, zFrom, zTo);
                    addWall(quads, right, EnumSide.WEST, INNER, SLAB_TOP, BORDER_TOP, zFrom, zTo);
                }
            }
            if (to <= FRONT_BORDER_END) {
                addHorizontal(
                        quads,
                        curls ? CUT_FRONT_BORDER : FRONT_BORDER,
                        EnumSide.UP,
                        -inner,
                        inner,
                        BORDER_TOP,
                        zFrom,
                        zTo);
            }
            if (from >= BACK_BORDER_START) {
                addHorizontal(
                        quads, BACK_BORDER, EnumSide.UP, -INNER, INNER, BORDER_TOP, zFrom, zTo);
            }
        }
        addEndCaps(quads, curls);
        return new MagicCarpetBodyMesh(quads);
    }

    private static void addEndCaps(final List<Quad> quads, final boolean curls) {
        final float half = curls ? CUT_HALF_WIDTH : HALF_WIDTH;
        final float inner = curls ? CUT_HALF_WIDTH : INNER;
        final float frontZ = MagicCarpetPose.FRONT_Z;
        final float backZ = MagicCarpetPose.FRONT_Z + LENGTH;
        final int lastSegment = MagicCarpetPose.SEGMENTS - 1;
        final Box frontSlab = curls ? CUT_SLAB : SLABS[0];
        final Box frontBorder = curls ? CUT_FRONT_BORDER : FRONT_BORDER;

        addCap(quads, frontSlab, EnumSide.NORTH, -half, half, BOTTOM, SLAB_TOP, frontZ);
        addCap(
                quads,
                SLABS[lastSegment],
                EnumSide.SOUTH,
                -HALF_WIDTH,
                HALF_WIDTH,
                BOTTOM,
                SLAB_TOP,
                backZ);
        addCap(quads, frontBorder, EnumSide.NORTH, -inner, inner, SLAB_TOP, BORDER_TOP, frontZ);
        addCap(quads, BACK_BORDER, EnumSide.SOUTH, -INNER, INNER, SLAB_TOP, BORDER_TOP, backZ);
        addCap(
                quads,
                frontBorder,
                EnumSide.SOUTH,
                -inner,
                inner,
                SLAB_TOP,
                BORDER_TOP,
                frontZ + FRONT_BORDER_END);
        addCap(
                quads,
                BACK_BORDER,
                EnumSide.NORTH,
                -INNER,
                INNER,
                SLAB_TOP,
                BORDER_TOP,
                frontZ + BACK_BORDER_START);
        addCap(
                quads,
                LEFT_BORDERS[lastSegment],
                EnumSide.SOUTH,
                -HALF_WIDTH,
                -INNER,
                SLAB_TOP,
                BORDER_TOP,
                backZ);
        addCap(
                quads,
                RIGHT_BORDERS[lastSegment],
                EnumSide.SOUTH,
                INNER,
                HALF_WIDTH,
                SLAB_TOP,
                BORDER_TOP,
                backZ);

        if (!curls) {
            addCap(
                    quads,
                    LEFT_BORDERS[0],
                    EnumSide.NORTH,
                    -HALF_WIDTH,
                    -INNER,
                    SLAB_TOP,
                    BORDER_TOP,
                    frontZ);
            addCap(
                    quads,
                    RIGHT_BORDERS[0],
                    EnumSide.NORTH,
                    INNER,
                    HALF_WIDTH,
                    SLAB_TOP,
                    BORDER_TOP,
                    frontZ);
            return;
        }

        final float stepZ = frontZ + MagicCarpetPose.SEGMENT_LENGTH;
        addCap(
                quads,
                SLABS[1],
                EnumSide.NORTH,
                -HALF_WIDTH,
                -CUT_HALF_WIDTH,
                BOTTOM,
                SLAB_TOP,
                stepZ);
        addCap(
                quads,
                SLABS[1],
                EnumSide.NORTH,
                CUT_HALF_WIDTH,
                HALF_WIDTH,
                BOTTOM,
                SLAB_TOP,
                stepZ);
        addCap(
                quads,
                LEFT_BORDERS[1],
                EnumSide.NORTH,
                -HALF_WIDTH,
                -INNER,
                SLAB_TOP,
                BORDER_TOP,
                stepZ);
        addCap(
                quads,
                RIGHT_BORDERS[1],
                EnumSide.NORTH,
                INNER,
                HALF_WIDTH,
                SLAB_TOP,
                BORDER_TOP,
                stepZ);
        final float borderEnd = frontZ + FRONT_BORDER_END;
        addWall(
                quads,
                frontBorder,
                EnumSide.WEST,
                -CUT_HALF_WIDTH,
                SLAB_TOP,
                BORDER_TOP,
                frontZ,
                borderEnd);
        addWall(
                quads,
                frontBorder,
                EnumSide.EAST,
                CUT_HALF_WIDTH,
                SLAB_TOP,
                BORDER_TOP,
                frontZ,
                borderEnd);
    }

    private static void addHorizontal(
            final List<Quad> quads,
            final Box box,
            final EnumSide side,
            final float x0,
            final float x1,
            final float y,
            final float zFrom,
            final float zTo) {
        final boolean up = side == EnumSide.UP;
        final float zFirst = up ? zFrom : zTo;
        final float zLast = up ? zTo : zFrom;
        final float[] vertices = new float[QUAD_VERTICES * VERTEX_FLOATS];
        putVertex(vertices, 0, box, side, x1, y, zFirst);
        putVertex(vertices, 1, box, side, x0, y, zFirst);
        putVertex(vertices, 2, box, side, x0, y, zLast);
        putVertex(vertices, 3, box, side, x1, y, zLast);
        quads.add(new Quad(vertices, 0.0F, up ? 1.0F : -1.0F, 0.0F, zFrom, zTo));
    }

    private static void addWall(
            final List<Quad> quads,
            final Box box,
            final EnumSide side,
            final float x,
            final float y0,
            final float y1,
            final float zFrom,
            final float zTo) {
        final boolean west = side == EnumSide.WEST;
        final float zFirst = west ? zFrom : zTo;
        final float zLast = west ? zTo : zFrom;
        final float[] vertices = new float[QUAD_VERTICES * VERTEX_FLOATS];
        putVertex(vertices, 0, box, side, x, y0, zFirst);
        putVertex(vertices, 1, box, side, x, y0, zLast);
        putVertex(vertices, 2, box, side, x, y1, zLast);
        putVertex(vertices, 3, box, side, x, y1, zFirst);
        quads.add(new Quad(vertices, west ? -1.0F : 1.0F, 0.0F, 0.0F, zFrom, zTo));
    }

    private static void addCap(
            final List<Quad> quads,
            final Box box,
            final EnumSide side,
            final float x0,
            final float x1,
            final float y0,
            final float y1,
            final float z) {
        final boolean north = side == EnumSide.NORTH;
        final float xFirst = north ? x1 : x0;
        final float xLast = north ? x0 : x1;
        final float[] vertices = new float[QUAD_VERTICES * VERTEX_FLOATS];
        putVertex(vertices, 0, box, side, xFirst, y0, z);
        putVertex(vertices, 1, box, side, xLast, y0, z);
        putVertex(vertices, 2, box, side, xLast, y1, z);
        putVertex(vertices, 3, box, side, xFirst, y1, z);
        quads.add(new Quad(vertices, 0.0F, 0.0F, north ? -1.0F : 1.0F, z, z));
    }

    private static void putVertex(
            final float[] vertices,
            final int index,
            final Box box,
            final EnumSide side,
            final float x,
            final float y,
            final float z) {
        final float localZ = z - box.minZ();
        final int start = index * VERTEX_FLOATS;
        vertices[start] = x;
        vertices[start + 1] = y;
        vertices[start + 2] = z;
        vertices[start + 3] = box.u(side, x, localZ) / TEXTURE_WIDTH;
        vertices[start + 4] = box.v(side, y, localZ) / TEXTURE_HEIGHT;
    }

    private static int stationAt(final float z) {
        final int station = Arrays.binarySearch(STATIONS, z - MagicCarpetPose.FRONT_Z);
        if (station < 0) {
            throw new IllegalArgumentException("no vertex ring at " + z);
        }
        return station;
    }

    /** The height of every vertex ring, from those of the segment joints. */
    static void setStationHeights(final float[] heights, final float[] stationHeights) {
        for (int station = 0; station < STATIONS.length; station++) {
            stationHeights[station] = heightAt(heights, STATIONS[station]);
        }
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
