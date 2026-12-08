package io.github.brainage04.magic_carpet;

import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class MagicCarpetHeldKeysGameTests {
    /** Three seconds of held keys after the ramp, as a rider holds them for a few seconds. */
    private static final int HELD_KEY_TICKS = 60;

    /** The 0.5 % that the table-based cosine and rounding may move a tick's speed. */
    private static final double HELD_KEY_TOLERANCE = 0.005;

    private static final int TICKS_PER_SECOND = 20;
    private static final double NO_DRIFT = 1.0E-6;

    private MagicCarpetHeldKeysGameTests() {}

    /**
     * The carpet the way a rider holding forward and jump, with the mouse still, flies it: nothing
     * resets its position, and every tick's speed is checked. It must ramp up without overshooting
     * or dipping, then hold the tier's top speed horizontally and half of it upwards, for several
     * seconds.
     */
    public static void heldForwardAndJumpKeepsSpeed(final GameTestHelper helper) {
        checkHeldForwardAndJumpKeepsSpeed(helper);
        helper.succeed();
    }

    /** The checks of {@link #heldForwardAndJumpKeepsSpeed}, for a test that succeeds afterwards. */
    public static void checkHeldForwardAndJumpKeepsSpeed(final GameTestHelper helper) {
        final ServerPlayer rider = (ServerPlayer) helper.makeMockServerPlayer(GameType.CREATIVE);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(
                helper.getLevel().getServer(),
                connection,
                rider,
                CommonListenerCookie.createInitial(rider.getGameProfile(), false));
        try {
            for (EntityType<MagicCarpetEntity> type :
                    List.of(ModEntities.basic(), ModEntities.advanced(), ModEntities.legendary())) {
                fly(helper, rider, type);
            }
        } finally {
            rider.stopRiding();
            rider.discard();
        }
    }

    private static void fly(
            final GameTestHelper helper,
            final ServerPlayer rider,
            final EntityType<MagicCarpetEntity> type) {
        final MagicCarpetEntity carpet = type.create(helper.getLevel(), EntitySpawnReason.COMMAND);
        carpet.setPos(helper.absoluteVec(new Vec3(3, 16, 3)));
        check(helper.getLevel().addFreshEntity(carpet), "Could not add " + type + " to the level");
        check(rider.startRiding(carpet), "Rider could not mount " + type);
        rider.setYRot(0);
        rider.setXRot(0);
        rider.setLastClientInput(new Input(true, false, false, false, true, false, false));

        final double top = carpet.tier().maxSpeed();
        final int rampTicks =
                (int) Math.ceil(carpet.tier().accelerationTime() * TICKS_PER_SECOND * 2);
        double previousHorizontal = 0;
        for (int tick = 1; tick <= rampTicks + HELD_KEY_TICKS; tick++) {
            carpet.tick();
            final Vec3 velocity = carpet.getDeltaMovement();
            final double horizontal = velocity.horizontalDistance();
            final String at = type + " tick " + tick;
            check(horizontal <= top * (1 + HELD_KEY_TOLERANCE), at + " overshot");
            check(horizontal >= previousHorizontal - NO_DRIFT, at + " lost speed");
            check(Math.abs(velocity.x) <= NO_DRIFT, at + " sideways drift");
            if (tick > rampTicks) {
                check(
                        Math.abs(horizontal - top) <= top * HELD_KEY_TOLERANCE,
                        at + " horizontal: expected " + top + ", found " + horizontal);
                check(
                        Math.abs(velocity.y - top / 2) <= top * HELD_KEY_TOLERANCE,
                        at + " climb: expected " + top / 2 + ", found " + velocity.y);
            }
            previousHorizontal = horizontal;
        }
        rider.stopRiding();
        carpet.discard();
    }

    private static void check(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
