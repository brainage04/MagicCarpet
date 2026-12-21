package io.github.brainage04.magic_carpet.client;

import io.github.brainage04.magic_carpet.entity.custom.MagicCarpetEntity;
import io.github.brainage04.magic_carpet.sound.ModSounds;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * The wind the rider of a magic carpet hears: the elytra's flying loop, at the volume and pitch the
 * elytra gives it for the same speed (ElytraOnPlayerSoundInstance.java:28-46 in 26.3), read from
 * how far the carpet is drawn each tick. It plays on the rider's own client, as vanilla's riding
 * loops do (LocalPlayer.java:196-216), and stops when the rider leaves the carpet.
 */
public class MagicCarpetFlightSound extends AbstractTickableSoundInstance {
    // Vanilla exposes no volume-curve API (ElytraOnPlayerSoundInstance.java:28-45 in 26.3).
    private static final double MIN_AUDIBLE_SPEED_SQR = 1.0E-7;
    private static final float FULL_VOLUME_SPEED_SQR = 4.0F;
    private static final float PITCH_VOLUME_THRESHOLD = 0.8F;

    private final LocalPlayer rider;
    private final MagicCarpetEntity carpet;

    public MagicCarpetFlightSound(final LocalPlayer rider, final MagicCarpetEntity carpet) {
        super(
                ModSounds.fly(),
                carpet.getSoundSource(),
                SoundInstance.createUnseededRandom());
        this.rider = rider;
        this.carpet = carpet;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.0F;
        this.x = carpet.getX();
        this.y = carpet.getY();
        this.z = carpet.getZ();
    }

    /** The elytra's volume for a movement of {@code speedSqr} squared blocks a tick. */
    public static float volumeFor(final double speedSqr) {
        return speedSqr >= MIN_AUDIBLE_SPEED_SQR
                ? Mth.clamp((float) speedSqr / FULL_VOLUME_SPEED_SQR, 0.0F, 1.0F)
                : 0.0F;
    }

    /**
     * Whether a mount must start another loop. Vanilla's passenger update ejects and re-mounts
     * every passenger inside one packet (ClientPacketListener.java:1140-1152 in 26.3), so a mount
     * on the carpet a playing loop already covers must keep that loop instead of stacking a second
     * one on top of it.
     *
     * @param playingCarpet the carpet the current loop plays for, compared by identity
     * @param loopPlaying whether {@link #isPlaying} holds for that loop
     */
    public static boolean shouldStartLoop(
            @Nullable final Object playingCarpet, final Object carpet, final boolean loopPlaying) {
        return playingCarpet != carpet || !loopPlaying;
    }

    /**
     * Whether this loop is still the rider's wind. A loop the sound engine has not dropped yet can
     * already have been stopped by {@link #tick}, and the engine keeps its channel for up to 20
     * ticks after a stop (SoundEngine.java:275-283, :430 in 26.3), so the stopped flag is what
     * makes a quick dismount and re-mount play again.
     */
    public boolean isPlaying(final SoundManager sounds) {
        return !this.isStopped() && sounds.isActive(this);
    }

    public MagicCarpetEntity getCarpet() {
        return this.carpet;
    }

    /**
     * The volume this instance asks for, before {@link #getVolume()} scales it by the sound
     * definition's own volume.
     */
    public float speedVolume() {
        return this.volume;
    }

    @Override
    public boolean canPlaySound() {
        return !this.carpet.isSilent();
    }

    // The carpet is still when the rider sits down, so the loop starts at volume 0, and the sound
    // engine drops a sound that starts silent unless it allows it (SoundEngine.java:407-411).
    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (this.carpet.isRemoved() || this.rider.getVehicle() != this.carpet) {
            this.stop();
            return;
        }
        this.x = this.carpet.getX();
        this.y = this.carpet.getY();
        this.z = this.carpet.getZ();
        this.volume = volumeFor(this.carpet.getDrawnMovement().lengthSqr());
        this.pitch =
                this.volume > PITCH_VOLUME_THRESHOLD
                        ? 1.0F + (this.volume - PITCH_VOLUME_THRESHOLD)
                        : 1.0F;
    }
}
