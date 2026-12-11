package com.tilepad.recovery;

import com.tilepad.tweakcore.Files;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.Adler32;

/** One-time repair for the two exact Tilepad 1.x outputs captured on CVEV USA 260507. */
public final class Ev6Cleanup {
    public static void main(String[] args) {
        try {
            if (args.length != 2 || !("check".equals(args[0]) || "apply".equals(args[0])))
                throw new IOException("Expected check or apply and the system root.");
            repair(new File(args[1]).getCanonicalFile(), "apply".equals(args[0]));
        } catch (Exception e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    private static void repair(File system, boolean apply) throws Exception {
        // Stock APK SHA-256, captured Tilepad 1.x output SHA-256, and the kia-v015 recipe.
        Target ui = new Target(system, "priv-app/SystemUI",
            "bc9221f6d643502a28c77bcc206a5b8244f8e586ab64e627f3c88a75be9d958c",
            "04cbb05bbf94836833967f3b8ca6ceb69b6ab35aa599a6051bf23f44a6ce17e1",
            "f4da7c511780b6241be3f27d90e66f0050e2537b70778250ed71135da12fa45b",
            675260, "198250,f8200f004500,7010b0090500");
        Target panel = new Target(system, "app/RightScreenHome",
            "a966fa4eaba143058f953a2c077810bc4e70cd250b3597fe057f239bd0fd9579",
            "833566090c02888be422d5d47fd54a0228c43c673a2e9ea2b8b1fc172c594cea",
            "2069238c2b1881dd1fa45e15ed62aaadf0bbe6c53f9d5e27e4e15fd5f3a1053e",
            1913960, "322370,33174000,29004000", "322438,38070300,29000300",
            "320892,123a1201,12000f00", "1081852,13081900,0e000000", "1079560,1200,0e00");
        Target[] targets = {ui, panel};
        for (Target target : targets) target.check();
        if (!apply) return;

        // Stage both verified outputs before replacing either file. Each rename is atomic. If
        // interrupted between renames, the next run accepts the factory file and repairs the other.
        try {
            for (Target target : targets) target.stage();
            for (Target target : targets) target.verifyInput();
            for (Target target : targets) target.commit();
        } finally {
            for (Target target : targets) if (target.temp != null) target.temp.delete();
        }
    }

    private static final class Target {
        final File apk, odex;
        final String apkHash, oldHash, stockHash;
        final int dexSize;
        final String[] edits;
        String inputHash;
        byte[] restored;
        File temp;

        Target(File system, String path, String apkHash, String oldHash, String stockHash,
               int dexSize, String... edits) {
            apk = new File(system, path + ".apk");
            odex = new File(system, path + ".odex");
            this.apkHash = apkHash;
            this.oldHash = oldHash;
            this.stockHash = stockHash;
            this.dexSize = dexSize;
            this.edits = edits;
        }

        void check() throws IOException {
            if (!apk.equals(apk.getCanonicalFile()) || !odex.equals(odex.getCanonicalFile())
                    || !apkHash.equals(Files.hash(apk)))
                throw new IOException("Unexpected APK or redirected path for " + odex);
            byte[] bytes = Files.read(odex);
            inputHash = Files.hash(bytes);
            if (stockHash.equals(inputHash)) {
                System.out.println(odex + ": already factory stock");
                return;
            }
            if (!oldHash.equals(inputHash)) throw new IOException("Unexpected file hash for " + odex + ": " + inputHash);
            for (String edit : edits) {
                String[] fields = edit.split(",");
                int offset = Integer.parseInt(fields[0]);
                byte[] original = hex(fields[1]), patched = hex(fields[2]);
                if (!Arrays.equals(patched, Arrays.copyOfRange(bytes, offset, offset + patched.length)))
                    throw new IOException("Unexpected legacy patch bytes for " + odex);
                System.arraycopy(original, 0, bytes, offset, original.length);
            }
            // The old patcher recomputed the embedded DEX Adler-32 at ODEX offset 40 + 8.
            Adler32 adler = new Adler32();
            adler.update(bytes, 52, dexSize - 12);
            long checksum = adler.getValue();
            for (int i = 0; i < 4; i++) bytes[48 + i] = (byte) (checksum >>> (8 * i));
            if (!stockHash.equals(Files.hash(bytes))) throw new IOException("Factory hash check failed for " + odex);
            restored = bytes;
            System.out.println(odex + ": verified restoration to factory stock");
        }

        void stage() throws Exception {
            if (restored == null) return;
            temp = File.createTempFile("." + odex.getName() + "-tilepad-", ".tmp", odex.getParentFile());
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(restored);
                out.getFD().sync();
            }
            if (new ProcessBuilder("chown", "0:0", temp.getPath()).start().waitFor() != 0
                    || new ProcessBuilder("chmod", "0644", temp.getPath()).start().waitFor() != 0
                    || !stockHash.equals(Files.hash(temp)))
                throw new IOException("Could not stage verified factory file for " + odex);
        }

        void verifyInput() throws IOException {
            if (!odex.equals(odex.getCanonicalFile()) || !inputHash.equals(Files.hash(odex)))
                throw new IOException("File changed while preparing the repair: " + odex);
        }

        void commit() throws Exception {
            if (temp == null) return;
            if (!temp.renameTo(odex) || new ProcessBuilder("sync").start().waitFor() != 0
                    || !stockHash.equals(Files.hash(odex)))
                throw new IOException("Could not confirm restoration of " + odex + ". Check the log before retrying.");
            System.out.println(odex + ": restored and verified");
        }
    }

    private static byte[] hex(String value) {
        byte[] bytes = new byte[value.length() / 2];
        for (int i = 0; i < bytes.length; i++)
            bytes[i] = (byte) Integer.parseInt(value.substring(2 * i, 2 * i + 2), 16);
        return bytes;
    }
}
