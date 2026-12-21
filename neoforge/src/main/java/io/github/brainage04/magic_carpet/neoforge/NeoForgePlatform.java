package io.github.brainage04.magic_carpet.neoforge;

import io.github.brainage04.magic_carpet.MagicCarpet;
import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.CarpetTier;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.item.ModItems;
import io.github.brainage04.magic_carpet.item.custom.MagicCarpetItem;
import io.github.brainage04.magic_carpet.sound.ModSounds;
import io.github.brainage04.magic_carpet.stats.ModStats;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NewDatapackRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

public final class NeoForgePlatform {
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MagicCarpet.MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, MagicCarpet.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, MagicCarpet.MOD_ID);
    private static final DeferredRegister<Identifier> STATS =
            DeferredRegister.create(Registries.CUSTOM_STAT, MagicCarpet.MOD_ID);

    public static void register(final IEventBus modBus) {
        ModSounds.initialize(
                path -> {
                    final Identifier id = Identifier.fromNamespaceAndPath(MagicCarpet.MOD_ID, path);
                    return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(id));
                });
        ModStats.initialize(id -> STATS.register(id.getPath(), () -> id));
        final var basic = entityType("basic_magic_carpet");
        final var advanced = entityType("advanced_magic_carpet");
        final var legendary = entityType("legendary_magic_carpet");
        ModEntities.register(basic, advanced, legendary);
        ModItems.register(
                item("basic_magic_carpet", basic),
                item("advanced_magic_carpet", advanced),
                item("legendary_magic_carpet", legendary));
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        SOUNDS.register(modBus);
        STATS.register(modBus);
        modBus.addListener(
                RegisterEvent.class,
                event -> {
                    if (Registries.CUSTOM_STAT.equals(event.getRegistryKey())) {
                        ModStats.registerFormatter();
                    }
                });
        modBus.addListener(NeoForgePlatform::addTierRegistry);
    }

    private static DeferredHolder<EntityType<?>, EntityType<MagicCarpetEntity>> entityType(
            final String path) {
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

    private static DeferredHolder<Item, MagicCarpetItem> item(
            final String path,
            final DeferredHolder<EntityType<?>, EntityType<MagicCarpetEntity>> type) {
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

    private static void addTierRegistry(final NewDatapackRegistryEvent event) {
        event.worldRegistry(CarpetTier.REGISTRY, CarpetTier.CODEC, CarpetTier.CODEC);
    }
}
