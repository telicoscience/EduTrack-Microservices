# ADR 0001 — Shared academic records and role-specific workspaces

**Accepted · 2026-12-26** · [Decision record #37](https://github.com/telicoscience/EduTrack-Microservices/issues/37)

## Context

An individual web gradebook and a class-oriented mobile flow make the same teaching task appear to belong to different products. Requiring teachers to use the manager's classroom screen would mix enrollment authority with teaching duties. A separate teacher backend would duplicate grade policies and complicate reconciliation.

## Decision

Keep two clients and the existing service boundaries. Provide separate manager and teacher navigation in EduTrack Web. Use Boletim+ for short classroom interactions and personal progress. Both clients support grading. Use the gateway for the unified deployment path and retain the current direct local development option.

- Identity authenticates accounts. An academic teacher record alone confers no login or role. Resource services check authorization on every request, including direct URLs and requests from stale screens.
- Classroom owns teaching assignments, periods and enrollment. Use assignment identity to resolve school, class, subject and period. Never authorize by display name. Student owns student records and guardian relationships.
- Activity owns assessments. Grade owns results, calculation policy, publication state and grade history. Both clients must use the same rules. A client preview is provisional until confirmed by the service.
- When switching roles, classes or accounts, clear stale data and ignore late responses. Keep recoverable edits scoped to the authenticated user and teaching context. On a version conflict preserve the input, retrieve the current record and ask the teacher to reconcile. Never silently overwrite a newer grade.
- Keep saving, synchronizing and publishing distinguishable. A saved draft does not authorize student or guardian access. Notifications do not establish the current value of a grade.

## Alternatives and trade-offs

Making mobile mandatory for teaching would break web-only work. Mirroring every screen would burden phone users with desktop controls. Separate clients with shared contracts require cross-client regression checks, but allow a keyboard grid on the web and compact actions on mobile. A second data store or a new service is unnecessary for this decision.

## Consequences and review

This decision changes delivery priorities. It introduces no schema migration, new endpoint, offline guarantee or permission grant. Verify [the journeys](../user-journeys.md) before claiming feature parity. Revisit after S17 if a teacher still needs both devices for routine grading, or if field evidence supports a new offline or delegated-access requirement. Record any incompatible change in a superseding ADR.

[Capability matrix and sequence](../platform-capabilities.md) · [Service architecture](../architecture.md)
