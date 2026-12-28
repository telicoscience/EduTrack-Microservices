package br.com.telico.classroom_service.model;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "school_calendar_events")
public class SchoolCalendarEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "academic_period_id", nullable = false)
    private AcademicPeriod academicPeriod;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @Column(name = "school_code", length = 64)
    private String schoolCode;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 32)
    private SchoolCalendarEventType eventType;

    @Column(nullable = false, length = 140)
    private String title;

    @Column(length = 500)
    private String description;

    @Column(name = "teaching_periods", nullable = false)
    private Integer teachingPeriods;

    @Enumerated(EnumType.STRING)
    @Column(name = "reference_weekday", length = 16)
    private DayOfWeek referenceWeekday;

    @Column(name = "replaces_date")
    private LocalDate replacesDate;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "active_scope_key", unique = true, length = 160)
    private String activeScopeKey;

    @Column(name = "active_replaces_key", unique = true, length = 160)
    private String activeReplacesKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static String buildActiveScopeKey(
            Long academicPeriodId,
            Long classroomId,
            String schoolCode,
            LocalDate eventDate,
            SchoolCalendarEventType eventType
    ) {
        String scope = classroomId != null
                ? "CLS:" + classroomId
                : "SCH:" + (schoolCode != null && !schoolCode.isBlank() ? schoolCode : "GLOBAL");
        return academicPeriodId + ":" + scope + ":" + eventDate + ":" + eventType.name();
    }

    public static String buildActiveReplacesKey(
            Long academicPeriodId,
            Long classroomId,
            String schoolCode,
            LocalDate replacesDate
    ) {
        if (replacesDate == null) {
            return null;
        }
        String scope = classroomId != null
                ? "CLS:" + classroomId
                : "SCH:" + (schoolCode != null && !schoolCode.isBlank() ? schoolCode : "GLOBAL");
        return academicPeriodId + ":" + scope + ":REPLACES:" + replacesDate;
    }

    public SchoolCalendarEvent() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public AcademicPeriod getAcademicPeriod() {
        return academicPeriod;
    }

    public void setAcademicPeriod(AcademicPeriod academicPeriod) {
        this.academicPeriod = academicPeriod;
    }

    public Classroom getClassroom() {
        return classroom;
    }

    public void setClassroom(Classroom classroom) {
        this.classroom = classroom;
    }

    public String getSchoolCode() {
        return schoolCode;
    }

    public void setSchoolCode(String schoolCode) {
        this.schoolCode = schoolCode;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDate eventDate) {
        this.eventDate = eventDate;
    }

    public SchoolCalendarEventType getEventType() {
        return eventType;
    }

    public void setEventType(SchoolCalendarEventType eventType) {
        this.eventType = eventType;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getTeachingPeriods() {
        return teachingPeriods;
    }

    public void setTeachingPeriods(Integer teachingPeriods) {
        this.teachingPeriods = teachingPeriods;
    }

    public DayOfWeek getReferenceWeekday() {
        return referenceWeekday;
    }

    public void setReferenceWeekday(DayOfWeek referenceWeekday) {
        this.referenceWeekday = referenceWeekday;
    }

    public LocalDate getReplacesDate() {
        return replacesDate;
    }

    public void setReplacesDate(LocalDate replacesDate) {
        this.replacesDate = replacesDate;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getActiveScopeKey() {
        return activeScopeKey;
    }

    public void setActiveScopeKey(String activeScopeKey) {
        this.activeScopeKey = activeScopeKey;
    }

    public String getActiveReplacesKey() {
        return activeReplacesKey;
    }

    public void setActiveReplacesKey(String activeReplacesKey) {
        this.activeReplacesKey = activeReplacesKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
