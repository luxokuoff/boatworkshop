package com.maksim.furnaceboat.mixin;

import com.maksim.furnaceboat.FurnaceBoatMod;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.ChestBoatEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BoatEntity.class)
public abstract class BoatEntityMixin {
    @Shadow
    private boolean pressingForward;

    @Shadow
    private double fallVelocity;

    @Shadow
    private double waterLevel;

    private boolean furnaceboat$partsDropped;

    private boolean furnaceboat$isVanillaChestBoat() {
        return (Object) this instanceof ChestBoatEntity;
    }

    /**
     * Seats depend on the boat level and installed parts (stored in command tags).
     * Chest boats keep their own vanilla override of this method.
     */
    @Inject(method = "getMaxPassengers", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$getMaxPassengers(CallbackInfoReturnable<Integer> cir) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        cir.setReturnValue(FurnaceBoatMod.getSeatCount((BoatEntity) (Object) this));
    }

    /**
     * Seats are aligned with the deck layout (the rear passenger sits on the bed when it is active,
     * big ships have a helm seat on the quarterdeck and four passenger seats).
     * Chest boats keep the vanilla seat (0.15 blocks forward).
     */
    @Inject(method = "getPassengerAttachmentPos", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$getPassengerAttachmentPos(Entity passenger, EntityDimensions dimensions, float scaleFactor,
                                                       CallbackInfoReturnable<Vec3d> cir) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        cir.setReturnValue(FurnaceBoatMod.getPassengerSeatPosition((BoatEntity) (Object) this, passenger, dimensions));
    }

    /**
     * When the boat is destroyed (broken by hits, fall damage, etc.) the installed parts, the chest
     * contents, the bed of the installed colour and (for level 2+) the upgraded boat itself drop as items.
     * Runs before the entity is actually removed, while its position and attachments are still available.
     */
    @Inject(method = "remove", at = @At("HEAD"))
    private void furnaceboat$dropPartsOnRemoval(Entity.RemovalReason reason, CallbackInfo ci) {
        if (this.furnaceboat$partsDropped || this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        if (FurnaceBoatMod.dropInstalledParts((BoatEntity) (Object) this, reason)) {
            this.furnaceboat$partsDropped = true;
        }
    }

    /**
     * Command tags (level and part positions) are read from NBT after the entity is constructed,
     * so the hitbox has to be recalculated once the custom data is in place.
     */
    @Inject(method = "readCustomDataFromNbt", at = @At("TAIL"))
    private void furnaceboat$afterReadCustomData(NbtCompound nbt, CallbackInfo ci) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        BoatEntity self = (BoatEntity) (Object) this;
        FurnaceBoatMod.ensurePartPositions(self);
        self.calculateDimensions();
    }

    /**
     * Upgraded boats (level 2+) do not break when falling and never drop planks/sticks:
     * only the accumulated fall distance is tracked as usual.
     */
    @Inject(method = "fall", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$fall(double heightDifference, boolean onGround, BlockState state, BlockPos landedPosition,
                                  CallbackInfo ci) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        BoatEntity self = (BoatEntity) (Object) this;
        if (FurnaceBoatMod.getBoatLevel(self) < 2) {
            return;
        }
        this.fallVelocity = self.getVelocity().y;
        if (!self.hasVehicle()) {
            if (onGround) {
                self.fallDistance = 0.0F;
            } else if (!self.getWorld().getFluidState(self.getBlockPos().down()).isIn(FluidTags.WATER)
                    && heightDifference < 0.0) {
                self.fallDistance -= (float) heightDifference;
            }
        }
        ci.cancel();
    }

    /**
     * The water-level scan of big ships (level 4-5) has to use the small physical height instead of the
     * tall 2-block interaction hitbox (see {@link FurnaceBoatMod#getShipWaterHeightBelow}).
     */
    @Inject(method = "getWaterHeightBelow", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$getWaterHeightBelow(CallbackInfoReturnable<Float> cir) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        BoatEntity self = (BoatEntity) (Object) this;
        if (FurnaceBoatMod.stateLevel(FurnaceBoatMod.resolveState(self)) >= 4) {
            cir.setReturnValue(FurnaceBoatMod.getShipWaterHeightBelow(self, (float) this.fallVelocity));
        }
    }

    /**
     * Big ships have a tall interaction hitbox, but the water checks must use the low hull height,
     * otherwise the ship is treated as constantly submerged.
     */
    @Inject(method = "checkBoatInWater", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$checkBoatInWater(CallbackInfoReturnable<Boolean> cir) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        BoatEntity self = (BoatEntity) (Object) this;
        if (FurnaceBoatMod.stateLevel(FurnaceBoatMod.resolveState(self)) < 4) {
            return;
        }
        Box box = self.getBoundingBox();
        int minX = MathHelper.floor(box.minX);
        int maxX = MathHelper.ceil(box.maxX);
        int minY = MathHelper.floor(box.minY);
        int maxY = MathHelper.ceil(box.minY + 0.001);
        int minZ = MathHelper.floor(box.minZ);
        int maxZ = MathHelper.ceil(box.maxZ);
        boolean found = false;
        this.waterLevel = -Double.MAX_VALUE;
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (int x = minX; x < maxX; x++) {
            for (int y = minY; y < maxY; y++) {
                for (int z = minZ; z < maxZ; z++) {
                    mutable.set(x, y, z);
                    FluidState fluidState = self.getWorld().getFluidState(mutable);
                    if (fluidState.isIn(FluidTags.WATER)) {
                        float height = (float) y + fluidState.getHeight(self.getWorld(), mutable);
                        this.waterLevel = Math.max((double) height, this.waterLevel);
                        found |= box.minY < (double) height;
                    }
                }
            }
        }
        cir.setReturnValue(found);
    }

    @Inject(method = "getUnderWaterLocation", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$getUnderWaterLocation(CallbackInfoReturnable<BoatEntity.Location> cir) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        BoatEntity self = (BoatEntity) (Object) this;
        if (FurnaceBoatMod.stateLevel(FurnaceBoatMod.resolveState(self)) < 4) {
            return;
        }
        Box box = self.getBoundingBox();
        double top = box.minY + (double) FurnaceBoatMod.SHIP_WATERLINE_OFFSET + 0.001;
        int minX = MathHelper.floor(box.minX);
        int maxX = MathHelper.ceil(box.maxX);
        int minY = MathHelper.floor(top);
        int maxY = MathHelper.ceil(top);
        int minZ = MathHelper.floor(box.minZ);
        int maxZ = MathHelper.ceil(box.maxZ);
        boolean found = false;
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (int x = minX; x < maxX; x++) {
            for (int y = minY; y < maxY; y++) {
                for (int z = minZ; z < maxZ; z++) {
                    mutable.set(x, y, z);
                    FluidState fluidState = self.getWorld().getFluidState(mutable);
                    if (fluidState.isIn(FluidTags.WATER) && top < (double) ((float) mutable.getY() + fluidState.getHeight(self.getWorld(), mutable))) {
                        if (!fluidState.isStill()) {
                            cir.setReturnValue(BoatEntity.Location.UNDER_FLOWING_WATER);
                            return;
                        }
                        found = true;
                    }
                }
            }
        }
        cir.setReturnValue(found ? BoatEntity.Location.UNDER_WATER : null);
    }

    /**
     * Big ships only push players who are really inside the fitted hull (see
     * {@link FurnaceBoatMod#shouldSkipShipPush}). Skipping the push also keeps the ship itself from
     * drifting away from a player who stands on its deck or climbs its ladder.
     */
    @Inject(method = "pushAwayFrom", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$pushAwayFrom(Entity entity, CallbackInfo ci) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        if (FurnaceBoatMod.shouldSkipShipPush((BoatEntity) (Object) this, entity)) {
            ci.cancel();
        }
    }

    /** Picking an upgraded boat gives the upgraded boat item (with its level), not a plain boat. */
    @Inject(method = "getPickBlockStack", at = @At("HEAD"), cancellable = true)
    private void furnaceboat$getPickBlockStack(CallbackInfoReturnable<ItemStack> cir) {
        if (this.furnaceboat$isVanillaChestBoat()) {
            return;
        }
        BoatEntity self = (BoatEntity) (Object) this;
        int level = FurnaceBoatMod.stateLevel(FurnaceBoatMod.resolveState(self));
        if (level >= 2) {
            cir.setReturnValue(FurnaceBoatMod.createUpgradedBoatStack(FurnaceBoatMod.getBoatItem(self), level));
        }
    }

    /**
     * Level 5 ships have an unfurled sail: the forward paddle thrust is increased by 6.25%,
     * which raises the terminal speed from 8.0 to 8.5 blocks/s.
     */
    @Inject(method = "updatePaddles", at = @At("TAIL"))
    private void furnaceboat$sailSpeedBoost(CallbackInfo ci) {
        if (this.furnaceboat$isVanillaChestBoat() || !this.pressingForward) {
            return;
        }
        BoatEntity self = (BoatEntity) (Object) this;
        if (FurnaceBoatMod.stateLevel(FurnaceBoatMod.resolveState(self)) < 5) {
            return;
        }
        float yawRad = -self.getYaw() * (float) (Math.PI / 180.0);
        double extra = 0.04 * 0.0625;
        self.setVelocity(self.getVelocity().add(
                (double) MathHelper.sin(yawRad) * extra, 0.0, (double) MathHelper.cos(yawRad) * extra));
    }
}
