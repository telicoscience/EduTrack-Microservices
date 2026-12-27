package br.com.telico.classroom_service.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class BatchMakeUpRequest {

    @NotNull(message = "academicPeriodId is required")
    private Long academicPeriodId;

    @NotNull(message = "eventDate is required")
    private LocalDate eventDate;

    private SchoolCalendarEventType eventType = SchoolCalendarEventType.MAKE_UP_SATURDAY;

    @NotBlank(message = "title is required")
    @Size(max = 140, message = "title must be at most 140 characters")
    private String title;

    @Size(max = 500, message = "description must be at most 500 characters")
    private String description;

    @NotNull(message = "teachingPeriods is required")
    @Min(value = 1, message = "teachingPeriods must be at least 1 for make-up classes")
    @Max(value = 12, message = "teachingPeriods must be at most 12")
    private Integer teachingPeriods;

    @NotEmpty(message = "Select at least one classroom")
    private List<Long> classroomIds;

    private DayOfWeek referenceWeekday;

    private LocalDate replacesDate;

    private boolean skipConflicts = false;

    public Long getAcademicPeriodId() {
        return academicPeriodId;
    }

    public void setAcademicPeriodId(Long academicPeriodId) {
        this.academicPeriodId = academicPeriodId;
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

    public List<Long> getClassroomIds() {
        return classroomIds;
    }

    public void setClassroomIds(List<Long> classroomIds) {
        this.classroomIds = classroomIds;
    }

    public boolean isSkipConflicts() {
        return skipConflicts;
    }

    public void setSkipConflicts(boolean skipConflicts) {
        this.skipConflicts = skipConflicts;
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
}
