#!/usr/bin/env python3
"""PatronHubDevs Release Integrity tool: build a release manifest for a signed APK, and verify an
APK against a manifest. Standard library only.

  apk_integrity.py manifest --apk app-release.apk --out release/ [--channel stable]
  apk_integrity.py verify   --apk some.apk --manifest keyboard-1.4.1-7.manifest.json [--expected-cert HEX]

Trust model: the manifest must reach you by a different route than the APK (official release page,
tag in the repository, authenticated channel). A hash printed by an APK, or a manifest bundled
with it, proves nothing about that APK.

Signing certificate: read from the APK Signature Scheme v3/v2 block (APKs with only a v1/JAR
signature are rejected; minSdk 26 builds always carry v2+). If Android's `apksigner` is found
(ANDROID_HOME/build-tools, or PATH) it is also run, which cryptographically validates the
signature and cross-checks the certificate. Without it the signature is NOT cryptographically
validated here; the SHA-256 match against the trusted manifest still proves the bytes are the
released file.

Exit codes (verify): 0 VERIFIED, 2 HASH MISMATCH, 3 SIGNATURE MISMATCH, 4 MANIFEST MISSING, 5 INVALID APK.
"""
import argparse, datetime, glob, hashlib, json, os, re, shutil, struct, subprocess, sys

SCHEMA = 1
PUBLISHER = 'PatronHubDevs IT Services'
V2_ID, V3_ID = 0x7109871A, 0xF05368C0
SIG_MAGIC = b'APK Sig Block 42'

VERIFIED = 'VERIFIED — HASH AND SIGNATURE MATCH'
HASH_MISMATCH = 'HASH MISMATCH'
SIG_MISMATCH = 'SIGNATURE MISMATCH'
MANIFEST_MISSING = 'MANIFEST MISSING'
INVALID_APK = 'INVALID APK'
EXIT = {VERIFIED: 0, HASH_MISMATCH: 2, SIG_MISMATCH: 3, MANIFEST_MISSING: 4, INVALID_APK: 5}


class ApkError(Exception):
    pass


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


# ------------------------------------------------------------------ APK signing block

def _u32(b, o):
    return struct.unpack_from('<I', b, o)[0]


def _u64(b, o):
    return struct.unpack_from('<Q', b, o)[0]


def _seq(b):
    """Split a buffer of uint32-length-prefixed items."""
    out, o = [], 0
    while o < len(b):
        if o + 4 > len(b):
            raise ApkError('truncated length-prefixed sequence')
        n = _u32(b, o); o += 4
        if n > len(b) - o:
            raise ApkError('length-prefixed item exceeds its container')
        out.append(b[o:o + n]); o += n
    return out


def _first_lp(b, o):
    """(item, offset after item) for the length-prefixed item at offset o."""
    if o + 4 > len(b):
        raise ApkError('truncated signer data')
    n = _u32(b, o)
    if n > len(b) - o - 4:
        raise ApkError('signer field exceeds its container')
    return b[o + 4:o + 4 + n], o + 4 + n


def _find_eocd(data):
    start = max(0, len(data) - (65535 + 22))
    i = data.rfind(b'PK\x05\x06', start)
    if i < 0 or i + 22 > len(data):
        raise ApkError('not a ZIP/APK (no end-of-central-directory record)')
    return i


def signing_certs_sha256(path):
    """SHA-256 (hex) of the first certificate of every signer, from the v3 block (else v2)."""
    with open(path, 'rb') as f:
        data = f.read()
    if data[:2] != b'PK':
        raise ApkError('not a ZIP/APK')
    eocd = _find_eocd(data)
    cd_off = _u32(data, eocd + 16)
    if cd_off < 32 or cd_off > len(data):
        raise ApkError('bad central directory offset')
    if data[cd_off - 16:cd_off] != SIG_MAGIC:
        raise ApkError('no APK Signature Scheme v2/v3 block (unsigned, or v1-only signature)')
    size = _u64(data, cd_off - 24)
    block_start = cd_off - size - 8
    if size < 24 or block_start < 0 or _u64(data, block_start) != size:
        raise ApkError('corrupt APK signing block')
    pairs, o, end = {}, block_start + 8, cd_off - 24
    while o < end:
        plen = _u64(data, o)
        if plen < 4 or o + 8 + plen > end:
            raise ApkError('corrupt APK signing block pair')
        pairs[_u32(data, o + 8)] = data[o + 12:o + 8 + plen]
        o += 8 + plen
    block = pairs.get(V3_ID) or pairs.get(V2_ID)
    if block is None:
        raise ApkError('signing block has no v2/v3 signature')
    certs = []
    if len(block) < 4 or _u32(block, 0) != len(block) - 4:
        raise ApkError('corrupt signer sequence')
    for signer in _seq(block[4:]):
        # signer = lp(signed data) ...; signed data = lp(digests) lp(certificates) ... (v3 appends raw
        # min/max SDK ints after these, so only the leading length-prefixed fields are read).
        signed_data = _first_lp(signer, 0)[0]
        _, o = _first_lp(signed_data, 0)       # digests
        cert_seq, _ = _first_lp(signed_data, o)
        cert_list = _seq(cert_seq)
        if not cert_list:
            raise ApkError('signer has no certificate')
        certs.append(hashlib.sha256(cert_list[0]).hexdigest())
    if not certs:
        raise ApkError('no signers')
    return certs


def find_apksigner():
    exe = 'apksigner.bat' if os.name == 'nt' else 'apksigner'
    found = shutil.which(exe) or shutil.which('apksigner')
    if found:
        return found
    for root in (os.environ.get('ANDROID_HOME'), os.environ.get('ANDROID_SDK_ROOT')):
        if root:
            hits = sorted(glob.glob(os.path.join(root, 'build-tools', '*', exe)))
            if hits:
                return hits[-1]
    return None


def apksigner_check(path):
    """(ok, certs_or_message). Cryptographically validates the signature with apksigner."""
    tool = find_apksigner()
    if not tool:
        return None, 'apksigner not found'
    try:
        r = subprocess.run([tool, 'verify', '--print-certs', path], capture_output=True, text=True, timeout=120)
    except (OSError, subprocess.TimeoutExpired) as e:
        return None, f'apksigner could not run: {e}'
    if r.returncode != 0:
        return False, (r.stderr or r.stdout).strip()
    certs = re.findall(r'certificate SHA-256 digest:\s*([0-9a-fA-F]{64})', r.stdout)
    return True, [c.lower() for c in certs]


# ------------------------------------------------------------------ manifest

def _project_defaults(project):
    props = {}
    p = os.path.join(project, 'version.properties')
    if os.path.exists(p):
        for line in open(p, encoding='utf-8'):
            if '=' in line and not line.lstrip().startswith('#'):
                k, v = line.split('=', 1)
                props[k.strip()] = v.strip()
    app_id = None
    g = os.path.join(project, 'app', 'build.gradle.kts')
    if os.path.exists(g):
        m = re.search(r'applicationId\s*=\s*"([^"]+)"', open(g, encoding='utf-8').read())
        app_id = m.group(1) if m else None
    return props.get('versionName'), props.get('versionCode'), app_id


def build_manifest(apk, args):
    name, code, app_id = _project_defaults(args.project)
    version_name = args.version_name or name
    version_code = args.version_code or code
    package = args.package or app_id
    if not (version_name and version_code and package):
        raise SystemExit('Cannot determine package / version: pass --package, --version-name, --version-code '
                         'or run from the project root.')
    base = os.path.basename(apk)
    if 'unsigned' in base.lower():
        raise SystemExit(f'{base} is an unsigned APK. The published checksum must come from the final signed APK.')
    try:
        certs = signing_certs_sha256(apk)
    except ApkError as e:
        raise SystemExit(f'{base}: {e}')
    if len(certs) != 1:
        raise SystemExit(f'{base}: expected one signing certificate, found {len(certs)}')
    ok, info = apksigner_check(apk)
    if ok is False:
        raise SystemExit(f'apksigner rejected {base}: {info}')
    if ok and info and info[0] != certs[0]:
        raise SystemExit('Certificate read by this tool differs from apksigner; refusing to write a manifest.')
    return {
        'schemaVersion': SCHEMA,
        'publisher': PUBLISHER,
        'applicationName': args.app_name,
        'packageId': package,
        'versionName': version_name,
        'versionCode': int(version_code),
        'apkFileName': base,
        'apkSizeBytes': os.path.getsize(apk),
        'apkSha256': sha256_file(apk),
        'signingCertSha256': certs[0],
        'buildTimestampUtc': datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'),
        'releaseChannel': args.channel,
    }, ok


def cmd_manifest(args):
    m, validated = build_manifest(args.apk, args)
    os.makedirs(args.out, exist_ok=True)
    stem = f"keyboard-{m['versionName']}-{m['versionCode']}" if m['applicationName'] == 'KeyBoard' else \
        re.sub(r'[^A-Za-z0-9._-]+', '-', m['applicationName']).lower() + f"-{m['versionName']}-{m['versionCode']}"
    mpath = os.path.join(args.out, stem + '.manifest.json')
    with open(mpath, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(m, f, indent=2); f.write('\n')
    rpath = os.path.join(args.out, stem + '.release-report.txt')
    with open(rpath, 'w', encoding='utf-8', newline='\n') as f:
        f.write(f"""PatronHubDevs Release Integrity Report
Publisher        : {m['publisher']}
Application      : {m['applicationName']} ({m['packageId']})
Version          : {m['versionName']} (build {m['versionCode']})   channel: {m['releaseChannel']}
Built (UTC)      : {m['buildTimestampUtc']}
APK              : {m['apkFileName']} ({m['apkSizeBytes']} bytes)
APK SHA-256      : {m['apkSha256']}
Signing cert     : {m['signingCertSha256']}
Signature check  : {'validated by apksigner' if validated else 'NOT cryptographically validated (apksigner not found); certificate read from the v2/v3 block'}
Manifest SHA-256 : {sha256_file(mpath)}

Publish the manifest on an official PatronHubDevs page, separately from the APK. Verify with:
  python apk_integrity.py verify --apk {m['apkFileName']} --manifest {os.path.basename(mpath)}
""")
    print(f'Wrote {mpath}\nWrote {rpath}\nAPK SHA-256 {m["apkSha256"]}\nSigning cert SHA-256 {m["signingCertSha256"]}')
    return 0


# ------------------------------------------------------------------ verify

HEX64 = re.compile(r'^[0-9a-f]{64}$')


def load_manifest(path):
    try:
        with open(path, encoding='utf-8') as f:
            m = json.load(f)
    except FileNotFoundError:
        return None, MANIFEST_MISSING
    except (OSError, ValueError):
        return None, 'manifest unreadable'
    need = ('apkSha256', 'signingCertSha256', 'packageId', 'versionName', 'versionCode', 'apkFileName')
    if not isinstance(m, dict) or any(k not in m for k in need) or \
            not HEX64.match(str(m['apkSha256']).lower()) or not HEX64.match(str(m['signingCertSha256']).lower()):
        return None, 'manifest unreadable'
    return m, None


def verify(apk, manifest_path, expected_cert=None):
    """Returns (status, detail lines)."""
    lines = []
    m, err = load_manifest(manifest_path)
    if m is None:
        return (MANIFEST_MISSING if err == MANIFEST_MISSING else INVALID_APK), \
            [f'Manifest: {err}'] if err != MANIFEST_MISSING else [f'No manifest at {manifest_path}']
    if not os.path.isfile(apk):
        return INVALID_APK, [f'APK not found: {apk}']
    try:
        certs = signing_certs_sha256(apk)
    except ApkError as e:
        return INVALID_APK, [str(e)]
    ok, info = apksigner_check(apk)
    if ok is False:
        return INVALID_APK, [f'apksigner: signature does not verify: {info}']
    lines.append('Signature validation: ' + ('done by apksigner' if ok else
                 'NOT performed (apksigner not found); certificate read from the signing block only'))
    if ok and info and info != certs:
        lines.append('Warning: apksigner and this tool disagree on the certificate; using apksigner.')
        certs = info
    actual_hash = sha256_file(apk)
    want_hash = str(m['apkSha256']).lower()
    want_cert = str(expected_cert or m['signingCertSha256']).lower()
    lines += [f'APK SHA-256      : {actual_hash}', f'Manifest SHA-256 : {want_hash}',
              f'APK signer cert  : {", ".join(certs)}', f'Expected cert    : {want_cert}']
    cert_ok = certs == [want_cert]
    hash_ok = actual_hash == want_hash
    if not cert_ok:
        if not hash_ok:
            lines.append('The APK hash also differs from the manifest.')
        return SIG_MISMATCH, lines
    if not hash_ok:
        return HASH_MISMATCH, lines
    lines.append(f"Release: {m.get('applicationName', '?')} {m['versionName']} (build {m['versionCode']}), {m['packageId']}")
    return VERIFIED, lines


def cmd_verify(args):
    status, lines = verify(args.apk, args.manifest, args.expected_cert)
    print(status)
    for l in lines:
        print('  ' + l)
    return EXIT[status]


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest='cmd', required=True)
    m = sub.add_parser('manifest', help='write the release manifest and report for a signed APK')
    m.add_argument('--apk', required=True); m.add_argument('--out', required=True)
    m.add_argument('--project', default='.'); m.add_argument('--channel', default='stable')
    m.add_argument('--app-name', default='KeyBoard'); m.add_argument('--package')
    m.add_argument('--version-name'); m.add_argument('--version-code')
    v = sub.add_parser('verify', help='verify an APK against a trusted manifest')
    v.add_argument('--apk', required=True); v.add_argument('--manifest', required=True)
    v.add_argument('--expected-cert', help='publisher certificate SHA-256 you trust independently')
    a = ap.parse_args(argv)
    return cmd_manifest(a) if a.cmd == 'manifest' else cmd_verify(a)


if __name__ == '__main__':
    sys.exit(main())
