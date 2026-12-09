package com.tilepad;

import android.os.Build;
import com.tilepad.tweakcore.DexIndex;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.reflect.Method;

/**
 * Whether Battery Preconditioning may talk to this car. A profile's exact firmware (or inspected
 * code) is admitted as before. Any other firmware is checked by name (PreconditioningCheck): when
 * everything holds it works like a profiled car, with nothing said about it; when only the status
 * flags or the model can't be confirmed, the driver enables it once from the tile (Configure),
 * per firmware; when a call doesn't hold, never. Blocking file reads: off the main thread.
 */
final class PreconditioningGate {
    enum Status { ADMITTED, NEEDS_CONSENT, INCOMPATIBLE }
    static final String NEEDS_CONSENT_DETAIL = "Battery Preconditioning hasn't been set up for this car's software yet.";
    static final String INCOMPATIBLE_DETAIL = "Vehicle interface version differs from the inspected firmware";
    private static final String AUTOMOTIVE = "/system/framework/automotive.odex", SERVICE = "/system/framework/automotive-service.odex";

    private static boolean decided, profiled;
    private static PreconditioningCheck.Verdict verdict;
    private static String fingerprint = "";
    /** The firmware fingerprint the driver enabled it for (the launcher's "preconConsent"). */
    private static volatile String consented = "";

    private PreconditioningGate() { }

    static void setConsent(String value) { consented = value == null ? "" : value; }

    static synchronized Status status() {
        decide();
        if (profiled) return Status.ADMITTED;
        if (verdict == null || verdict.result == PreconditioningCheck.Result.INCOMPATIBLE) return Status.INCOMPATIBLE;
        if (verdict.result == PreconditioningCheck.Result.VERIFIED) return Status.ADMITTED;
        return fingerprint.equals(consented) ? Status.ADMITTED : Status.NEEDS_CONSENT;
    }

    /** The battery temperature reader's cluster calls hold (always, on a profiled car). */
    static synchronized boolean clusterReadable() {
        decide();
        return profiled || verdict != null && verdict.cluster;
    }

    /** What the driver's go-ahead is kept against: this firmware's two code hashes. */
    static synchronized String fingerprint() { decide(); return fingerprint; }

    private static void decide() {
        if (decided) return;
        try {
            String automotive = StockHashes.sha256(AUTOMOTIVE), service = StockHashes.sha256(SERVICE);
            String automotiveCode = OdexCode.hash(AUTOMOTIVE), serviceCode = OdexCode.hash(SERVICE);
            fingerprint = (automotiveCode != null ? automotiveCode : automotive) + ":" + (serviceCode != null ? serviceCode : service);
            int sdk = Build.VERSION.SDK_INT;
            profiled = PreconditioningProfile.matchesFirmware(sdk, Build.DEVICE, software(), automotive, service)
                // A rebuild of inspected files, differing only in build time, runs the same code.
                || PreconditioningProfile.matchesInspectedCode(sdk, Build.DEVICE, automotiveCode, serviceCode);
            if (!profiled && sdk == 19) {
                verdict = PreconditioningCheck.check(PreconditioningCheck.of(DexIndex.of(read(AUTOMOTIVE)), DexIndex.of(read(SERVICE))),
                    PreconditioningProfile.supportsDevice(sdk, Build.DEVICE));
                if (verdict.result != PreconditioningCheck.Result.VERIFIED)
                    android.util.Log.i("tilepad-precon", "firmware check: " + verdict.result + " (" + verdict.reason + ")");
            }
            decided = true;
        } catch (Exception e) {
            // Unreadable files: asked again next time, and refused meanwhile.
            verdict = null;
        }
    }

    /** ro.build.product (Build.PRODUCT is ro.product.name). */
    private static String software() throws Exception {
        Method get = Class.forName("android.os.SystemProperties").getMethod("get", String.class);
        return (String) get.invoke(null, "ro.build.product");
    }

    private static byte[] read(String path) throws Exception {
        File file = new File(path);
        byte[] out = new byte[(int) file.length()];
        try (InputStream in = new FileInputStream(file)) {
            int at = 0;
            for (int n; at < out.length && (n = in.read(out, at, out.length - at)) > 0;) at += n;
            if (at != out.length) throw new java.io.IOException("Short read of " + path);
        }
        return out;
    }
}
