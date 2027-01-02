package io.github.brainage04.magic_carpet.fabric;

import io.github.brainage04.magic_carpet.client.ServerSupport;
import io.github.brainage04.magic_carpet.client.renderer.MagicCarpetEntityRenderer;
import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.item.ModItems;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;

public final class MagicCarpetFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        for (EntityType<MagicCarpetEntity> type :
                List.of(ModEntities.basic(), ModEntities.advanced(), ModEntities.legendary())) {
            Registry.register(
                    BuiltInClientRegistries.ENTITY_RENDERER,
                    BuiltInRegistries.ENTITY_TYPE.getKey(type),
                    (EntityRendererProvider<MagicCarpetEntity>)
                            context -> new MagicCarpetEntityRenderer(context, type));
        }
        for (int shape = 0; shape < MagicCarpetEntityRenderer.MODEL_LAYERS.size(); shape++) {
            final int layerShape = shape;
            ModelLayerRegistry.registerModelLayer(
                    MagicCarpetEntityRenderer.MODEL_LAYERS.get(shape),
                    () -> MagicCarpetEntityRenderer.createBodyLayer(layerShape));
        }
        CreativeModeTabEvents.modifyOutputEvent(
                        ResourceKey.create(
                                Registries.CREATIVE_MODE_TAB,
                                Identifier.withDefaultNamespace("tools_and_utilities")))
                .register(
                        e -> {
                            // A server without MagicCarpet gets none of its carpets offered (see
                            // ServerSupport).
                            if (!ServerSupport.serverHasMagicCarpet()) {
                                return;
                            }
                            e.accept(ModItems.basic());
                            e.accept(ModItems.advanced());
                            e.accept(ModItems.legendary());
                        });
    }
}
