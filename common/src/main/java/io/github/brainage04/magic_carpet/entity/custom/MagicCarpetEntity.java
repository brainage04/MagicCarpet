package io.github.brainage04.magic_carpet.entity.custom;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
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
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

public class MagicCarpetEntity extends VehicleEntity {
    private static final double REST_SPEED_SQR = 1.0E-6;

    static final double HALF_LENGTH = 1.0;

    static final double HALF_WIDTH = 0.75;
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

    public float prevFlightTime;

    /** The ticks this carpet has flown, each counted by its share of the top speed. */
    public float flightTime;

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
    public boolean canBeCollidedWith(@Nullable final Entity entity) {
        return true;
    }

    @Override
    public boolean canCollideWith(final Entity entity) {
        return AbstractBoat.canVehicleCollide(this, entity);
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(this.tier().dropItem());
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
            this.playSound(SoundEvents.WOOL.placeSound().orElseThrow().value());
        }
        super.addPassenger(passenger);
    }

    @Override
    protected void removePassenger(final Entity passenger) {
        super.removePassenger(passenger);
        if (!this.isVehicle()) {
            this.playSound(SoundEvents.WOOL.stepSound().orElseThrow().value());
        }
    }

    @Override
    public void tick() {
        super.tick();

        if (this.isLocalInstanceAuthoritative()) {
            this.updateVelocity();
        }

        // Apply the blocks the carpet moved through, as boats and minecarts do: pressure plates,
        // tripwires and inside-block effects such as fire and rain.
        this.applyEffectsFromBlocks();

        if (this.level().isClientSide()) {
            this.drawnMovement = this.position().subtract(this.xo, this.yo, this.zo);
            this.updateTilt(this.drawnMovement);
            this.updateAnimationSpeed(this.drawnMovement);
            this.spawnAmbientParticles();
        }

        this.collectAdditionalPassengers();

        if (this.hasControllingPassenger()) {
            //noinspection DataFlowIssue -- hasControllingPassenger() was just checked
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
                        Math.clamp(
                                (movement.y - (cos * movement.z - sin * movement.x))
                                        / maxSpeed
                                        * MAX_TILT_PITCH,
                                -MAX_TILT_PITCH,
                                MAX_TILT_PITCH);
        final float roll =
                (float)
                        Math.clamp(
                                (sin * movement.z + cos * movement.x) / maxSpeed * MAX_TILT_ROLL,
                                -MAX_TILT_ROLL,
                                MAX_TILT_ROLL);

        final float easedPitch = Mth.lerp(MOTION_EASING, this.renderPitch, pitch);
        final float easedRoll = Mth.lerp(MOTION_EASING, this.renderRoll, roll);
        final double reach =
                CarpetMotion.tiltReach(
                        easedPitch, easedRoll, CarpetMotion.MAX_VERTICAL_SHARE * maxSpeed);
        final float share = CarpetMotion.tiltShare(reach, this.groundGap(movement, reach));
        // MC 26.4.1's Mth.approach delegates to Math.clamp, which throws IllegalArgumentException
        // on (+0.0f, -0.0f) because Float.compare(+0.0f, -0.0f) > 0 while -0.0f < +0.0f is false.
        // Adding 0.0F normalizes -0.0f (e.g. negative tilt * 0.0f ground share) to +0.0f.
        this.renderPitch =
                Mth.approach(
                                this.renderPitch + 0.0F,
                                easedPitch * share + 0.0F,
                                CarpetMotion.MAX_TILT_STEP)
                        + 0.0F;
        this.renderRoll =
                Mth.approach(
                                this.renderRoll + 0.0F,
                                easedRoll * share + 0.0F,
                                CarpetMotion.MAX_TILT_STEP)
                        + 0.0F;
    }

    /**
     * The space below the carpet, up to {@code reach} blocks: the least it has on its way during
     * the ticks it needs to level out from its largest tilt.
     */
    private double groundGap(final Vec3 movement, final double reach) {
        final double ticksToLevel = MAX_TILT_PITCH / CarpetMotion.MAX_TILT_STEP;
        final AABB path =
                this.getBoundingBox()
                        .expandTowards(movement.x * ticksToLevel, 0.0, movement.z * ticksToLevel);
        return -Shapes.collide(
                Direction.Axis.Y,
                path,
                this.level().getBlockCollisions(this, path.expandTowards(0.0, -reach, 0.0)),
                -reach);
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput view) {}

    @Override
    protected void addAdditionalSaveData(final ValueOutput view) {}

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    protected Entity.MovementEmission getMovementEmission() {
        // Boats and minecarts emit block events but never step sounds; a landing must stay silent.
        return Entity.MovementEmission.EVENTS;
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
            final boolean onGround, final BlockState onState, final BlockPos pos) {}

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
        this.move(MoverType.PLAYER, this.getDeltaMovement());
    }

    private void updateAnimationSpeed(final Vec3 movement) {
        this.prevAnimationSpeed = this.animationSpeed;
        final float target =
                (float) Math.min(movement.horizontalDistance() / this.tier().maxSpeed(), 1.0);
        this.animationSpeed += (target - this.animationSpeed) * MOTION_EASING;
        this.prevFlightTime = this.flightTime;
        this.flightTime += this.animationSpeed;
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
