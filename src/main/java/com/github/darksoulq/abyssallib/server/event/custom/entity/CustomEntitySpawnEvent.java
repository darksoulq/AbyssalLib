package com.github.darksoulq.abyssallib.server.event.custom.entity;

import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class CustomEntitySpawnEvent extends Event implements Cancellable {

    private static final HandlerList handlers = new HandlerList();
    private final CustomEntity customEntity;
    private final LivingEntity livingEntity;
    private final SpawnReason reason;
    private boolean isCancelled = false;

    public CustomEntitySpawnEvent(@NotNull CustomEntity customEntity, @NotNull LivingEntity livingEntity, @NotNull SpawnReason reason) {
        this.customEntity = customEntity;
        this.livingEntity = livingEntity;
        this.reason = reason;
    }

    public @NotNull CustomEntity getCustomEntity() {
        return customEntity;
    }

    public @NotNull LivingEntity getLivingEntity() {
        return livingEntity;
    }

    public @NotNull SpawnReason getReason() {
        return reason;
    }

    @Override
    public boolean isCancelled() {
        return isCancelled;
    }

    @Override
    public void setCancelled(boolean v) {
        isCancelled = v;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return handlers;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    public enum SpawnReason {
        NATURAL,
        ITEM,
        PLUGIN
    }
}