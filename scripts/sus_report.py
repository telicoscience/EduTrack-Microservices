#!/usr/bin/env python3
"""
EduTrack Usability Metrics & System Usability Scale (SUS) Aggregator (#98 / #103).

Processes anonymized JSON session logs collected during moderated human usability
sessions using strictly synthetic school fixtures.

Guardrails:
- Never fabricates or extrapolates results when N = 0.
- Uses the canonical Brooke (1996) SUS formula (odd items: x - 1; even items: 5 - x; sum * 2.5).
- Warns and aborts if a session log contains apparent real PII (CPF or email address)
  in participant identifiers.
"""

from __future__ import annotations

import argparse
import json
import re
import statistics
import sys
from pathlib import Path
from typing import Any

CPF_RE = re.compile(r"\b\d{3}\.?\d{3}\.?\d{3}-?\d{2}\b")
EMAIL_RE = re.compile(r"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b")


def compute_sus_score(answers: list[int]) -> float:
    """Compute Brooke (1996) SUS score (0.0 to 100.0) from 10 Likert answers (1..5)."""
    if len(answers) != 10:
        raise ValueError(f"SUS requires exactly 10 responses, got {len(answers)}.")
    total = 0
    for idx, raw in enumerate(answers, start=1):
        if not isinstance(raw, int) or isinstance(raw, bool) or raw < 1 or raw > 5:
            raise ValueError(f"SUS item {idx} must be an integer between 1 and 5, got {raw!r}.")
        total += (raw - 1) if idx % 2 == 1 else (5 - raw)
    return round(total * 2.5, 2)


def validate_no_pii(sessions: list[dict[str, Any]]) -> None:
    """Reject accidental PII in anonymized participant metadata."""
    for idx, session in enumerate(sessions, start=1):
        pid = str(session.get("participantId", ""))
        if CPF_RE.search(pid) or EMAIL_RE.search(pid):
            raise ValueError(
                f"Session #{idx} participantId {pid!r} resembles real PII (CPF/email). "
                "Use an anonymized code such as 'T01', 'M01', 'G01', or 'S01'."
            )


def aggregate_sessions(sessions: list[dict[str, Any]]) -> dict[str, Any]:
    """Aggregate task metrics and SUS scores from real moderated session records."""
    validate_no_pii(sessions)
    n = len(sessions)
    if n == 0:
        return {
            "participantCount": 0,
            "roles": {},
            "sus": None,
            "tasks": {},
            "note": "No empirical human sessions recorded yet (N = 0).",
        }

    roles: dict[str, int] = {}
    sus_scores: list[float] = []
    task_buckets: dict[str, dict[str, Any]] = {}

    for session in sessions:
        role = str(session.get("role", "UNKNOWN")).upper()
        roles[role] = roles.get(role, 0) + 1

        if "susAnswers" in session and session["susAnswers"] is not None:
            sus_scores.append(compute_sus_score(session["susAnswers"]))

        for task in session.get("tasks", []):
            task_id = str(task["taskId"])
            bucket = task_buckets.setdefault(
                task_id,
                {
                    "taskId": task_id,
                    "title": task.get("title", task_id),
                    "attempts": 0,
                    "completed": 0,
                    "seconds": [],
                    "errors": 0,
                    "unnecessaryInteractions": 0,
                    "helpRequests": 0,
                },
            )
            bucket["attempts"] += 1
            if task.get("completed"):
                bucket["completed"] += 1
            if task.get("durationSeconds") is not None:
                bucket["seconds"].append(float(task["durationSeconds"]))
            bucket["errors"] += int(task.get("errors", 0))
            bucket["unnecessaryInteractions"] += int(task.get("unnecessaryInteractions", 0))
            bucket["helpRequests"] += int(task.get("helpRequests", 0))

    tasks_summary = {}
    for task_id, b in sorted(task_buckets.items()):
        secs = b["seconds"]
        tasks_summary[task_id] = {
            "title": b["title"],
            "attempts": b["attempts"],
            "completed": b["completed"],
            "completionRatePct": round((b["completed"] / b["attempts"]) * 100.0, 1) if b["attempts"] else 0.0,
            "medianSeconds": round(statistics.median(secs), 1) if secs else None,
            "minSeconds": round(min(secs), 1) if secs else None,
            "maxSeconds": round(max(secs), 1) if secs else None,
            "totalErrors": b["errors"],
            "totalUnnecessaryInteractions": b["unnecessaryInteractions"],
            "totalHelpRequests": b["helpRequests"],
        }

    sus_summary = None
    if sus_scores:
        sus_summary = {
            "responses": len(sus_scores),
            "mean": round(statistics.mean(sus_scores), 2),
            "median": round(statistics.median(sus_scores), 2),
            "min": round(min(sus_scores), 2),
            "max": round(max(sus_scores), 2),
            "formativeCaveat": (
                "Small sample (N < 10): treat as formative usability evidence, not statistical generalization."
                if len(sus_scores) < 10
                else "Sample size >= 10."
            ),
        }

    return {
        "participantCount": n,
        "roles": roles,
        "sus": sus_summary,
        "tasks": tasks_summary,
    }


def render_markdown(summary: dict[str, Any]) -> str:
    n = summary["participantCount"]
    lines = [f"### Empirical Usability Summary (N = {n})", ""]
    if n == 0:
        lines.append("> No empirical human usability sessions have been recorded yet (`N = 0`).")
        return "\n".join(lines)

    role_str = ", ".join(f"{k}: {v}" for k, v in sorted(summary["roles"].items()))
    lines.append(f"- **Participants (`N`):** {n} ({role_str})")
    sus = summary.get("sus")
    if sus:
        lines.append(
            f"- **SUS (Brooke 1996, n={sus['responses']}):** mean **{sus['mean']}** | "
            f"median **{sus['median']}** | range **{sus['min']}–{sus['max']}** — _{sus['formativeCaveat']}_"
        )
    else:
        lines.append("- **SUS:** Not collected in these sessions.")

    lines.extend(
        [
            "",
            "| Task | Attempts | Completion | Median Time (s) | Range (s) | Errors | Unnecessary Clicks | Help Requests |",
            "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |",
        ]
    )
    for task_id, t in summary["tasks"].items():
        med = f"{t['medianSeconds']}" if t["medianSeconds"] is not None else "—"
        rng = f"{t['minSeconds']}–{t['maxSeconds']}" if t["minSeconds"] is not None else "—"
        lines.append(
            f"| `{task_id}` {t['title']} | {t['attempts']} | {t['completed']}/{t['attempts']} ({t['completionRatePct']}%) | "
            f"{med} | {rng} | {t['totalErrors']} | {t['totalUnnecessaryInteractions']} | {t['totalHelpRequests']} |"
        )
    return "\n".join(lines)


def run_self_test() -> int:
    assert compute_sus_score([5, 1, 5, 1, 5, 1, 5, 1, 5, 1]) == 100.0
    assert compute_sus_score([1, 5, 1, 5, 1, 5, 1, 5, 1, 5]) == 0.0
    assert compute_sus_score([3] * 10) == 50.0
    assert compute_sus_score([4, 2, 4, 2, 4, 2, 4, 2, 4, 2]) == 75.0

    empty = aggregate_sessions([])
    assert empty["participantCount"] == 0
    assert empty["sus"] is None

    try:
        aggregate_sessions([{"participantId": "123.456.789-00", "role": "TEACHER", "tasks": []}])
        raise AssertionError("Expected PII guardrail to reject CPF participantId")
    except ValueError:
        pass

    sample = aggregate_sessions(
        [
            {
                "participantId": "T01",
                "role": "TEACHER",
                "susAnswers": [4, 2, 5, 2, 4, 2, 4, 1, 4, 2],
                "tasks": [
                    {
                        "taskId": "T-ATT",
                        "title": "Daily attendance (30 students)",
                        "completed": True,
                        "durationSeconds": 38,
                        "errors": 0,
                        "unnecessaryInteractions": 1,
                        "helpRequests": 0,
                    }
                ],
            }
        ]
    )
    assert sample["participantCount"] == 1
    assert sample["sus"]["mean"] == 80.0
    assert sample["tasks"]["T-ATT"]["completionRatePct"] == 100.0
    assert "N = 1" in render_markdown(sample)
    print("OK: sus_report.py self-tests passed (Brooke 1996 SUS, N=0 guard, PII guardrail).")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Aggregate anonymized EduTrack usability sessions and SUS scores.")
    parser.add_argument("--input", type=Path, help="Path to JSON file containing an array of anonymized sessions.")
    parser.add_argument("--json", action="store_true", help="Emit JSON instead of Markdown.")
    parser.add_argument("--self-test", action="store_true", help="Run built-in unit verification checks.")
    args = parser.parse_args()

    if args.self_test:
        return run_self_test()

    if not args.input:
        parser.error("Provide --input <sessions.json> or --self-test.")

    data = json.loads(args.input.read_text(encoding="utf-8"))
    if not isinstance(data, list):
        raise SystemExit("Error: input JSON must be a list of anonymized session objects.")
    summary = aggregate_sessions(data)
    if args.json:
        print(json.dumps(summary, indent=2, ensure_ascii=False))
    else:
        print(render_markdown(summary))
    return 0


if __name__ == "__main__":
    sys.exit(main())
