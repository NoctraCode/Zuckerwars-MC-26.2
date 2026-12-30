package com.noctra.zuckerwars.client.vfx;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.fml.ModList;

/**
 * Iris/Oculus compatibility, reflection only (no dependency). Bound to the Iris 1.11.x API
 * {@code net.irisshaders.iris.api.v0.IrisApi}: getInstance(), isShaderPackInUse(), isRenderingShadowPass(), through cached
 * MethodHandles resolved with Iris's own class loader. Queried live on every call (cheap), never latched, no time caches.
 * <p>
 * Fail safe: Iris/Oculus installed but the API cannot be bound or a call throws -> "pack active" (vanilla path). Binding is retried
 * every 2 s; the outcome of the first attempt (and of the first later success) is logged once at INFO.
 * <p>
 * update3b bug: its 250 ms caches started at Long.MIN_VALUE, so "now - MIN_VALUE" overflowed negative and every query returned the
 * initial value forever ("no pack", GPU mode, nothing logged), whatever Iris or the config said.
 */
public final class IrisCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long RETRY_MS = 2000;
    private static final String API = "net.irisshaders.iris.api.v0.IrisApi";
    private static volatile Boolean present;
    private static volatile MethodHandle inUse, shadow;
    private static long lastBind;
    private static boolean loggedFail, loggedOk;

    /** Iris or Oculus is installed (pack on or off). */
    public static boolean irisPresent() {
        Boolean p = present;
        if (p != null) return p;
        try {
            ModList mods = ModList.get();
            if (mods == null) return false;
            p = mods.isLoaded("iris") || mods.isLoaded("oculus");
            present = p;
            return p;
        } catch (Throwable t) {
            return false;
        }
    }

    /** A shader pack is active right now (true when Iris is installed but cannot be asked). */
    public static boolean shaderPackActive() {
        if (!irisPresent()) return false;
        MethodHandle h = handle();
        if (h == null) return true;
        try {
            return (boolean) h.invokeExact();
        } catch (Throwable t) {
            inUse = null; shadow = null; // rebind later, never latch
            return true;
        }
    }

    /** Iris is rendering its shadow pass right now (true when Iris is installed but cannot be asked). */
    public static boolean shadowPass() {
        if (!irisPresent()) return false;
        if (handle() == null) return true;
        MethodHandle h = shadow;
        if (h == null) return false; // API without that method: shaderPackActive() still guards
        try {
            return (boolean) h.invokeExact();
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean bound() { return inUse != null; }

    private static MethodHandle handle() {
        MethodHandle h = inUse;
        if (h != null) return h;
        long now = System.currentTimeMillis();
        if (lastBind != 0L && now - lastBind < RETRY_MS) return null;
        lastBind = now;
        bind();
        return inUse;
    }

    private static Class<?> apiClass() throws ClassNotFoundException {
        ClassNotFoundException last = null;
        java.util.List<ClassLoader> loaders = new java.util.ArrayList<>();
        // NeoForge loads every mod (Iris included) in the one game-content class loader: ours, then the context loader
        loaders.add(IrisCompat.class.getClassLoader());
        loaders.add(Thread.currentThread().getContextClassLoader());
        loaders.add(IrisCompat.class.getClassLoader());
        for (ClassLoader cl : loaders) {
            if (cl == null) continue;
            try { return Class.forName(API, true, cl); } catch (ClassNotFoundException e) { last = e; }
        }
        throw last != null ? last : new ClassNotFoundException(API);
    }

    private static void bind() {
        try {
            Class<?> c = apiClass();
            Object api = c.getMethod("getInstance").invoke(null);
            if (api == null) throw new IllegalStateException("IrisApi.getInstance() returned null");
            MethodType bool = MethodType.methodType(boolean.class);
            MethodHandle use = MethodHandles.publicLookup().findVirtual(c, "isShaderPackInUse", bool).bindTo(api).asType(bool);
            MethodHandle sh = null;
            try { sh = MethodHandles.publicLookup().findVirtual(c, "isRenderingShadowPass", bool).bindTo(api).asType(bool); } catch (Throwable ignored) {}
            shadow = sh;
            inUse = use;
            if (!loggedOk) { loggedOk = true; LOGGER.info("[Zuckerwars] Iris API bound: {}#isShaderPackInUse / isRenderingShadowPass", API); }
        } catch (Throwable t) {
            inUse = null; shadow = null;
            if (!loggedFail) { loggedFail = true; LOGGER.info("[Zuckerwars] Iris API not bound yet ({}: {}); treating a shader pack as active (vanilla VFX) until it is", t.getClass().getSimpleName(), t.getMessage()); }
        }
    }

    private static final String PKG = "net.irisshaders.iris.api.v0.";
    private static final java.util.Set<com.mojang.blaze3d.pipeline.RenderPipeline> ASSIGNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The pipeline was handed to Iris (IrisApi.assignPipeline succeeded or Iris already had it). */
    public static boolean assigned(com.mojang.blaze3d.pipeline.RenderPipeline p) { return p != null && ASSIGNED.contains(p); }

    /**
     * Registers a custom RenderPipeline with Iris: {@code IrisApi.assignPipeline(pipeline, IrisProgram.<program>)} and
     * {@code assignPipelineShadow(pipeline, IrisShadowProgram.<shadowProgram>)}, reflection only. Iris resolves the best shader key for
     * the program and the pipeline's vertex format at this moment, so call it once at client setup, before anything is drawn.
     * Logs one INFO per pipeline on success and one WARN naming the pipeline on failure. Idempotent.
     */
    public static boolean assign(com.mojang.blaze3d.pipeline.RenderPipeline p, String program, String shadowProgram) {
        if (p == null || !irisPresent()) return false;
        if (ASSIGNED.contains(p)) return true;
        try {
            Class<?> c = apiClass();
            Object api = c.getMethod("getInstance").invoke(null);
            ClassLoader cl = c.getClassLoader();
            Class<?> prog = Class.forName(PKG + "IrisProgram", true, cl);
            Class<?> sprog = Class.forName(PKG + "IrisShadowProgram", true, cl);
            boolean already = !call(c.getMethod("assignPipeline", com.mojang.blaze3d.pipeline.RenderPipeline.class, prog), api, p, constant(prog, program));
            String shadowNote = shadowProgram;
            try {
                if (!call(c.getMethod("assignPipelineShadow", com.mojang.blaze3d.pipeline.RenderPipeline.class, sprog), api, p, constant(sprog, shadowProgram))) shadowNote += ", already assigned";
            } catch (Throwable t) {
                shadowNote = "none (" + root(t) + "; never drawn in the shadow pass anyway)";
            }
            ASSIGNED.add(p);
            LOGGER.info("[Zuckerwars] Iris pipeline assigned: {} -> IrisProgram.{}{} (shadow: {})", p.getLocation(), program, already ? " (already assigned)" : "", shadowNote);
            return true;
        } catch (Throwable t) {
            LOGGER.warn("[Zuckerwars] Could not assign {} to an Iris program ({}); it is not drawn while a shader pack is active", p.getLocation(), root(t));
            return false;
        }
    }

    /** true = assigned now, false = Iris already had a program for it ("already assigned"); other failures throw. */
    private static boolean call(java.lang.reflect.Method m, Object api, Object pipeline, Object program) throws Throwable {
        try {
            m.invoke(api, pipeline, program);
            return true;
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable c = e.getCause();
            if (c instanceof IllegalStateException && String.valueOf(c.getMessage()).contains("already assigned")) return false;
            throw c != null ? c : e;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object constant(Class<?> enumClass, String name) {
        return Enum.valueOf((Class) enumClass, name);
    }

    private static String root(Throwable t) {
        Throwable c = t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null ? t.getCause() : t;
        return c.getClass().getSimpleName() + ": " + c.getMessage();
    }

    public static String detail() {
        return !irisPresent() ? "Iris/Oculus not installed" : bound() ? "IrisApi bound" : "IrisApi not bound";
    }

    private IrisCompat() {}
}
