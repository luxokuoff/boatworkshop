package com.maksim.furnaceboat;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side copy of the boat upgrade state, filled by {@link BoatStateS2CPayload}.
 */
public final class ClientBoatStates {
    private static final int DEFAULT_STATE = 1; // level 1, no parts
    private static final Map<Integer, Integer> STATES = new ConcurrentHashMap<>();

    public static void register() {
        FurnaceBoatMod.setClientStateProvider(ClientBoatStates::getState);

        ClientPlayNetworking.registerGlobalReceiver(BoatStateS2CPayload.ID, (payload, context) -> {
            ClientWorld world = context.client().world;
            context.client().execute(() -> {
                STATES.put(payload.entityId(), payload.state());
                if (world != null) {
                    Entity entity = world.getEntityById(payload.entityId());
                    if (entity instanceof BoatEntity boat) {
                        boat.calculateDimensions();
                    }
                }
            });
        });

        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof BoatEntity boat) {
                boat.calculateDimensions();
            }
        });

        ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof BoatEntity) {
                STATES.remove(entity.getId());
            }
        });
    }

    public static int getState(BoatEntity boat) {
        return STATES.getOrDefault(boat.getId(), DEFAULT_STATE);
    }

    private ClientBoatStates() {
    }
}
