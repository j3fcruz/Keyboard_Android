"""Tests for apk_integrity.py. The signed APKs here are SYNTHETIC: a real ZIP with an APK Signature
Scheme v2/v3 block built to the published layout, a throwaway RSA key and certificate, and a real
RSA signature. They exercise parsing and the verify decision logic; they are not produced by
Android's apksigner and would not install on a device. Run: python -m unittest discover tools/release/tests
"""
import datetime, hashlib, io, json, os, struct, sys, tempfile, unittest, zipfile

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import apk_integrity as T

try:
    from cryptography import x509
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import padding, rsa
    from cryptography.x509.oid import NameOID
    HAVE_CRYPTO = True
except ImportError:  # pragma: no cover
    HAVE_CRYPTO = False


def lp(b):
    return struct.pack('<I', len(b)) + b


def make_identity(cn):
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    name = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, cn)])
    now = datetime.datetime.now(datetime.timezone.utc)
    cert = (x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key())
            .serial_number(x509.random_serial_number()).not_valid_before(now)
            .not_valid_after(now + datetime.timedelta(days=3650)).sign(key, hashes.SHA256()))
    return key, cert.public_bytes(serialization.Encoding.DER)


def make_apk(path, key, cert_der, payload=b'classes', scheme=T.V2_ID, extra_signer=None):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, 'w') as z:
        z.writestr('AndroidManifest.xml', b'fake-axml')
        z.writestr('classes.dex', payload)
    data = buf.getvalue()
    eocd = data.rfind(b'PK\x05\x06')
    cd_off = struct.unpack_from('<I', data, eocd + 16)[0]
    signers = []
    for k, c in [(key, cert_der)] + ([extra_signer] if extra_signer else []):
        digests = lp(struct.pack('<II', 0x0103, 36) + b'\0' * 32)
        signed = lp(digests) + lp(lp(c)) + lp(b'')
        if scheme == T.V3_ID:
            signed = lp(digests) + lp(lp(c)) + struct.pack('<II', 26, 0x7FFFFFFF) + lp(b'')
        sig = k.sign(signed if scheme == T.V2_ID else signed, padding.PKCS1v15(), hashes.SHA256())
        pub = k.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
        sigs = lp(lp(struct.pack('<II', 0x0103, len(sig)) + sig))
        if scheme == T.V3_ID:   # v3 signer: signed data, minSdk, maxSdk, signatures, public key
            signers.append(lp(lp(signed) + struct.pack('<II', 26, 0x7FFFFFFF) + sigs + lp(pub)))
        else:                   # v2 signer: signed data, signatures, public key
            signers.append(lp(lp(signed) + sigs + lp(pub)))
    value = lp(b''.join(signers))
    pair = struct.pack('<QI', len(value) + 4, scheme) + value
    size = len(pair) + 8 + 16
    block = struct.pack('<Q', size) + pair + struct.pack('<Q', size) + T.SIG_MAGIC
    out = data[:cd_off] + block + data[cd_off:eocd] + data[eocd:eocd + 16] + struct.pack('<I', cd_off + len(block)) + data[eocd + 20:]
    with open(path, 'wb') as f:
        f.write(out)
    return hashlib.sha256(cert_der).hexdigest()


class Base(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if not HAVE_CRYPTO:
            raise unittest.SkipTest('cryptography not installed')
        cls.pub_key, cls.pub_cert = make_identity('PatronHubDevs test publisher')
        cls.other_key, cls.other_cert = make_identity('Someone else')

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = self.tmp.name
        self._no_apksigner = T.find_apksigner
        T.find_apksigner = lambda: None  # tests must not depend on a local SDK

    def tearDown(self):
        T.find_apksigner = self._no_apksigner
        self.tmp.cleanup()

    def path(self, n):
        return os.path.join(self.dir, n)

    def release(self, name='app-release.apk', **kw):
        p = self.path(name)
        cert = make_apk(p, self.pub_key, self.pub_cert, **kw)
        return p, cert

    def manifest_for(self, apk, version='1.4.1', code=7):
        class A: pass
        a = A(); a.project = self.dir; a.version_name = version; a.version_code = str(code)
        a.package = 'com.example.app'; a.app_name = 'KeyBoard'; a.channel = 'stable'
        m, _ = T.build_manifest(apk, a)
        mp = self.path('m.json')
        with open(mp, 'w') as f:
            json.dump(m, f)
        return mp, m


class ParsingTests(Base):
    def test_reads_v2_certificate(self):
        p, cert = self.release()
        self.assertEqual(T.signing_certs_sha256(p), [cert])

    def test_reads_v3_certificate(self):
        p, cert = self.release(scheme=T.V3_ID)
        self.assertEqual(T.signing_certs_sha256(p), [cert])

    def test_unsigned_and_garbage_are_invalid(self):
        z = self.path('plain.apk')
        with zipfile.ZipFile(z, 'w') as f:
            f.writestr('a', 'b')
        with self.assertRaises(T.ApkError):
            T.signing_certs_sha256(z)
        g = self.path('g.apk')
        open(g, 'wb').write(b'not a zip at all')
        with self.assertRaises(T.ApkError):
            T.signing_certs_sha256(g)

    def test_multiple_signers_reported(self):
        p = self.path('multi.apk')
        make_apk(p, self.pub_key, self.pub_cert, extra_signer=(self.other_key, self.other_cert))
        self.assertEqual(len(T.signing_certs_sha256(p)), 2)


class ManifestTests(Base):
    def test_manifest_matches_final_apk(self):
        p, cert = self.release()
        _, m = self.manifest_for(p)
        self.assertEqual(m['apkSha256'], hashlib.sha256(open(p, 'rb').read()).hexdigest())
        self.assertEqual(m['signingCertSha256'], cert)
        self.assertEqual(m['apkFileName'], 'app-release.apk')
        for k in ('publisher', 'applicationName', 'packageId', 'versionName', 'versionCode', 'buildTimestampUtc', 'releaseChannel'):
            self.assertIn(k, m)
        self.assertEqual(m['publisher'], 'PatronHubDevs IT Services')
        self.assertTrue(m['buildTimestampUtc'].endswith('Z'))

    def test_unsigned_apk_is_refused(self):
        p, _ = self.release(name='app-release-unsigned.apk')
        with self.assertRaises(SystemExit):
            self.manifest_for(p)

    def test_v1_or_unsigned_content_refused(self):
        z = self.path('app-release.apk')
        with zipfile.ZipFile(z, 'w') as f:
            f.writestr('a', 'b')
        with self.assertRaises(SystemExit):
            self.manifest_for(z)

    def test_manifest_has_no_secrets(self):
        p, _ = self.release()
        _, m = self.manifest_for(p)
        text = json.dumps(m).lower()
        for bad in ('password', 'token', 'secret', 'private', 'keystore'):
            self.assertNotIn(bad, text)

    def test_cli_writes_files(self):
        p, _ = self.release()
        out = self.path('out')
        rc = T.main(['manifest', '--apk', p, '--out', out, '--project', self.dir, '--package', 'com.example.app',
                     '--version-name', '1.4.1', '--version-code', '7'])
        self.assertEqual(rc, 0)
        self.assertTrue(os.path.exists(os.path.join(out, 'keyboard-1.4.1-7.manifest.json')))
        self.assertTrue(os.path.exists(os.path.join(out, 'keyboard-1.4.1-7.release-report.txt')))


class VerifyTests(Base):
    def test_verified(self):
        p, _ = self.release()
        mp, _ = self.manifest_for(p)
        status, _ = T.verify(p, mp)
        self.assertEqual(status, T.VERIFIED)

    def test_modified_apk_rejected_as_hash_mismatch(self):
        p, _ = self.release()
        mp, _ = self.manifest_for(p)
        data = bytearray(open(p, 'rb').read())
        data[10] ^= 0xFF  # inside the first local file header region; signing block still intact
        bad = self.path('tampered.apk'); open(bad, 'wb').write(data)
        status, _ = T.verify(bad, mp)
        self.assertEqual(status, T.HASH_MISMATCH)

    def test_apk_signed_by_other_certificate_rejected(self):
        p, _ = self.release()
        mp, _ = self.manifest_for(p)
        other = self.path('other.apk')
        make_apk(other, self.other_key, self.other_cert)
        status, lines = T.verify(other, mp)
        self.assertEqual(status, T.SIG_MISMATCH)

    def test_same_cert_different_build_is_hash_mismatch(self):
        p, _ = self.release()
        mp, _ = self.manifest_for(p)
        rebuilt = self.path('rebuilt.apk')
        make_apk(rebuilt, self.pub_key, self.pub_cert, payload=b'different classes')
        status, _ = T.verify(rebuilt, mp)
        self.assertEqual(status, T.HASH_MISMATCH)

    def test_manifest_missing(self):
        p, _ = self.release()
        status, _ = T.verify(p, self.path('nope.json'))
        self.assertEqual(status, T.MANIFEST_MISSING)

    def test_invalid_apk(self):
        p, _ = self.release()
        mp, _ = self.manifest_for(p)
        g = self.path('g.apk'); open(g, 'wb').write(b'junk')
        self.assertEqual(T.verify(g, mp)[0], T.INVALID_APK)
        self.assertEqual(T.verify(self.path('absent.apk'), mp)[0], T.INVALID_APK)

    def test_expected_cert_pin_overrides_manifest(self):
        p, _ = self.release()
        mp, m = self.manifest_for(p)
        self.assertEqual(T.verify(p, mp, expected_cert=m['signingCertSha256'])[0], T.VERIFIED)
        self.assertEqual(T.verify(p, mp, expected_cert='0' * 64)[0], T.SIG_MISMATCH)

    def test_tampered_manifest_hash_is_detected(self):
        p, _ = self.release()
        mp, m = self.manifest_for(p)
        m['apkSha256'] = 'f' * 64
        json.dump(m, open(mp, 'w'))
        self.assertEqual(T.verify(p, mp)[0], T.HASH_MISMATCH)

    def test_malformed_manifest_is_not_trusted(self):
        p, _ = self.release()
        mp = self.path('bad.json'); open(mp, 'w').write('{"apkSha256": "xyz"}')
        self.assertNotEqual(T.verify(p, mp)[0], T.VERIFIED)

    def test_exit_codes(self):
        p, _ = self.release()
        mp, _ = self.manifest_for(p)
        self.assertEqual(T.main(['verify', '--apk', p, '--manifest', mp]), 0)
        self.assertEqual(T.main(['verify', '--apk', p, '--manifest', self.path('x.json')]), 4)


if __name__ == '__main__':
    unittest.main()
