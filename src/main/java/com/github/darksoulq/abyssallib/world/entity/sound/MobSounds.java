package com.github.darksoulq.abyssallib.world.entity.sound;

import java.util.HashMap;
import java.util.Map;

public class MobSounds {
    private final Map<MobSoundType, SoundEntry> sounds = new HashMap<>();

    public MobSounds put(MobSoundType type, SoundEntry entry) {
        sounds.put(type, entry);
        return this;
    }

    public SoundEntry get(MobSoundType type) {
        return sounds.get(type);
    }
}