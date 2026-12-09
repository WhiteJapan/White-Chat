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
from zipfile import ZIP_DEFLATED, ZipFile

ROOT = Path(__file__).resolve().parent
IME_ROOT = ROOT.parent / "japanese-input"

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
    "GuiNewChat": ["func_146238_c"],
    "GuiTextField": ["func_146179_b", "func_146198_h", "func_146180_a", "func_146190_e", "field_146225_q",
                     "func_146201_a", "func_146192_a", "func_146194_f", "func_146195_b", "func_146203_f"],
    "FontRenderer": ["func_78256_a", "func_78269_a", "func_78276_b"],
    "Gui": ["func_73734_a", "func_73733_a"],
    "net/minecraft/client/Minecraft": ["field_71456_v", "func_147108_a"],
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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--forge", required=True, type=Path)
    parser.add_argument("--unimixins", required=True, type=Path)
    parser.add_argument("--jna", required=True, type=Path, help="JNA 5.17.0 JAR to bundle")
    parser.add_argument("--minecraft", type=Path, help="Verify reflected and injected methods against the client JAR")
    parser.add_argument("--java8", type=Path, help="Run the Java 8 client tests")
    parser.add_argument("--output", type=Path, default=ROOT / "build/WhiteChat-1.7.10-2.0.jar")
    args = parser.parse_args()
    target = args.output.resolve()
    target.parent.mkdir(parents=True, exist_ok=True)
    if args.minecraft:
        verify_mappings(args.forge.resolve(), args.minecraft.resolve())

    with tempfile.TemporaryDirectory(dir=target.parent) as temporary:
        work = Path(temporary)
        classes = work / "classes"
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
                str(args.java8.resolve()), "-ea", "-classpath", str(tests) + os.pathsep + str(classes),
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
                        output.write(file, file.relative_to(directory).as_posix())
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
