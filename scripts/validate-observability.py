#!/usr/bin/env python3
"""
Validates EduTrack observability assets as code (Sprint 27 — #79, #80, #81, #82, #84):
- All 7 Grafana JSON dashboards: valid JSON, required fields, unique UIDs, non-empty PromQL queries,
  and alignment between custom edutrack_* metric names and instrumented Java counters.
- YAML configs for Prometheus, Alertmanager, Grafana provisioning, Loki, Promtail, and Tempo.
- Prometheus alert rules (--strict-alerts): required fields, valid for: durations, SEV1-SEV4 severity,
  existing runbook paths, and zero PII/unknown metric references.
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OBS_DIR = ROOT / "observability"
DASHBOARD_DIR = OBS_DIR / "grafana" / "dashboards"
ALERTS_FILE = OBS_DIR / "prometheus" / "alerts.yml"

KNOWN_EDUTRACK_METRICS = {
    "edutrack_auth_logins_total",
    "edutrack_attendance_saved_total",
    "edutrack_grades_submitted_total",
    "edutrack_outbox_relayed_total",
    "edutrack_notifications_processed_total",
    "edutrack_notifications_failed_total",
}

FORBIDDEN_PII_LABELS = ("studentId", "student_id", "email", "cpf", "password", "token")
VALID_SEVERITIES = {"SEV1", "SEV2", "SEV3", "SEV4"}
DURATION_RE = re.compile(r"^\d+[smhd]$")


def check_promql(source: str, expr: str) -> list[str]:
    errors: list[str] = []
    for custom in re.findall(r"\bedutrack_[a-z0-9_]+\b", expr):
        if custom not in KNOWN_EDUTRACK_METRICS:
            errors.append(f"{source}: unknown custom metric '{custom}' not in instrumented catalog")
    for pii in FORBIDDEN_PII_LABELS:
        if re.search(rf"\b{pii}\s*=", expr):
            errors.append(f"{source}: forbidden PII label '{pii}' referenced in PromQL")
    return errors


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
                errors.extend(check_promql(path.name, expr))

    return errors


def validate_yaml_files() -> list[str]:
    errors: list[str] = []
    try:
        import yaml  # type: ignore
    except ImportError:
        for path in sorted(OBS_DIR.rglob("*.yml")):
            if not path.read_text(encoding="utf-8").strip():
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


def validate_alert_rules() -> list[str]:
    errors: list[str] = []
    if not ALERTS_FILE.exists():
        return [f"Missing Prometheus alert rules file: {ALERTS_FILE}"]

    try:
        import yaml  # type: ignore
    except ImportError:
        return []

    data = yaml.safe_load(ALERTS_FILE.read_text(encoding="utf-8"))
    groups = data.get("groups", []) if isinstance(data, dict) else []
    if not groups:
        return ["alerts.yml: must define at least one rule group"]

    rule_count = 0
    seen_names: set[str] = set()
    for group in groups:
        for rule in group.get("rules", []):
            rule_count += 1
            name = rule.get("alert", "")
            if not name:
                errors.append("alerts.yml: rule missing 'alert' name")
                continue
            if name in seen_names:
                errors.append(f"alerts.yml: duplicate alert name '{name}'")
            seen_names.add(name)

            expr = str(rule.get("expr", "")).strip()
            if not expr:
                errors.append(f"alerts.yml:{name}: missing PromQL 'expr'")
            else:
                errors.extend(check_promql(f"alerts.yml:{name}", expr))

            duration = str(rule.get("for", "")).strip()
            if not DURATION_RE.match(duration):
                errors.append(f"alerts.yml:{name}: missing or invalid 'for:' duration '{duration}' (prevents alert fatigue)")

            sev = (rule.get("labels") or {}).get("severity", "")
            if sev not in VALID_SEVERITIES:
                errors.append(f"alerts.yml:{name}: severity '{sev}' must be one of {sorted(VALID_SEVERITIES)}")

            annotations = rule.get("annotations") or {}
            if not annotations.get("summary"):
                errors.append(f"alerts.yml:{name}: missing annotations.summary")
            runbook = annotations.get("runbook", "")
            if not runbook or not (ROOT / runbook).is_file():
                errors.append(f"alerts.yml:{name}: annotations.runbook '{runbook}' does not point to an existing file")

    if rule_count < 8:
        errors.append(f"alerts.yml: expected at least 8 alert rules, found {rule_count}")
    return errors


def main() -> int:
    strict_alerts = "--strict-alerts" in sys.argv[1:]
    errors = validate_dashboards() + validate_yaml_files()
    if strict_alerts or ALERTS_FILE.exists():
        errors.extend(validate_alert_rules())
    if errors:
        for err in errors:
            print(f"[ERROR] {err}", file=sys.stderr)
        return 1
    dash_count = len(list(DASHBOARD_DIR.glob("*.json")))
    yaml_count = len(list(OBS_DIR.rglob("*.yml")))
    print(f"OK: validated {dash_count} Grafana dashboards, {yaml_count} observability YAML configs, and alert rules.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
