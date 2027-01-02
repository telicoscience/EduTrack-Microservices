#!/usr/bin/env python3
"""
Validates EduTrack observability assets as code (Sprint 27 — #79, #80, #81, #82, #84):
- All 7 Grafana JSON dashboards: valid JSON, required fields, unique UIDs, non-empty PromQL queries,
  and alignment between custom edutrack_* metric names and instrumented Java counters.
- YAML configs for Prometheus, Alertmanager, Grafana provisioning, Loki, Promtail, and Tempo.
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OBS_DIR = ROOT / "observability"
DASHBOARD_DIR = OBS_DIR / "grafana" / "dashboards"

KNOWN_EDUTRACK_METRICS = {
    "edutrack_auth_logins_total",
    "edutrack_attendance_saved_total",
    "edutrack_grades_submitted_total",
    "edutrack_outbox_relayed_total",
    "edutrack_notifications_processed_total",
    "edutrack_notifications_failed_total",
}

FORBIDDEN_PII_LABELS = ("studentId", "student_id", "email", "cpf", "password", "token")


def validate_dashboards() -> list[str]:
    errors: list[str] = []
    files = sorted(DASHBOARD_DIR.glob("*.json"))
    if len(files) < 7:
        errors.append(f"Expected at least 7 Grafana dashboards in {DASHBOARD_DIR}, found {len(files)}")
        return errors

    uids: set[str] = set()
    for path in files:
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as exc:
            errors.append(f"{path.name}: invalid JSON ({exc})")
            continue

        for key in ("uid", "title", "schemaVersion", "panels"):
            if key not in data:
                errors.append(f"{path.name}: missing required top-level key '{key}'")

        uid = data.get("uid")
        if uid in uids:
            errors.append(f"{path.name}: duplicate dashboard uid '{uid}'")
        uids.add(uid)

        panels = data.get("panels", [])
        if not isinstance(panels, list) or not panels:
            errors.append(f"{path.name}: must define at least one panel")
            continue

        for panel in panels:
            targets = panel.get("targets", [])
            if not targets:
                errors.append(f"{path.name}: panel '{panel.get('title')}' has no targets")
                continue
            for target in targets:
                expr = target.get("expr", "").strip()
                if not expr:
                    errors.append(f"{path.name}: panel '{panel.get('title')}' has empty PromQL expr")
                    continue
                for custom in re.findall(r"\bedutrack_[a-z0-9_]+\b", expr):
                    if custom not in KNOWN_EDUTRACK_METRICS:
                        errors.append(
                            f"{path.name}: unknown custom metric '{custom}' not in instrumented catalog"
                        )
                for pii in FORBIDDEN_PII_LABELS:
                    if re.search(rf"\b{pii}\s*=", expr):
                        errors.append(f"{path.name}: forbidden PII label '{pii}' referenced in PromQL")

    return errors


def validate_yaml_files() -> list[str]:
    errors: list[str] = []
    try:
        import yaml  # type: ignore
    except ImportError:
        # Fallback basic non-empty check if PyYAML is unavailable
        for path in sorted(OBS_DIR.rglob("*.yml")):
            text = path.read_text(encoding="utf-8").strip()
            if not text:
                errors.append(f"{path.relative_to(ROOT)}: empty YAML file")
        return errors

    for path in sorted(OBS_DIR.rglob("*.yml")):
        try:
            parsed = yaml.safe_load(path.read_text(encoding="utf-8"))
            if parsed is None:
                errors.append(f"{path.relative_to(ROOT)}: YAML parsed as empty")
        except Exception as exc:  # noqa: BLE001
            errors.append(f"{path.relative_to(ROOT)}: invalid YAML ({exc})")
    return errors


def main() -> int:
    errors = validate_dashboards() + validate_yaml_files()
    if errors:
        for err in errors:
            print(f"[ERROR] {err}", file=sys.stderr)
        return 1
    dash_count = len(list(DASHBOARD_DIR.glob("*.json")))
    yaml_count = len(list(OBS_DIR.rglob("*.yml")))
    print(f"OK: validated {dash_count} Grafana dashboards and {yaml_count} observability YAML configs.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
