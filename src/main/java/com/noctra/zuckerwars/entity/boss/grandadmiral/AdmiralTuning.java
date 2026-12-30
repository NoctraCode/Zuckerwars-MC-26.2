package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.io.Reader;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Tuning numbers from data/zuckerwars/boss_tuning/zuckerborg_grand_admiral.json (= the designer's ai_tuning.json).
 * Loaded by a server reload listener (AddServerReloadListenersEvent), so /reload retunes live.
 * Every getter takes a compiled default that is used when the file or the key is missing.
 */
public final class AdmiralTuning {
    public static final Identifier FILE = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "boss_tuning/zuckerborg_grand_admiral.json");
    public static final Identifier LISTENER_ID = Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "grand_admiral_tuning");
    private static volatile JsonObject root = new JsonObject();

    private AdmiralTuning() {}

    public static void set(JsonObject json) { root = json == null ? new JsonObject() : json; }

    public static JsonElement get(String path) {
        JsonElement cur = root;
        for (String part : path.split("\\.")) {
            if (cur == null || !cur.isJsonObject()) return null;
            cur = cur.getAsJsonObject().get(part);
        }
        return cur;
    }

    public static double d(String path, double def) {
        JsonElement e = get(path);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : def;
    }

    public static int i(String path, int def) { return (int) Math.round(d(path, def)); }

    public static boolean b(String path, boolean def) {
        JsonElement e = get(path);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : def;
    }

    public static String s(String path, String def) {
        JsonElement e = get(path);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    public static int[] ints(String path, int[] def) {
        JsonElement e = get(path);
        if (e == null || !e.isJsonArray()) return def;
        JsonArray a = e.getAsJsonArray();
        int[] out = new int[a.size()];
        for (int k = 0; k < out.length; k++) out[k] = a.get(k).getAsInt();
        return out;
    }

    public static double[] doubles(String path, double[] def) {
        JsonElement e = get(path);
        if (e == null || !e.isJsonArray()) return def;
        JsonArray a = e.getAsJsonArray();
        double[] out = new double[a.size()];
        for (int k = 0; k < out.length; k++) out[k] = a.get(k).getAsDouble();
        return out;
    }

    /** Server data reload listener. */
    public static final class Loader extends SimplePreparableReloadListener<JsonObject> {
        @Override
        protected JsonObject prepare(ResourceManager manager, ProfilerFiller profiler) {
            Optional<Resource> res = manager.getResource(FILE);
            if (res.isEmpty()) {
                Zuckerwars.LOGGER.warn("Grand Admiral tuning {} missing; using compiled defaults", FILE);
                return new JsonObject();
            }
            try (Reader reader = res.get().openAsReader()) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            } catch (Exception ex) {
                Zuckerwars.LOGGER.error("Could not read Grand Admiral tuning {}; using compiled defaults", FILE, ex);
                return new JsonObject();
            }
        }

        @Override
        protected void apply(JsonObject json, ResourceManager manager, ProfilerFiller profiler) {
            set(json);
            Zuckerwars.LOGGER.info("Grand Admiral tuning loaded ({} top-level keys)", json.size());
        }
    }
}
