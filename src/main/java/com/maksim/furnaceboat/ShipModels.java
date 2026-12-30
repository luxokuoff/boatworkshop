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
 * Blocky voxel ship models for boat levels 2-5, built from cuboids and drawn on the 512x256
 * ship atlases ({@code ship_<wood>_l<level>.png}, 128x128 tiles of tiling 16px textures).
 * <p>
 * Model frame: 1 px = 1/16 block, +X = bow, +Y = up (y = 0 is the waterline), +Z = starboard
 * (the ladder side), -Z = port. The renderer adds the waterline offset and rotates the model with
 * the boat yaw, so the geometry here is static.
 * <p>
 * Atlas tile order: 0 deck planks, 1 material (stone bricks / copper / iron), 2 hull planks,
 * 3 trim (stripped log / dark wood), 4 sail (white wool), 5 flag (red wool), 6 ladder, 7 dark planks.
 */
public final class ShipModels {
    private static final int TILE = 128;
    private static final int DECK = 0;
    private static final int MAT = 1;
    private static final int HULL = 2;
    private static final int TRIM = 3;
    private static final int SAIL = 4;
    private static final int FLAG = 5;
    private static final int LADDER = 6;
    private static final int DARK = 7;

    private ShipModels() {
    }

    public static EntityModelLayer layer(int level) {
        return new EntityModelLayer(Identifier.of(FurnaceBoatMod.MOD_ID, "ship_l" + level), "main");
    }

    /** Builds the textured model data for the ship of the given level (2..5). */
    public static TexturedModelData getTexturedModelData(int level) {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        ModelPartBuilder b = ModelPartBuilder.create();
        switch (level) {
            case 2 -> buildBarge(b);
            case 3 -> buildCorvette(b);
            case 4, 5 -> buildFrigate(b, level == 5);
            default -> {
            }
        }
        root.addChild("hull", b, ModelTransform.NONE);
        return TexturedModelData.of(data, 512, 256);
    }

    /**
     * Adds a box spanning [x0..x1] x [y0..y1] x [z0..z1] (model pixels) painted from the given
     * atlas tile. Long boxes are split along X so that every UV region fits into one 128x128 tile;
     * the texture offset of each piece is kept continuous with the tiling 16px pattern.
     */
    private static void box(ModelPartBuilder b, int tile, int x0, int y0, int z0, int x1, int y1, int z1) {
        int minX = Math.min(x0, x1);
        int dx = Math.abs(x1 - x0);
        int minY = Math.min(y0, y1);
        int dy = Math.abs(y1 - y0);
        int minZ = Math.min(z0, z1);
        int dz = Math.abs(z1 - z0);
        if (dx <= 0 || dy <= 0 || dz <= 0) {
            return;
        }
        int tx = (tile % 4) * TILE;
        int ty = (tile / 4) * TILE;
        // UV region of one cuboid is 2*(dx+dz) wide and (dy+dz) tall. A pattern offset of up to
        // 15 px is added to U for a seamless continuation across split pieces.
        int maxPieceX = 56 - dz;
        if (maxPieceX < 1) {
            maxPieceX = 1;
        }
        int offset = 0;
        while (offset < dx) {
            int piece = Math.min(maxPieceX, dx - offset);
            b.uv(tx + (offset % 16), ty);
            b.cuboid(minX + offset, minY, minZ, piece, dy, dz);
            offset += piece;
        }
    }

    // ------------------------------------------------------------------
    // Level 2: barge (stone + wood), 2.9 blocks long, deck at y = 4
    // ------------------------------------------------------------------
    private static void buildBarge(ModelPartBuilder b) {
        // Hull: stone bottom, wooden deck on top (top face at y = 4)
        box(b, MAT, -20, -4, -8, 20, 3, 8);
        box(b, DECK, -19, 3, -8, 19, 4, 8);
        for (int s = -1; s <= 1; s += 2) {
            int zIn = 8 * s;
            int zOut = 10 * s;
            // stone side wall below the gunwale
            box(b, MAT, -20, -3, zIn, 20, 4, zOut);
            // wooden gunwale above the deck
            box(b, HULL, -20, 4, zIn, 20, 7, zOut);
            // low railings with posts
            box(b, TRIM, -19, 8, 9 * s, 19, 9, 10 * s);
            for (int x = -18; x <= 18; x += 6) {
                box(b, TRIM, x, 7, 9 * s, x + 1, 8, 10 * s);
            }
        }
        // Raised pointed bow
        box(b, MAT, 20, -2, -6, 24, 6, 6);
        box(b, HULL, 20, 6, -6, 24, 7, 6);
        box(b, MAT, 24, 0, -3, 27, 8, 3);
        box(b, TRIM, 24, 8, -3, 27, 9, 3);
        box(b, TRIM, 20, 7, -6, 20, 9, 6);
        // Raised pointed stern (mirror)
        box(b, MAT, -24, -2, -6, -20, 6, 6);
        box(b, HULL, -24, 6, -6, -20, 7, 6);
        box(b, MAT, -27, 0, -3, -24, 8, 3);
        box(b, TRIM, -27, 8, -3, -24, 9, 3);
        box(b, TRIM, -20, 7, -6, -20, 9, 6);
    }

    // ------------------------------------------------------------------
    // Level 3: corvette (copper + wood), raised bow with stem and bowsprit,
    // raised stern, short mast with a furled sail and a pennant, deck at y = 5
    // ------------------------------------------------------------------
    private static void buildCorvette(ModelPartBuilder b) {
        // Hull: copper bottom, wooden upper hull, deck top at y = 5
        box(b, MAT, -19, -4, -8, 19, 1, 8);
        box(b, DECK, -19, 1, -8, 19, 5, 8);
        for (int s = -1; s <= 1; s += 2) {
            box(b, MAT, -19, -3, 8 * s, 19, 3, 10 * s);
            box(b, HULL, -19, 3, 8 * s, 19, 8, 10 * s);
            box(b, TRIM, -19, 8, 9 * s, 19, 9, 10 * s);
            for (int x = -18; x <= 18; x += 6) {
                box(b, TRIM, x, 8, 9 * s, x + 1, 9, 10 * s);
            }
        }
        // High bow with a stem post and a bowsprit
        box(b, MAT, 19, -2, -6, 23, 6, 6);
        box(b, MAT, 23, 0, -3, 27, 9, 3);
        box(b, HULL, 19, 6, -6, 23, 7, 6);
        box(b, DARK, 26, 0, -2, 29, 12, 2);
        box(b, TRIM, 29, 8, -1, 34, 10, 1);
        // Raised stern
        box(b, MAT, -23, -2, -6, -19, 7, 6);
        box(b, HULL, -23, 7, -6, -19, 8, 6);
        box(b, MAT, -27, 1, -3, -23, 9, 3);
        box(b, TRIM, -27, 9, -3, -23, 10, 3);
        box(b, TRIM, -23, 8, -4, -23, 10, 4);
        // Short mast on the deck with a yard, a furled sail and a pennant
        int mastX = 15;
        box(b, TRIM, mastX, 5, -1, mastX + 2, 36, 1);
        box(b, TRIM, mastX - 1, 29, -9, mastX + 3, 31, 9);
        box(b, SAIL, mastX - 1, 26, -8, mastX + 3, 30, 8);
        box(b, FLAG, mastX + 2, 31, 0, mastX + 9, 35, 1);
    }

    // ------------------------------------------------------------------
    // Level 4-5: iron mini-frigate, 6 blocks long, deck at y = 12, quarterdeck at y = 20.
    // Level 5 adds the unfurled sail.
    // ------------------------------------------------------------------
    private static void buildFrigate(ModelPartBuilder b, boolean sailOut) {
        // --- Hull (iron plating), flaring upwards ---
        box(b, MAT, -42, -8, -18, 42, -2, 18);
        box(b, MAT, -45, -2, -21, 45, 4, 21);
        box(b, MAT, -46, 4, -23, 46, 10, 23);
        // bow block, tip and stem post
        box(b, MAT, 46, 2, -15, 49, 10, 15);
        box(b, MAT, 49, 4, -9, 51, 11, 9);
        box(b, DARK, 50, 2, -2, 53, 16, 2);
        // main deck (top face at y = 12)
        box(b, DECK, -46, 10, -23, 46, 12, 23);
        // forecastle cap over the bow
        box(b, MAT, 46, 10, -15, 49, 15, 15);
        box(b, TRIM, 45, 15, -16, 50, 16, 16);
        // --- Bulwarks (rail walls) and cap rails around the main deck ---
        for (int s = -1; s <= 1; s += 2) {
            box(b, MAT, -46, 10, 23 * s, 46, 15, 25 * s);
            box(b, TRIM, -46, 15, 22 * s, 46, 16, 25 * s);
            // bow rail pieces closing the gap between hull side and forecastle
            box(b, MAT, 46, 10, 15 * s, 47, 15, 17 * s);
        }
        // --- Transom and quarterdeck (poop deck, top face at y = 20) ---
        box(b, MAT, -49, 6, -17, -46, 20, 17);
        box(b, MAT, -48, 10, -24, -37, 19, 24);
        box(b, DECK, -48, 19, -24, -37, 20, 24);
        // quarterdeck railings on both sides and across the stern
        for (int s = -1; s <= 1; s += 2) {
            box(b, TRIM, -48, 20, 23 * s, -37, 24, 25 * s);
            box(b, TRIM, -48, 22, 23 * s, -46, 24, 25 * s);
        }
        box(b, TRIM, -50, 20, -25, -48, 24, 25);
        box(b, TRIM, -49, 20, -17, -47, 21, 17);
        // two steps from the main deck up to the quarterdeck
        box(b, TRIM, -37, 12, -6, -36, 16, 6);
        box(b, TRIM, -39, 16, -6, -37, 18, 6);
        // --- Helm wheel on the quarterdeck ---
        box(b, TRIM, -47, 23, -6, -46, 33, 6);
        box(b, DARK, -46, 27, -2, -44, 29, 2);
        // --- Chimney above the furnace (starboard side, x 24..32, z 10..18) ---
        box(b, MAT, 25, 24, 11, 31, 36, 17);
        box(b, DARK, 24, 36, 10, 32, 39, 18);
        // --- Mast, yard, furled/unfurled sail and pennant ---
        int mastX = 30;
        box(b, TRIM, mastX, 12, -1, mastX + 2, 56, 1);
        box(b, DARK, mastX, 12, -2, mastX + 2, 15, 2);
        box(b, TRIM, mastX - 1, 40, -22, mastX + 3, 42, 22);
        if (sailOut) {
            // level 5: the big white sail is set
            box(b, SAIL, mastX + 1, 17, -20, mastX + 3, 40, 20);
            box(b, SAIL, mastX + 3, 21, -17, mastX + 4, 36, 17);
        } else {
            // level 4: the sail is furled around the yard
            box(b, SAIL, mastX - 1, 36, -20, mastX + 3, 40, 20);
        }
        box(b, FLAG, mastX + 2, 51, 0, mastX + 12, 55, 1);
        box(b, FLAG, mastX + 2, 52, 0, mastX + 8, 54, 1);
        // --- Wooden oars through the ports (both sides) ---
        for (int s = -1; s <= 1; s += 2) {
            for (int x : new int[]{-30, -18, 18}) {
                box(b, TRIM, x, 4, 25 * s, x + 2, 6, 36 * s);
                box(b, HULL, x - 1, 3, 35 * s, x + 3, 7, 42 * s);
            }
        }
        // --- Ladder on the starboard side (model z = +28..+29), x -6..6, up to the deck ---
        box(b, DARK, -6, 0, 28, -5, 16, 29);
        box(b, DARK, 5, 0, 28, 6, 16, 29);
        for (int y = 1; y <= 13; y += 3) {
            box(b, LADDER, -5, y, 28, 5, y + 2, 29);
        }
    }
}
