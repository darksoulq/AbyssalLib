package com.github.darksoulq.abyssallib.server.resource.asset.definition;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public interface Tint {
    String id();

    Map<String, Object> toJson();

    abstract class ColorTint implements Tint {
        private final String id;
        private final String key;
        private final Object color;

        protected ColorTint(String id, String key, int rgb) {
            this.id = id;
            this.key = key;
            this.color = rgb;
        }

        protected ColorTint(String id, String key, float r, float g, float b) {
            this.id = id;
            this.key = key;
            this.color = List.of(r, g, b);
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public Map<String, Object> toJson() {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("type", id);
            json.put(key, color);
            return json;
        }
    }

    final class Constant extends ColorTint {
        public Constant(int rgb) { super("minecraft:constant", "value", rgb); }
        public Constant(float r, float g, float b) { super("minecraft:constant", "value", r, g, b); }
    }

    final class Dye extends ColorTint {
        public Dye(int rgb) { super("minecraft:dye", "default", rgb); }
        public Dye(float r, float g, float b) { super("minecraft:dye", "default", r, g, b); }
    }

    final class Firework extends ColorTint {
        public Firework(int rgb) { super("minecraft:firework", "default", rgb); }
        public Firework(float r, float g, float b) { super("minecraft:firework", "default", r, g, b); }
    }

    final class MapColor extends ColorTint {
        public MapColor(int rgb) { super("minecraft:map_color", "default", rgb); }
        public MapColor(float r, float g, float b) { super("minecraft:map_color", "default", r, g, b); }
    }

    final class Potion extends ColorTint {
        public Potion(int rgb) { super("minecraft:potion", "default", rgb); }
        public Potion(float r, float g, float b) { super("minecraft:potion", "default", r, g, b); }
    }

    final class Team extends ColorTint {
        public Team(int rgb) { super("minecraft:team", "default", rgb); }
        public Team(float r, float g, float b) { super("minecraft:team", "default", r, g, b); }
    }

    final class CustomModelData extends ColorTint {
        private final int index;

        public CustomModelData(int index, int rgb) {
            super("minecraft:custom_model_data", "default", rgb);
            this.index = index;
        }

        public CustomModelData(int index, float r, float g, float b) {
            super("minecraft:custom_model_data", "default", r, g, b);
            this.index = index;
        }

        @Override
        public Map<String, Object> toJson() {
            Map<String, Object> json = super.toJson();
            if (index != 0) json.put("index", index);
            return json;
        }
    }

    record Grass(float temperature, float downfall) implements Tint {
        @Override
        public String id() {
            return "minecraft:grass";
        }

        @Override
        public Map<String, Object> toJson() {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("type", id());
            json.put("temperature", temperature);
            json.put("downfall", downfall);
            return json;
        }
    }
}