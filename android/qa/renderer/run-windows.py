#!/usr/bin/env python3
"""Run existing native Android UI regression tests on Windows using the pinned
Robolectric runtime. All downloaded libraries and generated evidence remain
outside the source checkout or under android/out, never in Git."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time

HERE=Path(__file__).resolve().parent
APP=HERE.parents[1]
TOOLS=APP.parent.parent/"Development Tools"
JAVA=Path(os.environ.get("JAVA_HOME",r"C:\Program Files\Java\jdk-22"))/"bin"
SDK=Path(os.environ.get("ANDROID_SDK_ROOT",TOOLS/"Android SDK"))
CACHE=TOOLS/"Renderer"
CENTRAL="https://repo.maven.apache.org/maven2"

def run(args, **kwargs):
    subprocess.run([str(a) for a in args],check=True,**kwargs)

def verify(path,expected):
    with path.open("rb") as f: actual=hashlib.file_digest(f,"sha256").hexdigest()
    if actual!=expected: raise SystemExit(f"Checksum mismatch: {path.name}")

def bootstrap(sdk):
    CACHE.mkdir(parents=True,exist_ok=True)
    runtime=CACHE/"android-runtime"
    runtime.mkdir(exist_ok=True)
    checks=dict((file,sha) for sha,file in (line.split() for line in (HERE/"runtime.sha256").read_text().splitlines() if line.strip()))
    version={34:"14-robolectric-10818077-i7",35:"15-robolectric-12650502-i7"}[sdk]
    name=f"android-all-instrumented-{version}.jar"
    destination=runtime/name
    if not destination.is_file():
        part=destination.with_suffix(".jar.part")
        run(["curl.exe","-fLsS","--retry","2",f"{CENTRAL}/org/robolectric/android-all-instrumented/{version}/{name}","-o",part])
        part.replace(destination)
    verify(destination,checks["android-runtime/"+name])
    if not (CACHE/"classpath.txt").is_file():
        shutil.copyfile(HERE/"resolve.py",CACHE/"resolve.py")
        run([sys.executable,CACHE/"resolve.py"])
    verify(CACHE/"deps/org.robolectric.nativeruntime-dist-compat-1.0.16.jar",checks["deps/org.robolectric.nativeruntime-dist-compat-1.0.16.jar"])
    return destination

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tests",nargs="*",help="Java QA source base names")
    parser.add_argument("--sdk",type=int,choices=[34,35],default=34)
    parser.add_argument("--overlay",type=Path,action="append",default=[],help="Optional freshly compiled classes under android/out; precede the baseline classes")
    parser.add_argument("--bootstrap",action="store_true",help="Resolve dependencies without executing a test")
    args=parser.parse_args()
    # Native package loading also consults Android 15 even for API 34 tests.
    runtime34=bootstrap(34);runtime35=bootstrap(35)
    android_runtime=runtime34 if args.sdk==34 else runtime35
    if args.bootstrap:return
    if not args.tests:parser.error("Specify one or more QA test source names")
    build=APP/"out/work-windows"
    classes=build/"classes"
    overlays=[p.resolve() for p in args.overlay]
    if any(not p.is_dir() or not p.is_relative_to((APP/"out").resolve()) for p in overlays):
        raise SystemExit("Class overlay must exist within android/out")
    apk=build/"aligned.apk"
    android=SDK/"platforms/android-35/android.jar"
    if not classes.is_dir() or not apk.is_file() or not android.is_file():
        raise SystemExit("Build app first using android/build-windows.py")
    stamp=time.strftime("%Y%m%d-%H%M%S")+"-"+str(os.getpid())
    out=APP/"out"/"native-tests"/stamp
    test_classes=out/"classes"
    for d in (test_classes,out/"tmp",out/"screens"):d.mkdir(parents=True,exist_ok=True)
    lib=[*sorted((APP/"libs").glob("*.jar"))]
    # The old resolver separates entries with ':' even on Windows. Extract names
    # in their original order, then rebuild using this platform's separator.
    names=re.findall(r"[^\\/:]+\.jar",(CACHE/"classpath.txt").read_text())
    deps=[CACHE/"deps"/n for n in names]
    if not deps or not all(p.is_file() for p in deps):raise SystemExit("Renderer dependency classpath missing")
    cp=lambda items: os.pathsep.join(str(p) for p in items)
    sources=[]
    names=[]
    for test in args.tests:
        path=APP/"qa"/(Path(test).stem+".java")
        if not path.is_file():raise SystemExit("Missing QA file "+str(path))
        sources.append(path)
        match=re.search(r"^package\s+([\w.]+);",path.read_text(encoding="utf8"),re.M)
        names.append((match.group(1)+"." if match else "")+path.stem)
    run([JAVA/"javac.exe","-source","17","-target","17","-classpath",cp([android,*overlays,classes,*deps,*lib]),"-d",test_classes,*sources])
    config=test_classes/"com/android/tools/test_config.properties"
    config.parent.mkdir(parents=True,exist_ok=True)
    config.write_text("\n".join([
        "android_merged_manifest="+(APP/"AndroidManifest.xml").as_posix(),
        "android_merged_resources="+(APP/"res").as_posix(),
        "android_merged_assets="+(APP/"assets").as_posix(),
        "android_resource_apk="+apk.as_posix(),
        "android_custom_package=com.pocketgrimoire.nativegrimoire",""
    ]))
    command=[JAVA/"java.exe","-Xmx1800m","-Xms128m",f"-Djava.io.tmpdir={out/'tmp'}","-Drobolectric.offline=true",f"-Drobolectric.dependency.dir={CACHE/'android-runtime'}","-Drobolectric.resourcesMode=binary",f"-Dprobe.output={out/'screens'}","-cp",cp([test_classes,*overlays,classes,*deps,*lib,android_runtime]),"org.junit.runner.JUnitCore",*names]
    print(f"Evidence: {out}",flush=True)
    with (out/"result.log").open("w",encoding="utf8") as log:
        with subprocess.Popen([str(a) for a in command],cwd=APP,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,encoding="utf8",errors="replace") as proc:
            for line in proc.stdout:
                print(line,end="",flush=True);log.write(line);log.flush()
            sys.exit(proc.wait())

if __name__=="__main__":main()
