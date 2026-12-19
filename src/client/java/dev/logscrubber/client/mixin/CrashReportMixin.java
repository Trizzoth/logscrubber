package dev.logscrubber.client.mixin;

import java.nio.file.Path;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.logscrubber.LogScrubberMod;
import net.minecraft.CrashReport;
import net.minecraft.ReportType;

@Mixin(CrashReport.class)
public abstract class CrashReportMixin {
    @Inject(
        method = "saveToFile(Ljava/nio/file/Path;Lnet/minecraft/ReportType;Ljava/util/List;)Z",
        at = @At("RETURN"))
    private void logscrubber$scrubCrashReport(Path path, ReportType reportType, List<String> extraInfo,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            LogScrubberMod.scrubCrashReport(path);
        }
    }
}
