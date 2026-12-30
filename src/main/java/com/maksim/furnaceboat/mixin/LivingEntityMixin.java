package com.maksim.furnaceboat.mixin;

import com.maksim.furnaceboat.FurnaceBoatMod;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A player standing on the deck of a big ship must not push the ship away (nor be pushed by it):
 * the ship's oriented hitbox contains the deck where the player stands.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$isPushable(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof PlayerEntity player && FurnaceBoatMod.isDeckRider(player)) {
            cir.setReturnValue(false);
        }
    }
}
