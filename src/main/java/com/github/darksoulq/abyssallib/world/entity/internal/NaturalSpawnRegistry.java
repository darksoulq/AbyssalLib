package com.github.darksoulq.abyssallib.world.entity.internal;

import com.github.darksoulq.abyssallib.server.registry.Registries;
import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import com.github.darksoulq.abyssallib.world.entity.SpawnCategory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class NaturalSpawnRegistry {

    private static final Map<SpawnCategory, List<CustomEntity>> REGISTRY = new EnumMap<>(SpawnCategory.class);

    static {
        for (SpawnCategory category : SpawnCategory.values()) {
            REGISTRY.put(category, new ArrayList<>());
        }
    }

    public static void load() {
        REGISTRY.values().forEach(List::clear);
        Registries.ENTITIES.getAll().values().forEach(NaturalSpawnRegistry::register);
    }

    public static void register(CustomEntity entity) {
        if (entity.getSpawnSettings() != null) {
            REGISTRY.get(entity.getCategory()).add(entity);
        }
    }

    public static List<CustomEntity> get(SpawnCategory category) {
        return REGISTRY.get(category);
    }
}