# Language data sources

Every input is pinned by SHA-256 in `inputs.sha256`; `fetch_inputs.sh` downloads them and
`build_language_assets.py` rebuilds the four assets byte-for-byte. Licence summaries are for
orientation only and are not legal advice.

| Asset | Input | Version / origin | Licence | Commercial use | Obligations |
| --- | --- | --- | --- | --- | --- |
| `en.phlex` | SCOWL American English, sizes 35 / 50 / 70 | 2020.12.07, Debian `wamerican-small`, `wamerican`, `wamerican-large` | SCOWL licence (MIT-like; collective work © Kevin Atkinson, plus public-domain and BSD-compatible sources) | Yes | Keep copyright and permission notice in documentation |
| `en.phlex`, `fil.phlex` (ranking) | FrequencyWords `en_50k`, `tl_full` | 2018 content, Hermit Dave, OpenSubtitles-derived | CC BY-SA 4.0 | Yes | Attribution; derived assets under CC BY-SA 4.0 |
| `en.phlex` (filter) | dwyl/english-words `words_alpha.txt` | master, CR stripped | Unlicense (public domain) | Yes | None |
| `fil.phlex` | tl-wordlist `tl.dic`, `tl.aff` (+ `unmunch` expansion) | 0.4, Debian `myspell-tl` 0.4-0-22 | **GPL-2.0-or-later** | Yes | Distribute the derived asset under the GPL with its source (kept in `third_party/tl-wordlist/`) |
| `en.bigrams` | UD English-EWT train/dev/test | master branch | CC BY-SA 4.0 | Yes | Attribution; share-alike |
| `fil.bigrams` | UD Tagalog-TRG test | master branch | CC BY-SA 4.0 | Yes | Attribution; share-alike |

Evaluated and **not used**: UD Tagalog-Ugnayan (CC BY-NC-SA: no commercial use); UD
Tagalog-NewsCrawl (no data published yet); Tatoeba and Wikipedia dumps (hosts not reachable from
the build environment); TagaSenti, nan.ai corpus, AustinZuniga/Filipino-wordlist (provenance of
the text unclear or data hosted elsewhere); subtitle-only Filipino tokens (mostly character names).

## Coverage
- English: 131,310 forms (40,378 common, 33,319 standard, 57,220 rare/validation-only,
  393 frequent informal words such as "gonna"), possessives handled by rule.
- Filipino: 47,670 forms: 16,719 from tl-wordlist (16,316 roots plus affixed forms attested in the corpus) and
  30,951 supplementary words from `extras/`. Other affixed forms are accepted at run time by the affix analyser but never suggested.
- Next-word: 4,024 English contexts; only 140 Filipino contexts (the only usable corpus has 256
  sentences), so Filipino prediction relies mainly on word pairs learned on the device.

## Blocked words
Profanity and slurs (English and Filipino, including inflections) remain valid spellings but are
never suggested, predicted or used as correction targets.

## Supplementary Filipino words (`extras/`)

Merged into `fil.phlex` by `add_extras()` (`python3 build_language_assets.py --extras-only` on the committed asset,
or as part of a full build). Files are committed, not fetched, so the build is reproducible; sha256 in `extras.sha256`.

| File | Content | Origin | Licence |
|---|---|---|---|
| `pinoydictionary-headwords.tsv` | 31,016 single-word headwords + subtitle frequency | tagalog.pinoydictionary.com via andrianllmm/tgl-dictionary-parser (frequency from FrequencyWords) | parser Apache-2.0; **site content licence not verified** |
| `ph-places.txt` | 1,075 province / municipality / region name tokens | PSGC data, pcofilada/psgc | MIT |
| `ph-names-culture.txt` | 618 surnames, given names, brands, food, slang | written for this project | project licence |
| `ph-categories.txt` | Hand-written terms by category (texting/Taglish, government, food, transport, money, family, school/work, faith, regions) | written for this project | project licence |
| `ph-barangay-tokens.txt` | 1,641 name words used by 3+ barangays | PSGC data, pcofilada/psgc | MIT |

Hand-written category terms of 5+ letters skip the near-English filter (chosen deliberately); shorter ones do not.
Rules: nothing already in the lexicon is changed; English words and profanity are skipped; headwords one slip
(deletion, substitution, insertion, swap) away from a common English word are dropped (about 2,900 words), because
a valid-looking rare word would excuse a typo of that English word. Flags: headwords with 50+ corpus hits and 5+
letters are STANDARD, the rest RARE (valid and completable at 4+ letters, never auto-correction targets, never
affix roots); places and names are RARE and PROPER.

**Open item:** confirm the Pinoy Dictionary site's terms allow redistributing its headword list before a public release.

