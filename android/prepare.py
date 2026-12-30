#!/usr/bin/env python3
"""Bundle the existing production server and checksum-pinned Android runtime."""
import argparse
import base64
import gzip
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import subprocess
import tempfile
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parent
REPO = ROOT.parent
CACHE = ROOT / "runtime/cache"
NATIVE = ROOT / "app/src/main/jniLibs/arm64-v8a"
ASSETS = ROOT / "app/src/main/assets"
BASE = "https://packages.termux.dev/apt/termux-main/"
INDEX_RELPATH = "main/binary-aarch64/Packages.gz"
RESVG_REV = "9ca058462ac529120c8cc84ddcd6fef644cc5406"
RESVG_SHA256 = "7ce8697451237577d473361aa688917a48cba00c4a8f3302a833455c9c2013fa"
NETWORK_TIMEOUT = 60


def run(*args, **kwargs):
    return subprocess.check_output(args, **kwargs).decode().strip()


def file_digest(file: Path, algorithm: str) -> bytes:
    digest = hashlib.new(algorithm)
    with file.open("rb") as handle:
        for chunk in iter(lambda: handle.read(65536), b""):
            digest.update(chunk)
    return digest.digest()


def download(url: str, file: Path, algorithm: str, expected: bytes, timeout: int = NETWORK_TIMEOUT) -> None:
    if file.is_file() and file_digest(file, algorithm) == expected:
        return
    temporary = file.with_suffix(file.suffix + ".part")
    try:
        with urllib.request.urlopen(url, timeout=timeout) as response, temporary.open("wb") as out:
            shutil.copyfileobj(response, out)
        if file_digest(temporary, algorithm) != expected:
            raise RuntimeError(f"Checksum mismatch: {file.name}")
        temporary.replace(file)
    finally:
        temporary.unlink(missing_ok=True)


def needed(file):
    return re.findall(r"\(NEEDED\).*\[(.*?)\]", run("readelf", "-d", str(file)))


def find_termux_keyring() -> Path:
    for path in (
        ROOT / "runtime/termux-archive-keyring.gpg",
        Path("/usr/share/keyrings/termux-archive-keyring.gpg"),
        Path("/data/data/com.termux/files/usr/share/keyrings/termux-archive-keyring.gpg"),
    ):
        if path.is_file():
            return path
    raise RuntimeError("Missing Termux archive keyring to verify dists/stable/InRelease")


def parse_inrelease_sha256(verified_text: str, relpath: str = INDEX_RELPATH) -> str:
    matches = []
    in_sha256_section = False
    for raw_line in verified_text.splitlines():
        line = raw_line.rstrip("\r")
        if line == "SHA256:":
            in_sha256_section = True
            continue
        if in_sha256_section:
            if not line.startswith((" ", "\t")):
                in_sha256_section = False
                continue
            parts = line.split()
            if len(parts) >= 3 and parts[2] == relpath:
                matches.append(parts[0].lower())
    if len(matches) != 1 or not re.fullmatch(r"[0-9a-f]{64}", matches[0]):
        raise RuntimeError(f"Missing or invalid {relpath} SHA256 in verified Termux InRelease")
    return matches[0]


def parse_deb822_packages(raw_index: str, wanted_packages) -> dict[str, dict[str, str]]:
    wanted = set(wanted_packages)
    live: dict[str, dict[str, str]] = {}
    for block in re.split(r"\r?\n[ \t]*\r?\n+", raw_index.strip()):
        if not block.strip():
            continue
        pkg: dict[str, str] = {}
        key = None
        for line in block.splitlines():
            if not line:
                continue
            if line[0].isspace():
                if key is not None:
                    pkg[key] += "\n" + line.strip()
                continue
            if ":" in line:
                key, value = line.split(":", 1)
                key = key.strip()
                pkg[key] = value.strip()
        name = pkg.get("Package")
        if not name or name not in wanted:
            continue
        arch = pkg.get("Architecture")
        if arch not in {"aarch64", "all"}:
            continue
        if name in live:
            raise RuntimeError(f"Duplicate Termux package entry for {name}")
        filename = pkg.get("Filename", "")
        rel = PurePosixPath(filename)
        if (
            not filename
            or rel.is_absolute()
            or not filename.startswith("pool/main/")
            or not filename.endswith(".deb")
            or ".." in rel.parts
            or "\\" in filename
            or any(ch.isspace() for ch in filename)
        ):
            raise RuntimeError(f"Unsafe Termux package filename for {name}: {filename}")
        sha256 = pkg.get("SHA256", "").lower()
        if not re.fullmatch(r"[0-9a-f]{64}", sha256):
            raise RuntimeError(f"Invalid SHA256 for {name}: {sha256}")
        version = pkg.get("Version", "")
        if not version:
            raise RuntimeError(f"Missing Version for {name}")
        if name == "nodejs" and not re.match(r"^(?:\d+:)?26\.", version):
            raise RuntimeError(f"Unexpected Node.js major version in Termux index: {version}")
        live[name] = {
            "Version": version,
            "Filename": filename,
            "SHA256": sha256,
        }
    missing = sorted(wanted - set(live))
    if missing:
        raise RuntimeError(f"Missing required Termux packages in live index: {', '.join(missing)}")
    return live


def fetch_verified_termux_index(wanted_packages) -> dict[str, dict[str, str]]:
    keyring = find_termux_keyring()
    if not shutil.which("gpgv"):
        raise RuntimeError("Install gpgv (package: gnupg) to verify dists/stable/InRelease")

    with urllib.request.urlopen(BASE + "dists/stable/InRelease", timeout=NETWORK_TIMEOUT) as response:
        inrelease_bytes = response.read()

    # Parse only the signed payload written by gpgv, never raw clearsigned bytes.
    with tempfile.TemporaryDirectory() as tmpdir:
        inrelease_file = Path(tmpdir) / "InRelease"
        verified_file = Path(tmpdir) / "Release"
        inrelease_file.write_bytes(inrelease_bytes)
        subprocess.run(
            ["gpgv", "--keyring", str(keyring), "--output", str(verified_file), str(inrelease_file)],
            check=True,
        )
        verified_text = verified_file.read_text(encoding="utf-8")

    expected_gz_sha256 = parse_inrelease_sha256(verified_text, INDEX_RELPATH)
    with urllib.request.urlopen(BASE + f"dists/stable/{INDEX_RELPATH}", timeout=NETWORK_TIMEOUT) as response:
        gz_bytes = response.read()
    if hashlib.sha256(gz_bytes).hexdigest() != expected_gz_sha256:
        raise RuntimeError("Packages.gz SHA256 mismatch against verified InRelease")

    raw_index = gzip.decompress(gz_bytes).decode("utf-8")
    return parse_deb822_packages(raw_index, wanted_packages)


def extract_node_version(version: str) -> str:
    return re.sub(r"^(?:\d+:)?([0-9]+\.[0-9]+\.[0-9]+).*$", r"\1", version)


def build_sources_text(node_version: str) -> str:
    return (
        "LearnHarness: https://github.com/amosblomqvist/learnharness (AGPL-3.0)\n"
        "Android port source accompanies the APK.\n"
        "Termux build recipes and patches: https://github.com/termux/termux-packages\n"
        "Exact binaries and SHA-256 checksums: termux-lock.json\n"
        f"Node.js: https://nodejs.org/dist/v{node_version}/\n"
        f"resvg source: https://github.com/yisibl/resvg-js/tree/{RESVG_REV} (MPL-2.0); Cargo.lock accompanies the source.\n"
        "Canvas source/version: package-lock.json in the source archive.\n"
    )


def build_resvg():
    archive = CACHE / "resvg-js.tar.gz"
    download(
        f"https://codeload.github.com/yisibl/resvg-js/tar.gz/{RESVG_REV}",
        archive,
        "sha256",
        bytes.fromhex(RESVG_SHA256),
    )
    source = CACHE / f"resvg-js-source-{RESVG_REV[:12]}"
    if not (source / "Cargo.toml").is_file():
        source.mkdir(exist_ok=True)
        subprocess.run(["bsdtar", "-xf", str(archive), "-C", str(source), "--strip-components", "1"], check=True)
    shutil.copyfile(ROOT / "runtime/resvg-Cargo.lock", source / "Cargo.lock")

    if not os.environ.get("ANDROID_HOME"):
        raise RuntimeError("Set ANDROID_HOME to the Android SDK directory")
    sdk = Path(os.environ["ANDROID_HOME"])
    ndk = next((Path(value) for key in ("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT") if (value := os.environ.get(key))), None)
    if ndk is None:
        installed = sorted((sdk / "ndk").glob("*"), reverse=True)
        if not installed:
            raise RuntimeError("Install Android NDK 27 or newer to build the 16 KB aligned resvg library")
        ndk = installed[0]
    linker = ndk / "toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android24-clang"
    if not linker.is_file():
        raise RuntimeError(f"Android NDK linker is missing: {linker}")
    if not shutil.which("rustup") or not shutil.which("cargo"):
        raise RuntimeError("Install Rust with rustup and cargo to build the 16 KB aligned resvg library")
    subprocess.run(["rustup", "toolchain", "install", "1.99.1", "--profile", "minimal", "--target", "aarch64-linux-android"], check=True)
    env = os.environ.copy()
    env.update({
        "CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER": str(linker),
        "CC_aarch64_linux_android": str(linker),
        "CXX_aarch64_linux_android": str(linker.parent / "aarch64-linux-android24-clang++"),
        "AR_aarch64_linux_android": str(linker.parent / "llvm-ar"),
        "AR_aarch64-linux-android": str(linker.parent / "llvm-ar"),
        "RUSTFLAGS": (env.get("RUSTFLAGS", "") + " -C link-arg=-Wl,-z,max-page-size=16384").strip(),
    })
    subprocess.run(["cargo", "+1.99.1", "build", "--release", "--locked", "--target", "aarch64-linux-android"], cwd=source, env=env, check=True)
    binary = source / "target/aarch64-linux-android/release/libresvg_js.so"
    if not binary.is_file():
        raise RuntimeError("resvg Android build did not produce libresvg_js.so")
    return binary


def omit_android_build_file(relative: Path) -> bool:
    return (
        relative.parts[:2] == ("docs", "assets")
        or relative.as_posix() in {"build/icon.icns", "package-lock.json"}
        or relative.name.endswith((".js.map", ".mjs.map", ".cjs.map", ".css.map"))
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--update-lock",
        action="store_true",
        help="Refresh runtime/termux-lock.json from Termux's gpgv-verified Packages.gz index",
    )
    args = parser.parse_args()

    CACHE.mkdir(parents=True, exist_ok=True)
    ASSETS.mkdir(parents=True, exist_ok=True)
    if NATIVE.exists():
        shutil.rmtree(NATIVE)
    NATIVE.mkdir(parents=True)
    unpacked = CACHE / "termux"
    if unpacked.exists():
        shutil.rmtree(unpacked)
    unpacked.mkdir()
    lock_path = ROOT / "runtime/termux-lock.json"
    packages = json.loads(lock_path.read_text())
    if args.update_lock:
        live_index = fetch_verified_termux_index(packages.keys())
        resolved_packages = {name: live_index[name] for name in packages}
    else:
        resolved_packages = packages

    for name, package in resolved_packages.items():
        digest = package["SHA256"].lower()
        file = CACHE / f"{name}-{digest[:12]}.deb"
        download(BASE + package["Filename"], file, "sha256", bytes.fromhex(digest))
        member = next(x for x in run("ar", "t", str(file)).splitlines() if x.startswith("data.tar."))
        data = subprocess.check_output(["ar", "p", str(file), member])
        subprocess.run(["bsdtar", "-xf", "-", "-C", str(unpacked)], input=data, check=True)

    if args.update_lock and resolved_packages != packages:
        tmp_lock = lock_path.with_suffix(".json.tmp")
        tmp_lock.write_text(json.dumps(resolved_packages, indent=2) + "\n")
        tmp_lock.replace(lock_path)

    node_version = extract_node_version(resolved_packages["nodejs"]["Version"])
    prefix = unpacked / "data/data/com.termux/files/usr"
    libraries = prefix / "lib"
    # Android extracts lib*.so from the APK into an executable, read-only directory.
    mapping = {}

    def copy_library(name, source=None, destination=None):
        if name in mapping:
            return
        source = source or libraries / name
        if not source.exists():  # Android's public libc/libm/libdl/liblog.
            if name not in {"libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so"}:
                raise RuntimeError(f"Missing native dependency: {name}")
            return
        destination = destination or re.sub(r"\.so(?:\..*)?$", ".so", name)
        mapping[name] = destination
        shutil.copyfile(source, NATIVE / destination)
        for dependency in needed(source):
            copy_library(dependency)

    copy_library("node", prefix / "bin/node", "libnode.so")
    lock = json.loads((REPO / "package-lock.json").read_text())["packages"]
    platform_packages = [
        ("@napi-rs/canvas-android-arm64", "skia.android-arm64.node", "liblh_canvas.so"),
        ("@resvg/resvg-js-android-arm64", "resvgjs.android-arm64.node", "liblh_resvg.so"),
    ]
    resvg_binary = build_resvg()
    standalone = REPO / ".next/standalone"
    if not (standalone / "server.js").is_file():
        raise RuntimeError("Run npm run build and node scripts/build-server.mjs first")
    for name, binary, destination in platform_packages:
        package = lock["node_modules/" + name]
        algorithm, expected = package["integrity"].split("-", 1)
        file = CACHE / (name.split("/")[-1] + ".tgz")
        download(package["resolved"], file, algorithm, base64.b64decode(expected))
        folder = CACHE / name.split("/")[-1]
        folder.mkdir(exist_ok=True)
        subprocess.run(["bsdtar", "-xf", str(file), "-C", str(folder)], check=True)
        native = resvg_binary if name == "@resvg/resvg-js-android-arm64" else folder / "package" / binary
        copy_library(name, native, destination)
        target = standalone / "node_modules" / name
        target.mkdir(parents=True, exist_ok=True)
        metadata = json.loads((folder / "package/package.json").read_text())
        metadata["main"] = "binding.cjs"
        (target / "package.json").write_text(json.dumps(metadata))
        (target / "binding.cjs").write_text(f"process.dlopen(module, require('node:path').join(process.env.LH_NATIVE_DIR, '{destination}'));\n")
        for license_file in (folder / "package").glob("*LICENSE*"):
            shutil.copyfile(license_file, target / license_file.name)
    for file in NATIVE.iterdir():
        for dependency in needed(file):
            if dependency in mapping and mapping[dependency] != dependency:
                run("patchelf", "--page-size", "16384", "--replace-needed", dependency, mapping[dependency], str(file))
        run("patchelf", "--page-size", "16384", "--set-rpath", "$ORIGIN", str(file))
        if file.name != "libnode.so":
            run("patchelf", "--page-size", "16384", "--set-soname", file.name, str(file))
        file.chmod(0o755)

    shutil.copyfile(ROOT / "runtime/entry.cjs", standalone / "entry.cjs")
    links = {}
    for file in standalone.rglob("*"):
        if file.is_symlink():
            if not file.resolve().is_relative_to(standalone) or not file.exists():
                raise RuntimeError(f"Invalid standalone symlink: {file}")
            if omit_android_build_file(file.relative_to(standalone)):
                continue
            if omit_android_build_file(file.resolve().relative_to(standalone)):
                raise RuntimeError(f"Runtime symlink points to an omitted build file: {file}")
            links[str(file.relative_to(standalone))] = str(file.readlink())
    (standalone / "android-symlinks.json").write_text(json.dumps(links))
    shutil.copyfile(prefix / "etc/tls/cert.pem", standalone / "cert.pem")
    shutil.copyfile(REPO / "LICENSE", standalone / "LICENSE")
    notices = standalone / "android-notices"
    if notices.exists():
        shutil.rmtree(notices)
    shutil.copytree(prefix / "share/doc", notices / "termux/doc", symlinks=True)
    shutil.copytree(prefix / "share/LICENSES", notices / "termux/LICENSES")
    shutil.copyfile(ROOT / "runtime/termux-lock.json", notices / "termux-lock.json")
    (notices / "SOURCES.txt").write_text(build_sources_text(node_version))
    # Restore license notices the Next file tracer may omit.
    for package_json in standalone.glob("node_modules/**/package.json"):
        relative = package_json.parent.relative_to(standalone)
        original = REPO / relative
        if original.is_dir():
            for file in original.iterdir():
                if file.is_file() and file.name.upper().startswith(("LICENSE", "COPYING", "NOTICE")):
                    shutil.copyfile(file, package_json.parent / file.name)
    output = ASSETS / "server.zip"
    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
        for file in sorted(standalone.rglob("*")):
            if not file.is_file():
                continue
            relative = file.relative_to(standalone)
            if relative.parts[0] == "android":
                raise RuntimeError("Run node scripts/build-server.mjs to remove Android build artifacts")
            if relative.parts[0] == "data" or (len(relative.parts) == 1 and (file.name == "auth.json" or "credentials.json" in file.name or file.name.startswith(".env"))):
                raise RuntimeError(f"Refusing private data in APK: {relative}")
            if omit_android_build_file(relative):
                continue
            # Build-host ELF bindings must never execute on the phone.
            if file.suffix == ".node" or re.search(r"\.so(?:\.\d+)*$", file.name):
                continue
            with file.open("rb") as stream:
                if stream.read(4) == b"\x7fELF":
                    continue
            archive.write(file, relative)
    (ASSETS / "runtime-id.txt").write_text(hashlib.sha256(output.read_bytes()).hexdigest() + "\n")
    print(f"Android server: {output.stat().st_size // 1024 // 1024} MiB; {len(list(NATIVE.iterdir()))} native files")


if __name__ == "__main__":
    main()
