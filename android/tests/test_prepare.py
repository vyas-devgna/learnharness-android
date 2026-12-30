import hashlib
import io
from pathlib import Path
import tempfile
import unittest
from unittest import mock

from android import prepare


class PrepareTests(unittest.TestCase):
    def test_android_omits_build_assets_and_keeps_runtime_assets(self):
        for omitted in ["docs/assets/banner.png", "build/icon.icns", "package-lock.json", "node_modules/a/worker.mjs.map"]:
            self.assertTrue(prepare.omit_android_build_file(Path(omitted)), omitted)
        for kept in ["public/banner.png", "node_modules/a/package.json", "node_modules/pdfjs-dist/legacy/build/pdf.worker.mjs",
                     "android-notices/SOURCES.txt", "node_modules/a/LICENSE", "src/agent/prompts/teacher/20-teaching.md"]:
            self.assertFalse(prepare.omit_android_build_file(Path(kept)), kept)

    def test_parse_inrelease_sha256_accepts_single_valid_entry(self):
        digest = "a" * 64
        text = (
            "Origin: termux-main stable\n"
            "SHA256:\n"
            f" {digest} 745624 main/binary-aarch64/Packages.gz\n"
            "Acquire-By-Hash: no\n"
        )
        self.assertEqual(prepare.parse_inrelease_sha256(text), digest)

    def test_parse_inrelease_sha256_rejects_missing_or_duplicate_or_bad_hex(self):
        with self.assertRaisesRegex(RuntimeError, "Missing or invalid"):
            prepare.parse_inrelease_sha256("SHA256:\n " + "a" * 64 + " 123 other/Packages.gz\n")
        dup = (
            "SHA256:\n"
            f" {'a' * 64} 1 main/binary-aarch64/Packages.gz\n"
            f" {'b' * 64} 1 main/binary-aarch64/Packages.gz\n"
        )
        with self.assertRaisesRegex(RuntimeError, "Missing or invalid"):
            prepare.parse_inrelease_sha256(dup)
        with self.assertRaisesRegex(RuntimeError, "Missing or invalid"):
            prepare.parse_inrelease_sha256("SHA256:\n not-hex 1 main/binary-aarch64/Packages.gz\n")

    def test_parse_deb822_handles_crlf_space_blank_lines_and_ignores_unrelated_bad_entries(self):
        raw = (
            "Package: unrelated\r\n"
            "Architecture: aarch64\r\n"
            "Filename: ../../evil.deb\r\n"
            "SHA256: bad\r\n"
            " \r\n"
            "Package: nodejs\r\n"
            "Version: 26.15.1\r\n"
            "Architecture: aarch64\r\n"
            "Description: line one\r\n"
            " line two\r\n"
            f"Filename: pool/main/n/nodejs/nodejs_26.15.1_aarch64.deb\r\n"
            f"SHA256: {'a' * 64}\r\n"
            "\r\n\r\n"
            "Package: resolv-conf\r\n"
            "Version: 1.3-1\r\n"
            "Architecture: all\r\n"
            "Filename: pool/main/r/resolv-conf/resolv-conf_1.3-1_all.deb\r\n"
            f"SHA256: {'b' * 64}\r\n"
        )
        parsed = prepare.parse_deb822_packages(raw, ["nodejs", "resolv-conf"])
        self.assertEqual(parsed["nodejs"]["Version"], "26.15.1")
        self.assertEqual(parsed["resolv-conf"]["SHA256"], "b" * 64)

    def test_parse_deb822_rejects_unsafe_filename_bad_sha_node27_duplicate_and_missing(self):
        base = "Package: nodejs\nVersion: 26.15.1\nArchitecture: aarch64\n"
        with self.assertRaisesRegex(RuntimeError, "Unsafe Termux package filename"):
            prepare.parse_deb822_packages(base + f"Filename: ../../evil.deb\nSHA256: {'a' * 64}\n", ["nodejs"])
        with self.assertRaisesRegex(RuntimeError, "Unsafe Termux package filename"):
            prepare.parse_deb822_packages(base + f"Filename: pool/contrib/n/nodejs/a.deb\nSHA256: {'a' * 64}\n", ["nodejs"])
        with self.assertRaisesRegex(RuntimeError, "Invalid SHA256"):
            prepare.parse_deb822_packages(base + "Filename: pool/main/n/nodejs/a.deb\nSHA256: not-hex\n", ["nodejs"])
        with self.assertRaisesRegex(RuntimeError, "Unexpected Node.js major"):
            prepare.parse_deb822_packages(
                f"Package: nodejs\nVersion: 27.0.0\nArchitecture: aarch64\nFilename: pool/main/n/nodejs/a.deb\nSHA256: {'a' * 64}\n",
                ["nodejs"],
            )
        entry = base + f"Filename: pool/main/n/nodejs/a.deb\nSHA256: {'a' * 64}\n"
        with self.assertRaisesRegex(RuntimeError, "Duplicate"):
            prepare.parse_deb822_packages(entry + "\n" + entry, ["nodejs"])
        with self.assertRaisesRegex(RuntimeError, "Missing required"):
            prepare.parse_deb822_packages(entry, ["nodejs", "zlib"])

    def test_download_replaces_stale_file_and_cleans_up_on_mismatch(self):
        good = b"valid-payload"
        expected = hashlib.sha256(good).digest()
        with tempfile.TemporaryDirectory() as tmp:
            target = Path(tmp) / "nodejs.deb"
            target.write_bytes(b"stale-payload")
            with mock.patch.object(prepare.urllib.request, "urlopen", return_value=io.BytesIO(good)):
                prepare.download("https://example.invalid/nodejs.deb", target, "sha256", expected)
            self.assertEqual(target.read_bytes(), good)
            self.assertFalse(target.with_suffix(".deb.part").exists())

            bad_target = Path(tmp) / "bad.deb"
            with mock.patch.object(prepare.urllib.request, "urlopen", return_value=io.BytesIO(b"wrong")):
                with self.assertRaisesRegex(RuntimeError, "Checksum mismatch"):
                    prepare.download("https://example.invalid/bad.deb", bad_target, "sha256", expected)
            self.assertFalse(bad_target.exists())
            self.assertFalse(bad_target.with_suffix(".deb.part").exists())

    def test_sources_text_and_node_version_normalization(self):
        self.assertEqual(prepare.extract_node_version("1:26.15.1-2"), "26.15.1")
        text = prepare.build_sources_text(prepare.extract_node_version("26.15.1"))
        self.assertIn("https://github.com/termux/termux-packages\n", text)
        self.assertIn("https://nodejs.org/dist/v26.15.1/\n", text)
        self.assertNotIn("comExact", text)
        self.assertNotIn("orgresvg", text)


if __name__ == "__main__":
    unittest.main()
