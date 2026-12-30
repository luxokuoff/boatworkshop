package com.maksim.furnaceboat.mixin;

import com.maksim.furnaceboat.FurnaceBoatMod;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.ChestBoatEntity;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives upgraded boats a bigger hitbox: about 2x2 blocks at levels 2-3 and an oriented
 * 4 blocks wide x 6 blocks long x 2 blocks tall box at levels 4-5 (rotates with the ship yaw).
 * Plain boats only: chest boats stay vanilla.
 */
@Mixin(Entity.class)
public abstract class EntityDimensionsMixin {
    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$getDimensions(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if ((Object) this instanceof BoatEntity boat && !((Object) this instanceof ChestBoatEntity)) {
            cir.setReturnValue(FurnaceBoatMod.getBoatDimensions(boat));
        }
    }

    @Inject(method = "calculateBoundingBox", at = @At("RETURN"), cancellable = true)
    private void furnaceboat$calculateBoundingBox(CallbackInfoReturnable<Box> cir) {
        if ((Object) this instanceof BoatEntity boat && !((Object) this instanceof ChestBoatEntity)) {
            Box oriented = FurnaceBoatMod.getOrientedShipBox(boat);
            if (oriented != null) {
                cir.setReturnValue(oriented);
            }
        }
    }
}
