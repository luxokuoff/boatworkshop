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
 * Full-size (16 px = 1 block) models of the parts installed on level 4-5 ships.
 * Each part is modelled with its base at y = 0 and centred on the origin; the renderer places it
 * on the ship deck. The texture regions match boat_parts_big.png (256x128).
 */
public final class BoatPartsBigModel {
    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(FurnaceBoatMod.MOD_ID, "boat_parts_big"), "main");

    public static final Identifier TEXTURE =
            Identifier.of(FurnaceBoatMod.MOD_ID, "textures/entity/boat/boat_parts_big.png");

    private final ModelPart table;
    private final ModelPart furnace;
    private final ModelPart chest;
    private final ModelPart bed;

    public BoatPartsBigModel(ModelPart root) {
        this.table = root.getChild("table");
        this.furnace = root.getChild("furnace");
        this.chest = root.getChild("chest");
        this.bed = root.getChild("bed");
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData modelData = new ModelData();
        ModelPartData root = modelData.getRoot();

        // Crafting table: 16x16x16 cube, atlas region (0, 0)
        root.addChild("table",
                ModelPartBuilder.create().uv(0, 0).cuboid(-8.0F, 0.0F, -8.0F, 16, 16, 16),
                ModelTransform.NONE);

        // Furnace: 16x16x16 cube, front (north face) with the furnace mouth, atlas region (64, 0)
        root.addChild("furnace",
                ModelPartBuilder.create().uv(64, 0).cuboid(-8.0F, 0.0F, -8.0F, 16, 16, 16),
                ModelTransform.NONE);

        // Chest: base 16x9x16 (region 128, 0) + lid 16x5x16 (region 128, 32)
        root.addChild("chest",
                ModelPartBuilder.create()
                        .uv(128, 0).cuboid(-8.0F, 0.0F, -8.0F, 16, 9, 16)
                        .uv(128, 32).cuboid(-8.0F, 9.0F, -8.0F, 16, 5, 16),
                ModelTransform.NONE);

        // Bed: 32 px long (along X) x 16 px wide, 12 px high with the headboard at -X
        // frame (region 0,64), mattress (0,96), pillow (96,96), headboard (0,32)
        root.addChild("bed",
                ModelPartBuilder.create()
                        .uv(0, 64).cuboid(-15.0F, 0.0F, -8.0F, 30, 4, 16)
                        .uv(0, 96).cuboid(-14.0F, 4.0F, -7.0F, 28, 5, 14)
                        .uv(96, 96).cuboid(-13.0F, 9.0F, -6.0F, 7, 2, 12)
                        .uv(0, 32).cuboid(-16.0F, 0.0F, -8.0F, 2, 12, 16),
                ModelTransform.NONE);

        return TexturedModelData.of(modelData, 256, 128);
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
