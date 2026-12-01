package porter;

import java.io.File;
import java.nio.file.Files;

/** Dis <dex> <out dir>: a dex as porter's own smali text (Dex.disassemble at API 17), for comparing trees. */
public final class Dis {
    public static void main(String[] a) throws Exception {
        Main.writeTree(new File(a[1]), Dex.disassemble(Files.readAllBytes(new File(a[0]).toPath()), 17));
    }
}
