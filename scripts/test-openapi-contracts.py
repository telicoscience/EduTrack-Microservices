#!/usr/bin/env python3
"""Unit and negative tests for OpenAPI 3.x validation and breaking-change detection (#94)."""

from __future__ import annotations

import copy
import importlib.util
import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SPEC_DIR = ROOT / "docs" / "contracts" / "openapi"

spec = importlib.util.spec_from_file_location(
    "check_openapi_contracts", ROOT / "scripts" / "check-openapi-contracts.py"
)
checker = importlib.util.module_from_spec(spec)
assert spec and spec.loader
spec.loader.exec_module(checker)


class OpenApiContractCheckerTest(unittest.TestCase):
    def test_all_six_service_baselines_pass_openapi_validation(self) -> None:
        expected = [
            "identity-service.json",
            "student-service.json",
            "classroom-service.json",
            "activity-service.json",
            "grade-service.json",
            "notification-service.json",
        ]
        for filename in expected:
            path = SPEC_DIR / filename
            self.assertTrue(path.exists(), f"Missing baseline OpenAPI snapshot: {path}")
            doc = json.loads(path.read_text(encoding="utf-8"))
            errors = checker.validate_openapi_spec(doc, filename)
            self.assertEqual(errors, [], f"Validation errors in {filename}: {errors}")

    def test_detects_removed_endpoint_and_removed_response_field_and_type_change(self) -> None:
        baseline = json.loads((SPEC_DIR / "grade-service.json").read_text(encoding="utf-8"))

        # 1. Removed endpoint
        removed_ep = copy.deepcopy(baseline)
        removed_ep["paths"].pop("/grades", None)
        issues = checker.detect_breaking_changes(baseline, removed_ep)
        self.assertTrue(any("endpoint removed" in msg and "/grades" in msg for msg in issues), issues)

        # 2. Removed response DTO field (e.g. GradeResponse.excused)
        removed_field = copy.deepcopy(baseline)
        grade_props = removed_field["components"]["schemas"]["GradeResponse"]["properties"]
        self.assertIn("excused", grade_props)
        del grade_props["excused"]
        issues = checker.detect_breaking_changes(baseline, removed_field)
        self.assertTrue(any("excused" in msg and "response property removed" in msg for msg in issues), issues)

        # 3. Changed DTO field type (score number -> string)
        changed_type = copy.deepcopy(baseline)
        changed_type["components"]["schemas"]["GradeResponse"]["properties"]["score"]["type"] = "string"
        issues = checker.detect_breaking_changes(baseline, changed_type)
        self.assertTrue(any("score" in msg and "type changed" in msg for msg in issues), issues)

        # 4. Newly required request field
        newly_req = copy.deepcopy(baseline)
        req_schema = newly_req["components"]["schemas"]["RecordGradeRequest"]
        req_schema.setdefault("required", []).append("reason")
        issues = checker.detect_breaking_changes(baseline, newly_req)
        self.assertTrue(any("reason" in msg and "became required" in msg for msg in issues), issues)

    def test_allows_backwards_compatible_additive_changes(self) -> None:
        baseline = json.loads((SPEC_DIR / "student-service.json").read_text(encoding="utf-8"))
        additive = copy.deepcopy(baseline)
        additive["paths"]["/students/export-summary"] = {
            "get": {
                "responses": {
                    "200": {"description": "OK"}
                }
            }
        }
        student_schema = additive["components"]["schemas"]["StudentResponse"]
        student_schema["properties"]["nickname"] = {"type": "string"}
        self.assertEqual(checker.validate_openapi_spec(additive, "additive"), [])
        self.assertEqual(checker.detect_breaking_changes(baseline, additive), [])


if __name__ == "__main__":
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(OpenApiContractCheckerTest)
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    sys.exit(0 if result.wasSuccessful() else 1)
