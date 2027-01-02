package br.com.telico.grade_service.model;

/**
 * Defines how scores are evaluated by a GradingPolicy (Sprint 31 — #107).
 * - POINTS: raw scores are averaged directly on the configured 0..maxScore scale (e.g. 0-10, 0-15).
 * - PERCENTAGE: each grade is normalized against its activityMaxScore into a 0-100% scale before averaging.
 */
public enum ScaleMode {
    POINTS,
    PERCENTAGE
}
