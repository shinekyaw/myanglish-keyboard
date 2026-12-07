# Myanglish & Burmese Transliteration Research Report

**Scope:** Primary-source investigation of informal Myanglish (chat/keyboard Romanization) and formal Burmese transliteration standards, evaluated directly against our offline Rust engine ([`phonetic.rs`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs), [`segmenter.rs`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/segmenter.rs), [`lexicon.rs`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/lexicon.rs), [`myanmar_reorder.rs`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/myanmar_reorder.rs)) and embedded lexicons in [`rust-core/data/`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/data).

---

## 1. Primary Sources Consulted

| Source | Type | License / Authority | Exact URL / Local Path |
| :--- | :--- | :--- | :--- |
| **BGN/PCGN 1970 Agreement** (*Romanization of Burmese*, validated Oct 2017) | Official US/UK Geographic Standard | UK PCGN / US BGN | <https://assets.publishing.service.gov.uk/media/5ab4dec7ed915d78bc23450f/ROMANIZATION_OF_BURMESE.pdf> |
| **MLC Transcription System (MLCTS, 1980)** | Official Myanmar Language Commission Spec | Myanmar Language Commission | <https://en.wikipedia.org/wiki/MLC_Transcription_System> |
| **Unicode 16.0 Ch. 16 (§16.3 Myanmar)** & **UTN #11 v4** | Canonical Script Encoding Spec | Unicode Consortium | <https://www.unicode.org/versions/Unicode16.0.0/core-spec/chapter-16/> · <https://www.unicode.org/notes/tn11/tn11-4.html> |
| **WaitZar (`yathit/waitzar`)** | Open-source C++/Java Romanized IME | Open Source (GitHub) | <https://github.com/yathit/waitzar> (`eclipse_project/rhymes.txt`, `onsets.zg.txt`, `specials.zg.txt`, `cross_platform_library/data/model2/mywords.txt`) |
| **Burglish (`scriptive/burglish` v1.9.12)** | Open-source JS Myanglish Transliterator | Open Source (GitHub) | <https://github.com/scriptive/burglish/blob/master/asset/burglish.js> |
| **`mya2rom` (`myanmaropenwordnet/mya2rom`)** | IPA / MLCTS / SEALang / Simple Converter | Open Source (GitHub) | <https://github.com/myanmaropenwordnet/mya2rom/blob/master/romanisations.js> |
| **`myRoman` (`ye-kyaw-thu/myRoman`)** | Burmese Person-Name Romanization Corpus (100,121 rows) | `Apache-2.0` | <https://github.com/ye-kyaw-thu/myRoman/blob/main/person-name/person-name.ver1.0.txt> |
| **`mm-myanglish-translator-js` (`TheParadance`)** | Crowdsourced Social-Media Myanglish Dictionary (2,464 pairs) | GitHub (`NONE` declared) | <https://github.com/TheParadance/mm-myanglish-translator-js/blob/main/src/dict.js> · `src/func.js` |
| **`myX-myanmar-to-myanglish-corpus` (`DatarrX`)** | Parallel Myanmar / Myanglish / Official Standard Corpus (2,121 sentences) | `CC-BY-SA-4.0` | <https://huggingface.co/datasets/DatarrX/myX-myanmar-to-myanglish-corpus> |
| **`myWord` & `oppaWord` (`ye-kyaw-thu`)** | Burmese Word Unigram/Bigram & G2P Lexicons | `MIT` | <https://github.com/ye-kyaw-thu/myWord> · <https://github.com/ye-kyaw-thu/oppaWord> |
| **ICU `burmesedict.txt` / `BurmeseWords.txt`** | Exhaustive Wordlist for Line/Word Breaking (41,113 entries) | `Unicode-3.0` / BSD-3-Clause | [`BurmeseWords.txt`](file:///Users/skka/.gemini/antigravity-cli/brain/250c6236-6859-4df0-a6d2-24e583699783/scratch/mboard/Core/Resources/BurmeseWords.txt) · [`BurmeseWords-LICENSE.txt`](file:///Users/skka/.gemini/antigravity-cli/brain/250c6236-6859-4df0-a6d2-24e583699783/scratch/mboard/Core/Resources/BurmeseWords-LICENSE.txt) |
| **Burmese Phonology & Grammar** | Linguistic Reference (Sandhi, Tones, Particles) | Wikipedia / Academic refs | <https://en.wikipedia.org/wiki/Burmese_phonology> · <https://en.wikipedia.org/wiki/Burmese_grammar> |

---

## 2. Unicode Myanmar Block & Structural Rules vs. Current Engine

Per **Unicode 16.0 §16.3** (`U+1000–U+109F`, plus Extended-A `U+AA60–U+AA7F`, Extended-B `U+A9E0–U+A9FF`, Extended-C `U+116D0–U+116FF`) and **Table 16-4 (Modern Burmese Syllabic Structure)**:

1. **Canonical Storage Order of Medials:**
   In Table 16-4, medials always follow the strict order:
   $$\text{medial } ya\ (\text{U+103B } \text{ျ}) \;/\; ra\ (\text{U+103C } \text{ြ}) \;\rightarrow\; \text{medial } wa\ (\text{U+103D } \text{ွ}) \;\rightarrow\; \text{medial } ha\ (\text{U+103E } \text{ှ})$$
   - **Critical Bug in [`phonetic.rs#L538-L543`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs#L538-L543):** When `has_w` is true, the engine unconditionally appends `\u{103D}` to `onset_mm`: `format!("{onset_mm}\u{103D}")`. For any onset already ending in medial `ှ` (`\u{103E}`), such as `sh -> ရှ`, `hl -> လှ`, `hm -> မှ`, `hn -> နှ`, `hng -> ငှ`, `hny -> ညှ`, this generates **invalid out-of-order sequences** (`ရှွေ` `\u101B\u103E\u103D\u1031` instead of `ရွှေ` `\u101B\u103D\u103E\u1031`, `လှွန်` instead of `လွှန်`, `မှွေး` instead of `မွှေး`). Currently only `slang_map.tsv` hides this for `shwe -> ရွှေ`.
2. **Tall `ါ` (`U+102B`) vs. Round `ာ` (`U+102C`):**
   - [`myanmar_reorder.rs#L164-L168`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/myanmar_reorder.rs#L164-L168) correctly selects tall `ါ` for bare `{ခ, ဂ, င, ဒ, ပ, ဝ}` and also for `ဒွါ` (`base == 'ဒ' && medials == ['ွ']`), switching to round `ာ` when other medials (`ြ/ျ/ွ`) are present (e.g., `ပြာ`, `ခြာ`, `ခွာ`, `ပွား`).
   - **Bug in [`phonetic.rs#L462-L464`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs#L462-L464) & `#L549`:** `tall_aa_consonant(onset)` receives `onset_with_w` (`"ဒွ"`), which fails `matches!(onset, "ခ" | "ဂ" | "င" | "ဒ" | "ပ" | "ဝ")`, so `dwar` generates `ဒွာ`/`ဒွား` instead of `ဒွါ`/`ဒွါး` (e.g., `ဒွါရ`).
3. **Asat (`U+103A`) vs. Dot Below (`U+1037`) Canonical Equivalence:**
   - Unicode 16.0 §16.3 explicitly warns: Table 16-4 places `U+103A` (CCC=9) before `U+1037` (CCC=7), whereas Unicode NFC reorders `U+1037` before `U+103A` (`င့်္` / `င့်` = `1004 1037 103A`).
   - Audit of primary files reveals mixed encodings across the ecosystem:
     - [`phonetic.rs`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs) and [`myanmar_words.tsv`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/data/myanmar_words.tsv) (18 occurrences) and [`BurmeseWords.txt`](file:///Users/skka/.gemini/antigravity-cli/brain/250c6236-6859-4df0-a6d2-24e583699783/scratch/mboard/Core/Resources/BurmeseWords.txt) (2,164 occurrences) use **NFC** (`1037+103A`).
     - `ye-kyaw-thu/myRoman` uses **Table 16-4** (`103A+1037`).
     - `ye-kyaw-thu/oppaWord/data/myMono.freq` mixes **both** (`184` `1037+103A` vs. `399` `103A+1037`).
   - Therefore, any imported corpus frequency table **must be NFC-normalized** before ingestion into `myanmar_words.tsv` / `myanmar_bigrams.tsv`, and `Lexicon` lookups should also handle NFC-normalized `prev_myanmar_context` from external apps.
4. **Kinzi (`င်္` = `<U+1004, U+103A, U+1039>`) and Stacked Consonants (`U+1039`):**
   - `phonetic.rs` generates only unstacked single syllables (`generate_syllables` cannot synthesize kinzi or Pali conjuncts like `မင်္ဂလာ`, `အင်္ဂလိပ်`, `မန္တလေး`, `ကမ္ဘာ`, `ဝိဇ္ဇာ`, `သစ္စာ`, `ဒုက္ခ`, `ဗုဒ္ဓ`, `ကိစ္စ`, `ပစ္စည်း`). In `WaitZar` (`specials.zg.txt`), these are handled via explicit lexical mappings (e.g., `$မင်္ဂ = minga`, `$သင်္ကြန် = thingyam`, `$သင်္ဘော = thinbaw`, `$ကမ္ဘာ = kabar`, `$ကိစ္စ = katesa`, `$ပစ္စည်း = pyitsee`). Expanding `myanmar_words.tsv` + `slang_map.tsv` (or adding a multi-syllable dictionary table) is required for Pali/Sanskrit conjuncts.

---

## 3. Phonetic Mappings: Formal Standards vs. Real-World Myanglish vs. `phonetic.rs`

### 3.1 Consonants, Medials, and Pre-Aspirated Sonorants

#### A. Formal Systems vs. Informal Myanglish
| Category | Myanmar | BGN/PCGN 1970 | MLCTS (1980) | Real-World Myanglish (`myX`, `WaitZar`, `Burglish`, `myRoman`) | Current [`phonetic.rs`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs#L21-L73) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Unaspirated stops | က စ တ ပ | `k, s, t, p` *(voiced `g, z, d, b`)* | `k, c, t, p` | `k, s/c, t, p` *(plus voiced `g, z, d, b`)* | Covered (`c` -> `စ/ဆ/က`) |
| Aspirated stops | ခ ဆ ထ ဖ | `k, s, t, p` *(no `h`!)* | `hk, hc, ht, hp` | `kh/hk/k`, `s/hs/ss/hsa`, `ht/th/t`, `ph/hp/f/p` | `kh, hk, hs, ht, ph, hp, f`; missing `ss` (`ဆ`) & `c` -> `ခ`? (has `k->ခ:48`, `t->ထ:55`, `p->ဖ:45`, `s->ဆ:92`) |
| Voiced stops | ဂ ဇ ဒ ဗ ဘ | `g, z, d, b` | `g, j, d, b, bh` | `g, z/j, d, b/v` (`ဗ` = `b/v`, `ဘ` = `b/bh/v`) | **Missing `v` onset!** (`ဗ/ဘ` in WaitZar `ဗ=v`, Burglish `v:['ဗ','ဘ']`, TheParadance `vu:'ဘူး'`) |
| Dental fricative | သ | `th` | `s` | `th`, `s` (`သ` as `s` in `sadi`/`sa`), `d` (voiced `ð`) | `th` (`သ:100`), `s` (`သ:40`); **missing `d -> သ` for voiced `[ð]`** (e.g. `kuthal`/`kudho` `ကုသိုလ်`) |
| Retroflex/Pali | ဋ ဌ ဍ ဎ ဏ ဠ | `t, t, d, d, n, l` | `t, ht, d, dh, n, l` | `t/tt, ht/th, d/dh, n/nh, l` | Only `ဏ` (low score 25 under `n`); others absent from onsets |
| Palatal/Approximant | ည ဉ / ယ ရ | `ny` / `y` | `ny` / `y, r` | `ny` (`ည/ဉ`), **`ngy` (`ငြ`!)**, `y/r` (`ရ`/`ယ`) | `ny -> ည, ဉ`; **`ngy` missing; `ny` lacks `ငြ`!** (`myRoman`: `ငြိမ်း` = `nyein` 700×) |
| Medial `-y-/-r-` | ကျ ကြ ချ ခြ ပြ ဗြ မြ ဖြ | `Cy`, `ch` (`gy` voiced) | `Cy`, `Cr` | `ky/kr/gya`, `ch/chy/khy/j`, `py/pr`, `by/br`, `my/mr`, `phy/hpy/phr/fy` | Only `hpy, phy, ky, ch, gy, py, by, my, tr, kr, pr, mr`. **Missing: `khy`, `chy`, `ly`, `hly`/`lhy`, `hmy`/`mhy`, `ngy`/`ngr`, `gr`, `dr`, `br`, `phr`, `fy`** |
| Pre-aspirated sonorants | နှ မှ လှ ငှ ညှ ဝှ | `hC` (`hM-` for `မှ`) | `hn, hm, hl, hng, hny, hw` | **Both `hC` and `Ch` (`mh, nh, lh, ngh, nyh, wh`)!** | Only `hn, hm, hl, hng, hny, hw`. **ZERO post-`h` sonorants (`mh, nh, lh, ngh, nyh, wh`)!** |
| Palatal sibilant | ရှ လျှ သျှ | `sh` | `hr`, `hly`, `hsy` | `sh`, `hy`, `lhy`, `hly`, `shy` | `sh -> ရှ, လျှ, ဆ`; **missing `hy`, `lhy`, `hly`, `shy`, `သျှ`** |

**Quantitative evidence of onset gaps from primary corpora:**
- In `DatarrX/myX` (2,121 sentences): **`mhar` (`မှာ`) appears 255 times vs. `hmar` 13 times** (nearly 20:1 preference for post-`h` `mh-` over `hm-`). In `TheParadance/dict.js`, post-`h` sonorants (`mh`, `nh`, `lh`, `ngh`, `nyh`, `wh`) appear in **86 entries** (e.g., `mhar`, `a mhat`, `nhote`, `nhone`, `nghat`, `nhwar`, `lhaw`). Yet [`phonetic.rs`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs) currently returns `[]` for `mhar`, `nhit`, `lha`, `ngha`, `nyha`, `hmyaw`, `mhyaw`, `lhyauk`, `hlyauk`, `lyaw`, `ngyein`, `khyar`, and `hyin`.
- In `DatarrX/myX`, `ငယ်` (`သူငယ်ချင်း`) is repeatedly spelled `ngyal` (`thu ngyal chin`), `မြှုပ်` is `hmyoat`, `ချဲ့` is `chyae`, and `ဖျား` / `ဖြ` can be `fyar` (`Burglish`: `fy`, `fw`).
- **Missing `-y-`/`-r-` + `-w-` ordering fix:** When `shwe` (`ရွှေ`), `hlwan` (`လွှမ်း`), `hmwe` (`မွှေး`), or `hnwe` (`နွှဲ`) are generated dynamically via `has_w`, `phonetic.rs` must insert `\u{103D}` **before** `\u{103E}` (giving `ရွှ`, `လွှ`, `မွှ`, `နှွ`), and likewise handle `kyw`, `chw`, `myw`, `pyw`, `phyw` cleanly.

---

### 3.2 Rimes, Finals, and Tone Lengthening

Comparing [`RIME_RULES`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs#L75-L460) (52 rules) against **BGN/PCGN 1970**, **MLCTS**, **WaitZar** (159 rimes in `rhymes.txt`), **Burglish** (203 rime keys in `wB`), **`myRoman`**, **`TheParadance`**, and **`myX`**:

| Target Burmese Rime(s) | BGN/PCGN | MLCTS | Real-World Myanglish Variants | Currently in `phonetic.rs` | Missing / Gap in `phonetic.rs` |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `-ိ / -ီ / -ီး` | `i` | `i. / i / i:` | `i, ee, y, e, ii` (`myX`: `pyee`, `pyi`, `de`, `yee`) | `ee`, `i`, `e` (partial) | Missing `ii`, `ey` (`-ီး`/`-ည်`), `ye` (`-ည်`/`-ည်း`); `e` lacks `-ီ`/`-ီး` |
| `-ု / -ူ / -ူး` | `u` | `u. / u / u:` | `u, uu, oo` (`myX`: **`buu` 160×** vs `bu` 24×; `WaitZar`: `-ူး=uu`) | `oo`, `u` | **Missing `uu`** (`buu`, `huu`, `yuu` all return `[]`!) |
| `-ေ / -ေး / -ေ့` | `e` | `e / e: / e.` | `ay, ei, e, aye, ey, ai` (`Burglish`: `ay, aye, ei, ey`; `myRoman`: `ဝေ=wai` 1396×) | `ay`, `e` | **Missing `ei`, `aye`, `ey`, standalone `ai`** (`paye`, `thaye`, `wai` return `[]`) |
| `-ဲ / -ဲ့ / -ယ် / -ည်` | `è` (`ယ်/ဲ`); `i,in,e` (`ည်`) | `ai: / ai. / ai` (`ဲ/ယ်`); `any` (`ည်`) | `ae, eh, e, el, ell, al, ai, air, ael` (`myX`: `bae` 66×, `tair`, `lell`; `Burglish`: `eh, ae, el, ei`) | `ae`, `al`, `el`, `e` | **Missing `eh`, `ell`, `air`, `ael`, standalone `ai`**; `ae` ranks `ယ်` (78) below `ဲ` (100) and `ည်း` (90) |
| `-ော / -ော် / -ော့` | `aw` | `au: / au / au.` | `aw, au, or, aww, awt, ot` (`WaitZar`: `ေ-ာ့=ot`, `ေ-ာ်=aww`; `myX`: `tawt`) | `aw`, `au`, `or` | **Missing `ot`, `awt`, `aww`** (`tawt`, `pot`, `tot`, `aww` all return `[]`) |
| `-ို / -ို့ / -ိုး` | `o` | `ui / ui. / ui:` | `o, oh, oe, ou, oo` (`Burglish`: `o, oh, oe, ou, oo`) + **`-ိုယ်` (`ကိုယ်`), `-ိုလ်` (`ဗိုလ်`)** | `o`, `oh`, `oe` | **Missing `ou`, `oo->ို/ိုး`, and `-ိုယ်`/`-ိုလ်` targets under `o/oh/oe`** (`ko` never emits `ကိုယ်`!) |
| `-ောင် / -ောင်း / -ောင့်` | `aung` | `aung` | `aung, oung, aun, oun, aunt, ount` (`myX`: `saunt`, `moung`) | `aung`, `oung` | **Missing `aunt`, `ount`, `aun`, `oun`** (`saunt` returns `[]`!) |
| `-ိုင် / -ိုင်း / -ိုင့်` | `aing` | `uing` | `aing, ine, aine, eing, ein, aing` (`myRoman`: `khine` 4692×, `hline` 609×) | `aing`, `eing` | **Missing `ine`, `aine`** (`khine`, `hline`, `nine`, `sine`, `tine` all return `[]`!) |
| `-ိန် / -ိမ် / -ိန်း / -ိမ့်` | `ein` | `in / im` | `ein, ain, eain, ane, ame, aim, eim` (`TheParadance`: `lame`, `lane`; `WaitZar`: `-ိန်=ane`) | `ein`, `ain`, `eain` | **Missing `ane`, `ame`, `aim`, `eim`** (`lame`, `lane`, `chane` return `[]`!) |
| `-ုန် / -ုမ် / -ုံ / -ုံး` | `ôn` | `un / um` | `one, on, own, ohm, ohn, oan, oom, oon` (`Burglish`: `one, on, ohm, ohn, oan, oom`) | `one`, `ohn`, `on` | **Missing `own`, `ohm`, `oan`, `oom`** (`pown`, `kown`, `ohm` return `[]`!) |
| `-ုတ် / -ုပ် / -ုက်` | `ôk` | `ut / up / uk` | `ote, oke, oat, oak, oot, ut, up` (`myX`: **`loat` 134×** vs `lote` 47×, `hoat` 20×; `TheParadance`: `oak`) | `ote`, `oke`, `ut`, `up` | **Missing `oat`, `oak`, `oot`** (`loat`, `hoat`, `oak` all return `[]`!) |
| `-ိတ် / -ိပ် / -ိက်` | `eik` | `it / ip` | `ate, eit, ait, aite, eik, ake, ade, ape` (`myX`: `sate` 105×, `hteite`; `TheParadance`: `htake`, `lade`) | `eit`, `ait`, `ate`, `eik` | **Missing `ake`, `ade`, `ape`, `aite->ိတ်/ိပ်`** (`htake`, `shake`, `lade` return `[]`!) |
| `-ောက်` | `auk` | `auk` | `auk, ouk, out, aut` (`myX`: `nout` 26×, `thout` 25×, `yout` 9×; `WaitZar`: `out`) | `auk`, `ouk` | **Missing `out`, `aut`** (`thout`, `nout`, `yout` all return `[]`!) |
| `-ိုက်` | `aik` | `uik` | `aik, ite, ike, aite, it` (`myX`: `kyaite` 13× vs `kyite` 4×) | `aik`, `ite`, `ike` | **Missing `aite`** (`kyaite`, `laite` return `[]`!) |
| `-က် / -တ် / -ပ် / -စ်` | `et, at, it` | `ak, at, ap, ac` | `-က်`: `et, ek, at` (`myRoman`: `htet` 909×, `htat` 899×; `myX`: `twat` 55×, `sat`); `-တ်/-ပ်`: `at, ap`; `-စ်`: `it, et` | `et`, `ek`, `at`, `ap`, `it` | `et` lacks `စ်` high rank? (72); `at` has `က်` (82), `it` has `ိတ်` (78); missing `yat/yet` disambiguation |
| `-ွန် / -ွတ် / -ွပ်` | `un, ut` | `wan, wat, wap` | `un, oon, wan, ut, oot, wat, wut` (`myRoman`: `htun` 962×, `htoon` 960×; `Burglish`: `oon, oot`) | `un`, `ut` (`ွတ်` 88) | **Missing `oon`, `oot`, `wan`, `wat`, `wut` explicit rimes** (`htoon`, `soon`, `hloot` return `[]`!) |
| `-ွေ / -ွယ် / -ွဲ` | `we, wè` | `we, wai` | `we, way, wae, wal, wel, wael, ywe` (via medial `w` + rime) | Dynamic `w` + `e/ay/ae/al/el` | Dynamic `w` works for `dway/ywae/wel`, **but fails `wael` (`wael` missing), `way` with `sh/hl/hm/hn` (`shwe` -> `ရှွေ` bug!), and `ywe` (`၍` missing)** |
| `ျ/ြ` clusters (`ya/yar/yaung/ywe`) | `Cya, Cyaung` | `Cya, Cra` | `kya, kyar, kyaung, pyaung, myar, chyae, lyaw, hmyaw` | Hardcoded in `ONSET_RULES` (`ky, py, my, gy, ch, by, phy, hpy`) | Only works for those 8 onsets; fails `khy, chy, ly, hly, lhy, hmy, mhy, ngy, gr, dr, br`, and `၍` (`ywe`) |
| Standalone `အ` / Indep. vowels | `a-, i, u, e, aw` | `a., i./i, u./u, e, au:/au` | `oo/u` (`ဦး/ဦ/အူ/ဥ`), `ei` (`ဤ/၏`), `ae` (`ဧ`), `aww/aw` (`ဩ/ဪ`) | Special-cases only `ဦ`/`ဦး` + `အူး` | Missing `အူ` for `u/oo`, `ဥ` for `u`, `ဣ/ဤ` for `i/ee/ei`, `ဧ` for `aye/ae/ay`, `ဩ/ဪ` for `aw/aww`, `၍` for `ywe`, `၏` for `ei/i` |
| Tone lengthening (double chars) | *(unmarked)* | `:` (high) | `nn, rr, yy, ss` (`myX`: `lann`, `narr`, `sarr`, `tann`, `chinn`, `buu`; `TheParadance`: `detectDoubleSound()`) | Only `arr`, `arn`, `ee`, `oo` | Missing general doubled-final stripping (`lann -> lan + း`, `sarr -> sar + း`, `yayy -> yay + း`, `chinn -> chin + း`, `taw -> taww`) |

---

### 3.3 Voiced Consonant Sandhi & Spoken vs. Literary Particles

#### A. Voiced Consonant Sandhi Rules
Per **BGN/PCGN 1970** (page 1 table) and **Burmese Phonology** (Nishi 1998; Jenny & San San Hnin Tun 2016):
- Voiceless unaspirated and aspirated stops/affricates/fricatives become **voiced** intervocalically (after open vowels) or after nasal finals (`-n`, `-ng`, `-m`, `-ny`), except after glottal-stop checked syllables (`-k, -c, -t, -p`) or on the first syllable of a phrase:
  - `က / ခ` (`/k, kʰ/`) → **`g`** (`/ɡ/`) — e.g. `တကယ်` → `ta gae` (`myX`: 98× `gae` vs. 3× `kae`), `စကား` → `sa gar` (13×), `မင်္ဂလာ` → `mingala`, `လက်ဖက်ရည်` / `မုန့်ဟင်းခါး` (`mohinga`), `တစ်ခု` → `ta khu / ta gu`, `သူ့ကို` → `thu go`
  - `စ / ဆ` (`/s, sʰ/`) → **`z`** (`/z/`) — e.g. `အစီအစဉ်` → `a si a zin` (`myX`), `ငါးစီး` → `nga zi` (`5 zi`), `စဉ်းစား` → `sin zar` (`စား`→`zar`), `ပုစွန်` → `pa zun`
  - `တ / ထ` (`/t, tʰ/`) → **`d`** (`/d/`) — e.g. `တွေ` → `dway` (`myX`: **189× `dway`** vs. 46× `tway`), `တို့` → `do` (**39× `do`** vs. 1× `to`), `တယ်` → `de / dal` (**131× `de`**), `သတိ` → `thadi / di` (20×), `တော်` → `daw` (`kyundaw`), `တစ်` → `da`
  - `ပ / ဖ` (`/p, pʰ/`) → **`b`** (`/b/`) — e.g. `ပြီးပြီ` → `pyi bi / p bi`, `ရေပူ` → `yay bu`, `သင်္ဘော` → `thinbaw`, `စံပယ်` → `sabal`, `ပါ` → `ba` (`mingalaba`), `ပဲ` → `bae` (`ဒါပေမဲ့` / `ဟုတ်ပါဘူး` → `par bu`)
  - `ကျ / ကြ / ချ / ခြ` (`/tʃ, tʃʰ/`) → **`gy / j`** (`/dʒ/`) — e.g. `အင်္ကျီ` → `a ngyee` (`myX`), `ကြီး` → `gyi`, `ကြိုက်` → `gyaik`, `ချက်` → `jet` (`ဟင်းချက်`)
  - `သ` (`/θ/`) → **`ð`** (rendered `d` or `th` in Myanglish) — e.g. `ဘယ်သူ` → `badu / balthu`

**Impact on `phonetic.rs` and `segmenter.rs`:**
- In [`phonetic.rs`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs#L54-L66), `g -> က` has score `75`, `d -> တ` has `70`, `b -> ပ` has `60`, `z -> စ` has `45` (and `z -> ဆ` is **missing**!), `gy -> ကျ/ကြ` has `82/90` (and `gy -> ချ/ခြ` is **missing**!), `j -> ကျ` has `65` (and `j -> ကြ/ချ/ခြ` is **missing**!).
- In `segmenter.rs`, `STEP_COST = -7000` and `phonetic_adj = (phonetic_score - 180) * 18` heavily penalizes voiced variants (e.g., `d`→`တ` loses `(70-100)*18 = -540`, `z`→`စ` loses `(45-95)*18 = -900`, `b`→`ပ` loses `(60-100)*18 = -720`) even when preceded by a vowel/nasal word (`prev_context`)! Adding **context-aware sandhi relaxation** (reducing the voicing penalty when `prev_myanmar_context` or previous DP beam ends in a vowel or nasal, rather than a stop `-က်/-စ်/-တ်/-ပ်`) directly models Burmese phonology without hurting initial-position accuracy.

#### B. Spoken vs. Literary Endings & Particle Variants
| Myanmar (Spoken) | Literary Eq. | `DatarrX/myX` Observed Myanglish | `TheParadance` / Chat Slang | Current `phonetic.rs` + `slang_map.tsv` Coverage |
| :--- | :--- | :--- | :--- | :--- |
| `တယ်` (`/dɛ̀~tɛ̀/`) | `သည်` | `tal` (774), `de` (131), `tae` (21), `dal`, `te` | `tl`, `dl`, `tal`, `dal`, `deht` | `tl, tal, dal, deht` in `slang`; `te/de` emit `တယ်` only at `86/56` via `e` |
| `မယ်` (`/mɛ̀/`) | `မည်` | `mal` (105), `mae` (2), `mlar` (`မလား`) | `ml`, `mal`, `mel`, `mae`, `me` | `ml, mal` in `slang`; `mel` via `el` (196); `me` via `e` (186); `mae` via `ae` (178, below `မဲ` 200) |
| `ဘူး` (`/bú/`) | `—` (`မ...`) | `buu` (160), `bu` (24), `boo` (2), `pu` (1) | `bu`, `boo`, `buu`, `phu`, `pu`, `vu` | `bu, boo` in `slang`; **`buu` FAILS (`[]`)**; `pu` favors `ပူ`; **`vu` FAILS** |
| `လား` (`/lá/`) | `လော` | `lar` (132), `larr` (1) | `l`, `lr`, `lar`, `la`, `lah`, `lrr` | All 6 in `slang`; `larr` fails exact phonetic (`arr` works if `l+arr`, wait `larr` -> `လား` 198!) |
| `နဲ့` (`/nɛ̰/`) | `နှင့်` | `nae` (103) | `n`, `nae`, `naet`, `nat`, `nak`, `nt`, `ne`, `neh` | `n, nae, naet` in `slang`; **`nat`, `nak`, `nt`, `neh` missing** |
| `ရဲ့` (`/jɛ̰/`) | `၏` | `yae` (84) | `y`, `yae`, `ye`, `yeh` | `yae` in `slang`; **`y` in `slang` maps to `ရယ်` (not `ရဲ့`!)**; `ye` works via `e` |
| `လည်း` (`/lɛ́/`) | `လည်း` (`၎င်း`) | `lae` (5), `lar` (11) | `lae`, `le`, `ll`, `lel`, `leh` | `lae, le` in `slang`; **`ll`, `lel`, `leh` missing** |
| `ပြီးပြီ` (`/pjí bì/`) | `ပြီးပြီ` | `pyi pyi`, `pyee pyi`, `pyi p`, `p lar` (`ပြီးပြီလား`) | `pb`, `pbi`, `p p`, `pyi bi`, `pyi p` | `pb, pbi, pbl, pblr, pbi lar` in `slang`; **`p` alone = `ပြီး`, `pp` / `ppl` / `p p` / `pyi bi` / `pyi p` / `pyee pyi` missing** |
| `ဘယ်လို` (`/bɛ̀ lò/`) | `မည်သို့` | `bae lo` | `bl`, `bllo`, `bello`, `bal lo` | `bl, bllo, bello` in `slang`; `bae lo` works as 2 tokens (`bae` 176 -> `ဘဲ` #1 unless `ဘယ်` wins via bigram!) |

---

## 4. Chat Shorthand, Numeric Slang & Code-Switching Patterns

Audited across [`slang_map.tsv`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/data/slang_map.tsv) (448 rows), `TheParadance/dict.js` (2,464 pairs), and `DatarrX/myX` (2,121 sentences):

1. **Consonant-Skeleton & `-g` (`-aung`) Contractions:**
   - Single-letter particles: `p` (`ပြီး`/`ပြီ`), `l` (`လား`/`လဲ`), `n` (`နဲ့`), `y` (`ရယ်`/`ရဲ့`), `m` (`မ`/`မယ်`), `d` (`ဒီ`), `k` (`က`).
   - Vowel-dropped 2–3 char abbreviations: `kg` (`ကောင်း`), `mg` (`မောင်`), `tg` (`တောင်`), `kyg` (`ကြောင်`), `ag` (`အောင်`), `tl/dl` (`တယ်`), `ml` (`မယ်`), `pr` (`ပါ`), `tr` (`တာ`), `br` (`ဘာ`), `bl` (`ဘယ်လို`), `ht` (`ဟုတ်`), `ms` (`မရှိ`), `mtb` (`မသိဘူး`), `nt` (`နဲ့`), `ll` (`လဲ`), `nw` (`နော်`), `tot` (`တော့`), `kwl` (`ကွဲ`), `twr` (`သွား`), `pyw` (`ပြော`), `kyz` (`ကျေးဇူး`), `mglp` (`မင်္ဂလာပါ`), `pol` (`ပြင်ဦးလွင်`), `ygn` (`ရန်ကုန်`), `mdy` (`မန္တလေး`), `npt` (`နေပြည်တော်`).
   - **Gap in `slang_map.tsv`:** Currently has `kg`, `nk`, `nkl`, `nkt`, `pbi`, `bello`, `tl`, `ml`, `pr`, `ht`, `ms`, `kyz`, `mglp` — **missing `mg`, `tg`, `kyg`, `ag`, `dl`, `nt`, `ll`, `nw`, `tot`, `pp`, `p p`, `ppl` (note `ppl` = `people` vs `ပြီးပြီလား`), `pol`, `sry`, `thx`, `gn`, `bd`, `gp`**.
2. **Numeric Substitutions (Homophonic & Regional):**
   - `3` = **`သုံး`** ("three" / "use") — documented in `TheParadance/dict.js` (`'3': 'သုံး'`, `'san 3 kyi': 'စမ်းသုံးကြည့်'`, `'3 sint': 'သုံးဆင့်'`).
   - `8` = **`အိပ်`** (visual/homophonic or chat slang: `'8 b': 'အိပ်ပြီ'` in `TheParadance/dict.js`).
   - `555` = laughter ("ha ha ha", Thai `ห้า` influence in Myanmar/SEA youth chat); `520` / `2358` = Chinese-origin numeric slang (`我爱你` / `爱上我吧`) occasionally present in Myanmar social media datasets (`TheParadance/dict.js`).
   - **Critical Engine Gap:** [`phonetic.rs#L495`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/phonetic.rs#L495) and [`segmenter.rs#L26`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/segmenter.rs#L26) reject any token containing non-ASCII-lowercase bytes (`!lower.bytes().all(|b| b.is_ascii_lowercase())`), so mixed alphanumeric tokens (`3sint`, `8b`, `1khu`, `5yat`) or apostrophes (`nat'`) fail both phonetic generation and DP segmentation.
3. **Mixed English–Myanmar Code-Switching:**
   - Two distinct patterns observed in `myX` and `TheParadance`:
     1. **Unadapted English nouns/tech terms inline** (`data`, `code`, `software`, `app`, `website`, `API`, `internet`, `COVID-19`, `2FA`, `3D Printing`, `phone`, `number`, `degree`, `link`, `error`, `post`, `platform`), followed directly by Myanmar case/topic particles (`ka`, `ko`, `mhar`, `nae`, `dway`).
     2. **Semantic English-for-Burmese substitution in Myanglish chat**: e.g., `use` for `သုံး` (`san use kyi` = `စမ်းသုံးကြည့်`), `eat` for `စား`, `dog` for `ခွေး`, `money` for `ပိုက်ဆံ`, `work` for `အလုပ်`.
   - Current [`english_words.txt`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/data/english_words.txt) (731 entries) handles Pattern 1 via `EnglishTier::Strong` vs `Ambiguous`, which works well for common chat/tech words, though 731 words is small compared to real tech/everyday code-switching (`degree`, `number`, `platform`, `error`, `interface`, `service`, `store`, `mini`, `digital`, `credit`, `salary`, `schedule`, `location`, `traffic`, `order`, `delivery`, `booking`, `account`, `password`, `otp`, etc. are missing or need checking).

---

## 5. Open-Source Burmese Wordlists & Corpora for Offline Lexicons

### 5.1 Comparison of Primary Resources

| Resource | Size / Type | License | Canonical Order & Quality | Overlap with Current `myanmar_words.tsv` (807 unique words) | Verdict for Offline IME |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Current [`myanmar_words.tsv`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/data/myanmar_words.tsv)** | 954 rows (**807 unique**, 147 duplicates) | Project internal | Clean NFC (`1037+103A`), hand-curated spoken frequencies | Baseline (100%) | Too small (<1K words); many common words & literary/spoken forms absent |
| **Current [`myanmar_bigrams.tsv`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/data/myanmar_bigrams.tsv)** | 106 word bigrams | Project internal | Hand-curated | Baseline | Far too small for DP disambiguation across open vocabulary |
| **ICU `burmesedict.txt` ([`BurmeseWords.txt`](file:///Users/skka/.gemini/antigravity-cli/brain/250c6236-6859-4df0-a6d2-24e583699783/scratch/mboard/Core/Resources/BurmeseWords.txt))** | 41,113 unique entries | **`Unicode-3.0`** (ICU 78.1; derived from `kanyawtech/myanmar-karen-word-lists` / `my-l10n` / NCSoft, BSD-3-Clause) | Clean NFC (`2,164` `1037+103A`, `0` `103A+1037`); **NO frequencies**; avg 9.08 codepoints; includes many rare/archaic/Pali compounds (`ကကတစ်`, `ကကုသန်ဘုရား`) | **692 / 807** (85.7%); misses 115 colloquial/inflected/modern words (`တကယ်လား`, `ချစ်တယ်`, `ကိစ္စမရှိဘူး`, `ဂိမ်း`, `ဆိုင်ကယ်`) | **Good as a secondary dictionary / valid-word filter**, *not* sufficient alone as a frequency lexicon |
| **`ye-kyaw-thu/myWord` (`dict_ver1/unigram-word.txt` & `bigram-word.txt.*`)** | **124,676 words** with corpus counts; multi-part word & phrase bigrams | **`MIT`** | Real segmented Burmese corpus counts (`ပါ 299793`, `ကို 258018`, `တယ် 246316`, `နေ 162869`, `တွေ 148179`, `နဲ့ 90893`, `ဘူး 79662`); mixed `1037/103A` (must NFC-normalize) | **756 / 807** (93.7%!) | **#1 Recommended primary frequency backbone** (MIT, high colloquial + formal coverage, includes bigrams!) |
| **`ye-kyaw-thu/oppaWord` (`data/myMono.freq` & `myg2p_mypos.dict`)** | 21,846 tokens with corpus counts + G2P/POS dict | **`MIT`** | Formal/news-heavy (`သည် 1104050`, `၏ 284701`, `၌ 138673`); **mixed order (`184` `1037+103A` vs `399` `103A+1037`)** | **611 / 807** (75.7%) | Great secondary formal/news frequency & G2P/POS reference after NFC normalization |
| **`ye-kyaw-thu/myRoman`** | 100,121 Burmese person-name Romanizations | **`Apache-2.0`** | Uses `103A+1037` order; empirically documents name/syllable variants (`khine`, `hline`, `htoon`, `nyein`, `wai`) | — | Valuable for personal-name lexicon & Myanglish variant validation |
| **`DatarrX/myX-myanmar-to-myanglish-corpus`** | 2,121 parallel sentences | **`CC-BY-SA-4.0`** | Spoken chat + formal sentences with real Myanglish + `official_standard` | — | **Best offline evaluation benchmark** for Myanglish->Myanmar accuracy; note ShareAlike terms if redistributed verbatim |
| **Asian Language Treebank (ALT) Myanmar** | ~20,000 segmented & POS-tagged sentences | **`CC-BY-NC-SA-4.0`** | High-quality UCSY/NICT gold segmentation | — | **Avoid in commercial app distribution** due to `NC` (Non-Commercial) clause |
| **Leipzig Corpora Collection (`mya`)** | Downloadable news/wiki/web corpora | **`CC BY`** (download) / `CC BY-NC` (web UI) | Requires Myanmar word segmentation (e.g., via `myWord`) | — | Viable if needed, though `myWord` already provides pre-segmented counts |
| **CC-100 Burmese** | ~46 MB raw (~993 MB community Unicode) | Common Crawl / As-is | Unsegmented web text, noisy | — | Overkill compared to `myWord` |
| **`hermitdave/FrequencyWords` & `rspeer/wordfreq`** | Multi-language freq lists | — | **Burmese (`my`) is NOT supported** in either repo | 0% | Not available |

### 5.2 Top High-Frequency Words Missing from `myanmar_words.tsv`
Cross-checking `myWord/unigram-word.txt` and `oppaWord/myMono.freq` against `myanmar_words.tsv` surfaces ultra-high-frequency words missing from our lexicon:
- **Grammatical & discourse particles:** `ခဲ့` (past, 83k in `myWord` / 268k in `myMono`), `တဲ့` (relativizer, 108k / 248k), `သည်` (184k / 1.1M), `နှင့်` (229k), `မှ` (63k / 174k), `သို့` (147k), `၍` (142k), `၌` (138k), `ဖြင့်` (119k), `ကြ` (plural verb, 181k), `ကြောင့်` (87k), `ဖို့` (80k), `မည်` (86k), `ခြင်း` (204k), `စွာ` (61k), `သင့်` (61k).
- **High-frequency morphemes & nouns/verbs:** `ကိုယ်` (95k in `myMono`, also ungeneratable by `phonetic.rs` `ko`), `ပြည်` (101k), `ငံ` (98k), `ဆုံး` (92k), `တည်` (111k), `ချက်` (69k), `တွင်း` (64k), `ရင်း` (52k), `ပိုင်း` (52k), `ခြား` (51k), `အတွက်`, `ပေါ်`, `တိုင်း`, `ဒေသ`, `ပြဿနာ`.

---

## 6. Highest-Impact Gaps & Recommended Engine / Data Updates

### Priority 1: Correctness & Unicode Canonical Fixes (`rust-core/src/phonetic.rs`)
1. **Fix medial `-w-` insertion order (`phonetic.rs#L539-L543`):** Insert `\u{103D}` **before** trailing `\u{103E}` (`ှ`), so `shwe` -> `ရွှေ` (`\u{101B}\u{103D}\u{103E}\u{1031}`), `hlwan` -> `လွှန်`, `hmwe` -> `မွှေး`, `hnwe` -> `နှွဲ`.
2. **Fix `tall_aa_consonant` with medials (`phonetic.rs#L462-L464`, `#L549`):** Match [`myanmar_reorder.rs#L164-L168`](file:///Users/skka/Documents/My%20Pojects/myanglish-keyboard/rust-core/src/myanmar_reorder.rs#L164-L168) so `ဒွါ` (`base == "ဒ" && has_w`) uses tall `ါ` (`dwar -> ဒွါး/ဒွါ`).
3. **Add missing standalone `အ` / independent vowel mappings (`attach_rime`):** Emit `အူ` alongside `ဦ`/`ဦး` for `u`/`oo`, plus `ဥ` (`u`), `ဣ/ဤ` (`i`/`ee`/`ei`), `ဧ` (`aye`/`ae`), `ဩ/ဪ` (`aw`/`aww`), `၍` (`ywe`), `၏` (`ei`/`i`).
4. **Remove dead rule on `phonetic.rs#L335`** (`("\u{102D}င်", 0, false)`).

### Priority 2: High-Frequency Onset, Medial, and Rime Expansion (`rust-core/src/phonetic.rs`)
1. **Add post-`h` sonorants & missing medials to `ONSET_RULES`:**
   - Post-`h` sonorants: `mh` (`မှ`), `nh` (`နှ`), `lh` (`လှ`), `ngh` / `nhg` (`ငှ`), `nyh` / `nhy` (`ညှ`), `wh` (`ဝှ`).
   - Missing palatal/rhotic medials & `ငြ` rule: `ny -> ငြ` (essential for `ngyein` / `nyein -> ငြိမ်း`), `ngy` (`ငြ`, `ငယ်`-style chat), `hmy`/`mhy` (`မြှ`, `မျှ`), `hly`/`lhy`/`ly` (`လျှ`, `လျ`), `khy`/`chy` (`ချ`, `ခြ`), `hy` (`ရှ`, `လျှ`), `gr` (`ဂြ`), `dr` (`ဒြ`), `br` (`ဗြ`), `phr` (`ဖြ`), `fy` (`ဖျ`/`ဖြ`), `v` (`ဗ`, `ဘ`), `ss` (`ဆ`).
2. **Add missing high-frequency rimes to `RIME_RULES`:**
   - **`uu`** (`-ူး/-ူ/-ု` — `buu` is 6.7× more common than `bu` in `myX`!)
   - **`oat` / `oak`** (`-ုတ်/-ုပ်/-ုက်` — `loat` is 2.8× more common than `lote` in `myX`!)
   - **`out` / `aut`** (`-ောက်` — `thout`, `nout`, `yout`!)
   - **`ine` / `aine`** (`-ိုင်/-ိုင်း/-ိုင့်` — `khine`, `hline`, `nine`, `sine`, `tine`!)
   - **`aunt` / `ount`** (`-ောင့်` — `saunt`, `taunt`!)
   - **`aite`** (`-ိုက်` — `kyaite`, `laite`!)
   - **`ane` / `ame` / `aim`** (`-ိန်/-ိမ်/-ိန်း/-ိမ့်` — `lame`, `lane`, `chane`!)
   - **`ake` / `ade`** (`-ိတ်/-ိပ်` — `htake`, `shake`, `lade`!)
   - **`oon` / `oot`** (`-ွန်/-ွတ်/-ုန်/-ုတ်` — `htoon`, `soon`, `hloot`!)
   - **`own` / `ohm` / `oan`** (`-ုန်/-ုမ်/-ုံ/-ုံး` — `pown`, `kown`, `ohm`!)
   - **`ot` / `awt` / `aww`** (`-ော့/-ော/-ော်` — `tawt`, `pot`, `tot`, `aww`!)
   - **`ei` / `aye` / `ey` / `eh` / `ell` / `air` / `wael` / standalone `ai`** (`-ေ/-ေး/-ဲ/-ဲ့/-ယ်/-ည်`)
   - **`ou` & `-ိုယ်`/`-ိုလ်` under `o`/`oh`/`oe`/`oo`** (so `ko` generates `ကိုယ်`!)
3. **Handle doubled final letters (visarga/nasal tone lengthening):** Support normalizing doubled trailing letters (`lann`→`lan`, `sarr`→`sar`, `yayy`→`yay`, `chinn`→`chin`) with a boost toward `း`/`မ်း`/`န်း` rimes.

### Priority 3: Context-Aware Voicing Sandhi & Numeric/Shorthand Support (`segmenter.rs`, `slang_map.tsv`)
1. **Context-aware sandhi in `phonetic.rs` / `segmenter.rs`:** Add voiced-to-unvoiced mappings where missing (`z -> ဆ`, `gy -> ချ/ခြ`, `j -> ကြ/ချ/ခြ`, `d -> သ`), and soften the voicing penalty in `segmenter.rs` when the preceding syllable ends in a vowel or nasal (`dway`, `do`, `gae`, `gar`, `zi`, `de`, `bi`).
2. **Expand `slang_map.tsv`:** Add `-g` contractions (`mg`, `tg`, `kyg`, `ag`), particle shorthands (`dl`, `nt`, `ll`, `nw`, `tot`, `pp`, `buu`, `dway`), and numeric slang (`3 -> သုံး`, `8b -> အိပ်ပြီ`) while allowing digits inside `slang_exact` before rejecting numeric strings in `phonetic.rs` / `segmenter.rs`.

### Priority 4: Offline Lexicon & Bigram Expansion (`rust-core/data/` + `scripts/`)
1. **Build a curated offline lexicon from `ye-kyaw-thu/myWord` (`MIT`) + `oppaWord` (`MIT`):**
   - Extract the top ~15,000–25,000 NFC-normalized unigrams from `myWord/dict_ver1/unigram-word.txt` (124,676 words, 93.7% overlap with our current 807 words) merged with our colloquial chat entries and ICU `BurmeseWords.txt` (`Unicode-3.0`) as a supplementary valid-word floor, replacing the duplicated 954-row `myanmar_words.tsv`.
   - Extract the top ~10,000–20,000 NFC-normalized word bigrams from `myWord/dict_ver1/bigram-word.txt.*` (`MIT`), scaled to log-frequency scores, replacing the 106-row `myanmar_bigrams.tsv`.
2. **Adopt `DatarrX/myX` (2,121 sentences) as an offline regression test suite** to measure top-1 and top-3 Myanglish conversion accuracy before and after each engine update.
