package io.github.brainage04.magic_carpet.stats;

import io.github.brainage04.magic_carpet.MagicCarpet;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.Stats;

public final class ModStats {
    public static final Identifier FLY_ONE_CM =
            Identifier.fromNamespaceAndPath(MagicCarpet.MOD_ID, "fly_one_cm");

    private static boolean initialized;

    private ModStats() {}

    public static void initialize(final Consumer<Identifier> registrar) {
        if (initialized) {
            return;
        }
        initialized = true;
        registrar.accept(FLY_ONE_CM);
    }

    public static void registerFormatter() {
        Stats.CUSTOM.get(FLY_ONE_CM, StatFormatter.DISTANCE);
    }

    public static Stat<Identifier> flyOneCm() {
        return Stats.CUSTOM.get(FLY_ONE_CM, StatFormatter.DISTANCE);
    }
}
