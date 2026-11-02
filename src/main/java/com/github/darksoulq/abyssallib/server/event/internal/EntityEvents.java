package com.github.darksoulq.abyssallib.server.event.internal;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import com.github.darksoulq.abyssallib.AbyssalLib;
import com.github.darksoulq.abyssallib.server.event.ActionResult;
import com.github.darksoulq.abyssallib.server.event.EventBus;
import com.github.darksoulq.abyssallib.server.event.SubscribeEvent;
import com.github.darksoulq.abyssallib.server.event.custom.entity.CustomEntityDeathEvent;
import com.github.darksoulq.abyssallib.server.event.custom.entity.CustomEntityLoadEvent;
import com.github.darksoulq.abyssallib.server.util.hook.FMMHook;
import com.github.darksoulq.abyssallib.world.data.loot.LootContext;
import com.github.darksoulq.abyssallib.world.data.loot.LootTable;
import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import com.github.darksoulq.abyssallib.world.entity.internal.EntityManager;
import com.github.darksoulq.abyssallib.world.entity.sound.MobSoundType;
import com.github.darksoulq.abyssallib.world.entity.sound.MobSounds;
import com.github.darksoulq.abyssallib.world.entity.sound.SoundEntry;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class EntityEvents {

    @SubscribeEvent(ignoreCancelled = false)
    public void onEntityLoad(EntityAddToWorldEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living)) return;
        CustomEntity custom = CustomEntity.resolve(living);
        if (custom == null) return;

        living.setSilent(true);

        if (living instanceof Mob mob) {
            Bukkit.getMobGoals().removeAllGoals(mob);
            if (custom.getGoals() != null) custom.getGoals().apply(mob);
        }
        custom.onLoad(living);
        FMMHook.applyModel(living, custom);
        EventBus.post(new CustomEntityLoadEvent(custom, living));
        EntityManager.increment(living.getWorld(), custom.getCategory());
    }

    @SubscribeEvent(ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living)) return;
        CustomEntity custom = CustomEntity.resolve(living);
        if (custom == null) return;

        MobSounds sounds = custom.getSounds();
        if (sounds != null) {
            SoundEntry hurtSound = sounds.get(MobSoundType.HURT);
            if (hurtSound != null) {
                living.getWorld().playSound(living.getLocation(), hurtSound.sound().asString(), SoundCategory.HOSTILE, hurtSound.volume(), hurtSound.pitch());
            }
        }
    }

    @SubscribeEvent(ignoreCancelled = false)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity living = event.getEntity();
        CustomEntity custom = CustomEntity.resolve(living);
        if (custom == null) return;

        event.setShouldPlayDeathSound(false);

        Entity killer = event.getDamageSource().getCausingEntity();
        int initialExp = custom.getExpToDrop(killer);

        CustomEntityDeathEvent e = new CustomEntityDeathEvent(custom, living, event.getDamageSource(), initialExp);
        EventBus.post(e);

        if (e.isCancelled() || custom.onDeath(living, event.getDamageSource()) == ActionResult.CANCEL) {
            event.setCancelled(true);
            double reviveHealth = e.getReviveHealth();
            event.setReviveHealth(reviveHealth > 0 ? reviveHealth : living.getAttribute(Attribute.MAX_HEALTH).getValue());
            return;
        }

        MobSounds sounds = custom.getSounds();
        if (sounds != null) {
            SoundEntry deathSound = sounds.get(MobSoundType.DEATH);
            if (deathSound != null) {
                living.getWorld().playSound(living.getLocation(), deathSound.sound().asString(), SoundCategory.HOSTILE, deathSound.volume(), deathSound.pitch());
            }
        }

        event.getDrops().clear();
        event.setDroppedExp(e.getDroppedExp());

        LootTable lootTable = custom.getLootTable();
        if (lootTable != null) {
            ItemStack weapon = null;
            if (killer instanceof LivingEntity livingKiller && livingKiller.getEquipment() != null) {
                weapon = livingKiller.getEquipment().getItemInMainHand();
            }

            LootContext context = LootContext.builder(living.getLocation())
                .victim(living)
                .killer(killer)
                .tool(weapon)
                .build();

            List<ItemStack> customDrops = lootTable.generate(context);
            for (ItemStack drop : customDrops) {
                living.getWorld().dropItemNaturally(living.getLocation(), drop);
            }
        }

        FMMHook.removeModel(living);
        EntityManager.unmark(living);
    }

    @SubscribeEvent(ignoreCancelled = false)
    public void onEntityUnload(EntityRemoveFromWorldEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living)) return;
        CustomEntity custom = CustomEntity.resolve(living);
        if (custom == null) return;

        custom.onUnload(living);
        Bukkit.getScheduler().runTask(AbyssalLib.getInstance(), () -> FMMHook.removeModel(living));
        EntityManager.decrement(living.getWorld(), custom.getCategory());
        EntityManager.unmark(living);
    }
}