# Enable Wireless Features (wireless.projection) 2.0.5

NEMESIS's own package that turns on the head unit's Wi-Fi client (the `android.hardware.wifi`
feature file and `persist.wifi.state=3`, through LivePatch) and the stock wireless CarPlay and
Android Auto features. Tilepad carries it unchanged, so Tilepad and NEMESIS are all a car needs
for Wi-Fi: the Wi-Fi tile and the move from Tilepad 1.3 queue it (`WirelessFeatures.java`).

- Source: https://github.com/xwtk/wireless.projection, commit
  `393e913f47acc0d85c837db415cf386d6d099bc1` (2.0.5 was released at `398e56718d`; the later commits
  only add the README, license and tests). Every file in the zip is byte-identical to that commit's. All of them are source except `bin/nemap.jar`, built from
  `native/NemAp.java` by `native/build.sh`; both are copied here.
- The zip is the NEMESIS store's download
  (`https://portal.xwtk.cloud/nemesis/v1/store/download/wireless.projection/2.0.5`), SHA-256
  `1e79fbb2e687339dab769b209d54a07146bf00acd5e00ff3da8881cce6c42f2c`.
- License: GNU Affero General Public License v3.0 ([LICENSE](LICENSE)). It isn't Tilepad's code;
  Tilepad's package ships it as a separate package beside its own.

A new release: replace the zip, update `WIRELESS_VERSION` and `WIRELESS_SHA256` in
`tools/build_usb_bundles.py`, this README's commit, and `native/` from that commit.
