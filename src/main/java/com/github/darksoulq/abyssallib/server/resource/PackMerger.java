package com.github.darksoulq.abyssallib.server.resource;

import com.github.darksoulq.abyssallib.AbyssalLib;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.logging.Level;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class PackMerger {
    private static final Gson GSON = new GsonBuilder().create();

    public static List<String> syncPriorityList(Set<String> availableIds) {
        List<String> current = new ArrayList<>(AbyssalLib.CONFIG.rp.mergePriority.get());
        boolean changed = false;

        List<String> sortedAvailable = new ArrayList<>(availableIds);
        Collections.sort(sortedAvailable);
        for (String id : sortedAvailable) {
            if (!current.contains(id)) {
                current.add(id);
                changed = true;
            }
        }

        if (changed) {
            AbyssalLib.CONFIG.rp.mergePriority.set(current);
            AbyssalLib.CONFIG.cfg.save();
        }
        return current;
    }

    public static void merge(List<String> priorityOrder, Map<String, Path> packPaths, Path outputFile) throws IOException {
        Map<String, byte[]> mergedFiles = new TreeMap<>();

        List<String> lowToHigh = new ArrayList<>();
        for (int i = priorityOrder.size() - 1; i >= 0; i--) {
            String id = priorityOrder.get(i);
            Path path = packPaths.get(id);
            if (path != null && Files.exists(path) && Files.isRegularFile(path)) {
                lowToHigh.add(id);
            }
        }

        for (String id : lowToHigh) {
            Path zipPath = packPaths.get(id);
            try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    String name = normalizeEntryName(entry.getName());
                    if (name.isEmpty() || name.equals("compression.manifest")) continue;

                    byte[] incoming = readEntry(zis);
                    byte[] existing = mergedFiles.get(name);
                    if (existing == null) {
                        mergedFiles.put(name, incoming);
                    } else {
                        mergedFiles.put(name, resolveConflict(name, existing, incoming));
                    }
                }
            } catch (IOException e) {
                AbyssalLib.LOGGER.log(Level.WARNING, "Failed reading pack '" + id + "' at " + zipPath, e);
            }
        }

        Files.createDirectories(outputFile.getParent());
        boolean compress = AbyssalLib.CONFIG.rp.compress.get();
        Path tempFile = Files.createTempFile(outputFile.getParent(), "merged_", ".zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tempFile))) {
            zos.setLevel(compress ? Deflater.BEST_COMPRESSION : Deflater.DEFAULT_COMPRESSION);
            for (Map.Entry<String, byte[]> entry : mergedFiles.entrySet()) {
                byte[] data = entry.getValue();
                if (compress && (entry.getKey().endsWith(".json") || entry.getKey().endsWith(".mcmeta"))) {
                    data = PackCompressor.minifyJson(data);
                }
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(data);
                zos.closeEntry();
            }
        }
        Files.move(tempFile, outputFile, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String normalizeEntryName(String name) {
        String normalized = name.replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    private static byte[] readEntry(ZipInputStream zis) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int len;
        while ((len = zis.read(buffer)) > 0) {
            baos.write(buffer, 0, len);
        }
        return baos.toByteArray();
    }

    private static byte[] resolveConflict(String path, byte[] lowBytes, byte[] highBytes) {
        if (!path.endsWith(".json")) {
            return highBytes;
        }

        JsonObject low = parseObject(lowBytes);
        JsonObject high = parseObject(highBytes);
        if (low == null || high == null) {
            return highBytes;
        }

        JsonObject merged = null;
        if (matchesAssetSubpath(path, "/items/")) {
            merged = mergeItemDefinition(low, high);
        } else if (matchesAssetSubpath(path, "/lang/")) {
            merged = mergeFlatObject(low, high);
        } else if (matchesAssetSubpath(path, "/font/")) {
            merged = mergeArrayField(low, high, "providers");
        } else if (matchesAssetSubpath(path, "/atlases/")) {
            merged = mergeArrayField(low, high, "sources");
        } else if (path.startsWith("assets/") && path.endsWith("/sounds.json")) {
            merged = mergeSounds(low, high);
        } else if (matchesAssetSubpath(path, "/blockstates/")) {
            merged = mergeBlockstate(low, high);
        } else if (matchesAssetSubpath(path, "/models/item/")) {
            merged = mergeItemModelOverrides(low, high);
        }

        if (merged == null) {
            return highBytes;
        }
        return GSON.toJson(merged).getBytes(StandardCharsets.UTF_8);
    }

    private static boolean matchesAssetSubpath(String path, String segment) {
        if (!path.startsWith("assets/")) return false;
        int nsEnd = path.indexOf('/', "assets/".length());
        if (nsEnd == -1) return false;
        return path.startsWith(segment, nsEnd);
    }

    private static JsonObject parseObject(byte[] data) {
        try {
            JsonElement el = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            return el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static JsonObject mergeFlatObject(JsonObject low, JsonObject high) {
        JsonObject result = low.deepCopy();
        for (Map.Entry<String, JsonElement> entry : high.entrySet()) {
            result.add(entry.getKey(), entry.getValue().deepCopy());
        }
        return result;
    }

    private static JsonObject mergeArrayField(JsonObject low, JsonObject high, String field) {
        if (!low.has(field) || !high.has(field) || !low.get(field).isJsonArray() || !high.get(field).isJsonArray()) {
            return high;
        }
        JsonObject result = high.deepCopy();
        JsonArray combined = new JsonArray();
        Set<JsonElement> seen = new LinkedHashSet<>();
        for (JsonElement el : high.getAsJsonArray(field)) {
            if (seen.add(el)) combined.add(el.deepCopy());
        }
        for (JsonElement el : low.getAsJsonArray(field)) {
            if (seen.add(el)) combined.add(el.deepCopy());
        }
        result.add(field, combined);
        return result;
    }

    private static JsonObject mergeSounds(JsonObject low, JsonObject high) {
        JsonObject result = low.deepCopy();
        for (Map.Entry<String, JsonElement> entry : high.entrySet()) {
            String key = entry.getKey();
            JsonElement highVal = entry.getValue();
            if (result.has(key) && result.get(key).isJsonObject() && highVal.isJsonObject()) {
                JsonObject highObj = highVal.getAsJsonObject();
                boolean replace = highObj.has("replace") && highObj.get("replace").isJsonPrimitive() && highObj.get("replace").getAsBoolean();
                if (!replace) {
                    result.add(key, mergeArrayField(result.getAsJsonObject(key), highObj, "sounds"));
                    continue;
                }
            }
            result.add(key, highVal.deepCopy());
        }
        return result;
    }

    private static JsonObject mergeBlockstate(JsonObject low, JsonObject high) {
        if (low.has("variants") && high.has("variants") && low.get("variants").isJsonObject() && high.get("variants").isJsonObject()) {
            JsonObject result = high.deepCopy();
            result.add("variants", mergeFlatObject(low.getAsJsonObject("variants"), high.getAsJsonObject("variants")));
            return result;
        }
        if (low.has("multipart") && high.has("multipart") && low.get("multipart").isJsonArray() && high.get("multipart").isJsonArray()) {
            return mergeArrayField(low, high, "multipart");
        }
        return high;
    }

    private static JsonObject mergeItemModelOverrides(JsonObject low, JsonObject high) {
        if (!low.has("overrides") || !high.has("overrides") || !low.get("overrides").isJsonArray() || !high.get("overrides").isJsonArray()) {
            return high;
        }
        JsonObject result = high.deepCopy();
        Map<JsonElement, JsonElement> byPredicate = new LinkedHashMap<>();
        for (JsonElement el : low.getAsJsonArray("overrides")) {
            if (el.isJsonObject() && el.getAsJsonObject().has("predicate")) {
                byPredicate.put(el.getAsJsonObject().get("predicate"), el.deepCopy());
            }
        }
        for (JsonElement el : high.getAsJsonArray("overrides")) {
            if (el.isJsonObject() && el.getAsJsonObject().has("predicate")) {
                byPredicate.put(el.getAsJsonObject().get("predicate"), el.deepCopy());
            }
        }
        JsonArray merged = new JsonArray();
        for (JsonElement el : byPredicate.values()) {
            merged.add(el);
        }
        result.add("overrides", merged);
        return result;
    }

    private static JsonObject mergeItemDefinition(JsonObject low, JsonObject high) {
        if (!low.has("model") || !high.has("model") || !low.get("model").isJsonObject() || !high.get("model").isJsonObject()) {
            return high;
        }
        JsonObject result = low.deepCopy();
        for (Map.Entry<String, JsonElement> entry : high.entrySet()) {
            if (!entry.getKey().equals("model")) {
                result.add(entry.getKey(), entry.getValue().deepCopy());
            }
        }
        result.add("model", mergeItemModel(low.getAsJsonObject("model"), high.getAsJsonObject("model")));
        return result;
    }

    private static JsonObject mergeItemModel(JsonObject low, JsonObject high) {
        String lowType = normalizeType(low.has("type") ? low.get("type").getAsString() : "");
        String highType = normalizeType(high.has("type") ? high.get("type").getAsString() : "");

        if (lowType.equals("minecraft:select") && highType.equals("minecraft:select") && sameProperty(low, high)) {
            JsonObject result = high.deepCopy();
            JsonArray mergedCases = new JsonArray();
            Set<JsonElement> seenWhen = new HashSet<>();

            if (high.has("cases") && high.get("cases").isJsonArray()) {
                for (JsonElement el : high.getAsJsonArray("cases")) {
                    if (el.isJsonObject() && el.getAsJsonObject().has("when")) {
                        seenWhen.add(el.getAsJsonObject().get("when"));
                    }
                    mergedCases.add(el.deepCopy());
                }
            }
            if (low.has("cases") && low.get("cases").isJsonArray()) {
                for (JsonElement el : low.getAsJsonArray("cases")) {
                    if (el.isJsonObject() && el.getAsJsonObject().has("when")) {
                        if (!seenWhen.contains(el.getAsJsonObject().get("when"))) {
                            mergedCases.add(el.deepCopy());
                        }
                    } else {
                        mergedCases.add(el.deepCopy());
                    }
                }
            }
            result.add("cases", mergedCases);
            mergeFallbackField(low, high, result);
            return result;
        }

        if (lowType.equals("minecraft:range_dispatch") && highType.equals("minecraft:range_dispatch") && sameProperty(low, high) && sameScale(low, high)) {
            JsonObject result = high.deepCopy();
            Map<Double, JsonObject> byThreshold = new TreeMap<>();

            if (low.has("entries") && low.get("entries").isJsonArray()) {
                for (JsonElement el : low.getAsJsonArray("entries")) {
                    if (el.isJsonObject() && el.getAsJsonObject().has("threshold")) {
                        byThreshold.put(el.getAsJsonObject().get("threshold").getAsDouble(), el.getAsJsonObject().deepCopy());
                    }
                }
            }
            if (high.has("entries") && high.get("entries").isJsonArray()) {
                for (JsonElement el : high.getAsJsonArray("entries")) {
                    if (el.isJsonObject() && el.getAsJsonObject().has("threshold")) {
                        byThreshold.put(el.getAsJsonObject().get("threshold").getAsDouble(), el.getAsJsonObject().deepCopy());
                    }
                }
            }

            JsonArray mergedEntries = new JsonArray();
            for (JsonObject entry : byThreshold.values()) {
                mergedEntries.add(entry);
            }
            result.add("entries", mergedEntries);
            mergeFallbackField(low, high, result);
            return result;
        }

        if (lowType.equals("minecraft:condition") && highType.equals("minecraft:condition") && sameProperty(low, high)) {
            JsonObject result = high.deepCopy();
            if (low.has("on_true") && high.has("on_true") && low.get("on_true").isJsonObject() && high.get("on_true").isJsonObject()) {
                result.add("on_true", mergeItemModel(low.getAsJsonObject("on_true"), high.getAsJsonObject("on_true")));
            }
            if (low.has("on_false") && high.has("on_false") && low.get("on_false").isJsonObject() && high.get("on_false").isJsonObject()) {
                result.add("on_false", mergeItemModel(low.getAsJsonObject("on_false"), high.getAsJsonObject("on_false")));
            }
            return result;
        }

        if (lowType.equals("minecraft:composite") && highType.equals("minecraft:composite")) {
            return mergeArrayField(low, high, "models");
        }

        if (highType.equals("minecraft:select") || highType.equals("minecraft:range_dispatch")) {
            JsonObject result = high.deepCopy();
            if (high.has("fallback") && high.get("fallback").isJsonObject()) {
                result.add("fallback", mergeItemModel(low, high.getAsJsonObject("fallback")));
            } else {
                result.add("fallback", low.deepCopy());
            }
            return result;
        }

        if (lowType.equals("minecraft:select") || lowType.equals("minecraft:range_dispatch")) {
            JsonObject result = low.deepCopy();
            if (low.has("fallback") && low.get("fallback").isJsonObject()) {
                result.add("fallback", mergeItemModel(low.getAsJsonObject("fallback"), high));
            } else {
                result.add("fallback", high.deepCopy());
            }
            return result;
        }

        return high.deepCopy();
    }

    private static void mergeFallbackField(JsonObject low, JsonObject high, JsonObject target) {
        boolean hasLow = low.has("fallback") && low.get("fallback").isJsonObject();
        boolean hasHigh = high.has("fallback") && high.get("fallback").isJsonObject();
        if (hasLow && hasHigh) {
            target.add("fallback", mergeItemModel(low.getAsJsonObject("fallback"), high.getAsJsonObject("fallback")));
        } else if (hasHigh) {
            target.add("fallback", high.get("fallback").deepCopy());
        } else if (hasLow) {
            target.add("fallback", low.get("fallback").deepCopy());
        }
    }

    private static String normalizeType(String type) {
        if (type == null || type.isEmpty()) return "";
        return type.contains(":") ? type : "minecraft:" + type;
    }

    private static boolean sameProperty(JsonObject a, JsonObject b) {
        if (!a.has("property") || !b.has("property")) return false;
        String propA = normalizeType(a.get("property").getAsString());
        String propB = normalizeType(b.get("property").getAsString());
        if (!propA.equals(propB)) return false;
        if (a.has("component") || b.has("component")) {
            return Objects.equals(a.get("component"), b.get("component"));
        }
        if (a.has("index") || b.has("index")) {
            return Objects.equals(a.get("index"), b.get("index"));
        }
        return true;
    }

    private static boolean sameScale(JsonObject a, JsonObject b) {
        double scaleA = a.has("scale") ? a.get("scale").getAsDouble() : 1.0;
        double scaleB = b.has("scale") ? b.get("scale").getAsDouble() : 1.0;
        return Double.compare(scaleA, scaleB) == 0;
    }
}