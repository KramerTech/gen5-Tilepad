#!/usr/bin/env python3
"""Tilepad 2's file tweaks as one LivePatch dex pack, checked against every archived firmware image.

  python3 -I tools/livepatch/corpus_port.py <porter dir> <work dir>

<porter dir> is tools/livepatch/build_porter.sh's output. The pack is made from Tilepad's own V015
recipes: the captured V015 ODEX files, patched as Tilepad 1 patches them and deodexed by porter,
against their stock. For each archived image that porter can't port without help, an override is
made from that image's own recipe result (porter/Ov.java). Then porter's device() (the code the
head unit runs) ports the pack to every image, and each result must disassemble to that image's
recipe result, apart from debug lines and the dead code after a return at a method's entry. An
override that fails that on the build it was made from is left out of the pack, so the head unit
refuses that build instead of mis-porting it. Writes <work dir>/pack and <work dir>/report.json.
Firmware and logs are OEM code: the work dir stays outside the repository.
"""
import hashlib, json, re, shutil, subprocess, sys, zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ARCHIVE = Path.home() / "workspace/gen5-tilepad-compat-logs"
CACHE = ARCHIVE / ".cache"
APPS = {"RightScreenHome": "app", "SystemUI": "priv-app"}
DEBUG = re.compile(r"^\s*(\.line|\.prologue|\.local|\.end local|\.restart local)\b")


def porter(cp, *args, check=True):
    r = subprocess.run(["java", "-Xmx4g", "-cp", cp, *map(str, args)], capture_output=True, text=True)
    if check and r.returncode:
        raise SystemExit(f"{args[0]} {args[1] if len(args) > 1 else ''} failed:\n{r.stdout[-2000:]}\n{r.stderr[-3000:]}")
    return r


def recipes():
    out = []
    for f in sorted((ROOT / "nemesis-package/tweaks/patches").glob("*.properties")):
        p = dict(l.split("=", 1) for l in f.read_text().splitlines() if "=" in l and not l.startswith("#"))
        if "stockSha256" in p:
            p["recipe"] = f.name
            out.append(p)
    return out


def patched(stock, recipe):
    """What Tilepad 1 writes: every tweak in the recipe on (PatchManager.transform)."""
    b = bytearray(stock)
    for feature in ("consent", "nav", "popover"):
        for op in filter(None, recipe.get(feature, "").split(";")):
            at, before, after = op.split(",")
            at, before, after = int(at), bytes.fromhex(before), bytes.fromhex(after)
            assert b[at:at + len(before)] == before, (recipe["recipe"], feature, at)
            b[at:at + len(after)] = after
    s, n = int(recipe["dexOffset"]), int(recipe["dexSize"])
    b[s + 8:s + 12] = zlib.adler32(bytes(b[s + 12:s + n])).to_bytes(4, "little")
    return bytes(b)


def tree(root):
    return {p.relative_to(root).as_posix(): p.read_text() for p in root.rglob("*.smali")}


def comparable(text):
    """Without debug lines, and with each method that returns at its entry cut after that return."""
    out, started, returned = [], False, False
    for line in text.splitlines():
        t = line.strip()
        if DEBUG.match(line):
            continue
        if t.startswith(".method"):
            started = returned = False
        elif t.startswith(".end method"):
            returned = False
        elif returned:
            continue
        elif t and not t.startswith((".", ":", "#")) and not started:
            if t.startswith("return"):
                returned = True
            elif not t.startswith("const"):
                started = True
        out.append(line)
    return "\n".join(out)


def main(porter_dir, work):
    cp = (porter_dir / "classpath").read_text().strip()
    work.mkdir(parents=True, exist_ok=True)
    capture = Path(next(l.strip() for l in (ARCHIVE / "references.txt").read_text().splitlines()
                        if l.strip() and not l.startswith("#"))).expanduser()
    rs = recipes()
    by_hash = {r["stockSha256"]: r for r in rs}
    images = sorted(d.name for d in CACHE.iterdir() if (d / "odex").is_dir())
    ref = next(i for i in images if hashlib.sha256((CACHE / i / "odex/SystemUI.odex").read_bytes()).hexdigest()
               == hashlib.sha256((capture / "priv-app/SystemUI.odex").read_bytes()).hexdigest())

    def deodex(odex, out, cp_dir):
        if not out.is_dir():
            porter(cp, "porter.Main", "deodex", odex, out, cp_dir)

    def expected(image, app):
        """The image's own Tilepad 1 result, deodexed by porter."""
        odex_dir, d = CACHE / image / "odex", work / "images" / image
        out = d / (app + "_expected")
        if not out.is_dir():
            stock = (odex_dir / (app + ".odex")).read_bytes()
            d.mkdir(parents=True, exist_ok=True)
            (d / (app + ".odex")).write_bytes(patched(stock, by_hash[hashlib.sha256(stock).hexdigest()]))
            deodex(d / (app + ".odex"), out, odex_dir)
        return out

    # The pack: V015's stock and Tilepad-patched trees.
    u, pack, apks = work / "universal", work / "pack", work / "apks"
    apks.mkdir(exist_ok=True)
    for app, folder in APPS.items():
        shutil.copy(capture / folder / (app + ".apk"), apks / (app + ".apk"))
        deodex(CACHE / ref / "odex" / (app + ".odex"), u / "ref/stock" / (app + "_smali"), CACHE / ref / "odex")
        shutil.copytree(expected(ref, app), u / "ref/patched" / (app + "_smali"), dirs_exist_ok=True)
        (u / "overrides" / app).mkdir(parents=True, exist_ok=True)
    shutil.rmtree(pack, ignore_errors=True)
    porter(cp, "porter.Main", "pack", u, pack, apks, *APPS)

    def port(image, app):
        odex_dir, d = CACHE / image / "odex", work / "images" / image
        d.mkdir(parents=True, exist_ok=True)
        dz, rep = d / (app + ".dz"), d / (app + ".report.json")
        dz.unlink(missing_ok=True)
        porter(cp, "porter.Main", "device", pack, app, odex_dir / (app + ".odex"), apks / (app + ".apk"), dz, rep, odex_dir, check=False)
        report = json.loads(rep.read_text()) if rep.is_file() else {}
        if not dz.is_file():
            return {"ported": False, "conflicts": report.get("conflicts", []), "refs_differ": report.get("refs_differ", [])}
        (d / (app + ".dex")).write_bytes(zlib.decompress(dz.read_bytes()[16:], -15))
        got = d / (app + "_ported")
        shutil.rmtree(got, ignore_errors=True)
        porter(cp, "porter.Dis", d / (app + ".dex"), got)
        want, have = tree(expected(image, app)), tree(got)
        differ = sorted(k for k in want.keys() | have.keys() if comparable(want.get(k, "")) != comparable(have.get(k, "")))
        return {"ported": True, "exact": not differ, "differ": differ, "overridden": report.get("overridden", 0)}

    # Overrides from the builds porter can't port alone; each must hold on the build it came from.
    first = {(i, a): port(i, a) for i in images for a in APPS}
    dropped = {}
    for (image, app), r in first.items():
        if r["ported"]:
            continue
        o = porter(cp, "porter.Ov", pack, app, CACHE / image / "odex" / (app + ".odex"), apks / (app + ".apk"),
                   expected(image, app), pack / "overrides" / app, CACHE / image / "odex")
        made = re.findall(r"^override (\w+) ", o.stdout, re.M)
        check = port(image, app)
        if not (check["ported"] and check["exact"]):
            for h in made:
                (pack / "overrides" / app / (h + ".smali")).unlink(missing_ok=True)
                dropped[h] = f"{image} {app}: " + ", ".join(check.get("differ") or check.get("conflicts") or ["not exact"])
    final = {f"{i} {a}": port(i, a) for i in images for a in APPS}
    report = {"reference": ref, "overrides": {a: sorted(p.stem for p in (pack / "overrides" / a).glob("*.smali")) for a in APPS},
              "dropped overrides": dropped, "images": final}
    (work / "report.json").write_text(json.dumps(report, indent=1))
    exact = sum(1 for r in final.values() if r["ported"] and r["exact"])
    print(f"reference {ref}; overrides kept {sum(len(v) for v in report['overrides'].values())}, dropped {len(dropped)}")
    for k, r in final.items():
        if not (r["ported"] and r["exact"]):
            print(" ", k, "NOT PORTED " + "; ".join(r["conflicts"]) if not r["ported"] else "DIFFERS " + ", ".join(r["differ"]))
    print(f"{exact} of {len(final)} app builds port exactly to Tilepad 1's result")
    return 0 if all(r["ported"] and r["exact"] for r in final.values() if r["ported"]) else 1


if __name__ == "__main__":
    sys.exit(main(Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve()))
