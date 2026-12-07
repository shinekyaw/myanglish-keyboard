#!/usr/bin/env python3
"""Merge curated Myanmar chat frequencies with MIT-licensed myWord/oppaWord corpora and ICU BurmeseWords."""

from __future__ import annotations

import ast
import math
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA_DIR = ROOT / "rust-core" / "data"

MYANMAR_WORD_RE = re.compile(r"^[\u1000-\u103F\u104C-\u109F]+$")


def normalize_myanmar_nfc(text: str) -> str:
    return text.strip().replace("\u103A\u1037", "\u1037\u103A")


def is_valid_myanmar_word(word: str, max_len: int = 18) -> bool:
    if not word or len(word) > max_len:
        return False
    return bool(MYANMAR_WORD_RE.match(word))


def read_curated_words(path: Path) -> dict[str, int]:
    curated: dict[str, int] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        s = line.strip()
        if not s or s.startswith("#"):
            continue
        if "\t" not in s:
            continue
        w, freq_s = s.split("\t", 1)
        w = normalize_myanmar_nfc(w)
        try:
            freq = int(freq_s.strip())
        except ValueError:
            continue
        if w:
            curated[w] = max(curated.get(w, 0), freq)
    return curated


def read_curated_bigrams(path: Path) -> dict[tuple[str, str], int]:
    curated: dict[tuple[str, str], int] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        s = line.strip()
        if not s or s.startswith("#"):
            continue
        parts = s.split("\t")
        if len(parts) < 3:
            continue
        p = normalize_myanmar_nfc(parts[0])
        n = normalize_myanmar_nfc(parts[1])
        try:
            score = int(parts[2].strip())
        except ValueError:
            continue
        if p and n:
            key = (p, n)
            curated[key] = max(curated.get(key, 0), score)
    return curated


def main() -> None:
    corpora_dir = Path("/Users/skka/.gemini/antigravity-cli/brain/250c6236-6859-4df0-a6d2-24e583699783/scratch/corpora")
    icu_path = Path("/Users/skka/.gemini/antigravity-cli/brain/250c6236-6859-4df0-a6d2-24e583699783/scratch/mboard/Core/Resources/BurmeseWords.txt")

    curated_words = read_curated_words(DATA_DIR / "myanmar_words.tsv")
    curated_bigrams = read_curated_bigrams(DATA_DIR / "myanmar_bigrams.tsv")

    # 1. Merge ye-kyaw-thu/myWord unigram-word.txt (MIT) + oppaWord myMono.freq (MIT)
    corpus_counts: dict[str, int] = {}
    unigram_path = corpora_dir / "unigram-word.txt"
    if unigram_path.exists():
        for line in unigram_path.read_text(encoding="utf-8", errors="ignore").splitlines():
            if "\t" not in line:
                continue
            w_raw, c_raw = line.split("\t", 1)
            w = normalize_myanmar_nfc(w_raw)
            if not is_valid_myanmar_word(w):
                continue
            try:
                c = int(c_raw.strip())
            except ValueError:
                continue
            if c > 0:
                corpus_counts[w] = corpus_counts.get(w, 0) + c

    mymono_path = corpora_dir / "myMono.freq"
    if mymono_path.exists():
        for line in mymono_path.read_text(encoding="utf-8", errors="ignore").splitlines():
            if "\t" not in line:
                continue
            c_raw, w_raw = line.split("\t", 1)
            w = normalize_myanmar_nfc(w_raw)
            if not is_valid_myanmar_word(w):
                continue
            try:
                c = int(c_raw.strip())
            except ValueError:
                continue
            if c > 0:
                # Blend formal counts at 0.35x so spoken myWord counts lead
                corpus_counts[w] = corpus_counts.get(w, 0) + max(1, int(c * 0.35))

    max_count = max(corpus_counts.values()) if corpus_counts else 1
    max_log = math.log10(max_count + 1)

    ranked_corpus = sorted(corpus_counts.items(), key=lambda kv: kv[1], reverse=True)[:20000]
    merged_words: dict[str, int] = dict(curated_words)

    for w, c in ranked_corpus:
        scaled = int(1800 + (math.log10(c + 1) / max_log) * 7400)
        scaled = max(1800, min(9200, scaled))
        if w not in merged_words:
            merged_words[w] = scaled
        elif merged_words[w] < scaled:
            merged_words[w] = scaled

    # 2. Supplementary valid-word floor from ICU BurmeseWords.txt (Unicode-3.0)
    if icu_path.exists():
        added_icu = 0
        for line in icu_path.read_text(encoding="utf-8", errors="ignore").splitlines():
            w = normalize_myanmar_nfc(line)
            if not is_valid_myanmar_word(w, max_len=10):
                continue
            if w not in merged_words:
                merged_words[w] = 1200
                added_icu += 1
                if added_icu >= 15000:
                    break

    sorted_words = sorted(merged_words.items(), key=lambda kv: (-kv[1], kv[0]))
    words_out = ["# Format: myanmar_unicode_word<TAB>frequency_score (curated + MIT myWord/oppaWord + ICU Unicode-3.0)"]
    for w, freq in sorted_words:
        words_out.append(f"{w}\t{freq}")
    (DATA_DIR / "myanmar_words.tsv").write_text("\n".join(words_out) + "\n", encoding="utf-8")

    # 3. Merge corpus bigrams from bigram_sample.txt (MIT)
    bigram_counts: dict[tuple[str, str], int] = {}
    bigram_path = corpora_dir / "bigram_sample.txt"
    if bigram_path.exists():
        for line in bigram_path.read_text(encoding="utf-8", errors="ignore").splitlines():
            if "\t" not in line:
                continue
            pair_raw, c_raw = line.rsplit("\t", 1)
            try:
                c = int(c_raw.strip())
                pair = ast.literal_eval(pair_raw)
                if not isinstance(pair, tuple) or len(pair) != 2:
                    continue
                p = normalize_myanmar_nfc(str(pair[0]))
                n = normalize_myanmar_nfc(str(pair[1]))
            except (ValueError, SyntaxError):
                continue
            if c < 15 or not is_valid_myanmar_word(p, 12) or not is_valid_myanmar_word(n, 12):
                continue
            key = (p, n)
            bigram_counts[key] = bigram_counts.get(key, 0) + c

    max_bi = max(bigram_counts.values()) if bigram_counts else 1
    max_bi_log = math.log10(max_bi + 1)
    ranked_bigrams = sorted(bigram_counts.items(), key=lambda kv: kv[1], reverse=True)[:12000]

    merged_bigrams: dict[tuple[str, str], int] = dict(curated_bigrams)
    for key, c in ranked_bigrams:
        scaled = int(1200 + (math.log10(c + 1) / max_bi_log) * 3000)
        scaled = max(1200, min(4200, scaled))
        if key not in merged_bigrams:
            merged_bigrams[key] = scaled

    sorted_bigrams = sorted(merged_bigrams.items(), key=lambda kv: (-kv[1], kv[0]))
    bi_out = ["# Format: prev_word<TAB>next_word<TAB>boost_score (curated + MIT myWord bigrams)"]
    for (p, n), score in sorted_bigrams:
        bi_out.append(f"{p}\t{n}\t{score}")
    (DATA_DIR / "myanmar_bigrams.tsv").write_text("\n".join(bi_out) + "\n", encoding="utf-8")

    print(f"Wrote {len(sorted_words)} unique words and {len(sorted_bigrams)} unique bigrams.")


if __name__ == "__main__":
    main()
