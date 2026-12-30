package com.maksim.furnaceboat;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BoatEntityModel;
import net.minecraft.client.render.entity.model.CompositeEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.ModelWithWaterPatch;
import net.minecraft.client.render.entity.model.RaftEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionf;

import java.util.EnumMap;
import java.util.Map;

/**
 * Renders upgraded boats.
 * <ul>
 *     <li>Level 1 is the plain vanilla boat or bamboo raft.</li>
 *     <li>Levels 2-5 are dedicated voxel ship models ({@link ShipModels}) drawn on the per-wood atlases
 *     {@code ship_<wood>_l<level>.png}: a stone barge (2), a copper corvette (3), an iron frigate (4)
 *     and the same frigate with an unfurled sail (5).</li>
 *     <li>The installed parts (table, furnace, chest, bed) are drawn as small models on levels 2-3
 *     and as full-size block models ({@link BoatPartsBigModel}) on levels 4-5.</li>
 * </ul>
 * Ship frame: +X = bow, +Y = up (y = 0 at the waterline), +Z = starboard (the ladder side).
 */
@Environment(EnvType.CLIENT)
public class FurnaceBoatRenderer extends EntityRenderer<BoatEntity> {
    private static final float BASE_SHADOW_RADIUS = 0.8F;

    private final Map<BoatEntity.Type, Pair<Identifier, CompositeEntityModel<BoatEntity>>> texturesAndModels =
            new EnumMap<>(BoatEntity.Type.class);
    private final BoatPartsModel partsModel;
    private final BoatPartsBigModel bigPartsModel;
    private final ModelPart[] shipModels = new ModelPart[FurnaceBoatMod.MAX_LEVEL + 1];

    public FurnaceBoatRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.partsModel = new BoatPartsModel(ctx.getPart(BoatPartsModel.LAYER));
        this.bigPartsModel = new BoatPartsBigModel(ctx.getPart(BoatPartsBigModel.LAYER));
        for (int level = 2; level <= FurnaceBoatMod.MAX_LEVEL; level++) {
            this.shipModels[level] = ctx.getPart(ShipModels.layer(level));
        }

        for (BoatEntity.Type type : BoatEntity.Type.values()) {
            EntityModelLayer layer = EntityModelLayers.createBoat(type);
            ModelPart root = ctx.getPart(layer);
            CompositeEntityModel<BoatEntity> model = type == BoatEntity.Type.BAMBOO
                    ? new RaftEntityModel(root)
                    : new BoatEntityModel(root);
            Identifier vanilla = Identifier.ofVanilla("textures/entity/boat/" + type.getName() + ".png");
            this.texturesAndModels.put(type, Pair.of(vanilla, model));
        }
    }

    private static int stateOf(BoatEntity boat) {
        return ClientBoatStates.getState(boat);
    }

    private Identifier getVanillaTexture(BoatEntity boat) {
        Pair<Identifier, CompositeEntityModel<BoatEntity>> pair = this.texturesAndModels.get(boat.getVariant());
        return pair != null ? pair.getFirst() : Identifier.ofVanilla("textures/entity/boat/oak.png");
    }

    private Identifier getShipTexture(BoatEntity boat, int level) {
        int clamped = Math.max(2, Math.min(FurnaceBoatMod.MAX_LEVEL, level));
        String wood = boat.getVariant().getName();
        return Identifier.of(FurnaceBoatMod.MOD_ID, "textures/entity/boat/ship_" + wood + "_l" + clamped + ".png");
    }

    @Override
    public void render(BoatEntity boatEntity, float yaw, float tickDelta, MatrixStack matrixStack,
                       VertexConsumerProvider vertexConsumerProvider, int light) {
        Pair<Identifier, CompositeEntityModel<BoatEntity>> pair = this.texturesAndModels.get(boatEntity.getVariant());
        if (pair == null) {
            return;
        }
        int state = stateOf(boatEntity);
        int level = FurnaceBoatMod.stateLevel(state);

        matrixStack.push();
        matrixStack.translate(0.0F, FurnaceBoatMod.SHIP_WATERLINE_OFFSET, 0.0F);
        matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - yaw));
        float wobbleTicks = (float) boatEntity.getDamageWobbleTicks() - tickDelta;
        float wobbleStrength = (float) boatEntity.getDamageWobbleStrength() - tickDelta;
        if (wobbleStrength < 0.0F) {
            wobbleStrength = 0.0F;
        }
        if (wobbleTicks > 0.0F) {
            matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(
                    MathHelper.sin(wobbleTicks) * wobbleTicks * wobbleStrength / 10.0F
                            * (float) boatEntity.getDamageWobbleSide()));
        }
        float bubbleWobble = boatEntity.interpolateBubbleWobble(tickDelta);
        if (!MathHelper.approximatelyEquals(bubbleWobble, 0.0F)) {
            matrixStack.multiply(new Quaternionf().setAngleAxis(
                    bubbleWobble * (float) (Math.PI / 180.0), 1.0F, 0.0F, 1.0F));
        }

        if (level <= 1) {
            this.renderVanillaBoat(boatEntity, tickDelta, matrixStack, vertexConsumerProvider, light, pair);
        } else {
            // Ship models are authored in the frame +X = bow, +Y = up, +Z = starboard
            matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
            ModelPart ship = this.shipModels[level];
            if (ship != null) {
                VertexConsumer shipConsumer = vertexConsumerProvider.getBuffer(
                        RenderLayer.getEntityCutoutNoCull(this.getShipTexture(boatEntity, level)));
                ship.render(matrixStack, shipConsumer, light, OverlayTexture.DEFAULT_UV);
            }
            this.renderShipParts(matrixStack, vertexConsumerProvider, light, level, state);
        }
        matrixStack.pop();

        super.render(boatEntity, yaw, tickDelta, matrixStack, vertexConsumerProvider, light);
    }

    private void renderVanillaBoat(BoatEntity boatEntity, float tickDelta, MatrixStack matrixStack,
                                   VertexConsumerProvider vertexConsumerProvider, int light,
                                   Pair<Identifier, CompositeEntityModel<BoatEntity>> pair) {
        CompositeEntityModel<BoatEntity> model = pair.getSecond();
        matrixStack.push();
        matrixStack.scale(-1.0F, -1.0F, 1.0F);
        matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
        model.setAngles(boatEntity, tickDelta, 0.0F, -0.1F, 0.0F, 0.0F);
        VertexConsumer hullConsumer = vertexConsumerProvider.getBuffer(model.getLayer(pair.getFirst()));
        model.render(matrixStack, hullConsumer, light, OverlayTexture.DEFAULT_UV);
        if (!boatEntity.isSubmergedInWater()) {
            VertexConsumer waterConsumer = vertexConsumerProvider.getBuffer(RenderLayer.getWaterMask());
            if (model instanceof ModelWithWaterPatch modelWithWaterPatch) {
                modelWithWaterPatch.getWaterPatch().render(matrixStack, waterConsumer, light, OverlayTexture.DEFAULT_UV);
            }
        }
        matrixStack.pop();
        // Level 1: a single small part sits on the vanilla deck, as before
        int state = stateOf(boatEntity);
        if (FurnaceBoatMod.countActiveParts(state) > 0) {
            float deckY = boatEntity.getVariant() == BoatEntity.Type.BAMBOO
                    ? FurnaceBoatMod.RAFT_DECK_Y
                    : FurnaceBoatMod.BOAT_DECK_Y;
            VertexConsumer consumer = vertexConsumerProvider.getBuffer(RenderLayer.getEntityCutoutNoCull(BoatPartsModel.TEXTURE));
            // Same matrix order as the 1.1.x renderer: the part hangs down from y = 0 and is flipped upright
            matrixStack.push();
            matrixStack.translate(0.0F, -deckY / 16.0F, 0.0F);
            matrixStack.scale(-1.0F, -1.0F, 1.0F);
            matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
            for (int part : PART_RENDER_ORDER) {
                if (!FurnaceBoatMod.isPartActive(state, part)) {
                    continue;
                }
                this.renderSmallPart(matrixStack, consumer, light, part, 0.0F, 0.0F);
            }
            matrixStack.pop();
        }
    }

    private static final int[] PART_RENDER_ORDER = {
            FurnaceBoatMod.PART_INDEX_BED, FurnaceBoatMod.PART_INDEX_CHEST,
            FurnaceBoatMod.PART_INDEX_TABLE, FurnaceBoatMod.PART_INDEX_FURNACE
    };

    private void renderShipParts(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                 int level, int state) {
        if (FurnaceBoatMod.countActiveParts(state) == 0) {
            return;
        }
        boolean big = level >= 4;
        float deckPx = FurnaceBoatMod.LEVEL_DECK_PX[level];
        VertexConsumer consumer = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(
                big ? BoatPartsBigModel.TEXTURE : BoatPartsModel.TEXTURE));
        for (int part : PART_RENDER_ORDER) {
            if (!FurnaceBoatMod.isPartActive(state, part)) {
                continue;
            }
            float xPx = FurnaceBoatMod.getPartX(level, part);
            float zPx = FurnaceBoatMod.getPartZ(level, part);
            if (big) {
                matrices.push();
                matrices.translate(xPx / 16.0F, deckPx / 16.0F, zPx / 16.0F);
                this.bigPart(part).render(matrices, consumer, light, OverlayTexture.DEFAULT_UV);
                matrices.pop();
            } else {
                matrices.push();
                matrices.translate(xPx / 16.0F, deckPx / 16.0F, zPx / 16.0F);
                matrices.scale(-1.0F, -1.0F, 1.0F);
                this.smallPart(part).render(matrices, consumer, light, OverlayTexture.DEFAULT_UV);
                matrices.pop();
            }
        }
    }

    private void renderSmallPart(MatrixStack matrices, VertexConsumer consumer, int light, int part,
                                 float xPx, float zPx) {
        matrices.push();
        matrices.translate(xPx / 16.0F, 0.0F, zPx / 16.0F);
        this.smallPart(part).render(matrices, consumer, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }

    private ModelPart smallPart(int part) {
        return switch (part) {
            case FurnaceBoatMod.PART_INDEX_TABLE -> this.partsModel.getTable();
            case FurnaceBoatMod.PART_INDEX_FURNACE -> this.partsModel.getFurnace();
            case FurnaceBoatMod.PART_INDEX_CHEST -> this.partsModel.getChest();
            default -> this.partsModel.getBed();
        };
    }

    private ModelPart bigPart(int part) {
        return switch (part) {
            case FurnaceBoatMod.PART_INDEX_TABLE -> this.bigPartsModel.getTable();
            case FurnaceBoatMod.PART_INDEX_FURNACE -> this.bigPartsModel.getFurnace();
            case FurnaceBoatMod.PART_INDEX_CHEST -> this.bigPartsModel.getChest();
            default -> this.bigPartsModel.getBed();
        };
    }

    @Override
    protected float getShadowRadius(BoatEntity boatEntity) {
        int level = FurnaceBoatMod.stateLevel(stateOf(boatEntity));
        if (level >= 4) {
            return 2.4F;
        }
        if (level >= 2) {
            return 1.0F;
        }
        return BASE_SHADOW_RADIUS;
    }

    @Override
    public Identifier getTexture(BoatEntity boatEntity) {
        int level = FurnaceBoatMod.stateLevel(stateOf(boatEntity));
        return level >= 2 ? this.getShipTexture(boatEntity, level) : this.getVanillaTexture(boatEntity);
    }
}
