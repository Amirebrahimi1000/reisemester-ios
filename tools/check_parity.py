#!/usr/bin/env python3
"""Check that the iPhone and Android apps show the same text.

Collects every t("norsk", "english") call in the Swift and Kotlin sources and
reports texts that exist on only one platform, or where the same Norwegian
text has different English. String interpolation is normalised to {} so
Swift "\\(name)" and Kotlin "$name" / "${name}" compare equal.

Exit code 0 = in sync, 1 = differences found. Run from anywhere:
    python3 tools/check_parity.py
"""
from __future__ import annotations

import re
import sys
from collections import defaultdict
from pathlib import Path

CALL = re.compile(r"(?<![\w.])t\(|\bLang\.tr\(")
ROOT = Path(__file__).resolve().parent.parent
SWIFT_DIR = ROOT / "Reisemester"
KOTLIN_DIR = ROOT / "android" / "app" / "src" / "main" / "java"

# Texts that are intentionally platform-specific (e.g. naming the platform's own
# system feature). Add the Norwegian text here with a comment explaining why.
ALLOWED_ONLY_IOS: set[str] = {
    "Gi meg en utfordring", "Ny utfordring",      # iOS puts a shuffle icon beside the text; Android writes 🔀 in it
    "Kameraet er avslått",                         # iOS camera permission screen
    "Slå på kamera i Innstillinger, eller bruk «Velg fra bilder» i stedet.",
    "Periode",                                     # iOS Picker label (read by VoiceOver only)
    "Riktig svar: **{} {}**\n",                   # same visible text, built as Markdown on iOS
    # iOS-only system situations (VisionKit scanner, iOS voice settings path)
    "Fant ikke stemmen for valgt språk, så standardstemmen brukes. Du kan laste ned stemmer under Innstillinger › Tilgjengelighet › Opplest innhold.",
    "Skann koden",
    "Skanning er ikke tilgjengelig. Sjekk at Reisemester har tilgang til kameraet i Innstillinger.",
}
ALLOWED_ONLY_ANDROID: set[str] = {
    "🔀 Gi meg en utfordring", "🔀 Ny utfordring",
    "Fant ingen kamera-app. Bruk «Velg fra bilder» i stedet.",  # Android uses an external camera app
    "Mindre", "Tilbake",                           # TalkBack labels for icons iOS draws itself
    "Riktig svar: ",                               # same visible text, built with AnnotatedString on Android
    # Android-only system situations (Google code scanner, Android TTS engines)
    "Fant ingen talestemme på telefonen.",
    "Stemmen for valgt språk mangler – bruker standardstemmen.",
    "Skanneren kunne ikke startes. Prøv igjen senere.",
    "Lager oppsummeringen …",                      # Android builds the summary off the main thread
}


def read_string(src: str, i: int, lang: str) -> tuple[str, int]:
    """Read a double-quoted literal starting at src[i] == '"'. Returns (normalised text, index after)."""
    assert src[i] == '"'
    i += 1
    out: list[str] = []
    while i < len(src):
        c = src[i]
        if c == '"':
            return "".join(out), i + 1
        if c == "\\":
            nxt = src[i + 1]
            if lang == "swift" and nxt == "(":
                i = skip_balanced(src, i + 2, "(", ")", lang)
                out.append("{}")
                continue
            if lang == "kotlin" and nxt == "$":
                out.append("$")
                i += 2
                continue
            out.append({"n": "\n", "t": "\t", '"': '"', "\\": "\\", "'": "'"}.get(nxt, nxt))
            i += 2
            continue
        if lang == "kotlin" and c == "$":
            if src[i + 1] == "{":
                inner_start = i + 2
                i = skip_balanced(src, i + 2, "{", "}", lang)
                inner = src[inner_start:i - 1]
                out.append("$" if inner == "'$'" else "{}")
                continue
            if src[i + 1].isalpha() or src[i + 1] == "_":
                i += 1
                while i < len(src) and (src[i].isalnum() or src[i] == "_"):
                    i += 1
                out.append("{}")
                continue
        out.append(c)
        i += 1
    raise ValueError("unterminated string")


def skip_balanced(src: str, i: int, open_c: str, close_c: str, lang: str) -> int:
    """Skip to just after the bracket matching an already-consumed opener, skipping nested strings."""
    depth = 1
    while i < len(src):
        c = src[i]
        if c == '"':
            _, i = read_string(src, i, lang)
            continue
        if c == open_c:
            depth += 1
        elif c == close_c:
            depth -= 1
            if depth == 0:
                return i + 1
        i += 1
    raise ValueError("unbalanced brackets")


def skip_space(src: str, i: int) -> int:
    while i < len(src) and src[i] in " \t\r\n":
        i += 1
    return i


def extract(path: Path, lang: str) -> list[tuple[str, str, int]]:
    """All (no, en, line) pairs from t("…", "…") calls with two plain literals."""
    src = path.read_text(encoding="utf-8")
    pairs = []
    # t("…", "…") everywhere, plus Lang.tr("…", "…") which Swift uses outside Views.
    for m in CALL.finditer(src):
        start, i = m.start(), m.end()
        j = skip_space(src, i)
        if j >= len(src) or src[j] != '"':
            continue
        try:
            no, j = read_string(src, j, lang)
            j = skip_space(src, j)
            if src[j] != ",":
                continue
            j = skip_space(src, j + 1)
            if src[j] != '"':
                continue
            en, j = read_string(src, j, lang)
            j = skip_space(src, j)
            if src[j] not in "),":
                continue
        except (ValueError, IndexError):
            continue
        pairs.append((no, en, src.count("\n", 0, start) + 1))
    return pairs


def collect(base: Path, pattern: str, lang: str) -> dict[str, dict[str, list[str]]]:
    """no -> en -> [file:line, …]"""
    out: dict[str, dict[str, list[str]]] = defaultdict(lambda: defaultdict(list))
    for f in sorted(base.rglob(pattern)):
        for no, en, line in extract(f, lang):
            out[no][en].append(f"{f.relative_to(ROOT)}:{line}")
    return out


def main() -> int:
    ios = collect(SWIFT_DIR, "*.swift", "swift")
    android = collect(KOTLIN_DIR, "*.kt", "kotlin")
    problems = 0

    only_ios = sorted(set(ios) - set(android) - ALLOWED_ONLY_IOS)
    only_android = sorted(set(android) - set(ios) - ALLOWED_ONLY_ANDROID)
    if only_ios:
        print(f"\n✗ {len(only_ios)} tekst(er) finnes bare i iPhone-appen:")
        for no in only_ios:
            print(f"  «{no}»  ({next(iter(ios[no].values()))[0]})")
    if only_android:
        print(f"\n✗ {len(only_android)} tekst(er) finnes bare i Android-appen:")
        for no in only_android:
            print(f"  «{no}»  ({next(iter(android[no].values()))[0]})")
    problems += len(only_ios) + len(only_android)

    mismatched = []
    for no in sorted(set(ios) & set(android)):
        if set(ios[no]) != set(android[no]):
            mismatched.append(no)
    if mismatched:
        print(f"\n✗ {len(mismatched)} tekst(er) har ulik engelsk oversettelse:")
        for no in mismatched:
            print(f"  «{no}»")
            print(f"     iPhone:  {sorted(ios[no])}")
            print(f"     Android: {sorted(android[no])}")
    problems += len(mismatched)

    total = len(set(ios) | set(android))
    if problems:
        print(f"\n{problems} avvik av {total} tekster.")
        return 1
    print(f"✓ iPhone og Android har like tekster ({total} tekster sjekket).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
