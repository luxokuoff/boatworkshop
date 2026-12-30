package com.maksim.furnaceboat.mixin;

import com.maksim.furnaceboat.FurnaceBoatMod;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.ChestBoatEntity;
import net.minecraft.entity.vehicle.VehicleEntity;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Destroyed upgraded boats (level 2+) drop themselves as an upgraded boat item (with their level)
 * instead of the plain boat item. The drop itself happens in the removal hook of {@code BoatEntity}.
 */
@Mixin(VehicleEntity.class)
public abstract class VehicleEntityMixin {
    @Inject(method = "killAndDropItem", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$killAndDropItem(Item selfAsItem, CallbackInfo ci) {
        if ((Object) this instanceof BoatEntity boat && !((Object) this instanceof ChestBoatEntity)
                && FurnaceBoatMod.getBoatLevel(boat) >= 2) {
            boat.kill();
            ci.cancel();
        }
    }
}
