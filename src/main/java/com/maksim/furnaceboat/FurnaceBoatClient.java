package com.maksim.furnaceboat;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.entity.EntityType;

public class FurnaceBoatClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HandledScreens.register(FurnaceBoatMod.BOAT_WORKSHOP, BoatWorkshopScreen::new);

        ClientBoatStates.register();
        ClientDeckRider.register();
        EntityModelLayerRegistry.registerModelLayer(BoatPartsModel.LAYER, BoatPartsModel::getTexturedModelData);
        EntityModelLayerRegistry.registerModelLayer(BoatPartsBigModel.LAYER, BoatPartsBigModel::getTexturedModelData);
        for (int level = 2; level <= FurnaceBoatMod.MAX_LEVEL; level++) {
            final int shipLevel = level;
            EntityModelLayerRegistry.registerModelLayer(ShipModels.layer(shipLevel),
                    () -> ShipModels.getTexturedModelData(shipLevel));
        }
        EntityRendererRegistry.register(EntityType.BOAT, FurnaceBoatRenderer::new);
    }
}
