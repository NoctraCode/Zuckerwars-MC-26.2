package com.noctra.zuckerwars.client.chromatic;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noctra.zuckerwars.Zuckerwars;
import com.noctra.zuckerwars.client.vfx.VfxRenderTypes;
import com.noctra.zuckerwars.item.RotaryArrowMinigunItem;
import com.noctra.zuckerwars.registry.ModItems;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/** Renders the Blockbench minigun and its Blockbench blue-plasma geometry in first and third person. */
public final class MinigunRenderer {
    private MinigunRenderer() {}

    static final Identifier TEX = id("textures/item/rotary_arrow_minigun_3d.png");
    static Identifier id(String p) { return Identifier.fromNamespaceAndPath(Zuckerwars.MODID, p); }

    /** Cube in gun coordinates: x right, y up, z forward. */
    record Cube(String bone, float x0, float y0, float z0, float x1, float y1, float z1, float u, float v, int color) {}
    record Frame(Vec3 origin, Vec3 right, Vec3 up, Vec3 forward, float scale) {
        Vec3 at(double x, double y, double z) {
            return origin.add(right.scale(x * scale)).add(up.scale(y * scale)).add(forward.scale(z * scale));
        }
    }
    static final class Spin { float angle; float last; }
    static final Map<Integer, Spin> SPINS = new HashMap<>();
    static List<Cube> gun, plasma;
    static Object loadedFrom;

    static List<Cube> load(String name) {
        List<Cube> out = new ArrayList<>();
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(id("geckolib/models/item/" + name + ".geo.json"))) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            JsonObject g = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            JsonObject desc = g.getAsJsonObject("description");
            float tw = desc.get("texture_width").getAsFloat(), th = desc.get("texture_height").getAsFloat();
            for (JsonElement be : g.getAsJsonArray("bones")) {
                JsonObject b = be.getAsJsonObject();
                if (!b.has("cubes")) continue;
                String bone = b.get("name").getAsString();
                for (JsonElement ce : b.getAsJsonArray("cubes")) {
                    JsonObject c = ce.getAsJsonObject();
                    JsonArray o = c.getAsJsonArray("origin"), s = c.getAsJsonArray("size");
                    float x = o.get(0).getAsFloat(), y = o.get(1).getAsFloat(), z = o.get(2).getAsFloat();
                    float w = s.get(0).getAsFloat(), h = s.get(1).getAsFloat(), d = s.get(2).getAsFloat();
                    JsonArray uv = c.getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv");
                    float u = uv.get(0).getAsFloat(), v = uv.get(1).getAsFloat();
                    int idx = (int) (v / 16) * 4 + (int) (u / 16);
                    int color = switch (idx) {
                        case 6 -> 0xFF30DCFF;
                        case 7 -> 0xFFD8FAFF;
                        case 8 -> 0xFF1050FF;
                        case 9 -> 0xFF1888FF;
                        default -> 0xFFFFFFFF;
                    };
                    out.add(new Cube(bone, x, y, -z - d, x + w, y + h, -z, (u + 7) / tw, (v + 7) / th, color));
                }
            }
        } catch (Exception ex) {
            Zuckerwars.LOGGER.warn("Could not load minigun model {}", name, ex);
        }
        return out;
    }

    static void ensureLoaded() {
        Object rm = Minecraft.getInstance().getResourceManager();
        if (gun == null || plasma == null || loadedFrom != rm) {
            gun = load("rotary_arrow_minigun");
            plasma = load("rotary_arrow_minigun_plasma");
            loadedFrom = rm;
        }
    }

    static boolean recentShot(Player p) {
        for (ChromaticClient.Shot s : ChromaticClient.shots()) if (s.entityId == p.getId() && s.age <= 5) return true;
        return false;
    }

    static boolean using(Player p, InteractionHand hand) {
        return p.isUsingItem() && p.getUsedItemHand() == hand && p.getUseItem().is(ModItems.ROTARY_ARROW_MINIGUN.get());
    }

    public static void submit(SubmitCustomGeometryEvent e, Player p, float pt, Vec3 cam, boolean firstPerson) {
        if (p.isInvisible() || p.isSpectator()) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack st = p.getItemInHand(hand);
            if (st.is(ModItems.ROTARY_ARROW_MINIGUN.get())) draw(e, p, hand, st, pt, cam, firstPerson);
        }
    }

    static void draw(SubmitCustomGeometryEvent e, Player p, InteractionHand hand, ItemStack st, float pt, Vec3 cam, boolean fp) {
        ensureLoaded();
        Minecraft mc = Minecraft.getInstance();
        boolean rightHand = (p.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        double side = rightHand ? 1.0 : -1.0;

        Vec3 forward;
        if (fp) {
            var cs = e.getLevelRenderState().cameraRenderState;
            forward = Vec3.directionFromRotation(cs.xRot, cs.yRot).normalize();
        } else {
            forward = p.getViewVector(pt).normalize();
        }
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        if (right.lengthSqr() < 1e-6) {
            double yaw = Math.toRadians(p.getViewYRot(pt));
            right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        }
        right = right.normalize();
        Vec3 up = right.cross(forward).normalize();

        boolean firing = MinigunSoundClient.active(p.getId()) || recentShot(p);
        boolean spinning = (using(p, hand) || firing) && RotaryArrowMinigunItem.cool(st) == 0;
        float now = p.tickCount + pt;
        Spin spin = SPINS.computeIfAbsent(p.getId(), k -> new Spin());
        if (hand == InteractionHand.MAIN_HAND || !p.getMainHandItem().is(ModItems.ROTARY_ARROW_MINIGUN.get())) {
            float dt = now - spin.last;
            if (spinning && dt > 0 && dt < 20) spin.angle += dt * 0.55f;
            spin.last = now;
        }
        // Negative angle turns from +Y (up) toward +X (right): clockwise as seen from behind the gun.
        float angle = -spin.angle;

        Frame f;
        if (fp) {
            Vec3 origin = forward.scale(1.05).add(right.scale(0.34 * side)).add(up.scale(-0.22));
            f = new Frame(origin, right, up, forward, 0.036f);
        } else {
            Vec3 pos = p.getPosition(pt).subtract(cam);
            // Anchor to the aiming direction: the body can lag behind the head by up to 50 degrees.
            float yaw = p.getViewYRot(pt) * Mth.DEG_TO_RAD;
            Vec3 aimRight = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
            Vec3 origin = pos.add(aimRight.scale(0.78 * side)).add(0, p.isCrouching() ? 1.08 : 1.32, 0).add(forward.scale(0.10));
            f = new Frame(origin, right, up, forward, 0.058f);
        }

        boolean arrows = ChromaticWorldVfx.hasArrows(p) || (p != mc.player && recentShot(p));
        e.getSubmitNodeCollector().submitCustomGeometry(e.getPoseStack(), RenderTypes.entityCutout(TEX), (pose, vc) -> {
            for (Cube c : gun) {
                if (c.bone.equals("arrows")) continue;
                emit(pose, vc, f, c, c.bone.equals("barrels") ? angle : 0f, 0, 0, 0, 1f, false, 0);
            }
        });

        final boolean showPlasma = firing;
        float pulse = 1f;
        for (ChromaticClient.Shot s : ChromaticClient.shots()) {
            if (s.entityId == p.getId() && s.age <= 5) pulse = Math.max(pulse, 1.25f - s.age * 0.05f);
        }
        final float length = pulse;
        if (arrows || showPlasma) {
            VfxRenderTypes.submit(e.getSubmitNodeCollector(), e.getPoseStack(), VfxRenderTypes.scu(VfxRenderTypes.ScuTex.WHITE), (pose, vc) -> {
                if (arrows) {
                    for (Cube c : gun) {
                        if (c.bone.equals("arrows")) emit(pose, vc, f, c, angle, 0, 0, 0, 1f, true, c.color);
                    }
                }
                if (showPlasma) {
                    for (int i = 0; i < 6; i++) {
                        double a = Math.toRadians(i * 60 + 30) + angle;
                        float bx = (float) Math.cos(a) * 2.65f;
                        float by = (float) Math.sin(a) * 2.65f;
                        for (Cube c : plasma) {
                            emit(pose, vc, f, c, (float) a, bx, by, 17.1f, length, true, c.color);
                        }
                    }
                }
            });
        }
    }

    static void emit(PoseStack.Pose pose, VertexConsumer vc, Frame f, Cube c, float angle,
                     float ox, float oy, float oz, float length, boolean glow, int glowColor) {
        Vec3[] v = new Vec3[8];
        double cs = Math.cos(angle), sn = Math.sin(angle);
        int n = 0;
        for (int ix = 0; ix < 2; ix++) for (int iy = 0; iy < 2; iy++) for (int iz = 0; iz < 2; iz++) {
            double x = ix == 0 ? c.x0 : c.x1;
            double y = iy == 0 ? c.y0 : c.y1;
            double z = iz == 0 ? c.z0 : c.z1;
            double rx = x * cs - y * sn;
            double ry = x * sn + y * cs;
            v[n++] = f.at(rx + ox, ry + oy, z * length + oz);
        }
        // index = ix*4 + iy*2 + iz
        face(pose, vc, v[0], v[1], v[3], v[2], c, shade(glow, glowColor, .72f), f.right.scale(-1));
        face(pose, vc, v[4], v[6], v[7], v[5], c, shade(glow, glowColor, .82f), f.right);
        face(pose, vc, v[0], v[4], v[5], v[1], c, shade(glow, glowColor, .60f), f.up.scale(-1));
        face(pose, vc, v[2], v[3], v[7], v[6], c, shade(glow, glowColor, 1f), f.up);
        face(pose, vc, v[0], v[2], v[6], v[4], c, shade(glow, glowColor, .90f), f.forward.scale(-1));
        face(pose, vc, v[1], v[5], v[7], v[3], c, shade(glow, glowColor, .95f), f.forward);
    }

    static int shade(boolean glow, int color, float k) {
        if (glow) return color;
        int g = (int) (255 * k);
        return 0xFF000000 | (g << 16) | (g << 8) | g;
    }

    static void face(PoseStack.Pose pose, VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Cube cube, int color, Vec3 normal) {
        vertex(pose, vc, a, cube, color, normal);
        vertex(pose, vc, b, cube, color, normal);
        vertex(pose, vc, c, cube, color, normal);
        vertex(pose, vc, d, cube, color, normal);
        vertex(pose, vc, d, cube, color, normal);
        vertex(pose, vc, c, cube, color, normal);
        vertex(pose, vc, b, cube, color, normal);
        vertex(pose, vc, a, cube, color, normal);
    }

    static void vertex(PoseStack.Pose pose, VertexConsumer vc, Vec3 p, Cube c, int color, Vec3 n) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color).setUv(c.u, c.v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0)
            .setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }
}
