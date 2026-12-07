# Emoji Standards & Android IME Emoji Implementation Research Report

**Scope:** Primary-source investigation of Unicode Emoji standards (UTS #51 & Unicode Emoji data files), Android platform glyph/font behavior across API 26–35, Jetpack `androidx.emoji2` / `emoji2-emojipicker` internals, and IME UI/memory best practices—evaluated directly against our strictly offline Android keyboard (`minSdk = 26`, `targetSdk = 35`, zero `INTERNET` permission) in [`EmojiPickerView.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt), [`KeyboardView.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardView.kt), [`KeyboardLayouts.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardLayouts.kt), [`MyanglishImeService.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/MyanglishImeService.kt), [`MyanglishSession.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/MyanglishSession.kt), [`KeyboardPrefs.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/prefs/KeyboardPrefs.kt), [`AndroidManifest.xml`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/AndroidManifest.xml), and [`build.gradle.kts`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/build.gradle.kts).

---

## 1. Primary Sources Consulted

| Source | Type | License / Authority | Exact URL / Local Path |
| :--- | :--- | :--- | :--- |
| **Unicode Technical Standard #51 (UTS #51)** (*Unicode Emoji*) | Canonical Emoji Architecture Spec | Unicode Consortium | <https://www.unicode.org/reports/tr51/> |
| **Unicode Emoji 16.0 Data (`emoji-test.txt`, `emoji-sequences.txt`, `emoji-zwj-sequences.txt`)** | Canonical Keyboard & Display Test Data | Unicode Consortium (`Unicode-3.0`) | <https://www.unicode.org/Public/emoji/16.0/emoji-test.txt> · <https://www.unicode.org/Public/emoji/16.0/emoji-sequences.txt> · <https://www.unicode.org/Public/emoji/16.0/emoji-zwj-sequences.txt> · <https://www.unicode.org/Public/emoji/> |
| **Unicode CLDR Emoji Annotations (`en.xml`, `my.xml`)** | Official Short Names (TTS) & Search Keywords | Unicode Consortium (`Unicode-3.0`) | <https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotations/en.xml> · <https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotations/my.xml> |
| **Android `Paint.hasGlyph(String)`** | Platform Font Fallback API Reference (API 23+) | Google / Android Developers | <https://developer.android.com/reference/android/graphics/Paint#hasGlyph(java.lang.String)> |
| **Android `android.icu.text.BreakIterator`** | Grapheme Cluster Boundary API (API 24+) | Google / Android Developers | <https://developer.android.com/reference/android/icu/text/BreakIterator> |
| **Android Emoji Picker & Emoji2 Guides / Release Notes** | Official Jetpack Emoji Docs & Changelogs | Google / Android Developers | <https://developer.android.com/develop/ui/views/text-and-emoji/emoji-picker> · <https://developer.android.com/develop/ui/views/text-and-emoji/emoji-compat> · <https://developer.android.com/jetpack/androidx/releases/emoji2> |
| **Android Platform Releases & Android 12–15 Feature Notes** | OS Release Milestones & Updatable Fonts / COLRv1 | Google / Android Developers / AOSP | <https://developer.android.com/tools/releases/platforms> · <https://developer.android.com/about/versions/13/features> · <https://source.android.com/docs/core/fonts/custom-font-fallback> |
| **AOSP `androidx/emoji2/emoji2-emojipicker` Source** | Reference Implementation (`EmojiPickerView`, `EmojiView`, `UnicodeRenderableManager`, `FileCache`, `DefaultRecentEmojiProvider`, `StickyVariantProvider`) | `Apache-2.0` (AOSP) | <https://android.googlesource.com/platform/frameworks/support/+/androidx-main/emoji2/emoji2-emojipicker/src/main/java/androidx/emoji2/emojipicker/> |
| **AOSP `PaintCompat.java`** | `Paint.hasGlyph()` Compat Wrapper | `Apache-2.0` (AOSP) | <https://android.googlesource.com/platform/frameworks/support/+/androidx-main/core/core/src/main/java/androidx/core/graphics/PaintCompat.java> |
| **AOSP `platform/external/noto-fonts` & `googlefonts/noto-emoji`** | Shipped Noto Emoji Metadata & Release Tags | `Apache-2.0` / `OFL-1.1` | <https://android.googlesource.com/platform/external/noto-fonts> · <https://github.com/googlefonts/noto-emoji/releases> |
| **Google Maven `androidx.emoji2` & `material` POM/AARs** | Exact Artifact Sizes & Transitive Dependencies | Google Maven | <https://dl.google.com/dl/android/maven2/androidx/emoji2/group-index.xml> · <https://dl.google.com/dl/android/maven2/androidx/emoji2/emoji2-emojipicker/1.6.0/> · <https://dl.google.com/dl/android/maven2/androidx/emoji2/emoji2-bundled/1.6.0/> |
| **Android `RecyclerView` & IME Guides** | Official IME & View Recycling Docs | Google / Android Developers | <https://developer.android.com/develop/ui/views/layout/recyclerview> · <https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method> |
| **Local Project Files Audited** | Current IME Implementation & Build Config | Project internal | [`EmojiPickerView.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt) · [`KeyboardView.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardView.kt) · [`KeyboardLayouts.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardLayouts.kt) · [`KeyboardTheme.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardTheme.kt) · [`MyanglishImeService.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/MyanglishImeService.kt) · [`MyanglishSession.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/MyanglishSession.kt) · [`KeyboardPrefs.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/prefs/KeyboardPrefs.kt) · [`build.gradle.kts`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/build.gradle.kts) |

---

## 2. Unicode Emoji Technical Standard (UTS #51) & `emoji-test.txt`

### 2.1 Canonical Groups, Subgroups, and Ordering (`emoji-test.txt`)

Per Unicode Emoji 16.0 [`emoji-test.txt`](https://www.unicode.org/Public/emoji/16.0/emoji-test.txt) (5,331 lines; dated `2024-08-14`), entries are arranged in **CLDR collation order**—explicitly noted in the file header as *"recommended (but not required!) for keyboard palettes"*—under 9 content `# group:` headers plus 1 `# group: Component` section (which holds modifier/hair components rather than standalone palette emojis):

| # | Canonical `# group:` | `fully-qualified` Count | Subgroups (`# subgroup:`) |
| :-: | :--- | :---: | :--- |
| 1 | `Smileys & Emotion` | **169** | 16 (`face-smiling`, `face-affection`, `face-tongue`, `face-hand`, `face-neutral-skeptical`, `face-sleepy`, `face-unwell`, `face-hat`, `face-glasses`, `face-concerned`, `face-negative`, `face-costume`, `cat-face`, `monkey-face`, `heart`, `emotion`) |
| 2 | `People & Body` | **2,261** | 16 (`hand-fingers-open`, `hand-fingers-partial`, `hand-single-finger`, `hand-fingers-closed`, `hands`, `hand-prop`, `body-parts`, `person`, `person-gesture`, `person-role`, `person-fantasy`, `person-activity`, `person-sport`, `person-resting`, `family`, `person-symbol`) |
| — | `Component` | **0** *(9 `component`)* | 2 (`skin-tone` `U+1F3FB..U+1F3FF`, `hair-style` `U+1F9B0..U+1F9B3`) |
| 3 | `Animals & Nature` | **159** | 8 (`animal-mammal`, `animal-bird`, `animal-amphibian`, `animal-reptile`, `animal-marine`, `animal-bug`, `plant-flower`, `plant-other`) |
| 4 | `Food & Drink` | **131** | 7 (`food-fruit`, `food-vegetable`, `food-prepared`, `food-asian`, `food-sweet`, `drink`, `dishware`) |
| 5 | `Travel & Places` | **218** | 11 (`place-map`, `place-geographic`, `place-building`, `place-religious`, `place-other`, `transport-ground`, `transport-water`, `transport-air`, `hotel`, `time`, `sky & weather`) |
| 6 | `Activities` | **85** | 5 (`event`, `award-medal`, `sport`, `game`, `arts & crafts`) |
| 7 | `Objects` | **264** | 18 (`clothing`, `sound`, `music`, `musical-instrument`, `phone`, `computer`, `light & video`, `book-paper`, `money`, `mail`, `writing`, `office`, `lock`, `tool`, `science`, `medical`, `household`, `other-object`) |
| 8 | `Symbols` | **224** | 14 (`transport-sign`, `warning`, `arrow`, `religion`, `zodiac`, `av-symbol`, `gender`, `math`, `punctuation`, `currency`, `other-symbol`, `keycap`, `alphanum`, `geometric`) |
| 9 | `Flags` | **270** | 3 (`flag`, `country-flag`, `subdivision-flag`) |
| **Total** | **9 Palette Groups** (+ `Component`) | **3,781** | **100 subgroups** (`98` palette + `2` component) |

Across all lines in Emoji 16.0 `emoji-test.txt`, the status counts are: **`fully-qualified`: 3,781**, **`minimally-qualified`: 1,009**, **`unqualified`: 243**, and **`component`: 9**. Note that `People & Body` accounts for 59.8% of all 3,781 `fully-qualified` entries due to Fitzpatrick skin-tone and gender/couple combinatorics—which is why keyboards collapse skin-tone/gender variants behind a long-press popup on the ~110–150 base human/gesture emojis rather than showing 2,261 flat cells in the main grid (compare Jetpack `emoji2-emojipicker`'s `emoji_category_people.csv` at 151 base lines vs `emoji_category_people_gender_inclusive.csv` at 110 base lines).

### 2.2 Qualification Status, Variation Selectors (`U+FE0F`), and Sequence Rules (UTS #51)

Per [UTS #51](https://www.unicode.org/reports/tr51/) (§1.4.5 ED-18/18a/19, §1.4.6 ED-20–23, §2.4, §2.7.1) and [`emoji-sequences.txt`](https://www.unicode.org/Public/emoji/16.0/emoji-sequences.txt) / [`emoji-zwj-sequences.txt`](https://www.unicode.org/Public/emoji/16.0/emoji-zwj-sequences.txt):

1. **Qualification Definitions & Keyboard Requirement:**
   - **`fully-qualified` (ED-18):** A qualified emoji character or sequence where *every* emoji character with `Emoji_Presentation=No` carries its required explicit Variation Selector-16 (`U+FE0F`). Covers the entire **RGI** (*Recommended for General Interchange*) set.
   - **`minimally-qualified` (ED-18a):** An emoji sequence where the first character is qualified, but a later character lacks `U+FE0F` (e.g., `1F3CB FE0F 200D 2640` `🏋️‍♀` missing the trailing `FE0F` on `2640`).
   - **`unqualified` (ED-19):** Missing an initial/required `U+FE0F` (e.g., `263A` `☺` instead of `263A FE0F` `☺️`; `270C` `✌` instead of `270C FE0F` `✌️`; `1F3CB 200D 2640 FE0F` `🏋‍♂`).
   - **UTS #51 §2.7.1 Rule for Keyboards:** *"User Input: only fully-qualified emoji ZWJ sequences should be generated by keyboards and other user input mechanisms."* Keyboards must **never** emit `unqualified` or `minimally-qualified` forms (otherwise apps like messaging clients may render monochrome text glyphs like `☺` or `❤` instead of color emoji).
2. **Presentation Selectors (`U+FE0F` vs `U+FE0E`):**
   - `U+FE0F` (VS16) forces **emoji presentation** on dual-presentation characters (`Emoji_Presentation=No`, e.g., `2764 FE0F` `❤️`, `2600 FE0F` `☀️`, `2708 FE0F` `✈️`, `270C FE0F` `✌️`, `1F327 FE0F` `🌧️`, `1F336 FE0F` `🌶️`). `U+FE0E` (VS15) requests **text presentation**.
3. **Fitzpatrick Skin-Tone Modifiers (`U+1F3FB`–`U+1F3FF`, UTS #51 §2.4) & Critical VS16 Rule:**
   - The five modifiers (`U+1F3FB` light / Type 1–2, `U+1F3FC` medium-light / Type 3, `U+1F3FD` medium / Type 4, `U+1F3FE` medium-dark / Type 5, `U+1F3FF` dark / Type 6) immediately follow an `Emoji_Modifier_Base` character (`RGI_Emoji_Modifier_Sequence`, 655 sequences in Emoji 16.0).
   - **Critical Implementation Rule (UTS #51 §2.7.1):** An `emoji_modifier_sequence` **must NOT contain `U+FE0F` after the base character**, even when the unmodified base requires `U+FE0F`! Verified in `emoji-test.txt`:
     - Unmodified `victory hand`: `270C FE0F` (`✌️`, `fully-qualified`)
     - Modified `victory hand: light skin tone`: **`270C 1F3FB`** (`✌🏻`, `fully-qualified` — **no `FE0F`**!)
     - Naive string concatenation (`"✌️" + "\uD83C\uDFFB"`) produces the defective sequence `270C FE0F 1F3FB`, which fails `Paint.hasGlyph()` and renders improperly across platforms. Skin-tone construction must strip any `U+FE0F` immediately preceding the modifier insertion point (or use pre-enumerated `fully-qualified` tuples from `emoji-test.txt`).
4. **ZWJ Sequences (`U+200D`, ED-16, 1,468 `RGI_Emoji_ZWJ_Sequence` entries in Emoji 16.0):**
   - Join multiple `emoji_zwj_element`s into a single composite glyph: e.g., heart modifiers (`2764 FE0F 200D 1F525` `❤️‍🔥`), gender variants (`1F3CB FE0F 200D 2640 FE0F` `🏋️‍♀️`), hair-style sequences (`1F9D1 200D 1F9B0` `🧑‍🦰` using `U+1F9B0..U+1F9B3`), professions, and multi-person couples/families.
   - If a device's font lacks a ligature for a ZWJ sequence, it falls back to displaying each constituent emoji side-by-side (e.g., `❤️🔥` instead of `❤️‍🔥`), which is why **runtime `Paint.hasGlyph()` testing is essential**.
5. **Keycap Sequences (ED-14c, 12 entries) & Flag / Tag Sequences (ED-14, ED-14a, 259 + 3 entries):**
   - **Keycaps:** `[0-9#*] \x{FE0F 20E3}` (`0️⃣..9️⃣`, `#️⃣`, `*️⃣` — always require `U+FE0F` before `U+20E3`).
   - **Country Flags:** Pairs of Regional Indicator Symbols (`U+1F1E6..U+1F1FF`) matching ISO 3166-1 alpha-2 codes (e.g., `1F1F2 1F1F2` → `🇲🇲` Myanmar, `1F1F9 1F1ED` → `🇹🇭`, `1F1F8 1F1EC` → `🇸🇬`).
   - **Subdivision Tag Sequences (ED-14a):** `1F3F4` + tag chars `U+E0020..U+E007E` + `U+E007F` (3 RGI entries: England, Scotland, Wales).
6. **Grapheme Cluster Atomicity (ED-17):**
   - UTS #51 ED-17 explicitly specifies: *"all emoji sequences are single grapheme clusters: there is never a grapheme cluster boundary within an emoji sequence. This affects editing operations, such as cursor movement or deletion."*

### 2.3 Unicode / Noto Color Emoji Support Across Android API 26–35

Our app targets **`minSdk = 26` (Android 8.0) through `targetSdk = 35` (Android 15)** with **zero `INTERNET` permission** ([`build.gradle.kts#L12-L13`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/build.gradle.kts#L12-L13), [`AndroidManifest.xml#L4-L5`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/AndroidManifest.xml#L4-L5)). Cross-referencing AOSP [`platform/external/noto-fonts`](https://android.googlesource.com/platform/external/noto-fonts) (`emoji-compat/data/emoji_metadata.txt` across `android-8.0.0_r1`–`android-15.0.0_r1`), [`googlefonts/noto-emoji` releases](https://github.com/googlefonts/noto-emoji/releases), and official Android platform/Emoji2 documentation ([Platform Releases](https://developer.android.com/tools/releases/platforms), [Android 13 Features](https://developer.android.com/about/versions/13/features), [Emoji Compatibility](https://developer.android.com/develop/ui/views/text-and-emoji/emoji-compat), [Emoji2 Releases](https://developer.android.com/jetpack/androidx/releases/emoji2)):

| API Level | Android Version (Release) | Base AOSP Emoji Version (`emoji_metadata.txt` entries) | System Font Update Capability & Rendering Notes |
| :---: | :--- | :--- | :--- |
| **API 26** | Android 8.0 Oreo (2017) | **Emoji 5.0** (`2,686` entries) | Static `/system/fonts/NotoColorEmoji.ttf` (replaced "blob" emojis); **cannot update emoji font** post-OTA ([EmojiCompat docs](https://developer.android.com/develop/ui/views/text-and-emoji/emoji-compat)). |
| **API 27** | Android 8.1 Oreo (2017) | **Emoji 5.0** (`2,686` entries) | Static system font; lacks Emoji 11.0–16.0 (`🥰`, `🥭`, `🧋`, `🫶`, `🪷` all render as tofu `☐`). |
| **API 28** | Android 9.0 Pie (2018) | **Emoji 5.0** in `android-9.0.0_r1` metadata (`2,686`) / **Emoji 11.0** in OEM Android 9 builds | Static system font (cannot be updated independently of OS OTA on Android ≤ 11). |
| **API 29** | Android 10 (2019–2020) | **Emoji 12.0** (`2,847` entries; Noto `v2019-11-19-unicode12`) | Static system font; adds `🛕`, `🛺`, gender-neutral & accessibility emojis. Lacks Emoji 13.0–16.0 (`🧋`, `❤️‍🔥`, `🪷`). |
| **API 30** | Android 11 (2020) | **Emoji 13.0** (`3,245` entries; Noto `v2020-07-22-unicode13_0`) | Last OS version where system emoji font is **strictly static** (cannot update via Play services). Includes `🧋`; lacks Emoji 13.1 (`❤️‍🔥`) & 14.0+ (`🪷`, `🫶`). |
| **API 31** | Android 12 (Aug 2021) | **Emoji 13.1** (`3,579` entries) | Introduces **`FontManager` / Updatable System Fonts** (`/data/fonts/files/`), allowing GMS/Play system updates to push newer `NotoColorEmoji.ttf` without a full OTA ([AOSP Fonts](https://source.android.com/docs/core/fonts/custom-font-fallback)). |
| **API 32** | Android 12L (Mar 2022) | **Emoji 14.0** (`3,686` entries; Noto `v2.034`) | Adds `🪷`, `🫶`, `🫠`, multi-skin-tone handshakes; supports updatable system fonts. |
| **API 33** | Android 13 (Jun 2022) | **Emoji 14.0** at launch → **Emoji 15.0** via QPR/updatable font (Noto `v2.038`) | Introduces **COLRv1** color vector font format for `NotoColorEmoji` ([Android 13 Features](https://developer.android.com/about/versions/13/features)). |
| **API 34** | Android 14 (Jun 2023) | **Emoji 15.0 / 15.1** (Noto `v2.040`–`v2.042`) | Updatable system fonts + COLRv1; adds directional facing emojis (`‍➡️`) & Phoenix (`🐦‍🔥`). |
| **API 35** | Android 15 (Jun 2024) | **Emoji 15.1 / 16.0** (Noto `v2.047`–`v2.048`) | Universal **Updatable System Fonts** coverage—Jetpack `emoji2:1.7.0` explicitly disables `EmojiCompat` by default on API 35+ because the system font stays current natively ([Emoji2 1.7.0](https://developer.android.com/jetpack/androidx/releases/emoji2)). |

**Key Architectural Consequence for an Offline IME:**
1. On **API 26–30** (and de-Googled / AOSP ROMs on API 31–34 without GMS font updates), the system font is frozen at an older Unicode Emoji version.
2. Even if an IME bundled `emoji2-bundled` (a **10.77 MB** TTF) to draw modern emojis inside its own picker, **the IME commits raw Unicode strings to third-party apps** via `InputConnection.commitText()`. If a user on Android 9/10/11 taps `🫶` (`E14.0`) or `🪷` (`E14.0`) in the keyboard, the recipient SMS/notes/chat app (unless that app itself integrates `EmojiCompat`) will display **`☐` tofu**.
3. Therefore, **runtime glyph filtering via `Paint.hasGlyph(String)` is mandatory** for an offline IME: it guarantees 100% WYSIWYG parity with the device's active system font fallback chain, prevents tofu boxes in both the picker and target text fields, and automatically unlocks newer emojis on API 31+ devices whenever the OS or Play Services updates `NotoColorEmoji`.

---

## 3. Android Platform & Jetpack Primary Sources

### 3.1 Runtime Filtering with `Paint.hasGlyph(String)` (API 23+)

Per [`android.graphics.Paint#hasGlyph(java.lang.String)`](https://developer.android.com/reference/android/graphics/Paint#hasGlyph(java.lang.String)) (added in **API 23**, wrapped identically on API 23+ by [`PaintCompat.hasGlyph(Paint, String)`](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/core/core/src/main/java/androidx/core/graphics/PaintCompat.java)):

- **Single characters:** Returns `true` if the typeface or any font in the system fallback chain contains a glyph for the character.
- **Multi-codepoint ligatures, flags, and ZWJ sequences:** Returns `true` **only if there is a single combined glyph** representing the ligature (e.g., a Regional Indicator pair like `🇲🇲`, a Fitzpatrick modifier sequence like `👍🏽`, or a ZWJ sequence like `❤️‍🔥`). If the font would decompose `❤️‍🔥` into `❤️` + `🔥`, `hasGlyph()` returns `false`.
- **Variation selectors (`U+FE0F`):** Returns `true` **only if** the font contains a glyph specific to that variation sequence.

**AOSP Reference Pattern (`UnicodeRenderableManager.kt` + `FileCache.kt`):**
In AOSP [`UnicodeRenderableManager.kt`](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/emoji2/emoji2-emojipicker/src/main/java/androidx/emoji2/emojipicker/utils/UnicodeRenderableManager.kt) and [`FileCache.kt`](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/emoji2/emoji2-emojipicker/src/main/java/androidx/emoji2/emojipicker/utils/FileCache.kt):
1. A single static `TextPaint` (or `Paint`) instance is reused across all checks—never allocated per emoji.
2. Because checking ~1,500–3,700 emojis via `Paint.hasGlyph()` takes tens of milliseconds on cold start, `BundledEmojiListLoader` runs the filter once on `Dispatchers.IO` and persists the filtered list in **Device-Protected Storage** (`context.createDeviceProtectedStorageContext().cacheDir`) keyed by `"$osVersion.$appVersion"` (and on API 31+, optionally incorporating `Build.VERSION.INCREMENTAL` or `FontManager`/system font fingerprint, or refreshing lazily in background so Play Services font updates invalidate stale caches).
3. On API 24+, `getClosestRenderable()` checks `PaintCompat.hasGlyph(paint, emoji)` directly (with a fallback stripping `U+FE0F` only for the 5 legacy Category-Moved symbols `⚕️`, `♀️`, `♂️`, `♟️`, `♾️`).

### 3.2 `androidx.emoji2:emoji2-emojipicker` vs. Custom `RecyclerView` Implementation

Inspecting the official Google Maven POMs and AARs for `androidx.emoji2:emoji2-emojipicker:1.6.0` / `1.7.0` and `androidx.emoji2:emoji2-bundled:1.6.0`, plus the AOSP Kotlin source:

| Criterion | `androidx.emoji2:emoji2-emojipicker` (`1.6.0` / `1.7.0`) | `androidx.emoji2:emoji2-bundled` (`1.6.0`) | Custom `RecyclerView` Picker (inside existing app stack) |
| :--- | :--- | :--- | :--- |
| **AAR Size & Assets** | **351 KiB** AAR (250 entries: `classes.jar` 148 KiB, 10 category CSVs ~62 KiB, vector drawables for multi-person/variant popups) | **9.4 MiB** AAR (**10.77 MB** `assets/NotoColorEmojiCompat.ttf`) | **~20–50 KiB** curated data + CLDR search index (0 TTF bloat) |
| **Transitive Dependencies** | `emoji2` (150 KiB AAR), `appcompat:1.6.1`, `recyclerview:1.2.1`, `core-ktx:1.9.0`, `kotlinx-coroutines-android`, **`com.google.guava:guava:32.0.1-android`**, `kotlinx-coroutines-guava:1.9.0` | `emoji2` + `jspecify` | **Zero new dependencies** (`material:1.12.0` already pulls `androidx.recyclerview:recyclerview` transitively; [`build.gradle.kts#L45`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/build.gradle.kts#L45)) |
| **Offline Compatibility** | Works offline (bundled CSVs + `PaintCompat.hasGlyph`), **unless** paired with default `emoji2` GMS downloadable font provider (which requires Play Services + network on first fetch) | Fully offline, but only fixes drawing *inside* our app—target apps on API 26–30 still show tofu | **100% offline**; `Paint.hasGlyph()` guarantees zero tofu in both picker and target apps |
| **Variant & Multi-Person UX** | Built-in `StickyVariantProvider` (`SharedPreferences`), flat/square/bidirectional/multi-person popups (`EmojiPickerPopupView`), `RecentEmojiProvider` / `DefaultRecentEmojiProvider` (up to 3 rows, reverse chronological, `SharedPreferences`) | N/A (font provider only) | Full control over skin-tone popup (`PopupWindow` matching `KeyboardView.showAltPopup` drag-to-select!), sticky variants, and MRU recents in `KeyboardPrefs` |
| **IME Fit (`240dp` height, Palette, Controls)** | **Poor IME ergonomics without hacks:** Category bar is fixed at top (`emoji_picker.xml`), **no Back/Close-to-keyboard button**, **no repeating Backspace button**, **no search bar**, styling tied to XML theme attributes (`colorControlNormal`) rather than runtime `KeyboardPalette` presets (`Jade`, `Bagan Gold`, `Padauk Coral`, etc.) | N/A | **Exact IME fit:** Preserves `KeyboardView.BODY_HEIGHT_DP` (`240dp`), bottom action bar (Back + category icons + repeating Backspace), live `KeyboardPalette` switching, custom Myanmar/SE-Asia ordering, and offline EN+MY CLDR search |

**Verdict:** Do **not** pull `emoji2-bundled` (10.8 MB APK bloat + recipient tofu mismatch) or embed `EmojiPickerView` directly (pulls Guava, lacks IME Back/Backspace/search/palette hooks). Instead, **build a lightweight custom `RecyclerView` + `GridLayoutManager` picker borrowing the exact proven primitives from AOSP `emoji2-emojipicker`** (`Paint.hasGlyph()` + cached filter, `EmojiCellView` bitmap/fast-draw recycling, `StickyVariantProvider`, `RecentEmojiProvider` in `KeyboardPrefs`, and long-press variant `PopupWindow`).

### 3.3 Performance & Memory Best Practices for a `240dp` IME Emoji Grid

1. **`RecyclerView` + `GridLayoutManager` (Never `ScrollView` + `GridLayout`):**
   - Per [Android `RecyclerView` documentation](https://developer.android.com/develop/ui/views/layout/recyclerview), `RecyclerView` keeps only the visible viewport + scrap/recycled pool (~24–40 cells for an 8–9 column × `~194dp` scrollable area inside `240dp` total height) instead of inflating hundreds of `TextView`s.
   - Using a single vertical `RecyclerView` with `GridLayoutManager(context, spanCount)` and a `SpanSizeLookup` (headers span `spanCount`, emoji cells span `1`) enables smooth continuous scrolling across categories *and* instant `scrollToPositionWithOffset()` when a category tab is tapped, while `OnScrollListener` updates the active category tab highlight.
   - Configure `recycledViewPool.setMaxRecycledViews(VIEW_TYPE_EMOJI, 80)` (AOSP `EmojiPickerConstants.EMOJI_VIEW_POOL_SIZE = 100`) and `setHasFixedSize(true)` (since the IME body height is fixed at `240dp`).
2. **Fast Cell Rendering (Avoid Heavy `TextView` / `StaticLayout` Per Bind):**
   - Notice why AOSP [`EmojiView.kt`](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/emoji2/emoji2-emojipicker/src/main/java/androidx/emoji2/emojipicker/EmojiView.kt) avoids `TextView`: `TextView` runs `BoringLayout`/`StaticLayout`, spannables, and relayout passes on every recycle.
   - A custom `View` (drawing directly via `canvas.drawText()` with a shared `TextPaint` or async offscreen `Bitmap` cache, plus a small corner dot/triangle drawn via `Canvas` when variants exist) eliminates `TextView` layout passes, keeps scroll at 60/120 fps, and trivially supports `palette.hint` / `palette.keyPressed` updates without re-inflating views.
3. **Static Paint & Background Pre-Filtering:**
   - Run `Paint.hasGlyph()` once off the main thread (`Dispatchers.Default` / single executor) and cache the filtered indices in `deviceProtectedStorageContext.cacheDir` keyed by OS build fingerprint + app version, with a synchronous fast-path fallback for the small Recents/core subset if the picker is opened within milliseconds of cold IME start.

### 3.4 IME Touch, UX, Palette, and Offline Search Details

1. **Sticky Recents & Sticky Skin-Tone Variants (`KeyboardPrefs`):**
   - Store up to 24–32 recent emojis (3–4 rows × 8 columns) as a delimited string in `KeyboardPrefs` (`SharedPreferences`), deduped and ordered MRU (or recency-weighted), filtered through `hasGlyph()` on load.
   - Store sticky skin-tone choices as `"base=variant"` pairs (AOSP `StickyVariantProvider` format) so once a user long-presses `🙏` and picks `🙏🏽`, tapping that cell inserts `🙏🏽` directly.
2. **Skin-Tone / Variant Long-Press Popup:**
   - Anchor a `PopupWindow` above the pressed emoji cell (clamped within window bounds, matching [`KeyboardView.showAltPopup`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardView.kt#L542-L593)), styled with `palette.popupBg` and `palette.keyPressed`. Display base + 5 Fitzpatrick tones (`1F3FB..1F3FF`) in a 6-column single row (or 2-row grid for multi-person/gender variants), supporting both **tap-on-open** and **slide-to-select on long-press drag** (same `ACTION_MOVE` pattern already used in `KeyboardView`).
3. **Repeating Backspace + Grapheme-Cluster Deletion:**
   - Mirror `KeyboardView.scheduleBackspaceRepeat` (`380ms` initial delay, `65ms` repeat interval) on the emoji panel's Backspace button via `OnTouchListener` (`ACTION_DOWN` / `ACTION_UP` / `ACTION_CANCEL`).
   - Fix single-code-point deletion in `MyanglishSession.handleBackspace()` using `android.icu.text.BreakIterator.getCharacterInstance()` (available since **API 24**, inside our `minSdk = 26`).
4. **Offline Emoji Search via Unicode CLDR Annotations (`en.xml` + `my.xml`):**
   - Unicode CLDR natively provides both English ([`annotations/en.xml`](https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotations/en.xml): 1,975 TTS names + 1,975 keyword lists, 296 KB raw XML) and **Burmese** ([`annotations/my.xml`](https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotations/my.xml): 1,975 TTS names + 1,975 keyword lists, 516 KB raw XML, e.g., `🪷` → `ကြာ | စင်ကြယ်ခြင်း | ပန်းပွင့် | ဗုဒ္ဓဘာသာ`; `🙏` → `ကျေးဇူးတင်ကြောင်းပြ လက်ဟန် | ဆုတောင်းပုံ လက်ဟန် | လက်အုပ်ချီ`; `🍵` → `လက်ဖက်ရည် ပန်းကန်လုံး`).
   - Compiling a compact build-time asset (`emoji_index.tsv` or binary table, ~60–100 KB gzipped/raw) with English keywords + Burmese keywords + Myanglish phonetic aliases (`pyone`, `chit`, `lotus`, `kyar`, `khao swe`, `laphet`, `mingalaba`, `mm`) enables **instant 100% offline search** without any `INTERNET` permission.

---

## 4. Audit Against the Current Codebase

Inspecting the current Android implementation reveals **11 concrete gaps**:

| # | File & Exact Location | Observed Behavior / Gap | User / Technical Impact |
| :-: | :--- | :--- | :--- |
| 1 | [`EmojiPickerView.kt#L27-L61`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt#L27-L61) | Hardcodes only **104 emojis across 4 tabs** (`32 + 24 + 24 + 24`), with `🙏` duplicated in Tab 1 (`#L34`) and Tab 2 (`#L41`). | Missing Animals & Nature, Activities, Objects, most Symbols, and Flags (only `🇲🇲` in Tab 4). |
| 2 | [`EmojiPickerView.kt#L41,L58`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt#L41) | Hardcodes **Emoji 14.0** `🫶` (`1FAF6`) and **Emoji 13.1** `❤️‍🔥` (`2764 FE0F 200D 1F525`) with **no `Paint.hasGlyph()` check**. | On API 26–30 (`minSdk = 26`), `🫶` renders as `☐` tofu and `❤️‍🔥` breaks into `❤️🔥`. |
| 3 | [`EmojiPickerView.kt#L74-L81,L117-L133`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt#L74-L81) | Uses `ScrollView` + `GridLayout` and calls `grid.removeAllViews()` + instantiates new `TextView`s on every tab click. | Cannot scale to 1,000+ emojis without UI-thread jank, layout thrashing, and GC churn. |
| 4 | [`EmojiPickerView.kt#L114,L152-L169`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt#L114) | Backspace tab uses `setOnClickListener` only. | Holding Backspace inside the emoji picker does **not** repeat-delete (unlike [`KeyboardView.kt#L469-L480`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardView.kt#L469-L480)). |
| 5 | [`MyanglishSession.kt#L179-L183`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/MyanglishSession.kt#L179-L183) | `handleBackspace()` calls `target.getTextBeforeCursor(4)` + `Character.codePointBefore(...)` (deletes 1 code point). | **Breaks multi-code-point emojis on Backspace:** `🇲🇲` leaves `🇲`; `❤️‍🔥` leaves `❤️‍`; `👍🏽` leaves `👍`; family ZWJs leave broken sequences. |
| 6 | [`KeyboardPrefs.kt#L13-L52`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/prefs/KeyboardPrefs.kt#L13-L52) | No persistence for recent emojis or sticky skin-tone variants. | Users lose frequently used emojis on every session; no Recents category. |
| 7 | [`EmojiPickerView.kt#L119-L132`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt#L119-L132) | No long-press listener on emoji cells. | No Fitzpatrick (`U+1F3FB..U+1F3FF`) skin-tone or gender variant selection. |
| 8 | [`EmojiPickerView.kt#L96-L100,L135-L150`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt#L96-L100) | `setPalette()` updates background & tabs, never updates cell ink/ripple/popup; tabs use raw emoji glyphs without `contentDescription`. | Incomplete theme integration (`KeyboardPalette`) and poor TalkBack accessibility. |
| 9 | [`EmojiPickerView.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/EmojiPickerView.kt) & [`MyanglishImeService.kt#L178-L193`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/MyanglishImeService.kt#L178-L193) | No offline emoji search UI or CLDR keyword index. | Users cannot search across 1,000+ emojis by English, Burmese, or Myanglish terms. |
| 10 | [`KeyboardLayouts.kt#L129-L134`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardLayouts.kt#L129-L134) | `latinBottomRow` comma key omits `longPressOpensEmoji = true` (present on Burmese row `#L237` and Symbols `#L279`). | Inconsistent quick-access to emoji panel from Myanglish/English modes. |
| 11 | [`MyanglishImeService.kt#L105-L108`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/MyanglishImeService.kt#L105-L108) & [`build.gradle.kts#L42-L47`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/build.gradle.kts#L42-L47) | `build.gradle.kts` relies on `material:1.12.0` transitively rather than declaring `androidx.recyclerview:recyclerview` explicitly if used directly. | Explicit `recyclerview` dependency is cleaner and version-pinned if migrating to `RecyclerView`. |

---

## 5. Concrete, Immediately Implementable Recommendations

### Priority 1: Correctness & Zero-Tofu Safety (`MyanglishSession.kt`, `EmojiPickerView.kt`, `KeyboardLayouts.kt`)

1. **Fix Grapheme-Cluster Backspace in [`MyanglishSession.kt#L179-L183`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/MyanglishSession.kt#L179-L183):**
   - Fetch `target.getTextBeforeCursor(32)` (enough for the longest ZWJ family/couple sequence, e.g. 11–25 UTF-16 code units) and compute the final grapheme cluster length using `android.icu.text.BreakIterator.getCharacterInstance()` (API 24+, satisfies UTS #51 ED-17). Delete `before.length - prevBoundary` UTF-16 code units in one `deleteSurroundingText()` call.
2. **Filter All Emojis at Runtime via `Paint.hasGlyph(String)`:**
   - Create an `EmojiCatalog` helper with a single static `Paint` calling `paint.hasGlyph(emoji)` on `Dispatchers.IO`, caching the filtered result in `context.createDeviceProtectedStorageContext().cacheDir` keyed by `"${Build.VERSION.SDK_INT}.${Build.VERSION.INCREMENTAL}.$appVersion"` (ensuring Play Services / OS font updates on API 31+ invalidate the cache automatically).
   - Ensure every skin-tone variant sequence is generated in **UTS #51 `fully-qualified`** form (stripping `U+FE0F` before appending `U+1F3FB..U+1F3FF`, e.g., `270C 1F3FB` for `✌🏻`) and individually verified with `hasGlyph()` before appearing in the variant popup.
3. **Add `longPressOpensEmoji = true` to `latinBottomRow` Comma Key ([`KeyboardLayouts.kt#L129-L134`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardLayouts.kt#L129-L134)):**
   - Matches `buildBurmeseLetterRows()` and `SYMBOLS_1`.

### Priority 2: High-Performance `RecyclerView` Architecture & Canonical Catalog (`EmojiPickerView.kt`, `build.gradle.kts`)

1. **Replace `ScrollView` + `GridLayout` with `RecyclerView` + `GridLayoutManager(8)`:**
   - Declare `implementation("androidx.recyclerview:recyclerview:1.3.2")` (or `1.4.0`) explicitly in [`build.gradle.kts`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/build.gradle.kts) (no Guava or `emoji2-bundled` bloat).
   - Keep fixed `KeyboardView.BODY_HEIGHT_DP` (`240dp`) container height (`194dp` `RecyclerView` body + `46dp` bottom action/tab bar).
   - Render each emoji inside a lightweight custom `EmojiCellView : View` (drawing via a shared `TextPaint` and optional small bottom-right corner triangle in `palette.hint` when skin-tone variants exist, avoiding `TextView` layout overhead).
2. **Adopt All 9 Canonical UTS #51 Groups + Sticky Recents (`🕒`):**
   - Organize tabs as: **Recents (`🕒`)** + **Smileys & Emotion**, **People & Body**, **Animals & Nature**, **Food & Drink**, **Travel & Places**, **Activities**, **Objects**, **Symbols**, **Flags**—using crisp vector icons tinted via `palette.hint` / `palette.accent` with proper `contentDescription`s.
   - **Myanmar & Southeast Asia Cultural Prioritization (Gated via `Paint.hasGlyph()`):**
     - **Flags:** Lead `Flags` with `🇲🇲` (E2.0), followed by regional/diaspora neighbors (`🇹🇭`, `🇸🇬`, `🇲🇾`, `🇮🇳`, `🇨🇳`, `🇯🇵`, `🇰🇷`, `🇬🇧`, `🇺🇸`) before alphabetical/CLDR country flags.
     - **Food & Drink:** Feature `🍜` (`1F35C`, E0.6), `🍲` (`1F372`, E0.6), `🍛` (`1F35B`, E0.6), `🍚` (`1F35A`, E0.6), `🍵` (`1F375`, E0.6), `🧋` (`1F9CB`, E13.0 — auto-hidden on API < 30), `🥭` (`1F96D`, E11.0 — auto-hidden on API < 28), `🥥` (`1F965`, E5.0), `🌶️` (`1F336 FE0F`, E0.7) near the front of `Food & Drink`.
     - **People, Nature, & Travel/Events:** Promote `🙏` (`1F64F`, E0.6), `🫶` (`1FAF6`, E14.0 — API 32+), `🪷` (`1FAB7`, E14.0 — API 32+), `🌺` (`1F33A`, E0.6), `🦚` (`1F99A`, E11.0), `🐘` (`1F418`, E0.6), `🛕` (`1F6D5`, E12.0), `🛺` (`1F6FA`, E12.0), `🛵` (`1F6F5`, E3.0), `🏮` (`1F3EE`, E0.6), `🎉` (`1F389`, E0.6), `💐` (`1F490`, E0.6).

### Priority 3: Sticky Recents, Skin-Tone Variant Popup, & Repeating Backspace (`KeyboardPrefs.kt`, `EmojiPickerView.kt`)

1. **Add Sticky Recents & Sticky Variants to [`KeyboardPrefs.kt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/prefs/KeyboardPrefs.kt):**
   - `recentEmojis`: MRU list up to 24 items (3 rows × 8 columns), persisted as comma/unit-separator-joined `String` in `SharedPreferences` (use `\u001F` Unit Separator or JSON rather than `,` to stay safe across any sequence), seeded with a clean default starter set (`😂`, `❤️`, `🙏`, `👍`, `😭`, `🥰`, `🍜`, `🇲🇲`, filtered via `hasGlyph()`) when empty.
   - `stickyEmojiVariants`: `Map<String, String>` mapping base emoji → last-chosen variant (using `=` and `|` delimiters per AOSP `StickyVariantProvider`), applied when binding `EmojiCellView`.
2. **Long-Press Skin-Tone Variant `PopupWindow`:**
   - Show an anchored `PopupWindow` above the pressed `EmojiCellView` styled with `palette.popupBg` and `palette.keyPressed`, listing the unmodified base + 5 Fitzpatrick tones (`U+1F3FB..U+1F3FF`) filtered by `hasGlyph()`. Update `stickyEmojiVariants` and commit the chosen variant on selection.
3. **Repeating Backspace in `EmojiPickerView`:**
   - Replace `setOnClickListener` on the bottom-right Backspace button with an `OnTouchListener` using the exact `380ms` initial delay / `65ms` repeat cadence from [`KeyboardView.kt#L469-L480`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/android/app/src/main/java/com/myanglish/keyboard/ime/KeyboardView.kt#L469-L480), cancelling pending callbacks on `ACTION_UP`, `ACTION_CANCEL`, and `onDetachedFromWindow()`.
4. **Full `KeyboardPalette` Propagation:**
   - Update `EmojiPickerView.setPalette(newPalette)` to re-tint category vector icons, selected tab pills (`pillSelectedBg` / `accent`), header text (`palette.hint`), cell ripple/highlight (`palette.keyPressed`), and action button backgrounds (`palette.pillBg`), calling `adapter.notifyDataSetChanged()` so visible cells reflect theme switches immediately.

### Priority 4: Offline Emoji Search via CLDR (`en.xml` + `my.xml`)

1. **Generate a Compact Offline Search Asset at Build Time:**
   - Parse Unicode CLDR `annotations/en.xml` and `annotations/my.xml` (both `Unicode-3.0`) into a stripped `assets/emoji_search.tsv` (`emoji \t en_keywords \t my_keywords`, ~60–100 KB) covering all base emojis in our catalog, augmented with common Myanglish aliases (`pyone`, `ngou`, `chit`, `kyay zu`, `mingalaba`, `khao swe`, `laphet`).
   - Filter search results live against the device's `hasGlyph()`-verified catalog, keeping search **100% offline** with zero `INTERNET` permission.
