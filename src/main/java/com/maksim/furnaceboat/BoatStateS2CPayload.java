package com.maksim.furnaceboat;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server -> client sync of the boat upgrade state (level and installed parts with their order positions).
 * Sent when a player starts tracking a boat and whenever the state changes.
 */
public record BoatStateS2CPayload(int entityId, int state) implements CustomPayload {
    public static final CustomPayload.Id<BoatStateS2CPayload> ID =
            new CustomPayload.Id<>(Identifier.of(FurnaceBoatMod.MOD_ID, "boat_state"));

    public static final PacketCodec<RegistryByteBuf, BoatStateS2CPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, BoatStateS2CPayload::entityId,
            PacketCodecs.VAR_INT, BoatStateS2CPayload::state,
            BoatStateS2CPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
