# Myanglish Keyboard — Logo Usage Guide

## The mark
**Looped m.** A Latin *m* whose last stroke curls into a round Burmese loop: romanised in, Myanmar out.
It is one even, rounded stroke, so it feels friendly and matches the round shapes of Burmese letters.

| File | Use |
|---|---|
| `myanglish-symbol-teal.svg` | Main symbol (app UI, store listing, social avatar) |
| `myanglish-symbol.svg` | Black master (all variants are made from this file) |
| `myanglish-symbol-small.svg` | **Small-size cut**: the loop is filled in. Use at 24 px and below |
| `myanglish-horizontal.svg` | Main lockup (website header, docs, README) |
| `myanglish-stacked.svg` | Square-ish spaces (splash screen, Play Store feature graphic, posters) |
| `*-black.svg` / `*-white.svg` | One-colour versions for single-ink print and dark backgrounds |
| `myanglish-wordmark.svg` | Wordmark only, for places where the symbol already appears nearby |
| `symbol/` | Favicon, web/PWA icons, app-icon tile, PNG exports, `head-snippet.html` |
| `android/` | Adaptive launcher icon vectors (foreground, background, monochrome/themed) |
| `presentation.html`, `slides/` | Presentation board with mockups |

## Colour
| Name | HEX | RGB | CMYK (approx.) | Role |
|---|---|---|---|---|
| Myanglish Teal | `#006A60` | 0 106 96 | 100 0 45 58 | Primary: symbol, icon tile, buttons |
| Mint | `#9CF2E4` | 156 242 228 | 36 0 13 0 | Accent: highlights, backgrounds |
| Deep Ink | `#00201C` | 0 32 28 | 100 0 13 87 | Wordmark and body text |

Teal and Mint are the colours the app's Material theme already uses (`colorPrimary` and `colorPrimaryContainer`), so the logo and the UI match.
The nearest Pantone is roughly **3295 C**. Check it against a physical swatch before printing.

Contrast: white on Teal is 6.5:1 (AA, including small text). Mint on Teal is 5.0:1. Deep Ink on Mint is 13:1.

## Clear space
Keep empty space around the logo at least as wide as **one stroke of the m** on every side. That is about 15% of the symbol's height.

## Minimum size
- Symbol: 16 px. **Use the small-size cut at 24 px and below**, because the open loop fills in at those sizes.
- Horizontal lockup: 96 px wide, or 20 mm in print.
- Stacked lockup: 64 px wide.

## Approved backgrounds
- Teal symbol plus Ink wordmark on white or very light surfaces.
- All-white logo on Teal, Deep Ink, or dark photos with enough contrast.
- Black or white one-colour versions for single-colour print, engraving and embroidery.

## Don't
- Stretch, skew, rotate or outline the mark.
- Recolour the symbol and the wordmark in two unrelated colours, or add gradients or shadows.
- Re-type the wordmark in another font. Always use the outlined files.
- Use the full-detail symbol below 24 px. Use the small cut instead.
- Put the logo on a busy background without a solid tile behind it.
- Turn it into a keyboard, globe or flag graphic, or add other elements to it.

## Typography
The wordmark is **Nunito ExtraBold** (weight 800), written in lowercase and converted to outlines. Its rounded ends match the symbol.
Nunito is under the SIL Open Font License, which allows logo use (licence in `Nunito-OFL.txt`).
Nunito also works as the UI and marketing typeface. For Myanmar text, pair it with **Noto Sans Myanmar** or **Padauk**.

## Android launcher icon
`android/` holds drop-in replacements for `res/drawable/ic_launcher_foreground.xml` and `ic_launcher_background.xml`.
It also includes `ic_launcher_monochrome.xml` for Android 13+ themed icons: add `<monochrome android:drawable="@drawable/ic_launcher_monochrome"/>` to both `mipmap-anydpi-v26` files.
The mark sits inside the 66 dp safe zone, so it survives circle, squircle and teardrop masks.

## Rebuilding
`build_logo.py` regenerates every vector from the geometry, which is a 30-unit stroke with radii of 15, 18, 48 and 41. Run it like this:
`python build_logo.py <out-dir> <path/to/Nunito.ttf>`. It needs `fonttools`.

## Notes and open items
- **Trademark:** clearance is not guaranteed. Run a trademark search and a reverse-image search before the public launch.
- **Reversed version:** the white artwork has the same stroke weight as the colour artwork. For very small white-on-dark uses, consider thinning it by about 3%.
- **Looks like "na":** at a glance the loop can make the mark read as "na". That was accepted as part of its character. The idea is explained in the store listing and the About screen.
