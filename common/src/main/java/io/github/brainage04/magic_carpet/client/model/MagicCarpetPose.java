package io.github.brainage04.magic_carpet.client.model;

import io.github.brainage04.magic_carpet.client.renderer.state.MagicCarpetEntityRenderState;
import net.minecraft.util.Mth;

/**
 * Per-frame pose of the carpet body: hover, sway, and the height of each of the nine segment
 * joints. Shared by {@link MagicCarpetEntityModel} (for tassels and curls) and {@link
 * MagicCarpetBodyMesh} (for the continuous body surface).
 */
public final class MagicCarpetPose {
    public static final int SEGMENTS = 8;
    public static final float SEGMENT_LENGTH = 4.0F;
    public static final float FRONT_Z = -16.0F;
    public static final float BLOCK_SCALE = 16.0F;
    public static final float SPEED_CALM_REDUCTION = 0.6F;

    private static final float HOVER_HEIGHT = 2.0F;
    private static final float HALF_WIDTH = 12.0F;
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

    private final float[] heights = new float[SEGMENTS + 1];
    private float y;
    private float zRot;
    private float xRot;

    public void set(final MagicCarpetEntityRenderState state) {
        final float time = state.ageInTicks + state.animationOffset;
        final float speed = state.speed;
        final float calm = 1.0F - SPEED_CALM_REDUCTION * speed;

        this.y = HOVER_HEIGHT + BOB_AMPLITUDE * Mth.sin(time * BOB_FREQUENCY) * calm;
        this.zRot = ROLL_AMPLITUDE * Mth.sin(time * ROLL_FREQUENCY) * calm;
        this.xRot = PITCH_AMPLITUDE * Mth.sin(time * PITCH_FREQUENCY + 1.0F) * calm;

        final float amplitude = RIPPLE_BASE_AMPLITUDE + RIPPLE_SPEED_AMPLITUDE * speed;
        final float ripplePhase =
                time * RIPPLE_BASE_FREQUENCY + state.flightTime * RIPPLE_SPEED_FREQUENCY;
        for (int i = 0; i <= SEGMENTS; i++) {
            final float along = (float) i / SEGMENTS;
            final float z = SEGMENT_LENGTH * i;
            this.heights[i] =
                    amplitude
                                    * (RIPPLE_FRONT_AMPLITUDE + along)
                                    * Mth.sin(z * RIPPLE_SPATIAL_FREQUENCY - ripplePhase)
                            + FLIGHT_TAIL_LIFT * speed * along * along;
        }
    }

    /**
     * How many blocks a carpet tilted by {@code pitch} and {@code roll} degrees is drawn higher, so
     * that its low edge stays above the ground it flies along.
     */
    public static float tiltLift(final float pitch, final float roll) {
        return (-FRONT_Z * Math.abs(Mth.sin(pitch * Mth.DEG_TO_RAD))
                        + HALF_WIDTH * Math.abs(Mth.sin(roll * Mth.DEG_TO_RAD)))
                / BLOCK_SCALE;
    }

    public float[] heights() {
        return this.heights;
    }

    public float y() {
        return this.y;
    }

    public float zRot() {
        return this.zRot;
    }

    public float xRot() {
        return this.xRot;
    }
}
