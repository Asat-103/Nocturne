"""Measure native production source bytes, not file count or generated assets."""
from pathlib import Path
import sys

root = Path(__file__).resolve().parents[1]
def size(p):
    return len(p.read_bytes().replace(b"\r\n", b"\n"))

kt = sum(size(p) for p in (root / "kotlin").rglob("*.kt"))
java = sum(size(p) for p in (root / "src").rglob("*.java"))
generated = sum(size(p) for p in (root / "kotlin").rglob("LogoProfilePayload.kt"))
raw = 100 * kt / (kt + java)
human = 100 * (kt - generated) / (kt + java - generated)
print(f"Kotlin: {kt:,} B; Java: {java:,} B; generated Kotlin profile: {generated:,} B")
print(f"Production Kotlin: {raw:.3f}% (excluding generated profile: {human:.3f}%)")
if "--require-95" in sys.argv and min(raw, human) < 95:
    raise SystemExit("Production Kotlin ratio below 95%")

if "--require-100" in sys.argv and java:
    raise SystemExit("Handwritten Java remains in Android production source")
