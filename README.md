# Myanglish Keyboard (Myanmar + Myanglish IME)

Offline-first Myanmar keyboard app with a shared **Rust** transliteration core (`UniFFI`) and native **Kotlin** Android IME (`InputMethodService`), designed for future **iOS** support.

## Features
- **Hybrid Myanglish Transliteration**: Type `nay kaung lar` or mashed `naykaunglar` → `နေကောင်းလား`.
- **Smart Join**: `Space` commits the top Myanmar match without inserting an extra space; a second `Space` inserts an actual space.
- **Smart Undo-Commit**: Immediate `Backspace` after `Space` reverts the committed word back into the editable Myanglish composing buffer.
- **Full Chat Shorthand**: Supports `kg` (`ကောင်း`), `pbi` (`ပြီးပြီ`), `bello` (`ဘယ်လို`), `tl` (`တယ်`), `ml` (`မယ်`), `bu` (`ဘူး`), etc.
- **Smart Mixed-Script**: Recognizes common English loanwords (`coffee`, `ok`, `meeting`, `download`, etc.) and keeps raw Romanized input as an accessible candidate.
- **Direct Myanmar Layout**: Gboard / Bagan-style compact mobile layout with smart vowel/medial reordering.
- **100% Offline & Private**: Zero `INTERNET` permission; local adaptive candidate frequency learning.
