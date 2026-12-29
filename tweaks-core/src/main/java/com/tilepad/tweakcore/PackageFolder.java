package com.tilepad.tweakcore;

/**
 * Root commands that run a script from an installed NEMESIS package's folder. The script runs as
 * root, so a folder is trusted only once the root shell is inside it: the folder and each file
 * named must be root's, a folder or a plain file, and writable by no one else, or nothing runs and
 * the command says error=untrusted (status 3). The folder itself mustn't be
 * a link: its real path must be its parent's real path and its own name. The parent may be a link
 * (NEMESIS 1.17.4 links /data/nemesis/apps into its storage on /oem_data). Being inside the folder
 * first ties the check to the folder the command then uses. No Android, so it can be tested on the
 * host.
 */
public final class PackageFolder {
    public static final String APPS = "/data/nemesis/apps";
    /** The error word when a package's files aren't root's alone: nothing was run. */
    public static final String UNTRUSTED = "untrusted";

    private PackageFolder() { }

    /** A subshell that goes into dir, checks it and files (relative to it), then runs then. */
    public static String run(String dir, String[] files, String then) {
        StringBuilder list = new StringBuilder(".");
        for (String f : files) list.append(' ').append(f);
        int cut = dir.lastIndexOf('/');
        String parent = cut > 0 ? dir.substring(0, cut) : "/", name = dir.substring(cut + 1);
        return "(cd " + quote(dir) + " || exit 3;"
            + " p=$(cd " + quote(parent) + " && pwd -P) && [ \"$(pwd -P)\" = \"${p%/}\"/" + quote(name) + " ]"
            + " || { echo error=" + UNTRUSTED + "; exit 3; };"
            + " for f in " + list + "; do"
            + " set -- $(ls -ld \"$f\" 2>/dev/null);"
            + " case \"$1\" in d?????????|-?????????) ;; *) echo error=" + UNTRUSTED + "; exit 3;; esac;"
            + " case \"$1\" in ?????w*|????????w*) echo error=" + UNTRUSTED + "; exit 3;; esac;"
            + " [ \"$2\" = root ] || { echo error=" + UNTRUSTED + "; exit 3; };"
            + " done; " + then + ")";
    }

    /** s single-quoted for the root shell. */
    public static String quote(String s) { return "'" + s.replace("'", "'\\''") + "'"; }
}
