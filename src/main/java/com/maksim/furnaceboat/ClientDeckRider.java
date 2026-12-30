package com.maksim.furnaceboat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Client side of the ladder / deck mechanics of level 4-5 ships.
 * <ul>
 *     <li>Sends the jump / forward keys to the server ({@link BoatInputC2SPayload}) so it knows when
 *     the player wants to climb the starboard ladder.</li>
 *     <li>While the server reports that the player stands on a ship deck ({@link DeckStateS2CPayload}),
 *     keeps the player on the moving deck: their position relative to the ship is clamped to the
 *     walkable deck area and the height follows the deck (quarterdeck included).</li>
 *     <li>Leaving is possible through the ladder gap on the starboard side or over the bow; the deck
 *     state is then released and the server restores gravity.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class ClientDeckRider {
    private static final float DECK_MIN_FWD_PX = -46.5F;
    private static final float DECK_MAX_FWD_PX = 44.5F;
    private static final float DECK_HALF_WIDTH_PX = 24.5F;
    /** Half-length of the ladder opening on the starboard side (px). */
    private static final float LADDER_GAP_HALF_LEN_PX = 12.0F;

    private static int boatId = -1;
    private static boolean lastJump;
    private static boolean lastForward;

    private ClientDeckRider() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DeckStateS2CPayload.ID, (payload, context) -> {
            MinecraftClient client = context.client();
            client.execute(() -> {
                boatId = payload.entityId();
                FurnaceBoatMod.setClientDeckState(client.player != null ? client.player.getUuid() : null, boatId);
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(ClientDeckRider::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    private static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            return;
        }
        boolean jump = player.input != null && player.input.jumping;
        boolean forward = player.input != null && player.input.pressingForward;

        int currentBoat = boatId;
        if (currentBoat >= 0) {
            if (tickOnDeck(player, world, currentBoat, jump)) {
                if (jump || forward) {
                    ClientPlayNetworking.send(new BoatInputC2SPayload(jump, forward, true, currentBoat));
                }
                lastJump = jump;
                lastForward = forward;
                return;
            }
            // Released locally (left the deck, boarded as a passenger, or the ship is gone)
            release(jump, forward, currentBoat);
            lastJump = jump;
            lastForward = forward;
            return;
        }

        // Not on a deck: send the keys while they are (or were just) pressed, so the server sees
        // the climb input and also learns when the key was released.
        if (jump || forward || lastJump || lastForward) {
            ClientPlayNetworking.send(new BoatInputC2SPayload(jump, forward, false, -1));
        }
        lastJump = jump;
        lastForward = forward;
    }

    /**
     * Keeps the player on the deck of the ship.
     *
     * @return false if the player left the deck or the deck no longer exists
     */
    private static boolean tickOnDeck(ClientPlayerEntity player, ClientWorld world, int shipId, boolean jump) {
        Entity entity = world.getEntityById(shipId);
        if (!(entity instanceof BoatEntity boat) || !boat.isAlive() || player.hasVehicle()
                || player.isSpectator() || !player.isAlive()) {
            return false;
        }
        int level = FurnaceBoatMod.stateLevel(ClientBoatStates.getState(boat));
        if (level < 4) {
            return false;
        }
        double dx = player.getX() - boat.getX();
        double dz = player.getZ() - boat.getZ();
        float fwdPx = (float) (FurnaceBoatMod.toShipForward(boat.getYaw(), dx, dz) * 16.0);
        float latPx = (float) (FurnaceBoatMod.toShipLateral(boat.getYaw(), dx, dz) * 16.0);

        // Leaving: over the bow, or through the ladder opening on the starboard side (lat < 0).
        // The rest of the sides is closed by the visual bulwarks and acts as an invisible wall.
        boolean atLadderGap = Math.abs(fwdPx) <= LADDER_GAP_HALF_LEN_PX;
        boolean leaving = fwdPx > DECK_MAX_FWD_PX
                || (latPx < -DECK_HALF_WIDTH_PX && atLadderGap);
        if (leaving) {
            return false;
        }
        float clampedFwd = MathHelper.clamp(fwdPx, DECK_MIN_FWD_PX, DECK_MAX_FWD_PX);
        float clampedLat = MathHelper.clamp(latPx, -DECK_HALF_WIDTH_PX, DECK_HALF_WIDTH_PX);
        float deckPx = FurnaceBoatMod.getStandDeckHeightPx(level, clampedFwd, clampedLat);
        if (deckPx < 0.0F) {
            return false;
        }
        Vec3d off = FurnaceBoatMod.shipToWorldOffset(boat.getYaw(), clampedFwd / 16.0, clampedLat / 16.0);
        double x = boat.getX() + off.x;
        double y = boat.getY() + FurnaceBoatMod.SHIP_WATERLINE_OFFSET + deckPx / 16.0;
        double z = boat.getZ() + off.z;
        player.setPosition(x, y, z);
        Vec3d velocity = player.getVelocity();
        // No vertical velocity on the deck (no falling); horizontal movement stays driven by the
        // normal movement keys. Standing on the deck also gives the normal ground-like walking.
        player.setVelocity(velocity.x, 0.0, velocity.z);
        player.fallDistance = 0.0F;
        player.setOnGround(!jump);
        return true;
    }

    /** Leaves the deck locally and tells the server to restore gravity and clear its state. */
    private static void release(boolean jump, boolean forward, int leavingBoatId) {
        boatId = -1;
        FurnaceBoatMod.setClientDeckState(null, -1);
        ClientPlayNetworking.send(new BoatInputC2SPayload(jump, forward, false, leavingBoatId));
    }

    /** Called when the player disconnects / the world changes so no state leaks between worlds. */
    public static void reset() {
        boatId = -1;
        lastJump = false;
        lastForward = false;
        FurnaceBoatMod.setClientDeckState(null, -1);
    }
}
