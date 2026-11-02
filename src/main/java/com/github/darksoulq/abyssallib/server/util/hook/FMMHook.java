package com.github.darksoulq.abyssallib.server.util.hook;

import com.github.darksoulq.abyssallib.AbyssalLib;
import com.github.darksoulq.abyssallib.server.util.Integrations;
import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import com.magmaguy.freeminecraftmodels.customentity.DynamicEntity;
import org.bukkit.entity.LivingEntity;

public class FMMHook {

    public static boolean isAvailable() {
        return Integrations.isLoaded("FreeMinecraftModels");
    }

    public static void applyModel(LivingEntity entity, CustomEntity custom) {
        if (!isAvailable() || custom.getModelId() == null) return;
        DynamicEntity dynamicEntity = DynamicEntity.create(custom.getModelId(), entity);
        if (dynamicEntity != null) {
            dynamicEntity.setDamagesOnContact(false);
        }
    }

    public static void removeModel(LivingEntity entity) {
        if (!isAvailable()) return;
        DynamicEntity dynamicEntity = DynamicEntity.getDynamicEntity(entity);
        if (dynamicEntity != null) {
            dynamicEntity.remove();
        }
    }

    public static void playAnimation(LivingEntity entity, String animationName) {
        if (!isAvailable()) return;
        DynamicEntity dynamicEntity = DynamicEntity.getDynamicEntity(entity);
        if (dynamicEntity != null && dynamicEntity.hasAnimation(animationName)) {
            dynamicEntity.playAnimation(animationName, false, false);
        }
    }
}