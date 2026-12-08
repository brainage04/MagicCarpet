package io.github.brainage04.magic_carpet;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class MagicCarpetGameTest {
    @GameTest
    public void sustainedMovement(final GameTestHelper helper) {
        MagicCarpetGameTests.sustainedMovement(helper);
    }

    @GameTest
    public void heldForwardAndJumpKeepsSpeed(final GameTestHelper helper) {
        MagicCarpetHeldKeysGameTests.heldForwardAndJumpKeepsSpeed(helper);
    }

    @GameTest
    public void passengersAndFallDamage(final GameTestHelper helper) {
        MagicCarpetGameTests.passengersAndFallDamage(helper);
    }

    @GameTest
    public void collision(final GameTestHelper helper) {
        MagicCarpetGameTests.collision(helper);
    }

    @GameTest
    public void tierData(final GameTestHelper helper) {
        MagicCarpetGameTests.tierData(helper);
    }

    @GameTest
    public void tierCodecRoundTrip(final GameTestHelper helper) {
        MagicCarpetGameTests.tierCodecRoundTrip(helper);
    }

    @GameTest
    public void crafting(final GameTestHelper helper) {
        MagicCarpetGameTests.crafting(helper);
    }

    @GameTest
    public void placement(final GameTestHelper helper) {
        MagicCarpetGameTests.placement(helper);
    }

    @GameTest
    public void persistenceAndDrops(final GameTestHelper helper) {
        MagicCarpetGameTests.persistenceAndDrops(helper);
    }

    @GameTest
    public void playerTakesControl(final GameTestHelper helper) {
        MagicCarpetGameTests.playerTakesControl(helper);
    }

    @GameTest
    public void mountRequiresAPlainUse(final GameTestHelper helper) {
        MagicCarpetGameTests.mountRequiresAPlainUse(helper);
    }

    @GameTest
    public void releasedKeysCoastToAStop(final GameTestHelper helper) {
        MagicCarpetGameTests.releasedKeysCoastToAStop(helper);
    }

    @GameTest(skyAccess = true)
    public void survivalRiderLandsWithoutFallDamage(final GameTestHelper helper) {
        MagicCarpetGameTests.survivalRiderLandsWithoutFallDamage(helper);
    }

    @GameTest(skyAccess = true)
    public void midAirDismountTakesFallDamage(final GameTestHelper helper) {
        MagicCarpetGameTests.midAirDismountTakesFallDamage(helper);
    }

    @GameTest(skyAccess = true)
    public void landingAddsNoDistanceFallenStatistic(final GameTestHelper helper) {
        MagicCarpetGameTests.landingAddsNoDistanceFallenStatistic(helper);
    }

    @GameTest(skyAccess = true)
    public void landingPlaysNoFallSound(final GameTestHelper helper) {
        MagicCarpetGameTests.landingPlaysNoFallSound(helper);
    }
}
