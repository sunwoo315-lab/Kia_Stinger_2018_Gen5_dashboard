# Kia Stinger 2018 Gen5 Head Unit Project

## ⚠️ Important: the navigation unit alone cannot provide engine/OBD data

**On this 2018 Kia Stinger 2.2 diesel (LGE Gen5), the navigation unit alone receives only basic vehicle status messages: speed, ignition/engine state, DTE/odometer, gear lever, outside temperature and drive mode.**

- **RPM, coolant, boost, engine oil, DPF (soot/temperature/differential pressure/regen), TPMS, battery voltage/current/SOC/SOH, MAF, rail pressure, injection timing, EGT, etc. are NOT available from the navigation unit.**
- Those values require a **Bluetooth/USB OBD-II adapter (ELM327 etc.)**; the dashboard app also uses the OBD adapter as its primary source.
- Direct ADB measurement: the MICOM→IVI UART carried **zero `0x88xx` engine CAN frames**, and the MICOM did **not respond** to IVI CAN-data requests `TMU_ASK_CAN_DATA (0x0723)` / `ASK_CAN_DATA (0x8222)`. See [`apps/docs/CHANGELOG.md`](apps/docs/CHANGELOG.md) section 0v.
- The 20 `0x88xx` engine-CAN forwarders in the MICOM firmware are blocked by the `0xfedf2f9a` bit2 gate. Even if that gate is opened by a firmware patch, only **a subset** (RPM, coolant, boost, engine oil, FCO, ATF/gear, etc.) becomes available via the navigation unit; **DPF, TPMS, battery, MAF, rail pressure, EGT, etc. still require OBD-II UDS**.
- If another model such as the G70 shows engine values on its navigation screen, that is a **platform/gateway firmware difference** (whether those signals are forwarded), not a hardware difference. The Stinger also has P-CAN wired to the head unit (M09-B pins 2/9) and the MICOM forwarders implemented, but the gate is closed in the current firmware.
- The final SD boot hook does not touch USB on a normal boot, so **CarPlay** works, and OBD is used via a **Bluetooth adapter** (the USB OBD permission helper was removed from the final hook).

---

Personal project for a 2018 Kia Stinger (CK) Standard 5th-generation head unit
(LGE `koecn`, Telechips TCC893X, Android 4.2.2 / API 17).

- Analyzes the stock `upgrade.lgk` (TERJ / AES-128-CTR container) verification pipeline.
- Builds a **SYST-only** modified ROM (single `/system/bin/changebootpart.sh` replacement)
  plus a final SD-card boot hook (v2) that starts SD logging when present and
  auto-installs/launches the dashboard app (no `ADB_ON`/USB switch).
- **Dashboard app source, release APK and docs live in [`apps/`](apps/)**, separate from the ROM tooling in `rom/`.

> ⚠️ Unofficial personal project, not affiliated with Kia / Hyundai / LGE.
> This repository does **not** include stock firmware (`upgrade.lgk`), `.ver` manifests,
> map data, extracted proprietary binaries, signing keys, or vehicle logs.

## Screenshots

v3.0 screens rendered from the real `Ui.java` with the PC harness (not device photos; example values). All 14 screens and per-screen notes are in [`apps/docs/CHANGELOG.md`](apps/docs/CHANGELOG.md) section 6.

| Drive | ECO |
|---|---|
| ![drive](apps/docs/v3.0/01-drive.png) | ![eco](apps/docs/v3.0/04-eco.png) |
| **DPF** | **Tire / Battery** |
| ![dpf](apps/docs/v3.0/03-dpf.png) | ![tyre](apps/docs/v3.0/05-tyre.png) |
| **Signals — fuel** | **Signals — link** |
| ![signals fuel](apps/docs/v3.0/07-signals-fuel.png) | ![link](apps/docs/v3.0/12-link.png) |

## Repository layout

```
.
├─ apps/                  dashboard app
│  ├─ dashboard.apk       install file for the SD card
│  ├─ app/                source, build (build.ps1), tests (test/, replay.ps1)
│  ├─ sd-card/            script that copies drive logs to the SD card
│  └─ docs/               changelog, vehicle tests, coexistence, v3.0 screen renders
├─ rom/
│  └─ build/              ROM builder (Build-Rom.ps1), boot script, SD boot hooks
├─ docs/                  ROM build, ADB, limitations, firmware research, screenshots
├─ INSTALL.md             install, update, recovery
├─ hud.md                 CarPlay route guidance → cluster/HUD path
└─ NOTICE.md · LICENSE · SHA256SUMS · VALIDATION.json
```

## Key points

- **ROM V1**: only `/system/bin/changebootpart.sh` is replaced (1412 B, same size as stock).
  At boot completion it runs `/storage/sdcard1/stinger_hook.sh` in the background; if the
  hook is missing it restores stock host/CarPlay state. SYST SHA-256 trailer, TER FNV-1a
  slot (`TER+0x7bd`), and `.ver` CRC32 are recomputed. All other partitions, boot image,
  kernel, recovery, and bootloader are untouched.
- **LGK integrity**: no RSA signature on the LGK path (keyless FNV-1a + per-partition
  SHA-256 trailer + `.ver` CRC32). RSA (`/res/keys`) applies only to the separate OTA
  `update.zip` path. See [`docs/RESEARCH.md`](docs/RESEARCH.md) (Korean).
- **SD hook (final v2)**: no `ADB_ON`/USB device ADB support and no USB OBD helper.
  Normal boot keeps stock host/CarPlay; any leftover v1 `ADB_ON` state is cleaned once.
  The hook starts `stinger_log.sh` if present, compares `dashboard.apk` MD5 with
  `/data/local/stinger/dashboard.md5`, installs with `pm install -r` only when
  missing/changed, and launches it each boot. Log: `/data/local/stinger/hook.log`.
- **Dashboard app (`apps/`)**: `com.stinger.dashboard` v3.5.8 (versionCode 54). Reads OBD-II via
  Bluetooth ELM327 (classic SPP) or USB OBDLink EX (FTDI user-space USB serial on Android 4.2.2).
  RSS/temperature/DPF/TPMS/battery values, drive CSV + signal logs, SD log copy, floating
  Stinger emblem launcher, USB permission helper (`UsbGrant`; removed from the final SD hook). See [`apps/README.md`](apps/README.md).
  OBD coexistence: v3.3 listens to the whole 11-bit CAN bus in ATMA (`ATCM000` mask 0) for 0x316 RPM, 0x329 coolant and 0x492 boost/oil while logging `obd raw`. v3.4.3 listens passively for 600 ms after opening and periodically while active (every 4 s for the first 3 min, then every 15 s) with `ATCFC0` required; detecting another tester's request or two response lines locks the connection into passive ATMA sniffing with no active retries (or SILENT no-TX when ATMA/ATCFC0 is unavailable). Verified on the car on 12-30: the initial listen detected MonsterGauge `7E1032201A0`, locked to sniffing, and the app sent no `obd rx`/`probe` afterwards. See [`apps/docs/DOUBLE_OBD.md`](apps/docs/DOUBLE_OBD.md).
  v2.3 adds an optional UI emphasis mode (`UI 강화`, off by default, saved in `state.properties`): RPM bar colour/trail/pulse
  for rising/falling/high RPM, boost and DPF soot bar level colours with breathing caps, and matching value colours.
  v2.4 adds 4 fps redraw with time-based smoothing, diesel thresholds, bar-coloured caps/trails, eco-page tier colours, and Auto Display.
  v2.5 refines Auto Display (the 10 s wait applies only after enabling it on the settings page: leave within 10 s or wait 10 s,
  then cycle Drive-DPF-Eco-Tyre every 5 s; picking a page stops it), RPM thresholds 2200-3500 (red from ~3000), and removes the
  maintenance page (five bottom tabs remain).
  v2.6 makes the RPM bar amber from 2200 and red from 3000 regardless of trend, holds trend colours for 1 s, starts with
  Auto Display off at every ignition-on, and restarts ATMA listening if the adapter ends it by itself.
  v2.7 adds drive-mode message `0x84FA` (code number only); v2.8 adds ten engine standard PIDs (`0104 0111 0149 0159 015C 015D 0162 013C 0178 0174`) and an Engine group.
  v2.9 temporarily made 0x88xx CAN sources primary; v3.0 restores OBD-first defaults (0x88xx CAN is fallback), splits `시동 후 연비` (app) from `계기판 평균 연비` (0x5D7),
  excludes distance where fuel flow was missing, judges DPF regen from OBD `22E0F1` 550 °C, limits ATMA restarts (7EX → 7E8 → stop; no ALL filter), and marks signals this car never sends separately.
  v3.1 is a core audit fix (polling slow starvation/NRC, ELM/ATMA stop, Sniffer, Model stale fuel/regen, AutoShow/IgnWatch/State/UI; CoreTest 1002 checks).
  v3.2 decodes battery 22ED27 b32~b37 (signed current /10 A, voltage /1000+6 V, temperature /2−40 °C; b6~b8 are 0xFF on this car), fixes TPMS ×0.2 psi and rear-left/right order, keeps last valid TPMS values across empty responses while parked, hides 015C 00 / 013C 01 8E / 0174 single-byte values, and adds `obd raw` logging, 7A8/7CE 5 s diagnostic sniffs and a 22ECD0 probe (CoreTest 1076 checks, replay 224 checks; storage format 7).
  v3.3 listens to the whole 11-bit CAN bus in ATMA (ATCM000 mask 0, or ATCRA reset / ATAR), feeds CAN fallback sources 0x316 RPM (data[2..3] LE ×0.25), 0x329 coolant and 0x492 boost/oil into Model, removes the false "OBD adapter needed" warning while OBD is connected/listening, shows received/confirmed counters, and appends CSV logs into one file per day (drive_YYYYMMDD.csv, sig_YYYYMMDD.csv; _2 on header change or 8MB rollover) (CoreTest 1110 checks, replay 248 checks).
  v3.4 exits the app (saving logs/state, stopping the service and finishing the activity, then killing the process) whenever ignition is ON and no Bluetooth/USB OBD connection is present for 60 continuous seconds; any connection resets the timer, a drop restarts 60 s, and ignition OFF clears it. DashService returns START_NOT_STICKY (CoreTest 1131 checks, replay 248 checks). The SD boot hook was simplified for CarPlay: it no longer supports `ADB_ON`, test hooks, root probes or the USB OBD permission helper; a normal boot never touches USB when already `usb_host`/`iap2,ncm` with adbd stopped and no `/data/ATSON` or `/data/system/usb_mode.dat` (`host already ok`), and only leftover device-mode state from the removed `ADB_ON` tests is cleared once at boot. It still starts `stinger_log.sh` and installs/launches the dashboard app. Direct ADB diagnosis (2026-12-29): no `0x88xx` frames on the `micomd` UART, `TMU_ASK_CAN_DATA (0x0723)` and `ASK_CAN_DATA (0x8222)` got no response, IVI services expose no engine OBD API, and the car MICOM is 02.04.21 (MICO version bytes `02 04 15` mean 02.04.21 because `0x15` = 21 decimal).
  v3.4.1 decodes sniffed 22xx responses: `2201A0` d[4:6] BE÷4 as RPM fallback, `22ED29` d[0:2]×0.15259 mg as DPF total sulfur, `22B002` d[5]÷12.8 V as cluster-voltage fallback and d[6:9] BE24 km as odometer fallback, and `22ED05` d[30]×600/255 Nm as estimated crankshaft torque (other Hyundai/Kia OBDb definition; the Stinger signalset lacks it); `22B004` remains undecoded. Displayed values 53 (CSV 61 columns); CoreTest 1153 checks, log replay 437 checks across 20 files.
  v3.4.2 maps catalyst temperature `cat` (standard `013C` returns only `01 8E` on this car and is treated as invalid) to `22ED03` d[37] (bix296) and d[38] (bix304) ×4.7098+99 °C as fallback sources; `22ED03` is already polled by the other tester during sniff, so catalyst temperature displays without new requests (about 108-137 °C in 12-29 logs). CoreTest 1159 checks, log replay 437 checks.
  v3.4.4 fills blank sniff values from 12-30 logs: coolant from `22ED01` d[11] and `22E0F1` d[8] ×0.784314−50 °C (mean error 1.42 °C vs `0105`, 652 pairs; raw 113→116 = 38.63→40.98 °C at 08:47-08:48), boost from `22ED01` d[25] ×13.72549 hPa MAP minus barometric pressure d[9] (mean error 0.0088 bar, 40 pairs), exhaust gas temperature from `22ED03` d[38] ×4.7098+99 °C (approximate fallback [estimated]; 3.6 °C mean difference from `0178`), and accelerator pedal from `22ED01` d[14] ×100/255 (estimated; idle 37 = 14.51 % matches `0149`). It also adds a 30 s active `22E001` d[34]/1.3333−48 °C engine-oil fallback (OBDb `STINGER_EOT`, unverified on the car; 0 responses in the 12-29/30 logs). CoreTest 1166 checks, log replay 487 checks across 21 files. Per-item normal/sniff table: [`apps/docs/SNIFF_PIDS.md`](apps/docs/SNIFF_PIDS.md). (The v3.4.4 `22E001` oil request was removed in v3.4.7.)
  v3.4.5 adds residual-byte fallbacks: `rail` from `22ED01` d[5] ×10.1 bar [estimated] (3 pairs vs `0159`, 9.98-10.20 bar/bit), `maf` from d[7] × rpm ÷ 5067 [estimated] (16 pairs, mean error 2.28%), `flow` from d[18] × rpm × 5.3537e-5 L/h [estimated] (steady 15/18 pairs, mean error 2.27%; also feeds `used`/`left`/`eco`), (the d[19] bv fallback added in v3.4.5 was removed in v3.4.6 because the narrow voltage range makes the regression intercept unreliable). `Src.obdMul` multiplies by another item (rpm); `22ED94` d[4]/d[5]/d[6] are added as backup sources for `cool`/`cat`/`egt`. CoreTest 1181 checks, log replay 487 checks across 21 files.
  v3.4.6 is a review correction: 22ED05 d[31] is kept only as a torque-related signal [estimated] (not confirmed as indicated torque; 16-bit BE/LE combinations checked), the 22ED01 d[19] bv fallback is removed (reference only), and 22ED94 is described as an offset-stripped snapshot of 22ED01/22ED03 temperatures.
  v3.4.7 removes the `turbo` item (0174 returned only `41 74 00`) and its request: 52 items (CSV 60 columns), 9 engine-group items. `oil` now uses only CAN `0x492` d[4] ×0.75−40 °C in both normal and sniff modes (the normal-only `22E001` and invalid `015C` were removed; no `0x492` value in the 12-29/30 logs, so blank in both). The SNIFF_PIDS table adds `UI 표시` and `페이지` columns: 36 items on the four main screens, 16 only on the `신호 확인` tab (`oil`, `thr`, `inj` are only under `신호 확인 → 엔진`). CoreTest 1173 checks, log replay 487 checks across 21 files.
  v3.4.8 adds three page-layout themes (`core/Theme.java`, saved in `State.theme`): Analyze (the existing 5 tabs), F1 (one gauge screen combining drive + DPF, no bottom tab bar, a `설정` button opens the original signal-check screen) and Clock (clock / drive / DPF tabs; the clock shows `YYYY년 MM월 DD일 (요일)` above the time). The theme button (8th button on the 신호 확인 screen) cycles Analyze → F1 → Clock. F1 adaptive gauge scales: RPM 3000 in steps of 200, SPEED 100 in steps of 20, BOOST 0.5 in steps of 0.1 — each holds for 1 minute and steps back down in reverse order. F1 graphs: boost (recent 30 s), DPF pressure difference 0–60 hPa and MAF (recent 60 s), battery voltage 10–15 V + current min–max in one chart. GEAR box: gear (left), lock-up / instantaneous injection cc/m (right, 2 rows). Tiles: ATF, coolant, intake/ambient, MAF graph, engine load, trip distance/time + average economy/used fuel. Bottom row: DPF (soot/temp/travel after regen/sulfur), pressure-difference graph, tyre pressure+temp (2×2), battery graph. CoreTest 1229 checks, log replay 487 checks, ThemeShot render 133 checks.
  v3.4.9 is based on the 12-30 afternoon drive log (`drive_20261230_3.csv`, 3,546 rows, 15:21-19:15, sniff-locked throughout with zero app OBD TX): 138 km/h max, boost 1.757 bar, rail 1545.3 bar, `ctq` 437.647 Nm (matching the 440 Nm spec, now [estimated-strong]), DPF regen 15:47:52-16:05:30 (DPF 663.7 °C, dp 171.8 hPa, soot down to 0.0), TPMS 33.8-38.6 psi / 8-21 °C populated. Fuel-level jitter at 1-2 Hz sniff (22B002 d[4]) is bounded by a time-based 0.5 L/min slew for samples <60 s apart (`Model.fuelSample`); the Analyze DPF boost gauge is −0.8..+2.0 bar; the F1 dp graph scales 60->300 hPa in 20 hPa steps; after six ATMA self-stops it waits 60 s and retries with the ALL filter (no CAN TX, sniff stays locked). MAF fallback saturates at 22ED01 d[7]=255 on 21 high-load samples (lower bound). CoreTest 1241 checks, log replay 487 checks, ThemeShot 154 checks.
  v3.4.10 rechecks the 12-30 evening drive (20:47-21:37, 1,525 rows, 62.68 km, v3.4.9 APK, sniff-locked): the v3.4.9 fuel filter held left fuel with zero >=0.5 L changes in 1,520 samples (49.0 -> 45.874 L vs 3.014 L used); 22ED05 d[22] matches 2201A0 d[21] current gear in 160/162 paired samples (0=P/N, 1=1st, 2=2nd; gear [verified]); evening maxima rail 1696.8 bar, boost 1.716 bar, maf 134.269 g/s (d[7]=255 saturation, +17 samples, 38 total). Because the 12,000-line raw cap again hit after ~100 s, v3.4.10 logs completed OBD messages after the cap as `obd msg <CMD> <HEX>` (one per command per second, up to 30,000 lines; no CAN TX). CoreTest 1241 checks, log replay 487 checks, ThemeShot 154 checks.
  v3.4.11 limits only the detailed logs (`obd raw`/`obd msg`) to 10 minutes per connection (`ObdLink.DETAIL_MS=600000`), logging one stop line at the limit; drive CSV, event logs and sniff-lock rules continue. SD load measured small: full drive CSV ≈0.4 MB for 50 min, daily sig ≈5.9 MB, SD free 19.6 GB, 2-minute incremental copy.
  v3.4.12–v3.5.2 add the **HW301 CarPlay route-guidance HUD**: UDP 38888 `STG1` iAP2 Route Guidance is parsed into a HUD overlay and bridged to cluster TBT messages (`0x4d1`/`0x4e0`/`0x4d0`). Also adds distance-unit fallback (`km/mi/m/yd/ft` for bare numbers), removes the music widget (parser/`hud.log` kept), copies `hud.log` via SD `stinger_log.sh`, and fixes the F1 drive-mode map (0=COMFORT, 1=SPORT, 2=ECO, 3=SPORT+, 4=CUSTOM, 5=SMART, 6=N MODE, 7=SNOW, 8=ECO+; 9–15 hold last valid). CoreTest 1506 checks, log replay 487 checks, ThemeShot 215 checks.
  v3.5.3–v3.5.7 refine the F1 page (fuel-temperature tile from `22ED01` d[27] [estimated], item count 52 → 53 and drive CSV 60 → 61 columns, GEAR box 2×2 load/PS/injection/torque, unified stacked DPF/info cards, fuel-cut indicator from `flow < 0.05 L/h` while moving, tire card with 22px pressure plus average/deviation) and correct cluster TBT (`ClusterTbt`: distance-string parsing, direction angle codes, distance-to-turn bar level 0..10, loading states hidden, 2 s debounce for route-none). CoreTest 1558 checks, log replay 511 checks (22 files), ThemeShot 224 checks.
  v3.5.6–v3.5.8 refine the HUD (destination text no longer sent, only an `F4 00 00` clear; widget shown only when a destination exists; per-destination dismiss memory; single tap returns to CarPlay via `moveTaskToFront`/`com.lge.auto.app` with `REORDER_TASKS`) and rework F1: dyno uses 37 RPM bands (100 rpm to 4000, 250 rpm above 4000) × 4 load bands L1–L4 = 148 CSV rows (L3/L4 from hit 1 with no filters, axis expands above 4000 only when data >= 4250 exists, legacy CSV migration), and the 3-minute trend is split into three panes (speed + 1-minute average economy, event strip, RPM + torque/boost). CoreTest 1581 checks, log replay 511 checks (22 files), ThemeShot 229 checks.
  v3.4.3 adds OBD coexistence: after opening and before any active probe/request, and periodically while active (every 4 s for the first 3 min, then every 15 s), the app listens passively for 600 ms with `ATCFC0` flow control disabled. Detecting another tester's OBD request (`Sniffer.requestLine`) or two OBD response lines locks that connection into passive ATMA sniffing with no active retries; if ATMA/ATCFC0 is unsupported or sniffing repeatedly dies, the app stays silent (no OBD transmission). This prevents same-PID collisions (for example 010C) from corrupting MonsterGauge's RPM when the app starts about 1 minute after ignition. Trade-off: standard PIDs that the other tester does not request may stay blank for the rest of that connection. CoreTest 1158 checks, log replay 437 checks.
- **Status**: ROM V1 verified on PC and booted on the test vehicle; SD hook v2 dashboard
  install/launch verified (v1 ADB connection is history); app v2.1 USB OBDLink EX verified in long drive logs; app v2.2-v3.5.8 coexistence, UI, eco view, Auto Display, 5-tab layout and the 3 themes (Analyze/F1/Clock) plus the CarPlay HUD/cluster TBT bridge are PC-tested and CoreTest-verified (1581 checks, replay 511 checks across 22 files, ThemeShot 229 checks); v3.4.3 coexistence transition/no-TX was verified on the car on 12-30 (initial passive listen caught MonsterGauge, sniff lock, zero app TX afterwards); ATMA ALL behaviour, 0x316/0x329/0x492 real-car frames, the 550 °C regen threshold (confirmed by the 15:47-16:05 regen in the 12-30 afternoon log), a real-car 22C00B populated raw frame (confirmed 12-30 afternoon), 22ED05 torque scaling (max 437.647 Nm vs 440 Nm spec), 2201A0-vs-010C during driving, catalyst sensor identity/scaling, high-load pedal agreement, the EGT sensor location, high-load MAF/flow/rail accuracy from residual bytes and the identities of 22ED01 d[6]/d[8] still need real-car logs
  (`apps/docs/VEHICLE_TEST.md`). See [`VALIDATION.json`](VALIDATION.json).

## Install / build

**Build (Windows):** only PowerShell 5.1 and your own stock `upgrade.lgk` + `Stinger_Navigation.ver` are needed.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\rom\build\Build-Rom.ps1 `
  -StockLgk "D:\stock\upgrade.lgk" -StockVer "D:\stock\Stinger_Navigation.ver" -OutDir ".\Stinger_SD_build"
```

The builder validates the stock firmware (size / SHA-256 / `.ver`), decrypts/hashes internally,
and reproduces the tested V1 ROM byte-for-byte (`SHA-256 384770f5...72347`) with default settings.

- [`INSTALL.md`](INSTALL.md) — SD card layout, update procedure, final v2 hook behavior, recovery.
- [`docs/NAV_UPDATER_GUIDE.md`](docs/NAV_UPDATER_GUIDE.md) — Navigation Updater stock download → mod ROM build → SD card guide (Korean).
- [`docs/BUILD.md`](docs/BUILD.md) — ROM format, build and verification.
- [`docs/ADB.md`](docs/ADB.md) — legacy v1-hook ADB switch and USB driver notes.
- [`docs/LIMITATIONS.md`](docs/LIMITATIONS.md) — limitations and disclaimer.

**Dashboard app build (Windows):** JDK 21 and `android-tools/` at the repo root, then
`powershell -NoProfile -ExecutionPolicy Bypass -File .\apps\app\build.ps1` → `apps/dashboard.apk`.
See [`apps/README.md`](apps/README.md) for features, polling timetable, install steps and constraints.

## Credits

Repository layout and documentation style are inspired by these MIT-licensed projects:

- [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)
- [sung9155/i30-pd-dashboard](https://github.com/sung9155/i30-pd-dashboard)

See [`NOTICE.md`](NOTICE.md). This repository's own code and docs are MIT licensed.
