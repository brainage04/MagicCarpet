package io.github.brainage04.magic_carpet.forge.client;

import io.github.brainage04.magic_carpet.MagicCarpet;
import io.github.brainage04.magic_carpet.client.ServerSupport;
import io.github.brainage04.magic_carpet.client.renderer.MagicCarpetEntityRenderer;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.forge.ForgePlatform;
import io.github.brainage04.magic_carpet.item.ModItems;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

@Mod.EventBusSubscriber(
        modid = MagicCarpet.MOD_ID,
        bus = Mod.EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class MagicCarpetForgeClient {
    private MagicCarpetForgeClient() {}

    @SubscribeEvent
    public static void registerRenderers(final RegisterEvent event) {
        event.register(
                ClientRegistries.ENTITY_RENDERER,
                helper -> {
                    for (final var holder : ForgePlatform.entityHolders()) {
                        final EntityRendererProvider<MagicCarpetEntity> provider =
                                context -> new MagicCarpetEntityRenderer(context, holder.get());
                        helper.register(holder.getId(), provider);
                    }
                });
    }

    @SubscribeEvent
    public static void registerLayers(final EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int shape = 0; shape < MagicCarpetEntityRenderer.MODEL_LAYERS.size(); shape++) {
            final int layerShape = shape;
            event.registerLayerDefinition(
                    MagicCarpetEntityRenderer.MODEL_LAYERS.get(shape),
                    () -> MagicCarpetEntityRenderer.createBodyLayer(layerShape));
        }
    }

    @SubscribeEvent
    public static void addCreativeItems(final BuildCreativeModeTabContentsEvent event) {
        if (!ServerSupport.serverHasMagicCarpet()) {
            return;
        }
        if (event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) {
            event.accept(ModItems.basic());
            event.accept(ModItems.advanced());
            event.accept(ModItems.legendary());
        }
    }
}
