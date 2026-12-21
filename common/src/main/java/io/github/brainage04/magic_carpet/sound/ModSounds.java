package io.github.brainage04.magic_carpet.sound;

import java.util.Objects;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
    public static final String FLY_PATH = "entity.magic_carpet.fly";

    private static Holder<SoundEvent> fly;

    private ModSounds() {}

    public static void initialize(final Function<String, Holder<SoundEvent>> registrar) {
        if (fly != null) {
            return;
        }
        fly = registrar.apply(FLY_PATH);
    }

    public static SoundEvent fly() {
        return Objects.requireNonNull(fly, "Sounds have not been registered").value();
    }
}
