# tl-wordlist (Tagalog) — corresponding source for `dict/fil.phlex`

- Upstream: tl-wordlist 0.4 by Kevin P. Scannell (An Crúbadán), Ramil Sagum and Jan Alonzo,
  https://github.com/jmalonzo/tl-wordlist
- Obtained from: Debian/Ubuntu package `myspell-tl` 0.4-0-22 (`/usr/share/hunspell/tl.dic`, `tl.aff`)
- Licence: **GNU General Public License, version 2 or (at your option) any later version** — `GPL-2.txt`, `COPYRIGHT.debian`
- Files here are unmodified (ISO-8859-1). `Crawler.txt` explains how the list was built.

The app's Filipino lexicon `app/src/main/assets/dict/fil.phlex` is derived from these files by
`tools/language/build_language_assets.py` (plus FrequencyWords counts for ranking) and is
distributed under the same GPL terms. It is a separate data file: the keyboard's own code is
not derived from it.
