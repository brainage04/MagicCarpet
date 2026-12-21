package io.github.brainage04.magic_carpet.client.renderer.state;

import io.github.brainage04.magic_carpet.client.model.MagicCarpetPose;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

public class MagicCarpetEntityRenderState extends EntityRenderState {
    public float yaw;
    public float pitch;
    public float roll;

    public float speed;

    public float animationOffset;

    public int shape;
    public boolean glow;
    public int color;

    public final MagicCarpetPose pose = new MagicCarpetPose();
}
