package io.github.brainage04.magic_carpet.entity.custom;

import net.minecraft.SharedConstants;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/** The carpet's flight arithmetic, apart from the entity so that unit tests can reach it. */
public final class CarpetMotion {
    /** The rider's pitch from which the jump key flies the carpet down at full speed. */
    public static final float DIVE_PITCH = 45.0F;

    /** The most a carpet's tilt changes in one tick, in degrees, so that it never snaps. */
    public static final float MAX_TILT_STEP = 3.75F;

    private static final double DECELERATION_TIME_MULTIPLIER = 2.0;
    private static final double SMOOTHING_REMAINDER = 0.01;
    private static final float CLIMB_PITCH = 15.0F;
    private static final float LEVEL_FLIGHT_PITCH = 30.0F;
    private static final float VERTICAL_PITCH_RANGE = 30.0F;
    static final float MAX_VERTICAL_SHARE = 0.50F;

    private CarpetMotion() {}

    /**
     * The share of the remaining way to a target speed that one tick covers, chosen so that {@code
     * seconds} of ticks cover 99 % of it.
     */
    public static double smoothingFactor(final double seconds) {
        return 1.0
                - Math.pow(SMOOTHING_REMAINDER, 1.0 / (seconds * SharedConstants.TICKS_PER_SECOND));
    }

    /**
     * One tick from {@code current} towards {@code target}. Each axis that would get slower moves
     * at half the rate, so the carpet coasts for twice its acceleration time.
     */
    public static Vec3 smoothVelocity(
            final Vec3 current, final Vec3 target, final double accelerationTime) {
        final double acceleration = smoothingFactor(accelerationTime);
        final double deceleration =
                smoothingFactor(accelerationTime * DECELERATION_TIME_MULTIPLIER);

        final double horizontal =
                target.horizontalDistanceSqr() < current.horizontalDistanceSqr()
                        ? deceleration
                        : acceleration;
        final double vertical =
                Math.abs(target.y) < Math.abs(current.y) ? deceleration : acceleration;

        return new Vec3(
                Mth.lerp(horizontal, current.x, target.x),
                Mth.lerp(vertical, current.y, target.y),
                Mth.lerp(horizontal, current.z, target.z));
    }

    /**
     * The velocity the rider's keys ask for when the rider looks at {@code pitch} and faces {@code
     * yaw} radians: {@code maxSpeed} along the movement keys, with a diagonal no faster than a
     * straight line, and {@link #verticalShare} of it up or down while the jump key is held.
     */
    public static Vec3 targetVelocity(
            final Input input, final float pitch, final float yaw, final double maxSpeed) {
        float forward = impulse(input.forward(), input.backward());
        float sideways = impulse(input.left(), input.right());
        final float length = Mth.sqrt(forward * forward + sideways * sideways);
        if (length > 1.0F) {
            forward /= length;
            sideways /= length;
        }

        final float sin = Mth.sin(yaw);
        final float cos = Mth.cos(yaw);
        return new Vec3(
                        cos * sideways - sin * forward,
                        input.jump() ? verticalShare(pitch) : 0.0,
                        sin * sideways + cos * forward)
                .scale(maxSpeed);
    }

    /**
     * The vertical speed the jump key asks for, as a share of the top speed: half up while the
     * rider looks at most 15 degrees down, half down from {@link #DIVE_PITCH}, and a straight line
     * between.
     */
    public static float verticalShare(final float pitch) {
        if (pitch >= DIVE_PITCH) {
            return -MAX_VERTICAL_SHARE;
        } else if (pitch > CLIMB_PITCH) {
            return (-pitch + LEVEL_FLIGHT_PITCH) / VERTICAL_PITCH_RANGE;
        } else {
            return MAX_VERTICAL_SHARE;
        }
    }

    /**
     * The blocks of space a carpet tilted by {@code pitch} and {@code roll} degrees needs below it:
     * enough for its lowest edge, and enough to level out by {@link #MAX_TILT_STEP} a tick before
     * it lands even when it starts to sink by {@code descent} blocks a tick at once.
     */
    public static double tiltReach(final float pitch, final float roll, final double descent) {
        final double drop =
                MagicCarpetEntity.HALF_LENGTH * Math.abs(Mth.sin(pitch * Mth.DEG_TO_RAD))
                        + MagicCarpetEntity.HALF_WIDTH * Math.abs(Mth.sin(roll * Mth.DEG_TO_RAD));
        final double ticksToLevel = Math.max(Math.abs(pitch), Math.abs(roll)) / MAX_TILT_STEP;
        return Math.max(drop, descent * ticksToLevel);
    }

    /** The share of a tilt that fits when it needs {@code reach} blocks and has {@code gap}. */
    public static float tiltShare(final double reach, final double gap) {
        return gap >= reach ? 1.0F : (float) (gap / reach);
    }

    /** The input along one axis from its two keys: 1, -1, or 0 when both or neither are held. */
    public static float impulse(final boolean positive, final boolean negative) {
        if (positive == negative) {
            return 0.0F;
        }
        return positive ? 1.0F : -1.0F;
    }
}
