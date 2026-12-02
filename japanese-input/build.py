"""Build Japanese Chat Input for Minecraft 1.7.10."""

import argparse
import os
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile

ROOT = Path(__file__).resolve().parent


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--forge", type=Path, required=True)
    parser.add_argument("--unimixins", type=Path, required=True)
    parser.add_argument("--jna", type=Path, required=True, help="JNA 5.17.0 JAR to bundle")
    parser.add_argument("--output", type=Path, default=ROOT / "build/japanese-chat-input-1.7.10-0.3.0.jar")
    args = parser.parse_args()
    target = args.output.resolve()
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as temporary:
        work = Path(temporary)
        classes = work / "classes"
        subprocess.run([
            "javac", "--release", "8", "-Xlint:-options", "-encoding", "UTF-8", "-proc:none",
            "-classpath", os.pathsep.join(str(path.resolve()) for path in (args.forge, args.unimixins, args.jna)),
            "-d", str(classes), *map(str, sorted((ROOT / "src").rglob("*.java"))),
        ], check=True)
        jar = work / target.name
        with ZipFile(jar, "w", ZIP_DEFLATED) as archive:
            archive.writestr(
                "META-INF/MANIFEST.MF",
                "Manifest-Version: 1.0\r\nFMLCorePlugin: dev.whitejpn.chatime.ChatImeLoadingPlugin\r\n\r\n",
            )
            for directory in (classes, ROOT / "resources"):
                for file in sorted(directory.rglob("*")):
                    if file.is_file():
                        archive.write(file, file.relative_to(directory).as_posix())
            with ZipFile(args.jna) as dependency:
                for name in dependency.namelist():
                    if name.startswith("com/sun/jna/") and (
                        name.endswith(".class") or (name.startswith("com/sun/jna/win32-") and name.endswith(".dll"))
                    ):
                        archive.writestr(name, dependency.read(name))
                for name in ("LICENSE", "AL2.0", "LGPL2.1"):
                    archive.writestr("META-INF/jna/" + name, dependency.read("META-INF/" + name))
        with ZipFile(jar) as archive:
            assert archive.testzip() is None
        jar.replace(target)
    print(target)


if __name__ == "__main__":
    main()
