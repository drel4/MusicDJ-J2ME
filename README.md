# MusicDJ J2ME
MusicDJ J2ME is a Sony Ericsson MusicDJ-like J2ME application with some additions, compose cool ass midis on your phone, loads MIDs composed in original MusicDJ and save them in the same way.

>This project fully made with AI (icons included, but I did edited them little bit by hand), except loop banks and demo song.
>
>Feel free to not use this project if you don't like AI, this is YOUR choice.

## Why?
MusicDJ was something cool for me, but it was exclusive to some models of Sony Ericsson phones, bleh.

[MusicDJ Redux](https://github.com/pattlebass/Music-DJ) was a good enough recreation, but didn't felt quite right for me tbh.

MusicDJ J2ME resolves everything for me, it uses original packed .mid loop banks from Original MusicDJ, opens MusicDJ-composed midis and saves them in the same way (so it should open in Original MusicDJ), also adds some new things for faster composing.

## Features
- Original MusicDJ loop banks (`DRUMS.MID`, `BASS.MID`, `COMP.MID`, `ACC.MID`) and demo song from the K750 firmware.
- 4 tracks × up to 64 bars, wrap-around navigation, category-colored cells, one-line mode on small screens.
- **Bars...** menu (`#`): Remove, Add, Duplicate, Copy Bar, Paste Bar (Before / Here / After), Play This Bar, Play From This Bar.
- **Cells...** menu (`*`): Copy, Paste, Clear. Copy is single; Paste cells, Clear cells, Remove bars, Duplicate bars and Paste Bar are multi modes: changes are applied immediately on each selection — press **Back** (right softkey) to exit the mode.
- **Settings**: Start with (Last session / Demo song / New song), Language (English / Русский), Volume (slider, 10 levels), Swap play and select actions.
- **English / Russian UI** (menus, statuses, picker, file browser, help, softkey labels).
- **Playback** always uses plain MIDI without the `SEM1` chunk; `Save Song...` writes MusicDJ-compatible `.mid` with `SEM1` by default (optional checkbox saves plain MIDI without `SEM1`).
- **Load Song...** reads `.mid` with `SEM1` and `.mdj` projects (JSON / legacy binary MDJ1); `.mdj` saving was removed.
- JSR-75 file browser (`..`, `[DIR] Name`, files, `Save here`), MMAPI sound with 10-level volume, RMS autosave/settings/loop state, Exit confirmation when the project has unsaved changes.
- Export of the bundled demo is byte-identical to the original `MusicDJ Demo.mid`.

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

Prebuilt builds are attached to [GitHub Releases](https://github.com/drel4/MusicDJ-J2ME/releases)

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
| Bars... | `#` or `Menu → Bars...` (digits 1–7 trigger actions immediately, 0 cancels). Remove / Duplicate / Paste Bar apply immediately and stay active; **Back** exits. Add uses OK / Cancel. |
| Cells... | `*` or `Menu → Cells...` (digits 1–3 trigger actions immediately, 0 cancels). Copy is single; Paste and Clear apply immediately and stay active; **Back** exits. |
| Settings | `Menu → Settings...`: Start with, Language (English / Русский), Volume slider 1/10–10/10, Swap play and select actions |
| Move | arrows with wrap-around; on small one-line screens Up/Down switch instrument row (also during playback) |
| Picker | `1`–`4` categories, arrows, `*` preview, `Insert`/`Back` |
| Save / Load | `Menu → Save Song...` / `Load Song...` (file browser: Select opens folders / `Save here` / loads file; Cancel right). Save writes SEM1 MIDI unless the plain-MIDI checkbox is ticked. |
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
dist/                    build output (MusicDJ.jar / MusicDJ.jad), published in GitHub Releases
```

## Notes
- Playback always sends plain MIDI (no `SEM1`) to the MMAPI `audio/midi` player, regardless of Save Song settings.
- `Volume` is a 10-step slider (10%–100%) applied through MMAPI `VolumeControl` when supported.
- RMS stores: `MusicDJSet2` (settings), `MusicDJLoop` (Loop toggle, default Off), `MusicDJ` (session autosave).
- SHP VM fix: `FileConnection` is opened with `Connector.READ_WRITE` before `exists()/create()/truncate()`, with a safe `WRITE`-only fallback.

## License
WTFPL — Do What The Fuck You Want To Public License, Version 2. See [LICENSE](LICENSE).
