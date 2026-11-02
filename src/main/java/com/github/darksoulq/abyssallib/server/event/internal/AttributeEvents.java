package com.github.darksoulq.abyssallib.server.event.internal;

import com.github.darksoulq.abyssallib.server.event.SubscribeEvent;
import com.github.darksoulq.abyssallib.world.data.attribute.EntityAttributes;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class AttributeEvents {

    @SubscribeEvent
    public void onJoin(PlayerJoinEvent event) {

        EntityAttributes attr = EntityAttributes.of(event.getPlayer());
    }

    @SubscribeEvent
    public void onQuit(PlayerQuitEvent event) {
        EntityAttributes.unloadIfCached(event.getPlayer().getUniqueId());
    }

    @SubscribeEvent
    public void onSpawn(EntitySpawnEvent event) {
        EntityAttributes.of(event.getEntity().getUniqueId());
    }

    @SubscribeEvent
    public void onEntityRemove(EntityRemoveEvent event) {
        if (event.getEntity() instanceof Player) return;

        switch (event.getCause()) {
            case DISCARD:
            case DEATH:
            case EXPLODE:
            case HIT:
            case TRANSFORMATION:
                EntityAttributes.of(event.getEntity().getUniqueId()).delete();
            default:
                EntityAttributes.unloadIfCached(event.getEntity().getUniqueId());
                break;
        }
    }
}