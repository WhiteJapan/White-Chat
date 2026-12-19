"""Build the Minecraft 1.7.10 WE Chat Suggestions and Japanese Input client coremod."""
import argparse
import json
import lzma
import os
from pathlib import Path
import re
import struct
import subprocess
import tempfile
from urllib.request import urlopen
from zipfile import ZIP_DEFLATED, ZipFile

ROOT = Path(__file__).resolve().parent
IME_ROOT = ROOT.parent / "japanese-input"
TWEMOJI_COMMIT = "388f518b756404152f128a3539f5e7f9a6f1ebd6"
TWEMOJI_PNG_COUNT = 4009
TWEMOJI_PATH = "assets/whitechat/textures/emoji/"
TWEMOJI_INDEX = "META-INF/whitechat-emoji-index.txt"


MIXIN_TARGETS = {
    "GuiChat": [
        "func_146406_a", "func_73863_a", "func_73869_a",
        "func_146405_a", "field_146415_a", "func_73864_a", "func_146274_d",
        "func_146402_a", "field_146416_h", "func_73866_w_",
    ],
    "GuiScreen": ["field_146294_l", "field_146295_m", "field_146289_q", "func_146272_n",
                  "field_146292_n", "field_146297_k", "func_146276_q_", "func_73863_a",
                  "func_73864_a", "func_146273_a", "func_73869_a", "func_146280_a"],
    "GuiOptions": ["func_73866_w_", "func_146284_a"],
    "GuiButton": ["field_146127_k", "field_146128_h", "field_146129_i", "field_146120_f", "field_146121_g"],
    "GuiIngame": ["func_146158_b"],
    "GuiNewChat": ["func_146227_a", "func_146238_c", "func_146237_a", "func_146230_a", "func_146232_i", "func_146236_a"],
    "GuiTextField": ["func_146179_b", "func_146198_h", "func_146180_a", "func_146190_e", "field_146225_q",
                     "func_146201_a", "func_146191_b", "func_146192_a", "func_146194_f", "func_146195_b", "func_146203_f"],
    "FontRenderer": ["func_78256_a", "func_78269_a", "func_78276_b", "func_78263_a", "func_78282_e", "func_78261_a", "field_78288_b"],
    "Gui": ["func_73734_a", "func_73733_a"],
    "net/minecraft/client/Minecraft": ["field_71439_g", "field_71456_v", "func_147108_a", "func_71407_l"],
    "net/minecraft/client/renderer/EntityRenderer": ["func_78480_b"],
}


def verify_mappings(forge, minecraft):
    with ZipFile(forge) as jar:
        path = next(name for name in jar.namelist() if re.fullmatch(r"deobfuscation_data-1\.7\.10\.lzma", name))
        mappings = [line.split() for line in lzma.decompress(jar.read(path)).decode("utf-8").splitlines()]
    classes = {line[2]: line[1] for line in mappings if line[0] == "CL:"}
    for owner, members in MIXIN_TARGETS.items():
        full_name = owner if "/" in owner else "net/minecraft/client/gui/" + owner
        name = classes[full_name]
        with ZipFile(minecraft) as jar:
            assert name + ".class" in jar.namelist(), full_name
        javap = subprocess.check_output(["javap", "-p", "-s", "-classpath", str(minecraft), name], text=True)
        declarations = javap.splitlines()
        for member in members:
            match = next(line for line in mappings if line[0] in ("FD:", "MD:") and full_name + "/" + member in line)
            symbol = match[1].split("/")[-1]
            for index, declaration in enumerate(declarations[:-1]):
                if not re.search(r"\s" + re.escape(symbol) + (r"\(" if match[0] == "MD:" else r";"), declaration):
                    continue
                if match[0] == "FD:" or declarations[index + 1].strip() == "descriptor: " + match[2]:
                    break
            else:
                raise AssertionError("Client member mismatch: " + full_name + "/" + member)
    print("Forge SRG mappings verified against the Minecraft 1.7.10 client JAR.")


def stage_twemoji(classes, archive_path):
    if archive_path is None:
        archive_path = ROOT / "build" / ("twemoji-" + TWEMOJI_COMMIT + ".zip")
        if not archive_path.is_file():
            archive_path.parent.mkdir(parents=True, exist_ok=True)
            url = "https://codeload.github.com/jdecked/twemoji/zip/" + TWEMOJI_COMMIT
            with urlopen(url, timeout=60) as response:
                data = response.read(64 * 1024 * 1024 + 1)
            if len(data) > 64 * 1024 * 1024:
                raise ValueError("Twemoji archive is too large")
            with tempfile.NamedTemporaryFile(dir=archive_path.parent, delete=False) as download:
                download.write(data)
                temporary_path = Path(download.name)
            try:
                with ZipFile(temporary_path) as archive:
                    if archive.testzip() is not None:
                        raise ValueError("Twemoji archive failed integrity validation")
                temporary_path.replace(archive_path)
            finally:
                temporary_path.unlink(missing_ok=True)

    with ZipFile(archive_path) as archive:
        paths = {}
        for name in archive.namelist():
            match = re.fullmatch(r"twemoji-[^/]+/assets/72x72/([0-9a-f]+(?:-[0-9a-f]+)*)\.png", name)
            if match:
                key = match[1]
                if key in paths:
                    raise ValueError("Duplicate Twemoji asset: " + key)
                paths[key] = name
        if len(paths) != TWEMOJI_PNG_COUNT:
            raise ValueError(f"Expected {TWEMOJI_PNG_COUNT} Twemoji PNGs, found {len(paths)}")
        emoji_dir = classes / TWEMOJI_PATH
        emoji_dir.mkdir(parents=True)
        for key, name in paths.items():
            image = archive.read(name)
            if not image.startswith(bytes.fromhex("89504e470d0a1a0a")):
                raise ValueError("Invalid Twemoji PNG: " + key)
            (emoji_dir / (key + ".png")).write_bytes(image)
        index = classes / TWEMOJI_INDEX
        index.parent.mkdir(parents=True)
        index.write_text("\n".join(sorted(paths)) + "\n", encoding="ascii")
    print(f"Staged {len(paths)} original Twemoji PNG files.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--forge", required=True, type=Path)
    parser.add_argument("--unimixins", required=True, type=Path)
    parser.add_argument("--jna", required=True, type=Path, help="JNA 5.17.0 JAR to bundle")
    parser.add_argument("--minecraft", type=Path, help="Verify reflected and injected methods against the client JAR")
    parser.add_argument("--java8", type=Path, help="Run the Java 8 client tests")
    parser.add_argument("--twemoji-archive", type=Path, help="Use a local archive of the pinned Twemoji revision")
    parser.add_argument("--version", help="Numeric WhiteChat version (defaults to version in the output filename)")
    parser.add_argument("--output", type=Path, default=ROOT / "build/WhiteChat-1.7.10-2.0.jar")
    args = parser.parse_args()
    target = args.output.resolve()
    target.parent.mkdir(parents=True, exist_ok=True)
    if args.minecraft:
        verify_mappings(args.forge.resolve(), args.minecraft.resolve())

    with tempfile.TemporaryDirectory(dir=target.parent) as temporary:
        work = Path(temporary)
        classes = work / "classes"
        stage_twemoji(classes, args.twemoji_archive)
        version_match = re.fullmatch(r"WhiteChat-1\.7\.10-([0-9]+\.[0-9]+(?:\.[0-9]+)?)(?:-[A-Za-z0-9.-]+)?\.jar", target.name)
        version = args.version or (version_match.group(1) if version_match else "")
        if version and not re.fullmatch(r"[0-9]{1,9}\.[0-9]{1,9}(?:\.[0-9]{1,9})?", version):
            parser.error("Invalid WhiteChat version")
        (classes / "META-INF" / "whitechat-version.txt").write_text(version + "\n", encoding="ascii")
        sources = list((ROOT / "src").rglob("*.java"))
        sources.extend(file for file in (IME_ROOT / "src").rglob("*.java")
                       if file.name != "ChatImeLoadingPlugin.java")
        subprocess.run([
            "javac", "--release", "8", "-Xlint:-options", "-proc:none", "-encoding", "UTF-8",
            "-classpath", os.pathsep.join(str(path.resolve()) for path in (args.forge, args.unimixins, args.jna)),
            "-d", str(classes), *map(str, sorted(sources)),
        ], check=True)
        if args.java8:
            tests = work / "tests"
            subprocess.run([
                "javac", "--release", "8", "-Xlint:-options", "-encoding", "UTF-8",
                "-classpath", str(classes), "-d", str(tests),
                *map(str, sorted((ROOT / "test").rglob("*.java"))),
            ], check=True)
            subprocess.run([
                str(args.java8.resolve()), "-ea", "-classpath", os.pathsep.join(map(str, (tests, classes, ROOT / "resources", args.jna.resolve()))),
                "dev.whitejpn.wechat.ClientCheck",
            ], check=True, timeout=30)

        jar = work / target.name
        manifest = "Manifest-Version: 1.0\r\nFMLCorePlugin: dev.whitejpn.wechat.ClientLoadingPlugin\r\n\r\n"
        with ZipFile(jar, "w", ZIP_DEFLATED) as output:
            output.writestr("META-INF/MANIFEST.MF", manifest)
            output.write(ROOT.parent / "LICENSE", "META-INF/LICENSE")
            for directory in [classes, ROOT / "resources"]:
                for file in sorted(directory.rglob("*")):
                    if file.is_file():
                        relative = file.relative_to(directory).as_posix()
                        if directory == ROOT / "resources" and relative.startswith(TWEMOJI_PATH):
                            continue
                        output.write(file, relative)
            with ZipFile(args.jna) as dependency:
                for name in dependency.namelist():
                    if name.startswith("com/sun/jna/") and (
                        name.endswith(".class") or (name.startswith("com/sun/jna/win32-") and name.endswith(".dll"))
                    ):
                        output.writestr(name, dependency.read(name))
                for name in ("LICENSE", "AL2.0", "LGPL2.1"):
                    output.writestr("META-INF/jna/" + name, dependency.read("META-INF/" + name))
        with ZipFile(jar) as output:
            assert output.testzip() is None
            names = output.read(TWEMOJI_INDEX).decode("ascii").splitlines()
            assert len(names) == TWEMOJI_PNG_COUNT
            expected_emoji = {TWEMOJI_PATH + name + ".png" for name in names}
            assert expected_emoji == {name for name in output.namelist() if name.startswith(TWEMOJI_PATH)}
            assert tuple(json.loads(output.read("mixins.wechatsuggestions.json"))["package"].split(".")) == (
                "dev", "whitejpn", "wechat", "mixin"
            )
            for name in output.namelist():
                if name.endswith(".class"):
                    assert name.startswith(("dev/whitejpn/wechat/", "dev/whitejpn/chatime/", "com/sun/jna/"))
                    assert struct.unpack(">H", output.read(name)[6:8])[0] <= 52
        jar.replace(target)
    print(target)


if __name__ == "__main__":
    main()
