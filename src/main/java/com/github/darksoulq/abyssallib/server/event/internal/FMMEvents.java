package com.github.darksoulq.abyssallib.server.event.internal;

import com.github.darksoulq.abyssallib.server.event.SubscribeEvent;
import com.github.darksoulq.abyssallib.server.util.hook.FMMHook;
import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import com.github.darksoulq.abyssallib.world.entity.internal.EntityManager;
import com.magmaguy.freeminecraftmodels.api.FmmReloadedEvent;
import com.magmaguy.freeminecraftmodels.api.ModeledEntityHitByProjectileEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;

public class FMMEvents {

    @SubscribeEvent
    public void onFmmReload(FmmReloadedEvent event) {
        if (!FMMHook.isAvailable()) return;
        for (World world : Bukkit.getWorlds()) {
            for (LivingEntity entity : world.getLivingEntities()) {
                CustomEntity custom = EntityManager.resolve(entity);
                if (custom != null && custom.getModelId() != null) {
                    FMMHook.removeModel(entity);
                    FMMHook.applyModel(entity, custom);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFmmProjectileHit(ModeledEntityHitByProjectileEvent event) {
        if (!FMMHook.isAvailable()) return;
        Entity underlying = event.getEntity().getUnderlyingEntity();
        if (underlying == null || EntityManager.resolve(underlying) == null) return;

        Bukkit.getPluginManager().callEvent(new ProjectileHitEvent(event.getProjectile(), underlying, null, null));

        if (event.getEntity().getSkeleton() != null) {
            event.getEntity().getSkeleton().tint();
        }
    }

    @SubscribeEvent(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityAttack(EntityDamageByEntityEvent event) {
        if (!FMMHook.isAvailable()) return;
        if (!(event.getDamager() instanceof LivingEntity damager)) return;

        CustomEntity custom = EntityManager.resolve(damager);
        if (custom != null && custom.getModelId() != null) {
            FMMHook.playAnimation(damager, "attack");
        }
    }
}