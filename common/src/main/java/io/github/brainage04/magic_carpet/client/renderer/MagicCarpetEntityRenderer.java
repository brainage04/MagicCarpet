package io.github.brainage04.magic_carpet.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.brainage04.magic_carpet.MagicCarpet;
import io.github.brainage04.magic_carpet.client.model.MagicCarpetBodyMesh;
import io.github.brainage04.magic_carpet.client.model.MagicCarpetEntityModel;
import io.github.brainage04.magic_carpet.client.renderer.state.MagicCarpetEntityRenderState;
import io.github.brainage04.magic_carpet.entity.custom.CarpetTier;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.NotNull;

/**
 * Draws every carpet tier. The texture comes from the entity type's name ({@code
 * textures/entity/<name>.png}, plus {@code <name>_glow.png} for a glowing tier); the optional parts
 * come from the tier's data, so the model of each part combination is baked once and picked per
 * carpet.
 */
public class MagicCarpetEntityRenderer
        extends EntityRenderer<MagicCarpetEntity, MagicCarpetEntityRenderState> {
    private static final float MODEL_YAW_OFFSET = 180.0F;
    private static final int ANIMATION_OFFSET_MULTIPLIER = 37;
    private static final int ANIMATION_OFFSET_PERIOD = 1000;

    /** One model layer per combination of tassels and curls, indexed by {@link #shape}. */
    public static final List<ModelLayerLocation> MODEL_LAYERS =
            List.of(
                    modelLayer("plain"),
                    modelLayer("tassels"),
                    modelLayer("curls"),
                    modelLayer("tassels_and_curls"));

    private final MagicCarpetEntityModel[] models = new MagicCarpetEntityModel[MODEL_LAYERS.size()];
    private final MagicCarpetBodyMesh[] glowingBodies =
            new MagicCarpetBodyMesh[MODEL_LAYERS.size()];
    private final RenderType renderType;
    private final RenderType emissiveRenderType;

    public MagicCarpetEntityRenderer(
            final EntityRendererProvider.Context context,
            final EntityType<MagicCarpetEntity> type) {
        super(context);
        for (int shape = 0; shape < this.models.length; shape++) {
            this.models[shape] =
                    new MagicCarpetEntityModel(context.bakeLayer(MODEL_LAYERS.get(shape)));
        }
        final Identifier name = EntityType.getKey(type);
        this.renderType = this.models[0].renderType(texture(name, ""));
        final Identifier glowTexture = texture(name, "_glow");
        this.emissiveRenderType = RenderTypes.eyes(glowTexture);
        this.loadGlowingBodies(context.getResourceManager(), glowTexture);
    }

    /** Faces without a glowing texel draw nothing, so the glowing pass leaves them out. */
    private void loadGlowingBodies(final ResourceManager resources, final Identifier glowTexture) {
        for (int shape = 0; shape < this.models.length; shape++) {
            this.glowingBodies[shape] = this.models[shape].body();
        }
        final Optional<Resource> resource = resources.getResource(glowTexture);
        if (resource.isEmpty() || isBlurred(resource.get(), glowTexture)) {
            return;
        }
        try (InputStream stream = resource.get().open();
                NativeImage image = NativeImage.read(stream)) {
            for (int shape = 0; shape < this.models.length; shape++) {
                this.glowingBodies[shape] = this.models[shape].body().visibleWith(image);
            }
        } catch (IOException e) {
            MagicCarpet.LOGGER.warn("Failed to read {}, drawing it on every face", glowTexture, e);
        }
    }

    /** Blur also shows a texel on the faces next to its own. */
    private static boolean isBlurred(final Resource resource, final Identifier texture) {
        try {
            return resource.metadata()
                    .getSection(TextureMetadataSection.TYPE)
                    .map(TextureMetadataSection::blur)
                    .orElse(TextureMetadataSection.DEFAULT_BLUR);
        } catch (IOException e) {
            MagicCarpet.LOGGER.warn("Failed to read the metadata of {}", texture, e);
            return true;
        }
    }

    /** The body layer of the shape at {@code shape} in {@link #MODEL_LAYERS}. */
    public static LayerDefinition createBodyLayer(final int shape) {
        return MagicCarpetEntityModel.createBodyLayer((shape & 1) != 0, (shape & 2) != 0);
    }

    /** The index in {@link #MODEL_LAYERS} of a tier's model. */
    public static int shape(final CarpetTier.Model model) {
        return (model.tassels() ? 1 : 0) | (model.curls() ? 2 : 0);
    }

    private static ModelLayerLocation modelLayer(final String shape) {
        return new ModelLayerLocation(
                Identifier.fromNamespaceAndPath(MagicCarpet.MOD_ID, "magic_carpet"), shape);
    }

    private static Identifier texture(final Identifier name, final String suffix) {
        return name.withPath(path -> "textures/entity/" + path + suffix + ".png");
    }

    @Override
    public void submit(
            final MagicCarpetEntityRenderState state,
            final PoseStack matrices,
            final SubmitNodeCollector queue,
            @NotNull final CameraRenderState cameraState) {
        matrices.pushPose();

        turnAndTilt(matrices, state);

        final MagicCarpetEntityModel model = this.models[state.shape];
        final MagicCarpetBodyMesh body = model.body();
        submitBody(queue, matrices, body, state, this.renderType, state.lightCoords, -1);
        submitBodyOutline(queue, matrices, body, state, this.renderType);
        queue.submitModel(
                model,
                state,
                matrices,
                this.renderType,
                state.lightCoords,
                OverlayTexture.NO_OVERLAY,
                state.outlineColor);
        if (state.glow) {
            submitBody(
                    queue,
                    matrices,
                    this.glowingBodies[state.shape],
                    state,
                    this.emissiveRenderType,
                    LightCoordsUtil.FULL_BRIGHT,
                    -1);
            queue.submitModel(
                    model,
                    state,
                    matrices,
                    this.emissiveRenderType,
                    LightCoordsUtil.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    state.outlineColor);
        }

        matrices.popPose();

        super.submit(state, matrices, queue, cameraState);
    }

    /** Turns and tilts the model around the carpet's position. */
    public static void turnAndTilt(
            final PoseStack matrices, final MagicCarpetEntityRenderState state) {
        // DO NOT CHANGE THE ORDER OF THESE STATEMENTS
        matrices.rotateDegrees(Axis.YP, MODEL_YAW_OFFSET - state.yaw);
        matrices.rotateDegrees(Axis.XP, state.pitch);
        matrices.rotateDegrees(Axis.ZP, state.roll);
    }

    private static void submitBody(
            final SubmitNodeCollector queue,
            final PoseStack matrices,
            final MagicCarpetBodyMesh body,
            final MagicCarpetEntityRenderState state,
            final RenderType type,
            final int light,
            final int color) {
        matrices.pushPose();
        MagicCarpetEntityModel.transformBody(matrices, state.pose);
        queue.submitCustomGeometry(
                matrices,
                type,
                (pose, buffer) ->
                        body.render(
                                pose, buffer, state.pose, light, OverlayTexture.NO_OVERLAY, color));
        matrices.popPose();
    }

    private static void submitBodyOutline(
            final SubmitNodeCollector queue,
            final PoseStack matrices,
            final MagicCarpetBodyMesh body,
            final MagicCarpetEntityRenderState state,
            final RenderType type) {
        if (state.outlineColor == 0) {
            return;
        }
        type.outline()
                .ifPresent(
                        outline ->
                                submitBody(
                                        queue,
                                        matrices,
                                        body,
                                        state,
                                        outline,
                                        LightCoordsUtil.FULL_BRIGHT,
                                        state.outlineColor));
    }

    @Override
    public MagicCarpetEntityRenderState createRenderState() {
        return new MagicCarpetEntityRenderState();
    }

    @Override
    public void extractRenderState(
            final MagicCarpetEntity entity,
            final MagicCarpetEntityRenderState state,
            final float tickDelta) {
        super.extractRenderState(entity, state, tickDelta);

        state.yaw = entity.getYRot(tickDelta);
        state.pitch = Mth.rotLerp(tickDelta, entity.prevRenderPitch, entity.renderPitch);
        state.roll = Mth.rotLerp(tickDelta, entity.prevRenderRoll, entity.renderRoll);
        state.speed = Mth.lerp(tickDelta, entity.prevAnimationSpeed, entity.animationSpeed);
        state.flightTime = Mth.lerp(tickDelta, entity.prevFlightTime, entity.flightTime);
        state.animationOffset =
                (entity.getId() * ANIMATION_OFFSET_MULTIPLIER) % ANIMATION_OFFSET_PERIOD;
        state.pose.set(state);
        final CarpetTier.Model model = entity.tier().model();
        state.shape = shape(model);
        state.glow = model.glow();
    }
}
