#!/usr/bin/env python3
"""Validate OpenAPI 3.x specs and detect breaking REST contract changes.

Usage:
  # Validate all committed baseline specs under docs/contracts/openapi/
  python3 scripts/check-openapi-contracts.py --validate-dir docs/contracts/openapi

  # Compare a single baseline spec against a newly exported spec
  python3 scripts/check-openapi-contracts.py \
    --baseline docs/contracts/openapi/grade-service.json \
    --candidate grade-service/target/openapi/grade-service.json
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Any

HTTP_METHODS = {"get", "post", "put", "patch", "delete", "head", "options"}


def resolve_ref(spec: dict[str, Any], schema: Any) -> dict[str, Any]:
    """Resolve local #/components/schemas/... $ref pointers safely."""
    seen: set[str] = set()
    cur = schema
    while isinstance(cur, dict) and "$ref" in cur:
        ref = cur["$ref"]
        if not isinstance(ref, str) or not ref.startswith("#/") or ref in seen:
            break
        seen.add(ref)
        target: Any = spec
        for part in ref[2:].split("/"):
            if isinstance(target, dict) and part in target:
                target = target[part]
            else:
                return {}
        cur = target
    return cur if isinstance(cur, dict) else {}


def _walk_refs(node: Any, spec: dict[str, Any], path: str, errors: list[str]) -> None:
    if isinstance(node, dict):
        if "$ref" in node:
            ref = node["$ref"]
            if not isinstance(ref, str) or not ref.startswith("#/"):
                errors.append(f"{path}: invalid $ref {ref!r}")
            else:
                target: Any = spec
                for part in ref[2:].split("/"):
                    if isinstance(target, dict) and part in target:
                        target = target[part]
                    else:
                        errors.append(f"{path}: unresolved $ref {ref!r}")
                        break
        for k, v in node.items():
            _walk_refs(v, spec, f"{path}.{k}", errors)
    elif isinstance(node, list):
        for i, item in enumerate(node):
            _walk_refs(item, spec, f"{path}[{i}]", errors)


def validate_openapi_spec(spec: dict[str, Any], label: str = "spec") -> list[str]:
    """Validate OpenAPI 3.0 / 3.1 structural integrity and $ref resolution."""
    errors: list[str] = []
    if not isinstance(spec, dict):
        return [f"{label}: root document must be a JSON object"]

    version = str(spec.get("openapi", ""))
    if not version.startswith("3."):
        errors.append(f"{label}: expected openapi 3.x version, found {version!r}")

    info = spec.get("info")
    if not isinstance(info, dict) or not info.get("title") or not info.get("version"):
        errors.append(f"{label}: info.title and info.version are required")

    paths = spec.get("paths")
    if not isinstance(paths, dict) or len(paths) == 0:
        errors.append(f"{label}: paths must be a non-empty object")
    else:
        for route, operations in paths.items():
            if not isinstance(route, str) or not route.startswith("/"):
                errors.append(f"{label}: invalid path key {route!r}")
                continue
            if not isinstance(operations, dict):
                errors.append(f"{label}: path {route} must map to an object")
                continue
            found_method = False
            for method, op in operations.items():
                if method.lower() in HTTP_METHODS:
                    found_method = True
                    if not isinstance(op, dict) or not isinstance(op.get("responses"), dict) or not op["responses"]:
                        errors.append(f"{label}: {method.upper()} {route} must define non-empty responses")
            if not found_method:
                errors.append(f"{label}: path {route} has no HTTP operations")

    _walk_refs(spec, spec, label, errors)
    return errors


def _schema_type(schema: dict[str, Any]) -> str | None:
    t = schema.get("type")
    if isinstance(t, list):
        non_null = [x for x in t if x != "null"]
        return non_null[0] if non_null else "null"
    if isinstance(t, str):
        return t
    if "properties" in schema:
        return "object"
    if "items" in schema:
        return "array"
    return None


def _compare_schema(
    base_spec: dict[str, Any],
    cand_spec: dict[str, Any],
    base_raw: Any,
    cand_raw: Any,
    context: str,
    direction: str,
    issues: list[str],
    depth: int = 0,
) -> None:
    if depth > 8:
        return
    base = resolve_ref(base_spec, base_raw)
    cand = resolve_ref(cand_spec, cand_raw)
    if not base:
        return
    if not cand:
        issues.append(f"BREAKING [{context}]: schema removed")
        return

    base_type = _schema_type(base)
    cand_type = _schema_type(cand)
    if base_type and cand_type and base_type != cand_type:
        issues.append(f"BREAKING [{context}]: type changed from {base_type!r} to {cand_type!r}")
        return

    if "enum" in base and isinstance(base["enum"], list):
        cand_enum = cand.get("enum")
        if isinstance(cand_enum, list):
            removed_vals = [v for v in base["enum"] if v not in cand_enum]
            if removed_vals and direction == "request":
                issues.append(f"BREAKING [{context}]: enum values removed {removed_vals}")

    if base_type == "array":
        _compare_schema(
            base_spec,
            cand_spec,
            base.get("items"),
            cand.get("items"),
            f"{context}[]",
            direction,
            issues,
            depth + 1,
        )
        return

    base_props = base.get("properties") or {}
    cand_props = cand.get("properties") or {}
    base_req = set(base.get("required") or [])
    cand_req = set(cand.get("required") or [])

    if direction == "response":
        for prop_name, prop_schema in base_props.items():
            if prop_name not in cand_props:
                issues.append(f"BREAKING [{context}.{prop_name}]: response property removed")
            else:
                _compare_schema(
                    base_spec,
                    cand_spec,
                    prop_schema,
                    cand_props[prop_name],
                    f"{context}.{prop_name}",
                    direction,
                    issues,
                    depth + 1,
                )
    elif direction == "request":
        newly_required = sorted(cand_req - base_req)
        for req_prop in newly_required:
            issues.append(f"BREAKING [{context}.{req_prop}]: request property became required")
        for prop_name, prop_schema in base_props.items():
            if prop_name in cand_props:
                _compare_schema(
                    base_spec,
                    cand_spec,
                    prop_schema,
                    cand_props[prop_name],
                    f"{context}.{prop_name}",
                    direction,
                    issues,
                    depth + 1,
                )


def _extract_json_schema(container: dict[str, Any] | None) -> Any:
    if not isinstance(container, dict):
        return None
    content = container.get("content")
    if not isinstance(content, dict):
        return None
    for media in ("application/json", "*/*"):
        if media in content and isinstance(content[media], dict):
            return content[media].get("schema")
    for value in content.values():
        if isinstance(value, dict) and "schema" in value:
            return value["schema"]
    return None


def detect_breaking_changes(baseline: dict[str, Any], candidate: dict[str, Any]) -> list[str]:
    """Return a list of backwards-incompatible REST contract changes."""
    issues: list[str] = []
    base_paths = baseline.get("paths") or {}
    cand_paths = candidate.get("paths") or {}

    for route, base_ops in base_paths.items():
        if route not in cand_paths:
            issues.append(f"BREAKING [PATH {route}]: endpoint removed")
            continue
        cand_ops = cand_paths[route]
        for method, base_op in base_ops.items():
            if method.lower() not in HTTP_METHODS:
                continue
            if method not in cand_ops:
                issues.append(f"BREAKING [{method.upper()} {route}]: HTTP operation removed")
                continue
            cand_op = cand_ops[method]
            op_label = f"{method.upper()} {route}"

            # Check request parameters (newly required parameters break callers)
            base_params = {
                (p.get("name"), p.get("in")): p
                for p in (base_op.get("parameters") or [])
                if isinstance(p, dict)
            }
            cand_params = {
                (p.get("name"), p.get("in")): p
                for p in (cand_op.get("parameters") or [])
                if isinstance(p, dict)
            }
            for key, cp in cand_params.items():
                bp = base_params.get(key)
                if cp.get("required") and (bp is None or not bp.get("required")):
                    issues.append(f"BREAKING [{op_label} param {key[0]} ({key[1]})]: parameter became required")
            for key, bp in base_params.items():
                cp = cand_params.get(key)
                if cp is not None:
                    _compare_schema(
                        baseline,
                        candidate,
                        bp.get("schema"),
                        cp.get("schema"),
                        f"{op_label} param {key[0]}",
                        "request",
                        issues,
                    )

            # Check requestBody schema
            base_rb = base_op.get("requestBody")
            cand_rb = cand_op.get("requestBody")
            if isinstance(cand_rb, dict) and cand_rb.get("required") and not (isinstance(base_rb, dict) and base_rb.get("required")):
                issues.append(f"BREAKING [{op_label} requestBody]: request body became required")
            base_req_schema = _extract_json_schema(base_rb)
            cand_req_schema = _extract_json_schema(cand_rb)
            if base_req_schema is not None and cand_req_schema is not None:
                _compare_schema(
                    baseline,
                    candidate,
                    base_req_schema,
                    cand_req_schema,
                    f"{op_label} requestBody",
                    "request",
                    issues,
                )

            # Check 2xx responses & response DTO schemas
            base_responses = base_op.get("responses") or {}
            cand_responses = cand_op.get("responses") or {}
            for status_code, base_resp in base_responses.items():
                if not str(status_code).startswith("2"):
                    continue
                if status_code not in cand_responses:
                    issues.append(f"BREAKING [{op_label} HTTP {status_code}]: success response removed")
                    continue
                base_resp_schema = _extract_json_schema(base_resp)
                cand_resp_schema = _extract_json_schema(cand_responses[status_code])
                if base_resp_schema is not None:
                    _compare_schema(
                        baseline,
                        candidate,
                        base_resp_schema,
                        cand_resp_schema,
                        f"{op_label} response {status_code}",
                        "response",
                        issues,
                    )

    return issues


def load_json(path: Path) -> dict[str, Any]:
    with path.open("r", encoding="utf-8") as handle:
        return json.load(handle)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Validate OpenAPI 3.x specs and detect breaking changes.")
    parser.add_argument("--validate-dir", type=Path, help="Validate all *.json OpenAPI specs in directory")
    parser.add_argument("--baseline", type=Path, help="Baseline OpenAPI JSON file")
    parser.add_argument("--candidate", type=Path, help="Candidate OpenAPI JSON file")
    args = parser.parse_args(argv)

    failed = False

    if args.validate_dir:
        files = sorted(args.validate_dir.glob("*.json"))
        if not files:
            print(f"ERROR: no JSON files found in {args.validate_dir}", file=sys.stderr)
            return 1
        for path in files:
            spec = load_json(path)
            errs = validate_openapi_spec(spec, path.name)
            if errs:
                failed = True
                for err in errs:
                    print(err, file=sys.stderr)
            else:
                print(
                    f"OK: {path.name} (openapi={spec.get('openapi')}, "
                    f"paths={len(spec.get('paths', {}))}, "
                    f"schemas={len(spec.get('components', {}).get('schemas', {}))})"
                )

    if args.baseline or args.candidate:
        if not (args.baseline and args.candidate):
            print("ERROR: --baseline and --candidate must both be provided", file=sys.stderr)
            return 2
        base_spec = load_json(args.baseline)
        cand_spec = load_json(args.candidate)
        for label, spec in ((str(args.baseline), base_spec), (str(args.candidate), cand_spec)):
            errs = validate_openapi_spec(spec, label)
            if errs:
                failed = True
                for err in errs:
                    print(err, file=sys.stderr)
        issues = detect_breaking_changes(base_spec, cand_spec)
        if issues:
            failed = True
            for issue in issues:
                print(issue, file=sys.stderr)
        else:
            print(f"OK: no breaking contract changes between {args.baseline.name} and {args.candidate.name}")

    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
