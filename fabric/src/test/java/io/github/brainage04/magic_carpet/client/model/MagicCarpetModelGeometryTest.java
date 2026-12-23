package io.github.brainage04.magic_carpet.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.brainage04.magic_carpet.client.renderer.MagicCarpetEntityRenderer;
import io.github.brainage04.magic_carpet.client.renderer.state.MagicCarpetEntityRenderState;
import io.github.brainage04.magic_carpet.entity.custom.CarpetMotion;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Guards against the two carpet rendering defects: coplanar overlapping faces (which Z-fight
 * because {@code RenderPipelines.ENTITY_CUTOUT} disables back-face culling at
 * RenderPipelines.java:507 in 26.3) and cracks or interior walls at the segment joints when the
 * carpet ripples.
 */
class MagicCarpetModelGeometryTest {
    private static final int SHAPE_COUNT = 4;
    private static final int SEGMENTS = 8;
    private static final float SEGMENT_LENGTH = 4.0F;
    private static final float FRONT_Z = -16.0F;
    private static final float BLOCK_SCALE = 16.0F;
    private static final float CUT_HALF_WIDTH = 8.0F / BLOCK_SCALE;
    private static final float BODY_HALF_WIDTH = 12.0F / BLOCK_SCALE;
    private static final float MAX_RING_STEP = 24.0F / BLOCK_SCALE;
    private static final float EPSILON = 1.0E-4F;
    private static final float END_NORMAL_THRESHOLD = 0.5F;
    private static final List<String> TIERS = List.of("basic", "advanced", "legendary");
    private static final int DESIGN_WIDTH = 48;
    private static final int DESIGN_LENGTH = 64;
    private static final int DOTTED_BORDER = 10;
    private static final int SEGMENT_TEXELS = 8;
    private static final int SEGMENT_STRIDE = 10;
    private static final int TOP_FACE_U = 56;

    /** Rows of the big gem's middle column: its highlight, accent, trim and dark rings. */
    private static final int[] GEM_RING_ROWS = {31, 29, 27, 25};

    private static final int CURLS_AND_TASSELS = 3;
    private static final float OLD_AGE_TICKS = 5000.0F;
    private static final float MAX_SMOOTH_STEP = 0.01F;
    private static final float TEST_AGE_TICKS = 20.0F;
    private static final float TEST_SPEED = 1.0F;
    private static final float MAX_PITCH = 15.0F;
    private static final float MAX_ROLL = 12.0F;

    /** How far the idle sway and ripple alone may dip an edge, less than a texture pixel. */
    private static final float MAX_SWAY_DIP = 0.05F;

    private static final int GROUND_TEST_TICKS = 200;
    private static final int QUAD_VERTICES = 4;
    private static final float KEY_PRECISION = 1.0E4F;
    private static final int ALPHA_SHIFT = 24;
    private static final int ALPHA_MASK = 0xFF;

    @Test
    void noCoplanarOverlappingFacesInAnyShape() {
        for (int shape = 0; shape < SHAPE_COUNT; shape++) {
            for (float speed : new float[] {0.0F, TEST_SPEED}) {
                final List<Quad> quads = renderAllQuads(shape, TEST_AGE_TICKS, speed);
                final List<String> overlaps = new ArrayList<>();
                for (int a = 0; a < quads.size(); a++) {
                    for (int b = a + 1; b < quads.size(); b++) {
                        if (overlaps(quads.get(a), quads.get(b))) {
                            overlaps.add(quads.get(a).name() + " and " + quads.get(b).name());
                        }
                    }
                }
                assertTrue(
                        overlaps.isEmpty(),
                        "Shape "
                                + shape
                                + " (speed "
                                + speed
                                + ") draws "
                                + overlaps.size()
                                + " coplanar face pairs: "
                                + overlaps);
            }
        }
    }

    @Test
    void bodySurfaceMeetsCleanlyAtEveryInteriorJoint() {
        for (int shape = 0; shape < SHAPE_COUNT; shape++) {
            final boolean curls = (shape & 2) != 0;
            final List<Quad> quads = renderBodyQuads(shape, TEST_AGE_TICKS, TEST_SPEED);
            assertFalse(quads.isEmpty(), "Shape " + shape + " draws no geometry");

            for (int joint = 1; joint < SEGMENTS; joint++) {
                final float z = (FRONT_Z + SEGMENT_LENGTH * joint) / BLOCK_SCALE;
                final Set<String> before = ringAt(quads, z, true);
                final Set<String> after = ringAt(quads, z, false);
                assertTrue(
                        before.size() >= QUAD_VERTICES,
                        "Shape " + shape + " joint " + joint + " has no ring before it: " + before);
                if (curls && joint == 1) {
                    assertTrue(
                            after.containsAll(before),
                            "Shape "
                                    + shape
                                    + " joint 1 drops cut-segment vertices: before="
                                    + before
                                    + " after="
                                    + after);
                } else {
                    assertEquals(
                            before,
                            after,
                            "Shape "
                                    + shape
                                    + " joint "
                                    + joint
                                    + " leaves a seam: before="
                                    + before
                                    + " after="
                                    + after);
                }
                assertTrue(
                        isClosedRing(before) && isClosedRing(after),
                        "Shape " + shape + " joint " + joint + " ring is open: " + before);

                final List<Quad> endFaces = endFacesAt(quads, z);
                if (curls && joint == 1) {
                    assertFalse(
                            endFaces.isEmpty(),
                            "Shape " + shape + " draws no step where cut corners end");
                    for (Quad face : endFaces) {
                        assertTrue(
                                face.isOutsideCutSlab(),
                                "Shape "
                                        + shape
                                        + " draws an internal end face at joint 1: "
                                        + face.name());
                    }
                } else {
                    assertTrue(
                            endFaces.isEmpty(),
                            "Shape "
                                    + shape
                                    + " draws internal end faces at joint "
                                    + joint
                                    + ": "
                                    + endFaces.stream().map(Quad::name).toList());
                }
            }
        }
    }

    @Test
    void backEndSideBordersAreClosedForAllShapes() {
        final float backZ = (FRONT_Z + SEGMENTS * SEGMENT_LENGTH) / BLOCK_SCALE;
        for (int shape = 0; shape < SHAPE_COUNT; shape++) {
            final List<Quad> quads = renderBodyQuads(shape, 0.0F, 0.0F);
            final List<Quad> backCaps = endFacesAt(quads, backZ);
            boolean hasLeftBorderCap = false;
            boolean hasRightBorderCap = false;
            for (Quad cap : backCaps) {
                float minX = Float.MAX_VALUE;
                float maxX = -Float.MAX_VALUE;
                for (Vector3f point : cap.points()) {
                    minX = Math.min(minX, point.x());
                    maxX = Math.max(maxX, point.x());
                }
                if (minX <= -BODY_HALF_WIDTH + EPSILON && maxX <= -CUT_HALF_WIDTH) {
                    hasLeftBorderCap = true;
                }
                if (maxX >= BODY_HALF_WIDTH - EPSILON && minX >= CUT_HALF_WIDTH) {
                    hasRightBorderCap = true;
                }
            }
            assertTrue(
                    hasLeftBorderCap && hasRightBorderCap,
                    "Shape " + shape + " leaves back side borders open");
        }
    }

    /** A datapack can give any tier any shape, so each tier's texture must cover every part. */
    @Test
    void everyTierSamplesOpaqueTexelsInEveryShape() throws IOException {
        for (String tier : TIERS) {
            final String name = tier + "_magic_carpet.png";
            final BufferedImage texture = loadTexture(name);
            for (int shape = 0; shape < SHAPE_COUNT; shape++) {
                assertSamplesOpaqueTexels(texture, name + " in shape " + shape, shape);
            }
        }
    }

    /**
     * A carpet that has existed for minutes speeds up and slows down as smoothly as a new one: a
     * small change of speed within one frame moves no vertex far.
     */
    @Test
    void anOldCarpetDoesNotJumpWhenItsSpeedChanges() {
        final List<Quad> before = renderAllQuads(CURLS_AND_TASSELS, OLD_AGE_TICKS, 0.5F);
        final List<Quad> after = renderAllQuads(CURLS_AND_TASSELS, OLD_AGE_TICKS, 0.51F);
        assertEquals(before.size(), after.size());
        for (int i = 0; i < before.size(); i++) {
            for (int vertex = 0; vertex < QUAD_VERTICES; vertex++) {
                final float moved =
                        before.get(i).points()[vertex].distance(after.get(i).points()[vertex]);
                assertTrue(
                        moved < MAX_SMOOTH_STEP,
                        before.get(i).name() + " jumps " + moved + " blocks in one frame");
            }
        }
    }

    /**
     * A carpet that flies on or just above the ground tilts only as far as it stays on it, curls
     * included. Tassels are left out because loose threads may brush the ground.
     */
    @Test
    void aTiltedCarpetStaysAboveTheGround() {
        final MagicCarpetEntityModel model =
                new MagicCarpetEntityModel(
                        MagicCarpetEntityModel.createBodyLayer(false, true).bakeRoot());
        final MagicCarpetEntityRenderState state = new MagicCarpetEntityRenderState();
        for (float speed : new float[] {0.0F, 0.5F, 1.0F}) {
            for (float pitch : new float[] {-MAX_PITCH, 0.0F, MAX_PITCH}) {
                for (float roll : new float[] {-MAX_ROLL, 0.0F, MAX_ROLL}) {
                    for (float gap : new float[] {0.0F, 0.1F, 0.3F, 0.6F}) {
                        final float share =
                                CarpetMotion.tiltShare(
                                        CarpetMotion.tiltReach(pitch, roll, 0.0), gap);
                        state.speed = speed;
                        state.pitch = pitch * share;
                        state.roll = roll * share;
                        for (int age = 0; age < GROUND_TEST_TICKS; age++) {
                            state.ageInTicks = age;
                            state.flightTime = age * speed;
                            final float height = gap + lowestPoint(model, state);
                            assertTrue(
                                    height > -MAX_SWAY_DIP,
                                    "speed "
                                            + speed
                                            + ", pitch "
                                            + pitch
                                            + ", roll "
                                            + roll
                                            + ", gap "
                                            + gap
                                            + ", age "
                                            + age
                                            + " is drawn "
                                            + height
                                            + " above the ground");
                        }
                    }
                }
            }
        }
    }

    private static float lowestPoint(
            final MagicCarpetEntityModel model, final MagicCarpetEntityRenderState state) {
        model.setupAnim(state);
        final Recorder recorder = new Recorder();
        final PoseStack matrices = new PoseStack();
        MagicCarpetEntityRenderer.turnAndTilt(matrices, state);
        model.renderToBuffer(matrices, recorder, 0, 0, -1);
        MagicCarpetEntityModel.transformBody(matrices, state.pose);
        model.body().render(matrices.last(), recorder, state.pose, 0, 0, -1);
        float lowest = Float.MAX_VALUE;
        for (Quad quad : recorder.quads) {
            for (Vector3f point : quad.points()) {
                lowest = Math.min(lowest, point.y());
            }
        }
        return lowest;
    }

    /** The dotted inner border and all it encloses mirror left to right and front to back. */
    @Test
    void everyTiersDesignIsSymmetric() throws IOException {
        for (String tier : TIERS) {
            final BufferedImage texture = loadTexture(tier + "_magic_carpet.png");
            for (int z = DOTTED_BORDER; z < DESIGN_LENGTH - DOTTED_BORDER; z++) {
                for (int x = DOTTED_BORDER; x < DESIGN_WIDTH - DOTTED_BORDER; x++) {
                    final int colour = designTexel(texture, x, z);
                    final String at = tier + " (" + x + "," + z + ")";
                    assertEquals(
                            colour,
                            designTexel(texture, DESIGN_WIDTH - 1 - x, z),
                            at + " sideways");
                    assertEquals(
                            colour,
                            designTexel(texture, x, DESIGN_LENGTH - 1 - z),
                            at + " front to back");
                }
            }
        }
    }

    /** No motif reaches the dotted inner border or the texel beside it, where it would be cut. */
    @Test
    void noMotifTouchesTheDottedBorder() throws IOException {
        for (String tier : TIERS) {
            final BufferedImage texture = loadTexture(tier + "_magic_carpet.png");
            final Set<Integer> gemColours = new LinkedHashSet<>();
            for (int z : GEM_RING_ROWS) {
                gemColours.add(designTexel(texture, DESIGN_WIDTH / 2, z));
            }
            for (int z = DOTTED_BORDER; z < DESIGN_LENGTH - DOTTED_BORDER; z++) {
                for (int x = DOTTED_BORDER; x < DESIGN_WIDTH - DOTTED_BORDER; x++) {
                    final int edge =
                            Math.min(
                                    Math.min(x, DESIGN_WIDTH - 1 - x),
                                    Math.min(z, DESIGN_LENGTH - 1 - z));
                    assertTrue(
                            edge > DOTTED_BORDER + 1
                                    || !gemColours.contains(designTexel(texture, x, z)),
                            tier + " has a motif texel at the border at (" + x + "," + z + ")");
                }
            }
        }
    }

    /** The texel at (x, z) of the carpet's top, read from the segments' UP faces. */
    private static int designTexel(final BufferedImage texture, final int x, final int z) {
        final int segment = z / SEGMENT_TEXELS;
        final int row = SEGMENT_TEXELS - 1 - z % SEGMENT_TEXELS;
        return texture.getRGB(TOP_FACE_U + x, segment * SEGMENT_STRIDE + row);
    }

    private static void assertSamplesOpaqueTexels(
            final BufferedImage texture, final String name, final int shape) {
        final List<Quad> quads = renderAllQuads(shape, 0.0F, 0.0F);
        assertFalse(quads.isEmpty());
        for (Quad quad : quads) {
            float minU = Float.MAX_VALUE;
            float maxU = -Float.MAX_VALUE;
            float minV = Float.MAX_VALUE;
            float maxV = -Float.MAX_VALUE;
            for (int i = 0; i < QUAD_VERTICES; i++) {
                minU = Math.min(minU, quad.u()[i]);
                maxU = Math.max(maxU, quad.u()[i]);
                minV = Math.min(minV, quad.v()[i]);
                maxV = Math.max(maxV, quad.v()[i]);
            }
            final int x0 = Math.max(0, (int) Math.floor(minU * texture.getWidth()));
            final int x1 = Math.min(texture.getWidth(), (int) Math.ceil(maxU * texture.getWidth()));
            final int y0 = Math.max(0, (int) Math.floor(minV * texture.getHeight()));
            final int y1 =
                    Math.min(texture.getHeight(), (int) Math.ceil(maxV * texture.getHeight()));
            assertTrue(x1 > x0 && y1 > y0, "Degenerate UV rect on " + quad.name());
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    final int alpha = (texture.getRGB(x, y) >>> ALPHA_SHIFT) & ALPHA_MASK;
                    assertTrue(
                            alpha > 0,
                            quad.name()
                                    + " samples transparent texel ("
                                    + x
                                    + ","
                                    + y
                                    + ") of "
                                    + name);
                }
            }
        }
    }

    private static BufferedImage loadTexture(final String name) throws IOException {
        final String path = "/assets/magic_carpet/textures/entity/" + name;
        try (InputStream stream = MagicCarpetModelGeometryTest.class.getResourceAsStream(path)) {
            assertTrue(stream != null, "Missing texture resource " + path);
            return ImageIO.read(stream);
        }
    }

    private static List<Quad> renderBodyQuads(
            final int shape, final float ageInTicks, final float speed) {
        final MagicCarpetEntityModel model =
                new MagicCarpetEntityModel(
                        MagicCarpetEntityModel.createBodyLayer((shape & 1) != 0, (shape & 2) != 0)
                                .bakeRoot());
        final MagicCarpetEntityRenderState state = new MagicCarpetEntityRenderState();
        state.ageInTicks = ageInTicks;
        state.speed = speed;
        model.setupAnim(state);

        final Recorder recorder = new Recorder();
        model.body().render(new PoseStack().last(), recorder, state.pose, 0, 0, -1);
        return recorder.quads;
    }

    private static List<Quad> renderAllQuads(
            final int shape, final float ageInTicks, final float speed) {
        final MagicCarpetEntityModel model =
                new MagicCarpetEntityModel(
                        MagicCarpetEntityModel.createBodyLayer((shape & 1) != 0, (shape & 2) != 0)
                                .bakeRoot());
        final MagicCarpetEntityRenderState state = new MagicCarpetEntityRenderState();
        state.ageInTicks = ageInTicks;
        state.speed = speed;
        model.setupAnim(state);

        final Recorder recorder = new Recorder();
        final PoseStack bodyPose = new PoseStack();
        MagicCarpetEntityModel.transformBody(bodyPose, state.pose);
        model.body().render(bodyPose.last(), recorder, state.pose, 0, 0, -1);
        model.renderToBuffer(new PoseStack(), recorder, 0, 0, -1);
        return recorder.quads;
    }

    private static Set<String> ringAt(
            final List<Quad> quads, final float z, final boolean beforeJoint) {
        final Set<String> ring = new LinkedHashSet<>();
        for (Quad quad : quads) {
            if (Math.abs(quad.normal().z()) >= END_NORMAL_THRESHOLD) {
                continue;
            }
            boolean touchesJoint = false;
            boolean onRequestedSide = false;
            for (Vector3f point : quad.points()) {
                if (Math.abs(point.z() - z) <= EPSILON) {
                    touchesJoint = true;
                } else if (beforeJoint ? point.z() < z - EPSILON : point.z() > z + EPSILON) {
                    onRequestedSide = true;
                }
            }
            if (!touchesJoint || !onRequestedSide) {
                continue;
            }
            for (Vector3f point : quad.points()) {
                if (Math.abs(point.z() - z) <= EPSILON) {
                    ring.add(vertexKey(point));
                }
            }
        }
        return ring;
    }

    private static List<Quad> endFacesAt(final List<Quad> quads, final float z) {
        final List<Quad> faces = new ArrayList<>();
        for (Quad quad : quads) {
            if (Math.abs(quad.normal().z()) < END_NORMAL_THRESHOLD) {
                continue;
            }
            boolean onPlane = true;
            for (Vector3f point : quad.points()) {
                onPlane &= Math.abs(point.z() - z) <= EPSILON;
            }
            if (onPlane) {
                faces.add(quad);
            }
        }
        return faces;
    }

    private static boolean isClosedRing(final Set<String> ring) {
        final List<double[]> points = new ArrayList<>();
        double sumY = 0.0D;
        for (String key : ring) {
            final String[] parts = key.split(",");
            final double x = Double.parseDouble(parts[0]) / KEY_PRECISION;
            final double y = Double.parseDouble(parts[1]) / KEY_PRECISION;
            points.add(new double[] {x, y});
            sumY += y;
        }
        final double centerY = sumY / points.size();
        points.sort(Comparator.comparingDouble(point -> Math.atan2(point[1] - centerY, point[0])));
        for (int i = 0; i < points.size(); i++) {
            final double[] from = points.get(i);
            final double[] to = points.get((i + 1) % points.size());
            if (Math.hypot(to[0] - from[0], to[1] - from[1]) > MAX_RING_STEP + EPSILON) {
                return false;
            }
        }
        return true;
    }

    private static boolean overlaps(final Quad first, final Quad second) {
        if (Math.abs(first.normal().dot(second.normal())) < 1.0F - EPSILON) {
            return false;
        }
        for (Vector3f point : second.points()) {
            if (Math.abs(new Vector3f(point).sub(first.points()[0]).dot(first.normal()))
                    > EPSILON) {
                return false;
            }
        }
        return projectedArea(first, second) > EPSILON;
    }

    private static float projectedArea(final Quad first, final Quad second) {
        final Vector3f along = new Vector3f(first.points()[1]).sub(first.points()[0]).normalize();
        final Vector3f across = new Vector3f(first.normal()).cross(along).normalize();
        List<Vector3f> clipped = new ArrayList<>(List.of(first.points()));
        for (int edge = 0; edge < second.points().length; edge++) {
            final Vector3f from = second.points()[edge];
            final Vector3f to = second.points()[(edge + 1) % second.points().length];
            final Vector3f inward = new Vector3f(second.normal()).cross(new Vector3f(to).sub(from));
            clipped = clip(clipped, from, inward);
            if (clipped.isEmpty()) {
                return 0.0F;
            }
        }
        float area = 0.0F;
        for (int i = 0; i < clipped.size(); i++) {
            final Vector3f a = clipped.get(i);
            final Vector3f b = clipped.get((i + 1) % clipped.size());
            area += a.dot(along) * b.dot(across) - b.dot(along) * a.dot(across);
        }
        return Math.abs(area) / 2.0F;
    }

    private static List<Vector3f> clip(
            final List<Vector3f> polygon, final Vector3f point, final Vector3f inward) {
        final List<Vector3f> kept = new ArrayList<>();
        for (int i = 0; i < polygon.size(); i++) {
            final Vector3f from = polygon.get(i);
            final Vector3f to = polygon.get((i + 1) % polygon.size());
            final float fromSide = new Vector3f(from).sub(point).dot(inward);
            final float toSide = new Vector3f(to).sub(point).dot(inward);
            if (fromSide >= -EPSILON) {
                kept.add(from);
            }
            if ((fromSide > EPSILON && toSide < -EPSILON)
                    || (fromSide < -EPSILON && toSide > EPSILON)) {
                final float along = fromSide / (fromSide - toSide);
                kept.add(new Vector3f(from).lerp(to, along));
            }
        }
        return kept;
    }

    private static String vertexKey(final Vector3f point) {
        return Math.round(point.x() * KEY_PRECISION)
                + ","
                + Math.round(point.y() * KEY_PRECISION)
                + ","
                + Math.round(point.z() * KEY_PRECISION);
    }

    private record Quad(String name, Vector3f[] points, Vector3f normal, float[] u, float[] v) {
        private boolean isOutsideCutSlab() {
            float minX = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE;
            for (Vector3f point : this.points) {
                minX = Math.min(minX, point.x());
                maxX = Math.max(maxX, point.x());
            }
            return maxX <= -CUT_HALF_WIDTH + EPSILON || minX >= CUT_HALF_WIDTH - EPSILON;
        }
    }

    private static final class Recorder implements VertexConsumer {
        private final List<Quad> quads = new ArrayList<>();
        private final Vector3f[] points = new Vector3f[QUAD_VERTICES];
        private final float[] u = new float[QUAD_VERTICES];
        private final float[] v = new float[QUAD_VERTICES];
        private final Vector3f normal = new Vector3f();
        private int vertexIndex;

        @Override
        public VertexConsumer addVertex(final float x, final float y, final float z) {
            this.points[this.vertexIndex] = new Vector3f(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(
                final int red, final int green, final int blue, final int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setColor(final int color) {
            return this;
        }

        @Override
        public VertexConsumer setUv(final float uCoord, final float vCoord) {
            this.u[this.vertexIndex] = uCoord;
            this.v[this.vertexIndex] = vCoord;
            return this;
        }

        @Override
        public VertexConsumer setUv1(final int uCoord, final int vCoord) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(final int uCoord, final int vCoord) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(final float uCoord, final float vCoord) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(final float x, final float y, final float z) {
            this.normal.set(x, y, z);
            this.vertexIndex++;
            if (this.vertexIndex == QUAD_VERTICES) {
                this.quads.add(
                        new Quad(
                                "quad#" + this.quads.size(),
                                this.points.clone(),
                                new Vector3f(this.normal).normalize(),
                                this.u.clone(),
                                this.v.clone()));
                this.vertexIndex = 0;
            }
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(final float width) {
            return this;
        }
    }
}
