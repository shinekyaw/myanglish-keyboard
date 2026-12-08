# Myanglish Keyboard (Myanmar + Myanglish IME)

Offline-first Myanmar keyboard app with a shared **Rust** transliteration core (`UniFFI`, C ABI, and direct Rust crate), native **Android** IME (`InputMethodService`), and native desktop IMEs for **macOS** (`InputMethodKit`), **Windows** (`Text Services Framework`), and **Linux** (`IBus` & `Fcitx5`), structured for future **iOS** support.

## Features
- **Hybrid Myanglish Transliteration**: Type `nay kaung lar` or mashed `naykaunglar` → `နေကောင်းလား`.
- **Smart Join**: `Space` commits the highlighted Myanmar match without inserting an extra space; a second `Space` inserts an actual space.
- **Smart Undo-Commit**: Immediate `Backspace` after `Space` reverts the committed word back into the editable Myanglish composing buffer (where supported by the host app).
- **Desktop Ergonomics**: Raw Latin underlined inline preedit, vertical numbered candidate popup (`1`–`6`), Arrow/Tab highlight navigation, `Enter` commits without newline, `Esc` cancels, and `Shift` tap toggles Myanglish ↔ English pass-through.
- **Full Chat Shorthand**: Supports `kg` (`ကောင်း`), `pbi` (`ပြီးပြီ`), `bello` (`ဘယ်လို`), `tl` (`တယ်`), `ml` (`မယ်`), `bu` (`ဘူး`), etc.
- **Smart Mixed-Script**: Recognizes common English loanwords (`coffee`, `ok`, `meeting`, `download`, etc.) and keeps raw Romanized input as an accessible candidate.
- **Direct Myanmar Layout (Android)**: Gboard / Bagan-style compact mobile layout with smart vowel/medial reordering.
- **100% Offline & Private**: Zero network dependency; local adaptive candidate frequency learning.

## Desktop Build & Install

### macOS (`InputMethodKit`)
```bash
./macos/build-macos.sh
./macos/install-macos.sh
# Optional .dmg & .pkg:
./macos/package-macos.sh
```
Enable in **System Settings → Keyboard → Input Sources → Edit… → `+` → Burmese → Myanglish**.

### Windows (`TSF COM DLL`)
Run in PowerShell (install requires an Administrator prompt):
```powershell
.\windows\build-windows.ps1
.\windows\install-windows.ps1
```
Select **Myanglish** via `Win + Space`.

### Linux (`IBus` & `Fcitx5`)
Install dev packages (e.g. Ubuntu/Debian: `libibus-1.0-dev libglib2.0-dev fcitx5 libfcitx5core-dev libfcitx5config-dev libfcitx5utils-dev cmake pkg-config python3-gi gir1.2-gtk-3.0`):
```bash
./linux/build-linux.sh
./linux/install-linux.sh
# Optional .deb & .tar.gz:
./linux/package-linux.sh
```

## Credits & Acknowledgments

- **Author & Maintainer**: [Shine Kyaw Kyaw Aung](https://github.com/shinekyaw)
- **Lexicon & Dictionary Data** (see [rust-core/data/LICENSES.txt](rust-core/data/LICENSES.txt)):
  - [ye-kyaw-thu/myWord](https://github.com/ye-kyaw-thu/myWord) & [ye-kyaw-thu/oppaWord](https://github.com/ye-kyaw-thu/oppaWord) — Burmese unigram & bigram word frequency data (MIT License)
  - [ICU Burmese Dictionary](https://github.com/unicode-org/icu) (`burmesedict.txt`) — LeRoy Benjamin Sharon / kanyawtech (Unicode-3.0 & BSD-3-Clause)
- **Linguistic & Transliteration References** (see [docs/myanglish-research.md](docs/myanglish-research.md)):
  - [WaitZar](https://github.com/yathit/waitzar), [Burglish](https://github.com/scriptive/burglish), [mya2rom](https://github.com/myanmaropenwordnet/mya2rom), [myRoman](https://github.com/ye-kyaw-thu/myRoman), and Unicode §16.3 Myanmar / UTN #11
- **Core & Platform Tooling**:
  - [Rust](https://www.rust-lang.org/) & [UniFFI](https://github.com/mozilla/uniffi-rs), Android `InputMethodService` (Kotlin), macOS `InputMethodKit` (Swift), Windows Text Services Framework ([`windows-rs`](https://github.com/microsoft/windows-rs)), Linux [IBus](https://github.com/ibus/ibus) & [Fcitx5](https://github.com/fcitx/fcitx5), and [Nunito](docs/brand/logo/Nunito-OFL.txt) (SIL OFL 1.1) for brand typography.
