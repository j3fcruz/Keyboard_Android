#!/usr/bin/env python3
"""
Builds the bundled, offline language assets of PatronHubDevs Keyboard:

  app/src/main/assets/dict/en.phlex     English lexicon   (SCOWL + FrequencyWords counts)
  app/src/main/assets/dict/fil.phlex    Filipino lexicon  (tl-wordlist + FrequencyWords counts)
  app/src/main/assets/dict/en.bigrams   English next-word table (UD English-EWT)
  app/src/main/assets/dict/fil.bigrams  Filipino next-word table (UD Tagalog-TRG)

Every input is pinned by SHA-256 (see INPUTS below and SOURCES.md). Run from this folder
with the inputs placed in ./inputs/ :  python3 build_language_assets.py
Pass --allow-new-inputs to rebuild from changed inputs on purpose.

.phlex format (gzip-compressed, big-endian), version 1:
  "PHLX" u8 version, u8 len + language code, u32 count,
  count x [u8 sharedPrefix, u8 suffixLen, suffix (ISO-8859-1), u8 score, u8 flags]   (front-coded, sorted by bytes)
  u32 displayCount, displayCount x [u32 index, u8 len, display form (ISO-8859-1)]
Keys are lower case. score: 0..255, higher = more frequent. flags: see FLAG_* below.

.bigrams format (gzip-compressed UTF-8 text): one line per context word
  context<TAB>next:count next:count ...      ("<s>" = start of sentence)
"""
import gzip, hashlib, math, os, re, struct, sys
from collections import Counter, defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
IN = os.path.join(HERE, 'inputs')
OUT = os.path.normpath(os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'assets', 'dict'))

INPUTS = {
    # SCOWL 2020.12.07 via Debian wamerican-small / wamerican / wamerican-large (sizes 35 / 50 / 70)
    'scowl_american_35.txt': None,
    'scowl_american_50.txt': None,
    'scowl_american_70.txt': None,
    # FrequencyWords 2018 (OpenSubtitles), CC BY-SA 4.0
    'fw_en_50k.txt': '5351ff405b1126ef555791dd4d9798a48e3e9a501a9fc481a9da957752cfb458',
    'fw_tl_full.txt': '83defa364a79c87e6f4e18f6589a4b4a5e1fe5722d5afe9792cd9ee3aec509f8',
    # dwyl/english-words words_alpha.txt (Unlicense), CR stripped: filter for corpus-only English words
    'dwyl_words_alpha.txt': '643c7f71d5caee9806be56f5ed83ba36e2246a06a04bcf4aaa0576790bb90d66',
    # tl-wordlist 0.4 (GPL-2.0-or-later) via Debian myspell-tl 0.4-0-22, Latin-1 .dic/.aff + unmunch output
    'tl.dic': None,
    'tl.aff': None,
    'tl_unmunched.txt': None,
    # Universal Dependencies, CC BY-SA 4.0
    'en_ewt-ud-train.conllu': 'fa6b2c9fc048273ee52f9609bcdc5880df366b6b72847e01a353259ea78c2a37',
    'en_ewt-ud-dev.conllu': 'ebd876f58675824910a380e1c28145739856a0d595fc44851d577d0e7047f356',
    'en_ewt-ud-test.conllu': '5b5df91ca23677345b941dc58d81617753e0d2d8bee12094e2a25cead3c18973',
    'tl_trg-ud-test.conllu': '4dbb0f8a7756b7553f2925835d6c650a33a1e195bda44c40d0ccd979d3736839',
}
# Hashes that are None above are filled from inputs.sha256 (written by --pin).

FLAG_COMMON, FLAG_STANDARD, FLAG_RARE, FLAG_CORPUS = 1, 2, 4, 8
FLAG_PROPER, FLAG_BLOCKED, FLAG_STEM = 16, 32, 64

BLOCK = set("""fuck fucking fucked fucker fuckers fuckin motherfucker motherfuckers motherfucking shit shitty
bullshit bitch bitches asshole assholes cunt cunts dick dicks cock cocks pussy pussies nigger niggers nigga
niggas faggot faggots fag fags whore whores slut sluts ass asses arse bastard bastards retard retarded rape
raped rapist wanker twat prick pricks puta putang putangina tangina gago gaga tarantado ulol pakyu puke
kantot kantutan pokpok bobo tanga inutil leche punyeta""".split())

# Inflections and compounds of the worst words are blocked too ("fucks", "bullshitting").
BLOCK_STEMS = ('fuck', 'shit', 'cunt', 'bitch', 'nigg', 'fagg', 'whore', 'slut', 'motherf', 'putang', 'tangina', 'pakyu')

def blocked(word):
    w = word.lower()
    return w in BLOCK or any(stem in w for stem in BLOCK_STEMS)

def sha(path):
    return hashlib.sha256(open(path, 'rb').read()).hexdigest()

def check_inputs():
    pins = dict(INPUTS)
    pinfile = os.path.join(HERE, 'inputs.sha256')
    if os.path.exists(pinfile):
        for line in open(pinfile):
            if line.strip():
                h, name = line.split()
                pins[name.split('/')[-1]] = h
    if '--pin' in sys.argv:
        with open(pinfile, 'w') as f:
            for name in sorted(INPUTS):
                f.write(f'{sha(os.path.join(IN, name))}  inputs/{name}\n')
        print('pinned', pinfile)
        return
    if '--allow-new-inputs' in sys.argv:
        return
    for name, want in pins.items():
        got = sha(os.path.join(IN, name))
        if got != want:
            sys.exit(f'{name}: sha256 {got} does not match pinned {want}')

def lines(name, enc='utf-8'):
    with open(os.path.join(IN, name), encoding=enc) as f:
        for line in f:
            yield line.rstrip('\r\n')

def latin1_ok(w):
    return all(ord(c) < 256 for c in w)

def counts(name):
    out = {}
    for line in lines(name):
        p = line.split()
        if len(p) == 2 and p[1].isdigit():
            w = p[0].lower()
            out[w] = out.get(w, 0) + int(p[1])
    return out

def freq_score(c, cmax):
    return max(1, min(255, round(255 * math.log(c + 1) / math.log(cmax + 1))))

def write_lexicon(lang, entries, path):
    """entries: dict key -> (score, flags, display or None)"""
    keys = sorted(entries, key=lambda k: k.encode('latin-1'))
    out = bytearray(b'PHLX')
    out += bytes([1, len(lang)]) + lang.encode('ascii') + struct.pack('>I', len(keys))
    prev = b''
    displays = []
    for i, k in enumerate(keys):
        b = k.encode('latin-1')
        shared = 0
        while shared < min(len(prev), len(b), 255) and prev[shared] == b[shared]:
            shared += 1
        suffix = b[shared:]
        assert len(suffix) < 256
        score, flags, display = entries[k]
        out += bytes([shared, len(suffix)]) + suffix + bytes([score, flags])
        if display is not None:
            displays.append((i, display.encode('latin-1')))
        prev = b
    out += struct.pack('>I', len(displays))
    for i, d in displays:
        out += struct.pack('>I', i) + bytes([len(d)]) + d
    with gzip.GzipFile(path, 'wb', compresslevel=9, mtime=0) as f:
        f.write(out)
    return len(keys), len(displays)

def display_for(forms):
    """forms: set of spellings with the same lower-case key -> (flags, display)."""
    lower = [f for f in forms if f == f.lower()]
    if lower:
        return 0, None
    best = sorted(forms)[0]
    if best == best[0].upper() + best[1:].lower():
        return FLAG_PROPER, None
    return FLAG_PROPER, best

# ------------------------------------------------------------------ English

def build_english():
    tiers = {}
    forms = defaultdict(set)
    for name, tier in (('scowl_american_70.txt', FLAG_RARE), ('scowl_american_50.txt', FLAG_STANDARD),
                       ('scowl_american_35.txt', FLAG_COMMON)):
        for w in lines(name):
            if not w or w.endswith("'s") or not latin1_ok(w) or len(w) > 32:
                continue
            k = w.lower()
            tiers[k] = tier  # later (smaller) lists overwrite: most common tier wins
            forms[k].add(w)
    fw = counts('fw_en_50k.txt')
    cmax = max(fw.values())
    alpha = set(lines('dwyl_words_alpha.txt'))
    entries = {}
    default = {FLAG_COMMON: 70, FLAG_STANDARD: 45, FLAG_RARE: 15}
    for k, tier in tiers.items():
        pflag, display = display_for(forms[k])
        c = fw.get(k)
        if c is None and "'" in k:
            # The subtitle corpus splits contractions ("don't" -> "don" + "t"); use the first part.
            c = fw.get(k.split("'")[0])
        score = max(default[tier], freq_score(c, cmax)) if c else default[tier]
        flags = tier | pflag | (FLAG_BLOCKED if blocked(k) else 0)
        entries[k] = (score, flags, display)
    # Corpus-only words: frequent in subtitles, real words or slang, not split contractions.
    ranked = [w for w, _ in sorted(fw.items(), key=lambda x: -x[1])]
    for rank, w in enumerate(ranked[:20000]):
        if w in entries or not re.fullmatch(r"[a-z]+", w) or len(w) < 2:
            continue
        if any((w[:i] + "'" + w[i:]) in tiers for i in range(1, len(w))):
            continue  # "dont" -> "don't": leave it to auto-correction
        if (w + "'t") in tiers:
            continue  # "didn" fragment of "didn't"
        if not (w in alpha or rank < 3000):
            continue
        flags = FLAG_CORPUS | (FLAG_BLOCKED if blocked(w) else 0)
        entries[w] = (freq_score(fw[w], cmax), flags, None)
    return entries

# ------------------------------------------------------------------ Filipino

def build_filipino(english_keys, english_common=None):
    stems = [l.split('/')[0] for l in list(lines('tl.dic', 'latin-1'))[1:] if l.strip()]
    forms = defaultdict(set)
    stem_keys = set()
    for w in stems:
        if latin1_ok(w):
            forms[w.lower()].add(w)
            stem_keys.add(w.lower())
    fw = counts('fw_tl_full.txt')
    cmax = max(fw.values())
    # Affixed forms produced by the dictionary's own rules are kept only when attested in the corpus.
    for w in lines('tl_unmunched.txt'):
        k = w.lower()
        if k and k not in forms and k in fw and latin1_ok(w):
            forms[k].add(w)
    entries = {}
    for k, fs in forms.items():
        pflag, display = display_for(fs)
        c = fw.get(k)
        score = max(40, freq_score(c, cmax)) if c else 40
        flags = FLAG_STANDARD | pflag | (FLAG_STEM if k in stem_keys else 0) | (FLAG_BLOCKED if blocked(k) else 0)
        entries[k] = (score, flags, display)
    # Subtitle-only Filipino tokens are not added: at the frequency where they would matter they
    # are mostly character names. The corpus is used for frequencies only.
    add_extras(entries, english_keys, english_common)
    return entries

EXTRAS = os.path.join(HERE, 'extras')

def one_slip_neighbours(words):
    """Every string one deletion, insertion-free substitution, or adjacent swap away from a word
    (and the deletion-neighbours, to cover insertions) -- the typos a user is likely to make."""
    out = set()
    letters = 'abcdefghijklmnopqrstuvwxyz'
    for w in words:
        n = len(w)
        for i in range(n):
            out.add(w[:i] + w[i + 1:])                       # dropped letter
            for c in letters:
                out.add(w[:i] + c + w[i + 1:])               # wrong letter
                out.add(w[:i] + c + w[i:])                   # extra letter
            if i + 1 < n:
                out.add(w[:i] + w[i + 1] + w[i] + w[i + 2:])  # swapped pair
        for c in letters:
            out.add(w + c)
    return out

def extra_lines(name):
    with open(os.path.join(EXTRAS, name), encoding='utf-8') as f:
        return [l.rstrip('\n') for l in f if l.strip()]

def add_extras(entries, english_keys, english_keys_common=None):
    """Merge the supplementary Filipino word lists (tools/language/extras) into the lexicon.

    Nothing already present is changed, English words are skipped, blocked words are skipped.
    Dictionary headwords are RARE: they count as correctly spelled and appear as completions
    (4+ letters typed) but are never auto-correction targets, so a typo in English cannot be
    rewritten into an obscure Filipino word. Headwords seen 50+ times in the subtitle corpus
    are STANDARD. Places and names are PROPER and RARE for the same reason.
    """
    def add(word, flags, score, curated=False):
        k = word.lower()
        if k in entries or k in english_keys or blocked(k) or not latin1_ok(k) or len(k) > 32:
            return False
        if (flags & FLAG_RARE) and not (flags & FLAG_PROPER) and k in near_english and not (curated and len(k) >= 5):
            return False  # a valid-looking rare word here would excuse a typo of a common English word
        pflag, display = display_for({word})
        entries[k] = (score, flags | pflag, display)
        return True
    near_english = one_slip_neighbours(english_keys_common) if english_keys_common else set()
    for w in extra_lines('ph-places.txt') + extra_lines('ph-names-culture.txt'):
        add(w, FLAG_RARE, 30)
    # Hand-written category terms and barangay name tokens (single words; hyphenated terms are kept whole
    # and also split into their parts, so "sana-all" teaches both "sana-all" and "sana"/"all" only if new).
    for line in extra_lines('ph-categories.txt'):
        if line.startswith('#'):
            continue
        for tok in line.split():
            tok = tok.strip("'\u2019")
            if re.fullmatch(r"[A-Za-z\u00d1\u00f1][A-Za-z\u00d1\u00f1'\u2019-]*[A-Za-z\u00d1\u00f1]", tok):
                add(tok, FLAG_RARE, 35, curated=True)
                for part in tok.split('-'):
                    if len(part) >= 3:
                        add(part, FLAG_RARE, 30, curated=True)
    for w in extra_lines('ph-barangay-tokens.txt'):
        add(w, FLAG_RARE, 25)
    for line in extra_lines('pinoydictionary-headwords.tsv'):
        w, _, c = line.partition('\t')
        c = int(c or 0)
        if c >= 50 and len(w) >= 5:
            add(w, FLAG_STANDARD, max(40, min(60, 30 + c // 100)))
        else:
            add(w, FLAG_RARE, 20)

# ------------------------------------------------------------------ Bigrams

TOKEN = re.compile(r"[A-Za-zÀ-ÿ]+(?:['-][A-Za-zÀ-ÿ]+)*")

NOT_WORDS = {'com', 'www', 'http', 'https', 'org', 'net', 'html'}

def sentences(names):
    for name in names:
        for line in lines(name):
            if line.startswith('# text = '):
                yield line[len('# text = '):]

def build_bigrams(names, lexicon, keep_per_context=8, min_count=2):
    pairs = Counter()
    for s in sentences(names):
        prev = '<s>'
        for raw in re.split(r'([.!?]+)', s):
            if re.fullmatch(r'[.!?]+', raw or ''):
                prev = '<s>'
                continue
            for tok in TOKEN.findall(raw):
                w = tok.lower()
                if w in lexicon and not (lexicon[w][1] & FLAG_BLOCKED) and w not in NOT_WORDS:
                    pairs[(prev, w)] += 1
                    prev = w
                else:
                    prev = '<unk>'
    table = defaultdict(list)
    for (a, b), c in pairs.items():
        if a != '<unk>' and c >= min_count:
            table[a].append((c, b))
    out = []
    for a in sorted(table):
        nexts = sorted(table[a], key=lambda x: (-x[0], x[1]))[:keep_per_context]
        out.append(a + '\t' + ' '.join(f'{b}:{c}' for c, b in nexts))
    return out

def write_bigrams(rows, path):
    with gzip.GzipFile(path, 'wb', compresslevel=9, mtime=0) as f:
        f.write(('\n'.join(rows) + '\n').encode('utf-8'))
    return len(rows)

def read_lexicon(path):
    """Inverse of write_lexicon: key -> (score, flags, display or None)."""
    d = gzip.decompress(open(path, 'rb').read())
    assert d[:4] == b'PHLX'
    i = 6 + d[5]
    n = struct.unpack('>I', d[i:i + 4])[0]; i += 4
    keys, rows, prev = [], [], b''
    for _ in range(n):
        sh, sl = d[i], d[i + 1]; i += 2
        k = prev[:sh] + d[i:i + sl]; i += sl
        rows.append((d[i], d[i + 1])); i += 2
        keys.append(k); prev = k
    shown = {}
    m = struct.unpack('>I', d[i:i + 4])[0]; i += 4
    for _ in range(m):
        idx = struct.unpack('>I', d[i:i + 4])[0]; ln = d[i + 4]
        shown[idx] = d[i + 5:i + 5 + ln].decode('latin-1'); i += 5 + ln
    return {k.decode('latin-1'): (rows[j][0], rows[j][1], shown.get(j)) for j, k in enumerate(keys)}

def extras_only():
    """Rebuild fil.phlex from the shipped one plus extras/, without the large pinned inputs.
    Use on the committed asset before the extras were merged; re-running is a no-op on keys
    already present, so it is idempotent."""
    path = os.path.join(OUT, 'fil.phlex')
    fil = read_lexicon(path)
    en = read_lexicon(os.path.join(OUT, 'en.phlex'))
    before = len(fil)
    common = {k for k, (sc, fl, _) in en.items() if fl & (FLAG_COMMON | FLAG_STANDARD) and not fl & FLAG_PROPER and len(k) >= 3}
    add_extras(fil, set(en), common)
    print('fil.phlex', before, '->', len(fil), write_lexicon('fil', fil, path))

def main():
    if '--extras-only' in sys.argv:
        return extras_only()
    check_inputs()
    if '--pin' in sys.argv:
        return
    os.makedirs(OUT, exist_ok=True)
    en = build_english()
    common = {k for k, (sc, fl, _) in en.items() if fl & (FLAG_COMMON | FLAG_STANDARD) and not fl & FLAG_PROPER and len(k) >= 3}
    fil = build_filipino(set(en), common)
    print('en.phlex', write_lexicon('en', en, os.path.join(OUT, 'en.phlex')))
    print('fil.phlex', write_lexicon('fil', fil, os.path.join(OUT, 'fil.phlex')))
    print('en.bigrams', write_bigrams(build_bigrams(
        ['en_ewt-ud-train.conllu', 'en_ewt-ud-dev.conllu', 'en_ewt-ud-test.conllu'], en), os.path.join(OUT, 'en.bigrams')))
    print('fil.bigrams', write_bigrams(build_bigrams(['tl_trg-ud-test.conllu'], fil, min_count=1),
                                       os.path.join(OUT, 'fil.bigrams')))
    for f in sorted(os.listdir(OUT)):
        p = os.path.join(OUT, f)
        print(f'{sha(p)}  {f}  {os.path.getsize(p)} bytes')

if __name__ == '__main__':
    main()
