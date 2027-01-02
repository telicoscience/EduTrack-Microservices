#!/usr/bin/env python3
"""
Deterministic pilot session metrics aggregator (Task 34.4 — #123).
Refuses N=0 fabrication and rejects raw PII fields (cpf, email, fullName, phone).
"""

import json
import statistics
import sys

FORBIDDEN_PII_KEYS = {"cpf", "email", "fullname", "full_name", "phone", "address", "studentname"}


def aggregate_sessions(sessions):
    if not isinstance(sessions, list) or len(sessions) == 0:
        raise ValueError("Cannot compute pilot metrics with N=0 sessions; never fabricate empirical results.")

    for idx, row in enumerate(sessions):
        if not isinstance(row, dict):
            raise ValueError(f"Session row {idx} must be a JSON object")
        lower_keys = {k.lower() for k in row.keys()}
        leaked = lower_keys & FORBIDDEN_PII_KEYS
        if leaked:
            raise ValueError(f"PII field(s) forbidden in pilot telemetry logs: {sorted(leaked)}")

    by_task = {}
    for row in sessions:
        task = row.get("task", "unknown")
        by_task.setdefault(task, []).append(row)

    summary = {"sampleSize": len(sessions), "tasks": {}}
    for task, rows in sorted(by_task.items()):
        completed = sum(1 for r in rows if r.get("completed") is True)
        durations = [float(r["durationSeconds"]) for r in rows if r.get("durationSeconds") is not None]
        summary["tasks"][task] = {
            "attempts": len(rows),
            "completionRatePct": round((completed / len(rows)) * 100.0, 2),
            "medianDurationSeconds": round(statistics.median(durations), 2) if durations else None,
        }
    return summary


def self_test():
    # 1. N=0 must fail
    try:
        aggregate_sessions([])
        raise AssertionError("Expected ValueError for N=0")
    except ValueError:
        pass

    # 2. Raw PII key must fail
    try:
        aggregate_sessions([{"participantCode": "P-01", "cpf": "00000000000", "task": "attendance", "completed": True}])
        raise AssertionError("Expected ValueError for PII key")
    except ValueError:
        pass

    # 3. Valid anonymized synthetic fixture aggregates cleanly
    result = aggregate_sessions([
        {"participantCode": "P-01", "role": "TEACHER", "task": "attendance", "completed": True, "durationSeconds": 48},
        {"participantCode": "P-02", "role": "TEACHER", "task": "attendance", "completed": True, "durationSeconds": 62},
        {"participantCode": "P-03", "role": "TEACHER", "task": "gradebook", "completed": False, "durationSeconds": 190},
    ])
    assert result["sampleSize"] == 3
    assert result["tasks"]["attendance"]["completionRatePct"] == 100.0
    assert result["tasks"]["attendance"]["medianDurationSeconds"] == 55.0
    assert result["tasks"]["gradebook"]["completionRatePct"] == 0.0
    print("OK: pilot_metrics_report self-test passed (N=0 guard, PII block, aggregation verified)")


def main(argv):
    if "--self-test" in argv:
        self_test()
        return
    if len(argv) < 2:
        print("Usage: pilot_metrics_report.py [--self-test | <anonymized-sessions.json>]")
        sys.exit(2)
    with open(argv[1], "r", encoding="utf-8") as fh:
        data = json.load(fh)
    print(json.dumps(aggregate_sessions(data), indent=2))


if __name__ == "__main__":
    main(sys.argv)
