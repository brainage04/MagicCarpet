package io.github.brainage04.magic_carpet.forge;

import io.github.brainage04.magic_carpet.MagicCarpet;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(MagicCarpet.MOD_ID)
public final class MagicCarpetForge {
    public MagicCarpetForge(final FMLJavaModLoadingContext context) {
        ForgePlatform.register(context.getModBusGroup());
        MagicCarpet.initialize();
    }
}
