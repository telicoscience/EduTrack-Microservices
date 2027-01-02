# ADR 0010 — Accessible, Versioned Institutional PDF Document Generation

- **Status:** Accepted
- **Date:** 2027-01-02
- **Related Issues:** #54 (Sprint 33 Epic), #117 (Task 33.3)

## Context

Sprint 23 and Task 33.2 established LGPD-minimized UTF-8 CSV (with spreadsheet formula-injection neutralization) and semantic HTML (`<caption>`, `<th scope="col">`) report exports across `classroom-service` and `grade-service`. Schools also require paginated, print-ready PDF documents for student report cards and class attendance/diary sheets with institutional branding, consistent headers/footers, page numbers, template versioning, and selectable accessible text.

At the same time, EduTrack runs 7 Spring Boot microservices inside memory-constrained demonstration and pilot containers (`384 MB` RAM budget per service container in `docker-compose.yml` / EC2 `t3.small`–`t3.medium` deployment per ADR 0004).

## Options Considered

| Approach | Memory Footprint | Container Image Impact | Accessibility & Selectable Text | Maintenance & CVE Surface |
|---|---|---|---|---|
| **1. Headless Chromium / Playwright print-to-PDF** | ~300–500 MB per browser instance | +400 MB image layer (OS libs + Chromium binary) | High (tagged PDF when configured) | High (browser binary updates, sandbox flags, OOM risk in 384 MB containers) |
| **2. OpenHTMLtoPDF / Flying Saucer** | ~60–120 MB heap | +15–25 MB transitive JARs (PDFBox + XML/CSS engine) | Medium-High (PDF/UA subset, strict XHTML input) | Medium (transitive XML/font libraries require CVE tracking) |
| **3. Apache PDFBox direct layout** | ~40–80 MB heap | +10 MB JARs (`pdfbox`, `fontbox`) | Medium (manual tagging & pagination) | Medium (FontBox/PDFBox upgrades) |
| **4. Lightweight pure-Java PDF 1.4 Structured Renderer (`InstitutionalPdfRenderer`)** | **< 2 MB transient heap** | **0 KB external dependencies** | **Good baseline**: selectable Type1 WinAnsi text, `/Title`, `/Lang`, `/ViewerPreferences << /DisplayDocTitle true >>`, `/MarkInfo << /Marked true >>`, deterministic pagination (`Page X of Y`), template version footer | **Minimal** (zero external runtime JARs, deterministic unit/integration testing) |

## Decision

Adopt **Option 4 — Lightweight pure-Java PDF 1.4 Structured Renderer (`InstitutionalPdfRenderer`)** for `grade-service` and `classroom-service` report exports (`?format=pdf`), while retaining semantic HTML (`?format=html`, `@media print`) and UTF-8 CSV (`?format=csv`) exports.

### Document Standards Enforced

1. **Accessibility Metadata**: Every generated PDF declares `/Lang (<locale>)` (default `pt-BR`), `/MarkInfo << /Marked true >>`, `/ViewerPreferences << /DisplayDocTitle true >>`, and `/Info` dictionary `/Title`, `/Author`, `/Subject`, and `/Creator (EduTrack Template v1.0)`.
2. **Selectable Text**: All text is emitted as vector text streams (`BT ... Tj ET`) with WinAnsiEncoding — never rasterized images.
3. **Institutional Branding**: Supports configurable `schoolName` / `schoolCode` header line, document title, subtitle, and generation timestamp.
4. **Pagination & Template Versioning**: Automatic page break handling with `Page X of Y` and `Template v1.0` footer stamped on every page.
5. **LGPD Minimization & Legal Boundary**: Excludes CPF, phone numbers, home addresses, and guardian personal details, and stamps an explicit non-official disclaimer:
   > *"Internal conference document — not an officially signed legal academic transcript."*

## Consequences

- **Positive**: Zero additional container RAM overhead or image bloat; sub-10ms PDF generation; zero new third-party CVE surface; deterministic byte-level tests in CI.
- **Limitations / Trade-offs**: Full PDF/UA-1 structural tree tagging (`/StructTreeRoot` with `Table`/`TR`/`TH`/`TD` tags) and ICP-Brasil digital signatures are explicitly out of scope for v1.0. If a future pilot school requires full PDF/UA-1 structure trees or complex multi-column CSS layouts, `InstitutionalPdfRenderer` sits behind `GradeReportExportService` and `ClassReportService`, allowing a drop-in swap to OpenHTMLtoPDF or a dedicated rendering worker without changing REST contracts.
