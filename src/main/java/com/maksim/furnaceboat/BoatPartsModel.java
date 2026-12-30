package com.maksim.furnaceboat;

import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;

/**
 * Small cuboid models for the parts installed on the boat (crafting table, furnace, chest, bed).
 * Each part is modelled at the origin and positioned by the renderer.
 */
public final class BoatPartsModel {
    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(FurnaceBoatMod.MOD_ID, "boat_parts"), "main");

    public static final Identifier TEXTURE =
            Identifier.of(FurnaceBoatMod.MOD_ID, "textures/entity/boat/boat_parts.png");

    private final ModelPart table;
    private final ModelPart furnace;
    private final ModelPart chest;
    private final ModelPart bed;

    public BoatPartsModel(ModelPart root) {
        this.table = root.getChild("table");
        this.furnace = root.getChild("furnace");
        this.chest = root.getChild("chest");
        this.bed = root.getChild("bed");
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData modelData = new ModelData();
        ModelPartData root = modelData.getRoot();
        // Box sizes must match the atlas regions painted in boat_parts.png
        root.addChild("table",
                ModelPartBuilder.create().uv(0, 0).cuboid(-4.0F, -8.0F, -3.5F, 8.0F, 8.0F, 7.0F),
                ModelTransform.NONE);
        root.addChild("furnace",
                ModelPartBuilder.create().uv(32, 0).cuboid(-4.0F, -10.0F, -3.5F, 8.0F, 10.0F, 7.0F),
                ModelTransform.NONE);
        root.addChild("chest",
                ModelPartBuilder.create().uv(64, 0).cuboid(-4.0F, -7.0F, -3.5F, 8.0F, 7.0F, 7.0F),
                ModelTransform.NONE);
        root.addChild("bed",
                ModelPartBuilder.create().uv(0, 20).cuboid(-6.5F, -3.0F, -3.5F, 13.0F, 3.0F, 7.0F),
                ModelTransform.NONE);
        return TexturedModelData.of(modelData, 128, 64);
    }

    public ModelPart getTable() {
        return this.table;
    }

    public ModelPart getFurnace() {
        return this.furnace;
    }

    public ModelPart getChest() {
        return this.chest;
    }

    public ModelPart getBed() {
        return this.bed;
    }
}
