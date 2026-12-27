# MusicDJ J2ME
MusicDJ J2ME is a Sony Ericsson MusicDJ-like J2ME application with some additions, compose cool ass midis on your phone, loads MIDs composed in original MusicDJ and save them in the same way.

## Why?
MusicDJ was something cool for me, but it was exclusive to some models of Sony Ericsson phones, bleh.

[MusicDJ Redux](https://github.com/pattlebass/Music-DJ) was a good enough recreation, but didn't felt quite right for me tbh.

MusicDJ J2ME resolves everything for me, it uses original packed .mid samples from Original MusicDJ, opens MusicDJ-composed midis and saves them in the same way (so it should open in Original MusicDJ), also adds some new things for faster composing.

## Features
- MIDP 2.0 / CLDC 1.1 MIDlet, adaptive layout for 128×128 up to 240×320+ and KEmulator.
- Original loop banks (`DRUMS.MID`, `BASS.MID`, `COMP.MID`, `ACC.MID`) and demo song from the K750 firmware.
- 4 tracks × up to 64 bars; grid with wrap-around navigation; small screens switch to a one-line mode.
- Bubbles colored by category (Intro green, Verse blue, Chorus orange, Break purple); category picker with 32 original blocks.
- **Bars...** menu (`#`): Remove, Add, Duplicate, Copy Bar, Paste Bar (Before / Here / After), Play This Bar, Play From This Bar.
- **Cells...** menu (`*`): Copy, multi-paste (tap/Select cells to paste immediately), Clear (red preview).
- **Menu**: Play/Stop, Tempo (50–200 BPM), Bars..., Cells..., Loop (default Off, persisted), Save Song..., Load Song..., New Song, Load Demo, Settings..., Help, Exit.
- **Settings**: Start with (Last session / Demo song / New song), MIDI Playback (MusicDJ (SEM1) / Plain MIDI), Swap play and select actions.
- Save Song writes `.mid` with a `SEM1` chunk (same format as original MusicDJ; demo export is byte-identical to `MusicDJ Demo.mid`). Optional checkbox saves plain MIDI without `SEM1`.
- Load Song reads `.mid` (with `SEM1`) and `.mdj` project files (loading only; `.mdj` saving was removed).
- JSR-75 file browser (folders `[DIR] Name`, files `Name.ext`, `..`, `Save here`), optional — app still runs without file API.
- MMAPI sound playback (`audio/midi`) with optional JSR-135; UI and editing still work without it.
- RMS autosave session, persisted settings, loop state and save confirmation.

## Requirements
### Build requirements
- **JDK 8** — `javac` must support `-source 1.3 -target 1.1` (JDK 8 does). `jar` is also used.
- **Java ME Platform SDK 3.0** (or Sun Java Wireless Toolkit) providing:
  - `bin/preverify.exe`
  - `lib/cldc_1.1.jar`
  - `lib/midp_2.0.jar`
  - `lib/jsr135_1.1.jar`
  - `lib/jsr75_1.0.jar`
- Windows `cmd` for the provided `.bat` scripts (the same `javac`/`preverify`/`jar` commands can be run manually on Linux/macOS).
- Optional: Python 3 + Pillow (`pip install pillow`) to regenerate PNG icons from `icons/*.bmp`.

### Runtime requirements
- Phone or emulator with **MIDP 2.0 / CLDC 1.1**.
- Sound: MMAPI `audio/midi` player (JSR-135); optional.
- File browser / Save / Load: JSR-75 FileConnection; optional (shows a warning if missing).
- Tested in **KEmulator nnmod 2.19.2** (`SonyEricssonK800` profile).

## Building
The scripts default to these paths (edit the top of `build.bat` / `test_export.bat` if yours differ):

- JDK 8: `C:\Program Files (x86)\Java\jdk1.8.0_152\bin`
- Java ME SDK: `E:\Java_ME_platform_SDK_3.0`

You can override them with environment variables (`JAVA8_HOME` — JDK root, `JAVA_ME_SDK` — SDK root):

```powershell
$env:JAVA8_HOME = "C:\Program Files (x86)\Java\jdk1.8.0_152"
$env:JAVA_ME_SDK = "E:\Java_ME_platform_SDK_3.0"
cmd /c build.bat
```

Result:
- `dist\MusicDJ.jar` — MIDlet + resources
- `dist\MusicDJ.jad` — descriptor with `MIDlet-Jar-Size`

A prebuilt copy of both files is committed in `dist/`.

### Tests
```powershell
cmd /c build.bat
cmd /c test_export.bat
```

`test_export.bat` verifies:
- demo export through the J2ME core is byte-identical to the original `MusicDJ Demo.mid`;
- `.mdj` JSON roundtrip;
- plain MIDI (no `SEM1`) builds and parses.

Expected output:
```
cols=11 bpm=90 out=10796 orig=10796 BYTE-IDENTICAL
mdj roundtrip: OK (186 bytes)
plain MIDI (no SEM1): OK (10694 bytes, 9 tracks)
```

### Regenerating icons (optional)
```powershell
python tools\make_icons.py
```
The script keys out the `#C0C0C0` background from `icons/*.bmp` (32×32) and `icons/*_16.bmp` (16×16) into transparent PNGs in `res/`. 24×24 variants are intentionally not used.

## Running
- **KEmulator**: open `dist/MusicDJ.jad` (or drag it onto `KEmulator.exe`).
- **Phone**: install `dist/MusicDJ.jar` + `dist/MusicDJ.jad` as a MIDlet.

Build outputs are also compatible with any MIDP 2.0 device; the layout adapts to screen size.

## Controls (quick reference)
| Action | Keys / softkeys |
|---|---|
| Default Select | left softkey `Select` (opens picker for the selected cell) |
| Default Play / Stop | center / OK / `5` |
| Swap play/select | Settings → `Swap play and select actions` (main screen only: left softkey ↔ Play/Stop, center ↔ Select) |
| During playback | left softkey is always `Stop`, center also stops; right softkey `Menu` |
| Menu | right softkey `Menu` |
| Bars... | `#` or `Menu → Bars...` (digits 1–7 in the submenu trigger actions immediately, 0 cancels) |
| Cells... | `*` or `Menu → Cells...` (digits 1–3 trigger actions immediately, 0 cancels) |
| Move | arrows with wrap-around; on small one-line screens Up/Down switch instrument row (also during playback) |
| Picker | `1`–`4` categories, arrows, `*` preview, `Insert`/`Back` |
| Save / Load | `Menu → Save Song...` / `Load Song...` (file browser: Select opens folders / `Save here` / loads file; Cancel right) |
| Loop | `Menu → Loop` (default Off, remembered) |
| Exit | `Menu → Exit` (asks confirmation if project has unsaved changes) |

## Project layout
```
src/com/musicdj/         Java sources (MIDlet, canvases, MIDI/SEM1 codec, RMS/file IO)
res/                     loop banks + demo MIDI, instrument/icon PNGs
icons/                   source 32×32 and 16×16 BMP icons
tools/TestExport.java    desktop export/roundtrip test
tools/make_icons.py      optional icon PNG generator (Pillow)
build.bat                javac 1.3 -> preverify -> jar/jad
test_export.bat          desktop verification after build
build_manifest.txt       JAR manifest
dist/                    prebuilt MusicDJ.jar and MusicDJ.jad
```

## Notes
- `Save Song...` always writes MusicDJ-compatible `.mid` with `SEM1` (except when the optional `Save plain MIDI (Won't open in MusicDJ later!!!)` checkbox is ticked). `Settings → MIDI Playback` affects playback encoding only, never export.
- `.mdj` files (JSON, MusicDJ Redux / PC recreation format) can be loaded but are not saved by this app.
- Loop state defaults to **Off** and is stored in RMS (`MusicDJLoop`); settings live in RMS (`MusicDJSet`); session autosave lives in RMS (`MusicDJ`).

## License
WTFPL — Do What The Fuck You Want To Public License, Version 2. See [LICENSE](LICENSE).
