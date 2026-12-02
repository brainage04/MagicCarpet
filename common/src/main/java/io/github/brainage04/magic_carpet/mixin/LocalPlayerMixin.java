package io.github.brainage04.magic_carpet.mixin;

import io.github.brainage04.magic_carpet.client.MagicCarpetFlightSound;
import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Starts the carpet's wind for its rider where vanilla starts its riding loops. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Unique private @Nullable MagicCarpetFlightSound magic_carpet$flightSound;

    @Inject(method = "startRiding", at = @At("RETURN"))
    private void startRiding$playFlightSound(
            final Entity entity,
            final boolean force,
            final boolean sendEventAndTriggers,
            final CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || !(entity instanceof MagicCarpetEntity carpet)) {
            return;
        }
        final SoundManager sounds = Minecraft.getInstance().getSoundManager();
        final MagicCarpetFlightSound current = this.magic_carpet$flightSound;
        if (current != null
                && !MagicCarpetFlightSound.shouldStartLoop(
                        current.getCarpet(), carpet, current.isPlaying(sounds))) {
            return;
        }
        final MagicCarpetFlightSound wind =
                new MagicCarpetFlightSound((LocalPlayer) (Object) this, carpet);
        this.magic_carpet$flightSound = wind;
        sounds.play(wind);
    }
}
