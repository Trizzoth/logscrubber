package dev.logscrubber.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.logscrubber.LogScrubberMod;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class MinecraftCloseMixin {
    @Inject(method = "close", at = @At("TAIL"))
    private void logscrubber$onClose(CallbackInfo ci) {
        LogScrubberMod.onClientStopping();
    }
}
