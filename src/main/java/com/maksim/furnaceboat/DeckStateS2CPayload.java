package com.maksim.furnaceboat;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server -> client: the player is now standing on the deck of the given level 4-5 ship
 * (their client copy follows the ship), or {@code -1} when they left the deck.
 */
public record DeckStateS2CPayload(int entityId) implements CustomPayload {
    public static final CustomPayload.Id<DeckStateS2CPayload> ID =
            new CustomPayload.Id<>(Identifier.of(FurnaceBoatMod.MOD_ID, "deck_state"));

    public static final PacketCodec<RegistryByteBuf, DeckStateS2CPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, DeckStateS2CPayload::entityId,
            DeckStateS2CPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
