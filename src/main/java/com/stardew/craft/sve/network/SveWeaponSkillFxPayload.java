package com.stardew.craft.sve.network;

import com.stardew.craft.sve.StardewcraftsveMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** Server-to-client presentation only. It can never request damage, displacement or a skill cast. */
public record SveWeaponSkillFxPayload(int caster, UUID owner, String skill, long castTick, long tick, int phase,
                                     Vec3 point, Vec3 end, float yaw, int target, long seed) implements CustomPacketPayload {
    public static final int PULSE = 0, HIT = 1, DISPLACE = 2, BLOCK = 3, CANCEL = 4;
    public static final Type<SveWeaponSkillFxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, "weapon_skill_fx"));
    public static final StreamCodec<ByteBuf, SveWeaponSkillFxPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SveWeaponSkillFxPayload decode(ByteBuf buffer) {
            return new SveWeaponSkillFxPayload(ByteBufCodecs.VAR_INT.decode(buffer),
                    new UUID(buffer.readLong(), buffer.readLong()), ByteBufCodecs.STRING_UTF8.decode(buffer),
                    buffer.readLong(), buffer.readLong(), buffer.readUnsignedByte(),
                    new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                    new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                    buffer.readFloat(), ByteBufCodecs.VAR_INT.decode(buffer), buffer.readLong());
        }

        @Override
        public void encode(ByteBuf buffer, SveWeaponSkillFxPayload payload) {
            ByteBufCodecs.VAR_INT.encode(buffer, payload.caster);
            buffer.writeLong(payload.owner.getMostSignificantBits()).writeLong(payload.owner.getLeastSignificantBits());
            ByteBufCodecs.STRING_UTF8.encode(buffer, payload.skill);
            buffer.writeLong(payload.castTick).writeLong(payload.tick).writeByte(payload.phase);
            buffer.writeDouble(payload.point.x).writeDouble(payload.point.y).writeDouble(payload.point.z);
            buffer.writeDouble(payload.end.x).writeDouble(payload.end.y).writeDouble(payload.end.z).writeFloat(payload.yaw);
            ByteBufCodecs.VAR_INT.encode(buffer, payload.target);
            buffer.writeLong(payload.seed);
        }
    };

    @Override
    public Type<SveWeaponSkillFxPayload> type() { return TYPE; }

    public static void handle(SveWeaponSkillFxPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.stardew.craft.sve.client.weapon.SveWeaponSkillEffects.receive(payload));
    }

    public static void send(ServerPlayer player, String skill, long cast, int phase, Vec3 point, Vec3 end,
                            float yaw, int target, long seed) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new SveWeaponSkillFxPayload(
                player.getId(), player.getUUID(), skill, cast, player.level().getGameTime(), phase,
                point, end, yaw, target, seed));
    }
}
