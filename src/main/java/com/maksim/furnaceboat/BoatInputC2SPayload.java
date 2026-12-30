package com.maksim.furnaceboat;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client -> server: the jump and forward keys of a player who is not riding anything
 * (vanilla only sends {@code PlayerInputC2SPacket} for vehicle riders). Used to climb the
 * starboard ladder of a level 4-5 ship.
 * <p>
 * {@code onDeck} is true while the client is holding the player on a ship deck, and {@code boatId}
 * is that ship. When the client steps off the deck it sends {@code onDeck = false} together with
 * the id of the ship it is leaving, so the server only releases the rider from that exact ship
 * (input packets sent while still climbing carry {@code boatId = -1} and are ignored for release).
 */
public record BoatInputC2SPayload(boolean jump, boolean forward, boolean onDeck, int boatId) implements CustomPayload {
    public static final CustomPayload.Id<BoatInputC2SPayload> ID =
            new CustomPayload.Id<>(Identifier.of(FurnaceBoatMod.MOD_ID, "boat_input"));

    public static final PacketCodec<RegistryByteBuf, BoatInputC2SPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOL, BoatInputC2SPayload::jump,
            PacketCodecs.BOOL, BoatInputC2SPayload::forward,
            PacketCodecs.BOOL, BoatInputC2SPayload::onDeck,
            PacketCodecs.VAR_INT, BoatInputC2SPayload::boatId,
            BoatInputC2SPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
