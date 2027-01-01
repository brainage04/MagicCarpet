package io.github.brainage04.magic_carpet;

import io.github.brainage04.magic_carpet.client.ServerSupport;
import io.github.brainage04.magic_carpet.item.ModItems;
import io.github.brainage04.minecraftmodconventions.VanillaServerClientGameTests;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.inventory.Hotbar;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Joins a plain vanilla server, which has no MagicCarpet, and checks that none of its items can be
 * taken in creative there, alone or inside a container, with the conventions' creative-item checks.
 * Runs only under {@code :fabric:runVanillaServerClientGameTest}, which starts that server; in
 * every other client run it does nothing.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric's GameTest API is marked unstable
public final class MagicCarpetVanillaServerClientGameTest implements FabricClientGameTest {
    /** Long enough for the server to answer a packet it cannot decode by disconnecting. */
    private static final int KICK_TICKS = 60;

    @Override
    public void runTest(final ClientGameTestContext context) {
        final List<Supplier<ItemStack>> samples =
                List.of(
                        MagicCarpetVanillaServerClientGameTest::carpet,
                        () -> shulkerBox(carpet()),
                        () -> shulkerBox(bundle(carpet())));
        for (Supplier<ItemStack> sample : samples) {
            checkCreativeItem(context, sample);
            checkCreativeDrop(context, sample);
        }
    }

    private static void checkCreativeDrop(
            final ClientGameTestContext context, final Supplier<ItemStack> sample) {
        VanillaServerClientGameTests.withVanillaServer(
                context,
                test -> {
                    test.runOnClient(
                            client -> client.gameMode.handleCreativeModeItemDrop(sample.get()));
                    test.waitTicks(KICK_TICKS);
                });
    }

    private static void checkCreativeItem(
            final ClientGameTestContext context, final Supplier<ItemStack> sample) {
        VanillaServerClientGameTests.checkCreativeItems(
                context,
                VanillaServerClientGameTests.CreativeItems.of(
                                "MagicCarpet",
                                ServerSupport::serverHasMagicCarpet,
                                ServerSupport::isMagicCarpetItem,
                                sample)
                        .withExtraChecks(
                                MagicCarpetVanillaServerClientGameTest
                                        ::verifyVanillaContainerIsKept));
    }

    private static void verifyVanillaContainerIsKept(final Minecraft client) {
        final ItemStack box = shulkerBox(new ItemStack(Items.STONE));
        client.player.getInventory().setItem(0, box);
        final Hotbar hotbar = new Hotbar();
        hotbar.storeFrom(client.player.getInventory(), client.level.registryAccess());
        client.player.getInventory().setItem(0, ItemStack.EMPTY);
        final ItemStack restored = hotbar.load(client.level.registryAccess()).getFirst();
        if (!ItemStack.isSameItemSameComponents(box, restored)) {
            throw new AssertionError("A saved box of stone must load unchanged, got " + restored);
        }
    }

    private static ItemStack carpet() {
        return new ItemStack(ModItems.basic());
    }

    private static ItemStack shulkerBox(final ItemStack content) {
        final ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(content)));
        return box;
    }

    private static ItemStack bundle(final ItemStack content) {
        final ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(
                DataComponents.BUNDLE_CONTENTS,
                BundleContents.EMPTY.copyWithContents(Stream.of(content)));
        return bundle;
    }
}
