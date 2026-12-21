package io.github.brainage04.magic_carpet.item.custom;

import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class MagicCarpetItem extends Item {
    private static final double PLACEMENT_OBSTRUCTION_REACH = 5.0;

    private final Supplier<? extends EntityType<MagicCarpetEntity>> entityType;

    public MagicCarpetItem(
            final Supplier<? extends EntityType<MagicCarpetEntity>> entityType,
            final Properties settings) {
        super(settings);
        this.entityType = entityType;
    }

    @Override
    public InteractionResult use(final Level world, final Player user, final InteractionHand hand) {
        final ItemStack itemStack = user.getItemInHand(hand);
        final HitResult hitResult = getPlayerPOVHitResult(world, user, ClipContext.Fluid.ANY);

        if (hitResult.getType() == HitResult.Type.MISS) {
            return InteractionResult.PASS;
        } else {
            final Vec3 vec3d = user.getViewVector(1.0F);
            final List<Entity> list =
                    world.getEntities(
                            user,
                            user.getBoundingBox()
                                    .expandTowards(vec3d.scale(PLACEMENT_OBSTRUCTION_REACH))
                                    .inflate(1.0),
                            EntitySelector.CAN_BE_PICKED);

            if (!list.isEmpty()) {
                final Vec3 vec3d2 = user.getEyePosition();
                for (Entity entity : list) {
                    final AABB box = entity.getBoundingBox().inflate(entity.getPickRadius());
                    if (box.contains(vec3d2)) {
                        return InteractionResult.PASS;
                    }
                }
            }

            if (hitResult.getType() == HitResult.Type.BLOCK) {
                final MagicCarpetEntity entity =
                        this.createEntity(world, hitResult, itemStack, user);

                if (entity == null) {
                    return InteractionResult.FAIL;
                } else if (!world.noCollision(entity, entity.getBoundingBox())) {
                    return InteractionResult.FAIL;
                } else {
                    if (!world.isClientSide()) {
                        world.addFreshEntity(entity);
                        world.gameEvent(user, GameEvent.ENTITY_PLACE, hitResult.getLocation());
                        itemStack.consume(1, user);
                    }

                    user.awardStat(Stats.ITEM_USED.get(this));
                    return InteractionResult.SUCCESS;
                }
            } else {
                return InteractionResult.PASS;
            }
        }
    }

    private MagicCarpetEntity createEntity(
            final Level world,
            final HitResult hitResult,
            final ItemStack stack,
            final Player player) {
        final MagicCarpetEntity entity =
                this.entityType.get().create(world, EntitySpawnReason.SPAWN_ITEM_USE);
        if (entity == null) {
            return null;
        }
        entity.setPos(hitResult.getLocation());

        if (world instanceof ServerLevel serverWorld) {
            EntityType.createDefaultStackConfig(serverWorld, stack, player).apply(entity);
        }
        entity.applyDyeColor(stack.get(DataComponents.DYED_COLOR));

        return entity;
    }
}
