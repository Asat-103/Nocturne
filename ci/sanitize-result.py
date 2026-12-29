#!/usr/bin/env python3
"""Only allowlisted aggregate fixture outcomes are retained; no profiles, links, IDs or raw native logs."""
import json, os, pathlib
work = pathlib.Path(os.environ["CI_WORK"])
out = pathlib.Path("ci-results")
out.mkdir(exist_ok=True)
raw = work / "evidence" / "FINAL.json"
try:
    doc = json.loads(raw.read_text())
except (OSError, ValueError):
    doc = {}
games = doc.get("games", doc.get("completed", []))
games = games if isinstance(games, list) else []
def asint(value):
    return value if type(value) is int and 0 <= value <= 100000000 else 0
safe = {"passed": doc.get("passed") is True, "checks": asint(doc.get("checks", 0)), "completed_games": [], "scope": "Official desktop JNI, production Java model/transport, isolated synthetic localhost SMP; not Android handset or Internet/cellular."}
for row in games if isinstance(games, list) else []:
    if not isinstance(row, dict):
        continue
    safe["completed_games"].append({
        "number": asint(row.get("number", 0)),
        "completed": row.get("completed") is True,
        "players": asint(row.get("players", 0)),
        "result": row.get("result") if row.get("result") in {"GOOD", "EVIL"} else None,
        "explicitGrimReveal": row.get("explicitGrimReveal") is True,
        "roleViews": asint(row.get("roleViews", 0)),
        "maximumTapToReceiptMs": asint(row.get("maximumTapToReceiptMs", 0)),
        "contestedSlotOneWinner": row.get("contestedSlotOneWinner") is True,
        "simultaneousInitialRequests": asint(row.get("simultaneousInitialRequests", 0)),
        "simultaneousTimedRoleViews": asint(row.get("simultaneousTimedRoleViews", 0)),
        "restartedGuestNoReplay": row.get("restartedGuestNoReplay") is True,
        "archivePeers": asint(row.get("archivePeers", 0)),
    })
if type(doc.get("guardProcesses")) is int:
    safe["guardProcesses"] = doc["guardProcesses"]
# Only synthetic group distinction count, not names/IDs or actual game records.
safe["distinct_towns"] = len({r.get("actualTownName") for r in games if isinstance(r, dict) and r.get("completed") is True and isinstance(r.get("actualTownName"), str)})
safe["passed"] = safe["passed"] and len(safe["completed_games"]) == 3 and safe["distinct_towns"] == 2 and all(r["completed"] and r["roleViews"] == 5 and r["contestedSlotOneWinner"] and r["restartedGuestNoReplay"] and 0 < r["maximumTapToReceiptMs"] <= 7000 for r in safe["completed_games"]) and any(r["simultaneousInitialRequests"] == 5 and r["simultaneousTimedRoleViews"] == 4 for r in safe["completed_games"])
(out / "summary.json").write_text(json.dumps(safe, indent=2) + "\n")
summary = os.getenv("GITHUB_STEP_SUMMARY")
if summary:
    with open(summary, "a", encoding="utf-8") as f:
        f.write("# Native Towns benchmark\n\n")
        f.write(f"**{'PASS' if safe['passed'] else 'NOT PASSED'}**: {len(safe['completed_games'])}/3 games, {safe['distinct_towns']}/2 towns, {safe['checks']} checks.\n\n")
        for g in safe["completed_games"]:
            f.write(f"- Game {g['number']}: {g['roleViews']}/5 private role views, max {g['maximumTapToReceiptMs']} ms.\n")
        f.write("\n" + safe["scope"] + "\n")
raise SystemExit(0 if safe["passed"] else 1)
