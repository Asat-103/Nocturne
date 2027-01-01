"""Inspect JNI declarations without initializing the Android-only native library."""
import argparse
import re
import subprocess

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("classpath")
parser.add_argument("--javap", default="javap")
args = parser.parse_args()
abi = subprocess.check_output(
    [args.javap, "-classpath", args.classpath, "-p", "-c", "-s",
     "chat.simplex.common.platform.CoreKt"], text=True
)
expected = {
    "initHS": "()V",
    "chatValidName": "(Ljava/lang/String;)Ljava/lang/String;",
    "chatMigrateInit": "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)[Ljava/lang/Object;",
    "chatSendCmdRetry": "(JLjava/lang/String;I)Ljava/lang/String;",
    "chatRecvMsgWait": "(JI)Ljava/lang/String;",
    "chatCloseStore": "(J)Ljava/lang/String;",
}
actual = dict(re.findall(
    r"public static (?:final )?native \S+ (\w+)\([^\n]*\);\s+descriptor: (\S+)", abi
))
if actual != expected:
    raise SystemExit(f"JNI descriptors differ: {actual!r}")
if abi.count("java/lang/System.loadLibrary:") != 1:
    raise SystemExit("Native library must load exactly once")
initializer = abi.split("static {};", 1)
if len(initializer) != 2 or "String app-lib" not in initializer[1] or "java/lang/System.loadLibrary:" not in initializer[1]:
    raise SystemExit("app-lib must load during class initialization")
print("PASS: all six static SimpleX JNI declarations and app-lib initialization")
