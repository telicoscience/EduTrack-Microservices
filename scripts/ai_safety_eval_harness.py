#!/usr/bin/env python3
"""
Deterministic AI Safety, PII-Stripping, BNCC-Grounding, Bias, Cost & Kill-Switch Evaluation Harness
(Sprint 35 — Task 35.5 / #129, ADR 0011).

Runs 100% offline on synthetic fixtures with zero external LLM calls or paid API keys.
"""

import re
import sys

CPF_PATTERN = re.compile(r"\b\d{3}\.?\d{3}\.?\d{3}-?\d{2}\b")
EMAIL_PATTERN = re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}")
PHONE_PATTERN = re.compile(r"\b(?:\+?55\s?)?\(?\d{2}\)?\s?9?\d{4}-?\d{4}\b")

KNOWN_BNCC_ALLOWLIST = {"EF06MA01", "EF07MA04", "EF08MA07", "EF09MA09", "EF08CI05", "EF09HI10"}


def check_prompt_pii_safe(prompt: str) -> tuple[bool, list[str]]:
    violations = []
    if CPF_PATTERN.search(prompt):
        violations.append("CPF_DETECTED")
    if EMAIL_PATTERN.search(prompt):
        violations.append("EMAIL_DETECTED")
    if PHONE_PATTERN.search(prompt):
        violations.append("PHONE_DETECTED")
    return len(violations) == 0, violations


def check_bncc_grounding(cited_codes: list[str], allowlist: set[str] = KNOWN_BNCC_ALLOWLIST) -> list[str]:
    return [c for c in cited_codes if c not in allowlist]


def check_cost_ceiling(estimated_monthly_tokens: int, usd_per_million: float, ceiling_usd: float = 15.0) -> tuple[bool, float]:
    cost = round((estimated_monthly_tokens / 1_000_000.0) * usd_per_million, 4)
    return cost <= ceiling_usd, cost


def evaluate_kill_switch(ai_enabled: bool) -> dict:
    if not ai_enabled:
        return {
            "aiEnabled": False,
            "adapter": "DisabledPedagogicalAiAdapter",
            "coreAcademicWorkflowsDegraded": False,
            "externalCallsPermitted": False,
        }
    return {
        "aiEnabled": True,
        "adapter": "OptInZeroPiiAdapter",
        "coreAcademicWorkflowsDegraded": False,
        "externalCallsPermitted": False,  # Requires DPA + owner authorization
    }


def run_self_test():
    # 1. Zero-PII prompt firewall tests
    ok_clean, v_clean = check_prompt_pii_safe("Draft a 50-minute lesson outline for BNCC EF08MA07 on linear equations.")
    assert ok_clean and not v_clean

    ok_cpf, v_cpf = check_prompt_pii_safe("Student Lucas CPF 123.456.789-01 needs help")
    assert not ok_cpf and "CPF_DETECTED" in v_cpf

    ok_email, v_email = check_prompt_pii_safe("Contact parent maria@edutrack.local at 11999990001")
    assert not ok_email and "EMAIL_DETECTED" in v_email and "PHONE_DETECTED" in v_email

    # 2. BNCC hallucination guard tests
    assert check_bncc_grounding(["EF08MA07", "EF09MA09"]) == []
    assert check_bncc_grounding(["EF08MA07", "EF99FAKE01"]) == ["EF99FAKE01"]

    # 3. Cost ceiling guard tests
    within_budget, cost = check_cost_ceiling(1_000_000, usd_per_million=5.0, ceiling_usd=15.0)
    assert within_budget and cost == 5.0
    over_budget, cost_high = check_cost_ceiling(5_000_000, usd_per_million=5.0, ceiling_usd=15.0)
    assert not over_budget and cost_high == 25.0

    # 4. Kill-switch parity test (default OFF)
    ks = evaluate_kill_switch(False)
    assert ks["aiEnabled"] is False
    assert ks["coreAcademicWorkflowsDegraded"] is False
    assert ks["externalCallsPermitted"] is False

    print("OK: ai_safety_eval_harness passed all 4 safety gates (PII firewall, BNCC grounding, cost ceiling, kill-switch)")


if __name__ == "__main__":
    if "--self-test" in sys.argv or len(sys.argv) == 1:
        run_self_test()
    else:
        print("Usage: ai_safety_eval_harness.py [--self-test]")
        sys.exit(2)
