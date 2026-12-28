package com.stardew.craft.sve.animal;

import com.stardew.craft.sve.StardewcraftsveMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SveAnimalSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, StardewcraftsveMod.MODID);
    static final DeferredHolder<SoundEvent, SoundEvent> GOOSE = voice("goose");
    static final DeferredHolder<SoundEvent, SoundEvent> GOSLING = voice("gosling");
    static final DeferredHolder<SoundEvent, SoundEvent> CAMEL = voice("camel");
    static final DeferredHolder<SoundEvent, SoundEvent> CALF = voice("camel_calf");

    private SveAnimalSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> voice(String animal) {
        return SOUNDS.register("entity." + animal + ".call", SoundEvent::createVariableRangeEvent);
    }
}
