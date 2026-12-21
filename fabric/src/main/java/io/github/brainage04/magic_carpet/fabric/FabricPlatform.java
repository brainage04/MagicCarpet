package io.github.brainage04.magic_carpet.fabric;

import io.github.brainage04.magic_carpet.MagicCarpet;
import io.github.brainage04.magic_carpet.entity.ModEntities;
import io.github.brainage04.magic_carpet.entity.custom.CarpetTier;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.item.ModItems;
import io.github.brainage04.magic_carpet.item.custom.MagicCarpetItem;
import io.github.brainage04.magic_carpet.sound.ModSounds;
import io.github.brainage04.magic_carpet.stats.ModStats;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

public final class FabricPlatform {
    public void register() {
        DynamicRegistries.registerSynced(CarpetTier.REGISTRY, CarpetTier.CODEC);

        ModSounds.initialize(
                path -> {
                    final Identifier id = id(path);
                    return Registry.registerForHolder(
                            BuiltInRegistries.SOUND_EVENT,
                            id,
                            SoundEvent.createVariableRangeEvent(id));
                });
        ModStats.initialize(id -> Registry.register(BuiltInRegistries.CUSTOM_STAT, id, id));
        ModStats.registerFormatter();

        final EntityType<MagicCarpetEntity> basic = entityType("basic_magic_carpet");
        final EntityType<MagicCarpetEntity> advanced = entityType("advanced_magic_carpet");
        final EntityType<MagicCarpetEntity> legendary = entityType("legendary_magic_carpet");
        ModEntities.register(() -> basic, () -> advanced, () -> legendary);

        final Item b = item("basic_magic_carpet", basic);
        final Item a = item("advanced_magic_carpet", advanced);
        final Item l = item("legendary_magic_carpet", legendary);
        ModItems.register(() -> b, () -> a, () -> l);
    }

    private static EntityType<MagicCarpetEntity> entityType(final String path) {
        return Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id(path),
                ModEntities.builder().build(ResourceKey.create(Registries.ENTITY_TYPE, id(path))));
    }

    private static Item item(final String path, final EntityType<MagicCarpetEntity> type) {
        return Registry.register(
                BuiltInRegistries.ITEM,
                id(path),
                new MagicCarpetItem(
                        () -> type,
                        new Item.Properties()
                                .stacksTo(1)
                                .setId(ResourceKey.create(Registries.ITEM, id(path)))));
    }

    private static Identifier id(final String path) {
        return Identifier.fromNamespaceAndPath(MagicCarpet.MOD_ID, path);
    }
}
