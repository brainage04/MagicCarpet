package io.github.brainage04.magic_carpet.neoforge.client;

import io.github.brainage04.magic_carpet.MagicCarpet;
import io.github.brainage04.magic_carpet.client.ServerSupport;
import io.github.brainage04.magic_carpet.client.renderer.MagicCarpetEntityRenderer;
import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.item.ModItems;
import java.util.List;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(value = MagicCarpet.MOD_ID, dist = Dist.CLIENT)
public final class MagicCarpetNeoForgeClient {
    public MagicCarpetNeoForgeClient(final IEventBus modBus) {
        modBus.addListener(this::registerRenderers);
        modBus.addListener(this::registerLayers);
        modBus.addListener(MagicCarpetNeoForgeClient::addCreativeItems);
    }

    private void registerRenderers(final EntityRenderersEvent.RegisterRenderers event) {
        for (EntityType<MagicCarpetEntity> type :
                List.of(ModEntities.basic(), ModEntities.advanced(), ModEntities.legendary())) {
            event.registerEntityRenderer(
                    type, context -> new MagicCarpetEntityRenderer(context, type));
        }
    }

    private void registerLayers(final EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int shape = 0; shape < MagicCarpetEntityRenderer.MODEL_LAYERS.size(); shape++) {
            final int layerShape = shape;
            event.registerLayerDefinition(
                    MagicCarpetEntityRenderer.MODEL_LAYERS.get(shape),
                    () -> MagicCarpetEntityRenderer.createBodyLayer(layerShape));
        }
    }

    private static void addCreativeItems(final BuildCreativeModeTabContentsEvent event) {
        // A server without MagicCarpet gets none of its carpets offered (see ServerSupport).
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
