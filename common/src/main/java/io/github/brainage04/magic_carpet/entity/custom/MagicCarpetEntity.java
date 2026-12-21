package io.github.brainage04.magic_carpet.entity.custom;

import io.github.brainage04.magic_carpet.stats.ModStats;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SteppedInterpolationHandler;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.monster.creaking.Creaking;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class MagicCarpetEntity extends VehicleEntity {
    private static final EntityDataAccessor<Integer> DATA_DYE_COLOR =
            SynchedEntityData.defineId(MagicCarpetEntity.class, EntityDataSerializers.INT);
    private static final int NO_DYE = 0;
    private static final int OPAQUE_WHITE = 0xFFFFFFFF;
    private static final int RGB_MASK = 0xFFFFFF;
    private static final double CENTIMETERS_PER_BLOCK = 100.0;
    private static final double REST_SPEED_SQR = 1.0E-6;

    private static final double HALF_LENGTH = 1.0;

    private static final double HALF_WIDTH = 0.75;
    private static final double SURFACE_HEIGHT = 0.1;

    private static final double MAX_TILT_PITCH = 15.0;

    private static final double MAX_TILT_ROLL = 12.0;

    private static final float IDLE_PARTICLE_CHANCE = 0.12F;
    private static final float SPEED_PARTICLE_CHANCE = 0.55F;
    private static final float PASSENGER_OFFSET = 0.4F;
    private static final float PASSENGER_HEIGHT_DIVISOR = 3.0F;
    private static final double PASSENGER_SEARCH_HORIZONTAL_EXPANSION = 0.2;
    private static final double PASSENGER_SEARCH_VERTICAL_EXPANSION = -0.01;

    /**
     * The share of the way the tilt and the ripple move towards the carpet's drawn movement each
     * tick. That movement changes in steps, once per position update from the server, because the
     * interpolation handler moves the carpet along a straight line from one update to the next
     * (SteppedInterpolationHandler.java:177-193 in 26.3). Easing keeps the tilt from snapping at
     * each step.
     */
    private static final float MOTION_EASING = 0.25F;

    private Input input = Input.EMPTY;

    public float prevRenderPitch;
    public float prevRenderRoll;
    public float renderPitch;
    public float renderRoll;

    public float prevAnimationSpeed;

    public float animationSpeed;

    private Vec3 drawnMovement = Vec3.ZERO;

    private @Nullable CarpetTier tier;

    public MagicCarpetEntity(
            final EntityType<? extends VehicleEntity> entityType, final Level world) {
        super(entityType, world);
    }

    /**
     * This carpet's tier, the {@code magic_carpet:tier} entry named like its entity type. The
     * registry is loaded once when the server starts and sent to each client as it joins, so the
     * entry never changes while the entity exists.
     */
    public CarpetTier tier() {
        if (this.tier == null) {
            this.tier =
                    this.level()
                            .registryAccess()
                            .lookupOrThrow(CarpetTier.REGISTRY)
                            .getValueOrThrow(CarpetTier.key(EntityType.getKey(this.getType())));
        }
        return this.tier;
    }

    @Override
    protected Item getDropItem() {
        return this.tier().dropItem();
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_DYE_COLOR, NO_DYE);
    }

    public void applyDyeColor(@Nullable final DyedItemColor color) {
        this.entityData.set(DATA_DYE_COLOR, color == null ? NO_DYE : ARGB.opaque(color.rgb()));
    }

    public int dyeColor() {
        return this.entityData.get(DATA_DYE_COLOR);
    }

    public int renderColor() {
        final int color = this.dyeColor();
        return color == NO_DYE ? OPAQUE_WHITE : color;
    }

    @Override
    public void destroy(final ServerLevel level, final Item dropItem) {
        this.kill(level);
        if (level.getGameRules().get(GameRules.ENTITY_DROPS)) {
            final ItemStack itemStack = new ItemStack(dropItem);
            itemStack.set(DataComponents.CUSTOM_NAME, this.getCustomName());
            if (this.dyeColor() != NO_DYE) {
                itemStack.set(
                        DataComponents.DYED_COLOR,
                        new DyedItemColor(this.dyeColor() & RGB_MASK));
            }
            this.spawnAtLocation(level, itemStack);
        }
    }

    @Override
    public boolean canBeCollidedWith(@Nullable final Entity entity) {
        return true;
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        // The rider's client does not simulate the carpet, so the carpet only moves when a move
        // packet arrives. Without a handler the packet sets its position at once, between client
        // ticks (26.3 Entity.java:2618, ClientPacketListener.java:735-743), while the rider follows
        // on its next tick: the carpet is drawn up to three ticks of flight ahead of its rider.
        return SteppedInterpolationHandler.create(this);
    }

    /** How far the client drew the carpet in its last tick, in blocks. Zero on the server. */
    public Vec3 getDrawnMovement() {
        return this.drawnMovement;
    }

    // The first rider sitting down and the last one getting off play a vanilla sound from the
    // server, as the happy ghast's harness does (HappyGhast.java:309-334 in 26.3), so every player
    // nearby hears it.
    @Override
    protected void addPassenger(final Entity passenger) {
        if (!this.isVehicle()) {
            this.playSound(SoundEvents.WOOL_PLACE);
        }
        super.addPassenger(passenger);
    }

    @Override
    protected void removePassenger(final Entity passenger) {
        super.removePassenger(passenger);
        if (!this.isVehicle()) {
            this.playSound(SoundEvents.WOOL_STEP);
        }
    }

    @Override
    public void tick() {
        super.tick();

        if (this.isLocalInstanceAuthoritative()) {
            this.updateVelocity();
        }

        if (this.level().isClientSide()) {
            this.drawnMovement = this.position().subtract(this.xo, this.yo, this.zo);
            this.updateTilt(this.drawnMovement);
            this.updateAnimationSpeed(this.drawnMovement);
            this.spawnAmbientParticles();
        }

        this.collectAdditionalPassengers();

        if (this.hasControllingPassenger()) {
            //noinspection DataFlowIssue - should be obvious why
            this.setYRot(this.getControllingPassenger().getYRot());
        }
    }

    private void updateTilt(final Vec3 movement) {
        this.prevRenderPitch = this.renderPitch;
        this.prevRenderRoll = this.renderRoll;

        final float yaw = (float) Math.toRadians(this.getYRot());
        final float sin = Mth.sin(yaw);
        final float cos = Mth.cos(yaw);

        final double maxSpeed = this.tier().maxSpeed();
        final float pitch =
                (float)
                        Mth.clamp(
                                (movement.y - (cos * movement.z - sin * movement.x))
                                        / maxSpeed
                                        * MAX_TILT_PITCH,
                                -MAX_TILT_PITCH,
                                MAX_TILT_PITCH);
        final float roll =
                (float)
                        Mth.clamp(
                                (sin * movement.z + cos * movement.x) / maxSpeed * MAX_TILT_ROLL,
                                -MAX_TILT_ROLL,
                                MAX_TILT_ROLL);

        this.renderPitch += (pitch - this.renderPitch) * MOTION_EASING;
        this.renderRoll += (roll - this.renderRoll) * MOTION_EASING;
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput view) {
        this.entityData.set(DATA_DYE_COLOR, view.getIntOr("DyeColor", NO_DYE));
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput view) {
        if (this.dyeColor() != NO_DYE) {
            view.putInt("DyeColor", this.dyeColor());
        }
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    /**
     * A landing must cost the riders nothing and stay silent, as a happy ghast's does: vanilla's
     * checkFallDamage accumulates the vehicle's fall distance and, on the ground, calls the block's
     * fallOn, which passes the fall on to every passenger (Entity.java:1584-1620 in 26.3). That
     * route is what adds to the rider's fall_one_cm statistic (Player.java:1444) and plays the fall
     * sounds (LivingEntity.java:1806-1812), so leaving it empty is the whole protection. The happy
     * ghast leaves it empty for the same reason (HappyGhast.java:167).
     */
    @Override
    protected void checkFallDamage(
            final double ya,
            final boolean onGround,
            final BlockState onState,
            final BlockPos pos) {}

    @Override
    public boolean isClientAuthoritative() {
        return false;
    }

    @Override
    protected boolean isLocalClientAuthoritative() {
        // Entity checks this separately from isClientAuthoritative on the controlling rider's
        // client.
        return false;
    }

    @Override
    public InteractionResult interact(
            final Player player, final InteractionHand hand, final Vec3 hitPos) {
        final InteractionResult actionResult = super.interact(player, hand, hitPos);
        if (actionResult != InteractionResult.PASS) {
            return actionResult;
        } else {
            return player.isSecondaryUseActive()
                            || !this.level().isClientSide() && !player.startRiding(this)
                    ? InteractionResult.PASS
                    : InteractionResult.SUCCESS;
        }
    }

    @Override
    protected boolean canAddPassenger(final Entity passenger) {
        return this.getPassengers().size() < this.getMaxPassengers();
    }

    protected int getMaxPassengers() {
        return 2;
    }

    @Override
    public @Nullable LivingEntity getControllingPassenger() {
        final List<Entity> passengers = this.getPassengers();
        for (int i = 0; i < passengers.size(); i++) {
            if (passengers.get(i) instanceof Player player) {
                return player;
            }
        }
        final Entity passenger = this.getFirstPassenger();
        if (passenger instanceof LivingEntity livingEntity) {
            return livingEntity;
        }
        return super.getControllingPassenger();
    }

    private void updateVelocity() {
        Vec3 targetVelocity = Vec3.ZERO;
        if (this.getControllingPassenger() instanceof Player player) {
            if (player instanceof ServerPlayer serverPlayer) {
                this.input = serverPlayer.getLastClientInput();
            }
            targetVelocity =
                    CarpetMotion.targetVelocity(
                            this.input,
                            player.getXRot(),
                            (float) Math.toRadians(player.getYRot()),
                            this.tier().maxSpeed());
        }

        final Vec3 currentVelocity = this.getDeltaMovement();
        if (targetVelocity.lengthSqr() == 0.0 && currentVelocity.lengthSqr() < REST_SPEED_SQR) {
            if (currentVelocity.lengthSqr() != 0.0) {
                this.setDeltaMovement(Vec3.ZERO);
            }
            return;
        }

        this.setDeltaMovement(
                CarpetMotion.smoothVelocity(
                        currentVelocity, targetVelocity, this.tier().accelerationTime()));
        final Vec3 beforeMove = this.position();
        this.move(MoverType.PLAYER, this.getDeltaMovement());
        if (this.getControllingPassenger() instanceof ServerPlayer serverPlayer) {
            final Vec3 moved = this.position().subtract(beforeMove);
            final int centimeters =
                    (int)
                            Math.round(
                                    Math.hypot(moved.x, moved.z) * CENTIMETERS_PER_BLOCK);
            if (centimeters > 0) {
                serverPlayer.awardStat(ModStats.flyOneCm(), centimeters);
            }
        }
    }

    private void updateAnimationSpeed(final Vec3 movement) {
        this.prevAnimationSpeed = this.animationSpeed;
        final float target =
                (float) Math.min(movement.horizontalDistance() / this.tier().maxSpeed(), 1.0);
        this.animationSpeed += (target - this.animationSpeed) * MOTION_EASING;
    }

    private void spawnAmbientParticles() {
        final RandomSource random = this.getRandom();
        final float speed = this.animationSpeed;
        if (random.nextFloat() >= IDLE_PARTICLE_CHANCE + SPEED_PARTICLE_CHANCE * speed) {
            return;
        }

        final float yaw = (float) Math.toRadians(this.getYRot());
        final Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        final Vec3 sideways = new Vec3(Mth.cos(yaw), 0.0, Mth.sin(yaw));

        final double along =
                random.nextFloat() < speed
                        ? -HALF_LENGTH
                        : (random.nextDouble() * 2.0 - 1.0) * HALF_LENGTH;
        final double across = (random.nextDouble() * 2.0 - 1.0) * HALF_WIDTH;

        final Vec3 position =
                this.position()
                        .add(forward.scale(along))
                        .add(sideways.scale(across))
                        .add(0.0, SURFACE_HEIGHT, 0.0);
        this.spawnAmbientParticle(random, position, forward.reverse(), speed);
    }

    private void spawnAmbientParticle(
            final RandomSource random,
            final Vec3 position,
            final Vec3 backward,
            final float speed) {
        final WeightedList<CarpetTier.Particle> particles = this.tier().particles();
        if (particles.isEmpty()) {
            return;
        }
        final CarpetTier.Particle particle = particles.getRandomOrThrow(random);
        final double trail = particle.trail() * speed;
        final Vec3 velocity = particle.velocity();
        final Vec3 spread = particle.velocitySpread();
        this.level()
                .addParticle(
                        particle.options(),
                        position.x,
                        position.y,
                        position.z,
                        backward.x * trail + velocity.x + random.nextDouble() * spread.x,
                        backward.y * trail + velocity.y + random.nextDouble() * spread.y,
                        backward.z * trail + velocity.z + random.nextDouble() * spread.z);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(
            final Entity passenger, final EntityDimensions dimensions, final float scaleFactor) {
        float offset = 0.0F;
        if (this.getPassengers().size() > 1) {
            final int i = this.getPassengers().indexOf(passenger);
            if (i == 0) {
                offset = PASSENGER_OFFSET;
            } else {
                offset = -PASSENGER_OFFSET;
            }
        }
        return new Vec3(0.0, dimensions.height() / PASSENGER_HEIGHT_DIVISOR, offset)
                .yRot(-this.getYRot() * Mth.DEG_TO_RAD);
    }

    private void collectAdditionalPassengers() {
        final List<Entity> list =
                this.level()
                        .getEntities(
                                this,
                                this.getBoundingBox()
                                        .inflate(
                                                PASSENGER_SEARCH_HORIZONTAL_EXPANSION,
                                                PASSENGER_SEARCH_VERTICAL_EXPANSION,
                                                PASSENGER_SEARCH_HORIZONTAL_EXPANSION),
                                EntitySelector.pushableBy(this));

        if (!list.isEmpty()) {
            final boolean bl =
                    !this.level().isClientSide()
                            && !(this.getControllingPassenger() instanceof Player);

            for (Entity entity : list) {
                if (bl
                        && this.getPassengers().size() < this.getMaxPassengers()
                        && !entity.isPassenger()
                        && entity.getBbWidth() < this.getBbWidth()
                        && entity instanceof LivingEntity
                        && !(entity instanceof WaterAnimal)
                        && !(entity instanceof Player)
                        && !(entity instanceof Creaking)) {
                    entity.startRiding(this);
                } else {
                    this.push(entity);
                }
            }
        }
    }
}
