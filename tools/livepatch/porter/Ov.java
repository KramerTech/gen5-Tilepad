package porter;

import java.io.File;
import java.util.*;

/**
 * Ov <pack> <app> <target odex> <target apk> <expected tree> <overrides out> <class path dir>...
 * For each method the pack patches whose body on this build differs from the pack's stock: the
 * build's own patched method (from <expected tree>, Tilepad's recipe result deodexed by porter),
 * in the pack's names, written as overrides/<app>/<hash>.smali under the hash porter reports.
 * Names are learned exactly as device() learns them.
 */
public final class Ov {
    public static void main(String[] a) throws Exception {
        File pk = new File(a[0]); String app = a[1];
        List<String> dirs = Arrays.asList(a).subList(6, a.length);
        Map<String, String> tgt = Dex.text(Dex.deodexCached(new File(a[2]), dirs));
        Map<String, String> stock = Main.unzipTree(new File(pk, "ref/" + app + ".zip"));
        Map<String, String> patched = new LinkedHashMap<String, String>(stock);
        patched.putAll(Main.readTree(new File(pk, "patched/" + app)));
        Map<String, Smali.Cls> A = Smali.fromTexts(stock), P = Smali.fromTexts(patched), T = Smali.fromTexts(tgt),
            E = Smali.fromTexts(Main.readTree(new File(a[4])));
        Learn m = new Learn(A, T);
        m.run();
        Names names = new Names(m.clsMap(), m.memMap(), Main.refRes(pk, app, new File(a[3])));
        names.asup = Port.supers(A);
        names.tsup = Port.supers(T);
        File out = new File(a[5]);
        int written = 0;
        for (Map.Entry<String, Smali.Cls> pe : P.entrySet()) {
            String cname = pe.getKey();
            Smali.Cls ac = A.get(cname), pc = pe.getValue();
            if (ac == null || ac.text().equals(pc.text())) continue;
            String tname = Names.get(names.cls, cname);
            Smali.Cls tc = T.get(tname), ec = E.get(tname);
            Map<String, List<String>> am = ac.methods(), pm = pc.methods();
            for (Map.Entry<String, List<String>> me : pm.entrySet()) {
                String k = me.getKey();
                if (!am.containsKey(k) || Smali.canon(am.get(k)).equals(Smali.canon(me.getValue()))) continue;
                List<String> tref = null, eref = null;
                for (Smali.Seg s : tc.segs)
                    if (s.kind.equals("method") && Smali.msig(names.defToRef(tname, s.lines.get(0))).equals(k))
                        tref = names.segTo(tname, s.lines, true);
                for (Smali.Seg s : ec.segs)
                    if (s.kind.equals("method") && Smali.msig(names.defToRef(tname, s.lines.get(0))).equals(k))
                        eref = names.segTo(tname, s.lines, true);
                if (tref == null || eref == null) throw new IllegalStateException(cname + "->" + k + " not found on this build");
                if (Port.sameShape(am.get(k), tref)) continue; // stock body: the pack's own edit applies
                String h = Port.bodyHash(tref);
                StringBuilder b = new StringBuilder("# " + cname + "->" + k + " as Tilepad patches it on a build whose stock body hashes to " + h + "\n");
                // A patch that returns at the entry (after constants only) leaves the stock body as
                // dead code. It isn't needed, and its references are what a partial name map gets wrong.
                boolean started = false, returned = false;
                for (String l : eref) {
                    String t = l.trim();
                    if (t.startsWith(".line") || t.equals(".prologue")) continue; // debug info only
                    if (returned && !t.startsWith(".end method")) continue;
                    b.append(l).append('\n');
                    boolean instruction = !t.isEmpty() && !t.startsWith(".") && !t.startsWith(":") && !t.startsWith("#");
                    if (instruction && !started) {
                        if (t.startsWith("return")) returned = true;
                        else if (!t.startsWith("const")) started = true;
                    }
                }
                Py.writeText(new File(out, h + ".smali"), b.toString());
                System.out.println("override " + h + " " + cname + "->" + k);
                written++;
            }
        }
        System.out.println(written + " overrides");
    }
}
