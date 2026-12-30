package com.noctra.zuckerwars.entity.boss.grandadmiral;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noctra.zuckerwars.Zuckerwars;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/**
 * SavedData: boss UUID -> last known dimension, position, targets and state (AI_DESIGN §4.7). Written every 100 ticks and on
 * state changes; removed when the boss dies. The chunk-ticket validation callback uses it to drop tickets of dead bosses.
 */
public final class BossChaseRecords extends SavedData {
    public record Record(ResourceKey<Level> dim, Vec3 pos, Optional<UUID> preferred, Optional<UUID> current, String state) {
        public static final Codec<Record> CODEC = RecordCodecBuilder.create(i -> i.group(
            Level.RESOURCE_KEY_CODEC.fieldOf("dim").forGetter(Record::dim),
            Vec3.CODEC.fieldOf("pos").forGetter(Record::pos),
            UUIDUtil.CODEC.optionalFieldOf("preferred").forGetter(Record::preferred),
            UUIDUtil.CODEC.optionalFieldOf("current").forGetter(Record::current),
            Codec.STRING.fieldOf("state").forGetter(Record::state)
        ).apply(i, Record::new));
    }

    public static final Codec<BossChaseRecords> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Record.CODEC)
        .xmap(BossChaseRecords::new, r -> r.records);

    public static final SavedDataType<BossChaseRecords> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Zuckerwars.MODID, "grand_admiral_chase_records"), BossChaseRecords::new, CODEC);

    private final Map<UUID, Record> records = new HashMap<>();

    public BossChaseRecords() {}

    private BossChaseRecords(Map<UUID, Record> map) { records.putAll(map); }

    public static BossChaseRecords get(MinecraftServer server) { return server.getDataStorage().computeIfAbsent(TYPE); }

    public void put(UUID boss, Record r) { records.put(boss, r); setDirty(); }

    public void remove(UUID boss) { if (records.remove(boss) != null) setDirty(); }

    public boolean contains(UUID boss) { return records.containsKey(boss); }

    public Map<UUID, Record> all() { return records; }
}
