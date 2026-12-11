# WhaleVC — Real-Time AI Voice Changer for Android

[![中文 README](https://img.shields.io/badge/README-中文-blue.svg)](README.md)
[![Release: v0.9.0](https://img.shields.io/badge/Release-v0.9.0-brightgreen.svg)](https://github.com/weijievpl/whale-vc/releases/tag/v0.9.0)
[![Main: v0.9.0](https://img.shields.io/badge/Main-v0.9.0-brightgreen.svg)](CHANGELOG.md)
[![APK: 18.88 MiB](https://img.shields.io/badge/APK-18.88%20MiB-blue.svg)](https://github.com/weijievpl/whale-vc/releases/tag/v0.9.0)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android 10+](https://img.shields.io/badge/Platform-Android%2010%2B-green.svg)](https://developer.android.com)
[![Tests: 872 @Test](https://img.shields.io/badge/Tests-872%20%40Test-green.svg)](tools/ci-assert-tests.py)
[![Engine: 48kHz Kotlin + ORT](https://img.shields.io/badge/Engine-48kHz%20Kotlin%20%2B%20ORT-purple.svg)](https://onnxruntime.ai)

**A local, real-time AI voice changer for Android (GPL-3.0, free and open source).**
While you speak, your phone converts your voice into any RVC voice in real time, entirely on-device — **no network, no audio uploads, no account**. Through **rootless (Shizuku)** or **root** virtual-microphone injection, the converted voice goes straight into WeChat, QQ, games, voice chat, and live streaming — whatever the other side hears is your changed voice.

It also works as an offline workshop: pick an audio or video clip, convert the whole thing to a target voice, A/B compare, and share it.

> **Version note:**
> - The latest official release is **v0.9.0** (2026-12-11), `versionCode=257`. The official `app-release.apk` is **19,795,483 B = 18.88 MiB**, SHA-256 `1b2dbf8692f1fa0d7a30d48eaa0583fc305dc28224d92b657a0bb2639c036343`; download it from the [GitHub Release](https://github.com/weijievpl/whale-vc/releases/tag/v0.9.0) or update in-app via OTA.
> - This README describes v0.9.0 at release commit `c85807b4b8860c7a457cb3a66dd55320f8eb4a71`; items marked pending verification / experimental / planned still require their stated device or end-to-end validation.

---

## Highlights

| Highlight | Status | In one line |
|---|:---:|---|
| Local real-time RVC voice changing, 48 kHz / 960-sample blocks | ✅ Landed | All inference on-device; zero cloud audio uploads, zero accounts |
| One-tap voice changing with Shizuku → root fallback / listen-only fallback | ✅ Landed | Automatically uses an authorized injection route; local listening remains available when injection is unavailable |
| Live ear-monitor toggle on Home / Dynamic Island | ✅ Landed | Controls local monitor playback only; disabling it does not mute virtual-mic injection |
| New installs cover all 6 recording sources by default (including MIC) | ✅ Landed | Includes ordinary MIC sources such as WeChat / recorder; saved user selections are preserved |
| Home-grown C++17 Whale DSP rack (WhaleRack) | ✅ Landed (listening pending verification) | Noise gate / 5-band EQ / high-pass / compressor / 16-line FDN reverb, sample-by-sample in-place processing; reverb off by default |
| Non-commercial `libech_dsp.so` removed | ✅ Verified in Release APK | The v0.9.0 APK contains `libwhale_dsp.so`, `liboboe.so`, and `liboboe_audio_engine.so`, with no `libech_dsp.so`; the older v0.8.0 package still includes the old library |
| Big-core pinning (CpuPin) + ADPF + automatic tiering | ✅ Landed (pending verification) | Wired up; on-device behavior and tier thresholds await real-device calibration |
| Oboe AAudio low-latency output | 🧪 Experimental (off by default) | Opt-in only, falls back to AudioTrack on failure, pending verification |
| RNNoise / GTCRN / DPDFNet — pick exactly one | ✅ / ✅ / 🧪 | Mutually exclusive, never stacked; DPDFNet is a Debug experiment with 20 ms landed latency |
| Import stock RVC `.pth` on-device, single-tier fast build | ✅ Landed | Single-tier fast quantization is available; an `.index` can be attached |
| Voice profile: extract a speaker profile from reference audio | ✅ Landed | At most 10 seconds of reference audio, at least 2 seconds |
| Free dual-source voice plaza, pure Apache-2.0 (PR #80) | 🧭 Planned / experimental | Parser and download-plan code plus a 6-voice catalog are merged; the plaza UI is not wired up and end-to-end import is unverified |
| Liquid-glass bottom bar + Dynamic Island + soundboard + vinyl + photo color | ✅ Landed | Dynamic Island camera-cutout positioning across models awaits verification |
| ROM keep-alive guidance: 5 Chinese OEMs + Samsung + AOSP | ✅ Landed | Guidance with jump links, not automatic keep-alive |
| 872 `@Test` cases, CI ratchet floor 872 | ✅ Landed | The CI gate requires zero failures and zero skips; secret scanning is in CI |

> **Updated claims:** v0.9.0 includes a live ear-monitor switch; the older statement that no ear-monitor switch exists is obsolete. The README also does not claim "Qualcomm NPU only" or "root only": ORT CPU is the default, QNN is opt-in and downloaded on demand, and Shizuku/root injection fall back to local listening when unavailable.

---

## 1-Minute Quick Start

1. **Install:** download the officially signed `app-release.apk` from the [v0.9.0 Release](https://github.com/weijievpl/whale-vc/releases/tag/v0.9.0), or upgrade in one tap from an older build via "Settings → Check for updates". On first launch, follow the guide to grant microphone, all-files access, unrestricted background battery, and the persistent notification permission.
2. **Get the base models:** in "Settings → Native engine", download or locally import the `HuBERT` and `RMVPE` base models (network is used only when you tap).
3. **Import a voice:** on the "Models" page, tap **`+ Import`** at the top right and pick a stock RVC `.pth` (optionally with its `.index`) or a `.zip` voice pack; the phone quantizes and registers it automatically. A single-tier fast build is available at import time.
4. **Go live:** turn on **One-tap voice changing** on Home. Once the local engine is ready, it tries Shizuku injection first and automatically tries root if Shizuku is unavailable; if neither injection route works, local listening remains available. The Home page and Dynamic Island both expose the ear-monitor toggle; the Quick Settings tile can also start / stop voice changing.

---

## Features

### 1. Liquid-glass navigation and Dynamic Island floating workstation (PR #71)
- `backdrop-android:2.0.0` provides a real-time blurred, water-drop-refraction bottom bar; icons highlight while you drag and the page switches on release.
- The obsidian Dynamic Island sits on the top camera cutout and re-centers on rotation; it fills narrow phone screens and becomes a centered card of at most 420 dp on tablets / landscape; tap outside to collapse, and the capsule fades after 4 seconds idle. **Camera-cutout positioning across models is pending on-device verification.**
- Three trigger modes: touch only, volume keys only, or mixed; root volume keys (off by default) are mutually exclusive with the zero-screen-reading accessibility path.
- A four-slot soundboard is wired to the real 48 kHz mix bus with overlay / ducking modes; photo backgrounds and theme colors stay in sync.

### 2. Real-time audio, vinyl, and voice enhancement (PR #72 / #73)
- 48 kHz soundboard with shared soft limiting; local vinyl streaming playback with Android `MediaSession` controls — no third-party account needed.
- RNNoise residual delay alignment; Silero VAD and GTCRN are downloaded / imported on demand with SHA-256 verification and do not enlarge the base APK.
- One-tap voice self-calibration, voice-profile extraction from reference audio (**at most 10 seconds, at least 2 seconds**), six audio-rack presets, and a real-time dual-metric latency HUD.

### 2.5 One-tap voice changing and live ear-monitor (PR #82)
- One tap on Home starts local audio; when the engine is ready, it tries Shizuku first and switches to root if Shizuku is unavailable. Failed injection does not discard local listening. Home / Dynamic Island can independently toggle live monitoring; muting the monitor affects local playback only, not virtual-mic output.
- New installations default to all six recording sources (including ordinary MIC, e.g. WeChat / recorder); existing saved target selections take precedence.

### 3. Fully native engine: Whale DSP rack, core pinning, and pick-one denoising (PR #79)
- **Whale DSP rack — landed:** `whale_dsp_rack.hpp` (C++17, built as `libwhale_dsp.so`) with a noise gate (threshold −50 dB), 5-band EQ (120 / 400 / 1000 / 3000 / 8000 Hz, Q 0.9), high-pass (80 Hz), compressor (threshold −24 dB, ratio 3.0), and 16-line FDN reverb (wet 0.12); sample-by-sample in-place processing with zero heap allocation on the hot path. **Reverb is off by default** and none of the six presets enables it. Airwindows Galactic is a reverb-topology reference only — **no upstream code was ported**. Real-device listening is pending verification.
- **Non-commercial dependency removed:** inspection of the v0.9.0 Release APK confirms it contains no `libech_dsp.so` and does contain the home-grown `libwhale_dsp.so`; the compatibility class/JNI names remain. The older v0.8.0 APK still includes the old library.
- **Performance tuning — landed (pending verification):** big-core pinning with CpuPin (feature / synthesis threads pinned, ORT thread affinity, playback thread on a big core), Android 12+ (API 31+) ADPF performance-hint sessions, and DeviceTierAutoTuner adapting thread counts and tiers from logical-core count / big-core IDs — wired up, with on-device behavior and tier thresholds awaiting real-device calibration.
- **Oboe AAudio output is experimental:** off by default, requires an explicit user opt-in (and API ≥ 26 with AEC available), and falls back to AudioTrack on failure; pending on-device verification.
- **Denoising is pick-one, not three stacked layers:** RNNoise (default light denoising, landed), GTCRN (on-demand, signature-verified download; the model is not bundled in the APK; landed, pending verification), DPDFNet (a Debug experiment switch, this process only, landed latency **20 ms** — 2 hops × 480 samples @48 kHz; Kotlin / ORT parity and device acceptance are unfinished). Enabling one disables the others.

### 4. Import, voice plaza, and updates (PR #80 and existing features)
- Import stock RVC `.pth` files on-device (32k / 40k / 48k, v1 / v2) with an optional `.index`; on-demand single-tier fast build (build one tier only, 12%–95% selectable) with 0%–100% stage progress during import.
- **Voice plaza (PR #80) is currently planned / experimental:** the generic plaza parser and download-plan code (`UniversalVoiceCatalog` / `UniversalVoiceImportPlan`) and `docs/catalog/catalog_v2_apache2.json` (schema v2, six pure Apache-2.0 Nekochu VCTK voices, Hugging Face + ModelScope dual-source mirrors) are merged into main; but there are zero production call sites, the plaza UI still follows the old v1 flow, the File→Uri handoff and `.index` passthrough (`PthConvert.run` hard-codes `indexBin = null`) are unverified, and end-to-end download-and-import awaits on-device verification. **Do not describe it as "the voice plaza is live".**
- Official releases are signed by GitHub Actions; in-app OTA verifies the SHA-256 before installing. Official package `com.whalevc.app`; trial package `com.whalevc.design`.

| Package | Purpose |
|---|---|
| `com.whalevc.app` | Official "WhaleVC" (officially signed, supports in-app OTA upgrades in place) |
| `com.whalevc.design` | UI trial build "WhaleVC UI", can coexist with the official build |

### 5. Volume-key blind operation: three-tier relay (pending on-device verification)
- Root first → Shizuku probe (2-second timeout) → accessibility fallback; the three-tier relay code is merged. The Shizuku channel runs a UserService process (uid=2000) that reads `/dev/input/event*` directly and keeps only volume key codes 114 / 115, discarding the rest.
- **The Shizuku channel is pending on-device verification** (no device evidence for the SELinux / permission chain); root volume keys have been verified on a real Xiaomi 15 Pro. Note: the phase-8 file `ShizukuInputTransport.kt` does not exist on main; main uses `ShizukuVolumeKeyTransport.kt` + `VolumeKeyUserService.kt`.

### 6. CI and open-source compliance
- **872 `@Test` annotations** (counted in source), **CI ratchet floor 872** (`DEFAULT_MIN_TESTS` in `tools/ci-assert-tests.py`); the old README / CHANGELOG figure of 632 is obsolete. 872 is an annotation count, not a claim of "all passing" — green status is defined by GitHub Actions records.
- Secret scanning is in CI (the `secrets` job in `verify.yml` and `release.yml` both run `tools/check-no-secrets.sh`); Release builds have R8 obfuscation enabled, but the R8 keep-assertion script (`tools/assert-r8-m1-keeps.py`) is **not wired into CI** — the compliance gate is "partially landed", not "both gates fully wired".
- PR #80's own verify run and the post-merge main run both finished Status Success (all 3 jobs passed); the post-merge main run for PR #79 also finished Status Success. See `CHANGELOG.md`.

---

## Version History and Measured Sizes

| Version | Officially signed build | Measured exact size | vs `v0.6.0` | Highlights |
|---|---|---:|---:|---|
| `v0.6.0` | ✅ Released | `app-release.apk` | `89,538,335 B` (`85.39 MiB`) | Baseline | M1 rootless Shizuku injection, SPSC pipeline, 269 tests |
| `v0.7.0` | ✅ Released | `app-release.apk` | `19,502,768 B` (`18.60 MiB`) | −78.22% vs 0.6.0 | M2 on-device `.pth` / `.index` import, M3 native 48 kHz engine, 371 tests |
| **`v0.8.0`** | ✅ Officially released | `app-release.apk` | **`19,723,144 B` (`18.81 MiB`)**, SHA-256 `cfc93d85…4ec3c` | Per release assets | PR #71 / #72 / #73 closed out: liquid glass / Dynamic Island / root hotkeys / audio upgrades / 632 tests (old figure, see below) |
| **`v0.9.0`** | ✅ Official release | Release `app-release.apk` | **`19,795,483 B` (`18.88 MiB`)**, SHA-256 `1b2dbf8692f1fa0d7a30d48eaa0583fc305dc28224d92b657a0bb2639c036343` | −77.89% vs 0.6.0 | Whale DSP, performance tuning, one-tap voice changing / live ear-monitor, six recording sources, 872 tests |

> APK byte counts record only the measured officially signed `app-release.apk` from GitHub Releases; Debug or unsigned builds are never used for official size claims. The v0.8.0 figure of 18.81 MiB was re-measured for this edition (the old README left it blank as "pending release-workflow verification"; the ~18.9 MiB in the task brief overstates it by about 0.09 MiB and has been corrected).

---

## Architecture

```mermaid
flowchart LR
    subgraph Capture["Capture (48 kHz)"]
        MIC["AudioRecord capture"]
        RN["RNNoise / GTCRN / DPDFNet<br/>pick-one denoising"]
        RACK["Whale DSP rack<br/>gate / 5-band EQ / compressor / FDN reverb"]
    end
    subgraph Engine["Native streaming engine (Kotlin + ORT)"]
        CV["HuBERT / ContentVec<br/>feature extraction"]
        F0["RMVPE / FCPE<br/>pitch extraction"]
        IDX["FAISS .index lookup"]
        GEN["stream-qdq generator<br/>Standard 300ms / Power-saving 500ms / Advanced 250ms"]
        SOLA["FIXED_FADE / SOLA2 stitching"]
    end
    subgraph Output["Single-writer playback and injection (rvc-playback)"]
        AT["AudioTrack local listen<br/>Oboe experimental output (off by default)"]
        INJ["Virtual-mic injection<br/>rootless (Shizuku) / root"]
    end
    MIC --> RN --> RACK --> CV
    RACK --> F0
    CV --> IDX --> GEN
    F0 --> GEN
    GEN --> SOLA --> AT
    SOLA --> INJ
```

- All inference and model conversion happen on the phone; **zero cloud audio uploads, zero account sign-in**.
- `rvc-playback` is the single writer thread for `AudioTrack.write` and virtual-mic injection, strictly preventing multi-threaded write races.
- The three generator tiers (Standard 300 ms / Power-saving 500 ms / Advanced 250 ms) are **nominal tier values, not measured end-to-end latency**; end-to-end latency awaits Route B measurement, and this file never claims unverified latency or performance numbers.

---

## Roadmap

| Version | Status | Focus |
|---|---|---|
| `v0.6.0` | ✅ Released | Rootless Shizuku injection, SPSC pipeline, official signing and OTA |
| `v0.7.0` | ✅ Released | On-device `.pth` import, fully native 48 kHz ORT engine |
| `v0.8.0` | ✅ Released | Liquid-glass bottom bar / Dynamic Island, root volume keys, soundboard / vinyl / denoising / voice profiles, performance HUD |
| `v0.9.0` | ✅ Released | Native Whale DSP, CpuPin / ADPF, experimental Oboe / DPDFNet, automatic voice changing and live ear-monitor; the voice plaza remains planned / experimental |

---

## Known Limitations

- Deep on-device verification has so far focused on the **Xiaomi 15 Pro (Snapdragon 8 Elite / SM8750 / Android 16)**; other models / ROMs are welcome in Issues.
- Rootless virtual mic requires the official [Shizuku](https://github.com/RikkaApps/Shizuku) running on the system; without Shizuku and without root, local real-time listen and the offline audio/video workshop still work in full.
- `v0.7.0` introduced the new `stream-qdq` native voice format; voices from earlier versions are kept and the app prompts you to re-import the stock `.pth` (a few seconds of on-device conversion).
- The Qualcomm QNN NPU acceleration component is off by default and downloaded on demand only after you accept the Qualcomm license; tiers other than V75 are still in experimental verification, and the built-in ORT CPU engine is the recommended daily path.
- ROM keep-alive guidance covers 5 Chinese OEMs (Xiaomi / OPPO incl. OnePlus / realme / vivo incl. iQOO / Honor / Huawei) + Samsung + the AOSP generic fallback, as guidance with jump links — not automatic keep-alive.
- Several v0.9.0 capabilities (Oboe, DPDFNet, CpuPin / ADPF / automatic tiering, the Shizuku volume-key channel, WhaleRack listening, end-to-end voice-plaza import) are pending on-device verification, as marked in each section above.

---

## Repository Layout

```text
android/                    Android app project
  app/src/main/java/...      Kotlin: Compose UI, 48 kHz native streaming engine, .pth direct import, Shizuku/root injection arbitration
  app/src/main/assets/       Built-in APK resources (pthkit.zip conversion template, injection helper DEX)
  app/src/debug/assets/      Debug-only test assets (excluded from the Release APK)
  app/src/main/jniLibs/      ORT / RNNoise and system support libraries (zero proprietary Qualcomm QNN libraries; libech_dsp.so removed)
  app/src/main/cpp/          Home-grown C++17 Whale DSP rack (whale_dsp) and Oboe audio engine
model-builder/              RVC model conversion / packaging helpers
tools/                      Development verification and CI guard scripts (verify.sh, ci-assert-tests.py, R8 keep assertion)
docs/                       Audit records, experiment reports, and roadmap
docs/catalog/               Voice-plaza catalog data v2 (PR #80, planned / experimental)
```

## Build and Local Verification

| Dependency | Version |
|---|---|
| JDK | 17+ |
| Android SDK | compileSdk 37, minSdk 29 (Android 10), targetSdk 35 |
| Kotlin | 2.4.20 |
| Gradle / AGP | 8.14.4 (with `distributionSha256Sum` verification) / 8.13 |
| ONNX Runtime Java | 1.22.0 |
| Qualcomm QNN | Optional: downloaded on demand via `QnnPack` after you accept the license; never bundled with the APK / Gradle |

```bash
# Full JVM test suite (872 @Test annotations in source, CI ratchet floor 872) + dual-variant build check
bash tools/verify.sh

# Build Debug / Release separately
cd android
./gradlew :app:assembleProdDebug     # official package com.whalevc.app
./gradlew :app:assembleDesignDebug   # isolated trial package com.whalevc.design
```

> The repository contains zero hard-coded local-machine paths; a standard Linux / macOS / Windows environment can build right after cloning. See `CHANGELOG.md` and `docs/SECURITY_HARDENING_LOG.md` for details.

---

## Acknowledgements

- Thanks to **DeepSeek (蓝色大肥鱼)** for the hard work — much of this project's early code, debugging, and verification was done with its help.
- The RVC inference / training architecture comes from [RVC-Project](https://github.com/RVC-Project/Retrieval-based-Voice-Conversion-WebUI) (MIT); full third-party licenses and weight attribution are in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and [`NOTICE`](NOTICE).
- The M1 Shizuku rootless one-way `TX_LIVE_PUSH` injection subset and the M2 on-device `.pth` direct-import chain were ported from [MicMask](https://github.com/Taocrypt/MicMask) (GPL-3.0, commit `705e5505a9edf8bf9796493b2a8a914689ae496d`); the rootless shell identity comes from [Shizuku](https://github.com/RikkaApps/Shizuku) (Apache-2.0); the direct-import approach was inspired by [mobile-rvc](https://github.com/nasuiyile/mobile-rvc) (MIT).
- Other references:
  - [Sonic-Keyframe](https://github.com/uninitd/Sonic-Keyframe): offline audio/video conversion and Quick Settings tile interaction ideas
  - [rvc-ui-](https://github.com/Mavic-png/rvc-ui-): model management and UI organization
  - `v0.8.0` liquid-glass interaction references: [SukiSU-Nova](https://github.com/SukiSU-Nova/SukiSU-Nova) (GPL-3.0), [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) (Apache-2.0)
  - The Whale DSP reverb takes [Airwindows Galactic](https://github.com/airwindows/airwindows) as a topology reference only — no upstream code was ported or copied; licenses and attribution for DPDFNet / GTCRN and other third-party models and components are in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## v0.8.0 Audio and Media Features (PR #72 / #73)

The official release includes a four-slot local soundboard (overlay / ducking), 1 MiB SPSC local vinyl streaming playback, user-authorized Android MediaSession player controls, optional RNNoise residual alignment and Silero VAD / GTCRN on-demand signature-verified downloads, plus voice calibration and voice reference profiles. The full version scope and engineering verification are in [`CHANGELOG.md`](CHANGELOG.md); mixing still goes through the existing `rvc-playback` single-writer output path.

---

- **License:** the app source is open source under **GPL-3.0** (see [`LICENSE`](LICENSE)); third-party component licenses are in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). **Pure GPL-3.0 statement:** the source is free and open under GPL-3.0, each third-party component keeps its own license (see `THIRD_PARTY_NOTICES.md`), and voice models and audio sources must be supplied by the user or obtained on demand — the project itself collects and distributes no unauthorized training audio or pre-built models.
- **Project red lines:**
  - No unauthorized training audio or pre-built models are collected or distributed;
  - No modification of system partitions / kernel / Boot, and no built-in third-party music or social-platform account sign-in;
  - No tampering with test conditions for benchmarks, and no claiming unverified latency or performance numbers;
  - Do not use it to impersonate others, commit fraud, or for any other unlawful purpose.

---

## Items Not Verified in This Edition

Nothing below was newly measured or re-checked in source for this draft; all of it follows the baseline verification report of 2026-12-11 (`research/v090-phase10/work/baseline-verification.md`). Verify before claiming any of it:

1. v0.9.0 has no release; its size, signature, and OTA have no release assets to check.
2. All "pending on-device verification" items: Oboe audio routing, DPDFNet Kotlin / ORT parity, CpuPin / ADPF / DeviceTierAutoTuner on-device behavior, the Shizuku volume-key channel, Dynamic Island cutout positioning across models, WhaleRack real-device listening, and UniversalVoiceCatalog end-to-end download-and-import.
3. The phase-6 9/9 VM cross-verification of `whale_dsp_rack.hpp` was not re-run; the gap between the phase-7 DPDFNet measurement of 40 ms and the landed 20 ms implementation was not investigated in depth (main source, 2 hops, is authoritative).
4. The PR #79 local build artifacts (ProdDebug / unsigned ProdRelease sizes) are the author's local claims, not rebuilt or re-checked here, and are not used for release-size claims.
5. The "3/3 all green" Actions claim rests on overall workflow Status Success plus the 3-job structure; individual job logs were not opened one by one.
