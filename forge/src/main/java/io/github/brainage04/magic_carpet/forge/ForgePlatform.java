package io.github.brainage04.magic_carpet.forge;

import io.github.brainage04.magic_carpet.MagicCarpet;
import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.CarpetTier;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.item.ModItems;
import io.github.brainage04.magic_carpet.item.custom.MagicCarpetItem;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DataPackRegistryEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ForgePlatform {
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MagicCarpet.MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MagicCarpet.MOD_ID);
    private static final RegistryObject<EntityType<MagicCarpetEntity>> BASIC_ENTITY =
            entityType("basic_magic_carpet");
    private static final RegistryObject<EntityType<MagicCarpetEntity>> ADVANCED_ENTITY =
            entityType("advanced_magic_carpet");
    private static final RegistryObject<EntityType<MagicCarpetEntity>> LEGENDARY_ENTITY =
            entityType("legendary_magic_carpet");

    private ForgePlatform() {}

    public static List<RegistryObject<EntityType<MagicCarpetEntity>>> entityHolders() {
        return List.of(BASIC_ENTITY, ADVANCED_ENTITY, LEGENDARY_ENTITY);
    }

    public static void register(final BusGroup modBusGroup) {
        ModEntities.register(BASIC_ENTITY, ADVANCED_ENTITY, LEGENDARY_ENTITY);
        ModItems.register(
                item("basic_magic_carpet", BASIC_ENTITY),
                item("advanced_magic_carpet", ADVANCED_ENTITY),
                item("legendary_magic_carpet", LEGENDARY_ENTITY));
        ENTITIES.register(modBusGroup);
        ITEMS.register(modBusGroup);
        DataPackRegistryEvent.NewRegistry.BUS.addListener(ForgePlatform::addTierRegistry);
    }

    private static RegistryObject<EntityType<MagicCarpetEntity>> entityType(final String path) {
        return ENTITIES.register(
                path,
                () ->
                        ModEntities.builder()
                                .build(
                                        ResourceKey.create(
                                                Registries.ENTITY_TYPE,
                                                Identifier.fromNamespaceAndPath(
                                                        MagicCarpet.MOD_ID, path))));
    }

    private static RegistryObject<MagicCarpetItem> item(
            final String path, final RegistryObject<EntityType<MagicCarpetEntity>> type) {
        return ITEMS.register(
                path,
                () ->
                        new MagicCarpetItem(
                                type,
                                new Item.Properties()
                                        .setId(
                                                ResourceKey.create(
                                                        Registries.ITEM,
                                                        Identifier.fromNamespaceAndPath(
                                                                MagicCarpet.MOD_ID, path)))
                                        .stacksTo(1)));
    }

    private static void addTierRegistry(final DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(CarpetTier.REGISTRY, CarpetTier.CODEC, CarpetTier.CODEC);
    }
}
