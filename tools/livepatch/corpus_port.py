#!/usr/bin/env python3
"""Tilepad 2's file tweaks as LivePatch dex packs, one per tweak, checked against every archived image.

  python3 -I tools/livepatch/corpus_port.py [--fp] <porter dir> <work dir>

--fp makes fingerprint packs (descriptor 1.3): no stock code, only each stock class's fingerprint
and the patch's own lines, which is what Tilepad can ship.

<porter dir> is tools/livepatch/build_porter.sh's output. Each tweak's pack is made from Tilepad's own
V015 recipes: the captured V015 ODEX file, patched as Tilepad 1 patches it for that tweak alone and
deodexed by porter, against its stock. Navigation Handle and Pop-Over both patch RightScreenHome, so
LivePatch chains them; their packs must change different methods, and this checks that they do. For each archived image that porter can't port without help, an override is
made from that image's own recipe result (porter/Ov.java). Then porter's device() (the code the
head unit runs) ports the pack to every image, and each result must disassemble to that image's
recipe result, apart from debug lines and the dead code after a return at a method's entry. An
override that fails that on the build it was made from is left out of the pack, so the head unit
refuses that build instead of mis-porting it. Writes <work dir>/<tweak>/pack and <work dir>/report.json.
Firmware and logs are OEM code: the work dir stays outside the repository.
"""
import hashlib, json, re, shutil, subprocess, sys, zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ARCHIVE = Path.home() / "workspace/gen5-tilepad-compat-logs"
CACHE = ARCHIVE / ".cache"
APPS = {"RightScreenHome": "app", "SystemUI": "priv-app"}
# Each tweak's own package: the app it patches and the recipe features it applies.
TWEAKS = {"consent": "SystemUI", "nav": "RightScreenHome", "popover": "RightScreenHome"}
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


def patched(stock, recipe, features):
    """What Tilepad 1 writes with these tweaks on (PatchManager.transform)."""
    b = bytearray(stock)
    for feature in features:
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
    apks = work / "apks"
    apks.mkdir(exist_ok=True)
    for app, folder in APPS.items():
        shutil.copy(capture / folder / (app + ".apk"), apks / (app + ".apk"))

    def deodex(odex, out, cp_dir):
        if not out.is_dir():
            porter(cp, "porter.Main", "deodex", odex, out, cp_dir)

    def stock_tree(image, app):
        out = work / "images" / image / (app + "_stock")
        deodex(CACHE / image / "odex" / (app + ".odex"), out, CACHE / image / "odex")
        return out

    def expected(image, app, tweak):
        """The image's own Tilepad 1 result with this tweak alone, deodexed by porter."""
        odex_dir, d = CACHE / image / "odex", work / "images" / image
        out = d / f"{app}_{tweak}_expected"
        if not out.is_dir():
            stock = (odex_dir / (app + ".odex")).read_bytes()
            d.mkdir(parents=True, exist_ok=True)
            (d / f"{app}_{tweak}.odex").write_bytes(patched(stock, by_hash[hashlib.sha256(stock).hexdigest()], [tweak]))
            deodex(d / f"{app}_{tweak}.odex", out, odex_dir)
        return out

    def changed(app, tweak):
        """The methods this tweak's patch changes on the reference build, as class->method lines."""
        a, b = tree(stock_tree(ref, app)), tree(expected(ref, app, tweak))
        out = set()
        for k in a:
            if a[k] != b[k]:
                ma = dict(re.findall(r"^(\.method [^\n]*)\n(.*?)^\.end method", a[k], re.S | re.M))
                mb = dict(re.findall(r"^(\.method [^\n]*)\n(.*?)^\.end method", b[k], re.S | re.M))
                out |= {k + " " + m for m in ma if comparable(ma[m]) != comparable(mb.get(m, ""))}
        return out

    def run(tweak):
        app, w = TWEAKS[tweak], work / tweak
        u, pack = w / "universal", w / "pack"
        shutil.rmtree(w, ignore_errors=True)
        shutil.copytree(stock_tree(ref, app), u / "ref/stock" / (app + "_smali"))
        shutil.copytree(expected(ref, app, tweak), u / "ref/patched" / (app + "_smali"))
        (u / "overrides" / app).mkdir(parents=True)
        porter(cp, "porter.Main", "pack", *(["--fp"] if FP else []), u, pack, apks, app)
        # Ov reads the stock code, which a fingerprint pack doesn't carry: a plain pack, never shipped.
        plain = pack
        if FP:
            plain = w / "plain"
            porter(cp, "porter.Main", "pack", u, plain, apks, app)

        def port(image):
            odex_dir, d = CACHE / image / "odex", w / "images" / image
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
            want, have = tree(expected(image, app, tweak)), tree(got)
            differ = sorted(k for k in want.keys() | have.keys() if comparable(want.get(k, "")) != comparable(have.get(k, "")))
            return {"ported": True, "exact": not differ, "differ": differ, "overridden": report.get("overridden", 0)}

        # Overrides from the builds porter can't port alone; each must hold on the build it came from.
        dropped = {}
        for image in images:
            if port(image)["ported"]:
                continue
            o = porter(cp, "porter.Ov", plain, app, CACHE / image / "odex" / (app + ".odex"), apks / (app + ".apk"),
                       expected(image, app, tweak), pack / "overrides" / app, CACHE / image / "odex")
            made = re.findall(r"^override (\w+) ", o.stdout, re.M)
            check = port(image)
            if not (check["ported"] and check["exact"]):
                for h in made:
                    (pack / "overrides" / app / (h + ".smali")).unlink(missing_ok=True)
                    dropped[h] = f"{image}: " + ", ".join(check.get("differ") or check.get("conflicts") or ["not exact"])
        final = {image: port(image) for image in images}
        return {"app": app, "methods": sorted(changed(app, tweak)),
                "overrides": sorted(p.stem for p in (pack / "overrides" / app).glob("*.smali")),
                "dropped overrides": dropped, "images": final}

    report = {"reference": ref, "tweaks": {t: run(t) for t in TWEAKS}}
    nav, pop = set(report["tweaks"]["nav"]["methods"]), set(report["tweaks"]["popover"]["methods"])
    report["nav and popover share methods"] = sorted(nav & pop)
    (work / "report.json").write_text(json.dumps(report, indent=1))
    print(f"reference {ref}")
    ok = not (nav & pop)
    for t, r in report["tweaks"].items():
        exact = sum(1 for x in r["images"].values() if x["ported"] and x["exact"])
        print(f"{t} ({r['app']}): changes {len(r['methods'])} method(s); {len(r['overrides'])} override(s) kept,"
              f" {len(r['dropped overrides'])} dropped; {exact} of {len(r['images'])} images port exactly")
        for image, x in r["images"].items():
            if not x["ported"]:
                print(f"  {image}: refused: " + "; ".join(x["conflicts"] + x["refs_differ"]))
            elif not x["exact"]:
                ok = False
                print(f"  {image}: DIFFERS: " + ", ".join(x["differ"]))
    print("nav and popover change different methods" if not (nav & pop) else f"nav and popover share {sorted(nav & pop)}")
    return 0 if ok else 1


if __name__ == "__main__":
    FP = sys.argv[1] == "--fp"
    args = sys.argv[2:] if FP else sys.argv[1:]
    sys.exit(main(Path(args[0]).resolve(), Path(args[1]).resolve()))
