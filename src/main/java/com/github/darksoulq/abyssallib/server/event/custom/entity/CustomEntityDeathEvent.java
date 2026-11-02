package com.github.darksoulq.abyssallib.server.event.custom.entity;

import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import org.bukkit.attribute.Attribute;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class CustomEntityDeathEvent extends Event implements Cancellable {

    private static final HandlerList handlers = new HandlerList();
    private final CustomEntity customEntity;
    private final LivingEntity livingEntity;
    private final DamageSource damageSource;
    private int droppedExp;
    private double reviveHealth = 0;
    private boolean cancelled;

    public CustomEntityDeathEvent(@NotNull CustomEntity customEntity, @NotNull LivingEntity livingEntity, @NotNull DamageSource damageSource, int droppedExp) {
        this.customEntity = customEntity;
        this.livingEntity = livingEntity;
        this.damageSource = damageSource;
        this.droppedExp = droppedExp;
    }

    public @NotNull CustomEntity getCustomEntity() {
        return customEntity;
    }

    public @NotNull LivingEntity getLivingEntity() {
        return livingEntity;
    }

    public @NotNull DamageSource getDamageSource() {
        return damageSource;
    }

    public int getDroppedExp() {
        return droppedExp;
    }

    public void setDroppedExp(int droppedExp) {
        this.droppedExp = droppedExp;
    }

    public double getReviveHealth() {
        return reviveHealth;
    }

    public void setReviveHealth(double reviveHealth) {
        double maxHealth = livingEntity.getAttribute(Attribute.MAX_HEALTH).getValue();
        if ((maxHealth != 0 && reviveHealth <= 0) || (reviveHealth > maxHealth)) {
            throw new IllegalArgumentException("Health must be between 0 (exclusive) and " + maxHealth + " (inclusive), but was " + reviveHealth);
        }
        this.reviveHealth = reviveHealth;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return handlers;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }
}