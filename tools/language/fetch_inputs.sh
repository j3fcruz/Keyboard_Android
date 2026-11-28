#!/bin/sh
# Downloads the pinned inputs for build_language_assets.py into ./inputs (Debian/Ubuntu or WSL).
# Needs: curl, apt-get (download only), dpkg-deb, hunspell-tools (for unmunch).
set -eu
cd "$(dirname "$0")"
mkdir -p inputs work && cd work

# SCOWL 2020.12.07 American English, sizes 35 / 50 / 70 (Debian wamerican* packages)
apt-get download wamerican-small wamerican wamerican-large myspell-tl
for f in *.deb; do dpkg-deb -x "$f" x; done
cp x/usr/share/dict/american-english-small ../inputs/scowl_american_35.txt
cp x/usr/share/dict/american-english       ../inputs/scowl_american_50.txt
cp x/usr/share/dict/american-english-large ../inputs/scowl_american_70.txt
# tl-wordlist 0.4 (GPL-2.0-or-later); also kept in third_party/tl-wordlist
cp x/usr/share/hunspell/tl.dic x/usr/share/hunspell/tl.aff ../inputs/
unmunch ../inputs/tl.dic ../inputs/tl.aff 2>/dev/null | iconv -f latin1 -t utf-8 > ../inputs/tl_unmunched.txt

FW=https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018
curl -fsSL -o ../inputs/fw_en_50k.txt  $FW/en/en_50k.txt
curl -fsSL -o ../inputs/fw_tl_full.txt $FW/tl/tl_full.txt
curl -fsSL https://raw.githubusercontent.com/dwyl/english-words/master/words_alpha.txt | tr -d '\r' > ../inputs/dwyl_words_alpha.txt

UD=https://raw.githubusercontent.com/UniversalDependencies
for s in train dev test; do curl -fsSL -o ../inputs/en_ewt-ud-$s.conllu $UD/UD_English-EWT/master/en_ewt-ud-$s.conllu; done
curl -fsSL -o ../inputs/tl_trg-ud-test.conllu $UD/UD_Tagalog-TRG/master/tl_trg-ud-test.conllu

cd .. && sha256sum -c inputs.sha256 --quiet --ignore-missing && echo "inputs match the pins"
