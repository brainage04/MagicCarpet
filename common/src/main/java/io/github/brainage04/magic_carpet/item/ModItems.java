package io.github.brainage04.magic_carpet.item;

import java.util.function.Supplier;
import net.minecraft.world.item.Item;

public final class ModItems {
    private static Supplier<? extends Item> basic;
    private static Supplier<? extends Item> advanced;
    private static Supplier<? extends Item> legendary;

    public static void register(
            final Supplier<? extends Item> basic,
            final Supplier<? extends Item> advanced,
            final Supplier<? extends Item> legendary) {
        ModItems.basic = basic;
        ModItems.advanced = advanced;
        ModItems.legendary = legendary;
    }

    public static Item basic() {
        return basic.get();
    }

    public static Item advanced() {
        return advanced.get();
    }

    public static Item legendary() {
        return legendary.get();
    }
}
