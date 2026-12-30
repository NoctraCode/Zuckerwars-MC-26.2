package com.noctra.zuckerwars.entity.boss.grandadmiral;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** One trail node (AI_DESIGN §4.4). */
public record Breadcrumb(ResourceKey<Level> dim, Vec3 pos, long gameTime, Type type, boolean onGround) {
    public enum Type {
        NORMAL, JUMP, PORTAL_ENTRY, PORTAL_EXIT, GATEWAY_ENTRY, GATEWAY_EXIT, RESPAWN, DEATH, LOGOUT, LOGIN, DIM_JUMP;

        public static final Codec<Type> CODEC = Codec.STRING.xmap(Type::valueOf, Type::name);

        public boolean isEntry() { return this == PORTAL_ENTRY || this == GATEWAY_ENTRY; }
        public boolean isExit() { return this == PORTAL_EXIT || this == GATEWAY_EXIT; }
        /** Nodes after which the trail does not connect. */
        public boolean breaksTrail() { return this == RESPAWN || this == DEATH || this == LOGOUT || this == LOGIN || this == DIM_JUMP; }
        public boolean special() { return this != NORMAL && this != JUMP; }
    }

    public static final Codec<Breadcrumb> CODEC = RecordCodecBuilder.create(i -> i.group(
        Level.RESOURCE_KEY_CODEC.fieldOf("dim").forGetter(Breadcrumb::dim),
        Vec3.CODEC.fieldOf("pos").forGetter(Breadcrumb::pos),
        Codec.LONG.fieldOf("t").forGetter(Breadcrumb::gameTime),
        Type.CODEC.fieldOf("type").forGetter(Breadcrumb::type),
        Codec.BOOL.optionalFieldOf("ground", false).forGetter(Breadcrumb::onGround)
    ).apply(i, Breadcrumb::new));
}
