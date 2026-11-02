package com.github.darksoulq.abyssallib.extension

import com.github.darksoulq.abyssallib.world.data.attribute.CustomAttribute
import com.github.darksoulq.abyssallib.world.data.attribute.EntityAttributes
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity

fun LivingEntity.getAttribute(attr: CustomAttribute): Double {
    return EntityAttributes.of(this).getValue(attr)
}

fun LivingEntity.getAttributeBase(attr: CustomAttribute): Double {
    return EntityAttributes.of(this).getBaseValue(attr)
}

fun LivingEntity.setAttributeBase(attr: CustomAttribute, value: Double) {
    EntityAttributes.of(this).setBaseValue(attr, value)
}

fun LivingEntity.getAttributes(): EntityAttributes {
    return EntityAttributes.of(this)
}