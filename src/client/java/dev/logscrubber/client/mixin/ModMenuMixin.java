package dev.logscrubber.client.mixin;

import java.lang.reflect.Field;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.logscrubber.LogScrubberMod;

@Mixin(targets = "com.terraformersmc.modmenu.ModMenu", remap = false)
public abstract class ModMenuMixin {
    @Inject(method = "onInitializeClient", at = @At("RETURN"), require = 0, remap = false)
    private void logscrubber$hideSelf(CallbackInfo ci) {
        if (!LogScrubberMod.hidesSelf()) {
            return;
        }
        try {
            Class<?> type = Class.forName("com.terraformersmc.modmenu.ModMenu", false, getClass().getClassLoader());
            remove(type, "MODS");
            remove(type, "ROOT_MODS");
            Field count = type.getDeclaredField("cachedDisplayedModCount");
            count.setAccessible(true);
            count.setInt(null, -1);
        } catch (Throwable ignored) {
            // Mod Menu is optional; a different version just keeps its normal list.
            // shortcut: reaches into Mod Menu's internal maps; revisit if Mod Menu adds a hide API.
        }
    }

    private static void remove(Class<?> type, String fieldName) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(fieldName);
        field.setAccessible(true);
        if (field.get(null) instanceof Map<?, ?> mods) {
            mods.remove(LogScrubberMod.MOD_ID);
        }
    }
}
