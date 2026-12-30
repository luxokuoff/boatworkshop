package com.maksim.furnaceboat.mixin;

import com.maksim.furnaceboat.FurnaceBoatMod;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Players standing on the deck of a level 4-5 ship hover above the water (no gravity, their client
 * keeps them on the moving deck), which looks like "floating" to the vanilla anti-cheat. Reset the
 * floating counter for deck riders so they are not kicked for flying.
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Shadow
    private boolean floating;

    @Shadow
    private int floatingTicks;

    @Inject(method = "onPlayerMove", at = @At("TAIL"))
    private void furnaceboat$deckRiderNotFloating(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        if (this.floating && FurnaceBoatMod.isDeckRider(this.player)) {
            this.floating = false;
            this.floatingTicks = 0;
        }
    }
}
