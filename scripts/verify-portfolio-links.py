#!/usr/bin/env python3
"""Verify markdown links, image paths, and backticked repo paths in portfolio docs.

Exit code 0 when all checked links/paths resolve cleanly and zero secret patterns appear.
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

MD_LINK_RE = re.compile(r"!?\[[^\]]*\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)")
HTML_SRC_RE = re.compile(r"""(?:src|href)=["']([^"']+)["']""")
BACKTICK_PATH_RE = re.compile(
    r"`((?:[a-zA-Z0-9_.-]+/)+[a-zA-Z0-9_.*-]+(?:/[a-zA-Z0-9_.*-]+)*)`"
)

SECRET_PATTERNS = [
    re.compile(r"AKIA[0-9A-Z]{16}"),
    re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----"),
    re.compile(r"ghp_[A-Za-z0-9]{36}"),
    re.compile(r"APP_JWT_SECRET=[A-Za-z0-9+/=]{24,}"),
]

KNOWN_REPO_PREFIXES = (
    "identity-service/",
    "student-service/",
    "classroom-service/",
    "activity-service/",
    "grade-service/",
    "notification-service/",
    "api-gateway/",
    "frontend/",
    "mobile/",
    "docs/",
    "infra/",
    "observability/",
    "perf/",
    "scripts/",
    "deploy/",
    "screenshot/",
    ".github/",
)


def strip_code_blocks(text: str) -> str:
    return re.sub(r"```.*?```", "", text, flags=re.DOTALL)


def resolve_local_target(doc_path: Path, raw_target: str) -> Path | None:
    target = raw_target.strip()
    if not target or target.startswith(("#", "http://", "https://", "mailto:")):
        return None
    target = target.split("#", 1)[0].split("?", 1)[0]
    if not target:
        return None
    if target.startswith("/"):
        return ROOT / target.lstrip("/")
    return (doc_path.parent / target).resolve()


def verify_doc(doc_path: Path, check_backticks: bool = False) -> list[str]:
    errors: list[str] = []
    if not doc_path.exists():
        return [f"Missing target document: {doc_path.relative_to(ROOT)}"]

    raw_text = doc_path.read_text(encoding="utf-8")
    rel_doc = doc_path.relative_to(ROOT)

    for pattern in SECRET_PATTERNS:
        if pattern.search(raw_text):
            errors.append(f"{rel_doc}: matched forbidden secret pattern {pattern.pattern!r}")

    text_without_fences = strip_code_blocks(raw_text)

    for match in MD_LINK_RE.finditer(text_without_fences):
        raw_target = match.group(1)
        resolved = resolve_local_target(doc_path, raw_target)
        if resolved is not None and not resolved.exists():
            errors.append(f"{rel_doc}: broken markdown link -> {raw_target}")

    for match in HTML_SRC_RE.finditer(text_without_fences):
        raw_target = match.group(1)
        resolved = resolve_local_target(doc_path, raw_target)
        if resolved is not None and not resolved.exists():
            errors.append(f"{rel_doc}: broken HTML asset/link -> {raw_target}")

    if check_backticks:
        for match in BACKTICK_PATH_RE.finditer(text_without_fences):
            candidate = match.group(1).strip()
            if not candidate.startswith(KNOWN_REPO_PREFIXES):
                continue
            if "*" in candidate or "<" in candidate or "target/" in candidate:
                continue
            # Strip optional :line suffix
            clean = candidate.split(":", 1)[0].rstrip("/")
            target = ROOT / clean
            if not target.exists():
                errors.append(f"{rel_doc}: missing backticked source path -> {candidate}")

    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "files",
        nargs="*",
        help="Markdown files to verify (relative to repo root). Defaults to core portfolio docs.",
    )
    parser.add_argument(
        "--check-backticks",
        action="append",
        default=[],
        help="Relative doc paths whose backticked source file paths must all exist on disk.",
    )
    args = parser.parse_args()

    default_docs = [
        "README.md",
        "docs/portfolio-roadmap.md",
        "docs/roadmap-cycle-2.md",
        "docs/architecture.md",
        "docs/learning-roadmap.md",
    ]
    for optional in (
        "docs/architecture-case-study.md",
        "docs/devops-sre-evidence-pack.md",
        "docs/demo-video-script.md",
    ):
        if (ROOT / optional).exists():
            default_docs.append(optional)

    targets = args.files if args.files else default_docs
    backtick_set = {str(Path(p)) for p in args.check_backticks}

    all_errors: list[str] = []
    checked = 0
    for rel in targets:
        doc_path = ROOT / rel
        checked += 1
        all_errors.extend(verify_doc(doc_path, check_backticks=(str(Path(rel)) in backtick_set)))

    if all_errors:
        print(f"FAIL: {len(all_errors)} verification issue(s) across {checked} document(s):", file=sys.stderr)
        for err in all_errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    print(f"OK: verified {checked} document(s) — all links, images, and checked paths resolved cleanly with 0 secret matches.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
