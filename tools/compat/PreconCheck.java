package com.tilepad;

import com.tilepad.tweakcore.DexIndex;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** tools/compat/precon_check.sh: PreconditioningCheck on each captured /system (the archive's images). */
public class PreconCheck {
    public static void main(String[] dirs) throws Exception {
        int bad = 0;
        for (String dir : dirs) {
            Path framework = Paths.get(dir, "system/framework/automotive.odex"), service = Paths.get(dir, "system/framework/automotive-service.odex");
            if (!Files.isRegularFile(framework) || !Files.isRegularFile(service)) continue;
            PreconditioningCheck.Verdict v = PreconditioningCheck.check(PreconditioningCheck.of(
                DexIndex.of(Files.readAllBytes(framework)), DexIndex.of(Files.readAllBytes(service))), true);
            if (v.result != PreconditioningCheck.Result.VERIFIED || !v.cluster) bad++;
            System.out.println(Paths.get(dir).getFileName() + ": " + v.result + (v.cluster ? "" : ", no battery temperature") + (v.reason.isEmpty() ? "" : " (" + v.reason + ")"));
        }
        System.exit(bad == 0 ? 0 : 1);
    }
}
