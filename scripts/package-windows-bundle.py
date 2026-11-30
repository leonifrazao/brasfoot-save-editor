import argparse
import os
import subprocess
from hashlib import sha256
from pathlib import Path
from shutil import copy2, copyfileobj, rmtree, which
from tempfile import TemporaryDirectory
from urllib.request import urlopen
from zipfile import ZIP_DEFLATED, ZipFile


ROOT = Path(__file__).resolve().parents[1]
TARGET = ROOT / "target"
CACHE = TARGET / "jdk-cache"
DIST = TARGET / "dist"
CORRETTO = "https://corretto.aws/downloads"
RUNTIMES = {
    "runtime": (
        "amazon-corretto-17-x64-windows-jdk.zip",
        ("bin/java.exe", "bin/attach.dll", "jmods/jdk.attach.jmod"),
    ),
    "attach-jdk-x86": (
        "amazon-corretto-8-x86-windows-jdk.zip",
        ("bin/java.exe", "lib/tools.jar", "jre/bin/attach.dll"),
    ),
}
# Keep the Java SE APIs and the providers used by the desktop app and Attach.
EDITOR_MODULES = (
    "java.se,java.instrument,jdk.attach,jdk.unsupported,jdk.management,"
    "jdk.charsets,jdk.crypto.ec,jdk.crypto.mscapi,jdk.zipfs,jdk.localedata"
)


def digest(path):
    result = sha256()
    with path.open("rb") as archive:
        for chunk in iter(lambda: archive.read(1024 * 1024), b""):
            result.update(chunk)
    return result.hexdigest()


def cached_jdk(filename):
    archive = CACHE / filename
    checksum = archive.with_suffix(".sha256")
    if archive.is_file() and checksum.is_file() and digest(archive) == checksum.read_text().strip():
        return archive

    print(f"Downloading {filename}", flush=True)
    with urlopen(f"{CORRETTO}/latest_sha256/{filename}", timeout=120) as response:
        expected = response.read().decode("ascii").strip().lower()
    if len(expected) != 64 or any(value not in "0123456789abcdef" for value in expected):
        raise SystemExit(f"Invalid SHA-256 returned for {filename}")

    with TemporaryDirectory(dir=CACHE) as staging_directory:
        staging = Path(staging_directory)
        download = staging / filename
        with urlopen(f"{CORRETTO}/latest/{filename}", timeout=120) as response, download.open("wb") as output:
            copyfileobj(response, output, length=1024 * 1024)
        if digest(download) != expected:
            raise SystemExit(f"SHA-256 mismatch for {filename}")
        download.replace(archive)
        checksum.write_text(expected + "\n", encoding="ascii")
    return archive


def unpack_jdk(archive, destination, required_files):
    with TemporaryDirectory(dir=destination.parent) as directory:
        staging = Path(directory)
        with ZipFile(archive) as source:
            source.extractall(staging)
        roots = list(staging.iterdir())
        if len(roots) != 1 or not all((roots[0] / file).is_file() for file in required_files):
            raise SystemExit(f"Unexpected JDK archive layout: {archive.name}")
        roots[0].rename(destination)


def jlink():
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        executable = Path(java_home) / "bin" / ("jlink.exe" if os.name == "nt" else "jlink")
        if executable.is_file():
            return str(executable)
    executable = which("jlink")
    if not executable:
        raise SystemExit("jlink is required to package the Windows runtime. Use a Java 17 JDK.")
    return executable


def copy_notices(source, destination):
    for name in ("ADDITIONAL_LICENSE_INFO", "ASSEMBLY_EXCEPTION", "LICENSE", "THIRD_PARTY_README"):
        notice = source / name
        if notice.is_file() and not (destination / name).is_file():
            copy2(notice, destination / name)


def package_runtimes(staging, bundle):
    jdk_x64 = staging / "jdk-x64"
    jdk_x86 = staging / "jdk-x86"
    for key, source in (("runtime", jdk_x64), ("attach-jdk-x86", jdk_x86)):
        filename, required_files = RUNTIMES[key]
        unpack_jdk(cached_jdk(filename), source, required_files)

    runtime = bundle / "runtime"
    subprocess.run([
        jlink(), "--module-path", str(jdk_x64 / "jmods"), "--add-modules", EDITOR_MODULES,
        "--strip-debug", "--no-header-files", "--no-man-pages", "--compress=2",
        "--output", str(runtime),
    ], check=True)
    if not all((runtime / path).is_file() for path in ("bin/javaw.exe", "bin/attach.dll", "lib/modules")):
        raise SystemExit("The linked Windows runtime is missing Java or Attach.")
    copy_notices(jdk_x64, runtime)

    # Java 8 predates jlink. Use its JRE with the JDK's Attach classes and native library.
    attach_runtime = bundle / "attach-jdk-x86"
    (jdk_x86 / "jre").rename(attach_runtime)
    copy2(jdk_x86 / "lib/tools.jar", attach_runtime / "lib/tools.jar")
    copy2(jdk_x86 / "release", attach_runtime / "release")
    copy_notices(jdk_x86, attach_runtime)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--debug", action="store_true", help="include the application JAR and debug launcher")
    args = parser.parse_args()

    executable = TARGET / "brasfoot-save-editor.exe"
    application_jar = TARGET / "brasfoot-save-editor.jar"
    debug_launcher = ROOT / "scripts" / "run-windows-debug.bat"
    if not executable.is_file():
        raise SystemExit(f"Windows executable not found: {executable}")
    if args.debug and not application_jar.is_file():
        raise SystemExit(f"Application JAR not found: {application_jar}")

    CACHE.mkdir(parents=True, exist_ok=True)
    DIST.mkdir(parents=True, exist_ok=True)
    name = "brasfoot-save-editor-windows-debug" if args.debug else "brasfoot-save-editor-windows"
    bundle = DIST / name
    archive = TARGET / f"{name}.zip"
    with TemporaryDirectory(dir=TARGET) as staging_directory:
        staging = Path(staging_directory)
        staged_bundle = staging / name
        staged_bundle.mkdir()
        copy2(executable, staged_bundle / executable.name)
        if args.debug:
            copy2(application_jar, staged_bundle / application_jar.name)
            copy2(debug_launcher, staged_bundle / "run-debug.bat")
        package_runtimes(staging, staged_bundle)

        staged_archive = staging / archive.name
        with ZipFile(staged_archive, "w", ZIP_DEFLATED, compresslevel=6) as output:
            for path in staged_bundle.rglob("*"):
                if path.is_file():
                    output.write(path, path.relative_to(staging))

        if bundle.exists():
            rmtree(bundle)
        staged_bundle.rename(bundle)
        staged_archive.replace(archive)

    print(f"Windows executable: {bundle / executable.name}")
    print(f"Windows package (linked Java 17 x64 and Java 8 x86 Attach): {archive} ({archive.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()
