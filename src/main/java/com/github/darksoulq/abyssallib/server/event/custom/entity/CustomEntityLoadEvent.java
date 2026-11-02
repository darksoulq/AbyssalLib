package com.github.darksoulq.abyssallib.server.event.custom.entity;

import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class CustomEntityLoadEvent extends Event {

    private static final HandlerList handlers = new HandlerList();
    private final CustomEntity customEntity;
    private final LivingEntity livingEntity;

    public CustomEntityLoadEvent(@NotNull CustomEntity customEntity, @NotNull LivingEntity livingEntity) {
        this.customEntity = customEntity;
        this.livingEntity = livingEntity;
    }

    public @NotNull CustomEntity getCustomEntity() {
        return customEntity;
    }

    public @NotNull LivingEntity getLivingEntity() {
        return livingEntity;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return handlers;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }
}