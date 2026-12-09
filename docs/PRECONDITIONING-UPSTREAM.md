# Preconditioning upstream integration

Compared Tilepad's original backend with
[paytondevs/gen5w-preconditioning](https://github.com/paytondevs/gen5w-preconditioning),
pinned at [`0e366bdaee27`](https://github.com/paytondevs/gen5w-preconditioning/commit/0e366bdaee2768131e00eba1a5333e961ffd879b).
After replacing only the Java package name, Tilepad's original
`PreconditioningProfile`, `OemVehicleClient`, and `PreconditioningController`
exactly match upstream's initial commit
[`c97fafad688e`](https://github.com/paytondevs/gen5w-preconditioning/commit/c97fafad688e).
Tilepad has independent launcher, trigger, popup and service adaptations, so this
integration ports the useful backend changes instead of merging the application wholesale.

## Imported changes

- Exact firmware profiles for twelve combinations across six head-unit families (Tilepad adds
  three, below). EV6 US 241120 and NEEV US 260903 came later, from upstream's
  [`432e410d`](https://github.com/paytondevs/gen5w-preconditioning/commit/432e410d) and
  [`6ea690f9`](https://github.com/paytondevs/gen5w-preconditioning/commit/6ea690f9) (2026-11-12): their
  software strings and hashes only, with Tilepad's own tests.
  Android API 19, device code, `ro.build.product` (not `Build.PRODUCT` or the
  displayed `ro.build.product2`), and the matching pair of framework hashes must
  all agree. Hashes from different profiles cannot be mixed. HEV/BCM Binder
  descriptors and reply sizes remain checked. The existing Start metadata,
  single Start pulse, maintenance and cancellation sequences are unchanged.
- Per-profile unconfirmed-activation deadlines: five minutes on US EV6 units;
  two minutes on IONIQ 5, IONIQ 6 and Korean EV6. A fresh Active indication at
  the deadline wins. Already-active sessions have no activation timeout. Missing
  or reserved feedback cannot keep an unconfirmed request alive indefinitely.
  Timeout sends cancellation once and retains ownership until cancellation
  succeeds and a fresh Off reading arrives. Failed cancellation remains retryable.
- A one-shot minimum battery-temperature precheck, using the existing cluster
  interface. It verifies the service descriptor, registers a temporary callback,
  requests the array and removes the callback even after an uncertain failure.
  It validates the eight-element reply and minimum-temperature field. There is
  at most one in-flight helper, with an overall 1.8-second deadline, so a hung
  Binder call cannot accumulate threads or indefinitely block the controller.
  Late or unavailable temperature falls back to the existing manual request.
- The tile's battery temperature, from plmelancon's battery monitor (issue #56,
  `plmelancon/gen5-Tilepad` branch `keep-warm-monitor`, `af587e2`), without its
  monitor sheet, raw values or Keep warm. While Tilepad is on screen (the service
  is bound), the same bounded reader runs every 10 seconds on its own thread, so a
  blocked read never holds up the controller; nothing is read while Tilepad isn't
  on screen. A reading older than 45 seconds isn't shown. The tile shows the
  minimum temperature in Automatic Heaters' unit, with a bar to the profile's
  heating threshold that stays empty until the car's conditioning indicator comes on,
  then fills from the reading at that moment (the minimum wanders by a degree on its
  own, which read as progress when it was measured from Start). An ETA from the rate
  since then shows once the battery has warmed 2 °C. The state goes in the status pill. The reading is display only: Start still takes its
  own precheck.
- A ten-second warm advisory, without recording ownership or sending Start.
  Thresholds follow upstream: 20°C for US EV6 and IONIQ 6; 21°C for IONIQ 5 and
  Korean EV6. They are advisories, not guarantees about BMS calibration. The
  popup offers an explicit **Start anyway**; an ordinary duplicate Start or
  another tile tap cannot accept it. READY and Off are rechecked after telemetry
  and before an override. The original one-tap Start and active-session Stop
  actions otherwise remain in place.
- Service reattachment calls the existing bind routine from both `onBind` and
  `onRebind`, and returns true from `onUnbind`. Reopening during a live session
  resumes the existing status binding; an idle unbound service still stops.

Key upstream changes reviewed include `d8bb05a`, `afe9704`, `fb605cf`, `47fc940`,
`6cde3f5`, `3d6b2bb`, `28ec556`, `86ebbb1`, `a7a927c`, `9f7aca6`, `a8303b0`,
`5010bec`, and `edb8f13`. Latest profile constants and matching logic come from
pinned HEAD. The minimal bounded temperature reader comes from `3d6b2bb`, before
scheduler-specific outside-temperature telemetry was added.

## Supported preconditioning identities

| Head unit | Software suffixes |
| --- | --- |
| IONIQ 5 NEEV23 US | 240822*, 251120, 260206, 260507, 260903 |
| IONIQ 5 NEEV US | 240822, 251120, 260507, 260903 |
| IONIQ 5 NEEV CA | 260206†, 260903 |
| IONIQ 5 NEEV KR | 260902 |
| EV6 CVEV US | 241120, 251120, 260507, 260903 |
| EV6 CVEV CA | 260206‡ |
| EV6 CVEV KR | 260902 |
| IONIQ 6 CEEV US | 260507, 260903§ |
| IONIQ 5 NEEV23SE US | inspected code only¶ |

These are exact software/hash combinations, not support for every model year or
firmware with the same suffix, with one rule of Tilepad's own (below, "Rebuilds of inspected code"). †NEEV CA 260206 is also Tilepad's own addition: a compatibility log
(issue 21, a Canadian 2024 IONIQ 5, device `wp_daudioplus_neev_ca`, software
`NEEV.CAN.0000.V015.011.260206`) showed its `automotive.odex` and `automotive-service.odex`
byte-identical to NEEV23 US 260206's, and no difference in the HEV, BCM or cluster interfaces Tilepad
calls across the images compared. It reuses that hash pair and hasn't been tried on the car.
‡EV6 CVEV CA 260206 is Tilepad's own addition too: a compatibility log (issue 22, a Canadian 2024
EV6, device `wp_daudioplus_cvev_ca`, software `CVEV.CAN.0000.V015.011.260206`) showed its
`automotive.odex` and `automotive-service.odex` identical to EV6 US 260507's in every byte except
the source jar's recorded build time and the ODEX header checksum that covers it
(`tools/compat/odex_same.py`): the same embedded DEX, optimized data and dependency SHA-1s. Since
the files aren't byte-identical it has its own hash pair, and as the same code it keeps the US EV6's
five-minute timeout and 20°C threshold. It hasn't been tried on the car. *NEEV23 US 240822 is Tilepad's own addition, not an upstream
profile: a compatibility log (issue 12) showed its `automotive.odex` and `automotive-service.odex`
byte-identical to upstream's NEEV US 240822, so it reuses that hash pair, as upstream's NEEV US
260507 reuses NEEV23 US's. It hasn't been tried on that car. §CEEV US 260903 is Tilepad's own addition too: a compatibility log
(issue 55, a US 2025 IONIQ 6 SEL, device `wp_daudioplus_ceev_us`, software
`CEEV.USA.0000.V016.010.260903`; issue 47 is the same image) showed its `automotive.odex` and
`automotive-service.odex` identical to NEEV23 US 260903's apart from the build time, as with EV6 CVEV
CA. It has its own hash pair and, on the IONIQ 6's own device, the IONIQ 6's two minutes and 20°C. It
hasn't been tried on the car. Evidence and field-testing limits are in the
[pinned compatibility notes](https://github.com/paytondevs/gen5w-preconditioning/blob/0e366bdaee2768131e00eba1a5333e961ffd879b/COMPATIBILITY.md)
and [temperature/timeout notes](https://github.com/paytondevs/gen5w-preconditioning/blob/0e366bdaee2768131e00eba1a5333e961ffd879b/TEMPERATURE-AND-TIMEOUT.md).
The captured `/system/build.prop` contains generic ECOHMC defaults; the live
runtime properties are authoritative. A read-only check on the existing car
confirmed `wp_daudioplus_neev23_us` and
`NEEV23.USA.0000.V015.012.260507`, matching the original framework hash pair.
Compatibility of other Tilepad tweaks is independent; their gates were not broadened.

## Rebuilds of inspected code

Hyundai and Kia rebuild the same release more than once (the IONIQ 6's own image, a Canadian
image), and each rebuild changes the vehicle files' hashes without changing their code. So, besides
the exact pairs, Tilepad accepts a supported device (the table's devices, API 19) whose
`automotive.odex` and `automotive-service.odex` have the same code hashes as an inspected pair. A
code hash (`OdexCode.java`, and `tools/compat/odex_same.py --code` on a computer) is the file's
SHA-256 with two fields zeroed: the ODEX header checksum and the source jar's recorded modification
time, the only fields a rebuild of identical sources changes. The embedded DEX, the optimized data
and every dependency's SHA-1 still count, and a file whose checksum doesn't hold has no code hash.
`PreconditioningProfile.INSPECTED_CODE` lists the four distinct code pairs among the profiles whose
files Tilepad has: NEEV23 US 260507 (which NEEV23 US 260206, NEEV CA 260206 and CEEV US 260507
share), NEEV US 240822, NEEV23 US 260903 (shared by CEEV US 260903) and EV6 US 260507 (shared by
CVEV CA 260206). The software string isn't checked for these, and the device still sets the timeout
and threshold. A different model, or different code, still needs a profile.

¶The IONIQ 5 Disney 100 special edition (issue 64, a 2024 US IONIQ 5, device
`wp_daudioplus_neev23se_us`, software `NEEV23SE.USA.0000.V015.012.260507`) runs the IONIQ 5's own
V015 image: every file Tilepad gates on, `automotive.odex` and `automotive-service.odex` included,
is byte-identical to NEEV23 US 260507's, and the car reports battery conditioning. Only its device
name is its own. So it's a supported device with no hash pair of its own, admitted by the NEEV23 US
260507 code pair, with the IONIQ 5's two minutes and 21°C. It hasn't been tried on the car.

## Firmware no profile names

Tilepad's own, 2026-12-08. Every call preconditioning makes was the same on every archived image
(V012 to V016, Hyundai and Kia: transaction numbers, and `corpus.py method` found the service code
the same), so the exact-hash profiles mostly turned away cars running unchanged code. A firmware
that matches no profile (`PreconditioningGate`) is now checked on the car by name, as porter maps
one build onto another (`DexIndex` reads the DEX inside the two ODEX files; `PreconditioningCheck`
decides):

- Each transaction sent must have its number under its name: `IHEVService` `getHEVStatus` 3,
  `setBattCondEvStation` 62, `setBattCondRouteDis` 65, `setBattCondRemainTime` 66; `IBCMService`
  `getBattCondIndSta` 109; and `HEVService` and `BCMService` must implement them. If not, a call
  could reach another of the car's methods: refused, with no override.
- The status reads ask by `HEVManager$HEVFlag` number: 94 must be `EV_BATTERYCONDITIONING` and 44
  `EV_RDY`; 115 is `BMS_BATTCONDFAILPOPUP` or absent (V012 and V014 have no 115). With those and a
  head unit a profile names, it's verified and works exactly like a profiled car. Otherwise the
  tile says Configure, and a one-time popup explains that the status reports are unconfirmed and
  asks to enable it; the go-ahead is kept per firmware (the two ODEX code hashes), so an update asks
  again.
- The battery temperature reader's cluster calls (`IClusterService` 37, 38, 109 and the listener's
  `onHandleBatteryInfoResp` 16) are checked apart: if they don't hold, only the temperature is left out.

`tools/compat/precon_check.sh` runs the same check over every archived image: all 13 images and
the IONIQ 5 reference capture verify.

## Service and UI boundaries

All control ownership stays in Tilepad's existing `PreconditioningService`, its
serialized worker, private ownership journal and ongoing notification. The
cluster helper is a bounded thread, not another Android service or permanent
subscription. No service, receiver, boot action, alarm or permission was added.
The root star-hold service still only opens Tilepad; moving preconditioning into
that process would couple vehicle ownership to the launcher trigger unnecessarily.

### Sync of 2026-12-08 (upstream [`9e621a5d`](https://github.com/paytondevs/gen5w-preconditioning/commit/9e621a5df8))

Reviewed the 37 commits since the pin. Imported:

- IONIQ 5 NEEV23 US 251120 (`cc5fdd18`, `00b2dda2`): its own hash pair on the NEEV23 US device.
- IONIQ 5 NEEV CA 260903 (`d86b4406`, tested in a car, `95ddd7f9`): the Canadian device on
  `NEEV.CAN.0000.V016.010.260903`, reusing NEEV23 US 260903's hash pair (byte-identical files).
  NEEV CA 260206, Tilepad's own, is unchanged.
- From `472ca956`, its error handling only: when a Start or maintenance command has failed, a read
  that fails afterwards (or an unrecognized indicator) reports that command's error instead of a
  generic "status unavailable"; maintenance is one helper (`maintainIfDue`).

Later the same night: IONIQ 5 NEEV US 251120 from upstream's port #96 (`0b0a57a`): the 2022 US Ioniq 5
on `NEEV.USA.0000.V014.011.251120`, reusing NEEV23 US 251120's hash pair (byte-identical files; issue
72's compatibility log shows the same pair).

And EV6 US 260903, Tilepad's own (issues 62, 63 and 71, not yet tried in a car): Kia's V016 vehicle
files. Every call preconditioning makes has the same transaction code and the same service code as
on every other archived image (HEV 3, 62, 65, 66; BCM 109; the cluster's 37, 38 and 109).

Upstream's compatibility notes (`268119b7`) record two cars, NEEV US 240822 and 260903, on which
Start stays unavailable: they report battery conditioning as not enabled and have no Battery
conditioning setting, so the car has no conditioning to start. Tilepad already refuses Start then
(the car's enabled reading must be 2), so nothing changed for them.

Not imported: upstream 3.0.0's unverified-vehicle mode (`472ca956`: no firmware-hash gate, reads
and a held-down forced Start on any firmware), which Tilepad's exact-hash gating rules out; the
thermal arrive-by estimator and idle temperature logging (`2c83a7ee`); the HMG-API star shortcut,
language packs, battery display units and chart changes; and the descriptor and installer changes.

Not imported earlier: scheduled/automatic Start, the redesigned upstream app and tabs,
installer changes, TUNE remapping, graphs, temperature history, continuous
telemetry polling (beyond the tile's on-screen reading above), or the scheduler's
unverified outside-temperature scaling.
The only popup additions are warm consent and confirmed activation-timeout text.

## Verification

- `sh tools/tweaks/test-host.sh`: pure Java regression/profile tests, installer
  checks, and the two Android/Binder fixture suites below. Compatibility tests
  cover every profile and reject wrong devices, software, APIs and mixed hashes.
- `python3 tools/preconditioning/test_temperature_binder.py`: ten scenarios for
  valid/malformed responses, request/registration/removal failures, dead/wrong
  services, a hung transaction, late results and overlapping reads.
- `python3 tools/preconditioning/test_service_rebind.py`: six scenarios running
  the actual service with Android fixtures: Start, unbind, rebind, idle shutdown,
  explicit warm consent and eligibility loss during temperature collection.
- `sh tools/build_apk.sh --sdk-only`: release compilation against Android API 19,
  DEX 035 generation and verification of the pinned v1 signing certificate.
- Standalone Android lint runs as part of `sh tools/build_apk.sh`.

The debug-only emulator adapter accepts `debug.tilepad.battery_min_c` for testing
warm consent. It is ignored outside the emulator and excluded from release code.
