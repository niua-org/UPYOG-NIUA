#!/usr/bin/env python3
import json
import os
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SONAR_JSON = Path(
    "/home/ubuntu/.cursor/projects/agent-repos-Keshav-personal-UPYOG-NIUA/uploads/egov-workflow-v2_78f8.json"
)

data = json.loads(SONAR_JSON.read_text(encoding="utf-8"))
open_issues = []
for issue in data["issues"]:
    rel = issue["file"]
    path = ROOT / rel
    if not path.exists():
        continue
    line = issue.get("line")
    if line is None:
        open_issues.append(issue)
        continue
    lines = path.read_text(encoding="utf-8").splitlines()
    if line <= len(lines):
        open_issues.append(issue)

print("Open (heuristic):", len(open_issues), "of", data["total_issues"])