package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/**
 * Server-wide SavedData: breadcrumb trails per attacker (AI_DESIGN §4.4), recorded on the server tick (not by the boss),
 * plus which bosses are hunting which players. Stored in the server's global data storage (overworld storage).
 * Trails are keyed by attacker UUID and shared by all bosses that player has hit.
 */
public final class BossTrailManager extends SavedData {
    private static final Codec<Map<UUID, List<Breadcrumb>>> TRAILS_CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Breadcrumb.CODEC.listOf());
    private static final Codec<Map<UUID, List<UUID>>> HUNTERS_CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, UUIDUtil.CODEC.listOf());

    public static final Codec<BossTrailManager> CODEC = RecordCodecBuilder.create(i -> i.group(
        TRAILS_CODEC.optionalFieldOf("trails", Map.of()).forGetter(m -> m.savedTrails()),
        HUNTERS_CODEC.optionalFieldOf("hunters", Map.of()).forGetter(m -> m.savedHunters())
    ).apply(i, BossTrailManager::new));

    public static final SavedDataType<BossTrailManager> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "grand_admiral_trails"), BossTrailManager::new, CODEC);

    /** player UUID -> trail (oldest first). */
    private final Map<UUID, List<Breadcrumb>> trails = new HashMap<>();
    /** player UUID -> bosses that recorded this player as an attacker. */
    private final Map<UUID, Set<UUID>> hunters = new HashMap<>();
    private final Map<UUID, Boolean> lastGround = new HashMap<>();
    private final Map<UUID, Long> lastGroundFlip = new HashMap<>();

    public BossTrailManager() {}

    private BossTrailManager(Map<UUID, List<Breadcrumb>> trails, Map<UUID, List<UUID>> hunters) {
        trails.forEach((k, v) -> this.trails.put(k, new ArrayList<>(v)));
        hunters.forEach((k, v) -> this.hunters.put(k, new HashSet<>(v)));
    }

    public static BossTrailManager get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    private Map<UUID, List<Breadcrumb>> savedTrails() {
        int keep = AdmiralTuning.i("chase.breadcrumb.saved_recent_nodes", 1024);
        Map<UUID, List<Breadcrumb>> out = new HashMap<>();
        trails.forEach((k, list) -> {
            List<Breadcrumb> saved = new ArrayList<>();
            int start = Math.max(0, list.size() - keep);
            for (int idx = 0; idx < list.size(); idx++) {
                Breadcrumb b = list.get(idx);
                if (idx >= start || b.type().special()) saved.add(b);
            }
            out.put(k, saved);
        });
        return out;
    }

    private Map<UUID, List<UUID>> savedHunters() {
        Map<UUID, List<UUID>> out = new HashMap<>();
        hunters.forEach((k, v) -> out.put(k, new ArrayList<>(v)));
        return out;
    }

    public List<Breadcrumb> trail(UUID player) { return trails.getOrDefault(player, List.of()); }

    public boolean isTracked(UUID player) { return hunters.containsKey(player); }

    public Set<UUID> trackedPlayers() { return hunters.keySet(); }

    /** Called on a player's first hit on a boss: recording starts from now. */
    public void startTracking(UUID boss, ServerPlayer player) {
        boolean fresh = !hunters.containsKey(player.getUUID());
        hunters.computeIfAbsent(player.getUUID(), k -> new HashSet<>()).add(boss);
        if (fresh) append(player.getUUID(), new Breadcrumb(player.level().dimension(), player.position(), player.level().getGameTime(), Breadcrumb.Type.NORMAL, player.onGround()));
        setDirty();
    }

    /** Boss died/removed for good: forget it; drop trails nobody hunts any more. */
    public void releaseBoss(UUID boss) {
        hunters.values().forEach(s -> s.remove(boss));
        hunters.entrySet().removeIf(e -> {
            if (e.getValue().isEmpty()) { trails.remove(e.getKey()); return true; }
            return false;
        });
        setDirty();
    }

    public @Nullable Breadcrumb last(UUID player) {
        List<Breadcrumb> t = trails.get(player);
        return t == null || t.isEmpty() ? null : t.get(t.size() - 1);
    }

    public void append(UUID player, Breadcrumb node) {
        List<Breadcrumb> t = trails.computeIfAbsent(player, k -> new ArrayList<>());
        // collinear simplification: drop prev1 if (prev2, prev1, node) are collinear within tolerance
        if (t.size() >= 2 && node.type() == Breadcrumb.Type.NORMAL) {
            Breadcrumb p1 = t.get(t.size() - 1), p2 = t.get(t.size() - 2);
            if (p1.type() == Breadcrumb.Type.NORMAL && p1.dim().equals(node.dim()) && p2.dim().equals(node.dim()) && p1.onGround() == node.onGround()) {
                double tol = AdmiralTuning.d("chase.breadcrumb.collinear_tolerance", 1.5);
                if (distToSegment(p1.pos(), p2.pos(), node.pos()) <= tol) t.remove(t.size() - 1);
            }
        }
        t.add(node);
        int max = AdmiralTuning.i("chase.breadcrumb.max_nodes", 4096);
        for (int idx = 0; t.size() > max && idx < t.size(); ) {
            if (!t.get(idx).type().special()) t.remove(idx); else idx++;
        }
        setDirty();
    }

    private static double distToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1e-6) return p.distanceTo(a);
        double t = Math.max(0, Math.min(1, p.subtract(a).dot(ab) / len2));
        return p.distanceTo(a.add(ab.scale(t)));
    }

    /** Per-server-tick sampling for every tracked online player (AI_DESIGN §4.4). */
    public void tick(MinecraftServer server) {
        int sampleTicks = AdmiralTuning.i("chase.breadcrumb.sample_ticks", 20);
        double sampleDist = AdmiralTuning.d("chase.breadcrumb.sample_distance", 4.0);
        double jumpHeight = AdmiralTuning.d("chase.breadcrumb.jump_height", 8);
        for (UUID id : hunters.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive()) continue;
            long now = p.level().getGameTime();
            Breadcrumb last = last(id);
            boolean ground = p.onGround();
            Boolean prevGround = lastGround.put(id, ground);
            boolean groundFlip = prevGround != null && prevGround != ground && now - lastGroundFlip.getOrDefault(id, 0L) >= 5;
            if (prevGround != null && prevGround != ground) lastGroundFlip.put(id, now);
            if (last == null || !last.dim().equals(p.level().dimension())) {
                append(id, new Breadcrumb(p.level().dimension(), p.position(), now, Breadcrumb.Type.NORMAL, ground));
                continue;
            }
            if (Math.abs(now - last.gameTime()) >= sampleTicks || last.pos().distanceTo(p.position()) >= sampleDist || groundFlip) {
                Breadcrumb.Type type = Breadcrumb.Type.NORMAL;
                if (!ground && p.getY() - lastGroundY(id) >= jumpHeight) type = Breadcrumb.Type.JUMP;
                append(id, new Breadcrumb(p.level().dimension(), p.position(), now, type, ground));
            }
        }
    }

    private double lastGroundY(UUID id) {
        List<Breadcrumb> t = trails.get(id);
        if (t == null) return 0;
        for (int k = t.size() - 1; k >= 0; k--) if (t.get(k).onGround()) return t.get(k).pos().y;
        return t.isEmpty() ? 0 : t.get(t.size() - 1).pos().y;
    }

    /** PlayerChangedDimensionEvent: portal / gateway nodes if the last node was next to a portal block, else DIM_JUMP. */
    public void onDimensionChange(ServerPlayer p, ResourceKey<Level> from, ResourceKey<Level> to) {
        if (!isTracked(p.getUUID())) return;
        long now = p.level().getGameTime();
        Breadcrumb last = last(p.getUUID());
        ServerLevel old = p.level().getServer().getLevel(from);
        BlockPos portal = null;
        Breadcrumb.Type entry = null;
        if (old != null && last != null && last.dim().equals(from)) {
            int r = AdmiralTuning.i("chase.breadcrumb.portal_detect_radius", 3);
            BlockPos c = BlockPos.containing(last.pos());
            double best = Double.MAX_VALUE;
            for (BlockPos bp : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
                if (!old.isLoaded(bp)) continue;
                BlockState s = old.getBlockState(bp);
                Breadcrumb.Type t = s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL) ? Breadcrumb.Type.PORTAL_ENTRY
                    : s.is(Blocks.END_GATEWAY) ? Breadcrumb.Type.GATEWAY_ENTRY : null;
                if (t != null && bp.distSqr(c) < best) { best = bp.distSqr(c); portal = bp.immutable(); entry = t; }
            }
        }
        if (portal != null) {
            append(p.getUUID(), new Breadcrumb(from, Vec3.atBottomCenterOf(portal), now, entry, true));
            append(p.getUUID(), new Breadcrumb(to, p.position(), now, entry == Breadcrumb.Type.PORTAL_ENTRY ? Breadcrumb.Type.PORTAL_EXIT : Breadcrumb.Type.GATEWAY_EXIT, p.onGround()));
        } else {
            append(p.getUUID(), new Breadcrumb(to, p.position(), now, Breadcrumb.Type.DIM_JUMP, p.onGround()));
        }
    }

    public void mark(ServerPlayer p, Breadcrumb.Type type) {
        if (!isTracked(p.getUUID())) return;
        append(p.getUUID(), new Breadcrumb(p.level().dimension(), p.position(), p.level().getGameTime(), type, p.onGround()));
    }
}
