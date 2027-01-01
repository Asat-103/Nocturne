#!/usr/bin/env python3
"""Native Windows counterpart to build.sh. No Gradle, WSL or cloud required."""
from __future__ import annotations
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
CERT = "ec53113257be0cdfaea89f3ef10d172776bf6021274d4e0c103b9bf63930dd94"

def run(args, *, env=None, capture=False):
    return subprocess.run([str(x) for x in args], check=True, env=env,
                          text=True, stdout=subprocess.PIPE if capture else None).stdout

def hashfile(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()

def extract_packs():
    expected = {}
    for line in (HERE / "packs.sha256").read_text().splitlines():
        digest, path = line.split()
        expected[path] = digest
    actual = {p.relative_to(HERE).as_posix() for p in (HERE / "packs").glob("*.zip")}
    if actual != set(expected):
        raise RuntimeError("Pack list differs from checksummed manifest")
    for name, digest in expected.items():
        if hashfile(HERE / name) != digest:
            raise RuntimeError("Checksum mismatch: " + name)
        print(name + ": OK", flush=True)
    for name in sorted(expected):
        with zipfile.ZipFile(HERE / name) as z:
            for entry in z.infolist():
                dest = (HERE / entry.filename).resolve()
                if not dest.is_relative_to(HERE) or (entry.external_attr >> 16) & 0o170000 == 0o120000:
                    raise RuntimeError("Unsafe pack member: " + entry.filename)
            z.extractall(HERE)

def argfile(path, args):
    # Both Kotlin CLI and Java understand quoted slash-separated paths.
    path.write_text("\n".join('"' + str(a).replace("\\", "/").replace('"', '\\"') + '"' for a in args), encoding="utf-8")

def signing_env(private):
    env = os.environ.copy()
    key = Path(env.get("GRIMOIRE_SIGNING_KEY", private / "Pocket-Grimoire-V3-Private-Signing-Key.jks"))
    if not key.is_file():
        raise RuntimeError("Original signing key unavailable; refusing to create replacement")
    secrets = [("GRIMOIRE_KS_PASS", "ks-pass"), ("GRIMOIRE_KEY_PASS", "key-pass")]
    if any(not env.get(v) for v, _ in secrets):
        with zipfile.ZipFile(private / "Pocket-Grimoire-V3-R3-Source.zip") as z:
            text = z.read("Pocket-Grimoire-V3-Source/build.sh").decode()
        for variable, switch in secrets:
            if not env.get(variable):
                match = re.search(r"--" + switch + r"\s+pass:([^\s]+)", text)
                if not match:
                    raise RuntimeError("Original signing credential not recoverable")
                env[variable] = match.group(1)
    return key, env

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("apk", nargs="?", type=Path, default=HERE / "out" / "Nocturne-Windows.apk")
    p.add_argument("--sdk", type=Path, default=Path(os.environ.get("ANDROID_SDK_ROOT", ROOT / "Development Tools" / "Android SDK")))
    p.add_argument("--kotlin", type=Path, default=ROOT / "Development Tools" / "Kotlin 1.9.24" / "kotlinc")
    p.add_argument("--jdk", type=Path, default=Path(os.environ.get("JAVA_HOME", r"C:\Program Files\Java\jdk-22")))
    p.add_argument("--private-signing", type=Path, default=ROOT / "Dot Source Backup" / "PRIVATE Signing")
    p.add_argument("--preflight", action="store_true", help="verify toolchain, packs, key certificate without compiling")
    p.add_argument("--aapt2", type=Path, help="explicit official Android build-tools aapt2 executable; API platform remains 35")
    p.add_argument("--resume-linked", action="store_true", help="continue after a successful manual resource link; validates APK package/version, all asset bytes and empty compilation directories")
    a = p.parse_args()
    apk = a.apk.resolve()
    sdk = a.sdk.resolve()
    tools = sdk / "build-tools" / "35.0.0"
    android = sdk / "platforms" / "android-35" / "android.jar"
    java, javac, jar, keytool = [a.jdk / "bin" / (x + ".exe") for x in ("java", "javac", "jar", "keytool")]
    aapt = a.aapt2.resolve() if a.aapt2 else tools / "aapt2.exe"
    align = tools / "zipalign.exe"
    d8 = tools / "lib" / "d8.jar"
    signer = tools / "lib" / "apksigner.jar"
    kotlin_cp = str(a.kotlin / "lib" / "*")
    for f in [java,javac,jar,keytool,aapt,align,d8,signer,android,a.kotlin / "lib" / "kotlin-compiler.jar"]:
        if not f.is_file():
            raise RuntimeError("Missing build dependency: " + str(f))
    key, env = signing_env(a.private_signing)
    output = run([keytool,"-list","-v","-keystore",key,"-storepass:env","GRIMOIRE_KS_PASS","-alias","grimoire"], env=env, capture=True)
    if CERT not in output.replace(":", "").lower().replace(" ", ""):
        raise RuntimeError("Original installation signing certificate mismatch")
    print("Original signing identity verified", flush=True)
    run([java,"-version"])
    run([java,"-cp",kotlin_cp,"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-version"])
    extract_packs()
    if a.preflight:
        print("Native Windows build preflight PASS")
        return
    work = HERE / "out" / "work-windows"
    if work.resolve() != work or not work.is_relative_to(HERE / "out"):
        raise RuntimeError("Unexpected build work directory")
    if not a.resume_linked and work.exists():
        shutil.rmtree(work)
    classes, dex, gen, assets = [work / x for x in ("classes", "dex","gen","assets")]
    if a.resume_linked:
        if not all(x.is_dir() for x in (classes,dex,gen,assets)) or any(classes.iterdir()) or any(dex.iterdir()):
            raise RuntimeError("Resume requires an unused linked workspace, never partial compiled classes")
        if not any(gen.rglob("R.java")):
            raise RuntimeError("Missing generated Android resource classes")
    else:
        for directory in (classes,dex,gen):
            directory.mkdir(parents=True)
        shutil.copytree(HERE / "assets", assets)
    allowed_web = {"towns-player/index.html", "towns-player/app.js", "towns-player/style.css", "towns-player/night-audio.js"}
    for f in assets.rglob("*"):
        if f.is_symlink() or (f.is_file() and f.suffix.lower() in {".html",".js",".wasm",".css"} and f.relative_to(assets).as_posix() not in allowed_web):
            raise RuntimeError("Native build cannot contain unexpected web asset: " + str(f))
    unsigned = work / "unsigned.apk"
    res = work / "res.zip"
    print("Resource packager:",run([aapt,"version"],capture=True).strip(),flush=True)
    if a.resume_linked:
        import xml.etree.ElementTree as ET
        if not unsigned.is_file() or not res.is_file():
            raise RuntimeError("Linked resource APK/archive missing")
        manifest=ET.parse(HERE/"AndroidManifest.xml").getroot()
        ns="{http://schemas.android.com/apk/res/android}"
        badging=run([aapt,"dump","badging",unsigned],capture=True)
        for attribute,expected in (("name",manifest.attrib["package"]),("versionCode",manifest.attrib[ns+"versionCode"]),("versionName",manifest.attrib[ns+"versionName"])):
            if f"{attribute}='{expected}'" not in badging.splitlines()[0]:
                raise RuntimeError("Linked manifest does not match source: "+attribute)
        with zipfile.ZipFile(unsigned) as z:
            if z.testzip() is not None or any(x.startswith("classes") and x.endswith(".dex") for x in z.namelist()):
                raise RuntimeError("Linked APK corrupted or contains preexisting DEX")
            expected_assets={f.relative_to(HERE/"assets").as_posix():f for f in (HERE/"assets").rglob("*") if f.is_file()}
            actual_assets={n[len("assets/"):]:n for n in z.namelist() if n.startswith("assets/") and not n.endswith("/")}
            if set(expected_assets)!=set(actual_assets):
                raise RuntimeError("Linked asset inventory does not match source")
            for name,f in expected_assets.items():
                if z.read(actual_assets[name])!=f.read_bytes() or (assets/name).read_bytes()!=f.read_bytes():
                    raise RuntimeError("Linked asset changed: "+name)
        print(f"Reusing verified resource link: {len(expected_assets)} exact assets",flush=True)
    else:
        run([aapt,"compile","--dir",HERE/"res","-o",res])
        run([aapt,"link","-I",android,"--manifest",HERE/"AndroidManifest.xml","--extra-packages","androidx.core:androidx.window:androidx.lifecycle.runtime","-A",assets,"--java",gen,"-o",unsigned,res])
    libs = sorted((HERE / "libs").glob("*.jar"))
    cp = os.pathsep.join(map(str,[android,*libs]))
    sources = sorted(f for base in [HERE/"kotlin",HERE/"src",gen] for f in base.rglob("*") if f.suffix in {".kt",".java"})
    argfile(work/"kotlinc.args", ["-jvm-target","17","-Xjvm-default=all-compatibility","-api-version","1.8","-no-stdlib","-no-reflect","-classpath",cp,"-d",classes,*sources])
    print("Compiling Kotlin", flush=True)
    run([java,"-Xmx2800m","-Xms128m","-cp",kotlin_cp,"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","@"+str(work/"kotlinc.args")])
    print("Compiling Java", flush=True)
    java_sources = sorted(f for base in [HERE/"src",gen] for f in base.rglob("*.java"))
    argfile(work/"javac.args", ["-source","17","-target","17","-classpath",cp+os.pathsep+str(classes),"-d",classes,*java_sources])
    run([javac,"@"+str(work/"javac.args")])
    run([sys.executable,HERE/"qa"/"check-simplex-jni.py",classes,"--javap",a.jdk/"bin"/"javap.exe"])
    jarfile = work/"classes.jar"
    run([jar,"cf",jarfile,"-C",classes,"."])
    print("Generating Android DEX", flush=True)
    run([java,"-Xmx2800m","-cp",d8,"com.android.tools.r8.D8","--min-api","26","--lib",android,"--output",dex,jarfile,*libs])
    with zipfile.ZipFile(unsigned,"a",compression=zipfile.ZIP_STORED) as z:
        for f in sorted(dex.glob("classes*.dex")):
            z.write(f,f.name)
        runtime = HERE/"runtime-resources"
        for f in sorted((runtime/"META-INF/services").rglob("*")):
            if f.is_file(): z.write(f,f.relative_to(runtime).as_posix())
        if os.environ.get("NOCTURNE_INCLUDE_SOCIAL_NATIVE") == "1":
            for f in sorted((HERE/"lib").rglob("*.so")):
                z.write(f,f.relative_to(HERE).as_posix(),compress_type=zipfile.ZIP_DEFLATED)
    aligned = work/"aligned.apk"
    run([align,"-f","-p","4",unsigned,aligned])
    apk.parent.mkdir(parents=True,exist_ok=True)
    run([java,"-jar",signer,"sign","--ks",key,"--ks-key-alias","grimoire","--ks-pass","env:GRIMOIRE_KS_PASS","--key-pass","env:GRIMOIRE_KEY_PASS","--out",apk,aligned],env=env)
    cert = run([java,"-jar",signer,"verify","--verbose","--print-certs",apk],capture=True)
    if CERT not in cert.lower().replace(":", ""):
        raise RuntimeError("APK signing certificate mismatch")
    print(cert)
    print(f"{hashfile(apk)}  {apk}")
    print(f"APK size: {apk.stat().st_size:,} bytes")

if __name__ == "__main__":
    main()
