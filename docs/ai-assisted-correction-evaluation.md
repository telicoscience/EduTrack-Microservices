# Assisted Assessment Correction Evaluation (OMR/OCR & Mandatory Human Confirmation)

- **Issue:** [#128](https://github.com/telicoscience/EduTrack-Microservices/issues/128) (Sprint 35 — [#56](https://github.com/telicoscience/EduTrack-Microservices/issues/56))
- **Governance:** [ADR 0011](adr/0011-applied-educational-ai-governance.md) — **Zero automated grade writes or publications permitted.**

---

## 1. Feasibility & Accuracy Evaluation by Technique

| Capability | Technical Approach | Target Accuracy Gate | Primary Failure Modes | Privacy / Retention Rule | Verdict |
| --- | --- | --- | --- | --- | --- |
| **1. Optical Mark Recognition (OMR)** | Deterministic fiducial-marker bubble grid (on-device OpenCV/WASM) | ≥ 99.0% on clean sheets; < 0.2% silent misreads | Smudged erasures, double-marked bubbles, skewed low-light camera capture → must flag as `AMBIGUOUS` (never guess) | **`imageRetention = 0`**: process in volatile memory only; discard image immediately after teacher confirmation | **Highest ROI candidate for future mobile opt-in** |
| **2. Objective key matching** | Pure server/client comparison of confirmed answer vector vs activity key | 100.0% deterministic | Misaligned question numbering if template version differs | Zero image or biometric storage | **100% deterministic** |
| **3. OCR handwriting transcription** | Vision/OCR model | Unreliable for K–12 handwriting (< 85% across age groups) | Child handwriting variance, crossed-out text, diacritics | High biometric/minor PII exposure if sent to cloud OCR | **Do not enable for real minors without on-device zero-retention proof** |
| **4. Rubric-based suggestions** | Teacher-authored rubric checklist | Advisory only | Hallucinated deductions or subjective tone bias | Zero student PII sent externally | **Strictly advisory draft; never auto-scored** |

---

## 2. Mandatory Teacher Confirmation UX & Audit Trail

No OMR/OCR/rubric component may ever call `POST /grades` or `PUT /grades/{id}` autonomously:
1. **Preview & Ambiguity Highlight:** Every scanned answer sheet opens an item-by-item review modal highlighting confidence < 98% or double-marked bubbles (`AMBIGUOUS`) and requiring explicit teacher resolution before the *"Save as DRAFT"* button activates.
2. **Draft-Only Staging:** Confirmed scores enter `grade-service` strictly as `status = DRAFT` via existing idempotent `POST /grades/batch` (`Idempotency-Key`), never directly `PUBLISHED`.
3. **`GradeHistory` Provenance:** Every write records the authenticated teacher (`changedByUserId`, `changedByEmail`), timestamp, and explicit reason (`"OMR assisted draft — confirmed by teacher"`), preserving 100% human accountability.
4. **Zero Biometric Image Storage:** Raw photos of student answer sheets are **never** uploaded to S3/PostgreSQL (`imageRetention = 0` invariant) to avoid LGPD Art. 14 minor biometric/handwriting retention liabilities.
