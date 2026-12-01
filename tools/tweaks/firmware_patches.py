#!/usr/bin/env python3
"""Generate tiny, exact-file-gated patch recipes for one firmware release.

The firmware is a captured /system, or a compatibility log's system/ folder (which has the
ODEX but not the APKs: pass their hashes from its tilepad-compat.txt with --compat-log).
Only offsets, changed instructions and hashes ship. No OEM APK/ODEX is bundled.
Consent and nav operations are derived from the local Cabinwright MIT patches.
"""
import argparse
import hashlib
import re
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class Dex:
    def __init__(self, source):
        self.source = source
        if source[:8] != b"dey\n036\0":
            raise ValueError("Expected ODEX 036")
        self.start, self.size = struct.unpack_from("<II", source, 8)
        self.data = source[self.start:self.start + self.size]
        if self.data[:8] != b"dex\n035\0" or zlib.adler32(self.data[12:]) != self.u4(8):
            raise ValueError("Bad optimized DEX checksum")
        count, table = struct.unpack_from("<II", self.data, 56)
        self.strings = []
        for i in range(count):
            _, at = self.uleb(self.u4(table + i * 4))
            self.strings.append(self.data[at:self.data.index(0, at)].decode())
        count, table = struct.unpack_from("<II", self.data, 64)
        self.types = [self.strings[self.u4(table + i * 4)] for i in range(count)]
        count, table = struct.unpack_from("<II", self.data, 72)
        self.protos = []
        for i in range(count):
            _, result, params = struct.unpack_from("<III", self.data, table + i * 12)
            args = [] if params == 0 else [self.types[struct.unpack_from("<H", self.data, params + 4 + j * 2)[0]] for j in range(self.u4(params))]
            self.protos.append("(" + "".join(args) + ")" + self.types[result])
        count, table = struct.unpack_from("<II", self.data, 88)
        self.methods = []
        for i in range(count):
            owner, proto, name = struct.unpack_from("<HHI", self.data, table + i * 8)
            self.methods.append((self.types[owner], self.strings[name], self.protos[proto]))
        self.code = {}
        count, table = struct.unpack_from("<II", self.data, 96)
        for i in range(count):
            at = self.u4(table + i * 32 + 24)
            if not at:
                continue
            sizes = []
            for _ in range(4):
                n, at = self.uleb(at)
                sizes.append(n)
            for _ in range(sizes[0] + sizes[1]):
                _, at = self.uleb(at)
                _, at = self.uleb(at)
            for size in sizes[2:]:
                index = 0
                for _ in range(size):
                    diff, at = self.uleb(at)
                    index += diff
                    _, at = self.uleb(at)
                    code, at = self.uleb(at)
                    if code:
                        self.code[self.methods[index]] = self.start + code + 16

    def u4(self, at):
        return struct.unpack_from("<I", self.data, at)[0]

    def uleb(self, at):
        n = 0
        for shift in range(0, 35, 7):
            b = self.data[at]
            at += 1
            n |= (b & 127) << shift
            if b < 128:
                return n, at
        raise ValueError("Bad ULEB")

    def method(self, owner, name, proto):
        return self.code[(owner, name, proto)]


def sha(data):
    return hashlib.sha256(data).hexdigest()


def check_md5(data, expected):
    if hashlib.md5(data).hexdigest() != expected:
        raise ValueError("Capture differs from supported stock file")


# Stock MD5 of each release's patched files, as checked when its recipes were made.
RELEASES = {
    "v015": {"RightScreenHome": "a46717495f957dab68b96cf6c9a01d4a", "SystemUI": "2363d6315a05b51064821b8beab7b5fd"},
    "v015-011": {"RightScreenHome": "413a157864dae6df381bc3ebd404d63f", "SystemUI": "936e4364c1dfeed98f45b5ceb3e21c11"},
    "v016": {"RightScreenHome": "4789932842938078386a21aecc77c984", "SystemUI": "3fba390d4485277ab882bff1d006fc55"},
    "kia-v015": {"RightScreenHome": "8c06f56597970d09ab369cfd8cc8c28d", "SystemUI": "8abb72b9715bc8e4746ac9ee3b03ab39"},
    # Kia V015.011's ODEX files are V015.012's; only SystemUI.apk differs, so its recipes pair that APK.
    "kia-v015-011": {"RightScreenHome": "8c06f56597970d09ab369cfd8cc8c28d", "SystemUI": "8abb72b9715bc8e4746ac9ee3b03ab39"},
    "v012": {"RightScreenHome": "0fadc5cc2249cd8a9508cce2b618a30c", "SystemUI": "85104c851b0132076bf06ca91463a761"},
    "v014": {"RightScreenHome": "171442e0f279ea18061d8c322c12cfa3", "SystemUI": "3399eed9cd71d1c5dc1e70026e0c61f9"},
    # Hyundai's non-EV image (HYUNDAI.USA, e.g. the Sonata DN8), as Kia's KIA.USA is the Sorento's.
    "dn8-v015": {"RightScreenHome": "4b299b74ee9851fee1043ed6ae24bf97", "SystemUI": "5fa30499aaed5fe28e8b0552c27341b2"},
    # KIA.USA is shared by the Sorento and Niro EV; ECOKMC above is a separate image.
    "kia-base-v015": {"RightScreenHome": "bd97b438aeb3d9c77510b5e2da4234f7", "SystemUI": "084171cb15bb28ebd4d4f4fe7aa98e26"},
    # ECOHMCSE: Hyundai's separate EV image for the IONIQ 6 (CE).
    "ce-v015": {"RightScreenHome": "cc1bd5131bee221ea3b5ed24a1c1d31a", "SystemUI": "d842714d6066f3985bd44c0e6a8b7da0"},
    "ce-v016": {"RightScreenHome": "e326ce15730514ee1609e336804c3038", "SystemUI": "fb50f031bb3fdd188a9227ca64b6d649"},
    # HYUNDAI.USA V016 (the Palisade LX2): DN8's image at V016, the same code as V016's.
    "base-v016": {"RightScreenHome": "ea0e68dd35b21ee611ac6fba1c4c44d7", "SystemUI": "7b143ed53768e8ecdfc2403ec1e60282"},
    "kia-v016": {"RightScreenHome": "43b5ac4ab9f68b1b02f8d764105d6dff", "SystemUI": "0e6d6f8bb06ef960ada9db7db005166a"},
    "v014-011": {"RightScreenHome": "cf9cfabe0acaa65579c2545b66ad889a", "SystemUI": "4fd43eac619670612c7d2cc3a00f5295"},
}
# Obfuscated names, the nav branches (code units into f(ZZ)Z, the branch, the goto it becomes),
# and start()'s consent call with the register holding `this`. V015, V016 and Kia V015 share them;
# V012 was obfuscated differently, f(ZZ)Z is one unit shorter and start() has one more register.
V015_NAMES = {"right": "Lcom/mobis/splitscreen/right/k/r;", "osd": "Lcom/mobis/splitscreen/right/r/i;",
              "osdEntry": "13081900", "consentAgree": "dc",
              "consentCall": "f8200f00450029002dff", "consentThis": 5,
              "nav": [(0x39, "33174000", "29004000"), (0x5b, "38070300", "29000300")]}
NAMES = {
    "v012": {"right": "Lcom/mobis/splitscreen/right/l/r;", "osd": "Lcom/mobis/splitscreen/right/s/i;",
             "osdEntry": "13071900", "consentAgree": "cX",
             "consentCall": "f8200f00460029002eff", "consentThis": 6,
             "nav": [(0x39, "33173f00", "29003f00"), (0x5a, "38070300", "29000300")]},
    # V015's RightScreenHome names; SystemUI's consent controller is E, and its start() has seven
    # registers, so `this` is v6.
    "dn8-v015": {"right": "Lcom/mobis/splitscreen/right/k/r;", "osd": "Lcom/mobis/splitscreen/right/r/i;",
                 "osdEntry": "13081900", "consentAgree": "dc", "consentClass": "Lcom/android/systemui/consentscreen/E;",
                 "consentCall": "f8200f0046002900fbfe", "consentThis": 6,
                 "nav": [(0x39, "33174000", "29004000"), (0x5b, "38070300", "29000300")]},
}

# KIA.USA's patched methods have the DN8 names, anchors and registers.
NAMES["kia-base-v015"] = dict(NAMES["dn8-v015"])
# V014 has V015's RightScreenHome names and consent anchor, but its nav method still writes the
# field V015 calls a method for, as V012's does, and the consent agreement is cY.
NAMES["v014"] = dict(V015_NAMES, nav=NAMES["v012"]["nav"], consentAgree="cY")
# V014.011: V014's, with the consent methods renamed one along (the agreement is db).
NAMES["v014-011"] = dict(NAMES["v014"], consentAgree="db")


def apk_sha(firmware, path, apk_hashes):
    apk = firmware / path.removeprefix("/system/")
    return sha(apk.read_bytes()) if apk.is_file() else apk_hashes[path]


def write_recipe(out, name, release, path, apk_path, apk_sha256, stock, groups):
    dex = Dex(stock)
    lines = [f"# Exact stock file of firmware {release}; generated by firmware_patches.py",
             "path=" + path, "apkPath=" + apk_path, "apkSha256=" + apk_sha256,
             "stockSha256=" + sha(stock), "dexOffset=" + str(dex.start), "dexSize=" + str(dex.size)]
    for feature, operations in groups.items():
        lines.append(feature + "=" + ";".join(f"{at},{before.hex()},{after.hex()}" for at, before, after in operations))
        for at, before, after in operations:
            assert len(before) == len(after) and stock[at:at + len(before)] == before
    out.mkdir(parents=True, exist_ok=True)
    (out / name).write_text("\n".join(lines) + "\n")


def generate(firmware, out, release, apk_hashes=None):
    apk_hashes = apk_hashes or {}
    app = firmware / "app"
    stock = (app / "RightScreenHome.odex").read_bytes()
    check_md5(stock, RELEASES[release]["RightScreenHome"])
    dex = Dex(stock)
    names = NAMES.get(release, V015_NAMES)
    owner = names["right"]
    nav_at = dex.method(owner, "f", "(ZZ)Z")
    nav = [(nav_at + unit * 2, bytes.fromhex(branch), bytes.fromhex(goto)) for unit, branch, goto in names["nav"]]
    # Gate all standard OSD requests, then block the shared OSD entry and renderer
    # as well, including callers which bypass canShowSSOsd (e.g. forced OSDs).
    at = dex.method(owner, "canShowSSOsd", "(ZZZ)Z")
    popover = [(at, stock[at:at + 4], bytes.fromhex("12000f00"))]
    osd = names["osd"]
    at = dex.method(osd, "d", "(IIZ)V")
    assert stock[at:at + 4] == bytes.fromhex(names["osdEntry"])
    popover.append((at, stock[at:at + 4], bytes.fromhex("0e000000")))
    at = dex.method(osd, "handleShow", "()V")
    assert stock[at:at + 2] == bytes.fromhex("1200")
    popover.append((at, stock[at:at + 2], bytes.fromhex("0e00")))
    write_recipe(out, f"right-{release}.properties", release, "/system/app/RightScreenHome.odex", "/system/app/RightScreenHome.apk",
                 apk_sha(firmware, "/system/app/RightScreenHome.apk", apk_hashes), stock, {"nav": nav, "popover": popover})

    app = firmware / "priv-app"
    stock = (app / "SystemUI.odex").read_bytes()
    check_md5(stock, RELEASES[release]["SystemUI"])
    dex = Dex(stock)
    # Only the boot-time call: start()'s T(0) becomes dc(), the agreement path factory mode and the
    # welcome screen already take. T(I) itself stays, since the same window is the driver picker
    # (a profile change, a profile's password after the car was off) and the post-update notice.
    consent_class = names.get("consentClass", "Lcom/android/systemui/consentscreen/D;")
    method = (consent_class, names["consentAgree"], "()V")
    index = dex.methods.index(method)
    anchor = bytes.fromhex(names["consentCall"])
    assert stock.count(anchor) == 1
    at = stock.index(anchor)
    # The call must be in start(), and dc() must get start()'s own `this`: the last register
    # (registers minus ins). A wrong one passes another value as `this`, and dc()'s first field
    # read crashes SystemUI at boot.
    start = dex.method(consent_class, "start", "()V")
    registers, ins = struct.unpack_from("<HH", stock, start - 16)
    units = struct.unpack_from("<I", stock, start - 4)[0]
    assert start <= at < start + units * 2, "the consent call isn't in start()"
    assert names["consentThis"] == registers - ins, f"start()'s this is v{registers - ins}, not v{names['consentThis']}"
    before = stock[at:at + 6]
    after = bytes.fromhex("7010") + struct.pack("<HH", index, names["consentThis"])
    consent = [(at, before, after)]
    write_recipe(out, f"consent-{release}.properties", release, "/system/priv-app/SystemUI.odex", "/system/priv-app/SystemUI.apk",
                 apk_sha(firmware, "/system/priv-app/SystemUI.apk", apk_hashes), stock, {"consent": consent})

    # The track swap edits the key 34/35 lines every model's layout shares, so its
    # recipe names no file: the runtime targets the layouts the car loaded.
    for path in sorted((firmware / "usr/keylayout").glob("daudio_*_base.kl")):
        text = path.read_text()
        assert len(re.findall(r"(?m)^key\s+34\s+CHANNEL_UP\b", text)) == 1, path
        assert len(re.findall(r"(?m)^key\s+35\s+CHANNEL_DOWN\b", text)) == 1, path
    (out / "tracks.properties").write_text("kind=tracks\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("firmware", type=Path, help="A captured /system, or a compatibility log's system/ folder")
    parser.add_argument("release", choices=sorted(RELEASES), help="Which release it is (names the recipes)")
    parser.add_argument("--compat-log", type=Path, help="tilepad-compat.txt, for APK hashes the folder lacks")
    parser.add_argument("--out", type=Path, default=ROOT / "nemesis-package/tweaks/patches")
    args = parser.parse_args()
    hashes = {}
    if args.compat_log:
        for line in args.compat_log.read_text().splitlines():
            key, _, value = line.partition("=")
            if key.endswith(".apk"):
                hashes[key] = value
    generate(args.firmware, args.out, args.release, hashes)
