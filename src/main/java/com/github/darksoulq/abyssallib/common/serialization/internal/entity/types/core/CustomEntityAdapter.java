package com.github.darksoulq.abyssallib.common.serialization.internal.entity.types.core;

import com.github.darksoulq.abyssallib.common.serialization.*;
import com.github.darksoulq.abyssallib.common.serialization.internal.entity.EntityAdapter;
import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import com.github.darksoulq.abyssallib.world.item.component.ComponentMap;
import com.github.darksoulq.abyssallib.world.item.component.DataComponent;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.List;
import java.util.Map;

public class CustomEntityAdapter extends EntityAdapter<Entity> {

    @Override
    public boolean doesApply(Entity entity) {
        return CustomEntity.resolve(entity) != null;
    }

    @Override
    public <D> DataResult<Void> serialize(DynamicOps<D> ops, Entity value, Map<D, D> map) {
        if (!(value instanceof LivingEntity living)) return DataResult.success(null);
        CustomEntity custom = CustomEntity.resolve(living);
        if (custom == null) return DataResult.success(null);

        EncodeContext<D> ctx = EncodeContext.of(ops, map);
        ComponentMap compMap = new ComponentMap(living);
        List<DataComponent<?> > components = compMap.getAllComponents();
        if (!components.isEmpty()) {
            ctx.write("custom_components", Codecs.DATA_COMPONENT_MAP, components);
        }

        DataResult<D> result = ctx.result();
        return result.isSuccess() ? DataResult.success(null) : DataResult.partial(null, result.warnings());
    }

    @Override
    public <D> DataResult<Void> deserialize(DynamicOps<D> ops, Map<D, D> map, Entity base) {
        if (!(base instanceof LivingEntity living)) return DataResult.success(null);
        CustomEntity custom = CustomEntity.resolve(living);
        if (custom == null) return DataResult.success(null);

        DecodeContext<D> ctx = DecodeContext.of(ops, map);
        ctx.readOptional("custom_components", Codecs.DATA_COMPONENT_MAP, opt -> opt.ifPresent(components -> {
            ComponentMap compMap = new ComponentMap(living);
            for (DataComponent<?> component : components) {
                compMap.setData(component);
            }
        }));

        return ctx.result();
    }
}